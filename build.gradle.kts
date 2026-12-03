plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.maven.publish) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kmp.library) apply false
}

// ==================== Project coordinates ====================
allprojects {
    group = "cn.enaium.zstd"
    // <this library's version>-fixed.<pinned zstd release>: the wrapper is
    // versioned on its own, and the suffix records the exact upstream release
    // it wraps.
    version = "1.0.2-fixed.1.6.0"
}
