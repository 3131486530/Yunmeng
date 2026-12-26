plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.androidx.baselineprofile)
}

/**
 * Baseline Profile 生成器模块。
 *
 * 它不参与打包，只在真机上跑一遍关键路径，把热点方法记录下来交给 :app 随包发布。
 * 生成产物落在 app/src/release/generated/baselineProfiles，由 CI 与出包自动带上，
 * 所以这里生成一次、后面所有包都受益。
 */
android {
    namespace = "com.Yunmeng.love.baselineprofile"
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
        // 必须与 :app 的 nonMinifiedRelease 同名对齐：变体名一致，插件才会把被测包也切成
        // 不混淆的那一份。采集到的是未混淆的类名，R8 会在打包时按 mapping 重新映射。
        create("nonMinifiedRelease") {
            // 采集时必须不可调试：可调试包会被 benchmark 框架判定为不合法、profile 也无法生效。
            // 同时关闭混淆，采集到的是未混淆签名，R8 打包时再按 mapping 重写。
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.test.rules)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}