package com.qinwuse.fakesim2.hook;

import android.content.Context;
import android.telephony.ServiceState;
import android.telephony.TelephonyManager;

import com.qinwuse.fakesim2.FakeConfig;

import java.util.List;

/**
 * 构造假的 ServiceState：在真实卡的 ServiceState 上克隆，再改成"已注册在服务中 + NR + 运营商名"。
 *
 * 字段名按 AOSP：Android 13 及以前用 mVoiceRegState / mDataRegState / mRil*RadioTechnology；
 * Android 14+ 增加了 mNetworkRegistrationInfos（List，不是数组）。
 * cfg.online == false 时构造"无服务"状态（U30 Pro 断连/WiFi 切走时用）。
 */
public final class ServiceStateFactory {

    private static final String TAG = "FakeSim2";

    private ServiceStateFactory() {
    }

    public static ServiceState build(FakeConfig cfg) {
        try {
            ServiceState real = realServiceState();
            if (real == null) return null;
            Object cloned = ReflectUtil.cloneParcelable(real);
            if (!(cloned instanceof ServiceState)) return null;
            ServiceState fake = (ServiceState) cloned;
            patch(fake, cfg);
            return fake;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void patch(ServiceState s, FakeConfig cfg) {
        boolean online = cfg.online;
        int regState = online ? 0 : 1; // 0=IN_SERVICE, 1=OUT_OF_SERVICE
        int netRegState = online ? 1 : 0; // NetworkRegistrationInfo: 1=HOME, 0=NOT_REG_OR_SEARCHING
        String longName = online ? cfg.operatorAlphaLong : "";
        String shortName = online ? cfg.operatorAlphaShort : "";

        ReflectUtil.setField(s, "mVoiceRegState", regState);
        ReflectUtil.setField(s, "mDataRegState", regState);
        ReflectUtil.setField(s, "mOperatorAlphaLong", longName);
        ReflectUtil.setField(s, "mOperatorAlphaShort", shortName);
        ReflectUtil.setField(s, "mOperatorAlphaLongRaw", longName);
        ReflectUtil.setField(s, "mOperatorAlphaShortRaw", shortName);
        ReflectUtil.setField(s, "mRoaming", false);
        // NETWORK_TYPE_NR = 20
        ReflectUtil.setField(s, "mRilVoiceRadioTechnology", online ? 20 : 0);
        ReflectUtil.setField(s, "mRilDataRadioTechnology", online ? 20 : 0);

        // Android 14+ 的 NetworkRegistrationInfo：可能是 List，也可能是数组
        Object infos = ReflectUtil.getField(s, "mNetworkRegistrationInfos");
        if (infos instanceof List) {
            for (Object info : (List<?>) infos) {
                patchRegInfo(info, netRegState, online, longName, shortName);
            }
        } else if (infos instanceof Object[]) {
            for (Object info : (Object[]) infos) {
                patchRegInfo(info, netRegState, online, longName, shortName);
            }
        }
    }

    private static void patchRegInfo(Object info, int netRegState, boolean online,
                                     String longName, String shortName) {
        if (info == null) return;
        ReflectUtil.setField(info, "mRegistrationState", netRegState);
        ReflectUtil.setField(info, "mNetworkRegistrationState", netRegState);
        ReflectUtil.setField(info, "mAccessNetworkTechnology", online ? 20 : 0);
        ReflectUtil.setField(info, "mRoaming", false);
        Object cell = ReflectUtil.getField(info, "mCellIdentity");
        if (cell != null) {
            ReflectUtil.setField(cell, "mAlphaLong", longName);
            ReflectUtil.setField(cell, "mAlphaShort", shortName);
        }
    }

    private static ServiceState realServiceState() {
        try {
            Context ctx = ReflectUtil.preferredContext();
            if (ctx == null) return null;
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm == null) return null;
            return tm.getServiceState();
        } catch (Throwable t) {
            return null;
        }
    }
}
