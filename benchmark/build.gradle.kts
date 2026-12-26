plugins {
    alias(libs.plugins.android.test)
}

/**
 * macrobenchmark 模块：只放压测代码，不带任何业务代码。
 *
 * 它通过 targetProjectPath 直接测同工程的 :app，并且用 self-instrumenting 让测试 APK
 * 自己携带 instrumentation 指令，不需要额外的宿主 runner。
 */
android {
    namespace = "com.Yunmeng.love.benchmark"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 28
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    buildTypes {
        // 与 app 的同名变体对齐：压测跑的是开满 R8 的包，debug 包的帧数据没有参考价值
        create("benchmark") {
            isDebuggable = false
            matchingFallbacks += listOf("release")
            // 自定义 buildType 不会自动带签名，self-instrumenting 的测试 APK 需自行签名才能安装
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(libs.junit)
    implementation(libs.androidx.junit)
    implementation(libs.androidx.test.rules)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}