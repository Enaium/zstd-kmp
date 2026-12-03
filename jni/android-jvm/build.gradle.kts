/*
 * Android library packaging the per-ABI libzstd_jni shared library (zstd +
 * JNI bridge, built with the NDK). The zstd-kmp Android target depends on it,
 * so consumers get the native library in their APK/AAB automatically.
 */
import org.gradle.internal.os.OperatingSystem

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.maven.publish)
}

group = rootProject.group
version = rootProject.version

fun localSdkDir(): String? {
    val f = rootProject.file("local.properties")
    if (!f.isFile) return null
    return f.readLines()
        .firstOrNull { it.trimStart().startsWith("sdk.dir=") }
        ?.substringAfter('=')
        ?.trim()
}

fun androidNdkPath(): String? {
    val home = System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
        ?: localSdkDir()
        ?: System.getProperty("user.home") + "/Android/Sdk"
    val ndkDir = File(home, "ndk")
    if (!ndkDir.isDirectory) return null
    return ndkDir.listFiles()
        ?.filter { it.isDirectory && it.name.matches(Regex("\\d+\\.\\d+\\.\\d+.*")) }
        ?.sortedBy { it.name }
        ?.lastOrNull()
        ?.absolutePath
}

fun resolveCmakeExecutable(): String {
    val exeName = if (OperatingSystem.current().isWindows) "cmake.exe" else "cmake"
    System.getenv("PATH")?.split(File.pathSeparator).orEmpty().forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/opt/local/bin").forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    return exeName
}

fun resolveNinjaExecutable(ndk: String): String {
    val arch = System.getProperty("os.arch").lowercase()
    val os = OperatingSystem.current()
    val hostDir = when {
        os.isMacOsX && arch.contains("aarch64") -> "darwin-arm64"
        os.isMacOsX -> "darwin-x86_64"
        os.isLinux && arch.contains("aarch64") -> "linux-aarch64"
        os.isLinux -> "linux-x86_64"
        os.isWindows -> "windows-x86_64"
        else -> error("Unsupported host for android-jvm build: $os/$arch")
    }
    val candidates = listOf(
        "$ndk/prebuilt/$hostDir/bin/ninja",
        "$ndk/build/tools/ninja",
    )
    candidates.forEach { candidate ->
        val f = File(candidate)
        if (f.isFile && f.canExecute()) return candidate
    }
    return "ninja"
}

val cmakeExecutable: String by lazy { resolveCmakeExecutable() }
val ndkPath: String? = androidNdkPath()
val ninjaExecutable: String by lazy { ndkPath?.let { resolveNinjaExecutable(it) } ?: "ninja" }

val androidAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

android {
    namespace = "cn.enaium.zstd.android"
    compileSdk = 36
    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        abortOnError = false
    }
}

val jniSourceDir = rootProject.file("jni").absolutePath
val zstdSourceDir = rootProject.file("zstd").absolutePath
val generatedJniLibs = layout.buildDirectory.dir("generated/jniLibs")

abstract class PrepareJniLibsTask : DefaultTask() {
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Input
    abstract val abis: ListProperty<String>

    @TaskAction
    fun run() {
        outputDir.get().asFile.deleteRecursively()
        abis.get().forEach { abi ->
            val src = File(project.layout.buildDirectory.get().asFile, "cmake-jni/$abi/libs/libzstd_jni.so")
            if (!src.isFile) {
                throw GradleException("Missing native library for $abi: $src")
            }
            val dstDir = File(outputDir.get().asFile, abi)
            dstDir.mkdirs()
            src.copyTo(File(dstDir, "libzstd_jni.so"), overwrite = true)
        }
    }
}

ndkPath?.let { ndk ->
    val toolchain = "$ndk/build/cmake/android.toolchain.cmake"
    androidAbis.forEach { abi ->
        val buildDir = layout.buildDirectory.dir("cmake-jni/$abi")
        val configureTask = tasks.register<Exec>("configureJniLib_$abi") {
            doFirst { buildDir.get().asFile.mkdirs() }
            workingDir = buildDir.get().asFile
            commandLine(
                cmakeExecutable,
                "-G", "Ninja",
                "-DCMAKE_MAKE_PROGRAM=$ninjaExecutable",
                jniSourceDir,
                "-DZSTD_SOURCE_DIR=$zstdSourceDir",
                "-DCMAKE_BUILD_TYPE=Release",
                "-DCMAKE_TOOLCHAIN_FILE=$toolchain",
                "-DANDROID_ABI=$abi",
                "-DANDROID_PLATFORM=android-24",
                "-DANDROID_STL=c++_static",
                "-DANDROID_JNI=ON",
                "-DCMAKE_LIBRARY_OUTPUT_DIRECTORY=${buildDir.get().asFile.absolutePath}/libs",
                "-UJNI_INCLUDE_DIR",
                "-UJNI_INCLUDE_DIR_PLATFORM",
            )
        }
        tasks.register<Exec>("buildJniLib_$abi") {
            dependsOn(configureTask)
            workingDir = buildDir.get().asFile
            commandLine(cmakeExecutable, "--build", ".", "--config", "Release")
            inputs.files(
                rootProject.file("jni/CMakeLists.txt"),
                rootProject.file("jni/zstd_jni.c"),
            )
            inputs.dir(rootProject.file("zstd"))
            outputs.file(buildDir.map { it.file("libs/libzstd_jni.so") })
        }
    }
}

val prepareJniLibs = tasks.register<PrepareJniLibsTask>("prepareJniLibs") {
    outputDir.set(generatedJniLibs)
    abis.set(androidAbis)
}
prepareJniLibs.configure {
    androidAbis.forEach { dependsOn("buildJniLib_$it") }
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(prepareJniLibs) { it.outputDir }
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()
    coordinates(
        groupId = group.toString(),
        artifactId = "zstd-kmp-android-jvm",
        version = rootProject.version.toString(),
    )
    pom {
        name.set("zstd-kmp-android-jvm")
        description.set(
            "Android AAR bundling the per-ABI libzstd_jni shared library (zstd + JNI bridge). " +
                "Depended on automatically by the zstd-kmp Android target.",
        )
        url.set("https://github.com/Enaium/zstd-kmp")
        inceptionYear.set("2026")
        licenses {
            license {
                name.set("MIT")
                url.set("https://opensource.org/license/mit")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("Enaium")
            }
        }
        scm {
            url.set("https://github.com/Enaium/zstd-kmp")
            connection.set("scm:git:git@github.com:Enaium/zstd-kmp.git")
            developerConnection.set("scm:git:git@github.com:Enaium/zstd-kmp.git")
        }
        issueManagement {
            system.set("GitHub")
            url.set("https://github.com/Enaium/zstd-kmp/issues")
        }
    }
}
