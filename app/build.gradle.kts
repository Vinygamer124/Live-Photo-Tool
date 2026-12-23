plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.livephototools"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.livephototools"
        minSdk = 29
        targetSdk = 34
        versionCode = 4
        versionName = "3.1"
    }
    // Chữ ký CỐ ĐỊNH: debug và release đều ký bằng cùng một keystore nằm trong repo,
    // nên mọi bản build (kể cả từ GitHub Actions) đều cài đè lên nhau được.
    signingConfigs {
        create("fixed") {
            storeFile = file("livephototools.jks")
            storePassword = "livephototools"
            keyAlias = "livephototools"
            keyPassword = "livephototools"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("fixed") }
        getByName("release") {
            // R8: bỏ mã và tài nguyên không dùng tới, giảm mạnh dung lượng APK.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("fixed")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-opt-in=androidx.media3.common.util.UnstableApi"
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.media3:media3-common:1.4.1")
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")
}
