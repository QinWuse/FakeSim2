package com.qinwuse.fakesim2.hook;

import android.content.Context;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import com.qinwuse.fakesim2.FakeConfig;
import com.qinwuse.fakesim2.ModuleEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 让系统"看到"一条额外的订阅（卡 2）。
 *
 * 思路：克隆真实卡 1 的 SubscriptionInfo（Parcel 往返），再用反射把字段改成假卡的值。
 * 这样不用碰各版本差异巨大的隐藏构造器。
 * 前提：卡槽 1 里有一张能读到的真实卡，否则 buildFake 返回 null（见 TODO）。
 *
 * 另外：如果卡槽 fakeSlotIndex 上已经插了真卡（真实订阅占了这个槽），buildFake 会返回 null，
 * 即"真卡优先"——把 U30 Pro 的卡拔出来插到手机卡 2 时，不需要改模块也能正常工作。
 */
public final class SubscriptionHooks {

    private static final String TAG = ModuleEntry.TAG;
    /** 防止 buildFake 内部调 getActiveSubscriptionInfoList 时递归。 */
    private static final ThreadLocal<Boolean> IN_HOOK = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static volatile boolean sBuildFailedLogged = false;
    private static volatile boolean sBuildOkLogged = false;
    private static volatile boolean sListLogged = false;
    /** 缓存一份真实的 SubscriptionInfo 作克隆模板（hook 拿到的真实结果或自己查到的）。 */
    private static volatile SubscriptionInfo sTemplate;

    private SubscriptionHooks() {
    }

    public static void install(ClassLoader cl) {
        // getActiveSubscriptionInfoList 各版本重载不同，逐个尝试
        hookList("getActiveSubscriptionInfoList");
        hookList("getActiveSubscriptionInfoList", String.class);
        hookList("getActiveSubscriptionInfoList", String.class, String.class);
        // 实机（HyperOS 4 / Android 17）信号栏 pipeline 的 MobileConnectionsRepositoryImpl
        // 走的是 getCompleteActiveSubscriptionInfoList()，必须一起 hook，否则状态栏看不到假卡
        hookList("getCompleteActiveSubscriptionInfoList");

        hookCount();
        hookCountMax();
        hookGetById();
        hookGetBySlot();
        hookSlotIndex();
        hookSubscriptionIds();
        hookIsValid();
        hookSubscriptionListeners();
    }

    // ================= 订阅变化通知（断连隐藏假卡时刷新状态栏） =================

    /** 记录各进程（主要是 SystemUI）注册的 OnSubscriptionsChangedListener。 */
    private static final List<Object> SUB_LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile boolean sWatchStarted = false;
    private static volatile boolean sLastInjected = true;

    private static void hookSubscriptionListeners() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "addOnSubscriptionsChangedListener",
                    java.util.concurrent.Executor.class,
                    SubscriptionManager.OnSubscriptionsChangedListener.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object l = param.args[1];
                                if (l == null) return;
                                boolean exists = false;
                                for (Object old : SUB_LISTENERS) {
                                    if (old == l) {
                                        exists = true;
                                        break;
                                    }
                                }
                                if (!exists) SUB_LISTENERS.add(l);
                                ensureWatch();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            ModuleEntry.log("hooked SubscriptionManager.addOnSubscriptionsChangedListener/2");
        } catch (Throwable t) {
            ModuleEntry.log("skip addOnSubscriptionsChangedListener/2 (" + t + ")");
        }
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "addOnSubscriptionsChangedListener",
                    SubscriptionManager.OnSubscriptionsChangedListener.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object l = param.args[0];
                                if (l == null) return;
                                boolean exists = false;
                                for (Object old : SUB_LISTENERS) {
                                    if (old == l) {
                                        exists = true;
                                        break;
                                    }
                                }
                                if (!exists) SUB_LISTENERS.add(l);
                                ensureWatch();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            ModuleEntry.log("hooked SubscriptionManager.addOnSubscriptionsChangedListener/1");
        } catch (Throwable t) {
            ModuleEntry.log("skip addOnSubscriptionsChangedListener/1 (" + t + ")");
        }
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "removeOnSubscriptionsChangedListener",
                    SubscriptionManager.OnSubscriptionsChangedListener.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                SUB_LISTENERS.remove(param.args[0]);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
        } catch (Throwable t) {
            ModuleEntry.log("skip removeOnSubscriptionsChangedListener (" + t + ")");
        }
    }

    private static void ensureWatch() {
        if (sWatchStarted) return;
        sWatchStarted = true;
        sLastInjected = FakeConfig.get().injected();
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(600L);
                    if (SUB_LISTENERS.isEmpty()) continue;
                    FakeConfig cfg = FakeConfig.get();
                    boolean now = cfg.injected();
                    if (now == sLastInjected) continue;
                    sLastInjected = now;
                    ModuleEntry.log("injected state -> " + now + " (online=" + cfg.online
                            + "), notify listeners=" + SUB_LISTENERS.size());
                    for (Object l : SUB_LISTENERS) {
                        try {
                            java.lang.reflect.Method m = l.getClass().getMethod("onSubscriptionsChanged");
                            m.setAccessible(true);
                            m.invoke(l);
                        } catch (Throwable ignored) {
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }, "FakeSim2SubWatch");
        t.setDaemon(true);
        t.start();
    }

    private static void hookList(String name, Class<?>... params) {
        try {
            Object[] args = new Object[params.length + 1];
            System.arraycopy(params, 0, args, 0, params.length);
            args[params.length] = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        FakeConfig cfg = FakeConfig.get();
                        if (!cfg.injected()) return;
                        if (Boolean.TRUE.equals(IN_HOOK.get())) return;

                        @SuppressWarnings("unchecked")
                        List<SubscriptionInfo> real = (List<SubscriptionInfo>) param.getResult();
                        // 把调用方拿到的真实列表直接当模板：调用方有权限，列表里就是真卡
                        SubscriptionInfo fake = buildFake(cfg, real);
                        if (fake == null) return;

                        List<SubscriptionInfo> out = new ArrayList<>();
                        if (real != null) {
                            for (SubscriptionInfo info : real) {
                                if (info != null && info.getSubscriptionId() != cfg.fakeSubId) out.add(info);
                            }
                        }
                        out.add(fake);
                        param.setResult(out);
                        if (!sListLogged) {
                            sListLogged = true;
                            ModuleEntry.log("injected fake sub into " + name + "/" + params.length
                                    + " realSize=" + (real == null ? -1 : real.size()) + " outSize=" + out.size());
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": list hook failed: " + t);
                    }
                }
            };
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, name, args);
            ModuleEntry.log("hooked SubscriptionManager." + name + "/" + params.length);
        } catch (Throwable t) {
            // 某些版本没有这个重载，忽略
            XposedBridge.log(TAG + ": skip SubscriptionManager." + name + "/" + params.length + " (" + t + ")");
        }
    }

    private static void hookCount() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "getActiveSubscriptionInfoCount",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.injected()) return;
                                if (Boolean.TRUE.equals(IN_HOOK.get())) return;
                                Object r = param.getResult();
                                if (!(r instanceof Integer)) return;
                                if (buildFake(cfg) != null) param.setResult((Integer) r + 1);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked SubscriptionManager.getActiveSubscriptionInfoCount");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook count failed: " + t);
        }
    }

    private static void hookCountMax() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "getActiveSubscriptionInfoCountMax",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.injected()) return;
                                Object r = param.getResult();
                                if (r instanceof Integer && (Integer) r < cfg.fakeSlotIndex + 1) {
                                    param.setResult(cfg.fakeSlotIndex + 1);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked SubscriptionManager.getActiveSubscriptionInfoCountMax");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook countMax failed: " + t);
        }
    }

    private static void hookGetById() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "getActiveSubscriptionInfo", int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.injected()) return;
                                if (Boolean.TRUE.equals(IN_HOOK.get())) return;
                                Object arg = param.args[0];
                                if (!(arg instanceof Integer) || (Integer) arg != cfg.fakeSubId) return;
                                SubscriptionInfo fake = buildFake(cfg);
                                if (fake != null) param.setResult(fake);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked SubscriptionManager.getActiveSubscriptionInfo(int)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook getActiveSubscriptionInfo failed: " + t);
        }
    }

    /** 按卡槽查订阅：SystemUI 的新版 pipeline 很可能按 slot 逐个取。 */
    private static void hookGetBySlot() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "getActiveSubscriptionInfoForSimSlotIndex",
                    int.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.injected()) return;
                                if (Boolean.TRUE.equals(IN_HOOK.get())) return;
                                Object arg = param.args[0];
                                if (!(arg instanceof Integer) || (Integer) arg != cfg.fakeSlotIndex) return;
                                SubscriptionInfo fake = buildFake(cfg);
                                if (fake != null) param.setResult(fake);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked SubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(int)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook getActiveSubscriptionInfoForSimSlotIndex failed: " + t);
        }
    }

    private static void hookSlotIndex() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "getSlotIndex", int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.injected()) return;
                                Object arg = param.args[0];
                                if (arg instanceof Integer && (Integer) arg == cfg.fakeSubId) {
                                    param.setResult(cfg.fakeSlotIndex);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked SubscriptionManager.getSlotIndex(int)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook getSlotIndex failed: " + t);
        }
    }

    private static void hookSubscriptionIds() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "getSubscriptionIds", int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.injected()) return;
                                if (Boolean.TRUE.equals(IN_HOOK.get())) return;
                                Object arg = param.args[0];
                                if (!(arg instanceof Integer) || (Integer) arg != cfg.fakeSlotIndex) return;
                                // 真卡占了槽就不加
                                if (buildFake(cfg) == null) return;
                                int[] real = (int[]) param.getResult();
                                int[] out;
                                if (real == null) {
                                    out = new int[]{cfg.fakeSubId};
                                } else {
                                    for (int id : real) if (id == cfg.fakeSubId) return;
                                    out = new int[real.length + 1];
                                    System.arraycopy(real, 0, out, 0, real.length);
                                    out[real.length] = cfg.fakeSubId;
                                }
                                param.setResult(out);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked SubscriptionManager.getSubscriptionIds(int)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook getSubscriptionIds failed: " + t);
        }
    }

    private static void hookIsValid() {
        try {
            XposedHelpers.findAndHookMethod(SubscriptionManager.class, "isValidSubscriptionId", int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                FakeConfig cfg = FakeConfig.get();
                                if (!cfg.injected()) return;
                                Object arg = param.args[0];
                                if (arg instanceof Integer && (Integer) arg == cfg.fakeSubId) {
                                    param.setResult(true);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked SubscriptionManager.isValidSubscriptionId(int)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook isValidSubscriptionId failed: " + t);
        }
    }

    /**
     * 构造假 SubscriptionInfo；返回 null 表示不该注入（真卡已占用该槽，或没有模板可克隆）。
     */
    private static SubscriptionInfo buildFake(FakeConfig cfg) {
        return buildFake(cfg, null);
    }

    /**
     * 构造假 SubscriptionInfo；返回 null 表示不该注入（真卡已占用该槽，或没有模板可克隆）。
     * @param realFromCaller 调用方（有权限）拿到的真实订阅列表，可为 null
     */
    private static SubscriptionInfo buildFake(FakeConfig cfg, List<SubscriptionInfo> realFromCaller) {
        if (!cfg.injected()) return null;
        if (Boolean.TRUE.equals(IN_HOOK.get())) return null;
        IN_HOOK.set(Boolean.TRUE);
        try {
            SubscriptionInfo template = pickTemplate(cfg, realFromCaller);
            if (template == null) {
                template = pickTemplate(cfg, queryRealList());
            }
            if (template == null) {
                // 缓存里可能有之前 hook 拿到的真卡模板
                SubscriptionInfo cached = sTemplate;
                if (cached != null && cached.getSubscriptionId() != cfg.fakeSubId
                        && cached.getSimSlotIndex() != cfg.fakeSlotIndex) {
                    template = cached;
                }
            }
            if (template == null) {
                logBuildFailedOnce("no real subscription template");
                return null;
            }
            sTemplate = template;

            Object cloned = ReflectUtil.cloneParcelable(template);
            if (!(cloned instanceof SubscriptionInfo)) {
                logBuildFailedOnce("cloneParcelable returned " + cloned);
                return null;
            }
            SubscriptionInfo fake = (SubscriptionInfo) cloned;

            // 字段名按 AOSP SubscriptionInfo；不同版本若改名，setField 会静默返回 false，日志里能看到
            ReflectUtil.setField(fake, "mId", cfg.fakeSubId);
            ReflectUtil.setField(fake, "mSimSlotIndex", cfg.fakeSlotIndex);
            ReflectUtil.setField(fake, "mCarrierName", cfg.carrierName);
            ReflectUtil.setField(fake, "mDisplayName", cfg.carrierName);
            ReflectUtil.setField(fake, "mNumber", cfg.phoneNumber);
            ReflectUtil.setField(fake, "mIccId", cfg.iccId);
            ReflectUtil.setField(fake, "mCountryIso", "cn");
            ReflectUtil.setField(fake, "mMcc", cfg.mcc);
            ReflectUtil.setField(fake, "mMnc", cfg.mnc);
            ReflectUtil.setField(fake, "mMccString", String.valueOf(cfg.mcc));
            ReflectUtil.setField(fake, "mMncString", String.format("%02d", cfg.mnc));
            ReflectUtil.setField(fake, "mIsEmbedded", false);
            ReflectUtil.setField(fake, "mSubscriptionType", 0);
            // 信号栏 pipeline 会过滤 areUiccApplicationsEnabled()==false 的订阅，必须置 true
            ReflectUtil.setField(fake, "mAreUiccApplicationsEnabled", true);
            ReflectUtil.setField(fake, "mUiccApplicationsEnabled", true);
            if (!sBuildOkLogged) {
                sBuildOkLogged = true;
                ModuleEntry.log("buildFake ok: subId=" + cfg.fakeSubId + " slot=" + cfg.fakeSlotIndex
                        + " carrier=" + cfg.carrierName + " level=" + cfg.signalLevel
                        + " uiccEnabled=" + ReflectUtil.getField(fake, "mAreUiccApplicationsEnabled"));
            }
            return fake;
        } catch (Throwable t) {
            logBuildFailedOnce(t.toString());
            return null;
        } finally {
            IN_HOOK.set(Boolean.FALSE);
        }
    }

    /**
     * 从真实列表里挑模板；若发现真卡已经占了 fakeSlotIndex，返回 null 表示"真卡优先"不注入。
     */
    private static SubscriptionInfo pickTemplate(FakeConfig cfg, List<SubscriptionInfo> real) {
        if (real == null) return null;
        SubscriptionInfo template = null;
        for (SubscriptionInfo info : real) {
            if (info == null) continue;
            if (info.getSubscriptionId() == cfg.fakeSubId) continue;
            // 真卡已经在这个槽：真卡优先，不注入假卡
            if (info.getSimSlotIndex() == cfg.fakeSlotIndex) return null;
            if (template == null) template = info;
        }
        return template;
    }

    /** 用当前进程有权限的 Context 查真实订阅列表（SystemUI 进程里查得到；system_server 里可能为 null）。 */
    private static List<SubscriptionInfo> queryRealList() {
        try {
            Context ctx = ReflectUtil.preferredContext();
            if (ctx == null) return null;
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            if (sm == null) return null;
            return sm.getActiveSubscriptionInfoList();
        } catch (Throwable t) {
            return null;
        }
    }

    private static void logBuildFailedOnce(String why) {
        if (sBuildFailedLogged) return;
        sBuildFailedLogged = true;
        ModuleEntry.log("buildFake skipped: " + why);
    }
}
