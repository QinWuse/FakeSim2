package com.qinwuse.fakesim2.hook;

import android.content.Context;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;

import com.qinwuse.fakesim2.FakeConfig;
import com.qinwuse.fakesim2.ModuleEntry;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 构造假的 SignalStrength。
 *
 * 做法：克隆默认卡的真实 SignalStrength（Parcel 往返），再把其中每个 CellSignalStrength 的
 * level 字段强制改成配置的 0~4 格。
 *
 * 实机（Android 17 / HyperOS 4）验证：
 *   - SignalStrength 不再有 mCellSignalStrengths 列表，而是 mGsm / mLte / mNr / mWcdma / mCdma / mTdscdma 六个字段；
 *   - HyperOS 状态栏读的是 SignalStrength.getMiuiLevel()，它取 CellSignalStrength.getMiuiLevel()，
 *     即 max(mOptimizedLevel, mMiuiLevel) —— 字段名是 mMiuiLevel，不是 miuiLevel。
 * 两套字段都打一遍，兼容旧版本。
 */
public final class SignalStrengthFactory {

    private static final String TAG = ModuleEntry.TAG;
    private static final String[] CELL_FIELDS = {
            "mNr", "mLte", "mGsm", "mWcdma", "mCdma", "mTdscdma"
    };
    private static volatile boolean sLogged;

    private SignalStrengthFactory() {
    }

    public static SignalStrength build(FakeConfig cfg) {
        try {
            SignalStrength real = realSignalStrength();
            if (real == null) return null;
            Object cloned = ReflectUtil.cloneParcelable(real);
            if (!(cloned instanceof SignalStrength)) return null;
            SignalStrength fake = (SignalStrength) cloned;
            int level = cfg.online ? cfg.signalLevel : 0;
            forceLevel(fake, level);
            if (!sLogged) {
                sLogged = true;
                ModuleEntry.log("SignalStrengthFactory: level=" + level
                        + " getLevel=" + fake.getLevel()
                        + " getMiuiLevel=" + miuiLevel(fake));
            }
            return fake;
        } catch (Throwable t) {
            ModuleEntry.log("SignalStrengthFactory.build failed: " + t);
            return null;
        }
    }

    private static int miuiLevel(SignalStrength s) {
        try {
            Method m = SignalStrength.class.getMethod("getMiuiLevel");
            Object r = m.invoke(s);
            return r instanceof Integer ? (Integer) r : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static void forceLevel(SignalStrength s, int level) {
        // 1) Android 17 的直接字段
        for (String name : CELL_FIELDS) {
            Object css = ReflectUtil.getField(s, name);
            if (css != null) patchCell(css, level);
        }
        // 2) 旧版本列表字段
        Object listObj = ReflectUtil.getField(s, "mCellSignalStrengths");
        if (listObj instanceof List) {
            for (Object css : (List<?>) listObj) {
                if (css != null) patchCell(css, level);
            }
        }
        // 3) 兜底：SignalStrength 自身
        ReflectUtil.setField(s, "mLevel", level);
    }

    private static void patchCell(Object css, int level) {
        ReflectUtil.setField(css, "mLevel", level);
        // HyperOS：mMiuiLevel / mOptimizedLevel 是真实字段名
        ReflectUtil.setField(css, "mMiuiLevel", level);
        ReflectUtil.setField(css, "mOptimizedLevel", level);
        // 兼容某些版本的命名
        ReflectUtil.setField(css, "miuiLevel", level);
    }

    private static SignalStrength realSignalStrength() {
        try {
            Context ctx = ReflectUtil.preferredContext();
            if (ctx == null) return null;
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm == null) return null;
            return tm.getSignalStrength();
        } catch (Throwable t) {
            return null;
        }
    }
}
