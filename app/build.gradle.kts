plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    // 作为 baseline profile 的消费方：生成产物随包发布，装完包就能受益
    alias(libs.plugins.androidx.baselineprofile)
}

val releaseKeystore = file("release-upload.p12")
val hasReleaseKeystore = releaseKeystore.exists()

android {
    namespace = "com.Yunmeng.love"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.Yunmeng.love"
        minSdk = 28
        targetSdk = 37
        versionCode = 947
        versionName = "5.5.67"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseKeystore
                storeType = "pkcs12"
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ""
            isMinifyEnabled = false
            // 压测直达入口：debug 包允许用 intent extra 直接落到指定页面
            buildConfigField("boolean", "BENCHMARK_ENTRY", "true")
        }
        release {
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            // 用户手上的正式包不带压测入口，避免被外部拉起任意页面
            buildConfigField("boolean", "BENCHMARK_ENTRY", "false")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }

        /**
         * macrobenchmark 的被测变体：与 release 同等的 R8 与资源压缩，只把签名换成 debug 便于安装。
         * 不加这个变体，benchmark 测出来的就不是用户手上那个包。
         */
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }

        /**
         * Baseline Profile 采集专用变体：R8 与资源压缩全关。
         *
         * 采集 profile 时被测包不能混淆：profile 里记的是方法签名，包一混淆签名就对不上，
         * 采出来的规则会被静默丢弃，等于白采一场。出包时 R8 会按 mapping 把这份未混淆的
         * profile 重写成混淆后的名字，所以这里关掉 minify 不影响最终 release 包受益。
         */
        create("nonMinifiedRelease") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isShrinkResources = false
            isMinifyEnabled = false
            isDebuggable = false
            // 采集 profile 时靠这个开关用 am start 直达写作台/阅读器，绕开点击链路
            buildConfigField("boolean", "BENCHMARK_ENTRY", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "DebugProbesKt.bin",
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

/**
 * Compose 编译期诊断。
 *
 * reports 里逐个列出可组合函数的稳定性判定（stable / unstable / unknown），
 * metrics 里给出可跳过与可重启的数量。产物落在 build 目录不进仓库，只在 CI 里读，
 * 用来定位“这一屏为什么会重组”，而不是靠肉眼猜哪里没加 @Immutable。
 */
composeCompiler {
    reportsDestination.set(layout.buildDirectory.dir("compose_compiler"))
    metricsDestination.set(layout.buildDirectory.dir("compose_compiler"))
}

dependencies {
    // 生成器模块产出的 profile 会自动合进 release 与 benchmark 变体
    baselineProfile(project(":baselineprofile"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    // 让随包发布的 baseline profile 在 Android 12 以下也能落盘生效
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.gif)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}