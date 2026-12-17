package com.qinwuse.fakesim2.ui;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 检查 GitHub Release 最新版本。
 *
 * 数据源优先级：
 *  1. GitHub REST API：/repos/QinWuse/FakeSim2/releases/latest
 *  2. 网页跳转兜底：github.com/QinWuse/FakeSim2/releases/latest 跟随 302 得到 tag
 * 这样在部分只能访问 github.com 而访问不了 api.github.com 的网络环境下也能工作。
 */
public final class UpdateChecker {

    private static final String TAG = "FakeSim2Update";

    public static final String REPO = "QinWuse/FakeSim2";
    public static final String REPO_URL = "https://github.com/QinWuse/FakeSim2";
    public static final String RELEASES_URL = REPO_URL + "/releases";
    private static final String API_LATEST =
            "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String WEB_LATEST = REPO_URL + "/releases/latest";

    private UpdateChecker() {
    }

    public static class Result {
        public boolean ok;
        public String tag;
        public String pageUrl;
        public String apkUrl;
        public String error;
    }

    /** 同步请求，必须在工作线程调用。 */
    public static Result latest() {
        Result r = fetchApi();
        if (r.ok) return r;
        Result web = fetchWeb();
        if (web.ok) return web;
        Result out = new Result();
        out.ok = false;
        out.error = r.error != null ? r.error : web.error;
        return out;
    }

    private static Result fetchApi() {
        Result r = new Result();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(API_LATEST).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "FakeSim2-UpdateCheck");
            int code = conn.getResponseCode();
            if (code != 200) {
                r.error = "GitHub API 返回 HTTP " + code;
                return r;
            }
            String body = readAll(conn.getInputStream());
            JSONObject obj = new JSONObject(body);
            String tag = obj.optString("tag_name", "");
            if (tag.isEmpty()) {
                r.error = "GitHub API 未返回 tag_name";
                return r;
            }
            r.ok = true;
            r.tag = tag;
            r.pageUrl = obj.optString("html_url", RELEASES_URL);
            JSONArray assets = obj.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    String name = a.optString("name", "");
                    if (name.toLowerCase().endsWith(".apk")) {
                        r.apkUrl = a.optString("browser_download_url", null);
                        break;
                    }
                }
            }
            if (r.apkUrl == null || r.apkUrl.isEmpty()) {
                r.apkUrl = null;
            }
            return r;
        } catch (Throwable t) {
            Log.i(TAG, "fetchApi failed: " + t);
            r.error = "无法连接 GitHub API（" + t.getClass().getSimpleName() + "）";
            return r;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Result fetchWeb() {
        Result r = new Result();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(WEB_LATEST).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) FakeSim2-UpdateCheck");
            int code = conn.getResponseCode();
            String finalUrl = conn.getURL().toString();
            String tag = null;
            Matcher m = Pattern.compile("/releases/tag/([^/?#]+)").matcher(finalUrl);
            if (m.find()) {
                tag = m.group(1);
            }
            if (tag == null) {
                // 少数情况下页面不跳转，直接读 HTML 里的 releases/tag/ 链接
                if (code == 200) {
                    InputStream is = conn.getInputStream();
                    String html = readLimited(is, 200000);
                    Matcher m2 = Pattern.compile("/releases/tag/([^\"'/?#]+)").matcher(html);
                    if (m2.find()) tag = m2.group(1);
                }
            }
            if (tag == null) {
                r.error = "GitHub 页面未找到 Release（HTTP " + code + "）";
                return r;
            }
            r.ok = true;
            r.tag = tag;
            r.pageUrl = REPO_URL + "/releases/tag/" + tag;
            r.apkUrl = null;
            return r;
        } catch (Throwable t) {
            Log.i(TAG, "fetchWeb failed: " + t);
            r.error = "无法连接 GitHub（" + t.getClass().getSimpleName() + "）";
            return r;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[2048];
            int n;
            while ((n = br.read(buf)) > 0) sb.append(buf, 0, n);
            return sb.toString();
        }
    }

    private static String readLimited(InputStream is, int limit) throws Exception {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[2048];
            int n;
            while ((n = br.read(buf)) > 0 && sb.length() < limit) sb.append(buf, 0, n);
            return sb.toString();
        }
    }

    /**
     * 展示用版本号：兼容 LSPosed 仓库的规范 tag（{@code <versionCode>-<versionName>}，如 {@code 8-0.4.3}）
     * 与普通的 v0.4.3 / 0.4.3。
     */
    public static String displayVersion(String tag) {
        if (tag == null) return "";
        String s = tag.trim();
        Matcher m = Pattern.compile("^\\d+-(.+)$").matcher(s);
        if (m.matches()) s = m.group(1);
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        return s;
    }

    /** latest 是否比 current 新。支持 {@code 8-0.4.3} / {@code v0.4.3} / {@code 0.4.3} 形式，按数字段比较。 */
    public static boolean isNewer(String latest, String current) {
        int[] a = parse(latest);
        int[] b = parse(current);
        if (a == null || b == null) {
            return latest != null && current != null && !latest.equals(current);
        }
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int[] parse(String v) {
        if (v == null) return null;
        String s = v.trim();
        // LSPosed 官方仓库规范的 tag：<versionCode>-<versionName>，例如 8-0.4.3
        Matcher vm = Pattern.compile("^\\d+-(.+)$").matcher(s);
        if (vm.matches()) s = vm.group(1);
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        // 只取主版本号部分，忽略 -beta / -rc 等后缀
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        if (!s.matches("\\d+(\\.\\d+)*")) return null;
        String[] parts = s.split("\\.");
        int[] out = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) out[i] = Integer.parseInt(parts[i]);
        } catch (Throwable t) {
            return null;
        }
        return out;
    }
}
