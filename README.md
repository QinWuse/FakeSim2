# U30Pro-FakeSim2

将中兴 U30 Pro 随身 WiFi 的移动网络信号映射为手机状态栏第二组信号（卡 2）的 LSPosed 模块，面向 HyperOS 4 / Android 17。

![Android](https://img.shields.io/badge/Android-17%20%2F%20HyperOS%204-3482FF)
![LSPosed](https://img.shields.io/badge/LSPosed-API%2093%2B-3DDC84)
![Version](https://img.shields.io/badge/version-0.3.1-blue)
![License](https://img.shields.io/badge/license-All%20Rights%20Reserved-lightgrey)

![效果预览](docs/screenshot.jpg)

手机仅插入一张真实 SIM 卡，连接 U30 Pro 的 WiFi 后，状态栏会额外显示一组信号（5G 标识、信号格数、运营商名称），与卡槽 2 插卡时的显示一致。第二组信号的格数、运营商与在线状态随 U30 Pro 实时变化；U30 Pro 更换 SIM 卡后，手机端显示的运营商同步切换。

## 说明

- 本项目仅伪造显示层与系统 API 返回值，包括状态栏图标、`SubscriptionManager`、`TelephonyManager`、`ServiceState`、`SignalStrength`、`TelephonyCallback` 等。
- 不提供真实通话、短信或蜂窝数据，也无法通过需要真实 SIM 鉴权的校验（SIM 鉴权在基带与运营商核心网完成，WiFi/USB 仅提供 IP 层连接）。
- 实际网络出口仍为 WiFi / USB 共享，即 U30 Pro。
- 本项目仅供学习、研究与个人设备使用，请遵守当地法律法规及运营商条款。

---

## 目录

- [功能特性](#功能特性)
- [工作原理](#工作原理)
- [兼容性](#兼容性)
- [安装](#安装)
- [使用说明](#使用说明)
- [配置文件](#配置文件)
- [构建](#构建)
- [常见问题](#常见问题)
- [项目结构](#项目结构)
- [版权与许可](#版权与许可)

---

## 功能特性

| 能力 | 说明 |
| --- | --- |
| 状态栏第二组信号 | 在真实 SIM 卡之外显示第二组信号格（5G/4G、信号柱、运营商），采用 HyperOS 4 双卡样式 |
| 系统 API 层伪造 | 假订阅（默认 `subId=100`、槽位 1）出现在订阅列表、`TelephonyManager` 查询结果与 `TelephonyCallback` 回调中，系统组件与第三方应用读取到的均为双卡状态 |
| 跟随 U30 Pro 信号 | 前台服务按 1 / 2 / 5 秒（默认 2 秒）轮询 U30 Pro 原厂 Web 接口，将 RSRP 换算为 0~4 格，并同步网络制式与运营商 |
| 跟随 WiFi / 在线状态 | 未连接 WiFi 或 U30 Pro 不可达时，可隐藏卡 2（默认，与未插卡一致）或保留卡 2 并显示“无服务”；恢复连接后自动还原 |
| 运营商预设与自定义 | 内置移动、联通、电信、广电预设，换卡时按接口 `network_provider` 自动切换；境外卡可自定义名称、简称、MCC、MNC，桥接服务也会根据接口返回的名称自动创建自定义项 |
| 即时生效 | 开关状态与配置变更约 1 秒内生效，无需重启 SystemUI 或手机 |
| 通用性 | 地址留空时自动获取当前 WiFi 网关，失败回退 `192.168.0.1`，也支持手动填写；支持开机自启与电池优化白名单 |
| HyperOS 风格界面 | 纯 Java 自绘、无 androidx 依赖，跟随系统深浅色；包含大标题、圆角卡片、胶囊开关与实时信号柱预览 |

**不支持的范围**

- 真实通话、短信与蜂窝流量。
- U30 Pro 运行 OpenWrt 等第三方固件：此类固件不含原厂 `goform` 管理接口，当前版本无法读取信号，需要自行适配 AT / mmcli / ubus 等数据源。
- 非 HyperOS / MIUI 系 ROM：模块依赖 HyperOS 的 `miuiLevel` 等字段，其它 ROM 需自行适配。

---

## 工作原理

```
┌──────────────────────────── 手机 ────────────────────────────┐
│                                                              │
│  ┌─────────────────────┐        ┌─────────────────────────┐  │
│  │  App（桥接前台服务） │        │  LSPosed 模块            │  │
│  │  每 2s 轮询 U30 Pro  │        │  system_server 进程      │  │
│  │  RSRP → 信号格       │──写──▶ │  SystemUI 进程           │  │
│  │  写配置 JSON        │  配置   │  订阅 / Telephony hook   │  │
│  └─────────┬───────────┘        └───────────┬─────────────┘  │
│            │ HTTP                            │ 注入假订阅      │
│            ▼                                 ▼                │
│  ┌─────────────────────┐        ┌─────────────────────────┐  │
│  │  HyperOS 状态栏      │◀───────│ 系统框架 / SystemUI      │  │
│  │  第二组信号格 + 5G   │        │ 订阅列表里多出卡 2      │  │
│  └─────────────────────┘        └─────────────────────────┘  │
└────────────┬─────────────────────────────────────────────────┘
             │ WiFi
             ▼
   ┌──────────────────────┐
   │ 中兴 U30 Pro（随身 WiFi）│
   │ goform_get_cmd_process │
   └──────────────────────┘
```

1. **桥接 App**：单个 APK 同时作为普通应用与 LSPosed 模块。应用侧启动前台服务，轮询 U30 Pro 管理接口 `http://<网关>/goform/goform_get_cmd_process`，获取 `Z5g_rsrp`、`signalbar`、`network_type`、`network_provider`、`sim_iccid`、`sim_imsi` 等字段，换算为信号格数与运营商后写入配置文件（应用私有目录与公共下载目录各一份，供被 hook 的进程读取）。
2. **模块侧**：在 `system_server` 与 `com.android.systemui` 两个进程中 hook 系统接口：
   - `SubscriptionManager` 的 `getActiveSubscriptionInfoList` / `getCompleteActiveSubscriptionInfoList` / `getActiveSubscriptionInfoCount` / `getSlotIndex` 等：在真实订阅之外克隆一张假卡（默认 `subId=100`、槽位 1），并补全 `mAreUiccApplicationsEnabled`、`mMccString` 等 HyperOS 4 读取的字段；
   - `TelephonyManager` 的 `getServiceState` / `getSignalStrength` / `getSimState` / `getSimOperatorName` / `getNetworkOperatorName` / `getDataNetworkType` 等：返回假卡对应的 `ServiceState`（IN_SERVICE、NR）与 `SignalStrength`（同时写入 `mLevel`、`mMiuiLevel`、`mOptimizedLevel`）；
   - 拦截发往假 `subId` 的 `registerTelephonyCallback` / `listen`，不向真实 `TelephonyRegistry` 注册，改由模块线程定时推送假状态回调。
3. **状态栏**：HyperOS 4 的 `MobileConnectionsRepositoryImpl` 读取 `getCompleteActiveSubscriptionInfoList()`，识别到两张订阅后，`StatusBarIconController` 的 `mobile` 槽位生成两个子槽，`MobileUiAdapter` 输出 `[真实 subId, 100]`，状态栏按双卡渲染第二组信号。
4. **断连隐藏**：`hideWhenOffline` 开启时，断连后不再注入假卡，模块主动调用已记录的 `OnSubscriptionsChangedListener.onSubscriptionsChanged()`，使 SystemUI 重新获取订阅列表，第二组信号随之消失；恢复连接后重新注入并再次通知。

---

## 兼容性

**验证环境**

| 项目 | 版本 |
| --- | --- |
| 手机 | 小米 MIX Flip 2（`bixi` / 2505APX7BC） |
| 系统 | HyperOS OS4.0.5.0.XOHCNXM（Android 17 / SDK 37） |
| Root | KernelSU v3.3.2 + Zygisk Next + LSPosed v2.2.2（API 102） |
| U30 Pro | 插卡版，原厂固件，中国移动卡；管理地址 `192.168.0.1` |

**其它设备**

- 理论上适用于 HyperOS 4 及使用 `miuiLevel` 信号字段的 MIUI 系版本，但仅在上述设备验证。不同机型或系统版本的字段名、类名可能不同；若日志出现 `skip ...` / `failed`，需按实际系统补充 hook。
- 最低 `minSdk 29`，建议 Android 15 及以上（以 HyperOS 4 为目标）。
- 依赖 LSPosed（兼容经典 Xposed API 93+）。

---

## 安装

1. **准备环境**：解锁 Bootloader，刷入 KernelSU 或 Magisk，安装适配当前 Android 版本的 Zygisk Next 与 LSPosed。
2. **安装 APK**：从本仓库 Releases 下载 `U30Pro-FakeSim2-<版本>.apk`，或按[构建](#构建)自行编译后安装。
3. **启用模块**：打开 LSPosed 管理器 → 模块 → 启用 **「U30 Pro 信号映射」** → 确认作用域勾选 **系统框架（android）** 与 **系统界面（com.android.systemui）**（模块清单已声明 `xposedscope`，通常会自动勾选）。
4. **重启手机**：框架层 hook 在 `system_server` 中加载，首次启用需重启（仅重启 SystemUI 只对 SystemUI 部分生效）。
5. **连接 U30 Pro**：手机连接 U30 Pro 的 WiFi。
6. **开始桥接**：打开「U30 Pro 信号映射」应用 → 点击 **开始桥接** → 状态栏出现第二组信号，并随 U30 Pro 信号格数变化。

---

## 使用说明

### 主界面

- **顶部卡片**：卡 2 当前状态（在线 / 无服务 / 已隐藏）、运营商、信号柱预览、网络制式（5G/4G）。
- **启用卡 2 伪装**：总开关，关闭后状态栏恢复为仅显示真实 SIM 卡。
- **运营商预设**：中国移动 / 中国联通 / 中国电信 / 中国广电 / **自定义**。桥接运行时按 U30 Pro 接口的 `network_provider` 自动切换，也可手动选择；选择「自定义」可填写运营商名称、简称、MCC、MNC（适用于境外卡与虚拟运营商）。
- **U30 Pro 连接**：
  - 地址：留空时自动识别当前 WiFi 网关，失败回退 `192.168.0.1`；也可点击「填入当前网关」或手动填写。
  - 轮询间隔：1 秒 / 2 秒 / 5 秒，默认 2 秒。
  - **跟随 WiFi / U30 Pro 状态**（默认开）：未连接 WiFi 或 U30 Pro 不可达时，卡 2 立即进入断连状态。
  - **断连时隐藏卡 2（像未插卡）**（默认开）：断连时移除第二组信号，不显示“无服务”；关闭后保留卡 2 并显示“无服务 / 0 格”。
  - **开机自启桥接**：开机后自动恢复信号同步。
  - **后台保活**：跳转系统设置为应用加入电池优化白名单，避免桥接服务被清理。
- **运行状态卡片**：显示最近一次轮询结果与 U30 Pro 接口原始返回，便于排查问题。
- **开始 / 停止桥接**：主按钮。

### 通知

桥接运行时显示一条低优先级常驻通知，内容为当前状态（如 `中国移动 · 5G · 3/4 格`），用于确认服务存活。

### 换卡与境外使用

- U30 Pro 更换国内 SIM 卡：桥接识别 `network_provider` 后自动切换对应运营商预设。
- 更换境外卡或虚拟运营商：接口返回的名称无法匹配预设时，按返回的名称、MCC/MNC 自动建立自定义运营商；也可手动在「自定义」中填写。

---

## 配置文件

桥接服务每轮将结果写入两处（模块优先读取第一处）：

1. `/sdcard/Download/fake_sim2.json`（公共下载目录，模块进程可读）
2. `/storage/emulated/0/Android/data/com.qinwuse.fakesim2/files/fake_sim2.json`（应用私有目录）

也可手动将 `fake_sim2.json` 放入 `/sdcard/Download/` 覆盖桥接结果（桥接运行期间会被覆盖）。

字段说明：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `enabled` | bool | 是否启用卡 2 伪装 |
| `online` | bool | U30 Pro 是否在线；`false` 且 `hideWhenOffline=false` 时显示无服务 |
| `hideWhenOffline` | bool | 断连时是否隐藏卡 2（与未插卡一致） |
| `carrierKey` | string | 运营商预设 key：`cmcc` / `cucc` / `ctcc` / `cbn` / `custom` |
| `carrierName` / `operatorAlphaLong` / `operatorAlphaShort` | string | 运营商全称 / 显示名 / 简称 |
| `mcc` / `mnc` | int | 移动国家码 / 网络码，如中国移动 `460` / `0` |
| `fakeSubId` | int | 假卡 subId，默认 `100`，不要与真实卡（通常为 1、2）冲突 |
| `fakeSlotIndex` | int | 假卡槽位，默认 `1`（卡 2） |
| `signalLevel` | int | 信号格数 `0~4` |
| `networkType` | string | 网络制式，如 `NR`（显示为 5G）、`LTE`（4G） |
| `iccId` / `imsi` / `phoneNumber` | string | 假卡身份信息（可选，来自 U30 Pro 当前在网卡） |

---

## 构建

环境：**JDK 17**、Gradle **8.9**、Android SDK **Platform 35**、AGP **8.7.3**。

```bash
# 在项目根目录执行
gradle assembleDebug      # 输出 app/build/outputs/apk/debug/app-debug.apk
gradle assembleRelease    # 输出 app/build/outputs/apk/release/app-release.apk
```

- 首次同步会从 `https://api.xposed.info/` 拉取 `de.robv.android.xposed:api:82`（`compileOnly`，运行时由 LSPosed 提供）。
- 仓库未提交 `gradle-wrapper.jar`，可直接使用本机 Gradle 或 Android Studio 打开。
- release 构建需在项目根目录配置 `keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）；未配置时退回 debug 构建配置。
- 图标由 `tools/make_icon.py` 生成（依赖 Pillow），修改颜色或比例后重新运行即可。

---

## 常见问题

**Q：安装后状态栏没有第二组信号？**
1. 确认 LSPosed 中模块已启用，作用域同时勾选「系统框架」与「系统界面」，并已重启手机。
2. 打开应用点击「开始桥接」，确认顶部卡片显示「在线」。
3. 查看日志：`adb logcat -s FakeSim2`，正常应出现 `buildFake ok: subId=100 slot=1 carrier=...`、`fake sub callback registered`、`dispatch first ok` 等记录。

**Q：第二组信号已出现，但格数不正确或一直为 4 格？**
- 模块读取公共下载目录的 `/sdcard/Download/fake_sim2.json`。确认桥接服务正在运行且该文件持续更新（应用「运行状态」卡片会显示最近一次结果）。
- 若该文件为手动放置的旧文件，桥接运行时会覆盖它；也可删除后由桥接重新生成。

**Q：应用内显示有信号，但状态栏不显示？**
- 检查应用内「断连时隐藏卡 2」是否开启且当前 `online=false`（此时按设计隐藏）。
- 刚修改开关后等待 1~2 秒，模块每 0.6 秒检查一次配置。

**Q：U30 Pro 刷了 OpenWrt 还能用吗？**
- 不能。当前版本依赖原厂固件的 `goform_get_cmd_process` 接口，OpenWrt 不提供该接口，需自行修改 `ZteClient` 适配其它数据源。

**Q：手机连接的不是 U30 Pro 的 WiFi（中间隔了路由器）？**
- 地址留空时，自动模式先尝试当前网关，失败回退 `192.168.0.1`；若 U30 Pro 地址不同，请在应用中手动填写实际管理地址。

**Q：重启后需要重新设置吗？**
- 不需要。配置与桥接开关保存在本地；开启「开机自启桥接」后开机自动恢复（HyperOS 可能需要在电池设置中允许自启或关闭省电限制，可使用应用内的「后台保活」）。

**Q：是否会影响真实 SIM 卡？**
- 不会。真实卡（槽 0）的订阅、信号、通话与数据完全走系统原生逻辑；假卡占用槽位 1，若槽位 1 实际插卡，模块自动放弃伪造（真实卡优先）。

---

## 项目结构

```
fake-sim2/
├── app/
│   ├── build.gradle                     AGP 8.7.3 / compileSdk 35 / release 构建配置
│   └── src/main/
│       ├── AndroidManifest.xml          xposedmodule / xposedscope 声明 + 界面 + 前台服务
│       ├── assets/xposed_init           入口类：com.qinwuse.fakesim2.ModuleEntry
│       ├── res/                         图标、字符串、作用域数组
│       └── java/com/qinwuse/fakesim2/
│           ├── ModuleEntry.java         入口：按进程分发 framework / SystemUI hook
│           ├── FakeConfig.java          共享配置（JSON，mtime 缓存）
│           ├── hook/
│           │   ├── FrameworkHooks.java        框架层 hook 总入口
│           │   ├── SubscriptionHooks.java     伪造订阅 + 订阅变化监听
│           │   ├── TelephonyHooks.java        TelephonyManager 查询结果伪造
│           │   ├── TelephonyCallbackHooks.java 假 subId 的回调注册与定时推送
│           │   ├── SignalStrengthFactory.java 克隆 SignalStrength 并写 level / miuiLevel
│           │   ├── ServiceStateFactory.java   克隆 ServiceState 并设为 IN_SERVICE + NR
│           │   ├── SystemUiHooks.java         SystemUI 侧保底 hook（预留）
│           │   └── ReflectUtil.java           反射工具 / Parcel 深拷贝
│           └── ui/
│               ├── MainActivity.java          HyperOS 风格主界面（纯 Java 自绘）
│               ├── SignalBridgeService.java   前台服务：轮询、写配置、通知
│               ├── ZteClient.java             U30 Pro goform 接口客户端
│               ├── NetUtil.java               当前 WiFi / 网关检测
│               └── BootReceiver.java          开机自启
├── docs/screenshot.jpg                  效果截图
├── tools/make_icon.py                   图标生成脚本
├── LICENSE
└── README.md
```

---

## 版权与许可

Copyright (c) 2026 **QinWuse**. All rights reserved.

本仓库采用「保留所有权利」许可：欢迎阅读与学习，官方 APK 可自由下载安装在自己的设备上；**未经作者书面许可，不得复制、修改、再分发源代码或编译产物，不得改名后冒名发布，不得用于商业用途**。详见 [LICENSE](LICENSE)。

本项目按“现状”提供，不附带任何担保；使用产生的一切后果由使用者自行承担。
