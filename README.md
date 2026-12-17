# U30Pro-FakeSim2

> 把**中兴 U30 Pro** 随身 WiFi 的移动网络信号，“映射”成手机状态栏上的**卡 2** —— 一个面向 **HyperOS 4 / Android 17** 的 LSPosed 模块。

![Android](https://img.shields.io/badge/Android-17%20%2F%20HyperOS%204-3482FF)
![LSPosed](https://img.shields.io/badge/LSPosed-API%2093%2B-3DDC84)
![Version](https://img.shields.io/badge/version-0.3.0-blue)
![License](https://img.shields.io/badge/license-All%20Rights%20Reserved-lightgrey)

![效果预览](docs/screenshot.jpg)

手机里只插了一张真实 SIM 卡，连上 U30 Pro 的 WiFi 后，状态栏会多出一组信号格（5G 标识 + 信号强度 + 运营商名），看起来就像卡槽 2 也插了一张卡。这组“卡 2”的信号格数、运营商、在线状态都会跟着 U30 Pro 实时变化：U30 Pro 里换一张卡，手机上显示的运营商也跟着换。

> **边界说明（先看这里）**
>
> - 本项目**只伪造显示层与系统 API 返回值**：状态栏图标、`SubscriptionManager`、`TelephonyManager`、`ServiceState`、`SignalStrength`、`TelephonyCallback` 等。
> - **不提供**真实通话、短信、蜂窝数据，也**不能**绕过需要真实 SIM 鉴权的校验（SIM 鉴权在基带和运营商核心网完成，WiFi/USB 只能到 IP 层）。
> - 真实上网依然走 WiFi / USB 共享，U30 Pro 仍是你的网络出口。
> - 仅供学习、研究与个人设备折腾使用，请遵守当地法律法规与运营商条款。

---

## 目录

- [功能特性](#功能特性)
- [工作原理](#工作原理)
- [兼容性](#兼容性)
- [安装](#安装)
- [使用说明](#使用说明)
- [配置文件](#配置文件)
- [构建](#构建)
- [签名说明](#签名说明)
- [常见问题](#常见问题)
- [项目结构](#项目结构)
- [版权与许可](#版权与许可)

---

## 功能特性

| 能力 | 说明 |
| --- | --- |
| 状态栏第二组信号 | 在真实 SIM 卡之外多显示一组信号格（5G/4G + 信号柱 + 运营商），HyperOS 4 的堆叠双卡样式 |
| 系统 API 层伪造 | 假订阅（默认 `subId=100`、槽位 1）会出现在订阅列表、`TelephonyManager` 查询和 `TelephonyCallback` 回调里，第三方应用/系统组件读到的也是“双卡” |
| 跟随 U30 Pro 真实信号 | 前台服务按 1 / 2 / 5 秒（默认 2 秒）轮询 U30 Pro 原厂 Web 接口，RSRP 换算成 0~4 格，网络制式、运营商同步更新 |
| 跟随 WiFi / 在线状态 | 未连 WiFi 或 U30 Pro 不可达时：可**彻底隐藏卡 2**（像没插卡，默认）或保留卡 2 显示“无服务”，重新连上自动恢复 |
| 运营商预设 + 自定义 | 内置移动 / 联通 / 电信 / 广电；换卡时按接口 `network_provider` 自动切换；出国换境外卡时可自定义名称、简称、MCC、MNC，桥接也会按接口返回的名称自动建自定义项 |
| 即时生效 | 开关状态、配置变化约 1 秒内生效，不需要重启 SystemUI 或手机 |
| 泛用化 | 地址留空自动取当前 WiFi 网关，失败回退 `192.168.0.1`，也可手动填写；支持开机自启、电池优化白名单 |
| HyperOS 风格界面 | 纯 Java 自绘、零 androidx 依赖，自动跟随系统深浅色；大标题、圆角卡片、胶囊开关、实时信号柱预览 |

**不支持的场景**

- 真实打电话、收发短信、使用蜂窝流量（做不到，也不打算做）。
- U30 Pro 刷了 **OpenWrt** 等第三方固件：原厂 `goform` 管理接口不存在，当前版本读不到信号（需要另写 AT / mmcli / ubus 适配）。
- 非 HyperOS / MIUI 系 ROM：模块依赖 HyperOS 的 `miuiLevel` 等字段，其它 ROM 需要自行适配。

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

1. **桥接 App**：一个 APK 同时是普通 App 和 LSPosed 模块。App 侧启动前台服务，轮询 U30 Pro 的管理接口 `http://<网关>/goform/goform_get_cmd_process`，拿到 `Z5g_rsrp`、`signalbar`、`network_type`、`network_provider`、`sim_iccid`、`sim_imsi` 等字段，换算成信号格与运营商，写入配置文件（私有目录 + 公共下载目录各一份，供被 hook 的进程读取）。
2. **模块侧**：在 `system_server` 和 `com.android.systemui` 两个进程里 hook 系统接口：
   - `SubscriptionManager` 的 `getActiveSubscriptionInfoList` / `getCompleteActiveSubscriptionInfoList` / `getActiveSubscriptionInfoCount` / `getSlotIndex` 等 → 在真实订阅之外克隆出一张假卡（默认 `subId=100`、槽位 1），并补全 `mAreUiccApplicationsEnabled`、`mMccString` 等 HyperOS 4 读取的字段；
   - `TelephonyManager` 的 `getServiceState` / `getSignalStrength` / `getSimState` / `getSimOperatorName` / `getNetworkOperatorName` / `getDataNetworkType` 等 → 返回假卡自己的 `ServiceState`（IN_SERVICE、NR）和 `SignalStrength`（同时写 `mLevel`、`mMiuiLevel`、`mOptimizedLevel`）；
   - 拦截发给假 `subId` 的 `registerTelephonyCallback` / `listen`，不向真实 `TelephonyRegistry` 注册，改为由模块线程定时推送假状态回调。
3. **状态栏**：HyperOS 4 的 `MobileConnectionsRepositoryImpl` 读取 `getCompleteActiveSubscriptionInfoList()`，看到两张订阅后 `StatusBarIconController` 的 `mobile` 槽位就出现两个子槽，`MobileUiAdapter` 输出 `[真实 subId, 100]`，状态栏按双卡渲染第二组信号。
4. **断连隐藏**：`hideWhenOffline` 开启时，断连后假卡不再注入，模块主动调用已记录的 `OnSubscriptionsChangedListener.onSubscriptionsChanged()` 让 SystemUI 重新拉取订阅列表，第二组信号整个消失；恢复后重新注入并再次通知。

---

## 兼容性

**实机验证环境**

| 项目 | 版本 |
| --- | --- |
| 手机 | 小米 MIX Flip 2（`bixi` / 2505APX7BC） |
| 系统 | HyperOS OS4.0.5.0.XOHCNXM（Android 17 / SDK 37） |
| Root | KernelSU v3.3.2 + Zygisk Next + LSPosed v2.2.2（API 102） |
| U30 Pro | 插卡版，原厂固件，中国移动卡；管理地址 `192.168.0.1` |

**其它设备**

- 理论上适用于 HyperOS 4（以及 MIUI 系使用 `miuiLevel` 信号字段的版本）的机型，但**仅在上述设备验证过**。不同机型 / 系统版本的字段名、类名可能不同，如果日志里出现 `skip ...` / `failed`，需要按实际系统补 hook。
- 最低 `minSdk 29`，实际建议 Android 15 及以上（HyperOS 4 为目标）。
- 模块需要 LSPosed（经典 Xposed API 93+ 兼容）。

---

## 安装

1. **准备环境**：解锁 Bootloader，刷入 KernelSU 或 Magisk，安装支持当前 Android 版本的 Zygisk Next 与 LSPosed。
2. **安装 APK**：从本仓库的 Releases 下载 `U30Pro-FakeSim2-<版本>.apk`，或按[构建](#构建)自行编译后安装。
3. **启用模块**：打开 LSPosed 管理器 → 模块 → 找到 **「U30 Pro 信号映射」** → 启用开关 → 确认作用域勾选了 **系统框架（android）** 和 **系统界面（com.android.systemui）**（模块清单里已声明 `xposedscope`，正常会自动勾好）。
4. **重启手机**：框架层 hook 在 `system_server` 中加载，首次启用需要重启（只重启 SystemUI 只能让 SystemUI 部分生效）。
5. **连接 U30 Pro**：手机连上 U30 Pro 的 WiFi。
6. **开始桥接**：打开「U30 Pro 信号映射」App → 点 **开始桥接** → 状态栏第二组信号出现，并且会跟着 U30 Pro 的信号格数变化。

---

## 使用说明

### 主界面

- **顶部卡片**：卡 2 当前状态（在线 / 无服务 / 已隐藏）、运营商、信号柱预览、网络制式（5G/4G）。
- **启用卡 2 伪装**：总开关，关闭后状态栏恢复为只有真实 SIM 卡。
- **运营商预设**：中国移动 / 中国联通 / 中国电信 / 中国广电 / **自定义**。桥接运行时会根据 U30 Pro 接口的 `network_provider` 自动切换，也可以手动点选；点「自定义」可填运营商名称、简称、MCC、MNC 后应用（境外卡、虚拟运营商用）。
- **U30 Pro 连接**：
  - 地址：留空自动识别当前 WiFi 网关，失败时回退 `192.168.0.1`；也可以点「填入当前网关」或手动填写。
  - 轮询间隔：1 秒 / 2 秒 / 5 秒，默认 2 秒。
  - **跟随 WiFi / U30 Pro 状态**（默认开）：未连 WiFi 或 U30 Pro 不可达时，卡 2 立即变为断连状态。
  - **断连时隐藏卡 2（像未插卡）**（默认开）：断连时直接把第二组信号去掉，不显示“无服务”；关闭后则保留卡 2 并显示“无服务 / 0 格”。
  - **开机自启桥接**：开机后自动恢复信号同步。
  - **后台保活**：跳转系统设置把本应用加入电池优化白名单，防止桥接服务被系统清理。
- **运行状态卡片**：显示最近一次轮询结果和 U30 Pro 接口原始返回，方便排查。
- **开始 / 停止桥接**：主按钮。

### 通知

桥接运行时有一条低优先级常驻通知，显示当前状态（如 `中国移动 · 5G · 3/4 格`），方便确认服务是否存活。

### 换卡 / 出国

- 给 U30 Pro 换一张国内卡：桥接识别 `network_provider` 后自动切换到对应运营商预设。
- 换境外卡 / 虚拟运营商：接口返回的名称识别不到预设时，自动按返回的名称、MCC/MNC 建立自定义运营商；也可以手动在「自定义」里填写。

---

## 配置文件

桥接服务每轮都会把结果写到两处（模块优先读第一处）：

1. `/sdcard/Download/fake_sim2.json`（公共下载目录，模块进程可读）
2. `/storage/emulated/0/Android/data/com.qinwuse.fakesim2/files/fake_sim2.json`（App 私有目录）

也可以手动把 `fake_sim2.json` 放到 `/sdcard/Download/` 覆盖桥接结果（注意桥接运行时会被覆盖）。

字段说明：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `enabled` | bool | 是否启用卡 2 伪装 |
| `online` | bool | U30 Pro 是否在线；`false` 且 `hideWhenOffline=false` 时显示无服务 |
| `hideWhenOffline` | bool | 断连时是否彻底隐藏卡 2（像未插卡） |
| `carrierKey` | string | 运营商预设 key：`cmcc` / `cucc` / `ctcc` / `cbn` / `custom` |
| `carrierName` / `operatorAlphaLong` / `operatorAlphaShort` | string | 运营商全称 / 显示名 / 简称 |
| `mcc` / `mnc` | int | 移动国家码 / 网络码，如中国移动 `460` / `0` |
| `fakeSubId` | int | 假卡 subId，默认 `100`，不要和真实卡（一般 1、2）冲突 |
| `fakeSlotIndex` | int | 假卡槽位，默认 `1`（卡 2） |
| `signalLevel` | int | 信号格数 `0~4` |
| `networkType` | string | 网络制式，如 `NR`（显示为 5G）、`LTE`（4G） |
| `iccId` / `imsi` / `phoneNumber` | string | 假卡身份信息（可选，来自 U30 Pro 当前在网卡） |

---

## 构建

环境：**JDK 17**、Gradle **8.9**、Android SDK **Platform 35**、AGP **8.7.3**。

```bash
# 在项目根目录（fake-sim2/）
gradle assembleDebug      # 输出 app/build/outputs/apk/debug/app-debug.apk（debug 签名）
gradle assembleRelease    # 输出 app/build/outputs/apk/release/app-release.apk（使用 keystore.properties 里的个人签名）
```

- 首次同步会从 `https://api.xposed.info/` 拉取 `de.robv.android.xposed:api:82`（`compileOnly`，运行时由 LSPosed 提供）。
- 工程没有提交 `gradle-wrapper.jar`，可用本机 Gradle 或 Android Studio 直接打开。
- 没有 `keystore.properties` 时，`assembleRelease` 会退回 debug 签名，方便别人自行编译测试（这样编出来的包不能覆盖安装官方版本，属于预期行为）。
- 图标由 `tools/make_icon.py` 生成（纯 PIL，无额外依赖），改颜色或比例后重跑即可。

---

## 签名说明

**本项目的 release 包使用作者的个人签名证书**（不是 Android 通用的 debug 证书）：

| 项目 | 值 |
| --- | --- |
| 证书主题 | `CN=QinWuse, OU=U30Pro-FakeSim2, O=QinWuse, C=CN` |
| 证书 SHA-256 | `45:EF:8F:DA:A9:6C:49:89:29:8F:DC:2D:AC:2F:57:5C:ED:78:F3:51:EC:BA:DE:AE:E0:97:A2:3C:85:3C:C7:31` |
| 有效期 | 10000 天（RSA 2048） |

验证方法：

```bash
# 查看 APK 实际签名指纹，应与上表一致
apksigner verify --print-certs app-release.apk
```

- **签名能防什么**：同一包名（`com.qinwuse.fakesim2`）的升级必须由同一证书签名，系统才允许覆盖安装。所以别人无法用自己打包的 APK 覆盖或“升级”你手机上已安装的官方版本；也能用来识别官方发布的包。
- **签名不能防什么**：任何人都可以拿到源码（本仓库公开）后改包名、换签名重新打包发布，或者反编译。签名不是 DRM，不能阻止别人 fork。
- **防盗用的实际做法**：
  1. 签名私钥（`keystore/u30pro-fakesim2.jks`）和 `keystore.properties` **只保存在作者本地**，已通过 `.gitignore` 排除，绝不提交、不外传；
  2. 仓库采用「保留所有权利」许可（见 `LICENSE`），未经许可不得转载、改名、冒名发布；
  3. 对外只分发官方签名的 APK，使用者可用上表指纹核对。
- **重要**：请妥善备份 `keystore/u30pro-fakesim2.jks` 与 `keystore.properties` 中的密码。一旦丢失，后续版本无法覆盖安装旧版（只能卸载重装），也无法再以同一身份发布更新。

---

## 常见问题

**Q：装好了但状态栏没有第二组信号？**
1. 确认 LSPosed 里模块已启用，作用域同时勾选了「系统框架」和「系统界面」，并且**重启过手机**。
2. 打开 App 点「开始桥接」，确认顶部卡片显示「在线」。
3. 查看日志：`adb logcat -s FakeSim2`，正常应看到 `buildFake ok: subId=100 slot=1 carrier=...`、`fake sub callback registered`、`dispatch first ok` 等。

**Q：第二组信号有了，但格数不对 / 一直是 4 格？**
- 模块读取的是公共下载目录的 `/sdcard/Download/fake_sim2.json`；确认桥接服务在运行且该文件在更新（App 的「运行状态」卡片会显示最近一次结果）。
- 如果 `/sdcard/Download/fake_sim2.json` 是你手动放的旧文件，桥接会覆盖它；也可以删掉后让桥接重写。

**Q：App 里显示有信号，但状态栏不显示？**
- 检查 App 里「断连时隐藏卡 2」是否开启且当前 `online=false`（此时按设计隐藏）。
- 如果刚改过开关，等 1~2 秒；模块每 0.6 秒检查一次配置。

**Q：U30 Pro 刷了 OpenWrt 还能用吗？**
- 不能。当前版本依赖原厂固件的 `goform_get_cmd_process` 接口；OpenWrt 没有这个接口，需要自行修改 `ZteClient` 适配其它数据源。

**Q：手机连的不是 U30 Pro 的 WiFi（中间隔了路由器）？**
- 地址留空时自动模式会先试当前网关，失败回退 `192.168.0.1`；如果 U30 Pro 的地址不是这两个，请在 App 里手动填写 U30 Pro 的实际管理地址。

**Q：重启后要重新设置吗？**
- 不需要。配置和桥接开关都保存在本地；开启「开机自启桥接」后开机自动恢复（HyperOS 可能需要在电池设置里允许自启 / 关闭省电限制，可用 App 里的「后台保活」）。

**Q：会不会影响真实 SIM 卡？**
- 不会。真实卡（槽 0）的订阅、信号、通话数据完全走系统原生逻辑；假卡占用槽位 1，如果槽位 1 真的插了卡，模块会自动放弃伪造（真实卡优先）。

---

## 项目结构

```
fake-sim2/
├── app/
│   ├── build.gradle                     AGP 8.7.3 / compileSdk 35 / 个人 release 签名配置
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
├── keystore/ + keystore.properties      个人签名材料（.gitignore 排除，不提交）
├── LICENSE
└── README.md
```

---

## 版权与许可

Copyright (c) 2026 **QinWuse**. All rights reserved.

本仓库采用「保留所有权利」许可：欢迎阅读、学习，官方 APK 可自由下载安装在自己的设备上；**未经作者书面许可，不得复制、修改、再分发源代码或编译产物，不得更换签名 / 改名后冒名发布，不得用于商业用途**。详见 [LICENSE](LICENSE)。

本项目按“现状”提供，不附带任何担保；使用产生的一切后果由使用者自行承担。
