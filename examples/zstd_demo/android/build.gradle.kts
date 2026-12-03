plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "cn.enaium.zstd.example.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "cn.enaium.zstd.example.android"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":examples:zstd_demo"))
}
