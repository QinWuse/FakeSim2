package com.qinwuse.fakesim2.hook;

import com.qinwuse.fakesim2.ModuleEntry;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * SystemUI 进程内的 hook。
 *
 * 关键点：SystemUI 是独立进程，system_server 里的 hook 影响不到它。
 * 之前只在 "android"（system_server）进程装 SubscriptionHooks/TelephonyHooks，SystemUI 看不到假卡，
 * 所以这里在 SystemUI 进程里再装一遍框架层 hook，并加上 TelephonyCallbackHooks 喂假回调。
 *
 * 方案 B（直接改 SystemUI 私有类）暂时不启用：先看框架层 hook 在 HyperOS 4 的 pipeline 里能不能
 * 让状态栏自己多画一组信号格。下面只做类存在性探测，方便看日志确认版本结构。
 */
public final class SystemUiHooks {

    private static final String TAG = ModuleEntry.TAG;

    private SystemUiHooks() {
    }

    public static void install(ClassLoader cl) {
        XposedBridge.log(TAG + ": SystemUI process hooks installing");
        FrameworkHooks.install(cl);
        TelephonyCallbackHooks.install(cl);
        probe(cl, "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder");
        probe(cl, "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView");
        probe(cl, "com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MiuiMobileIconInteractorImpl");
        probe(cl, "com.android.systemui.statusbar.connectivity.MobileSignalController");
        XposedBridge.log(TAG + ": SystemUI process hooks installed");
    }

    private static void probe(ClassLoader cl, String name) {
        try {
            Class<?> c = XposedHelpers.findClass(name, cl);
            XposedBridge.log(TAG + ": found SystemUI class " + c.getName());
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": SystemUI class not found: " + name);
        }
    }
}
