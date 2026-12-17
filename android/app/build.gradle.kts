plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Keep the regular release identity by default. For installations without the
// original signing key, -PsideBySide=true installs a separate trial copy.
val sideBySide = providers.gradleProperty("sideBySide").orNull == "true"

android {
    namespace = "tw.xiaoliangkou.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "tw.xiaoliangkou.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 33
        versionName = "0.7.0"
    }

    buildTypes {
        release {
            if (sideBySide) applicationIdSuffix = ".studio"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 自己安裝用：沿用 debug 簽章，正式上架前換成自己的 keystore
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    if (sideBySide) sourceSets.getByName("release").res.srcDir("src/sideBySide/res")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // 七百多個測試（很多會畫整頁的截圖）在同一個 JVM 跑：預設的 512 MB 不夠
            all { it.maxHeapSize = "2g" }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.play.services.location)
    // 「從 SIM 卡帶入」電話號碼（Google 的 Phone Number Hint，不用電話權限）
    implementation(libs.play.services.auth)
    implementation(libs.osmdroid)
    // GIPHY 貼圖：會動的 GIF、WebP（只放記憶體快取，不存檔）
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.coil.test)
}
