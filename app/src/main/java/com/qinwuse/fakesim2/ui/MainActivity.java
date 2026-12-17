package com.qinwuse.fakesim2.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.qinwuse.fakesim2.FakeConfig;

import java.io.File;

/**
 * HyperOS 4 风格主界面（纯 Java 自绘，无 androidx 依赖）。
 *
 * 设计参考 HyperOS / Miuix：大标题、圆角卡片、分组设置项、胶囊按钮、胶囊开关，
 * 自动跟随系统深浅色。功能上做泛用化：
 *   - U30 Pro 地址留空自动取当前 WiFi 网关；
 *   - 轮询间隔 1/2/5 秒可选；
 *   - 跟随 WiFi/U30 Pro 在线状态，断连立刻显示无服务；
 *   - 运营商预设、开机自启、电池优化白名单入口。
 */
public class MainActivity extends Activity {

    private static final int ACCENT = 0xFF3482FF;
    private static final int GREEN = 0xFF34C759;
    private static final int RED = 0xFFFF3B30;
    private static final int ORANGE = 0xFFFF9F0A;

    private boolean dark;
    private int cBg, cCard, cCard2, cText, cSub, cDivider, cAccent, cOnAccent;

    private SharedPreferences sp;
    private File outFile;

    private SignalBarsView barsView;
    private TextView heroCarrier, heroSub, heroPill, heroNet;
    private TextView statusLine, rawLine, pathLine, detectLine, detectBtn;
    private TextView bridgeBtn;
    private TextView updateBtn, updateLine;
    private String versionName = "";
    /** 用户点了「不再提示」时记录的版本号；版本更新后会重新提示。 */
    private static final String KEY_DISCLAIMER_SKIP_VERSION = "disclaimer_skip_version";
    private EditText urlInput;
    private TextView autoGwBtn;
    private final java.util.Map<String, TextView> carrierChips = new java.util.HashMap<>();
    private final java.util.Map<Long, TextView> intervalChips = new java.util.HashMap<>();
    private final java.util.Map<String, TextView> protoChips = new java.util.HashMap<>();
    private Switch swEnabled, swFollowWifi, swHideOffline, swAutoStart;
    private LinearLayout customPanel;
    private EditText etCustomName, etCustomShort, etCustomMcc, etCustomMnc;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            ui.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = SignalBridgeService.prefs(this);
        outFile = new File(getExternalFilesDir(null), "fake_sim2.json");

        dark = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        setupPalette();

        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        int flags = w.getDecorView().getSystemUiVisibility();
        if (Build.VERSION.SDK_INT >= 26) {
            if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (Build.VERSION.SDK_INT >= 27) {
            if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(flags);

        try {
            versionName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            versionName = "0.0.0";
        }

        setContentView(buildRoot());
        ui.postDelayed(this::showDisclaimerIfNeeded, 350);
    }

    /** 进入应用时弹出兼容性提示：仅在中兴 U30 Pro 上实测，其它机型/设备请自测。 */
    private void showDisclaimerIfNeeded() {
        if (isFinishing()) return;
        // 同一个版本点过「不再提示」才跳过；升级版本后会再次提醒
        if (versionName.equals(sp.getString(KEY_DISCLAIMER_SKIP_VERSION, ""))) return;
        showDisclaimerDialog(true);
    }

    private void showDisclaimerDialog(boolean withSkip) {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("兼容性提示")
                .setMessage("本模块目前仅在中兴 U30 Pro（原厂固件）+ 澎湃 OS 4 上完成实机测试。\n\n"
                        + "其它随身 WiFi 设备（华为、TP-Link、刷了 OpenWrt 的设备等）与其它机型、系统版本均为理论兼容，未经验证，请自行测试；"
                        + "遇到不工作的情况可查看下方「运行状态」与 GitHub 说明。\n\n"
                        + "本模块只修改状态栏显示与系统 API，不提供真实通话、短信或蜂窝数据。")
                .setPositiveButton("我知道了", (d, w) -> d.dismiss())
                .setCancelable(true);
        if (withSkip) {
            b.setNeutralButton("不再提示", (d, w) -> {
                sp.edit().putString(KEY_DISCLAIMER_SKIP_VERSION, versionName).apply();
                d.dismiss();
            });
        }
        b.show();
    }

    private void setupPalette() {
        if (dark) {
            cBg = 0xFF000000;
            cCard = 0xFF1C1C1E;
            cCard2 = 0xFF2C2C2E;
            cText = 0xFFF5F5F7;
            cSub = 0xFF98989E;
            cDivider = 0xFF2C2C2E;
            cAccent = 0xFF4C9AFF;
            cOnAccent = 0xFFFFFFFF;
        } else {
            cBg = 0xFFF2F3F5;
            cCard = 0xFFFFFFFF;
            cCard2 = 0xFFF3F4F6;
            cText = 0xFF1B1B1B;
            cSub = 0xFF8A8A8E;
            cDivider = 0xFFEEEEF0;
            cAccent = ACCENT;
            cOnAccent = 0xFFFFFFFF;
        }
    }

    // ================= 布局 =================

    private View buildRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(cBg);
        int pad = dp(20);
        root.setPadding(pad, dp(16), pad, dp(40));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            v.setPadding(pad, top + dp(16), pad, dp(40));
            return insets;
        });

        // ---- 标题 ----
        TextView title = new TextView(this);
        title.setText("随身 WiFi 信号映射");
        title.setTextColor(cText);
        title.setTextSize(28f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("把随身 WiFi（中兴 U30 Pro、华为等）的网络信号显示成手机卡2 · HyperOS 4 / LSPosed");
        subtitle.setTextColor(cSub);
        subtitle.setTextSize(13f);
        subtitle.setPadding(0, dp(6), 0, dp(12));
        root.addView(subtitle);

        // ---- 兼容性提示条（仅 U30 Pro 实测） ----
        LinearLayout warn = new LinearLayout(this);
        warn.setOrientation(LinearLayout.VERTICAL);
        warn.setBackground(round(dark ? 0x33FF9F0A : 0x1AFF9F0A, dp(16)));
        warn.setPadding(dp(14), dp(11), dp(14), dp(11));
        TextView warnTitle = new TextView(this);
        warnTitle.setText("兼容性提示 · 点击查看详情");
        warnTitle.setTextColor(ORANGE);
        warnTitle.setTextSize(13f);
        warnTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        warn.addView(warnTitle);
        TextView warnBody = new TextView(this);
        warnBody.setText("仅在中兴 U30 Pro（原厂固件）上完成实机测试。其它随身 WiFi 设备与其它机型/系统版本请自行测试，不保证可用。");
        warnBody.setTextColor(cText);
        warnBody.setTextSize(12f);
        warnBody.setLineSpacing(dp(2), 1f);
        warnBody.setPadding(0, dp(3), 0, 0);
        warn.addView(warnBody);
        warn.setClickable(true);
        warn.setOnClickListener(v -> {
            if (!isFinishing()) showDisclaimerDialog(false);
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = dp(18);
        root.addView(warn, wlp);

        // ---- 顶部状态卡 ----
        LinearLayout hero = card();
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));

        barsView = new SignalBarsView(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(44), dp(36));
        hero.addView(barsView, blp);

        LinearLayout heroCol = new LinearLayout(this);
        heroCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = dp(14);
        hero.addView(heroCol, clp);

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        heroCarrier = new TextView(this);
        heroCarrier.setTextColor(cText);
        heroCarrier.setTextSize(20f);
        heroCarrier.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameRow.addView(heroCarrier);

        heroNet = new TextView(this);
        heroNet.setText("5G");
        heroNet.setTextColor(cAccent);
        heroNet.setTextSize(11f);
        heroNet.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        heroNet.setPadding(dp(7), dp(2), dp(7), dp(2));
        heroNet.setBackground(round(dark ? 0x334C9AFF : 0x1F3482FF, dp(6)));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.leftMargin = dp(8);
        nameRow.addView(heroNet, nlp);

        heroCol.addView(nameRow);

        heroSub = new TextView(this);
        heroSub.setTextColor(cSub);
        heroSub.setTextSize(12f);
        heroSub.setPadding(0, dp(4), 0, 0);
        heroCol.addView(heroSub);

        heroPill = new TextView(this);
        heroPill.setTextSize(12f);
        heroPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        heroPill.setPadding(dp(12), dp(6), dp(12), dp(6));
        hero.addView(heroPill);

        root.addView(hero);

        // ---- 桥接开关卡片 ----
        addSection(root, "卡2 显示");
        LinearLayout c1 = card();

        swEnabled = addSwitchRow(c1, "启用卡2 伪装", "关闭后状态栏恢复为只有真实 SIM 卡", false,
                (btn, checked) -> {
                    try {
                        FakeConfig cfg = FakeConfig.loadFrom(outFile);
                        cfg.enabled = checked;
                        FakeConfig.writeTo(outFile, cfg);
                    } catch (Throwable t) {
                        toast("写入失败: " + t.getMessage());
                    }
                });

        addDivider(c1);

        // 运营商预设
        LinearLayout carrierBox = new LinearLayout(this);
        carrierBox.setOrientation(LinearLayout.VERTICAL);
        carrierBox.setPadding(dp(16), dp(14), dp(16), dp(12));
        TextView ct = new TextView(this);
        ct.setText("运营商预设");
        ct.setTextColor(cText);
        ct.setTextSize(15f);
        carrierBox.addView(ct);
        TextView cs = new TextView(this);
        cs.setText("随身 WiFi 换卡时，桥接会根据接口自动切换；也可手动指定");
        cs.setTextColor(cSub);
        cs.setTextSize(12f);
        cs.setPadding(0, dp(3), 0, dp(10));
        carrierBox.addView(cs);

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        addCarrierChip(chipRow, "中国移动", FakeConfig.CARRIER_CMCC);
        addCarrierChip(chipRow, "中国联通", FakeConfig.CARRIER_CUCC);
        addCarrierChip(chipRow, "中国电信", FakeConfig.CARRIER_CTCC);
        addCarrierChip(chipRow, "中国广电", FakeConfig.CARRIER_CBN);
        addCarrierChip(chipRow, "自定义", FakeConfig.CARRIER_CUSTOM);
        carrierBox.addView(chipRow);

        // 自定义运营商面板（境外卡 / 虚拟运营商）
        customPanel = new LinearLayout(this);
        customPanel.setOrientation(LinearLayout.VERTICAL);
        customPanel.setPadding(0, dp(12), 0, 0);
        customPanel.setVisibility(View.GONE);

        LinearLayout crow1 = new LinearLayout(this);
        crow1.setOrientation(LinearLayout.HORIZONTAL);
        etCustomName = miniInput("运营商名称，如 Vodafone", 1.4f);
        etCustomShort = miniInput("简称，如 VF", 1f);
        crow1.addView(etCustomName, miniLp(1.4f, dp(6)));
        crow1.addView(etCustomShort, miniLp(1f, 0));
        customPanel.addView(crow1);

        LinearLayout crow2 = new LinearLayout(this);
        crow2.setOrientation(LinearLayout.HORIZONTAL);
        crow2.setPadding(0, dp(8), 0, 0);
        etCustomMcc = miniInput("MCC，如 460", 1f);
        etCustomMcc.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCustomMnc = miniInput("MNC，如 00", 1f);
        etCustomMnc.setInputType(InputType.TYPE_CLASS_NUMBER);
        crow2.addView(etCustomMcc, miniLp(1f, dp(6)));
        crow2.addView(etCustomMnc, miniLp(1f, 0));
        customPanel.addView(crow2);

        TextView applyCustom = new TextView(this);
        applyCustom.setText("应用自定义运营商");
        applyCustom.setTextColor(cAccent);
        applyCustom.setTextSize(13f);
        applyCustom.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        applyCustom.setPadding(0, dp(12), 0, dp(2));
        applyCustom.setOnClickListener(v -> applyCustomCarrier());
        customPanel.addView(applyCustom);

        carrierBox.addView(customPanel);
        c1.addView(carrierBox);

        root.addView(c1);

        // ---- 连接设置卡片 ----
        addSection(root, "随身 WiFi 连接");
        LinearLayout c2 = card();

        swFollowWifi = addSwitchRow(c2, "跟随 WiFi / 设备状态", "未连 WiFi 或随身 WiFi 不可达时，卡2 立即显示无服务", true, null);
        swFollowWifi.setOnCheckedChangeListener((b, c) -> sp.edit().putBoolean(SignalBridgeService.KEY_FOLLOW_WIFI, c).apply());
        addDivider(c2);

        swHideOffline = addSwitchRow(c2, "断连时隐藏卡2（像未插卡）", "断开 WiFi 或随身 WiFi 不可达时直接去掉第二组信号，不显示无服务", true, null);
        swHideOffline.setOnCheckedChangeListener((b, c) -> setHideWhenOffline(c));
        addDivider(c2);

        // 设备协议
        LinearLayout protoBox = new LinearLayout(this);
        protoBox.setOrientation(LinearLayout.VERTICAL);
        protoBox.setPadding(dp(16), dp(14), dp(16), dp(12));
        TextView pt = new TextView(this);
        pt.setText("设备类型 / 接口协议");
        pt.setTextColor(cText);
        pt.setTextSize(15f);
        protoBox.addView(pt);
        TextView ps = new TextView(this);
        ps.setText("默认自动识别；识别不到时可手动指定（华为设备需免登录固件才可直读）");
        ps.setTextColor(cSub);
        ps.setTextSize(12f);
        ps.setPadding(0, dp(3), 0, dp(10));
        protoBox.addView(ps);
        LinearLayout protoRow = new LinearLayout(this);
        protoRow.setOrientation(LinearLayout.HORIZONTAL);
        addProtoChip(protoRow, "自动识别", MifiClient.PROTO_AUTO);
        addProtoChip(protoRow, "中兴 goform", MifiClient.PROTO_ZTE);
        addProtoChip(protoRow, "华为 HiLink", MifiClient.PROTO_HUAWEI);
        addProtoChip(protoRow, "通用接口", MifiClient.PROTO_GENERIC);
        protoBox.addView(protoRow);
        c2.addView(protoBox);
        addDivider(c2);

        // 轮询间隔
        LinearLayout intBox = new LinearLayout(this);
        intBox.setOrientation(LinearLayout.VERTICAL);
        intBox.setPadding(dp(16), dp(14), dp(16), dp(12));
        TextView it = new TextView(this);
        it.setText("轮询间隔");
        it.setTextColor(cText);
        it.setTextSize(15f);
        intBox.addView(it);
        LinearLayout intRow = new LinearLayout(this);
        intRow.setOrientation(LinearLayout.HORIZONTAL);
        intRow.setPadding(0, dp(10), 0, 0);
        addIntervalChip(intRow, "1 秒", 1000L);
        addIntervalChip(intRow, "2 秒", 2000L);
        addIntervalChip(intRow, "5 秒", 5000L);
        intBox.addView(intRow);
        c2.addView(intBox);
        addDivider(c2);

        // 地址
        LinearLayout urlBox = new LinearLayout(this);
        urlBox.setOrientation(LinearLayout.VERTICAL);
        urlBox.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView ut = new TextView(this);
        ut.setText("设备地址 / 接口 URL");
        ut.setTextColor(cText);
        ut.setTextSize(15f);
        urlBox.addView(ut);
        TextView us = new TextView(this);
        us.setText("手机先连上随身 WiFi 的热点。留空自动探测当前网关与常见管理地址（192.168.0.1 / 192.168.8.1 / 192.168.1.1 等）；也可填 IP 或完整 URL");
        us.setTextColor(cSub);
        us.setTextSize(12f);
        us.setPadding(0, dp(3), 0, dp(8));
        us.setLineSpacing(dp(2), 1f);
        urlBox.addView(us);

        urlInput = new EditText(this);
        urlInput.setTextColor(cText);
        urlInput.setHintTextColor(cSub);
        urlInput.setTextSize(13f);
        urlInput.setHint("留空自动识别，或填 192.168.8.1 / http://…");
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setSingleLine(true);
        urlInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        urlInput.setBackground(round(cCard2, dp(12)));
        urlInput.setText(sp.getString(SignalBridgeService.KEY_URL, ""));
        urlBox.addView(urlInput);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(10), 0, 0);

        autoGwBtn = new TextView(this);
        autoGwBtn.setText("填入当前网关");
        autoGwBtn.setTextColor(cAccent);
        autoGwBtn.setTextSize(13f);
        autoGwBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        autoGwBtn.setPadding(0, dp(6), dp(18), dp(6));
        autoGwBtn.setClickable(true);
        autoGwBtn.setOnClickListener(v -> {
            String gw = NetUtil.gatewayIp(this);
            if (gw == null) {
                toast("当前未获取到网关，请确认已连接 WiFi");
            } else {
                urlInput.setText(gw);
                toast("已填入当前网关 " + gw);
            }
        });
        btnRow.addView(autoGwBtn);

        detectBtn = new TextView(this);
        detectBtn.setText("检测设备");
        detectBtn.setTextColor(cAccent);
        detectBtn.setTextSize(13f);
        detectBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        detectBtn.setPadding(0, dp(6), 0, dp(6));
        detectBtn.setClickable(true);
        detectBtn.setOnClickListener(v -> startDetect());
        btnRow.addView(detectBtn);
        urlBox.addView(btnRow);

        detectLine = new TextView(this);
        detectLine.setTextColor(cSub);
        detectLine.setTextSize(12f);
        detectLine.setPadding(0, dp(4), 0, 0);
        detectLine.setLineSpacing(dp(2), 1f);
        detectLine.setVisibility(View.GONE);
        urlBox.addView(detectLine);

        c2.addView(urlBox);
        addDivider(c2);

        swAutoStart = addSwitchRow(c2, "开机自启桥接", "开机后自动恢复卡2 信号同步", false, null);
        swAutoStart.setOnCheckedChangeListener((b, c) -> sp.edit().putBoolean(SignalBridgeService.KEY_AUTO_START, c).apply());
        addDivider(c2);

        // 电池优化
        LinearLayout batRow = new LinearLayout(this);
        batRow.setOrientation(LinearLayout.HORIZONTAL);
        batRow.setGravity(Gravity.CENTER_VERTICAL);
        batRow.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout batCol = new LinearLayout(this);
        batCol.setOrientation(LinearLayout.VERTICAL);
        TextView bt = new TextView(this);
        bt.setText("后台保活");
        bt.setTextColor(cText);
        bt.setTextSize(15f);
        batCol.addView(bt);
        TextView bs = new TextView(this);
        bs.setText("将本应用加入电池优化白名单，防止桥接被系统清理");
        bs.setTextColor(cSub);
        bs.setTextSize(12f);
        bs.setPadding(0, dp(3), 0, 0);
        batCol.addView(bs);
        batRow.addView(batCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView batBtn = new TextView(this);
        batBtn.setText("去设置");
        batBtn.setTextColor(cAccent);
        batBtn.setTextSize(13f);
        batBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        batBtn.setPadding(dp(10), dp(6), 0, dp(6));
        batBtn.setOnClickListener(v -> openBatterySettings());
        batRow.addView(batBtn);
        c2.addView(batRow);

        root.addView(c2);

        // ---- 主按钮 ----
        bridgeBtn = new TextView(this);
        bridgeBtn.setTextSize(16f);
        bridgeBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        bridgeBtn.setGravity(Gravity.CENTER);
        bridgeBtn.setPadding(0, dp(15), 0, dp(15));
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp2.topMargin = dp(22);
        bridgeBtn.setClickable(true);
        bridgeBtn.setOnClickListener(v -> toggleBridge());
        root.addView(bridgeBtn, blp2);

        // ---- 运行状态卡片 ----
        addSection(root, "运行状态");
        LinearLayout c3 = card();
        LinearLayout stBox = new LinearLayout(this);
        stBox.setOrientation(LinearLayout.VERTICAL);
        stBox.setPadding(dp(16), dp(14), dp(16), dp(14));

        statusLine = new TextView(this);
        statusLine.setTextColor(cText);
        statusLine.setTextSize(13f);
        statusLine.setLineSpacing(dp(3), 1f);
        stBox.addView(statusLine);

        rawLine = new TextView(this);
        rawLine.setTextColor(cSub);
        rawLine.setTextSize(11f);
        rawLine.setTypeface(Typeface.MONOSPACE);
        rawLine.setPadding(0, dp(8), 0, 0);
        stBox.addView(rawLine);

        pathLine = new TextView(this);
        pathLine.setTextColor(cSub);
        pathLine.setTextSize(11f);
        pathLine.setPadding(0, dp(8), 0, 0);
        stBox.addView(pathLine);

        c3.addView(stBox);
        root.addView(c3);

        // ---- 关于与更新卡片 ----
        addSection(root, "关于与更新");
        LinearLayout c4 = card();

        LinearLayout verRow = new LinearLayout(this);
        verRow.setOrientation(LinearLayout.HORIZONTAL);
        verRow.setGravity(Gravity.CENTER_VERTICAL);
        verRow.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout verCol = new LinearLayout(this);
        verCol.setOrientation(LinearLayout.VERTICAL);
        TextView vt = new TextView(this);
        vt.setText("当前版本 " + versionName);
        vt.setTextColor(cText);
        vt.setTextSize(15f);
        verCol.addView(vt);
        TextView vs = new TextView(this);
        vs.setText("从 GitHub Release 检查最新版本");
        vs.setTextColor(cSub);
        vs.setTextSize(12f);
        vs.setPadding(0, dp(2), 0, 0);
        verCol.addView(vs);
        verRow.addView(verCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updateBtn = new TextView(this);
        updateBtn.setText("检查更新");
        updateBtn.setTextColor(cAccent);
        updateBtn.setTextSize(13f);
        updateBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        updateBtn.setPadding(dp(12), dp(8), 0, dp(8));
        updateBtn.setClickable(true);
        updateBtn.setOnClickListener(v -> checkUpdate());
        verRow.addView(updateBtn);
        c4.addView(verRow);

        updateLine = new TextView(this);
        updateLine.setTextColor(cSub);
        updateLine.setTextSize(12f);
        updateLine.setPadding(dp(16), 0, dp(16), dp(10));
        updateLine.setLineSpacing(dp(2), 1f);
        updateLine.setVisibility(View.GONE);
        c4.addView(updateLine);
        addDivider(c4);

        LinearLayout ghRow = new LinearLayout(this);
        ghRow.setOrientation(LinearLayout.HORIZONTAL);
        ghRow.setGravity(Gravity.CENTER_VERTICAL);
        ghRow.setPadding(dp(16), dp(12), dp(16), dp(12));
        ghRow.setClickable(true);
        LinearLayout ghCol = new LinearLayout(this);
        ghCol.setOrientation(LinearLayout.VERTICAL);
        TextView gt = new TextView(this);
        gt.setText("GitHub 仓库 / Release");
        gt.setTextColor(cText);
        gt.setTextSize(15f);
        ghCol.addView(gt);
        TextView gs = new TextView(this);
        gs.setText("github.com/" + UpdateChecker.REPO);
        gs.setTextColor(cSub);
        gs.setTextSize(12f);
        gs.setPadding(0, dp(2), 0, 0);
        ghCol.addView(gs);
        ghRow.addView(ghCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView goBtn = new TextView(this);
        goBtn.setText("打开");
        goBtn.setTextColor(cAccent);
        goBtn.setTextSize(13f);
        goBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        goBtn.setPadding(dp(12), dp(8), 0, dp(8));
        ghRow.addView(goBtn);
        ghRow.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.RELEASES_URL)));
            } catch (Throwable t) {
                toast("无法打开浏览器：" + t.getMessage());
            }
        });
        c4.addView(ghRow);

        root.addView(c4);

        // 底部说明
        TextView foot = new TextView(this);
        foot.setText("说明：本模块仅在中兴 U30 Pro 上实测，其它机型与设备请自测；只修改系统显示与 API 返回值，不提供真实通话、短信或蜂窝数据，数据仍走 WiFi。");
        foot.setTextColor(cSub);
        foot.setTextSize(11f);
        foot.setPadding(dp(4), dp(16), dp(4), 0);
        root.addView(foot);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(cBg);
        sv.setFillViewport(true);
        sv.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    // ================= 组件辅助 =================

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(cCard, dp(22)));
        c.setElevation(dp(1));
        return c;
    }

    private void addSection(LinearLayout root, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(cSub);
        t.setTextSize(13f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setPadding(dp(6), dp(22), 0, dp(8));
        root.addView(t);
    }

    private void addDivider(LinearLayout parent) {
        View v = new View(this);
        v.setBackgroundColor(cDivider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        lp.leftMargin = dp(16);
        parent.addView(v, lp);
    }

    private Switch addSwitchRow(LinearLayout parent, String title, String desc, boolean defVal,
                                CompoundButton.OnCheckedChangeListener extra) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(cText);
        t.setTextSize(15f);
        col.addView(t);
        if (desc != null && !desc.isEmpty()) {
            TextView d = new TextView(this);
            d.setText(desc);
            d.setTextColor(cSub);
            d.setTextSize(12f);
            d.setPadding(0, dp(2), 0, 0);
            col.addView(d);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(defVal);
        if (extra != null) sw.setOnCheckedChangeListener(extra);
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        sw.setThumbTintList(new ColorStateList(states, new int[]{cOnAccent, 0xFFFFFFFF}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{cAccent, dark ? 0xFF3A3A3C : 0xFFD9D9DE}));
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    private void addCarrierChip(LinearLayout row, String label, String key) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(13f);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(6), dp(9), dp(6), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(6);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> {
            if (FakeConfig.CARRIER_CUSTOM.equals(key)) {
                customPanel.setVisibility(customPanel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                if (customPanel.getVisibility() == View.VISIBLE) prefillCustom();
                return;
            }
            try {
                FakeConfig cfg = FakeConfig.loadFrom(outFile);
                cfg.applyCarrier(key);
                FakeConfig.writeTo(outFile, cfg);
                refresh();
                toast("卡2 已切换为 " + cfg.carrierName);
            } catch (Throwable t) {
                toast("写入失败: " + t.getMessage());
            }
        });
        carrierChips.put(key, chip);
        row.addView(chip);
    }

    private void addIntervalChip(LinearLayout row, String label, long ms) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(13f);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(0, dp(8), 0, dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(8);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> {
            sp.edit().putLong(SignalBridgeService.KEY_INTERVAL, ms).apply();
            refresh();
        });
        intervalChips.put(ms, chip);
        row.addView(chip);
    }

    private void addProtoChip(LinearLayout row, String label, String key) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(11.5f);
        chip.setSingleLine(true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(1), dp(8), dp(1), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(5);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> {
            sp.edit().putString(SignalBridgeService.KEY_PROTOCOL, key).apply();
            refresh();
        });
        protoChips.put(key, chip);
        row.addView(chip);
    }

    /** 检测设备：在工作线程里探测当前网关/常见管理地址/所填 URL，结果写回 detectLine。 */
    private void startDetect() {
        if (detectBtn == null) return;
        final String target = urlInput.getText().toString().trim();
        final String proto = sp.getString(SignalBridgeService.KEY_PROTOCOL, MifiClient.PROTO_AUTO);
        final String gw = NetUtil.gatewayIp(this);
        detectBtn.setEnabled(false);
        detectLine.setVisibility(View.VISIBLE);
        detectLine.setText("正在检测…（依次探测当前网关与常见管理地址，最多十几秒）");
        new Thread(() -> {
            MifiClient.Sample res;
            try {
                res = MifiClient.probe(target, proto, gw);
            } catch (Throwable t) {
                res = null;
            }
            final MifiClient.Sample r = res;
            ui.post(() -> {
                if (isFinishing()) return;
                detectBtn.setEnabled(true);
                if (r != null && r.ok) {
                    String msg = "检测成功：" + MifiClient.labelOf(r.protocol) + " @ " + r.host
                            + " · " + (r.providerName != null ? r.providerName : "运营商未知")
                            + " · " + r.level + "/4 格"
                            + (r.rsrp != 0 ? " · RSRP " + r.rsrp + " dBm" : "")
                            + (r.networkType != null ? " · " + r.networkType : "");
                    detectLine.setText(msg);
                    toast("检测成功，可开始桥接");
                } else {
                    String raw = r == null ? "检测异常" : r.raw;
                    detectLine.setText("未检测到可用设备：" + raw
                            + "\n请确认手机已连上随身 WiFi 热点；仍不行可把设备后台地址或接口 URL 填到上方，并手动选择协议。");
                    toast("未检测到设备");
                }
            });
        }, "FakeSim2Detect").start();
    }

    /** 检查 GitHub Release 最新版本（工作线程请求，结果更新 updateLine 并弹窗）。 */
    private void checkUpdate() {
        if (updateBtn == null || !updateBtn.isEnabled()) return;
        updateBtn.setEnabled(false);
        updateLine.setVisibility(View.VISIBLE);
        updateLine.setTextColor(cSub);
        updateLine.setText("正在检查 GitHub Release…");
        new Thread(() -> {
            UpdateChecker.Result r = UpdateChecker.latest();
            ui.post(() -> {
                if (isFinishing()) return;
                updateBtn.setEnabled(true);
                if (r == null || !r.ok) {
                    updateLine.setTextColor(ORANGE);
                    updateLine.setText("检查失败：" + (r != null && r.error != null ? r.error : "网络异常")
                            + "\n可点击下方 GitHub 仓库手动查看 Release。");
                    toast("检查更新失败，请检查网络");
                    return;
                }
                String shown = UpdateChecker.displayVersion(r.tag);
                if (UpdateChecker.isNewer(r.tag, versionName)) {
                    updateLine.setTextColor(cAccent);
                    updateLine.setText("发现新版本 " + shown + "（当前 " + versionName + "）");
                    showUpdateDialog(r);
                } else {
                    updateLine.setTextColor(GREEN);
                    updateLine.setText("已是最新版本（当前 " + versionName + "，GitHub 最新 " + shown + "）");
                    toast("已是最新版本");
                }
            });
        }, "FakeSim2Update").start();
    }

    private void showUpdateDialog(UpdateChecker.Result r) {
        String target = (r.apkUrl != null && !r.apkUrl.isEmpty()) ? r.apkUrl : r.pageUrl;
        String shown = UpdateChecker.displayVersion(r.tag);
        new AlertDialog.Builder(this)
                .setTitle("发现新版本 " + shown)
                .setMessage("当前版本：" + versionName + "\n最新版本：" + shown + "\n\n是否前往 GitHub Release 下载更新？")
                .setPositiveButton("去下载", (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(target)));
                    } catch (Throwable t) {
                        toast("无法打开浏览器：" + t.getMessage());
                    }
                })
                .setNegativeButton("稍后", (d, w) -> d.dismiss())
                .show();
    }

    private EditText miniInput(String hint, float weight) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(cText);
        e.setHintTextColor(cSub);
        e.setTextSize(13f);
        e.setSingleLine(true);
        e.setPadding(dp(12), dp(9), dp(12), dp(9));
        e.setBackground(round(cCard2, dp(12)));
        return e;
    }

    private LinearLayout.LayoutParams miniLp(float weight, int rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        lp.rightMargin = rightMargin;
        return lp;
    }

    private void prefillCustom() {
        try {
            FakeConfig cfg = FakeConfig.loadFrom(outFile);
            if (FakeConfig.CARRIER_CUSTOM.equals(cfg.carrierKey) || cfg.carrierName != null) {
                if (etCustomName.getText().toString().isEmpty()) etCustomName.setText(cfg.carrierName);
                if (etCustomShort.getText().toString().isEmpty()) etCustomShort.setText(cfg.operatorAlphaShort);
                if (etCustomMcc.getText().toString().isEmpty()) etCustomMcc.setText(String.valueOf(cfg.mcc));
                if (etCustomMnc.getText().toString().isEmpty()) etCustomMnc.setText(String.valueOf(cfg.mnc));
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyCustomCarrier() {
        String name = etCustomName.getText().toString().trim();
        if (name.isEmpty()) {
            toast("请填写运营商名称");
            return;
        }
        String shortName = etCustomShort.getText().toString().trim();
        int mcc = parseInt(etCustomMcc.getText().toString(), 460);
        int mnc = parseInt(etCustomMnc.getText().toString(), 0);
        try {
            FakeConfig cfg = FakeConfig.loadFrom(outFile);
            cfg.applyCustom(name, shortName, mcc, mnc);
            FakeConfig.writeTo(outFile, cfg);
            refresh();
            toast("卡2 已切换为 " + cfg.carrierName + " (" + cfg.mcc + String.format("%02d", cfg.mnc) + ")");
        } catch (Throwable t) {
            toast("写入失败: " + t.getMessage());
        }
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return def;
        }
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setTextColor(selected ? cOnAccent : cText);
        chip.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        chip.setBackground(round(selected ? cAccent : cCard2, dp(12)));
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    // ================= 交互与刷新 =================

    private void toggleBridge() {
        Log.i("FakeSim2UI", "toggleBridge clicked, running=" + SignalBridgeService.running);
        if (SignalBridgeService.running) {
            stopService(new Intent(this, SignalBridgeService.class));
            SignalBridgeService.running = false;
            toast("桥接已停止");
            refresh();
            return;
        }
        sp.edit()
                .putString(SignalBridgeService.KEY_URL, urlInput.getText().toString().trim())
                .putBoolean(SignalBridgeService.KEY_FOLLOW_WIFI, swFollowWifi.isChecked())
                .putBoolean(SignalBridgeService.KEY_HIDE_OFFLINE, swHideOffline.isChecked())
                .putBoolean(SignalBridgeService.KEY_AUTO_START, swAutoStart.isChecked())
                .apply();
        try {
            FakeConfig cfg = FakeConfig.loadFrom(outFile);
            cfg.enabled = swEnabled.isChecked();
            FakeConfig.writeTo(outFile, cfg);
        } catch (Throwable ignored) {
        }
        Intent i = new Intent(this, SignalBridgeService.class);
        i.putExtra(SignalBridgeService.EXTRA_URL, urlInput.getText().toString().trim());
        startForegroundService(i);
        toast("桥接已启动");
        ui.postDelayed(this::refresh, 400);
    }

    /** 开关“断连时隐藏卡2”：写偏好 + 立即更新配置（私有文件与公共副本），模块 1 秒内生效。 */
    private void setHideWhenOffline(boolean hide) {
        sp.edit().putBoolean(SignalBridgeService.KEY_HIDE_OFFLINE, hide).apply();
        Log.i("FakeSim2UI", "hideWhenOffline=" + hide + " prefs=" + sp.getAll() + " dataDir=" + getDataDir());
        try {
            FakeConfig cfg = FakeConfig.loadFrom(outFile);
            cfg.hideWhenOffline = hide;
            FakeConfig.writeTo(outFile, cfg);
            SignalBridgeService.writePublicCopy(this, cfg);
            lastSig = null;
            refresh();
        } catch (Throwable t) {
            toast("写入失败: " + t.getMessage());
        }
    }

    private void openBatterySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable ignored) {
                toast("无法打开电池优化设置");
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.removeCallbacks(ticker);
        ui.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(ticker);
    }

    private String lastSig = null;

    private void refresh() {
        FakeConfig cfg;
        try {
            cfg = FakeConfig.loadFrom(outFile);
            if (!outFile.isFile()) {
                // 还没有配置文件时，展示内置默认
                cfg = new FakeConfig();
            }
        } catch (Throwable t) {
            cfg = new FakeConfig();
        }
        boolean runningNow = SignalBridgeService.running;
        String sig = cfg.enabled + "|" + cfg.online + "|" + cfg.carrierKey + "|" + cfg.carrierName
                + "|" + cfg.mcc + "|" + cfg.mnc + "|" + cfg.signalLevel + "|" + cfg.networkType
                + "|" + cfg.fakeSlotIndex + "|" + cfg.fakeSubId + "|" + runningNow
                + "|" + SignalBridgeService.lastOk + "|" + SignalBridgeService.lastStatus
                + "|" + SignalBridgeService.lastRaw
                + "|" + sp.getBoolean(SignalBridgeService.KEY_FOLLOW_WIFI, true)
                + "|" + sp.getBoolean(SignalBridgeService.KEY_HIDE_OFFLINE, true)
                + "|" + cfg.hideWhenOffline
                + "|" + sp.getBoolean(SignalBridgeService.KEY_AUTO_START, false)
                + "|" + sp.getString(SignalBridgeService.KEY_PROTOCOL, MifiClient.PROTO_AUTO)
                + "|" + sp.getLong(SignalBridgeService.KEY_INTERVAL, SignalBridgeService.DEFAULT_INTERVAL_MS)
                + "|" + NetUtil.isWifiConnected(this) + "|" + NetUtil.gatewayIp(this);
        if (sig.equals(lastSig)) return;
        lastSig = sig;

        if (swEnabled != null) swEnabled.setChecked(cfg.enabled);
        if (swFollowWifi != null) swFollowWifi.setChecked(sp.getBoolean(SignalBridgeService.KEY_FOLLOW_WIFI, true));
        if (swHideOffline != null) swHideOffline.setChecked(sp.getBoolean(SignalBridgeService.KEY_HIDE_OFFLINE, cfg.hideWhenOffline));
        if (swAutoStart != null) swAutoStart.setChecked(sp.getBoolean(SignalBridgeService.KEY_AUTO_START, false));

        // 顶部卡片
        heroCarrier.setText(cfg.carrierName);
        heroSub.setText("卡2 · 槽位 " + cfg.fakeSlotIndex + " · subId " + cfg.fakeSubId
                + (cfg.online ? " · 信号 " + cfg.signalLevel + "/4"
                : (cfg.hideWhenOffline ? " · 已隐藏（像未插卡）" : " · 无服务")));
        boolean is5g = "NR".equalsIgnoreCase(cfg.networkType);
        heroNet.setVisibility(is5g ? View.VISIBLE : View.GONE);
        heroNet.setText("5G");
        barsView.setLevel(cfg.online ? cfg.signalLevel : 0, cfg.enabled ? cAccent : cSub, cCard2, dark);

        boolean running = SignalBridgeService.running;
        boolean online = running && SignalBridgeService.lastOk;
        if (!running) {
            pill("未启动", cSub, dark ? 0x22FFFFFF : 0x14000000);
        } else if (online) {
            pill("在线", GREEN, 0x2234C759);
        } else if (cfg.hideWhenOffline) {
            pill("已隐藏", cSub, dark ? 0x22FFFFFF : 0x14000000);
        } else {
            pill("无服务", ORANGE, 0x22FF9F0A);
        }

        // 运营商 chip
        for (java.util.Map.Entry<String, TextView> e : carrierChips.entrySet()) {
            styleChip(e.getValue(), e.getKey().equals(cfg.carrierKey));
        }
        if (customPanel != null && FakeConfig.CARRIER_CUSTOM.equals(cfg.carrierKey)
                && customPanel.getVisibility() != View.VISIBLE) {
            customPanel.setVisibility(View.VISIBLE);
            prefillCustom();
        }
        long curInterval = sp.getLong(SignalBridgeService.KEY_INTERVAL, SignalBridgeService.DEFAULT_INTERVAL_MS);
        for (java.util.Map.Entry<Long, TextView> e : intervalChips.entrySet()) {
            styleChip(e.getValue(), e.getKey() == curInterval);
        }
        String curProto = sp.getString(SignalBridgeService.KEY_PROTOCOL, MifiClient.PROTO_AUTO);
        for (java.util.Map.Entry<String, TextView> e : protoChips.entrySet()) {
            styleChip(e.getValue(), e.getKey().equals(curProto));
        }

        // 主按钮
        if (running) {
            bridgeBtn.setText("停止桥接");
            bridgeBtn.setTextColor(cAccent);
            bridgeBtn.setBackground(round(dark ? cCard2 : 0xFFE8EEF9, dp(26)));
        } else {
            bridgeBtn.setText("开始桥接");
            bridgeBtn.setTextColor(cOnAccent);
            bridgeBtn.setBackground(round(cAccent, dp(26)));
        }

        // 状态
        StringBuilder sb = new StringBuilder();
        sb.append("桥接服务：").append(running ? "运行中" : "未运行").append("\n");
        sb.append("当前结果：").append(SignalBridgeService.lastStatus).append("\n");
        String gw = NetUtil.gatewayIp(this);
        sb.append("WiFi：").append(NetUtil.isWifiConnected(this) ? "已连接" : "未连接");
        if (gw != null) sb.append("，网关 ").append(gw);
        statusLine.setText(sb.toString());

        String raw = SignalBridgeService.lastRaw;
        rawLine.setVisibility(raw == null || raw.isEmpty() ? View.GONE : View.VISIBLE);
        if (raw != null && !raw.isEmpty()) rawLine.setText(raw);
        pathLine.setText("配置文件：" + outFile.getAbsolutePath());
    }

    private void pill(String text, int color, int bg) {
        heroPill.setText(text);
        heroPill.setTextColor(color);
        heroPill.setBackground(round(bg, dp(14)));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** 四格信号柱，HyperOS 风格圆角柱。 */
    public static class SignalBarsView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int level = 0;
        private int active = 0xFF3482FF;
        private int track = 0xFFE5E5EA;
        private boolean darkBg;

        public SignalBarsView(Context context) {
            super(context);
        }

        public void setLevel(int level, int active, int track, boolean darkBg) {
            this.level = Math.max(0, Math.min(4, level));
            this.active = active;
            this.track = darkBg ? 0xFF3A3A3C : 0xFFE5E5EA;
            this.darkBg = darkBg;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float gap = w * 0.10f;
            float bw = (w - gap * 3) / 4f;
            float radius = bw * 0.42f;
            for (int i = 0; i < 4; i++) {
                float bh = h * (0.34f + 0.22f * i);
                float left = i * (bw + gap);
                float top = h - bh;
                RectF r = new RectF(left, top, left + bw, h);
                p.setColor(i < level ? active : track);
                canvas.drawRoundRect(r, radius, radius, p);
            }
        }
    }
}
