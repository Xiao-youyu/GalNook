import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// 固定签名：keystore.properties 存在时用它，保证每版都能覆盖安装。
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// supabase-kt 3.9.0 传递依赖 lifecycle 2.11.0 要求 compileSdk 37；钉回工程现用 2.9.4
configurations.all {
    resolutionStrategy {
        force("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
        force("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
        force("androidx.lifecycle:lifecycle-viewmodel:2.9.4")
        force("androidx.lifecycle:lifecycle-runtime:2.9.4")
        force("androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4")
        force("com.squareup.okhttp3:okhttp:4.12.0")
    }
}

android {
    namespace = "com.galnook"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.galnook"
        minSdk = 28
        targetSdk = 36
        versionCode = 119
        versionName = "1.1.50"

        // Supabase 云服务配置：local.properties 注入（publishable key 本就是公开值）。
        val localProps = Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        buildConfigField("String", "SUPABASE_URL", "\"${localProps.getProperty("galnook.supabase.url", "")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${localProps.getProperty("galnook.supabase.key", "")}\"")
        buildConfigField("String", "GALNOOK_WORKER_URL", "\"${localProps.getProperty("galnook.worker.url", "")}\"")
        // 元数据源端点：开源版不内置，构建期经 local.properties 注入（留空则对应源停用）
        buildConfigField("String", "VNDB_URL", "\"${localProps.getProperty("galnook.vndb.url", "")}\"")
        buildConfigField("String", "CNGAL_URL", "\"${localProps.getProperty("galnook.cngal.url", "")}\"")
        buildConfigField("String", "YMGAL_URL", "\"${localProps.getProperty("galnook.ymgal.url", "")}\"")
    }

    lint {
        // 沙箱内存跑不动 lintVital（Gradle 守护进程被杀），跳过 release lint 分析
        checkReleaseBuilds = false
        abortOnError = false
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // R8 打开：material-icons-extended 体积太大，必须压缩；用 debug 证书签名保证可直接安装。
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (keystoreProps.getProperty("storeFile") != null) {
                signingConfigs.create("release") {
                    storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                    storePassword = keystoreProps.getProperty("storePassword")
                    keyAlias = keystoreProps.getProperty("keyAlias")
                    keyPassword = keystoreProps.getProperty("keyPassword")
                }
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.11.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    // Supabase 账号体系（BOM 统一版本）：auth-kt 负责登录注册，ktor-client-okhttp 是它的网络引擎。
    val supabaseBom = platform("io.github.jan-tennert.supabase:bom:3.9.0")
    implementation(supabaseBom)
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")
    // Supabase 走 ktor okhttp 引擎（per-client 代理支持）；排除 okhttp-android 并钉 4.12，
    // okhttp 5.5 的 AAR 元数据要求 compileSdk 37
    implementation("io.ktor:ktor-client-okhttp:3.6.0") {
        exclude(group = "com.squareup.okhttp3", module = "okhttp-android")
    }
    // 会话持久化：EncryptedSharedPreferences 加密存登录态
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("io.coil-kt.coil3:coil-compose:3.2.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.2.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
