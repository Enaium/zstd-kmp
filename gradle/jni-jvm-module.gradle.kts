/*
 * Shared build logic for the per-OS/arch JNI artifacts. Each module sets the
 * extra properties jniOs, jniArch, jniLibFile and jniArtifactId, then applies
 * this script.
 */
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.internal.os.OperatingSystem

val jniOs: String by extra
val jniArch: String by extra
val jniLibFile: String by extra
val jniArtifactId: String by extra
val jniClassifier = "$jniOs-$jniArch"
val resourceDir = "cn/enaium/zstd/native/$jniClassifier"

group = rootProject.group
version = rootProject.version

the<JavaPluginExtension>().apply {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

fun hasTool(name: String): Boolean =
    System.getenv("PATH")?.split(File.pathSeparator).orEmpty().any { dir ->
        val f = File(dir, name)
        f.isFile && f.canExecute()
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

val cmakeExecutable: String by lazy { resolveCmakeExecutable() }
val host = OperatingSystem.current()
val hostArch = System.getProperty("os.arch").lowercase()

val canBuildHere = when (jniClassifier) {
    "linux-x86_64" -> host.isLinux && (hostArch == "amd64" || hostArch == "x86_64")
    "linux-aarch64" -> host.isLinux &&
        ((hostArch == "aarch64" || hostArch == "arm64") || hasTool("aarch64-linux-gnu-gcc"))
    "darwin-aarch64" -> host.isMacOsX && (hostArch == "aarch64" || hostArch == "arm64")
    "darwin-x86_64" -> host.isMacOsX
    "windows-x86_64" -> host.isWindows && (hostArch == "amd64" || hostArch == "x86_64")
    else -> false
}

val nativeOutputDir = layout.buildDirectory.dir("jni-native/$jniClassifier")
val cmakeBuildDir = layout.buildDirectory.dir("cmake-jni/$jniClassifier")

val configureJniLibrary by tasks.registering(Exec::class) {
    group = "build"
    description = "cmake-configures zstd_jni for $jniClassifier."
    onlyIf { canBuildHere }
    val outDir = nativeOutputDir.get().asFile
    val buildDir = cmakeBuildDir.get().asFile
    doFirst {
        outDir.mkdirs()
        buildDir.mkdirs()
    }
    workingDir = buildDir
    val javaHome = System.getProperty("java.home") ?: System.getenv("JAVA_HOME") ?: ""
    val jniInclude = if (javaHome.isNotEmpty()) "$javaHome/include" else ""
    val platformInclude = when (jniOs) {
        "windows" -> "win32"
        "darwin" -> "darwin"
        else -> "linux"
    }
    val args = mutableListOf(
        cmakeExecutable,
        rootProject.file("jni").absolutePath,
        "-DZSTD_SOURCE_DIR=${rootProject.file("zstd").absolutePath}",
        "-DCMAKE_BUILD_TYPE=Release",
        "-DJNI_INCLUDE_DIR=$jniInclude",
        "-DJNI_INCLUDE_DIR_PLATFORM=$jniInclude/$platformInclude",
        // DLLs are RUNTIME outputs in CMake, Unix shared libraries are LIBRARY outputs.
        "-DCMAKE_RUNTIME_OUTPUT_DIRECTORY=${outDir.absolutePath}",
        "-DCMAKE_LIBRARY_OUTPUT_DIRECTORY=${outDir.absolutePath}",
    )
    when (jniClassifier) {
        "linux-aarch64" -> if (hostArch != "aarch64" && hostArch != "arm64") {
            args += listOf(
                "-DCMAKE_SYSTEM_NAME=Linux",
                "-DCMAKE_SYSTEM_PROCESSOR=aarch64",
                "-DCMAKE_C_COMPILER=aarch64-linux-gnu-gcc",
            )
        }
        "darwin-x86_64" -> args += listOf(
            "-DCMAKE_OSX_ARCHITECTURES=x86_64",
        )
        "windows-x86_64" -> {
            val generator = if (System.getenv("MSYSTEM") != null) "MSYS Makefiles" else "MinGW Makefiles"
            args += listOf(
                "-G", generator,
                "-DCMAKE_SHARED_LINKER_FLAGS=-static-libgcc -static-libstdc++",
            )
        }
    }
    commandLine(args)
}

val buildJniLibrary by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds $jniLibFile for $jniClassifier."
    onlyIf { canBuildHere }
    dependsOn(configureJniLibrary)
    workingDir = cmakeBuildDir.get().asFile
    commandLine(cmakeExecutable, "--build", ".", "--config", "Release")
    inputs.files(
        rootProject.file("jni/CMakeLists.txt"),
        rootProject.file("jni/zstd_jni.c"),
    )
    inputs.dir(rootProject.file("zstd"))
    outputs.file(nativeOutputDir.map { it.file(jniLibFile) })
}

tasks.named<Copy>("processResources") {
    dependsOn(buildJniLibrary)
    from(buildJniLibrary.map { it.outputs.files }) {
        include(jniLibFile)
        into(resourceDir)
    }
}
