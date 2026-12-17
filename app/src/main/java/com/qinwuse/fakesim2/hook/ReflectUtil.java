package com.qinwuse.fakesim2.hook;

import android.content.Context;
import android.os.Parcel;
import android.os.Parcelable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** 反射与 Parcel 克隆工具，全部吞异常，避免把异常带进系统进程。 */
public final class ReflectUtil {

    private ReflectUtil() {
    }

    /**
     * 拿一个可用的系统 Context：
     *  - system_server 里：ActivityThread.getSystemContext()
     *  - SystemUI 等应用进程里：同样先试 getSystemContext()，失败再退回 currentApplication()
     */
    public static Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method current = at.getDeclaredMethod("currentActivityThread");
            current.setAccessible(true);
            Object thread = current.invoke(null);
            if (thread != null) {
                try {
                    Method getCtx = at.getDeclaredMethod("getSystemContext");
                    getCtx.setAccessible(true);
                    Context c = (Context) getCtx.invoke(thread);
                    if (c != null) return c;
                } catch (Throwable ignored) {
                }
            }
            try {
                Method curApp = at.getDeclaredMethod("currentApplication");
                curApp.setAccessible(true);
                Context app = (Context) curApp.invoke(null);
                if (app != null) return app;
            } catch (Throwable ignored) {
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 优先拿当前进程的应用 Context（SystemUI 进程里是 SystemUI，包名 com.android.systemui，
     * 持有 READ_PRIVILEGED_PHONE_STATE，查订阅/信号不会因权限返回 null）；
     * system_server 里没有 Application，退回系统 Context。
     */
    public static Context preferredContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method curApp = at.getDeclaredMethod("currentApplication");
            curApp.setAccessible(true);
            Context app = (Context) curApp.invoke(null);
            if (app != null) return app;
        } catch (Throwable ignored) {
        }
        return systemContext();
    }

    /** 通过 Parcel 往返做一份 Parcelable 的深拷贝（SubscriptionInfo / ServiceState / SignalStrength 都适用）。 */
    @SuppressWarnings("unchecked")
    public static Object cloneParcelable(Object src) {
        if (!(src instanceof Parcelable)) return null;
        Parcel p = null;
        try {
            Field creatorField = src.getClass().getField("CREATOR");
            Parcelable.Creator<?> creator = (Parcelable.Creator<?>) creatorField.get(null);
            p = Parcel.obtain();
            ((Parcelable) src).writeToParcel(p, 0);
            p.setDataPosition(0);
            return creator.createFromParcel(p);
        } catch (Throwable t) {
            return null;
        } finally {
            if (p != null) {
                try {
                    p.recycle();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static boolean setField(Object target, String name, Object value) {
        if (target == null) return false;
        Class<?> c = target.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return true;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return false;
            }
        }
        return false;
    }

    public static Object getField(Object target, String name) {
        if (target == null) return null;
        Class<?> c = target.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }
}
