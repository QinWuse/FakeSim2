# 随身 WiFi 信号映射（FakeSim2）

将随身 WiFi（插卡版 MiFi / 随身路由器）的移动网络信号映射为手机状态栏第二组信号（卡 2）的 LSPosed 模块，面向 HyperOS 4 / Android 17。最初为中兴 U30 Pro 开发，现已支持中兴 goform、华为 HiLink 以及通用 HTTP 接口等多种协议，理论上适用于大多数原厂固件的随身 WiFi。

![Android](https://img.shields.io/badge/Android-17%20%2F%20HyperOS%204-3482FF)
![LSPosed](https://img.shields.io/badge/LSPosed-API%2093%2B-3DDC84)
![Version](https://img.shields.io/badge/version-0.5.3-blue)
![License](https://img.shields.io/badge/license-All%20Rights%20Reserved-lightgrey)

![效果预览](docs/screenshot.jpg)

手机仅插入一张真实 SIM 卡，连接随身 WiFi 的热点后，状态栏会额外显示一组信号（5G 标识、信号格数、运营商名称），与卡槽 2 插卡时的显示一致。第二组信号的格数、运营商与在线状态随随身 WiFi 实时变化；随身 WiFi 更换 SIM 卡后，手机端显示的运营商同步切换。

## 说明

- 本项目仅伪造显示层与系统 API 返回值，包括状态栏图标、`SubscriptionManager`、`TelephonyManager`、`ServiceState`、`SignalStrength`、`TelephonyCallback` 等。
- 不提供真实通话、短信或蜂窝数据，也无法通过需要真实 SIM 鉴权的校验（SIM 鉴权在基带与运营商核心网完成，WiFi/USB 仅提供 IP 层连接）。
- 实际网络出口仍为 WiFi / USB 共享，即你的随身 WiFi。
- 本项目仅供学习、研究与个人设备使用，请遵守当地法律法规及运营商条款。
- **兼容性声明**：目前仅在中兴 U30 Pro（原厂固件）上完成实机验证，其它随身 WiFi 设备、其它机型与系统版本均为理论兼容，需自行测试。应用进入时会弹窗提醒，映射页顶部也有半透明的「兼容性提示」卡片（带描边与关闭按钮，可点 × 隐藏，同版本内保持隐藏，升级后重新出现，仍可在「关于」页查看）。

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
| 跟随随身 WiFi 信号 | 前台服务按 1 / 2 / 5 秒（默认 2 秒）轮询随身 WiFi 的管理接口，将 RSRP 换算为 0~4 格，并同步网络制式与运营商 |
| 多设备 / 多协议适配 | 支持中兴 goform、华为 HiLink、通用接口（任意返回 JSON / XML / 文本的 URL）三种协议，自动识别模式会依次探测当前网关与常见管理地址（192.168.0.1 / 192.168.8.1 / 192.168.1.1 等） |
| 跟随 WiFi / 在线状态 | 开启「跟随 WiFi / 设备状态」后，未连接 WiFi 或随身 WiFi 不可达时隐藏卡 2（默认，与未插卡一致）或显示“无服务”；关闭后设备不可达时保持上一次的在线状态、信号与运营商 |
| 运营商预设与自定义 | 内置「跟随设备」与移动、联通、电信、广电预设，自动模式换卡时按接口返回切换；切换为手动预设或自定义后不会被轮询覆盖；境外卡可自定义名称、简称、MCC、MNC |
| 即时生效 | 总开关、隐藏开关、运营商、URL 等改动会同步写入应用私有配置与公共下载目录副本，无需重启 SystemUI 或手机 |
| 设备检测 | 应用内「检测设备」「填入当前网关」「保存地址」一键探测并保存配置，显示命中的协议、地址、运营商、信号格数与 RSRP |
| 兼容性提示 | 映射页顶部玻璃提示卡片（可点 × 隐藏，升级后重新出现），进入应用时弹窗提醒（同版本可选「不再提示」，升级后重新提示），模块描述中同样注明 |
| 检查更新 | 每次启动自动静默检查更新；「关于」页底部也可手动检查，发现新版本后可在应用内直接下载并调起系统安装器 |
| HyperOS 风格界面 | 采用 Miuix KMP + miuix-glass 的 Jetpack Compose 界面（与 MiLinkBridge 同款组件与视觉规范）：渐变光晕背景、玻璃顶栏、柔光玻璃卡片、玻璃 Hero 状态卡、可拖动胶囊悬浮 Dock、二级设置页与玻璃弹窗；支持外观模式与默认 / 纯白纯黑 / 自定义图片 APP 背景 |

**支持的设备类型**

| 协议 | 适用设备 | 说明 |
| --- | --- | --- |
| 中兴 goform | 中兴 U30 Pro 及多数中兴 / 中兴方案随身 WiFi | 已在 U30 Pro 实机验证 |
| 华为 HiLink | 华为 E5573 / E8372 / E5885 / 随行 WiFi 等 | 读取 `/api/device/signal`，需固件免登录；需要登录的固件请改用通用接口 |
| 通用接口 | TP-Link、Netgear、CPE、OpenWrt 等任何可访问的 HTTP 接口 | 填入返回 JSON / XML / 文本的 URL，自动匹配常见字段名（rsrp、signalbar、signal_level、network_type、operator、iccid、imsi、plmn、mcc、mnc 等） |

**不支持的范围**

- 真实通话、短信与蜂窝流量。
- 刷了 OpenWrt 等第三方固件且没有原厂管理接口的设备：需要自行在固件侧提供返回信号的 HTTP 接口，再用「通用接口」模式接入。
- 非 HyperOS / MIUI 系 ROM：模块依赖 HyperOS 的 `miuiLevel` 等字段，其它 ROM 需自行适配。

---

## 工作原理

```
┌──────────────────────────── 手机 ────────────────────────────┐
│                                                              │
│  ┌─────────────────────┐        ┌─────────────────────────┐  │
│  │  App（桥接前台服务） │        │  LSPosed 模块            │  │
│  │  每 2s 轮询随身 WiFi  │        │  system_server 进程      │  │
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
   │ 随身 WiFi（中兴/华为等）│
   │ goform / HiLink / HTTP │
   └──────────────────────┘
```

1. **桥接 App**：单个 APK 同时作为普通应用与 LSPosed 模块。应用侧启动前台服务，按所选协议轮询随身 WiFi 管理接口（以中兴 U30 Pro 为例：`http://<网关>/goform/goform_get_cmd_process`，读取 `Z5g_rsrp`、`signalbar`、`network_type`、`network_provider`、`sim_iccid`、`sim_imsi` 等字段），换算为信号格数与运营商后写入配置文件（应用私有目录与公共下载目录各一份，供被 hook 的进程读取）。自动识别模式下会按「当前 WiFi 网关 → 常见管理地址」逐个探测中兴 / 华为协议，成功后记住该设备，后续直接轮询。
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
| 随身 WiFi | 中兴 U30 Pro 插卡版，原厂固件，中国移动卡；管理地址 `192.168.0.1` |

**其它设备**

- 手机端：理论上适用于 HyperOS 4 及使用 `miuiLevel` 信号字段的 MIUI 系版本，但仅在上述设备验证。不同机型或系统版本的字段名、类名可能不同；若日志出现 `skip ...` / `failed`，需按实际系统补充 hook。
- 随身 WiFi 端：中兴 goform（U30 Pro 实测）、华为 HiLink（免登录固件）、通用接口（任意返回信号的 HTTP 接口）。**除 U30 Pro 外的型号均未实机验证**，识别不到时请按下面的「连接你的随身 WiFi」逐步排查。
- 最低 `minSdk 33`（Android 13，受 Miuix 玻璃组件要求限制），建议 Android 15 及以上（以 HyperOS 4 为目标）。
- 依赖 LSPosed（兼容经典 Xposed API 93+）。

### 连接你的随身 WiFi

新用户按下面顺序操作即可：

1. **连热点**：手机连上随身 WiFi 的 WiFi（不是家里的路由器）。
2. **保持默认「自动识别」和空地址**：打开「随身 WiFi 信号映射」App → 随身 WiFi 连接 → 点 **检测设备**。应用会先试当前 WiFi 网关，再试 `192.168.0.1`、`192.168.1.1`、`192.168.8.1` 等常见管理地址，自动匹配中兴 goform / 华为 HiLink 协议。
3. **看检测结果**：显示 `检测成功：中兴 goform @ 192.168.0.1 · 中国移动 · 3/4 格 · RSRP -92 dBm · 5G` 即可点「开始桥接」。
4. **检测不到时**：
   - 确认设备管理地址：连上热点后看 WiFi 网关 IP（应用「状态」页会显示当前网关和 WiFi 状态），或在浏览器打开网关 IP 看是否能进设备后台；
   - 手动指定「设备类型 / 接口协议」：中兴方案选「中兴 goform」，华为选「华为 HiLink」；
   - 需要登录的华为固件 / 其它品牌：在浏览器登录设备后台，按 F12 打开开发者工具，在 Network 里找到返回信号数据的请求，把它的完整 URL 填进「设备地址 / 接口 URL」，协议选「通用接口」。只要返回的 JSON / XML / 文本里包含 `rsrp`、`signalbar`、`signal_level`、`network_type`、`operator`、`plmn` 等常见字段，就能自动解析；
   - 部分中兴老固件可能把地址设成 `192.168.1.1`，留空自动识别会覆盖，也可以手动填 IP。

---

## 安装

1. **准备环境**：解锁 Bootloader，刷入 KernelSU 或 Magisk，安装适配当前 Android 版本的 Zygisk Next 与 LSPosed。
2. **安装 APK**：从本仓库 Releases 下载 `FakeSim2-<版本>.apk`，或按[构建](#构建)自行编译后安装。
   - 自 0.4.3 起 `applicationId` 为 `io.github.qinwuse.fakesim2`（LSPosed 官方仓库命名空间要求）；若曾安装 0.4.2 及更早版本，请先卸载旧包再安装，原配置需重新设置。0.4.3 及以上版本可直接覆盖安装 0.5.3（包名与签名不变）。
3. **启用模块**：打开 LSPosed 管理器 → 模块 → 启用 **「随身 WiFi 信号映射」** → 确认作用域勾选 **系统框架（system，旧版显示为 android）** 与 **系统界面（com.android.systemui）**（模块清单已声明 `xposedscope`，启用后会自动勾选推荐作用域）。
4. **重启手机**：框架层 hook 在 `system_server` 中加载，首次启用需重启（仅重启 SystemUI 只对 SystemUI 部分生效）。
5. **连接随身 WiFi**：手机连接随身 WiFi 的 WiFi 热点，按[连接你的随身 WiFi](#连接你的随身-wifi)完成检测。
6. **开始桥接**：打开「随身 WiFi 信号映射」应用 → 点击 **开始桥接** → 状态栏出现第二组信号，并随随身 WiFi 信号格数变化。

---

## 使用说明

### 主界面

界面对齐 [MiLinkBridge](https://github.com/QinWuse/MiLinkBridge) 的澎湃 OS 风格，使用同一套 Miuix KMP + miuix-glass 组件：柔光玻璃卡片、玻璃 Hero 状态卡、玻璃顶栏与可拖动胶囊悬浮 Dock；支持「跟随系统 / 浅色模式 / 深色模式」与「默认 / 纯白纯黑 / 自定义图片」APP 背景；横屏时 Dock 停在左侧。

- **Hero 状态卡**：显示卡 2 当前状态（在线 / 无服务 / 已隐藏 / 未启动）、运营商、槽位、subId、信号格数与最近轮询时间，下方以三列展示「信号格 / 网络制式 / 轮询间隔」；点击卡片可切换到「状态」页。
- **悬浮 Dock**：底部（横屏在左侧）三个标签页 —— **映射**、**状态**、**关于**；支持点击或按住横向拖动切换，选中项有滑动胶囊指示器。

**映射页**

- **兼容性提示卡片**：玻璃卡片 + 橙色提示图标，说明仅在中兴 U30 Pro 上实测；点击卡片可查看完整提示弹窗，点右侧 × 可隐藏（同版本内不再出现，可在「关于」页重新查看）。
- **启用卡 2 伪装**：总开关，关闭后状态栏恢复为仅显示真实 SIM 卡。
- **运营商预设**：跟随设备 / 中国移动 / 中国联通 / 中国电信 / 中国广电 / **自定义**。选「跟随设备」时按随身 WiFi 接口返回自动切换；手动选择预设或自定义后保持手动值，不再被自动轮询覆盖；选择「自定义」可填写运营商名称、简称、MCC、MNC（适用于境外卡与虚拟运营商）。
- **随身 WiFi 连接**：
  - **跟随 WiFi / 设备状态**（默认开）：未连接 WiFi 或随身 WiFi 不可达时，卡 2 进入断连状态；关闭后设备不可达时保持上一次的在线状态与信号。
  - **断连时隐藏卡 2（像未插卡）**（默认开）：断连时移除第二组信号，不显示“无服务”；关闭后保留卡 2 并显示“无服务 / 0 格”。
  - **设备类型 / 接口协议**：自动识别 / 中兴 goform / 华为 HiLink / 通用接口。
  - **设备地址 / 接口 URL**：留空自动探测当前网关与常见管理地址；也可点击「填入当前网关」或手动填写 IP / 完整 URL（通用接口模式需填完整 URL），点「保存地址」立即生效。
  - **检测设备**：在工作线程中探测并显示命中的协议、地址、运营商、信号与原始返回，结果保留在按钮下方。
  - 轮询间隔：1 秒 / 2 秒 / 5 秒，默认 2 秒。
  - **开机自启桥接**：开机后自动恢复信号同步（使用 `specialUse` 前台服务，适配 Android 15+ 的启动限制；HyperOS 仍需允许自启动）。
  - **后台保活**：跳转系统设置为应用加入电池优化白名单，避免桥接服务被清理。
- **开始 / 停止桥接**：卡片下方的全宽主按钮。

**状态页**

- **运行状态卡片**：显示桥接服务是否运行、最近一次轮询结果（含命中的协议与地址）、WiFi 连接与网关、最近轮询时间、当前运营商；右上角「刷新」可手动刷新。
- **调试信息卡片**：显示接口最近返回与配置文件路径，便于排查问题。

**关于页**

- **界面设置**：「外观模式」（跟随系统 / 浅色模式 / 深色模式）与「APP背景」（默认渐变 / 纯白纯黑 / 自定义图片）两个二级设置页。
- **关于**：GitHub 仓库 / Release、酷安主页与兼容性提示。
- **检查更新**：应用每次启动后会静默检查更新，位于「关于」页底部的「检查更新」也可手动检查并显示当前版本；发现新版本时弹出玻璃弹窗，可点击「下载并安装」在应用内下载 APK 并调起系统安装器，首次使用需允许安装未知应用。
- **模块作者**：酷安@倾城渐无色。

### 通知

桥接运行时显示一条低优先级常驻通知，内容为当前状态（如 `中国移动 · 5G · 3/4 格`），用于确认服务存活。

### 换卡与境外使用

- 随身 WiFi 更换国内 SIM 卡：桥接识别接口返回的运营商后自动切换对应预设。
- 更换境外卡或虚拟运营商：接口返回的名称无法匹配预设时，按返回的名称、MCC/MNC 自动建立自定义运营商；也可手动在「自定义」中填写。

---

## 配置文件

桥接服务每轮将结果写入两处：

1. `/data/user/0/io.github.qinwuse.fakesim2/files/fake_sim2.json`（应用内部主配置）
2. `/sdcard/Download/fake_sim2.json`（MediaStore 公共下载目录副本，供 SystemUI 等无法读取应用私有目录的进程读取）

模块读取时会在公共下载目录与旧版兼容路径中选取最近修改且可读的副本；也可手动将 `fake_sim2.json` 放入 `/sdcard/Download/` 覆盖桥接结果（桥接运行期间会被覆盖）。

字段说明：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `enabled` | bool | 是否启用卡 2 伪装 |
| `online` | bool | 随身 WiFi 是否在线；`false` 且 `hideWhenOffline=false` 时显示无服务 |
| `hideWhenOffline` | bool | 断连时是否隐藏卡 2（与未插卡一致） |
| `carrierKey` | string | 运营商预设 key：`cmcc` / `cucc` / `ctcc` / `cbn` / `custom` |
| `carrierName` / `operatorAlphaLong` / `operatorAlphaShort` | string | 运营商全称 / 显示名 / 简称 |
| `mcc` / `mnc` | int | 移动国家码 / 网络码，如中国移动 `460` / `0` |
| `fakeSubId` | int | 假卡 subId，默认 `100`，不要与真实卡（通常为 1、2）冲突 |
| `fakeSlotIndex` | int | 假卡槽位，默认 `1`（卡 2） |
| `signalLevel` | int | 信号格数 `0~4` |
| `networkType` | string | 网络制式，如 `NR`（显示为 5G）、`LTE`（4G） |
| `iccId` / `imsi` / `phoneNumber` | string | 假卡身份信息（可选，来自随身 WiFi 当前在网卡） |

---

## 构建

环境：**JDK 17+**（已用 Android Studio 2026.2.3 内置 JBR 25 验证）、Gradle **9.9.4**、Android SDK **Platform 37.2**、AGP **9.5.3**、Kotlin Compose 插件 **2.5.0**。

```bash
# 在项目根目录执行（./gradlew 已随仓库提供）
./gradlew assembleDebug      # 输出 app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # 输出 app/build/outputs/apk/release/app-release.apk

# 依赖已缓存时可离线构建
./gradlew assembleRelease --offline
```

- 也可直接用 Android Studio（2026.2.3 或更新版本）打开项目根目录同步并构建。
- Xposed API 以 `compileOnly` 方式引用仓库内的 `app/libs/api-82.jar`（运行时由 LSPosed 提供），无需联网拉取。
- 界面依赖 Miuix KMP `0.9.5-rc06`（`miuix-ui` / `miuix-glass` / `miuix-material` / `miuix-blur` / `miuix-squircle` 的 Android 产物）与 `androidx.activity:activity-compose:1.13.0`；首次构建需联网下载这些依赖。
- release 构建需在项目根目录配置 `keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）；未配置时退回 debug 签名。
- 图标由 `tools/make_icon.py` 生成（依赖 Pillow），修改颜色或比例后重新运行即可。

---

## 常见问题

**Q：安装后状态栏没有第二组信号？**
1. 确认 LSPosed 中模块已启用，作用域同时勾选「系统框架」与「系统界面」，并已重启手机。
2. 打开应用点击「开始桥接」，确认顶部卡片显示「在线」。
3. 查看日志：`adb logcat -s FakeSim2`，正常应出现 `buildFake ok: subId=100 slot=1 carrier=...`、`fake sub callback registered`、`dispatch first ok` 等记录。

**Q：第二组信号已出现，但格数不正确或一直为 4 格？**
- 模块读取公共下载目录的 `/sdcard/Download/fake_sim2.json`。确认桥接服务正在运行且该文件持续更新（应用「状态」页会显示最近一次结果与最近轮询时间）。
- 若该文件为手动放置的旧文件，桥接运行时会覆盖它；也可删除后由桥接重新生成。

**Q：应用内显示有信号，但状态栏不显示？**
- 检查应用内「断连时隐藏卡 2」是否开启且当前 `online=false`（此时按设计隐藏）。
- 刚修改开关后等待 1~2 秒，模块每 0.6 秒检查一次配置。

**Q：换了别的随身 WiFi 还能用吗？**
- 可以试一下：协议选「自动识别」、地址留空，点「检测设备」。中兴方案（goform）、免登录的华为 HiLink、以及任意返回信号的 HTTP 接口都可以接入；除 U30 Pro 外的型号未逐一实机验证。

**Q：检测不到设备怎么办？**
- 先确认手机连的是随身 WiFi 的热点，不是家里路由器；
- 看「运行状态」卡片里的 WiFi 网关 IP，在浏览器打开它，确认能进设备后台；
- 手动选择协议（中兴 / 华为），或把设备后台里返回信号数据的接口 URL 填进地址栏后选择「通用接口」；
- 华为设备若提示需要登录，请使用浏览器登录后从开发者工具 Network 面板复制对应接口 URL，用「通用接口」模式接入。

**Q：随身 WiFi 刷了 OpenWrt 还能用吗？**
- 原版 OpenWrt 没有原厂管理接口，默认不能直接用；可以在固件侧提供返回信号的 HTTP 接口（例如 AT / mmcli / ubus 转换的 JSON），然后在应用中用「通用接口」模式填入 URL。

**Q：手机连的不是随身 WiFi 的 WiFi（中间隔了路由器）？**
- 地址留空时，自动识别会先试当前网关，再探测常见管理地址（如 `192.168.0.1`、`192.168.8.1`）；若随身 WiFi 地址不同或在其它网段，请在应用中手动填写实际管理地址。

**Q：重启后需要重新设置吗？**
- 不需要。配置与桥接开关保存在本地；开启「开机自启桥接」后开机自动恢复（HyperOS 可能需要在电池设置中允许自启或关闭省电限制，可使用应用内的「后台保活」）。

**Q：检测时返回的是网页而不是信号数据？**
- 说明该地址是路由器后台或登录页，不是信号接口。应用会提示「返回的是网页而不是信号接口」；此时清空地址留空自动探测，或换协议 / 填写具体接口 URL。

**Q：是否会影响真实 SIM 卡？**
- 不会。真实卡（槽 0）的订阅、信号、通话与数据完全走系统原生逻辑；假卡占用槽位 1，若槽位 1 实际插卡，模块自动放弃伪造（真实卡优先）。

**Q：如何检查更新？**
- 打开应用后会自动检查更新，也可在「关于」页点击「检查更新」。应用会请求 GitHub Release（优先 `api.github.com`，不可用时回退 `github.com` 跳转），发现新版本会弹窗提供「下载并安装」；下载完成后自动打开系统安装界面，网络不通时提示检查失败，可点「GitHub仓库」用浏览器手动查看。

**Q：适配其它机型或随身 WiFi 吗？**
- 仅中兴 U30 Pro 有实机验证。其它 HyperOS 机型需要系统字段一致，其它随身 WiFi 需能通过中兴 goform / 华为 HiLink / 通用接口读到信号；均需自行测试，遇到不工作的情况请附上「运行状态」与 `logcat -s FakeSim2` 日志反馈。

---

## 项目结构

```
fake-sim2/
├── build.gradle.kts                     AGP 9.5.3 / Kotlin Compose 插件 2.5.0
├── settings.gradle.kts                  仓库配置（阿里云镜像 + Google / MavenCentral）
├── gradlew / gradlew.bat / gradle/      Gradle 9.9.4 Wrapper
├── app/
│   ├── build.gradle.kts                 compileSdk 37.2 / minSdk 33 / release 签名配置
│   ├── libs/api-82.jar                  Xposed API（compileOnly）
│   └── src/main/
│       ├── AndroidManifest.xml          xposedmodule / xposedscope 声明 + 界面 + 前台服务
│       ├── assets/xposed_init           入口类：com.qinwuse.fakesim2.ModuleEntry
│       ├── res/                         图标、字符串、作用域数组、深浅色背景色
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
│               ├── MainActivity.kt            HyperOS 风格主界面（Miuix + Compose，Kotlin）
│               ├── SignalBridgeService.java   前台服务：轮询、写配置、通知
│               ├── MifiClient.java            随身 WiFi 多协议客户端（中兴 / 华为 / 通用接口）
│               ├── UpdateChecker.java           GitHub Release 版本检查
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
