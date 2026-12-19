package com.qinwuse.fakesim2.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/** 开机自启：在界面里打开"开机自启"后，开机自动拉起桥接前台服务。 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "FakeSim2Boot";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
            SharedPreferences sp = SignalBridgeService.prefs(context);
            if (!sp.getBoolean(SignalBridgeService.KEY_AUTO_START, false)) return;
            Intent i = new Intent(context, SignalBridgeService.class);
            context.startForegroundService(i);
            Log.i(TAG, "boot auto-start requested");
        } catch (Throwable t) {
            Log.w(TAG, "boot auto-start failed: " + t);
        }
    }
}
