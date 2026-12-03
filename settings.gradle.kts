pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenLocal()
        mavenCentral()
    }
}

rootProject.name = "zstd-kmp"

include(":zstd-kmp")

// Per-OS/arch JNI artifacts that bundle the prebuilt libzstd_jni shared
// library as a classpath resource. NativeLoader extracts the matching one at
// runtime.
listOf(
    "linux-x86_64",
    "linux-aarch64",
    "darwin-aarch64",
    "darwin-x86_64",
    "windows-x86_64",
).forEach { classifier ->
    val name = ":jni-jvm-$classifier"
    include(name)
    project(name).projectDir = file("jni/jvm/$classifier")
}

// Android library packaging the per-ABI libzstd_jni.so.
include(":android-jvm")
project(":android-jvm").projectDir = file("jni/android-jvm")

include(":examples:zstd_demo")
include(":examples:zstd_demo:android")
include(":examples:zstd_demo:browser")
include(":examples:zstd_demo:js")
