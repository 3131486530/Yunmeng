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
        // 采集 profile 要求被测包可调试或可 profile，这里用 debug 签名但不开 minify，
        // 采集到的是未混淆的类名，R8 会在打包时按 mapping 重新映射。
        create("benchmark") {
            isDebuggable = true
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