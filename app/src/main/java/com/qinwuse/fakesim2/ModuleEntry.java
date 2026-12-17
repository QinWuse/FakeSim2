package com.qinwuse.fakesim2;

import com.qinwuse.fakesim2.hook.FrameworkHooks;
import com.qinwuse.fakesim2.hook.SystemUiHooks;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed 入口。由 assets/xposed_init 指定。
 *
 * 注意：这里只做分发，所有异常都在各 install() 内部吞掉，
 * 绝不能让异常抛进 system_server / SystemUI，否则会崩 SystemUI 或不开机。
 */
public class ModuleEntry implements IXposedHookLoadPackage {

    public static final String TAG = "FakeSim2";

    /** 同时写 LSPosed 日志页和 logcat，方便 adb 直接看。 */
    public static void log(String msg) {
        try {
            XposedBridge.log(TAG + ": " + msg);
        } catch (Throwable ignored) {
        }
        try {
            android.util.Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            String pkg = lpparam.packageName;
            if ("android".equals(pkg)) {
                XposedBridge.log(TAG + ": loaded in system_server");
                FrameworkHooks.install(lpparam.classLoader);
            } else if ("com.android.systemui".equals(pkg)) {
                SystemUiHooks.install(lpparam.classLoader);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": install failed in " + lpparam.packageName + ": " + t);
        }
    }
}
