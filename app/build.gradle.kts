import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 个人签名配置：keystore.properties 不提交到仓库（见 .gitignore），
// 没有该文件时 release 构建退回 debug 签名，方便别人自行编译测试。
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.qinwuse.fakesim2"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        // LSPosed 官方仓库要求 applicationId 为 io.github.<GitHub用户名>.* 前缀
        applicationId = "io.github.qinwuse.fakesim2"
        // Miuix 玻璃组件（miuix-blur）要求 minSdk 33
        minSdk = 33
        targetSdk = 35
        versionCode = 12
        versionName = "0.5.3"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        create("release") {
            if (keystorePropsFile.isFile) {
                val path = keystoreProps.getProperty("storeFile")
                if (!path.isNullOrBlank()) {
                    storeFile = rootProject.file(path)
                }
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystorePropsFile.isFile) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    lint {
        // release 构建不因 lint 阻断（模块里有大量反射调用，lint 误报较多）
        checkReleaseBuilds = false
        abortOnError = false
        warningsAsErrors = false
    }
}

dependencies {
    // LSPosed 兼容经典 Xposed API；compileOnly，运行时由 LSPosed 提供
    compileOnly(files("libs/api-82.jar"))

    // HyperOS / 澎湃 OS 风格界面组件，与 MiLinkBridge 使用同一套 Miuix + Glass 版本
    val miuixVersion = "0.9.5-rc06"
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-material-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-squircle-android:$miuixVersion")
}
