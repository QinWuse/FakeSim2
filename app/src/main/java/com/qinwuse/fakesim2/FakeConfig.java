package com.qinwuse.fakesim2;

import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 共享配置：模块自己的 App 进程写，被 hook 的 system_server / SystemUI 进程读。
 *
 * 写入策略：App 私有目录 files/fake_sim2.json 为主配置，同时通过 MediaStore 写一份到
 * 公共 Download/fake_sim2.json，供无法读取 App 私有目录的 SystemUI 进程使用。
 *
 * 读取时从下列候选中选最近修改且可读的文件；兼容旧版本残留路径与 MediaStore 自动改名的副本。
 */
public final class FakeConfig {

    private static final String TAG = "FakeSim2";

    public static final String CARRIER_CMCC = "cmcc"; // 中国移动
    public static final String CARRIER_CUCC = "cucc"; // 中国联通
    public static final String CARRIER_CTCC = "ctcc"; // 中国电信
    public static final String CARRIER_CBN = "cbn";   // 中国广电
    public static final String CARRIER_CUSTOM = "custom"; // 自定义/境外运营商

    public boolean enabled = true;
    /** U30 Pro 是否在线：false 时假卡保留但显示"无服务/0 格" */
    public boolean online = true;
    /** 断开连接时彻底隐藏假卡（像没插卡一样，状态栏不显示第二组信号/无服务）；false 则保留并显示无服务 */
    public boolean hideWhenOffline = true;
    /** 当前运营商预设 key：cmcc / cucc / ctcc / cbn，仅作记录，实际字段以 carrierName 等为准 */
    public String carrierKey = CARRIER_CMCC;
    public String carrierName = "中国移动";
    public String operatorAlphaLong = "中国移动";
    public String operatorAlphaShort = "CMCC";
    public int mcc = 460;
    public int mnc = 0;
    public int fakeSubId = 100;
    public int fakeSlotIndex = 1;
    /** 0~4 格 */
    public int signalLevel = 4;
    public String networkType = "NR";
    public String phoneNumber = "";
    public String iccId = "89860000000000000000";
    public String imsi = "460000000000000";

    public static final String[] READ_PATHS = new String[]{
            // 注意：/data/local/tmp 对 SystemUI/system_app 是 shell_data_file，读不到还会每次触发 SELinux denial 日志，
            // 调试用配置请放到 /sdcard/Download/fake_sim2.json
            "/sdcard/Download/fake_sim2.json",
            "/storage/emulated/0/Download/fake_sim2.json",
            "/storage/emulated/0/Android/data/io.github.qinwuse.fakesim2/files/fake_sim2.json",
            "/storage/emulated/0/Android/data/com.qinwuse.fakesim2/files/fake_sim2.json"
    };

    private static volatile FakeConfig sCached;
    private static volatile long sStamp = Long.MIN_VALUE;
    private static volatile String sSource = "内置默认";

    public FakeConfig() {
    }

    /** 当前是否应该把假卡注入系统：启用 && （在线 || 断开时保留无服务）。 */
    public boolean injected() {
        return enabled && (!hideWhenOffline || online);
    }

    /** 按运营商预设覆盖身份字段（换卡时用）。返回是否命中预设。 */
    public boolean applyCarrier(String key) {
        if (key == null) return false;
        switch (key) {
            case CARRIER_CMCC:
                carrierKey = CARRIER_CMCC;
                carrierName = "中国移动";
                operatorAlphaLong = "中国移动";
                operatorAlphaShort = "CMCC";
                mcc = 460;
                mnc = 0;
                iccId = "89860000000000000000";
                imsi = "460000000000000";
                return true;
            case CARRIER_CUCC:
                carrierKey = CARRIER_CUCC;
                carrierName = "中国联通";
                operatorAlphaLong = "中国联通";
                operatorAlphaShort = "CU";
                mcc = 460;
                mnc = 1;
                iccId = "89860100000000000000";
                imsi = "460010000000000";
                return true;
            case CARRIER_CTCC:
                carrierKey = CARRIER_CTCC;
                carrierName = "中国电信";
                operatorAlphaLong = "中国电信";
                operatorAlphaShort = "CT";
                mcc = 460;
                mnc = 11;
                iccId = "89860300000000000000";
                imsi = "460110000000000";
                return true;
            case CARRIER_CBN:
                carrierKey = CARRIER_CBN;
                carrierName = "中国广电";
                operatorAlphaLong = "中国广电";
                operatorAlphaShort = "CBN";
                mcc = 460;
                mnc = 15;
                iccId = "89861500000000000000";
                imsi = "460150000000000";
                return true;
            default:
                return false;
        }
    }

    /** 应用自定义运营商（境外卡、虚拟运营商等）：名称/简称/MCC/MNC 由用户填写。 */
    public void applyCustom(String name, String shortName, int mcc, int mnc) {
        carrierKey = CARRIER_CUSTOM;
        if (name != null && !name.trim().isEmpty()) {
            carrierName = name.trim();
            operatorAlphaLong = name.trim();
        }
        if (shortName != null && !shortName.trim().isEmpty()) {
            operatorAlphaShort = shortName.trim();
        } else {
            String n = carrierName == null ? "" : carrierName;
            operatorAlphaShort = n.length() > 8 ? n.substring(0, 8) : n;
        }
        if (mcc > 0) this.mcc = mcc;
        if (mnc >= 0) this.mnc = mnc;
    }

    /** 从字符串（例如 U30 Pro 返回的运营商名）推断预设 key，识别不了返回 null。 */
    public static String detectCarrierKey(String s) {
        if (s == null) return null;
        String u = s.toUpperCase();
        if (s.contains("广电") || u.contains("BROADNET") || u.contains("CBN")) return CARRIER_CBN;
        if (s.contains("移动") || u.contains("CMCC") || u.contains("CHINA MOBILE") || u.contains("CHINAMOBILE")) {
            return CARRIER_CMCC;
        }
        if (s.contains("联通") || u.contains("UNICOM") || u.contains("CHINA UNICOM")) return CARRIER_CUCC;
        if (s.contains("电信") || u.contains("CTCC") || u.contains("CHINATELECOM") || u.contains("CHINA TELECOM")) {
            return CARRIER_CTCC;
        }
        return null;
    }

    public static FakeConfig get() {        File f = findReadableFile();
        if (f == null) {
            if (sCached == null) {
                sCached = new FakeConfig();
                sSource = "内置默认";
            }
            sStamp = Long.MIN_VALUE;
            return sCached;
        }
        long stamp = f.lastModified();
        if (sCached != null && stamp == sStamp && sStamp != Long.MIN_VALUE) {
            return sCached;
        }
        try {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            sCached = fromJson(new JSONObject(text));
            sStamp = stamp;
            sSource = f.getAbsolutePath();
        } catch (Throwable t) {
            Log.w(TAG, "load config failed from " + f + ": " + t);
            if (sCached == null) {
                sCached = new FakeConfig();
                sSource = "内置默认(加载失败)";
            }
        }
        return sCached;
    }

    public static String source() {
        return sSource;
    }

    /** 读取指定文件；不存在或损坏时返回一份默认配置。 */
    public static FakeConfig loadFrom(File f) {
        try {
            if (f != null && f.isFile() && f.canRead()) {
                String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                return fromJson(new JSONObject(text));
            }
        } catch (Throwable t) {
            Log.w(TAG, "loadFrom failed: " + t);
        }
        return new FakeConfig();
    }

    public static File findReadableFile() {
        java.util.List<File> candidates = new java.util.ArrayList<>();
        for (String p : READ_PATHS) {
            try {
                candidates.add(new File(p));
            } catch (Throwable ignored) {
            }
        }
        // 兼容 MediaStore 因同名冲突自动改名的副本（例如 "fake_sim2 (1).json"）
        for (String dir : new String[]{"/sdcard/Download", "/storage/emulated/0/Download"}) {
            try {
                File[] list = new File(dir).listFiles();
                if (list == null) continue;
                for (File f : list) {
                    String n = f.getName();
                    if (n.startsWith("fake_sim2") && n.endsWith(".json")) candidates.add(f);
                }
            } catch (Throwable ignored) {
            }
        }
        File best = null;
        long bestTime = Long.MIN_VALUE;
        for (File f : candidates) {
            try {
                if (!f.isFile() || !f.canRead()) continue;
                long t = f.lastModified();
                if (best == null || t > bestTime) {
                    best = f;
                    bestTime = t;
                }
            } catch (Throwable ignored) {
            }
        }
        return best;
    }

    public static FakeConfig fromJson(JSONObject o) {
        FakeConfig c = new FakeConfig();
        c.enabled = o.optBoolean("enabled", c.enabled);
        c.online = o.optBoolean("online", c.online);
        c.hideWhenOffline = o.optBoolean("hideWhenOffline", c.hideWhenOffline);
        String key = o.optString("carrierKey", "");
        if (!key.isEmpty()) c.applyCarrier(key);
        c.carrierKey = o.optString("carrierKey", c.carrierKey);
        c.carrierName = o.optString("carrierName", c.carrierName);
        c.operatorAlphaLong = o.optString("operatorAlphaLong", c.carrierName);
        c.operatorAlphaShort = o.optString("operatorAlphaShort", c.operatorAlphaShort);
        c.mcc = o.optInt("mcc", c.mcc);
        c.mnc = o.optInt("mnc", c.mnc);
        c.fakeSubId = o.optInt("fakeSubId", c.fakeSubId);
        c.fakeSlotIndex = o.optInt("fakeSlotIndex", c.fakeSlotIndex);
        c.signalLevel = Math.max(0, Math.min(4, o.optInt("signalLevel", c.signalLevel)));
        c.networkType = o.optString("networkType", c.networkType);
        c.phoneNumber = o.optString("phoneNumber", c.phoneNumber);
        c.iccId = o.optString("iccId", c.iccId);
        c.imsi = o.optString("imsi", c.imsi);
        return c;
    }

    public JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("enabled", enabled);
        o.put("online", online);
        o.put("hideWhenOffline", hideWhenOffline);
        o.put("carrierKey", carrierKey);
        o.put("carrierName", carrierName);
        o.put("operatorAlphaLong", operatorAlphaLong);
        o.put("operatorAlphaShort", operatorAlphaShort);
        o.put("mcc", mcc);
        o.put("mnc", mnc);
        o.put("fakeSubId", fakeSubId);
        o.put("fakeSlotIndex", fakeSlotIndex);
        o.put("signalLevel", signalLevel);
        o.put("networkType", networkType);
        o.put("phoneNumber", phoneNumber);
        o.put("iccId", iccId);
        o.put("imsi", imsi);
        return o;
    }

    public static void writeTo(File f, FakeConfig c) throws Exception {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
            throw new IOException("无法创建配置目录: " + parent);
        }
        byte[] data = c.toJson().toString(2).getBytes(StandardCharsets.UTF_8);
        // 先写临时文件再替换，避免 SystemUI 正好在写入中途读到截断的 JSON
        File tmp = parent != null
                ? new File(parent, f.getName() + ".tmp")
                : new File(f.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.flush();
        }
        if (!tmp.renameTo(f)) {
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(data);
                fos.flush();
            } finally {
                tmp.delete();
            }
        }
    }
}
