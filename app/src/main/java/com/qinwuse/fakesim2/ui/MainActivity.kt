package com.qinwuse.fakesim2.ui

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.qinwuse.fakesim2.FakeConfig
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.File

/**
 * HyperOS / 澎湃 OS 风格主界面（Miuix + miuix-glass Compose）。
 *
 * 与 MiLinkBridge 使用同一套界面组件与视觉规范：渐变光晕背景、玻璃顶栏、
 * 玻璃卡片、Hero 状态卡、悬浮 Dock、胶囊选择项与玻璃弹窗。
 * 功能与旧版完全一致：卡2 开关、运营商预设/自定义、设备协议、轮询间隔、
 * 设备地址与检测、开机自启、后台保活、桥接启停、运行状态、GitHub 更新检查。
 */
class MainActivity : ComponentActivity() {

    private lateinit var sp: SharedPreferences
    private lateinit var outFile: File
    private var versionName = "0.0.0"
    private val mainHandler = Handler(Looper.getMainLooper())

    private data class Snapshot(
        val enabled: Boolean = true,
        val cfgOnline: Boolean = true,
        val hideWhenOffline: Boolean = true,
        val carrierKey: String = FakeConfig.CARRIER_CMCC,
        val carrierName: String = "中国移动",
        val mcc: Int = 460,
        val mnc: Int = 0,
        val signalLevel: Int = 4,
        val networkType: String = "NR",
        val fakeSlotIndex: Int = 1,
        val fakeSubId: Int = 100,
        val running: Boolean = false,
        val lastOk: Boolean = false,
        val lastStatus: String = "尚未轮询",
        val lastRaw: String = "",
        val lastTime: Long = 0L,
        val followWifi: Boolean = true,
        val hideOfflinePref: Boolean = true,
        val autoStart: Boolean = false,
        val carrierAuto: Boolean = true,
        val protocol: String = MifiClient.PROTO_AUTO,
        val intervalMs: Long = SignalBridgeService.DEFAULT_INTERVAL_MS,
        val wifiConnected: Boolean = false,
        val gateway: String? = null
    )

    private sealed interface DialogState {
        data class Disclaimer(val withSkip: Boolean) : DialogState
        data class Update(val version: String, val apkUrl: String?, val pageUrl: String?) : DialogState
    }

    private enum class SettingsSubPage(val title: String, val subtitle: String) {
        THEME("外观模式", "跟随系统、浅色或深色外观"),
        BACKGROUND("APP背景", "更改APP的背景样式")
    }

    private sealed interface UpdateUi {
        data object Idle : UpdateUi
        data object Checking : UpdateUi
        data class Latest(val text: String) : UpdateUi
        data class Error(val text: String) : UpdateUi
        data class Found(val text: String) : UpdateUi
    }

    // ------------------------------------------------------------ ui state

    private var selectedTab by mutableIntStateOf(0)
    private var settingsSubPage by mutableStateOf<SettingsSubPage?>(null)
    private var dialog by mutableStateOf<DialogState?>(null)
    private var nowTick by mutableLongStateOf(System.currentTimeMillis())
    private var snap by mutableStateOf(Snapshot())
    private var themeMode by mutableStateOf(THEME_SYSTEM)
    private var bgMode by mutableStateOf(BG_DEFAULT)
    private var bgImageVersion by mutableIntStateOf(0)

    private val bgImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) saveBackgroundImage(uri)
        }

    private var urlText by mutableStateOf("")
    private var showCustom by mutableStateOf(false)
    private var customName by mutableStateOf("")
    private var customShort by mutableStateOf("")
    private var customMcc by mutableStateOf("")
    private var customMnc by mutableStateOf("")

    private var detecting by mutableStateOf(false)
    private var detectText by mutableStateOf("")

    private var updateUi by mutableStateOf<UpdateUi>(UpdateUi.Idle)
    private var updateDownloading by mutableStateOf(false)
    private var updateProgress by mutableFloatStateOf(0f)
    private var pendingUpdate by mutableStateOf<DialogState.Update?>(null)
    private var warnCardVisible by mutableStateOf(true)

    private val ticker = object : Runnable {
        override fun run() {
            refreshNow()
            mainHandler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sp = SignalBridgeService.prefs(this)
        outFile = File(filesDir, "fake_sim2.json")
        migrateLegacyConfigIfNeeded()
        versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "0.0.0"
        } catch (t: Throwable) {
            "0.0.0"
        }
        urlText = sp.getString(SignalBridgeService.KEY_URL, "") ?: ""
        themeMode = sp.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        bgMode = sp.getString(KEY_BG_MODE, BG_DEFAULT) ?: BG_DEFAULT
        if (bgMode == BG_IMAGE && !backgroundImageFile().exists()) bgMode = BG_DEFAULT
        warnCardVisible = sp.getString(KEY_WARN_CARD_HIDDEN_VERSION, "") != versionName
        snap = readSnapshot()
        setContent {
            val controller = remember(themeMode) { ThemeController(themeModeFor(themeMode)) }
            MiuixTheme(controller = controller) {
                SystemBarsEffect(isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f)
                DashboardScreen()
            }
        }
        // 仅在首次进入时提示，旋转屏幕等重建 Activity 不重复弹出
        if (savedInstanceState == null) {
            mainHandler.postDelayed({ showDisclaimerIfNeeded() }, 350L)
            // 启动时静默检查更新，有新版再弹提示；若已有弹窗则排队等它关闭后显示
            mainHandler.postDelayed({
                if (!isFinishing && !isDestroyed) checkUpdate(manual = false)
            }, 1400L)
        }
    }

    override fun onResume() {
        super.onResume()
        mainHandler.removeCallbacks(ticker)
        mainHandler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        mainHandler.removeCallbacks(ticker)
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
    }

    // ------------------------------------------------------------ logic

    private fun themeModeFor(value: String): ColorSchemeMode = when (value) {
        THEME_LIGHT -> ColorSchemeMode.Light
        THEME_DARK -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }

    private fun themeLabel(value: String): String {
        val index = THEME_VALUES.indexOf(value)
        return if (index >= 0) THEME_NAMES[index] else THEME_NAMES[0]
    }

    private fun bgModeLabel(value: String): String = when (value) {
        BG_SOLID -> "纯白 / 纯黑"
        BG_IMAGE -> "自定义图片"
        else -> "默认"
    }

    private fun backgroundImageFile(): File = File(filesDir, BG_IMAGE_FILE)

    private fun loadBackgroundImage(): ImageBitmap? {
        val file = backgroundImageFile()
        if (!file.exists()) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveBackgroundImage(uri: Uri) {
        try {
            val source = ImageDecoder.createSource(contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width.coerceAtLeast(1)
                val h = info.size.height.coerceAtLeast(1)
                val scale = minOf(1f, 2400f / maxOf(w, h))
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1)
                )
            }
            backgroundImageFile().outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bitmap.recycle()
            sp.edit().putString(KEY_BG_MODE, BG_IMAGE).apply()
            bgImageVersion++
            bgMode = BG_IMAGE
            toast("已设置自定义背景图片")
        } catch (_: Throwable) {
            toast("设置背景图片失败，请换一张图片重试")
        }
    }

    private fun migrateLegacyConfigIfNeeded() {
        if (outFile.isFile) return
        try {
            val legacy = File(getExternalFilesDir(null), "fake_sim2.json")
            if (legacy.isFile) {
                val cfg = FakeConfig.loadFrom(legacy)
                FakeConfig.writeTo(outFile, cfg)
                SignalBridgeService.writePublicCopy(this, cfg)
            }
        } catch (_: Throwable) {
        }
    }

    private fun writeConfig(cfg: FakeConfig) {
        FakeConfig.writeTo(outFile, cfg)
        SignalBridgeService.writePublicCopy(this, cfg)
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    private fun openUrl(url: String?) {
        if (url.isNullOrBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (t: Throwable) {
            toast("无法打开浏览器：" + t.message)
        }
    }

    /** 进入应用时弹出兼容性提示：仅在中兴 U30 Pro 上实测，其它机型/设备请自测。 */
    private fun showDisclaimerIfNeeded() {
        if (isFinishing) return
        // 同一个版本点过「不再提示」才跳过；升级版本后会再次提醒
        if (versionName == sp.getString(KEY_DISCLAIMER_SKIP_VERSION, "")) return
        dialog = DialogState.Disclaimer(true)
    }

    private fun readSnapshot(): Snapshot {
        val cfg = try {
            val loaded = FakeConfig.loadFrom(outFile)
            if (outFile.isFile) loaded else FakeConfig()
        } catch (t: Throwable) {
            FakeConfig()
        }
        return Snapshot(
            enabled = cfg.enabled,
            cfgOnline = cfg.online,
            hideWhenOffline = cfg.hideWhenOffline,
            carrierKey = cfg.carrierKey ?: FakeConfig.CARRIER_CMCC,
            carrierName = cfg.carrierName ?: "未知运营商",
            mcc = cfg.mcc,
            mnc = cfg.mnc,
            signalLevel = cfg.signalLevel,
            networkType = cfg.networkType ?: "",
            fakeSlotIndex = cfg.fakeSlotIndex,
            fakeSubId = cfg.fakeSubId,
            running = SignalBridgeService.running,
            lastOk = SignalBridgeService.lastOk,
            lastStatus = SignalBridgeService.lastStatus ?: "尚未轮询",
            lastRaw = SignalBridgeService.lastRaw ?: "",
            lastTime = SignalBridgeService.lastTime,
            followWifi = sp.getBoolean(SignalBridgeService.KEY_FOLLOW_WIFI, true),
            hideOfflinePref = sp.getBoolean(SignalBridgeService.KEY_HIDE_OFFLINE, cfg.hideWhenOffline),
            autoStart = sp.getBoolean(SignalBridgeService.KEY_AUTO_START, false),
            carrierAuto = sp.getBoolean(SignalBridgeService.KEY_CARRIER_AUTO, true),
            protocol = sp.getString(SignalBridgeService.KEY_PROTOCOL, MifiClient.PROTO_AUTO) ?: MifiClient.PROTO_AUTO,
            intervalMs = sp.getLong(SignalBridgeService.KEY_INTERVAL, SignalBridgeService.DEFAULT_INTERVAL_MS),
            wifiConnected = NetUtil.isWifiConnected(this),
            gateway = NetUtil.gatewayIp(this)
        )
    }

    private fun refreshNow() {
        nowTick = System.currentTimeMillis()
        val next = readSnapshot()
        if (next != snap) {
            snap = next
            if (FakeConfig.CARRIER_CUSTOM == next.carrierKey && !showCustom) {
                showCustom = true
                prefillCustom()
            }
        }
    }

    private fun setEnabled(checked: Boolean) {
        try {
            val cfg = FakeConfig.loadFrom(outFile)
            cfg.enabled = checked
            writeConfig(cfg)
            refreshNow()
        } catch (t: Throwable) {
            toast("写入失败: " + t.message)
        }
    }

    private fun setFollowWifi(checked: Boolean) {
        sp.edit().putBoolean(SignalBridgeService.KEY_FOLLOW_WIFI, checked).apply()
        refreshNow()
    }

    /** 开关“断连时隐藏卡2”：写偏好 + 立即更新配置（私有文件与公共副本），模块 1 秒内生效。 */
    private fun setHideWhenOffline(hide: Boolean) {
        sp.edit().putBoolean(SignalBridgeService.KEY_HIDE_OFFLINE, hide).apply()
        Log.i("FakeSim2UI", "hideWhenOffline=$hide prefs=${sp.all} dataDir=$dataDir")
        try {
            val cfg = FakeConfig.loadFrom(outFile)
            cfg.hideWhenOffline = hide
            writeConfig(cfg)
            refreshNow()
        } catch (t: Throwable) {
            toast("写入失败: " + t.message)
        }
    }

    private fun setAutoStart(checked: Boolean) {
        sp.edit().putBoolean(SignalBridgeService.KEY_AUTO_START, checked).apply()
        refreshNow()
    }

    private fun setProtocol(key: String) {
        sp.edit().putString(SignalBridgeService.KEY_PROTOCOL, key).apply()
        refreshNow()
    }

    private fun setInterval(ms: Long) {
        sp.edit().putLong(SignalBridgeService.KEY_INTERVAL, ms).apply()
        refreshNow()
    }

    private fun selectCarrier(key: String) {
        if (FakeConfig.CARRIER_CUSTOM == key) {
            showCustom = !showCustom
            if (showCustom) prefillCustom()
            return
        }
        sp.edit().putBoolean(SignalBridgeService.KEY_CARRIER_AUTO, false).apply()
        try {
            val cfg = FakeConfig.loadFrom(outFile)
            cfg.applyCarrier(key)
            writeConfig(cfg)
            refreshNow()
            toast("卡2 已切换为 " + cfg.carrierName)
        } catch (t: Throwable) {
            toast("写入失败: " + t.message)
        }
    }

    private fun selectCarrierAuto() {
        sp.edit().putBoolean(SignalBridgeService.KEY_CARRIER_AUTO, true).apply()
        showCustom = false
        refreshNow()
        toast("运营商已设为跟随随身 WiFi")
    }

    private fun prefillCustom() {
        try {
            val cfg = FakeConfig.loadFrom(outFile)
            if (customName.isEmpty()) customName = cfg.carrierName ?: ""
            if (customShort.isEmpty()) customShort = cfg.operatorAlphaShort ?: ""
            if (customMcc.isEmpty()) customMcc = cfg.mcc.toString()
            if (customMnc.isEmpty()) customMnc = cfg.mnc.toString()
        } catch (_: Throwable) {
        }
    }

    private fun applyCustomCarrier() {
        val name = customName.trim()
        if (name.isEmpty()) {
            toast("请填写运营商名称")
            return
        }
        val shortName = customShort.trim()
        val mcc = parseInt(customMcc, 460)
        val mnc = parseInt(customMnc, 0)
        sp.edit().putBoolean(SignalBridgeService.KEY_CARRIER_AUTO, false).apply()
        try {
            val cfg = FakeConfig.loadFrom(outFile)
            cfg.applyCustom(name, shortName, mcc, mnc)
            writeConfig(cfg)
            refreshNow()
            toast("卡2 已切换为 " + cfg.carrierName + " (" + cfg.mcc + String.format("%02d", cfg.mnc) + ")")
        } catch (t: Throwable) {
            toast("写入失败: " + t.message)
        }
    }

    private fun parseInt(s: String, def: Int): Int =
        try {
            s.trim().toInt()
        } catch (t: Throwable) {
            def
        }

    /** 检测设备：在工作线程里探测当前网关/常见管理地址/所填 URL，结果写回 detectText。 */
    private fun startDetect() {
        if (detecting) return
        val target = urlText.trim()
        sp.edit().putString(SignalBridgeService.KEY_URL, target).apply()
        val proto = sp.getString(SignalBridgeService.KEY_PROTOCOL, MifiClient.PROTO_AUTO) ?: MifiClient.PROTO_AUTO
        val gw = NetUtil.gatewayIp(this)
        detecting = true
        detectText = "正在检测…（依次探测当前网关与常见管理地址，最多十几秒）"
        Thread({
            val res = try {
                MifiClient.probe(target, proto, gw)
            } catch (t: Throwable) {
                null
            }
            mainHandler.post {
                if (isFinishing) return@post
                detecting = false
                if (res != null && res.ok) {
                    val msg = "检测成功：" + MifiClient.labelOf(res.protocol) + " @ " + res.host +
                        " · " + (res.providerName ?: "运营商未知") +
                        " · " + res.level + "/4 格" +
                        (if (res.rsrp != 0) " · RSRP " + res.rsrp + " dBm" else "") +
                        (if (res.networkType != null) " · " + res.networkType else "")
                    detectText = msg
                    toast("检测成功，可开始桥接")
                } else {
                    val raw = res?.raw ?: "检测异常"
                    detectText = "未检测到可用设备：$raw\n请确认手机已连上随身 WiFi 热点；仍不行可把设备后台地址或接口 URL 填到上方，并手动选择协议。"
                    toast("未检测到设备")
                }
            }
        }, "FakeSim2Detect").start()
    }

    /** 检查 GitHub Release 最新版本（工作线程请求，结果更新 updateUi 并弹窗）。 */
    private fun checkUpdate(manual: Boolean = true) {
        if (updateUi is UpdateUi.Checking) return
        updateUi = UpdateUi.Checking
        Thread({
            val r = UpdateChecker.latest()
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                if (r == null || !r.ok) {
                    if (manual) {
                        updateUi = UpdateUi.Error(
                            "检查失败：" + (if (r?.error != null) r.error else "网络异常") +
                                "\n请检查网络后重试"
                        )
                        toast("检查更新失败，请检查网络")
                    } else {
                        updateUi = UpdateUi.Idle
                        Log.w("FakeSim2Update", "auto check failed: " + r?.error)
                    }
                    return@post
                }
                val shown = UpdateChecker.displayVersion(r.tag)
                if (UpdateChecker.isNewer(r.tag, versionName)) {
                    updateUi = UpdateUi.Found("发现新版本 $shown（当前 $versionName）")
                    val info = DialogState.Update(shown, r.apkUrl, r.pageUrl)
                    if (dialog == null) dialog = info else pendingUpdate = info
                } else {
                    val same = shown == versionName
                    updateUi = UpdateUi.Latest(
                        if (same) "已是最新版本（$versionName）"
                        else "当前版本 $versionName 高于 GitHub 最新 $shown"
                    )
                    if (manual) toast("已是最新版本")
                }
            }
        }, "FakeSim2Update").start()
    }

    /** 在应用内下载新版 APK，完成后调起系统安装器。 */
    private fun startUpdateDownload(info: DialogState.Update) {
        val url = info.apkUrl
        if (url.isNullOrBlank()) {
            dialog = null
            openUrl(info.pageUrl)
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            toast("请先允许安装未知应用，然后返回重试")
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (error: Throwable) {
                toast("无法打开安装权限设置：${error.message ?: error}")
            }
            return
        }
        if (updateDownloading) return
        val dir = File(cacheDir, "updates")
        if (dir.exists()) dir.listFiles()?.forEach { it.delete() } else dir.mkdirs()
        val destination = File(dir, "FakeSim2-update.apk")
        updateDownloading = true
        updateProgress = 0f
        UpdateDownloader.downloadAsync(url, destination, { downloaded, total ->
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                updateProgress = if (total > 0L) {
                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else if (downloaded > 0L) {
                    (updateProgress + 0.02f).coerceAtMost(0.95f)
                } else {
                    updateProgress
                }
            }
        }) { file, error ->
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                updateDownloading = false
                if (error != null || file == null) {
                    Log.w("FakeSim2Update", "update download failed: $error")
                    toast("下载更新失败：${error ?: "未知错误"}")
                    return@post
                }
                updateProgress = 1f
                dialog = null
                toast("下载完成，正在打开安装界面")
                installApkFile(file)
            }
        }
    }

    private fun installApkFile(file: File) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                toast("请先允许安装未知应用，然后重试")
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
                return
            }
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (error: Throwable) {
            Log.w("FakeSim2Update", "install apk failed: $error")
            toast("无法打开安装界面：${error.message ?: error}")
        }
    }

    private fun toggleBridge() {
        Log.i("FakeSim2UI", "toggleBridge clicked, running=" + SignalBridgeService.running)
        if (SignalBridgeService.running) {
            stopService(Intent(this, SignalBridgeService::class.java))
            SignalBridgeService.running = false
            toast("桥接已停止")
            refreshNow()
            return
        }
        sp.edit()
            .putString(SignalBridgeService.KEY_URL, urlText.trim())
            .putBoolean(SignalBridgeService.KEY_FOLLOW_WIFI, snap.followWifi)
            .putBoolean(SignalBridgeService.KEY_HIDE_OFFLINE, snap.hideOfflinePref)
            .putBoolean(SignalBridgeService.KEY_AUTO_START, snap.autoStart)
            .apply()
        try {
            val cfg = FakeConfig.loadFrom(outFile)
            cfg.enabled = snap.enabled
            writeConfig(cfg)
        } catch (_: Throwable) {
        }
        val i = Intent(this, SignalBridgeService::class.java)
        i.putExtra(SignalBridgeService.EXTRA_URL, urlText.trim())
        startForegroundService(i)
        toast("桥接已启动")
        mainHandler.postDelayed({ refreshNow() }, 400L)
    }

    private fun openBatterySettings() {
        try {
            val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            i.data = Uri.parse("package:$packageName")
            startActivity(i)
        } catch (t: Throwable) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (ignored: Throwable) {
                toast("无法打开电池优化设置")
            }
        }
    }

    private fun fillGateway() {
        val gw = NetUtil.gatewayIp(this)
        if (gw == null) {
            toast("当前未获取到网关，请确认已连接 WiFi")
        } else {
            urlText = gw
            sp.edit().putString(SignalBridgeService.KEY_URL, gw).apply()
            toast("已填入并保存当前网关 $gw")
        }
    }

    private fun saveUrl() {
        sp.edit().putString(SignalBridgeService.KEY_URL, urlText.trim()).apply()
        toast(if (urlText.isBlank()) "已保存为空，将自动探测设备" else "已保存设备地址")
    }

    private fun friendlyAge(millis: Long): String {
        val s = (millis.coerceAtLeast(0L)) / 1000L
        return when {
            s < 2 -> "刚刚"
            s < 60 -> "$s 秒前"
            s < 3600 -> "${s / 60} 分钟前"
            else -> "${s / 3600} 小时前"
        }
    }

    // ================================================================ compose

    @Suppress("DEPRECATION")
    @Composable
    private fun SystemBarsEffect(isDark: Boolean) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    @Composable
    private fun DashboardScreen() {
        val bgBackdrop = rememberLayerBackdrop()
        val pageBackdrop = rememberLayerBackdrop()
        val listState = rememberLazyListState()
        val subListState = rememberLazyListState()
        var topBarHeightPx by remember { mutableIntStateOf(0) }
        val density = LocalDensity.current
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val configuration = LocalConfiguration.current
        val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
        val subPage = settingsSubPage

        LaunchedEffect(selectedTab) {
            settingsSubPage = null
            listState.scrollToItem(0)
        }
        LaunchedEffect(subPage) {
            if (subPage != null) subListState.scrollToItem(0)
        }
        LaunchedEffect(dialog) {
            if (dialog == null) {
                val next = pendingUpdate
                if (next != null) {
                    pendingUpdate = null
                    dialog = next
                }
            }
        }
        BackHandler(enabled = subPage != null) { settingsSubPage = null }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(pageBackdrop)
                ) {
                    PageBackground(bgBackdrop)
                    val topPad = with(density) { topBarHeightPx.toDp() }
                    if (subPage == null) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = if (isLandscape) 98.dp else 18.dp,
                                end = 18.dp,
                                top = if (topBarHeightPx > 0) topPad + 8.dp else 104.dp,
                                bottom = if (isLandscape) navBottom + 24.dp else navBottom + 104.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "hero") { HeroCard(bgBackdrop) }
                            when (selectedTab) {
                                0 -> mappingTab(bgBackdrop)
                                1 -> statusTab(bgBackdrop)
                                else -> aboutTab(bgBackdrop)
                            }
                        }
                    } else {
                        LazyColumn(
                            state = subListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 18.dp,
                                end = 18.dp,
                                top = if (topBarHeightPx > 0) topPad + 8.dp else 104.dp,
                                bottom = navBottom + 40.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "sub_options") { SettingsSubPageContent(subPage, bgBackdrop) }
                        }
                    }
                }
                if (subPage == null) {
                    GlassTopAppBar(
                        title = "随身 WiFi 信号映射",
                        subtitle = "FakeSim2 · v$versionName",
                        expandable = false,
                        progressiveBlur = true,
                        backdrop = pageBackdrop,
                        isContentScrolled = listState.canScrollBackward,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .onSizeChanged { topBarHeightPx = it.height }
                    )
                    FloatingDock(
                        backdrop = pageBackdrop,
                        selectedIndex = selectedTab,
                        vertical = isLandscape,
                        onSelect = { selectedTab = it },
                        modifier = if (isLandscape) {
                            Modifier
                                .align(Alignment.CenterStart)
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Start))
                                .padding(start = 10.dp)
                        } else {
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = navBottom + 10.dp)
                        }
                    )
                } else {
                    GlassTopAppBar(
                        title = subPage.title,
                        subtitle = subPage.subtitle,
                        expandable = false,
                        progressiveBlur = true,
                        backdrop = pageBackdrop,
                        isContentScrolled = subListState.canScrollBackward,
                        navigationIcon = {
                            GlassIconButton(onClick = { settingsSubPage = null }) {
                                ChevronLeftGlyph(color = MiuixTheme.colorScheme.onSurface)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .onSizeChanged { topBarHeightPx = it.height }
                    )
                }
                AppDialogHost(pageBackdrop)
            }
        }
    }

    // ------------------------------------------------------------- background

    @Composable
    private fun PageBackground(backdrop: LayerBackdrop) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val background = MiuixTheme.colorScheme.background
        val image = remember(bgMode, bgImageVersion) {
            if (bgMode == BG_IMAGE) loadBackgroundImage() else null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .drawBehind {
                    drawRect(background)
                    if (bgMode == BG_IMAGE && image != null) {
                        val iw = image.width.toFloat()
                        val ih = image.height.toFloat()
                        val scale = maxOf(size.width / iw, size.height / ih)
                        val srcW = (size.width / scale).coerceAtMost(iw).coerceAtLeast(1f)
                        val srcH = (size.height / scale).coerceAtMost(ih).coerceAtLeast(1f)
                        drawImage(
                            image = image,
                            srcOffset = IntOffset(
                                ((iw - srcW) / 2f).toInt().coerceAtLeast(0),
                                ((ih - srcH) / 2f).toInt().coerceAtLeast(0)
                            ),
                            srcSize = IntSize(srcW.toInt(), srcH.toInt()),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.Medium
                        )
                        drawRect(if (isDark) Color(0x4D000000) else Color(0x40FFFFFF))
                        return@drawBehind
                    }
                    if (bgMode == BG_SOLID) {
                        drawRect(if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF))
                        return@drawBehind
                    }
                    if (isDark) {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0B0E15), Color(0xFF11152A), Color(0xFF0C1018))
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x993482FF), Color(0x003482FF)),
                                center = Offset(size.width * 0.86f, size.height * 0.10f),
                                radius = size.width * 0.95f
                            ),
                            radius = size.width * 0.95f,
                            center = Offset(size.width * 0.86f, size.height * 0.10f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x777C5CFC), Color(0x007C5CFC)),
                                center = Offset(size.width * 0.02f, size.height * 0.40f),
                                radius = size.width * 0.92f
                            ),
                            radius = size.width * 0.92f,
                            center = Offset(size.width * 0.02f, size.height * 0.40f)
                        )
                    } else {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color(0xFFEDF3FF), Color(0xFFF5F2FF), Color(0xFFF4F6FB))
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xB35C9CFF), Color(0x005C9CFF)),
                                center = Offset(size.width * 0.90f, size.height * 0.07f),
                                radius = size.width * 0.95f
                            ),
                            radius = size.width * 0.95f,
                            center = Offset(size.width * 0.90f, size.height * 0.07f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x998A6CFF), Color(0x008A6CFF)),
                                center = Offset(size.width * 0.0f, size.height * 0.42f),
                                radius = size.width * 0.95f
                            ),
                            radius = size.width * 0.95f,
                            center = Offset(size.width * 0.0f, size.height * 0.42f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x66FF9EC4), Color(0x00FF9EC4)),
                                center = Offset(size.width * 0.78f, size.height * 0.64f),
                                radius = size.width * 0.72f
                            ),
                            radius = size.width * 0.72f,
                            center = Offset(size.width * 0.78f, size.height * 0.64f)
                        )
                    }
                }
        )
    }

    // ------------------------------------------------------------- floating dock

    @Composable
    private fun FloatingDock(
        backdrop: LayerBackdrop,
        selectedIndex: Int,
        vertical: Boolean,
        onSelect: (Int) -> Unit,
        modifier: Modifier = Modifier
    ) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val onSurface = MiuixTheme.colorScheme.onSurface
        val density = LocalDensity.current
        val shape = remember {
            // 胶囊形 + 普通圆角：与 clip/描边几何完全一致，避免连续圆角在四角产生折线感
            GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50), smoothing = 0f)
        }
        val scope = rememberCoroutineScope()
        val indicatorStart = remember { Animatable(0f) }
        val indicatorEnd = remember { Animatable(0f) }
        var indicatorReady by remember { mutableStateOf(false) }
        val itemBounds = remember { arrayOfNulls<Rect>(DOCK_TABS.size) }
        var boundsTick by remember { mutableIntStateOf(0) }
        var dragging by remember { mutableStateOf(false) }
        var hoverIndex by remember { mutableIntStateOf(selectedIndex) }
        val currentSelected by rememberUpdatedState(selectedIndex)
        val dragStart = remember { mutableFloatStateOf(0f) }
        val dragEnd = remember { mutableFloatStateOf(0f) }
        val indicatorSpring = remember {
            spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 900f)
        }
        val indicatorFill = Brush.verticalGradient(
            if (isDark) {
                listOf(
                    Color.White.copy(alpha = if (dragging) 0.20f else 0.14f),
                    Color.White.copy(alpha = if (dragging) 0.14f else 0.09f)
                )
            } else {
                listOf(
                    Color.Black.copy(alpha = if (dragging) 0.085f else 0.055f),
                    Color.Black.copy(alpha = if (dragging) 0.06f else 0.035f)
                )
            }
        )

        fun axisStart(rect: Rect): Float = if (vertical) rect.top else rect.left
        fun axisEnd(rect: Rect): Float = if (vertical) rect.bottom else rect.right
        fun axisCenter(rect: Rect): Float = (axisStart(rect) + axisEnd(rect)) / 2f

        val baseRect = itemBounds.firstOrNull { it != null }
        val indicatorThickness = if (baseRect == null) {
            44.dp
        } else with(density) {
            (if (vertical) baseRect.width else baseRect.height).toDp()
        }
        val indicatorShape = remember(indicatorThickness) {
            GlassShape(indicatorThickness / 2, smoothing = 0f)
        }

        LaunchedEffect(selectedIndex, boundsTick, vertical) {
            val target = itemBounds.getOrNull(selectedIndex) ?: return@LaunchedEffect
            if (!indicatorReady) {
                indicatorStart.snapTo(axisStart(target))
                indicatorEnd.snapTo(axisEnd(target))
                indicatorReady = true
            } else {
                coroutineScope {
                    launch { indicatorStart.animateTo(axisStart(target), indicatorSpring) }
                    launch { indicatorEnd.animateTo(axisEnd(target), indicatorSpring) }
                }
            }
        }

        val containerModifier = modifier
            .glassPanel(
                backdrop = backdrop,
                shape = shape,
                style = GlassDefaults.style(isDark),
                material = GlassMaterials.puredThinGlass(isDark),
                stroke = GlassEdgeStrokes.forTheme(isDark),
                shading = false
            )
            .clip(shape)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .pointerInput(vertical) {
                detectDragGestures(
                    onDragStart = {
                        if (indicatorReady) {
                            dragging = true
                            hoverIndex = currentSelected
                            dragStart.floatValue = indicatorStart.value
                            dragEnd.floatValue = indicatorEnd.value
                        }
                    },
                    onDragCancel = {
                        if (dragging) {
                            dragging = false
                            val target = itemBounds.getOrNull(hoverIndex)
                            scope.launch {
                                indicatorStart.snapTo(dragStart.floatValue)
                                indicatorEnd.snapTo(dragEnd.floatValue)
                                if (hoverIndex != currentSelected) onSelect(hoverIndex)
                                else if (target != null) {
                                    coroutineScope {
                                        launch { indicatorStart.animateTo(axisStart(target), indicatorSpring) }
                                        launch { indicatorEnd.animateTo(axisEnd(target), indicatorSpring) }
                                    }
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        if (dragging) {
                            val target = hoverIndex
                            dragging = false
                            scope.launch {
                                indicatorStart.snapTo(dragStart.floatValue)
                                indicatorEnd.snapTo(dragEnd.floatValue)
                                val bounds = itemBounds.getOrNull(target)
                                if (target != currentSelected) {
                                    onSelect(target)
                                } else if (bounds != null) {
                                    coroutineScope {
                                        launch { indicatorStart.animateTo(axisStart(bounds), indicatorSpring) }
                                        launch { indicatorEnd.animateTo(axisEnd(bounds), indicatorSpring) }
                                    }
                                }
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        if (!dragging) return@detectDragGestures
                        change.consume()
                        val first = itemBounds.firstOrNull { it != null } ?: return@detectDragGestures
                        val last = itemBounds.lastOrNull { it != null } ?: return@detectDragGestures
                        val span = dragEnd.floatValue - dragStart.floatValue
                        val delta = if (vertical) dragAmount.y else dragAmount.x
                        val minStart = axisStart(first)
                        val maxStart = (axisEnd(last) - span).coerceAtLeast(minStart)
                        val nextStart = (dragStart.floatValue + delta).coerceIn(minStart, maxStart)
                        dragStart.floatValue = nextStart
                        dragEnd.floatValue = nextStart + span
                        val center = nextStart + span / 2f
                        var best = 0
                        var bestDist = Float.MAX_VALUE
                        itemBounds.forEachIndexed { index, rect ->
                            if (rect != null) {
                                val dist = kotlin.math.abs(center - axisCenter(rect))
                                if (dist < bestDist) {
                                    bestDist = dist
                                    best = index
                                }
                            }
                        }
                        hoverIndex = best
                    }
                )
            }

        val dockItems: @Composable () -> Unit = {
            val activeIndex = if (dragging) hoverIndex else selectedIndex
            DOCK_TABS.forEachIndexed { index, label ->
                val selected = index == activeIndex
                val tint = if (selected) onSurface else onSurface.copy(alpha = 0.55f)
                Column(
                    modifier = Modifier
                        .then(
                            if (vertical) Modifier.height(56.dp).width(96.dp)
                            else Modifier.width(96.dp)
                        )
                        .onGloballyPositioned { coords ->
                            val rect = coords.boundsInParent()
                            if (itemBounds[index] != rect) {
                                itemBounds[index] = rect
                                boundsTick++
                            }
                        }
                        .clip(RoundedCornerShape(24.dp))
                        .pointerInput(index, selectedIndex) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                // 手指一按下就立即切换，不等抬起
                                onSelect(index)
                                // 等待手势结束；不消费事件，让外层仍可检测拖动
                                do {
                                    val event = awaitPointerEvent()
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    DockGlyph(index = index, color = tint, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = label,
                        style = MiuixTheme.textStyles.footnote2,
                        color = tint,
                        maxLines = 1
                    )
                }
            }
        }

        Box(modifier = containerModifier) {
            if (indicatorReady && baseRect != null) {
                val rawStart = if (dragging) dragStart.floatValue else indicatorStart.value
                val rawEnd = if (dragging) dragEnd.floatValue else indicatorEnd.value
                val lengthDp = with(density) { (rawEnd - rawStart).coerceAtLeast(1f).toDp() }
                val thicknessDp = with(density) {
                    (if (vertical) baseRect.width else baseRect.height).toDp()
                }
                val xDp = with(density) { (if (vertical) 0f else rawStart).toDp() }
                val yDp = with(density) { (if (vertical) rawStart else 0f).toDp() }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = xDp, y = yDp)
                        .then(
                            if (vertical) {
                                Modifier.width(thicknessDp).height(lengthDp)
                            } else {
                                Modifier.width(lengthDp).height(thicknessDp)
                            }
                        )
                        .clip(indicatorShape)
                        .background(indicatorFill)
                )
            }
            if (vertical) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { dockItems() }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) { dockItems() }
            }
        }
    }

    @Composable
    private fun DockGlyph(index: Int, color: Color, modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val unit = size.minDimension / 24f
            when (index) {
                0 -> {
                    // 映射：四格信号柱
                    val stroke = 3.2f * unit
                    val heights = floatArrayOf(6f, 10f, 14f, 18f)
                    val xs = floatArrayOf(5.2f, 9.8f, 14.4f, 19f)
                    for (i in 0..3) {
                        val x = xs[i] * unit
                        drawLine(
                            color = color,
                            start = Offset(x, 21.5f * unit - heights[i] * unit),
                            end = Offset(x, 21.5f * unit),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
                1 -> {
                    // 状态：心电脉冲
                    val path = Path().apply {
                        moveTo(2f * unit, 13f * unit)
                        lineTo(7f * unit, 13f * unit)
                        lineTo(10f * unit, 6.5f * unit)
                        lineTo(14f * unit, 18f * unit)
                        lineTo(17f * unit, 10.5f * unit)
                        lineTo(22f * unit, 10.5f * unit)
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 2.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                else -> {
                    // 关于：信息圆圈
                    drawCircle(
                        color = color,
                        radius = 9.2f * unit,
                        center = Offset(12f * unit, 12f * unit),
                        style = Stroke(width = 2.0f * unit)
                    )
                    drawCircle(color = color, radius = 1.5f * unit, center = Offset(12f * unit, 7.8f * unit))
                    drawLine(
                        color = color,
                        start = Offset(12f * unit, 11.2f * unit),
                        end = Offset(12f * unit, 16.6f * unit),
                        strokeWidth = 2.0f * unit,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------- hero card

    private enum class StatusLevel { OK, WARN, ERROR, IDLE }

    @Composable
    private fun isDarkTheme(): Boolean = MiuixTheme.colorScheme.background.luminance() < 0.5f

    @Composable
    private fun StatusLevel.color(): Color {
        val dark = isDarkTheme()
        return when (this) {
            StatusLevel.OK -> if (dark) Color(0xFF5BD693) else Color(0xFF34C759)
            StatusLevel.WARN -> if (dark) Color(0xFFFFC44D) else Color(0xFFFFB020)
            StatusLevel.ERROR -> if (dark) Color(0xFFFF6B60) else Color(0xFFFF453A)
            StatusLevel.IDLE -> MiuixTheme.colorScheme.onSurface.copy(alpha = 0.45f)
        }
    }

    @Composable
    private fun BrandGlyph(modifier: Modifier = Modifier) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF3B7CFF), Color(0xFF8A5CF6))))
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(9.dp)) {
                val w = size.width
                val h = size.height
                val gap = w * 0.10f
                val bw = (w - gap * 3) / 4f
                val radius = CornerRadius(bw * 0.42f, bw * 0.42f)
                val heights = floatArrayOf(0.38f, 0.56f, 0.78f, 1.0f)
                for (i in 0..3) {
                    val bh = h * heights[i]
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(i * (bw + gap), h - bh),
                        size = Size(bw, bh),
                        cornerRadius = radius
                    )
                }
            }
        }
    }

    @Composable
    private fun HeroCard(backdrop: LayerBackdrop) {
        val isDark = isDarkTheme()
        val onSurface = MiuixTheme.colorScheme.onSurface
        val secondary = onSurface.copy(alpha = 0.68f)
        val shape = GlassShape(28.dp, smoothing = 0f)
        val s = snap
        // 读取 nowTick，保证「x 秒前」随秒刷新
        val now = nowTick

        val running = s.running
        val online = running && s.lastOk
        val level = when {
            !running -> StatusLevel.IDLE
            online -> StatusLevel.OK
            s.hideWhenOffline -> StatusLevel.IDLE
            else -> StatusLevel.WARN
        }
        val line1 = when {
            !running -> "桥接未启动"
            online -> "${s.carrierName} · 在线"
            s.hideWhenOffline -> "${s.carrierName} · 已隐藏"
            else -> "${s.carrierName} · 无服务"
        }
        val line2 = when {
            !running -> "卡2 待命中 · 点按查看运行状态"
            online -> "卡2 · 槽位 ${s.fakeSlotIndex} · subId ${s.fakeSubId} · 信号 ${s.signalLevel}/4"
            s.hideWhenOffline -> "断连时隐藏卡2（像未插卡），不显示无服务"
            else -> "已保留卡2 并显示无服务"
        }
        val line3 = if (s.lastTime <= 0L) "尚未轮询" else "轮询更新于 ${friendlyAge(now - s.lastTime)}"
        val netText = when {
            s.networkType.equals("NR", true) || s.networkType.contains("5G", true) -> "5G"
            s.networkType.equals("LTE", true) || s.networkType.contains("4G", true) -> "4G"
            s.networkType.isBlank() -> "—"
            else -> s.networkType
        }
        val statLevel = when {
            online -> "${s.signalLevel}/4"
            !running -> "—"
            else -> "0/4"
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(isDark),
                    material = GlassMaterials.puredThinGlass(isDark),
                    stroke = GlassEdgeStrokes.forTheme(isDark),
                    shading = false
                )
                .clip(shape)
                .clickable { selectedTab = 1 }
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandGlyph(modifier = Modifier.size(42.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(level.color(), CircleShape)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = line1,
                                style = MiuixTheme.textStyles.headline2,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = line2,
                            style = MiuixTheme.textStyles.body2,
                            color = secondary,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 16.dp),
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = line3,
                            style = MiuixTheme.textStyles.footnote1,
                            color = secondary.copy(alpha = 0.82f),
                            maxLines = 1,
                            modifier = Modifier.padding(start = 16.dp),
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    HeroStat("信号格", statLevel, onSurface, secondary, Modifier.weight(1f))
                    HeroStat("网络制式", netText, onSurface, secondary, Modifier.weight(1f))
                    HeroStat("轮询间隔", "${s.intervalMs / 1000}s", onSurface, secondary, Modifier.weight(1f))
                }
            }
        }
    }

    @Composable
    private fun HeroStat(
        label: String,
        value: String,
        valueColor: Color,
        labelColor: Color,
        modifier: Modifier = Modifier
    ) {
        Column(modifier = modifier) {
            Text(
                text = value,
                style = MiuixTheme.textStyles.title1,
                color = valueColor,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                color = labelColor,
                maxLines = 1
            )
        }
    }

    // ------------------------------------------------------------- tabs

    private fun LazyListScope.mappingTab(backdrop: LayerBackdrop) {
        if (warnCardVisible) {
            item(key = "warn_banner") { WarningCard(backdrop) }
        }

        item(key = "title_card2") { SectionHeader("卡2 显示") }
        item(key = "card_card2") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingSwitchRow(
                        title = "启用卡2 伪装",
                        summary = "关闭后状态栏恢复为只有真实 SIM 卡",
                        checked = snap.enabled,
                        onCheckedChange = { setEnabled(it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        BlockTitle(
                            title = "运营商预设",
                            summary = "随身 WiFi 换卡时，桥接会根据接口自动切换；也可手动指定"
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OptionChip(
                                text = "跟随设备",
                                selected = snap.carrierAuto,
                                modifier = Modifier.weight(1f),
                                onClick = { selectCarrierAuto() }
                            )
                            CarrierChip(
                                "中国移动",
                                FakeConfig.CARRIER_CMCC,
                                selected = !snap.carrierAuto && snap.carrierKey == FakeConfig.CARRIER_CMCC,
                                modifier = Modifier.weight(1f)
                            )
                            CarrierChip(
                                "中国联通",
                                FakeConfig.CARRIER_CUCC,
                                selected = !snap.carrierAuto && snap.carrierKey == FakeConfig.CARRIER_CUCC,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CarrierChip(
                                "中国电信",
                                FakeConfig.CARRIER_CTCC,
                                selected = !snap.carrierAuto && snap.carrierKey == FakeConfig.CARRIER_CTCC,
                                modifier = Modifier.weight(1f)
                            )
                            CarrierChip(
                                "中国广电",
                                FakeConfig.CARRIER_CBN,
                                selected = !snap.carrierAuto && snap.carrierKey == FakeConfig.CARRIER_CBN,
                                modifier = Modifier.weight(1f)
                            )
                            OptionChip(
                                text = "自定义",
                                selected = showCustom || (!snap.carrierAuto && snap.carrierKey == FakeConfig.CARRIER_CUSTOM),
                                modifier = Modifier.weight(1f),
                                onClick = { selectCarrier(FakeConfig.CARRIER_CUSTOM) }
                            )
                        }
                        if (showCustom) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                InputBox(
                                    value = customName,
                                    onValueChange = { customName = it },
                                    placeholder = "运营商名称，如 Vodafone",
                                    modifier = Modifier.weight(1.4f)
                                )
                                InputBox(
                                    value = customShort,
                                    onValueChange = { customShort = it },
                                    placeholder = "简称，如 VF",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                InputBox(
                                    value = customMcc,
                                    onValueChange = { customMcc = it },
                                    placeholder = "MCC，如 460",
                                    modifier = Modifier.weight(1f),
                                    keyboardType = KeyboardType.Number
                                )
                                InputBox(
                                    value = customMnc,
                                    onValueChange = { customMnc = it },
                                    placeholder = "MNC，如 00",
                                    modifier = Modifier.weight(1f),
                                    keyboardType = KeyboardType.Number
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            GlassActionButton(
                                text = "应用自定义运营商",
                                backdrop = backdrop,
                                accent = MiuixTheme.colorScheme.primary,
                                enabled = customName.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { applyCustomCarrier() }
                            )
                        }
                    }
                }
            }
        }

        item(key = "title_conn") { SectionHeader("随身 WiFi 连接") }
        item(key = "card_conn") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingSwitchRow(
                        title = "跟随 WiFi / 设备状态",
                        summary = "开启后未连 WiFi 或设备不可达时卡2断连；关闭后保持上次状态",
                        checked = snap.followWifi,
                        onCheckedChange = { setFollowWifi(it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingSwitchRow(
                        title = "断连时隐藏卡2（像未插卡）",
                        summary = "卡2进入无服务时直接隐藏第二组信号，不显示无服务",
                        checked = snap.hideOfflinePref,
                        onCheckedChange = { setHideWhenOffline(it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        BlockTitle(
                            title = "设备类型 / 接口协议",
                            summary = "默认自动识别；识别不到时可手动指定（华为设备需免登录固件才可直读）"
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProtoChip("自动识别", MifiClient.PROTO_AUTO, Modifier.weight(1f))
                            ProtoChip("中兴 goform", MifiClient.PROTO_ZTE, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProtoChip("华为 HiLink", MifiClient.PROTO_HUAWEI, Modifier.weight(1f))
                            ProtoChip("通用接口", MifiClient.PROTO_GENERIC, Modifier.weight(1f))
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        BlockTitle(title = "轮询间隔", summary = null)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OptionChip("1 秒", snap.intervalMs == 1000L, Modifier.weight(1f)) { setInterval(1000L) }
                            OptionChip("2 秒", snap.intervalMs == 2000L, Modifier.weight(1f)) { setInterval(2000L) }
                            OptionChip("5 秒", snap.intervalMs == 5000L, Modifier.weight(1f)) { setInterval(5000L) }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        BlockTitle(
                            title = "设备地址 / 接口 URL",
                            summary = "手机先连上随身 WiFi 的热点。留空自动探测当前网关与常见管理地址（192.168.0.1 / 192.168.8.1 / 192.168.1.1 等）；也可填 IP 或完整 URL"
                        )
                        Spacer(Modifier.height(10.dp))
                        InputBox(
                            value = urlText,
                            onValueChange = { urlText = it },
                            placeholder = "留空自动识别，或填 192.168.8.1 / http://…",
                            keyboardType = KeyboardType.Uri
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PillAction(text = "填入当前网关", onClick = { fillGateway() })
                            Spacer(Modifier.width(8.dp))
                            PillAction(
                                text = if (detecting) "检测中…" else "检测设备",
                                onClick = { startDetect() },
                                enabled = !detecting
                            )
                            Spacer(Modifier.width(8.dp))
                            PillAction(text = "保存地址", onClick = { saveUrl() })
                        }
                        if (detectText.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = detectText,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                    SettingSwitchRow(
                        title = "开机自启桥接",
                        summary = "开机后自动恢复卡2 信号同步",
                        checked = snap.autoStart,
                        onCheckedChange = { setAutoStart(it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openBatterySettings() }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "后台保活",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "将本应用加入电池优化白名单，防止桥接被系统清理",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip("去设置")
                    }
                }
            }
        }

        item(key = "bridge_action") {
            BridgeActionButton(backdrop)
        }
    }

    private fun LazyListScope.statusTab(backdrop: LayerBackdrop) {
        item(key = "title_status") {
            SectionHeaderWithAction("运行状态", "刷新") {
                refreshNow()
                toast("已刷新")
            }
        }
        item(key = "card_status") {
            GlassCardBox(backdrop) {
                val s = snap
                val now = nowTick
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Text(
                        text = "桥接服务",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (s.running) "运行中" else "未运行",
                        style = MiuixTheme.textStyles.body2,
                        color = if (s.running) StatusLevel.OK.color() else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "当前结果",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = s.lastStatus,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(12.dp))
                    StatusInfoRow(
                        label = "WiFi",
                        value = if (s.wifiConnected) "已连接" + (s.gateway?.let { "，网关 $it" } ?: "") else "未连接"
                    )
                    Spacer(Modifier.height(10.dp))
                    StatusInfoRow(
                        label = "最近轮询",
                        value = if (s.lastTime <= 0L) "尚未轮询" else friendlyAge(now - s.lastTime)
                    )
                    Spacer(Modifier.height(10.dp))
                    StatusInfoRow(label = "当前运营商", value = "${s.carrierName} (${s.mcc}${String.format("%02d", s.mnc)})")
                }
            }
        }
        item(key = "title_raw") { SectionHeader("调试信息") }
        item(key = "card_raw") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Text(
                        text = "接口最近返回",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = snap.lastRaw.ifEmpty { "暂无原始返回" },
                            style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "配置文件：" + outFile.absolutePath,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }

    private fun LazyListScope.aboutTab(backdrop: LayerBackdrop) {
        item(key = "title_ui") { SectionHeader("界面设置") }
        item(key = "card_ui") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsNavRow(
                        title = "外观模式",
                        summary = null,
                        value = themeLabel(themeMode),
                        onClick = { settingsSubPage = SettingsSubPage.THEME }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "APP背景",
                        summary = null,
                        value = bgModeLabel(bgMode),
                        onClick = { settingsSubPage = SettingsSubPage.BACKGROUND }
                    )
                }
            }
        }

        item(key = "title_about") { SectionHeader("关于") }
        item(key = "card_about") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openUrl(UpdateChecker.RELEASES_URL) }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GitHub仓库",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "github.com/" + UpdateChecker.REPO,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip("打开")
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openUrl(COOLAPK_PROFILE_URL) }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "酷安主页",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "酷安@倾城渐无色",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip("打开")
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dialog = DialogState.Disclaimer(false) }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "兼容性提示",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "仅在中兴 U30 Pro（原厂固件）上完成实机测试，其它机型与设备请自测",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip("查看")
                    }
                }
            }
        }

        item(key = "title_update") { SectionHeader("检查更新") }
        item(key = "card_update") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    val checking = updateUi is UpdateUi.Checking
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !checking) { checkUpdate() }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "当前版本 v$versionName",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        SelectorChip(if (checking) "检查中…" else "检查更新")
                    }
                    when (val u = updateUi) {
                        is UpdateUi.Found -> UpdateMessage(u.text, chipAccent())
                        is UpdateUi.Latest -> UpdateMessage(u.text, StatusLevel.OK.color())
                        is UpdateUi.Error -> UpdateMessage(u.text, StatusLevel.WARN.color())
                        else -> Unit
                    }
                }
            }
        }

        item(key = "footer_about") {
            Text(
                text = "仅修改系统显示与 API 返回值，不提供真实通话、短信或蜂窝数据",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.48f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, start = 8.dp, end = 8.dp)
            )
        }
    }

    // ------------------------------------------------------------- cards & rows

    @Composable
    private fun chipAccent(): Color = if (isDarkTheme()) Color(0xFF7EA9FF) else Color(0xFF3482FF)

    @Composable
    private fun SectionHeader(text: String) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
            modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 1.dp)
        )
    }

    @Composable
    private fun SectionHeaderWithAction(
        text: String,
        actionText: String,
        actionEnabled: Boolean = true,
        onAction: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                modifier = Modifier.weight(1f)
            )
            PillAction(text = actionText, onClick = onAction, enabled = actionEnabled)
        }
    }

    @Composable
    private fun PillAction(text: String, onClick: () -> Unit, enabled: Boolean = true) {
        val accent = chipAccent()
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = if (enabled) 0.12f else 0.06f))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                color = accent.copy(alpha = if (enabled) 1f else 0.45f),
                maxLines = 1
            )
        }
    }

    @Composable
    private fun SelectorChip(text: String) {
        val accent = chipAccent()
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.12f))
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                color = accent,
                maxLines = 1
            )
        }
    }

    /** 柔光玻璃卡片：每张卡片都是一块采样页面背景的玻璃材质 */
    @Composable
    private fun GlassCardBox(backdrop: LayerBackdrop, content: @Composable ColumnScope.() -> Unit) {
        val isDark = isDarkTheme()
        val shape = remember { GlassShape(24.dp, smoothing = 0f) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(isDark),
                    material = GlassMaterials.puredThinGlass(isDark),
                    stroke = GlassEdgeStrokes.forTheme(isDark),
                    shading = false
                )
                .clip(shape),
            content = content
        )
    }

    @Composable
    private fun GlassActionButton(
        text: String,
        backdrop: LayerBackdrop,
        modifier: Modifier = Modifier,
        accent: Color? = null,
        enabled: Boolean = true,
        heightDp: Int = 48,
        onClick: () -> Unit
    ) {
        val isDark = isDarkTheme()
        val onSurface = MiuixTheme.colorScheme.onSurface
        val shape = remember { GlassShape(24.dp, smoothing = 0f) }
        val base = modifier.height(heightDp.dp)
        val surface = if (accent == null) {
            base
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(isDark),
                    material = GlassMaterials.puredThinGlass(isDark),
                    stroke = GlassEdgeStrokes.forTheme(isDark),
                    shading = false
                )
                .clip(shape)
                .clickable(enabled = enabled) { onClick() }
        } else {
            base
                .clip(shape)
                .background(accent.copy(alpha = if (enabled) 1f else 0.5f))
                .clickable(enabled = enabled) { onClick() }
        }
        Box(
            modifier = surface,
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.SemiBold),
                color = if (accent != null) {
                    Color.White.copy(alpha = if (enabled) 0.98f else 0.7f)
                } else {
                    onSurface.copy(alpha = if (enabled) 0.9f else 0.4f)
                }
            )
        }
    }

    @Composable
    private fun BridgeActionButton(backdrop: LayerBackdrop) {
        val running = snap.running
        val accent = if (running) null else MiuixTheme.colorScheme.primary
        GlassActionButton(
            text = if (running) "停止桥接" else "开始桥接",
            backdrop = backdrop,
            accent = accent,
            heightDp = 52,
            modifier = Modifier.fillMaxWidth(),
            onClick = { toggleBridge() }
        )
    }

    @Composable
    private fun BlockTitle(title: String, summary: String?) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.headline2,
            color = MiuixTheme.colorScheme.onSurface
        )
        if (!summary.isNullOrEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = summary,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
        }
    }

    @Composable
    private fun SettingSwitchRow(
        title: String,
        summary: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        enabled: Boolean = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp)
                .alpha(if (enabled) 1f else 0.45f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }

    private data class SubOption(
        val title: String,
        val summary: String?,
        val selected: Boolean,
        val onClick: () -> Unit
    )

    @Composable
    private fun SettingsNavRow(
        title: String,
        summary: String?,
        value: String?,
        onClick: () -> Unit,
        enabled: Boolean = true
    ) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.45f)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline2,
                    color = onSurface
                )
                if (!summary.isNullOrEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = summary,
                        style = MiuixTheme.textStyles.body2,
                        color = onSurface.copy(alpha = 0.62f)
                    )
                }
            }
            if (!value.isNullOrEmpty()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = value,
                    style = MiuixTheme.textStyles.body2,
                    color = onSurface.copy(alpha = 0.62f),
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(4.dp))
            ChevronRightGlyph(color = onSurface.copy(alpha = 0.36f))
        }
    }

    @Composable
    private fun SettingsSubPageContent(subPage: SettingsSubPage, backdrop: LayerBackdrop) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        val accent = chipAccent()
        val options: List<SubOption> = when (subPage) {
            SettingsSubPage.THEME -> THEME_VALUES.mapIndexed { index, value ->
                SubOption(
                    title = THEME_NAMES[index],
                    summary = if (index == 0) "跟随系统深浅色设置" else null,
                    selected = themeMode == value,
                    onClick = {
                        themeMode = value
                        sp.edit().putString(KEY_THEME, value).apply()
                        toast("外观模式：${THEME_NAMES[index]}")
                    }
                )
            }
            SettingsSubPage.BACKGROUND -> listOf(
                SubOption(
                    title = "默认",
                    summary = "使用默认渐变光晕背景",
                    selected = bgMode == BG_DEFAULT,
                    onClick = {
                        bgMode = BG_DEFAULT
                        sp.edit().putString(KEY_BG_MODE, BG_DEFAULT).apply()
                        toast("已切换背景：默认")
                    }
                ),
                SubOption(
                    title = "纯白 / 纯黑",
                    summary = "浅色模式为纯白，深色模式为纯黑",
                    selected = bgMode == BG_SOLID,
                    onClick = {
                        bgMode = BG_SOLID
                        sp.edit().putString(KEY_BG_MODE, BG_SOLID).apply()
                        toast("已切换背景：纯白 / 纯黑")
                    }
                ),
                SubOption(
                    title = "自定义图片",
                    summary = if (bgMode == BG_IMAGE) "当前使用自定义图片，点击可更换" else "从相册选择一张图片作为APP背景",
                    selected = bgMode == BG_IMAGE,
                    onClick = { bgImageLauncher.launch("image/*") }
                )
            )
        }
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                options.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = option.onClick)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                style = MiuixTheme.textStyles.headline2,
                                color = onSurface
                            )
                            if (!option.summary.isNullOrEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = option.summary,
                                    style = MiuixTheme.textStyles.body2,
                                    color = onSurface.copy(alpha = 0.62f)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        if (option.selected) {
                            CheckGlyph(color = accent)
                        } else {
                            Spacer(Modifier.size(20.dp))
                        }
                    }
                    if (index != options.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun StatusInfoRow(label: String, value: String) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.width(84.dp)
            )
            Text(
                text = value,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                modifier = Modifier.weight(1f)
            )
        }
    }

    @Composable
    private fun UpdateMessage(text: String, color: Color) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = color,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp)
        )
    }

    @Composable
    private fun OptionChip(
        text: String,
        selected: Boolean,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
    ) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        val selectedBg = if (isDarkTheme()) Color(0xFF3E7BFA) else Color(0xFF3482FF)
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) selectedBg else onSurface.copy(alpha = 0.06f))
                .clickable { onClick() }
                .padding(horizontal = 2.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) Color.White else onSurface.copy(alpha = 0.82f),
                maxLines = 1,
                softWrap = false
            )
        }
    }

    @Composable
    private fun CarrierChip(
        text: String,
        key: String,
        selected: Boolean,
        modifier: Modifier = Modifier
    ) {
        OptionChip(
            text = text,
            selected = selected,
            modifier = modifier,
            onClick = { selectCarrier(key) }
        )
    }

    @Composable
    private fun ProtoChip(text: String, key: String, modifier: Modifier = Modifier) {
        OptionChip(
            text = text,
            selected = snap.protocol == key,
            modifier = modifier,
            onClick = { setProtocol(key) }
        )
    }

    @Composable
    private fun InputBox(
        value: String,
        onValueChange: (String) -> Unit,
        placeholder: String,
        modifier: Modifier = Modifier,
        keyboardType: KeyboardType = KeyboardType.Text
    ) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(onSurface.copy(alpha = 0.06f))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = MiuixTheme.textStyles.body1.copy(color = onSurface),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { innerTextField ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MiuixTheme.textStyles.body1,
                                color = onSurface.copy(alpha = 0.4f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            )
        }
    }

    @Composable
    private fun WarningCard(backdrop: LayerBackdrop) {
        val dark = isDarkTheme()
        val orange = if (dark) Color(0xFFFFC44D) else Color(0xFFFF9F0A)
        val onSurface = MiuixTheme.colorScheme.onSurface
        val shape = remember { GlassShape(24.dp, smoothing = 0f) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(dark),
                    material = GlassMaterials.puredThinGlass(dark),
                    stroke = GlassEdgeStrokes.forTheme(dark),
                    shading = false
                )
                .clip(shape)
                .clickable { dialog = DialogState.Disclaimer(false) }
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(orange.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                WarningGlyph(color = orange, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "兼容性提示",
                    style = MiuixTheme.textStyles.headline2,
                    color = onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "仅在中兴 U30 Pro（原厂固件）上完成实机测试，其它随身 WiFi 设备与其它机型/系统版本请自行测试",
                    style = MiuixTheme.textStyles.body2,
                    color = onSurface.copy(alpha = 0.62f)
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable {
                        warnCardVisible = false
                        sp.edit().putString(KEY_WARN_CARD_HIDDEN_VERSION, versionName).apply()
                        toast("已隐藏提示，可在「关于」页再次查看")
                    },
                contentAlignment = Alignment.Center
            ) {
                CloseGlyph(color = onSurface.copy(alpha = 0.58f), modifier = Modifier.size(18.dp))
            }
        }
    }

    @Composable
    private fun CloseGlyph(color: Color, modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val stroke = 1.9.dp.toPx()
            drawLine(
                color = color,
                start = Offset(size.width * 0.18f, size.height * 0.18f),
                end = Offset(size.width * 0.82f, size.height * 0.82f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.82f, size.height * 0.18f),
                end = Offset(size.width * 0.18f, size.height * 0.82f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }

    // ------------------------------------------------------------- glyphs

    @Composable
    private fun WarningGlyph(color: Color, modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val path = Path().apply {
                moveTo(size.width * 0.5f, size.height * 0.12f)
                lineTo(size.width * 0.94f, size.height * 0.86f)
                lineTo(size.width * 0.06f, size.height * 0.86f)
                close()
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.38f),
                end = Offset(size.width * 0.5f, size.height * 0.6f),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(color = color, radius = 1.1.dp.toPx(), center = Offset(size.width * 0.5f, size.height * 0.73f))
        }
    }

    @Composable
    private fun ChevronRightGlyph(color: Color) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.34f, size.height * 0.22f)
                lineTo(size.width * 0.66f, size.height * 0.5f)
                lineTo(size.width * 0.34f, size.height * 0.78f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    @Composable
    private fun ChevronLeftGlyph(color: Color) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.64f, size.height * 0.2f)
                lineTo(size.width * 0.32f, size.height * 0.5f)
                lineTo(size.width * 0.64f, size.height * 0.8f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    @Composable
    private fun CheckGlyph(color: Color) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.16f, size.height * 0.52f)
                lineTo(size.width * 0.42f, size.height * 0.76f)
                lineTo(size.width * 0.84f, size.height * 0.26f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    // ------------------------------------------------------------- dialogs

    @Composable
    private fun AppDialogHost(backdrop: LayerBackdrop) {
        when (val current = dialog) {
            null -> Unit
            is DialogState.Disclaimer -> GlassDialog(
                title = "兼容性提示",
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                val configuration = LocalConfiguration.current
                val maxBodyHeight = if (configuration.screenHeightDp < 480) 96.dp else 260.dp
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxBodyHeight)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "本模块目前仅在中兴 U30 Pro（原厂固件）+ 澎湃 OS 4 上完成实机测试。\n\n" +
                                "其它随身 WiFi 设备（华为、TP-Link、刷了 OpenWrt 的设备等）与其它机型、系统版本均为理论兼容，未经验证，请自行测试；" +
                                "遇到不工作的情况可查看「运行状态」与 GitHub 说明。\n\n" +
                                "本模块只修改状态栏显示与系统 API，不提供真实通话、短信或蜂窝数据。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { dialog = null },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary()
                    ) {
                        Text("我知道了")
                    }
                    if (current.withSkip) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            text = "不再提示",
                            onClick = {
                                sp.edit().putString(KEY_DISCLAIMER_SKIP_VERSION, versionName).apply()
                                warnCardVisible = false
                                dialog = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            is DialogState.Update -> GlassDialog(
                title = "发现新版本 ${current.version}",
                show = true,
                backdrop = backdrop,
                onDismissRequest = { if (!updateDownloading) dialog = null }
            ) {
                val accent = chipAccent()
                val onSurface = MiuixTheme.colorScheme.onSurface
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "当前版本：$versionName\n最新版本：${current.version}\n\n" +
                                if (current.apkUrl.isNullOrEmpty()) {
                                    "未获取到安装包下载地址，是否前往 Release 页面手动下载？"
                                } else {
                                    "是否下载并安装更新？"
                                },
                            style = MiuixTheme.textStyles.body2,
                            color = onSurface.copy(alpha = 0.72f)
                        )
                    }
                    if (updateDownloading) {
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(onSurface.copy(alpha = 0.12f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(updateProgress.coerceIn(0.02f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(accent)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "正在下载安装包… ${(updateProgress * 100).toInt().coerceIn(0, 100)}%",
                            style = MiuixTheme.textStyles.footnote1,
                            color = onSurface.copy(alpha = 0.55f)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { startUpdateDownload(current) },
                        enabled = !updateDownloading,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary()
                    ) {
                        Text(
                            when {
                                updateDownloading -> "正在下载…"
                                current.apkUrl.isNullOrEmpty() -> "前往下载页面"
                                else -> "下载并安装"
                            }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        text = "稍后",
                        onClick = { if (!updateDownloading) dialog = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    companion object {
        private const val KEY_DISCLAIMER_SKIP_VERSION = "disclaimer_skip_version"
        private const val KEY_WARN_CARD_HIDDEN_VERSION = "warn_card_hidden_version"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_BG_MODE = "bg_mode"
        private const val BG_DEFAULT = "default"
        private const val BG_SOLID = "solid"
        private const val BG_IMAGE = "image"
        private const val BG_IMAGE_FILE = "bg_custom.jpg"
        private const val COOLAPK_PROFILE_URL = "https://www.coolapk.com/u/3005970"
        private const val THEME_SYSTEM = "system"
        private const val THEME_LIGHT = "light"
        private const val THEME_DARK = "dark"
        private val THEME_VALUES = arrayOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)
        private val THEME_NAMES = arrayOf("跟随系统", "浅色模式", "深色模式")
        private val DOCK_TABS = listOf("映射", "状态", "关于")
    }
}
