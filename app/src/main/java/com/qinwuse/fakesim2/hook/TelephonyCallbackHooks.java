package com.qinwuse.fakesim2.hook;

import android.os.Handler;
import android.os.Looper;
import android.telephony.PhoneStateListener;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;

import com.qinwuse.fakesim2.FakeConfig;
import com.qinwuse.fakesim2.ModuleEntry;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 给 SystemUI 的假卡 2 喂"电话状态回调"。
 *
 * 为什么需要：SystemUI 的状态栏 pipeline 不是每次都去主动查 TelephonyManager，而是
 * 通过 createForSubscriptionId(subId).registerTelephonyCallback(executor, callback) 注册回调，
 * 等系统推 onServiceStateChanged / onSignalStrengthsChanged。假 subId=100 在真实 TelephonyRegistry
 * 里不存在，永远不会有事件，所以这里拦截注册：
 *   - 对 mSubId == fakeSubId 的 TelephonyManager：不向真实 registry 注册（避免抛异常），
 *     自己保存 (executor, callback)；
 *   - 立即用假 ServiceState / SignalStrength 回调一次，并起一个守护线程每 1.5 秒看配置，
 *     信号格或运营商变了就再推一次。
 *
 * 只做"推给回调"，不碰 SystemUI 私有类；callback 的监听方法用反射调用，找不到就跳过。
 */
public final class TelephonyCallbackHooks {

    private static final String TAG = ModuleEntry.TAG;
    private static final long PUMP_INTERVAL_MS = 1500L;

    private static final List<Reg> REGS = new CopyOnWriteArrayList<>();
    private static volatile String sLastSig = "";
    private static volatile boolean sPumpStarted = false;
    private static volatile boolean sDispatchErrLogged = false;

    private static final class Reg {
        final Executor executor;
        final Object callback;

        Reg(Executor executor, Object callback) {
            this.executor = executor;
            this.callback = callback;
        }
    }

    private TelephonyCallbackHooks() {
    }

    public static void install(ClassLoader cl) {
        hookRegister("registerTelephonyCallback", Executor.class, TelephonyCallback.class);
        hookRegister("registerTelephonyCallback", int.class, Executor.class, TelephonyCallback.class);
        hookListen();
        hookUnregister();
    }

    private static void hookRegister(String name, Class<?>... params) {
        try {
            Object[] args = new Object[params.length + 1];
            System.arraycopy(params, 0, args, 0, params.length);
            args[params.length] = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        FakeConfig cfg = FakeConfig.get();
                        if (!cfg.enabled) return;
                        if (!isFakeCall(param, cfg)) return;

                        // 不向真实 TelephonyRegistry 注册假 subId，直接吞掉这次调用
                        param.setResult(null);
                        // 断连隐藏模式下假卡已从订阅列表消失，不再登记/推送
                        if (!cfg.injected()) return;

                        int n = param.args.length;
                        Executor ex = (Executor) param.args[n - 2];
                        Object cb = param.args[n - 1];
                        if (ex == null || cb == null) return;
                        register(new Reg(ex, cb), cfg);
                    } catch (Throwable t) {
                        ModuleEntry.log(name + " hook failed: " + t);
                    }
                }
            };
            XposedHelpers.findAndHookMethod(TelephonyManager.class, name, args);
            ModuleEntry.log("hooked TelephonyManager." + name + "/" + params.length);
        } catch (Throwable t) {
            ModuleEntry.log("skip TelephonyManager." + name + "/" + params.length + " (" + t + ")");
        }
    }

    private static void hookListen() {
        try {
            XposedHelpers.findAndHookMethod(TelephonyManager.class, "listen",
                    PhoneStateListener.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.enabled) return;
                                if (!isFakeCall(param, cfg)) return;
                                Object listener = param.args[0];
                                if (!(listener instanceof PhoneStateListener)) return;
                                param.setResult(null);
                                if (!cfg.injected()) return;
                                Executor ex = runnable -> new Handler(Looper.getMainLooper()).post(runnable);
                                register(new Reg(ex, listener), cfg);
                            } catch (Throwable t) {
                                ModuleEntry.log("listen hook failed: " + t);
                            }
                        }
                    });
            ModuleEntry.log("hooked TelephonyManager.listen");
        } catch (Throwable t) {
            ModuleEntry.log("skip TelephonyManager.listen (" + t + ")");
        }
    }

    /** 注销回调时从列表移除，避免继续给已销毁的 callback 推事件。 */
    private static void hookUnregister() {
        try {
            XposedHelpers.findAndHookMethod(TelephonyManager.class, "unregisterTelephonyCallback",
                    TelephonyCallback.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object cb = param.args[0];
                                if (cb == null) return;
                                for (Reg r : REGS) {
                                    if (r.callback == cb) {
                                        REGS.remove(r);
                                        break;
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            ModuleEntry.log("hooked TelephonyManager.unregisterTelephonyCallback");
        } catch (Throwable t) {
            ModuleEntry.log("skip TelephonyManager.unregisterTelephonyCallback (" + t + ")");
        }
    }

    /** 判断这次调用是不是针对假卡（TM 实例 mSubId == fakeSubId，或第一个 int 参数 == fakeSubId）。 */
    private static boolean isFakeCall(XC_MethodHook.MethodHookParam param, FakeConfig cfg) {
        Object sub = ReflectUtil.getField(param.thisObject, "mSubId");
        if (sub instanceof Integer && (Integer) sub == cfg.fakeSubId) return true;
        if (param.args.length > 0 && param.args[0] instanceof Integer
                && (Integer) param.args[0] == cfg.fakeSubId) {
            return true;
        }
        return false;
    }

    private static void register(Reg reg, FakeConfig cfg) {
        // 同一个 callback 重复注册时替换，避免重复推送
        for (Reg r : REGS) {
            if (r.callback == reg.callback) return;
        }
        REGS.add(reg);
        ModuleEntry.log("fake sub callback registered: " + reg.callback.getClass().getName()
                + ", total=" + REGS.size());
        ensurePump();
        // 立即推一次当前状态（延迟 200ms，等 SystemUI 把注册流程走完；用独立线程 sleep，别卡主线程）
        try {
            final Executor ex = reg.executor;
            final Object cb = reg.callback;
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(200);
                    ex.execute(() -> dispatch(cb, FakeConfig.get()));
                } catch (Throwable ignored) {
                }
            }, "FakeSim2Init");
            t.setDaemon(true);
            t.start();
        } catch (Throwable t) {
            ModuleEntry.log("initial dispatch failed: " + t);
        }
    }

    private static void ensurePump() {
        if (sPumpStarted) return;
        sPumpStarted = true;
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(PUMP_INTERVAL_MS);
                    if (REGS.isEmpty()) continue;
                    FakeConfig cfg = FakeConfig.get();
                    if (!cfg.injected()) continue;
                    String sig = cfg.signalLevel + "|" + cfg.carrierName + "|" + cfg.mcc + "|" + cfg.mnc
                            + "|" + cfg.enabled + "|" + cfg.online + "|" + cfg.hideWhenOffline;
                    if (sig.equals(sLastSig)) continue;
                    sLastSig = sig;
                    // 断连隐藏模式下假卡不在订阅列表里，不推状态
                    if (!cfg.injected()) continue;
                    for (Reg r : REGS) {
                        try {
                            r.executor.execute(() -> dispatch(r.callback, cfg));
                        } catch (Throwable ignored) {
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }, "FakeSim2Pump");
        t.setDaemon(true);
        t.start();
    }

    /** 推一次假状态给某个 callback。所有异常吞掉，绝不能影响 SystemUI。 */
    private static void dispatch(Object callback, FakeConfig cfg) {
        try {
            if (!cfg.injected()) return;
            ServiceState ss = ServiceStateFactory.build(cfg);
            if (ss != null) invoke(callback, "onServiceStateChanged", ServiceState.class, ss);

            SignalStrength sig = SignalStrengthFactory.build(cfg);
            if (sig != null) invoke(callback, "onSignalStrengthsChanged", SignalStrength.class, sig);

            if (!sDispatchErrLogged) {
                sDispatchErrLogged = true;
                ModuleEntry.log("dispatch first ok: ss=" + (ss != null) + " sig=" + (sig != null)
                        + " online=" + cfg.online + " level=" + cfg.signalLevel);
            }
            Object di = buildDisplayInfo();
            if (di != null) invoke(callback, "onDisplayInfoChanged", di.getClass(), di);
        } catch (Throwable t) {
            if (!sDispatchErrLogged) {
                sDispatchErrLogged = true;
                ModuleEntry.log("dispatch failed: " + t);
            }
        }
    }

    /** 尝试构造 TelephonyDisplayInfo(NR, NR_NSA, false) 用来显示 5G 图标；失败就跳过。 */
    private static Object buildDisplayInfo() {
        try {
            Class<?> c = Class.forName("android.telephony.TelephonyDisplayInfo");
            int override = 0;
            try {
                override = c.getField("OVERRIDE_NETWORK_TYPE_NR_NSA").getInt(null);
            } catch (Throwable ignored) {
            }
            for (Constructor<?> ctor : c.getDeclaredConstructors()) {
                Class<?>[] p = ctor.getParameterTypes();
                if (p.length == 3 && p[0] == int.class && p[1] == int.class && p[2] == boolean.class) {
                    ctor.setAccessible(true);
                    return ctor.newInstance(TelephonyManager.NETWORK_TYPE_NR, override, false);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void invoke(Object callback, String name, Class<?> paramType, Object arg) {
        try {
            Method m = findMethod(callback.getClass(), name, paramType);
            if (m == null) return;
            m.setAccessible(true);
            m.invoke(callback, arg);
        } catch (Throwable t) {
            if (!sDispatchErrLogged) {
                sDispatchErrLogged = true;
                ModuleEntry.log("invoke " + name + " failed: " + t);
            }
        }
    }

    private static Method findMethod(Class<?> c, String name, Class<?> paramType) {
        Class<?> cur = c;
        while (cur != null && cur != Object.class) {
            try {
                return cur.getDeclaredMethod(name, paramType);
            } catch (NoSuchMethodException e) {
                for (Class<?> itf : cur.getInterfaces()) {
                    try {
                        return itf.getMethod(name, paramType);
                    } catch (NoSuchMethodException ignored) {
                    }
                }
                cur = cur.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }
}
