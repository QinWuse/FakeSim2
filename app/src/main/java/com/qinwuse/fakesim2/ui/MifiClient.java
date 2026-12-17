package com.qinwuse.fakesim2.ui;

import com.qinwuse.fakesim2.FakeConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 随身 WiFi 信号读取客户端（支持多协议）：
 *
 *  - 中兴 goform：GET http://<host>/goform/goform_get_cmd_process?cmd=...&multi_data=1
 *    已在 U30 Pro（U30ProV1.0.0B24）实机验证；多数中兴 / 中兴方案的 MiFi 都带这个接口。
 *  - 华为 HiLink：GET http://<host>/api/device/signal（部分固件免登录，返回 XML/JSON）。
 *  - 通用接口：用户填任意返回 JSON / XML / 文本的 URL，按常见字段名（rsrp、signalbar、
 *    signal_level、network_type、operator、iccid、imsi、plmn、mcc、mnc…）与正则自动提取。
 *  - 自动识别：按「当前 WiFi 网关 → 常见管理地址」逐个探测，先中兴协议再华为协议，
 *    成功后记住该设备，下次直接请求，避免每轮轮询都全量扫描。
 */
public final class MifiClient {

    public static final String PROTO_AUTO = "auto";
    public static final String PROTO_ZTE = "zte";
    public static final String PROTO_HUAWEI = "huawei";
    public static final String PROTO_GENERIC = "generic";

    /** 与界面 chip 顺序一致 */
    public static final String[] PROTOCOLS = {PROTO_AUTO, PROTO_ZTE, PROTO_HUAWEI, PROTO_GENERIC};
    public static final String[] PROTOCOL_LABELS = {"自动识别", "中兴 goform", "华为 HiLink", "通用接口"};

    public static final String DEFAULT_HOST = "192.168.0.1";

    /** 留空自动模式下的候选管理地址（当前网关永远排第一） */
    private static final String[] FALLBACK_HOSTS = {
            "192.168.0.1", "192.168.1.1", "192.168.8.1",
            "192.168.100.1", "192.168.43.1", "192.168.10.1", "10.0.0.1"
    };

    private static final int CONNECT_TIMEOUT = 900;
    private static final int READ_TIMEOUT = 2500;
    /** 自动模式下两次全量扫描的最小间隔，避免连普通路由器时每轮都把全部地址扫一遍 */
    private static final long FULL_SCAN_INTERVAL_MS = 12000L;

    private static volatile String goodProto = null;
    private static volatile String goodHost = null;
    private static volatile long lastFullScan = 0L;

    private MifiClient() {
    }

    public static String labelOf(String protoKey) {
        for (int i = 0; i < PROTOCOLS.length; i++) {
            if (PROTOCOLS[i].equals(protoKey)) return PROTOCOL_LABELS[i];
        }
        return PROTOCOL_LABELS[0];
    }

    /** 一次轮询结果。字段语义与旧版 ZteClient.Sample 保持一致，另加 protocol/host 记录命中的设备。 */
    public static final class Sample {
        public final boolean ok;
        /** 0~4 格 */
        public final int level;
        public final int rsrp;
        public final int sinr;
        /** 识别出的运营商预设 key（cmcc/cucc/ctcc/cbn），识别不出为 null */
        public final String carrierKey;
        public final String iccid;
        public final String imsi;
        /** 接口里的网络制式原文，例如 "5G" / "4G" / "NR" / "LTE" */
        public final String networkType;
        /** 接口原始返回（截断），方便界面调试 */
        public final String raw;
        /** 运营商名称原文（境外卡识别不出预设时用它做自定义名称） */
        public final String providerName;
        /** 接口返回的 MCC/MNC，拿不到为 -1 */
        public final int mcc;
        public final int mnc;
        /** 命中的协议（zte/huawei/generic/auto）与地址（host） */
        public final String protocol;
        public final String host;

        public Sample(boolean ok, int level, int rsrp, int sinr, String carrierKey,
                      String iccid, String imsi, String networkType, String raw,
                      String providerName, int mcc, int mnc, String protocol, String host) {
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
            this.protocol = protocol;
            this.host = host;
        }
    }

    private static Sample fail(String msg, String proto, String host) {
        return new Sample(false, 0, 0, 0, null, null, null, null, msg, null, -1, -1, proto, host);
    }

    // ===================== 入口 =====================

    /**
     * @param target    用户在界面填写的地址：留空 / IP / 主机名 / 完整 URL
     * @param protocol  auto / zte / huawei / generic
     * @param gatewayIp 当前 WiFi 网关（可为 null）
     */
    public static Sample poll(String target, String protocol, String gatewayIp) {
        String proto = protocol == null || protocol.trim().isEmpty() ? PROTO_AUTO : protocol.trim();
        String t = target == null ? "" : target.trim();

        // 1) 填了完整 URL
        if (isFullUrl(t)) {
            if (PROTO_ZTE.equals(proto)) return fetchZte(hostOf(t));
            if (PROTO_HUAWEI.equals(proto)) return fetchHuawei(hostOf(t));
            if (PROTO_GENERIC.equals(proto)) return fetchGeneric(t);
            // AUTO：先按 URL 本身做通用解析（兼容 /api/device/signal 这类完整地址），失败再按 host 试中兴/华为
            Sample g = fetchGeneric(t);
            if (g.ok) return g;
            String host = hostOf(t);
            Sample z = fetchZte(host);
            if (z.ok) return z;
            Sample h = fetchHuawei(host);
            if (h.ok) return h;
            return fail("通用解析未识别到信号 | 中兴: " + z.raw + " | 华为: " + h.raw, PROTO_AUTO, host);
        }

        if (PROTO_GENERIC.equals(proto)) {
            return fail("通用接口模式需要在地址栏填写完整 URL，例如 http://192.168.8.1/api/device/signal", proto, null);
        }

        String explicitHost = t.isEmpty() ? null : hostOf(t);

        if (PROTO_ZTE.equals(proto)) {
            Sample last = null;
            for (String h : candidateHosts(explicitHost, gatewayIp, true)) {
                last = fetchZte(h);
                if (last.ok) return last;
            }
            return last != null ? last : fail("未发现可用的中兴 goform 接口", proto, explicitHost);
        }

        if (PROTO_HUAWEI.equals(proto)) {
            Sample last = null;
            for (String h : candidateHosts(explicitHost, gatewayIp, true)) {
                last = fetchHuawei(h);
                if (last.ok) return last;
            }
            return last != null ? last : fail("未发现可用的华为 HiLink 接口", proto, explicitHost);
        }

        // ---- AUTO：只填了 host 或留空 ----
        String gp = goodProto, gh = goodHost;
        if (gp != null && gh != null && (explicitHost == null || explicitHost.equals(gh))) {
            Sample s = PROTO_ZTE.equals(gp) ? fetchZte(gh) : fetchHuawei(gh);
            if (s.ok) return s;
            goodProto = null;
            goodHost = null;
        }

        long now = System.currentTimeMillis();
        if (explicitHost == null && now - lastFullScan < FULL_SCAN_INTERVAL_MS) {
            // 节流窗口内：只快速试当前网关，避免每 2 秒全量扫描
            String h = (gatewayIp != null && !gatewayIp.isEmpty()) ? gatewayIp : DEFAULT_HOST;
            Sample z = fetchZte(h);
            if (z.ok) {
                goodProto = PROTO_ZTE;
                goodHost = h;
                return z;
            }
            Sample hw = fetchHuawei(h);
            if (hw.ok) {
                goodProto = PROTO_HUAWEI;
                goodHost = h;
                return hw;
            }
            return z;
        }

        lastFullScan = now;
        Sample last = null;
        for (String h : candidateHosts(explicitHost, gatewayIp, true)) {
            Sample z = fetchZte(h);
            if (z.ok) {
                goodProto = PROTO_ZTE;
                goodHost = h;
                return z;
            }
            Sample hw = fetchHuawei(h);
            if (hw.ok) {
                goodProto = PROTO_HUAWEI;
                goodHost = h;
                return hw;
            }
            if (last == null) last = z;
        }
        return last != null ? last : fail("未发现可用的随身 WiFi 接口，请确认已连上设备热点，或手动填写地址/协议", PROTO_AUTO, explicitHost);
    }

    /** 检测用：强制走一次完整探测（忽略节流与缓存）。 */
    public static Sample probe(String target, String protocol, String gatewayIp) {
        goodProto = null;
        goodHost = null;
        lastFullScan = 0L;
        return poll(target, protocol, gatewayIp);
    }

    private static List<String> candidateHosts(String explicitHost, String gatewayIp, boolean withFallback) {
        List<String> hosts = new ArrayList<>();
        if (explicitHost != null && !explicitHost.isEmpty()) {
            hosts.add(explicitHost);
        } else {
            if (gatewayIp != null && !gatewayIp.isEmpty() && !hosts.contains(gatewayIp)) hosts.add(gatewayIp);
            if (withFallback) {
                for (String h : FALLBACK_HOSTS) {
                    if (!hosts.contains(h)) hosts.add(h);
                }
            }
        }
        if (hosts.isEmpty()) hosts.add(DEFAULT_HOST);
        return hosts;
    }

    // ===================== 地址工具 =====================

    public static boolean isFullUrl(String s) {
        if (s == null) return false;
        String t = s.trim().toLowerCase(Locale.ROOT);
        return t.startsWith("http://") || t.startsWith("https://");
    }

    /** 从用户输入（URL / IP / 主机名[:端口]）中取 host。 */
    public static String hostOf(String input) {
        if (input == null) return DEFAULT_HOST;
        String s = input.trim();
        if (s.isEmpty()) return DEFAULT_HOST;
        if (isFullUrl(s)) {
            try {
                String h = new URL(s).getHost();
                if (h != null && !h.isEmpty()) return h;
            } catch (Throwable ignored) {
            }
        }
        int slash = s.indexOf('/');
        if (slash > 0) s = s.substring(0, slash);
        if (s.isEmpty()) return DEFAULT_HOST;
        return s;
    }

    /** 保留旧名，供界面「填入当前网关」等使用。 */
    public static String urlForHost(String host) {
        return zteUrl(host);
    }

    private static String zteUrl(String host) {
        return "http://" + host + "/goform/goform_get_cmd_process?isTest=false&cmd="
                + "Z5g_rsrp,signalbar,network_type,network_provider,"
                + "sim_iccid,sim_imsi,modem_main_state,ppp_status,net_select,plmn,mcc,mnc&multi_data=1";
    }

    /** 老固件可能不认识 Z5g_rsrp 等 5G 字段，退回精简命令集再试一次。 */
    private static String zteUrlShort(String host) {
        return "http://" + host + "/goform/goform_get_cmd_process?isTest=false&cmd="
                + "signalbar,network_type,network_provider,"
                + "sim_iccid,sim_imsi,modem_main_state,ppp_status,plmn,mcc,mnc&multi_data=1";
    }

    // ===================== HTTP =====================

    private static final class Resp {
        int code = -1;
        String body = "";
        String err = null;
    }

    private static Resp httpGet(String url, String referer, String accept, int connectTimeout, int readTimeout) {
        Resp r = new Resp();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(connectTimeout);
            conn.setReadTimeout(readTimeout);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(true);
            if (referer != null) conn.setRequestProperty("Referer", referer);
            if (accept != null) conn.setRequestProperty("Accept", accept);
            r.code = conn.getResponseCode();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            r.body = sb.toString();
        } catch (Throwable t) {
            r.err = "ERR " + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
        return r;
    }

    // ===================== 中兴 goform =====================

    private static Sample fetchZte(String host) {
        String u1 = zteUrl(host);
        Sample s1 = fetchZteCmd(host, u1);
        if (s1.ok) return s1;
        Sample s2 = fetchZteCmd(host, zteUrlShort(host));
        if (s2.ok) return s2;
        return s1;
    }

    private static Sample fetchZteCmd(String host, String url) {
        Resp r = httpGet(url, "http://" + host + "/index.html", "application/json, text/plain, */*",
                CONNECT_TIMEOUT, READ_TIMEOUT);
        if (r.err != null) return fail(r.err, PROTO_ZTE, host);
        if (r.code != 200) return fail("HTTP " + r.code, PROTO_ZTE, host);
        String body = r.body.trim();
        if (body.isEmpty()) return fail("返回为空", PROTO_ZTE, host);
        try {
            JSONObject o = new JSONObject(body);
            Map<String, Object> flat = new HashMap<>();
            flattenInto(o, flat);
            return fromValues(flat, body, null, PROTO_ZTE, host);
        } catch (Throwable t) {
            // 不是 JSON 时也按文本尝试一次
            return fromText(body, PROTO_ZTE, host);
        }
    }

    // ===================== 华为 HiLink =====================

    private static Sample fetchHuawei(String host) {
        String base = "http://" + host;
        Resp r = httpGet(base + "/api/device/signal", base + "/", "application/xml, text/xml, application/json, */*",
                CONNECT_TIMEOUT, READ_TIMEOUT);
        if (r.err != null) return fail(r.err, PROTO_HUAWEI, host);
        if (r.code != 200) return fail("HTTP " + r.code, PROTO_HUAWEI, host);
        String body = r.body.trim();
        if (body.isEmpty()) return fail("返回为空", PROTO_HUAWEI, host);
        String lower = body.toLowerCase(Locale.ROOT);
        if (lower.contains("login") || body.contains("<error>")) {
            return fail("华为设备需要登录后才能读取信号（可在浏览器登录后把对应接口 URL 填到通用接口模式）", PROTO_HUAWEI, host);
        }
        if (body.startsWith("{")) {
            try {
                JSONObject o = new JSONObject(body);
                Map<String, Object> flat = new HashMap<>();
                flattenInto(o, flat);
                return fromValues(flat, body, null, PROTO_HUAWEI, host);
            } catch (Throwable ignored) {
            }
        }
        return fromText(body, PROTO_HUAWEI, host);
    }

    // ===================== 通用接口 =====================

    private static Sample fetchGeneric(String url) {
        String host = hostOf(url);
        Resp r = httpGet(url, "http://" + host + "/", "application/json, text/plain, application/xml, */*",
                CONNECT_TIMEOUT, READ_TIMEOUT);
        if (r.err != null) return fail(r.err, PROTO_GENERIC, host);
        if (r.code != 200) return fail("HTTP " + r.code, PROTO_GENERIC, host);
        String body = r.body.trim();
        if (body.isEmpty()) return fail("返回为空", PROTO_GENERIC, host);
        if (body.startsWith("{")) {
            try {
                JSONObject o = new JSONObject(body);
                Map<String, Object> flat = new HashMap<>();
                flattenInto(o, flat);
                return fromValues(flat, body, url, PROTO_GENERIC, host);
            } catch (Throwable ignored) {
            }
        }
        return fromText(body, PROTO_GENERIC, host);
    }

    // ===================== 解析：JSON 扁平表 =====================

    private static void flattenInto(JSONObject o, Map<String, Object> flat) {
        Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            Object v = o.opt(k);
            if (v instanceof JSONObject) {
                flattenInto((JSONObject) v, flat);
            } else if (v instanceof JSONArray) {
                JSONArray a = (JSONArray) v;
                for (int i = 0; i < a.length(); i++) {
                    Object e = a.opt(i);
                    if (e instanceof JSONObject) flattenInto((JSONObject) e, flat);
                }
            } else if (v != null && v != JSONObject.NULL) {
                String key = k.toLowerCase(Locale.ROOT);
                if (!flat.containsKey(key)) flat.put(key, v);
            }
        }
    }

    private static Object lookup(Map<String, Object> flat, String... aliases) {
        for (String a : aliases) {
            Object v = flat.get(a.toLowerCase(Locale.ROOT));
            if (v != null) return v;
        }
        for (String a : aliases) {
            String al = a.toLowerCase(Locale.ROOT);
            for (Map.Entry<String, Object> e : flat.entrySet()) {
                if (e.getKey().contains(al)) return e.getValue();
            }
        }
        return null;
    }

    private static Sample fromValues(Map<String, Object> flat, String body, String urlForLog,
                                     String proto, String host) {
        Integer rsrp = toInt(lookup(flat, "z5g_rsrp", "rsrp", "nr_rsrp", "lte_rsrp", "rsrp_dbm"));
        Integer bar = toInt(lookup(flat, "signalbar", "signal_bar", "signal_level", "signal_level_num", "bars"));
        Integer sinr = toInt(lookup(flat, "z5g_sinr", "sinr", "snr"));
        if (rsrp != null && rsrp > 0 && rsrp <= 150) rsrp = -rsrp;

        String provider = toStr(lookup(flat, "network_provider", "spn_name_data", "operator",
                "sim_operator", "provider", "carrier", "network_name", "plmn_name", "spn"));
        String carrierKey = provider == null ? null : FakeConfig.detectCarrierKey(provider);
        if (carrierKey == null) carrierKey = detectCarrierAny(flat, body);

        String iccid = toStr(lookup(flat, "sim_iccid", "iccid", "icc_id"));
        String imsi = toStr(lookup(flat, "sim_imsi", "imsi"));
        if (iccid == null) iccid = regexStr(body, "sim_iccid", "iccid");
        if (imsi == null) imsi = regexStr(body, "sim_imsi", "imsi");

        String netType = toStr(lookup(flat, "network_type", "net_type", "networktype", "network_mode",
                "net_mode", "rat", "mode"));
        netType = normalizeNetType(netType);

        Object plmnObj = lookup(flat, "plmn", "network_plmn", "cell_plmn", "cur_plmn");
        String plmn = plmnObj == null ? null : String.valueOf(plmnObj).trim();
        Integer mccI = toInt(lookup(flat, "mcc"));
        Integer mncI = toInt(lookup(flat, "mnc"));
        if ((mccI == null || mncI == null) && plmn != null) {
            String digits = plmn.replaceAll("[^0-9]", "");
            if (digits.length() >= 5) {
                mccI = Integer.parseInt(digits.substring(0, 3));
                mncI = Integer.parseInt(digits.substring(3));
            }
        }

        return finish(rsrp, bar, sinr, carrierKey, iccid, imsi, netType, provider,
                mccI, mncI, body, proto, host);
    }

    private static Sample fromText(String body, String proto, String host) {
        Integer rsrp = regexInt(body, "z5g_rsrp", "rsrp", "nr_rsrp", "lte_rsrp", "rsrp_dbm");
        Integer bar = regexInt(body, "signalbar", "signal_bar", "signal_level");
        Integer sinr = regexInt(body, "z5g_sinr", "sinr", "snr");
        if (rsrp != null && rsrp > 0 && rsrp <= 150) rsrp = -rsrp;

        String provider = regexStr(body, "network_provider", "spn_name_data", "operator",
                "sim_operator", "provider", "carrier", "network_name");
        String carrierKey = provider == null ? null : FakeConfig.detectCarrierKey(provider);
        if (carrierKey == null) carrierKey = FakeConfig.detectCarrierKey(body);

        String iccid = regexStr(body, "sim_iccid", "iccid");
        String imsi = regexStr(body, "sim_imsi", "imsi");
        String netType = normalizeNetType(regexStr(body, "network_type", "net_type", "network_mode", "rat", "mode"));
        String plmn = regexStr(body, "plmn", "network_plmn", "cell_plmn");
        Integer mccI = regexInt(body, "mcc");
        Integer mncI = regexInt(body, "mnc");
        if ((mccI == null || mncI == null) && plmn != null) {
            String digits = plmn.replaceAll("[^0-9]", "");
            if (digits.length() >= 5) {
                mccI = Integer.parseInt(digits.substring(0, 3));
                mncI = Integer.parseInt(digits.substring(3));
            }
        }
        return finish(rsrp, bar, sinr, carrierKey, iccid, imsi, netType, provider,
                mccI, mncI, body, proto, host);
    }

    private static Sample finish(Integer rsrp, Integer bar, Integer sinr, String carrierKey,
                                 String iccid, String imsi, String netType, String provider,
                                 Integer mccI, Integer mncI, String body, String proto, String host) {
        int level = 0;
        boolean ok = false;
        if (rsrp != null && rsrp < 0) {
            level = rsrpToLevel(rsrp);
            ok = true;
        } else if (bar != null) {
            if (bar >= 0 && bar <= 5) {
                level = barToLevel(bar);
                ok = true;
            } else if (bar > 5 && bar <= 100) {
                level = percentToLevel(bar);
                ok = true;
            }
        }
        String raw;
        if (!ok && looksLikeHtml(body)) {
            raw = "返回的是网页而不是信号接口（可能是路由器后台或登录页）；可清空地址留空自动探测，或换协议/填具体接口 URL";
        } else {
            raw = body.replaceAll("\\s+", " ").trim();
            if (raw.length() > 300) raw = raw.substring(0, 300) + "…";
        }
        return new Sample(ok, level, rsrp == null ? 0 : rsrp, sinr == null ? 0 : sinr,
                carrierKey, iccid, imsi, netType, raw, provider,
                mccI == null ? -1 : mccI, mncI == null ? -1 : mncI, proto, host);
    }

    private static boolean looksLikeHtml(String body) {
        if (body == null) return false;
        String head = body.trim().toLowerCase(Locale.ROOT);
        if (head.length() > 400) head = head.substring(0, 400);
        return head.startsWith("<!doctype") || head.startsWith("<html") || head.contains("<head>") || head.contains("<body");
    }

    // ===================== 解析辅助 =====================

    private static Integer toInt(Object v) {
        if (v == null) return null;
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String) {
            String s = ((String) v).trim();
            if (s.isEmpty()) return null;
            try {
                String digits = s.replaceAll("[^0-9-]", "");
                if (digits.isEmpty() || "-".equals(digits)) return null;
                return Integer.parseInt(digits);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static String toStr(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private static String detectCarrierAny(Map<String, Object> flat, String body) {
        for (Map.Entry<String, Object> e : flat.entrySet()) {
            if (e.getValue() instanceof String) {
                String key = FakeConfig.detectCarrierKey((String) e.getValue());
                if (key != null) return key;
            }
        }
        return FakeConfig.detectCarrierKey(body);
    }

    /** 华为 mode 等数字制式转成文本，交给 mapNetworkType 处理。 */
    private static String normalizeNetType(String v) {
        if (v == null) return null;
        String t = v.trim();
        if (t.matches("-?\\d+")) {
            int n;
            try {
                n = Integer.parseInt(t);
            } catch (Throwable e) {
                return null;
            }
            if (n >= 1 && n <= 3) return "2G";
            if (n >= 4 && n <= 8) return "3G";
            if (n == 9) return "4G";
            if (n >= 10 && n <= 12) return "5G";
            return null;
        }
        return t;
    }

    private static Integer regexInt(String text, String... names) {
        for (String name : names) {
            Pattern p1 = Pattern.compile("(?i)[\"']?" + Pattern.quote(name) + "[\"']?\\s*[:=]\\s*[\"']?\\s*(-?\\d+)");
            Matcher m = p1.matcher(text);
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group(1));
                } catch (Throwable ignored) {
                }
            }
            Pattern p2 = Pattern.compile("(?i)<\\s*" + Pattern.quote(name) + "\\s*>\\s*(-?\\d+)");
            m = p2.matcher(text);
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group(1));
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static String regexStr(String text, String... names) {
        for (String name : names) {
            Pattern p1 = Pattern.compile("(?i)[\"']?" + Pattern.quote(name) + "[\"']?\\s*[:=]\\s*[\"']([^\"']{1,40})[\"']");
            Matcher m = p1.matcher(text);
            if (m.find()) {
                String v = m.group(1).trim();
                if (!v.isEmpty()) return v;
            }
            Pattern p2 = Pattern.compile("(?i)<\\s*" + Pattern.quote(name) + "\\s*>([^<]{1,60})</");
            m = p2.matcher(text);
            if (m.find()) {
                String v = m.group(1).trim();
                if (!v.isEmpty()) return v;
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

    /** 设备自带的 signalbar 一般是 0~5，映射到安卓的 0~4 格。 */
    public static int barToLevel(int bar) {
        if (bar >= 4) return 4;
        if (bar == 3) return 3;
        if (bar == 2) return 2;
        if (bar == 1) return 1;
        return 0;
    }

    /** 百分比制信号（0~100）-> 0~4 格。 */
    public static int percentToLevel(int pct) {
        if (pct >= 70) return 4;
        if (pct >= 50) return 3;
        if (pct >= 30) return 2;
        if (pct >= 10) return 1;
        return 0;
    }

    /** 接口的 network_type 原文 -> 假卡展示用的制式。 */
    public static String mapNetworkType(String raw) {
        if (raw == null) return null;
        String u = raw.toUpperCase(Locale.ROOT);
        if (u.contains("5G") || u.contains("NR")) return "NR";
        if (u.contains("4G") || u.contains("LTE")) return "LTE";
        if (u.contains("3G") || u.contains("UMTS") || u.contains("WCDMA") || u.contains("HSPA")) return "UMTS";
        if (u.contains("2G") || u.contains("GSM") || u.contains("EDGE") || u.contains("GPRS")) return "GSM";
        return null;
    }
}
