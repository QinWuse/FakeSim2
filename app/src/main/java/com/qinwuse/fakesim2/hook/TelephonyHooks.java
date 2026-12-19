package com.qinwuse.fakesim2.hook;

import android.telephony.TelephonyManager;

import com.qinwuse.fakesim2.FakeConfig;
import com.qinwuse.fakesim2.ModuleEntry;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * TelephonyManager 层的伪造（在 system_server 和 SystemUI 进程里都装一份）。
 *
 * 三类方法：
 *   1. 带 slotIndex 参数的（getSimState(int)）—— slot == fakeSlotIndex 时返回假值；
 *   2. 带 subId/slot 参数的（getServiceState(int)）—— 命中 fakeSubId / fakeSlotIndex 时返回假值；
 *   3. 无参但按实例绑定 subId 的（getServiceState()、getSignalStrength()、getSimOperatorName() 等）——
 *      读 this.mSubId == fakeSubId 时返回假值。
 *
 * 注意：android-35 SDK 里 getSignalStrength(int)/getNetworkOperatorName(int) 等并不存在，
 *      之前按"带 slot 参数"去 hook 会全部 skip，现在统一改成无参 + mSubId 判断。
 *
 * 所有 findAndHookMethod 单独 try/catch：HyperOS / Android 17 上签名可能不同，缺哪个就跳过哪个。
 */
public final class TelephonyHooks {

    private static final String TAG = ModuleEntry.TAG;

    private interface ValueProvider {
        Object get(FakeConfig cfg);
    }

    private TelephonyHooks() {
    }

    public static void install(ClassLoader cl) {
        // 1. 带 slotIndex 参数
        hookSlot("getSimState", cfg -> TelephonyManager.SIM_STATE_READY);

        // 2. 带 subId / slotIndex 的 int 参数
        hookIntArg("getServiceState", ServiceStateFactory::build);

        // 3. 无参，按实例 mSubId 判断
        hookSubIdScoped("getSimOperatorName", cfg -> cfg.carrierName);
        hookSubIdScoped("getSimOperator", cfg -> plmn(cfg));
        hookSubIdScoped("getNetworkOperatorName", cfg -> cfg.carrierName);
        hookSubIdScoped("getNetworkOperator", cfg -> plmn(cfg));
        hookSubIdScoped("getDataNetworkType", cfg -> TelephonyManager.NETWORK_TYPE_NR);
        hookSubIdScoped("getVoiceNetworkType", cfg -> TelephonyManager.NETWORK_TYPE_NR);
        hookSubIdScoped("getSignalStrength", SignalStrengthFactory::build);
        hookSubIdScoped("getServiceState", ServiceStateFactory::build);
        hookSubIdScoped("getSimState", cfg -> TelephonyManager.SIM_STATE_READY);

        hookModemCount("getActiveModemCount");
        hookModemCount("getPhoneCount");
    }

    private static String plmn(FakeConfig cfg) {
        return cfg.mcc + String.format("%02d", cfg.mnc);
    }

    /** 带 int slotIndex 参数的方法。 */
    private static void hookSlot(String name, ValueProvider provider) {
        try {
            XposedHelpers.findAndHookMethod(TelephonyManager.class, name, int.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        FakeConfig cfg = FakeConfig.get();
                        if (!cfg.injected()) return;
                        Object arg = param.args[0];
                        if (!(arg instanceof Integer) || (Integer) arg != cfg.fakeSlotIndex) return;
                        Object v = provider.get(cfg);
                        if (v != null) param.setResult(v);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": " + name + "(int) hook failed: " + t);
                    }
                }
            });
            XposedBridge.log(TAG + ": hooked TelephonyManager." + name + "(int)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": skip TelephonyManager." + name + "(int) (" + t + ")");
        }
    }

    /** 带一个 int 参数、含义可能是 subId 也可能是 slotIndex 的方法：两种都认。 */
    private static void hookIntArg(String name, ValueProvider provider) {
        try {
            XposedHelpers.findAndHookMethod(TelephonyManager.class, name, int.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        FakeConfig cfg = FakeConfig.get();
                        if (!cfg.injected()) return;
                        Object arg = param.args[0];
                        if (!(arg instanceof Integer)) return;
                        int a = (Integer) arg;
                        if (a != cfg.fakeSubId && a != cfg.fakeSlotIndex) return;
                        Object v = provider.get(cfg);
                        if (v != null) param.setResult(v);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": " + name + "(int) hook failed: " + t);
                    }
                }
            });
            XposedBridge.log(TAG + ": hooked TelephonyManager." + name + "(int)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": skip TelephonyManager." + name + "(int) (" + t + ")");
        }
    }

    /** 无参、但通过实例的 mSubId 判断属于哪张卡的 TelephonyManager 方法。 */
    private static void hookSubIdScoped(String name, ValueProvider provider) {
        try {
            XposedHelpers.findAndHookMethod(TelephonyManager.class, name, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        FakeConfig cfg = FakeConfig.get();
                        if (!cfg.injected()) return;
                        Object subId = ReflectUtil.getField(param.thisObject, "mSubId");
                        if (!(subId instanceof Integer) || (Integer) subId != cfg.fakeSubId) return;
                        Object v = provider.get(cfg);
                        if (v != null) param.setResult(v);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": " + name + "() hook failed: " + t);
                    }
                }
            });
            XposedBridge.log(TAG + ": hooked TelephonyManager." + name + "()");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": skip TelephonyManager." + name + "() (" + t + ")");
        }
    }

    /** 双卡设备本身 getActiveModemCount 就是 2，这里只做兜底。 */
    private static void hookModemCount(String name) {
        try {
            XposedHelpers.findAndHookMethod(TelephonyManager.class, name, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        FakeConfig cfg = FakeConfig.get();
                        if (!cfg.injected()) return;
                        Object r = param.getResult();
                        if (r instanceof Integer && (Integer) r < 2) param.setResult(2);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": skip TelephonyManager." + name + "() (" + t + ")");
        }
    }
}
