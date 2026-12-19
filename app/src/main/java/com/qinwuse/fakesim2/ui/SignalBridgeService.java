package com.qinwuse.fakesim2.ui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import com.qinwuse.fakesim2.FakeConfig;

import java.io.File;

/**
 * 前台服务：轮询随身 WiFi（中兴 U30 Pro 等）的管理接口，把信号格/运营商/制式写进 fake_sim2.json。
 *
 * 泛用性设计：
 *  - 协议支持：自动识别 / 中兴 goform / 华为 HiLink / 通用接口 URL（见 MifiClient）；
 *  - 地址默认自动取当前 WiFi 网关，失败时探测常见管理地址（192.168.0.1 / 192.168.8.1 / 192.168.1.1 等），
 *    也可在界面里手填 IP 或完整 URL；
 *  - 轮询间隔可配（默认 2 秒，可选 1/2/5 秒）；
 *  - 开启"跟随 WiFi 状态"后：手机不在 WiFi 上、或连的不是随身 WiFi（接口不通）时，
 *    立即把假卡置为断连状态（按开关决定隐藏或显示无服务），重新连上自动恢复；
 *  - 随身 WiFi 换了别的卡：接口能识别运营商时自动切换（移动/联通/电信/广电，或按返回名称建自定义）。
 */
public class SignalBridgeService extends Service {

    public static final String EXTRA_URL = "url";
    private static final String TAG = "FakeSim2Bridge";
    private static final String CHANNEL_ID = "bridge";
    private static final int NOTIFICATION_ID = 1;

    public static final String PREFS = "bridge_prefs";
    public static final String KEY_URL = "url";
    public static final String KEY_PROTOCOL = "protocol";
    public static final String KEY_INTERVAL = "interval_ms";
    public static final String KEY_FOLLOW_WIFI = "follow_wifi";
    public static final String KEY_AUTO_START = "auto_start";
    /** 断连时彻底隐藏卡2（像未插卡），而不是显示无服务 */
    public static final String KEY_HIDE_OFFLINE = "hide_offline";
    /** 跟随随身 WiFi 返回的运营商自动切换；关闭后使用用户手动指定的运营商 */
    public static final String KEY_CARRIER_AUTO = "carrier_auto";
    public static final long DEFAULT_INTERVAL_MS = 2000L;

    /** 给界面显示最近一次轮询结果（同进程） */
    public static volatile String lastStatus = "尚未轮询";
    public static volatile String lastRaw = "";
    public static volatile String lastDevice = "";
    public static volatile boolean lastOk = false;
    public static volatile long lastTime = 0L;
    public static volatile boolean running = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String urlOverride;
    private File outFile;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            // HTTP 轮询必须放到工作线程（主线程会抛 NetworkOnMainThreadException）
            Thread t = new Thread(() -> {
                try {
                    step();
                } catch (Throwable e) {
                    Log.w(TAG, "poll failed", e);
                    lastStatus = "轮询异常: " + e;
                }
                handler.postDelayed(SignalBridgeService.this.pollTask, intervalMs());
            }, "FakeSim2BridgePoll");
            t.setDaemon(true);
            t.start();
        }
    };

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private long intervalMs() {
        long v = prefs(this).getLong(KEY_INTERVAL, DEFAULT_INTERVAL_MS);
        return Math.max(1000L, Math.min(30000L, v));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "随身 WiFi 信号桥接", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("保持随身 WiFi 信号与卡2显示同步");
            nm.createNotificationChannel(ch);
        }
        // 使用 App 私有目录作为主配置，避免外部存储目录异常时整条写入链路失败
        outFile = new File(getFilesDir(), "fake_sim2.json");
        running = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.hasExtra(EXTRA_URL)) {
            urlOverride = intent.getStringExtra(EXTRA_URL);
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, buildNotification("正在连接随身 WiFi…"),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, buildNotification("正在连接随身 WiFi…"));
        }
        handler.removeCallbacks(pollTask);
        handler.post(pollTask);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(pollTask);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void step() {
        FakeConfig cfg = FakeConfig.loadFrom(outFile);
        SharedPreferences sp = prefs(this);
        boolean followWifi = sp.getBoolean(KEY_FOLLOW_WIFI, true);
        boolean carrierAuto = sp.getBoolean(KEY_CARRIER_AUTO, true);
        // 界面开关：断连时隐藏卡2（默认开）
        cfg.hideWhenOffline = sp.getBoolean(KEY_HIDE_OFFLINE, cfg.hideWhenOffline);

        String target = urlOverride;
        if (target == null || target.trim().isEmpty()) target = sp.getString(KEY_URL, "");
        if (target == null) target = "";
        target = target.trim();
        String protocol = sp.getString(KEY_PROTOCOL, MifiClient.PROTO_AUTO);
        if (protocol == null || protocol.trim().isEmpty()) protocol = MifiClient.PROTO_AUTO;
        urlOverride = null;

        String text;
        boolean wifiOk = NetUtil.isWifiConnected(this);
        if (followWifi && !wifiOk) {
            cfg.online = false;
            cfg.signalLevel = 0;
            lastOk = false;
            lastDevice = "";
            lastStatus = cfg.hideWhenOffline ? "未连接 WiFi → 卡2 已隐藏（像未插卡）" : "未连接 WiFi → 卡2 显示无服务";
            text = cfg.carrierName + (cfg.hideWhenOffline ? " · 已隐藏（未连 WiFi）" : " · 无服务（未连 WiFi）");
        } else {
            String gw = NetUtil.gatewayIp(this);
            MifiClient.Sample s = MifiClient.poll(target, protocol, gw);
            lastRaw = s.raw;
            if (!s.ok) {
                if (followWifi) {
                    cfg.online = false;
                    cfg.signalLevel = 0;
                    lastOk = false;
                    lastDevice = "";
                    lastStatus = cfg.hideWhenOffline
                            ? "随身 WiFi 不可达 → 卡2 已隐藏（像未插卡）（" + s.raw + "）"
                            : "随身 WiFi 不可达 → 卡2 显示无服务（" + s.raw + "）";
                    text = cfg.carrierName + (cfg.hideWhenOffline ? " · 已隐藏（设备不可达）" : " · 无服务（设备不可达）");
                } else {
                    // 关闭“跟随 WiFi / 设备状态”后，设备不可达时保持上一次的在线状态、信号与运营商
                    lastOk = cfg.online;
                    lastDevice = "";
                    lastStatus = "未跟随设备状态，保持上次状态（" + s.raw + "）";
                    text = cfg.carrierName + (cfg.online ? " · 保持 " + cfg.signalLevel + "/4 格" : " · 无服务");
                }
            } else {
                cfg.online = true;
                cfg.signalLevel = s.level;
                String dev = MifiClient.labelOf(s.protocol) + " @ " + (s.host == null ? "" : s.host);
                lastDevice = dev;
                boolean carrierChanged = false;
                if (carrierAuto) {
                    if (s.carrierKey != null) {
                        // 四大运营商预设：设备换卡时自动切换
                        if (!s.carrierKey.equals(cfg.carrierKey)) {
                            carrierChanged = cfg.applyCarrier(s.carrierKey);
                        }
                    } else if (!FakeConfig.CARRIER_CUSTOM.equals(cfg.carrierKey)
                            && s.providerName != null && !s.providerName.isEmpty()
                            && !s.providerName.equals(cfg.carrierName)) {
                        // 境外卡/虚拟运营商：按接口返回的名称自动建自定义运营商
                        cfg.applyCustom(s.providerName, null, s.mcc, s.mnc);
                        carrierChanged = true;
                    }
                }
                if (s.iccid != null) cfg.iccId = s.iccid;
                if (s.imsi != null) cfg.imsi = s.imsi;
                String nt = MifiClient.mapNetworkType(s.networkType);
                if (nt != null) cfg.networkType = nt;
                lastOk = true;
                lastStatus = "在线：" + cfg.carrierName + " " + cfg.signalLevel + "/4 格"
                        + (s.rsrp != 0 ? "  RSRP " + s.rsrp + " dBm" : "")
                        + (s.networkType != null ? "  " + s.networkType : "")
                        + "  [" + dev + "]"
                        + (carrierChanged ? "  （已随换卡自动切换）" : "");
                text = cfg.carrierName + " · " + cfg.signalLevel + "/4 格" + (s.networkType != null ? " · " + s.networkType : "");
            }
        }
        lastTime = System.currentTimeMillis();

        try {
            FakeConfig.writeTo(outFile, cfg);
        } catch (Throwable t) {
            Log.w(TAG, "write private config failed", t);
        }
        // 私有目录与公共副本分开写入：任意一边失败都不影响另一边更新
        writePublicCopy(this, cfg);
        updateNotification(text);
    }

    /**
     * 同时写一份到公共下载目录（MediaStore Downloads），
     * 因为被 hook 的 SystemUI 进程读不到 Android/data/<pkg>/files 下的私有文件。
     */
    public static void writePublicCopy(Context ctx, FakeConfig cfg) {
        try {
            String json = cfg.toJson().toString(2);
            byte[] data = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            ContentResolver cr = ctx.getApplicationContext().getContentResolver();
            Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            // 找出本应用自己创建过的配置行：优先精确的 fake_sim2.json；
            // 若该名字被别的来源（例如卸载重装前遗留的文件，owner 为 NULL）占着，MediaStore 会把新文件改名成
            // "fake_sim2 (1).json"，所以这里用 LIKE 找到自己的行按 _id 更新，并顺手删掉多余的重复副本，避免每轮轮询都新建文件。
            Uri target = null;
            java.util.List<Uri> extras = new java.util.ArrayList<>();
            Cursor c = cr.query(collection,
                    new String[]{MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME},
                    MediaStore.Downloads.DISPLAY_NAME + " LIKE ?",
                    new String[]{"fake_sim2%.json"}, null);
            if (c != null) {
                try {
                    while (c.moveToNext()) {
                        Uri u = Uri.withAppendedPath(collection, String.valueOf(c.getLong(0)));
                        String name = c.getString(1);
                        if ("fake_sim2.json".equals(name) && target == null) {
                            target = u;
                        } else {
                            extras.add(u);
                        }
                    }
                } finally {
                    c.close();
                }
            }
            if (target == null && !extras.isEmpty()) {
                target = extras.remove(0);
            }
            for (Uri u : extras) {
                try {
                    cr.delete(u, null, null);
                } catch (Throwable ignored) {
                }
            }
            if (target != null) {
                try (java.io.OutputStream os = cr.openOutputStream(target, "wt")) {
                    if (os != null) os.write(data);
                }
                return;
            }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, "fake_sim2.json");
            cv.put(MediaStore.Downloads.MIME_TYPE, "application/json");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, "Download");
            Uri uri = cr.insert(collection, cv);
            if (uri != null) {
                try (java.io.OutputStream os = cr.openOutputStream(uri, "wt")) {
                    if (os != null) os.write(data);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "writePublicCopy failed: " + t);
        }
    }

    private Notification buildNotification(String text) {
        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("随身 WiFi 信号桥接中")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIFICATION_ID, buildNotification(text));
    }
}
