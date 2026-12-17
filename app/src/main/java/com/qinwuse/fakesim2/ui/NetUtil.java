package com.qinwuse.fakesim2.ui;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.WifiManager;

import java.net.Inet4Address;
import java.net.InetAddress;

/** 网络工具：取当前 WiFi 网关 IP（用于自动发现 U30 Pro）。 */
public final class NetUtil {

    private NetUtil() {
    }

    /** 当前是否连在 WiFi 上（含 WiFi 作为上游时的普通连接）。 */
    public static boolean isWifiConnected(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 当前活动网络的默认网关 IPv4；拿不到返回 null。 */
    public static String gatewayIp(Context ctx) {
        String ip = fromLinkProperties(ctx);
        if (ip != null) return ip;
        return fromDhcp(ctx);
    }

    private static String fromLinkProperties(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return null;
            Network n = cm.getActiveNetwork();
            if (n == null) return null;
            LinkProperties lp = cm.getLinkProperties(n);
            if (lp == null) return null;
            for (RouteInfo r : lp.getRoutes()) {
                if (r == null || !r.isDefaultRoute()) continue;
                InetAddress gw = r.getGateway();
                if (gw instanceof Inet4Address && !gw.isAnyLocalAddress()) {
                    return gw.getHostAddress();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static String fromDhcp(Context ctx) {
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null || wm.getDhcpInfo() == null) return null;
            int g = wm.getDhcpInfo().gateway;
            if (g == 0) return null;
            return (g & 0xff) + "." + ((g >> 8) & 0xff) + "." + ((g >> 16) & 0xff) + "." + ((g >> 24) & 0xff);
        } catch (Throwable t) {
            return null;
        }
    }
}
