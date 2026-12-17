package com.qinwuse.fakesim2.hook;

import com.qinwuse.fakesim2.ModuleEntry;

import de.robv.android.xposed.XposedBridge;

/**
 * 系统框架（android 进程 / system_server）里的 hook 总入口。
 * 方案 A：只改框架层返回值，让 SystemUI 自己把卡 2 画出来。
 */
public final class FrameworkHooks {

    private FrameworkHooks() {
    }

    public static void install(ClassLoader cl) {
        XposedBridge.log(ModuleEntry.TAG + ": framework hooks installing");
        SubscriptionHooks.install(cl);
        TelephonyHooks.install(cl);
        XposedBridge.log(ModuleEntry.TAG + ": framework hooks installed");
    }
}
