package com.qinwuse.fakesim2.ui;

import com.qinwuse.fakesim2.FakeConfig;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/**
 * 轮询中兴 U30 Pro 的局域网管理接口（ZTE goform）。
 *
 * 已对实机（U30ProV1.0.0B24，PC 端同网段）验证过的返回示例：
 *   GET http://192.168.0.1/goform/goform_get_cmd_process?isTest=false&cmd=...&multi_data=1
 *   {"Z5g_rsrp":"-92","signalbar":5,"network_type":"5G","network_provider":"中国移动",
 *    "sim_iccid":"89860874192570095008","sim_imsi":"460130347295008",
 *    "modem_main_state":"modem_init_complete","ppp_status":"ipv4_ipv6_connected","net_select":"WL_AND_5G"}
 *
 * 其它常见字段（rsrp/sinr/sim_state 等）在这台机器上返回空字符串，所以：
 *   - 信号：优先 Z5g_rsrp（dBm，更细），没有就退回 signalbar（0~5）
 *   - 运营商：network_provider
 *   - ICCID/IMSI：sim_iccid / sim_imsi，直接同步到假卡，换卡后身份也跟着变
 */
public final class ZteClient {

    public static final String DEFAULT_HOST = "192.168.0.1";
    public static final String DEFAULT_URL = urlForHost(DEFAULT_HOST);

    /** 按网关 IP 拼 goform 接口地址。 */
    public static String urlForHost(String host) {
        if (host == null || host.trim().isEmpty()) host = DEFAULT_HOST;
        host = host.trim();
        if (host.startsWith("http://") || host.startsWith("https://")) {
            host = host.substring(host.indexOf("//") + 2);
            int slash = host.indexOf('/');
            if (slash > 0) host = host.substring(0, slash);
        }
        return "http://" + host + "/goform/goform_get_cmd_process?isTest=false&cmd="
                + "Z5g_rsrp,signalbar,network_type,network_provider,"
                + "sim_iccid,sim_imsi,modem_main_state,ppp_status,net_select,plmn,mcc,mnc&multi_data=1";
    }

    /** 从完整 URL 里取 host，用于 Referer。 */
    public static String hostOf(String url) {
        try {
            String h = new URL(url).getHost();
            return h == null || h.isEmpty() ? DEFAULT_HOST : h;
        } catch (Throwable t) {
            return DEFAULT_HOST;
        }
    }

    private ZteClient() {
    }

    public static final class Sample {
        /** 是否拿到了可用的信号值 */
        public final boolean ok;
        /** 0~4 格 */
        public final int level;
        public final int rsrp;
        public final int sinr;
        /** 识别出的运营商预设 key（cmcc/cucc/ctcc/cbn），识别不出为 null */
        public final String carrierKey;
        public final String iccid;
        public final String imsi;
        /** 接口里的网络制式原文，例如 "5G" / "4G" */
        public final String networkType;
        /** 接口原始返回（截断），方便界面调试 */
        public final String raw;
        /** 运营商名称原文（境外卡识别不出预设时用它做自定义名称） */
        public final String providerName;
        /** 接口返回的 MCC/MNC，拿不到为 -1 */
        public final int mcc;
        public final int mnc;

        public Sample(boolean ok, int level, int rsrp, int sinr, String carrierKey,
                      String iccid, String imsi, String networkType, String raw) {
            this(ok, level, rsrp, sinr, carrierKey, iccid, imsi, networkType, raw, null, -1, -1);
        }

        public Sample(boolean ok, int level, int rsrp, int sinr, String carrierKey,
                      String iccid, String imsi, String networkType, String raw,
                      String providerName, int mcc, int mnc) {
            this.ok = ok;
            this.level = level;
            this.rsrp = rsrp;
            this.sinr = sinr;
            this.carrierKey = carrierKey;
            this.iccid = iccid;
            this.imsi = imsi;
            this.networkType = networkType;
            this.raw = raw;
            this.providerName = providerName;
            this.mcc = mcc;
            this.mnc = mnc;
        }
    }

    public static Sample poll(String url) {
        if (url == null || url.trim().isEmpty()) url = DEFAULT_URL;
        HttpURLConnection conn = null;
        String body = "";
        try {
            conn = (HttpURLConnection) new URL(url.trim()).openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Referer", "http://" + hostOf(url.trim()) + "/index.html");
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            if (conn.getResponseCode() != 200) {
                return new Sample(false, 0, 0, 0, null, null, null, null, "HTTP " + conn.getResponseCode());
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            body = sb.toString();

            JSONObject o = new JSONObject(body);

            // 信号格：优先 RSRP（Z5g_rsrp 实测有值），其次 signalbar
            Integer rsrp = findInt(o, "Z5g_rsrp", "rsrp", "RSRP", "nr_rsrp", "lte_rsrp", "rsrp_dbm");
            Integer bar = findInt(o, "signalbar", "signal_bar", "SignalBar");
            Integer sinr = findInt(o, "Z5g_SINR", "sinr", "SINR", "snr");

            int level = 0;
            boolean ok = false;
            if (rsrp != null && rsrp < 0) {
                level = rsrpToLevel(rsrp);
                ok = true;
            } else if (bar != null) {
                level = barToLevel(bar);
                ok = true;
            }

            String carrierKey = detectCarrier(o);
            String iccid = optNonEmpty(o, "sim_iccid", "iccid");
            String imsi = optNonEmpty(o, "sim_imsi", "imsi");
            String netType = optNonEmpty(o, "network_type", "net_type");
            String provider = optNonEmpty(o, "network_provider", "spn_name_data", "operator", "sim_operator");
            Integer mccI = findInt(o, "mcc", "MCC");
            Integer mncI = findInt(o, "mnc", "MNC");
            String plmn = optNonEmpty(o, "plmn", "network_plmn", "cell_plmn");
            if (plmn != null && plmn.length() >= 5 && mccI == null) {
                String digits = plmn.replaceAll("[^0-9]", "");
                if (digits.length() >= 5) {
                    mccI = Integer.parseInt(digits.substring(0, 3));
                    mncI = Integer.parseInt(digits.substring(3));
                }
            }
            String raw = body.length() > 500 ? body.substring(0, 500) + "…" : body;
            return new Sample(ok, level, rsrp == null ? 0 : rsrp, sinr == null ? 0 : sinr,
                    carrierKey, iccid, imsi, netType, raw, provider,
                    mccI == null ? -1 : mccI, mncI == null ? -1 : mncI);
        } catch (Throwable t) {
            return new Sample(false, 0, 0, 0, null, null, null, null,
                    "ERR " + t + (body.isEmpty() ? "" : " raw=" + body));
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String optNonEmpty(JSONObject o, String... keys) {
        for (String k : keys) {
            if (!o.has(k)) continue;
            String v = o.optString(k, "").trim();
            if (!v.isEmpty()) return v;
        }
        return null;
    }

    private static String detectCarrier(JSONObject o) {
        // 先看常见字段，再看所有字符串值
        String[] firstKeys = {"network_provider", "spn_name_data", "operator", "sim_operator", "net_select"};
        for (String k : firstKeys) {
            if (o.has(k)) {
                String key = FakeConfig.detectCarrierKey(o.optString(k, ""));
                if (key != null) return key;
            }
        }
        Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            Object v = o.opt(k);
            if (v instanceof String) {
                String key = FakeConfig.detectCarrierKey((String) v);
                if (key != null) return key;
            }
        }
        return null;
    }

    private static Integer findInt(JSONObject o, String... keys) {
        for (String k : keys) {
            if (!o.has(k)) continue;
            Object v = o.opt(k);
            if (v instanceof Number) return ((Number) v).intValue();
            if (v instanceof String) {
                try {
                    String digits = ((String) v).replaceAll("[^0-9-]", "");
                    if (!digits.isEmpty() && !"-".equals(digits)) return Integer.parseInt(digits);
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    /** RSRP(dBm) -> 信号格 0~4，阈值可按实际观感调整。 */
    public static int rsrpToLevel(int rsrp) {
        if (rsrp >= -85) return 4;
        if (rsrp >= -95) return 3;
        if (rsrp >= -105) return 2;
        if (rsrp >= -115) return 1;
        return 0;
    }

    /** goform 的 signalbar 一般是 0~5，映射到安卓的 0~4 格。 */
    public static int barToLevel(int bar) {
        if (bar >= 4) return 4;
        if (bar == 3) return 3;
        if (bar == 2) return 2;
        if (bar == 1) return 1;
        return 0;
    }

    /** 接口的 network_type 原文 -> 假卡展示用的制式。 */
    public static String mapNetworkType(String raw) {
        if (raw == null) return null;
        String u = raw.toUpperCase();
        if (u.contains("5G") || u.contains("NR")) return "NR";
        if (u.contains("4G") || u.contains("LTE")) return "LTE";
        if (u.contains("3G")) return "UMTS";
        if (u.contains("2G") || u.contains("GSM")) return "GSM";
        return null;
    }
}
