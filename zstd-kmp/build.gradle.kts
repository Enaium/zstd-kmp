import org.gradle.internal.os.OperatingSystem
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
}

group = rootProject.group
version = rootProject.version

val zstdDir = rootProject.projectDir.resolve("zstd")

val hostOs = OperatingSystem.current()
val hostArch = System.getProperty("os.arch").lowercase()

fun hasTool(name: String): Boolean =
    System.getenv("PATH")?.split(File.pathSeparator).orEmpty().any { dir ->
        val f = File(dir, name)
        f.isFile && f.canExecute()
    }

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

fun canBuildNativeTarget(targetName: String): Boolean = when {
    hostOs.isMacOsX && (targetName.startsWith("macos") ||
        targetName.startsWith("ios") ||
        targetName.startsWith("tvos")) -> true
    hostOs.isLinux && targetName == "linuxX64" -> true
    hostOs.isLinux && targetName == "linuxArm64" &&
        (hostArch == "aarch64" || hostArch == "arm64" || hasTool("aarch64-linux-gnu-gcc")) -> true
    (hostOs.isLinux || hostOs.isMacOsX) && targetName == "mingwX64" && hasTool("x86_64-w64-mingw32-gcc") -> true
    targetName.startsWith("androidNative") && androidNdkPath() != null -> true
    else -> false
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

kotlin {
    compilerOptions {
        // The platform handle classes are expect/actual classes.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    // ==================== JVM ====================
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
        }
    }

    // ==================== Android (JVM) ====================
    // Shares the JVM implementation: androidMain reuses src/jvmMain (JNI
    // bridge via libzstd_jni.so) and depends on the zstd-kmp-android-jvm AAR,
    // which bundles the per-ABI shared library in jniLibs.
    android {
        namespace = "cn.enaium.zstd"
        compileSdk = 36
        minSdk = 24

        compilations.configureEach {
            compileTaskProvider.configure {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_21)
                }
            }
        }
    }

    // ==================== Native ====================
    macosArm64()
    macosX64()
    iosArm64()
    iosX64()
    iosSimulatorArm64()
    tvosArm64()
    tvosSimulatorArm64()
    linuxX64()
    linuxArm64()
    mingwX64()
    androidNativeArm64()
    androidNativeArm32()
    androidNativeX64()
    androidNativeX86()

    // ==================== Web ====================
    js {
        nodejs()
        browser()
    }
    wasmJs {
        nodejs()
        browser()
    }

    // ==================== cinterop for all native targets ====================
    targets.withType<KotlinNativeTarget> {
        val targetName = this.name
        val canBuild = canBuildNativeTarget(targetName)

        compilations.getByName("main") {
            // The native actuals live in src/nativeMain and are compiled
            // separately into each target (no shared native metadata module,
            // which cannot represent platform-dependent cinterop size_t).
            defaultSourceSet.kotlin.srcDir("src/nativeMain/kotlin")
            cinterops {
                create("zstd") {
                    defFile(project.file("src/nativeInterop/cinterop/zstd.def"))
                    includeDirs(rootProject.file("zstd/lib"))
                    if (canBuild) {
                        // Embed the per-target static library into the produced
                        // cinterop klib. Targets that cannot be built on this
                        // host still get bindings for klib compilation; the
                        // archive is embedded when publishing from the
                        // matching host.
                        val outputDir = layout.buildDirectory.dir("native/$targetName").get().asFile
                        extraOpts(
                            "-libraryPath", outputDir.absolutePath,
                            "-staticLibrary", "libzstd.a",
                        )
                    }
                }
            }
        }
    }

    // ==================== Source sets ====================
    sourceSets {
        commonMain {
            dependencies {
                implementation(kotlin("stdlib-common"))
            }
        }

        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }

        jvmMain {
            dependencies {
                runtimeOnly(project(":jni-jvm-linux-x86_64"))
                runtimeOnly(project(":jni-jvm-linux-aarch64"))
                runtimeOnly(project(":jni-jvm-darwin-aarch64"))
                runtimeOnly(project(":jni-jvm-darwin-x86_64"))
                runtimeOnly(project(":jni-jvm-windows-x86_64"))
            }
        }

        jvmTest {
            dependencies {
                implementation(libs.junit.jupiter)
                runtimeOnly(libs.junit.platform.launcher)
            }
        }

        androidMain {
            kotlin.srcDir("src/jvmMain/kotlin")
            dependencies {
                api(project(":android-jvm"))
            }
        }

        // Shared by the js and wasmJs actuals; they call the JS glue.
        val webMain = create("webMain") {
            dependsOn(getByName("commonMain"))
            dependencies {
                implementation(libs.kotlinx.browser)
            }
        }
        jsMain {
            dependsOn(webMain)
        }
        wasmJsMain {
            dependsOn(webMain)
        }

    }
}

// ==================== Native: build static zstd per target ====================
fun registerNativeBuild(targetName: String, cmakeFlags: List<String> = emptyList()) {
    val outputDir = layout.buildDirectory.dir("native/$targetName").get().asFile
    val cmakeBuildDir = layout.buildDirectory.dir("cmake-$targetName").get().asFile
    val zstdCmakeDir = zstdDir.resolve("build/cmake")

    val configureTask = tasks.register<Exec>("configureNative_$targetName") {
        onlyIf { canBuildNativeTarget(targetName) }
        doFirst {
            cmakeBuildDir.mkdirs()
            outputDir.mkdirs()
        }
        workingDir = cmakeBuildDir
        commandLine(
            listOf(
                cmakeExecutable, zstdCmakeDir.absolutePath,
                "-DCMAKE_BUILD_TYPE=Release",
                "-DZSTD_BUILD_STATIC=ON",
                "-DZSTD_BUILD_SHARED=OFF",
                "-DZSTD_BUILD_PROGRAMS=OFF",
                "-DZSTD_BUILD_TESTS=OFF",
                "-DZSTD_BUILD_CONTRIB=OFF",
                "-DZSTD_BUILD_DICTBUILDER=OFF",
                "-DZSTD_MULTITHREAD_SUPPORT=ON",
                "-DCMAKE_POSITION_INDEPENDENT_CODE=ON",
                "-DCMAKE_ARCHIVE_OUTPUT_DIRECTORY=${outputDir.absolutePath}",
            ) + cmakeFlags,
        )
    }

    val buildTask = tasks.register<Exec>("buildNative_$targetName") {
        onlyIf { canBuildNativeTarget(targetName) }
        dependsOn(configureTask)
        workingDir = cmakeBuildDir
        commandLine(cmakeExecutable, "--build", ".", "--config", "Release", "--target", "libzstd_static")
    }

    if (canBuildNativeTarget(targetName)) {
        tasks.matching {
            it.name.startsWith("cinteropZstd") &&
                it.name.endsWith(targetName.replaceFirstChar { c -> c.uppercase() })
        }.configureEach {
            dependsOn(buildTask)
            inputs.file(outputDir.resolve("libzstd.a"))
        }
    }
}

if (hostOs.isMacOsX) {
    registerNativeBuild(
        "macosArm64",
        listOf(
            "-DCMAKE_OSX_ARCHITECTURES=arm64",
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=12.0",
        ),
    )
    // Apple deployment targets match Kotlin/Native 2.4 defaults so the
    // embedded zstd objects never require a newer OS than the final binary.
    registerNativeBuild(
        "macosX64",
        listOf(
            "-DCMAKE_OSX_ARCHITECTURES=x86_64",
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=12.0",
        ),
    )
    registerNativeBuild(
        "iosArm64",
        listOf(
            "-DCMAKE_SYSTEM_NAME=iOS",
            "-DCMAKE_SYSTEM_PROCESSOR=arm64",
            "-DCMAKE_OSX_ARCHITECTURES=arm64",
            "-DCMAKE_OSX_SYSROOT=iphoneos",
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=15.0",
        ),
    )
    registerNativeBuild(
        "iosX64",
        listOf(
            "-DCMAKE_SYSTEM_NAME=iOS",
            "-DCMAKE_SYSTEM_PROCESSOR=x86_64",
            "-DCMAKE_OSX_ARCHITECTURES=x86_64",
            "-DCMAKE_OSX_SYSROOT=iphonesimulator",
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=15.0",
        ),
    )
    registerNativeBuild(
        "iosSimulatorArm64",
        listOf(
            "-DCMAKE_SYSTEM_NAME=iOS",
            "-DCMAKE_SYSTEM_PROCESSOR=arm64",
            "-DCMAKE_OSX_ARCHITECTURES=arm64",
            "-DCMAKE_OSX_SYSROOT=iphonesimulator",
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=15.0",
        ),
    )
    registerNativeBuild(
        "tvosArm64",
        listOf(
            "-DCMAKE_SYSTEM_NAME=tvOS",
            "-DCMAKE_SYSTEM_PROCESSOR=arm64",
            "-DCMAKE_OSX_ARCHITECTURES=arm64",
            "-DCMAKE_OSX_SYSROOT=appletvos",
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=15.0",
        ),
    )
    registerNativeBuild(
        "tvosSimulatorArm64",
        listOf(
            "-DCMAKE_SYSTEM_NAME=tvOS",
            "-DCMAKE_SYSTEM_PROCESSOR=arm64",
            "-DCMAKE_OSX_ARCHITECTURES=arm64",
            "-DCMAKE_OSX_SYSROOT=appletvsimulator",
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=15.0",
        ),
    )
    registerNativeBuild(
        "mingwX64",
        listOf(
            "-DCMAKE_SYSTEM_NAME=Windows",
            "-DCMAKE_SYSTEM_PROCESSOR=x86_64",
            "-DCMAKE_C_COMPILER=x86_64-w64-mingw32-gcc",
        ),
    )
} else if (hostOs.isLinux) {
    registerNativeBuild("linuxX64")
    registerNativeBuild(
        "linuxArm64",
        listOf(
            "-DCMAKE_SYSTEM_NAME=Linux",
            "-DCMAKE_SYSTEM_PROCESSOR=aarch64",
            "-DCMAKE_C_COMPILER=aarch64-linux-gnu-gcc",
        ),
    )
    if (hasTool("x86_64-w64-mingw32-gcc")) {
        registerNativeBuild(
            "mingwX64",
            listOf(
                "-DCMAKE_SYSTEM_NAME=Windows",
                "-DCMAKE_SYSTEM_PROCESSOR=x86_64",
                "-DCMAKE_C_COMPILER=x86_64-w64-mingw32-gcc",
            ),
        )
    }
}

androidNdkPath()?.let { ndk ->
    val toolchain = "$ndk/build/cmake/android.toolchain.cmake"
    fun androidFlags(abi: String) = listOf(
        "-DCMAKE_TOOLCHAIN_FILE=$toolchain",
        "-DANDROID_ABI=$abi",
        "-DANDROID_PLATFORM=android-24",
        "-DANDROID_STL=c++_static",
    )
    registerNativeBuild("androidNativeArm64", androidFlags("arm64-v8a"))
    registerNativeBuild("androidNativeArm32", androidFlags("armeabi-v7a"))
    registerNativeBuild("androidNativeX64", androidFlags("x86_64"))
    registerNativeBuild("androidNativeX86", androidFlags("x86"))
}

// ==================== Publishing ====================
mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()

    coordinates(
        groupId = group.toString(),
        artifactId = "zstd-kmp",
        version = null,
    )

    pom {
        name.set("zstd-kmp")
        description.set(
            "Kotlin Multiplatform bindings for Zstandard (zstd). " +
                "JVM/Android use a self-contained JNI shared library built from the zstd source; " +
                "native targets embed the statically compiled zstd library into the published klib; " +
                "js/wasmJs drive an Emscripten-compiled zstd module through a small JS glue layer.",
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

// ==================== wasm: Emscripten-compiled zstd + npm package ====================
// Kotlin/Wasm has no cinterop and cannot embed C libraries, so zstd is
// compiled to an Emscripten module (zstd_wasm.js/.wasm) that both the js and
// wasmJs actuals drive through zstd_kmp_glue.js.

fun emsdkPath(): String {
    System.getenv("EMSDK")?.takeIf { it.isNotBlank() }?.let { return it }
    providers.gradleProperty("wasm.emsdk").orNull?.takeIf { it.isNotBlank() }?.let { return it }
    val home = System.getProperty("user.home")
    listOf(File(home, "emsdk"), File(home, "sdk/emsdk"))
        .forEach { if (it.isDirectory()) return it.absolutePath }
    return ""
}

val wasmEmsdk = emsdkPath()
val wasmEmcc = File(wasmEmsdk, "upstream/emscripten/emcc")
val wasmToolchain = File(wasmEmsdk, "upstream/emscripten/cmake/Modules/Platform/Emscripten.cmake")
val wasmGlueDir = projectDir.resolve("wasm")
val wasmOutputDir = layout.buildDirectory.dir("wasm").get().asFile

// Emscripten requires Python >= 3.10; the emsdk ships its own interpreter,
// which may not be on PATH (e.g. macOS ships Python 3.9).
fun wasmEnv(): Map<String, String> {
    val pythonBin = File(wasmEmsdk, "python")
        .walkTopDown()
        .firstOrNull { it.name == "python3" && it.isFile }
        ?.parentFile
    return if (pythonBin != null) {
        mapOf("PATH" to "${pythonBin.absolutePath}:${System.getenv("PATH")}")
    } else {
        emptyMap()
    }
}

val wasmExportFunctions = listOf(
    "ZSTD_versionNumber", "ZSTD_versionString", "ZSTD_minCLevel", "ZSTD_maxCLevel",
    "ZSTD_defaultCLevel", "ZSTD_CStreamInSize", "ZSTD_CStreamOutSize",
    "ZSTD_DStreamInSize", "ZSTD_DStreamOutSize", "ZSTD_isError", "ZSTD_getErrorCode",
    "ZSTD_getErrorString", "ZSTD_compressBound", "ZSTD_compress", "ZSTD_decompress",
    "ZSTD_compress_usingDict", "ZSTD_decompress_usingDict", "ZSTD_getFrameContentSize",
    "ZSTD_findFrameCompressedSize", "ZSTD_getDictID_fromFrame", "ZSTD_getDictID_fromDict",
    "ZSTD_createCCtx", "ZSTD_freeCCtx", "ZSTD_CCtx_setParameter",
    "ZSTD_CCtx_setPledgedSrcSize", "ZSTD_CCtx_reset", "ZSTD_CCtx_loadDictionary",
    "ZSTD_CCtx_refCDict", "ZSTD_compress2", "ZSTD_compressStream2",
    "ZSTD_createDCtx", "ZSTD_freeDCtx", "ZSTD_DCtx_setParameter", "ZSTD_DCtx_reset",
    "ZSTD_DCtx_loadDictionary", "ZSTD_DCtx_refDDict", "ZSTD_decompressDCtx",
    "ZSTD_decompressStream", "ZSTD_createCDict", "ZSTD_freeCDict", "ZSTD_createDDict",
    "ZSTD_freeDDict", "ZSTD_compress_usingCDict", "ZSTD_decompress_usingDDict",
    "ZSTD_getDictID_fromCDict", "ZSTD_getDictID_fromDDict",
    "ZSTD_createCCtxParams", "ZSTD_freeCCtxParams", "ZSTD_CCtxParams_setParameter",
    "ZSTD_estimateCStreamSize_usingCCtxParams", "ZSTD_sizeof_CStream", "ZSTD_sizeof_DStream",
    "ZSTD_estimateDStreamSize_fromFrame", "malloc", "free",
).joinToString(",") { "_$it" }

tasks.register<Exec>("configureWasmZstd") {
    group = "build"
    description = "Configures zstd for the Emscripten (wasm/JS) target."
    onlyIf { wasmEmsdk.isNotEmpty() }
    doFirst {
        wasmOutputDir.mkdirs()
        File(wasmOutputDir, "cmake").mkdirs()
    }
    workingDir = File(wasmOutputDir, "cmake")
    environment(wasmEnv())
    commandLine(
        cmakeExecutable, zstdDir.resolve("build/cmake").absolutePath,
        "-DCMAKE_BUILD_TYPE=Release",
        "-DCMAKE_TOOLCHAIN_FILE=${wasmToolchain.absolutePath}",
        "-DCMAKE_MAKE_PROGRAM=/usr/bin/make",
        "-DZSTD_BUILD_STATIC=ON",
        "-DZSTD_BUILD_SHARED=OFF",
        "-DZSTD_BUILD_PROGRAMS=OFF",
        "-DZSTD_BUILD_TESTS=OFF",
        "-DZSTD_BUILD_CONTRIB=OFF",
        "-DZSTD_BUILD_DICTBUILDER=OFF",
        "-DZSTD_MULTITHREAD_SUPPORT=OFF",
        "-DCMAKE_ARCHIVE_OUTPUT_DIRECTORY=${wasmOutputDir.absolutePath}",
    )
}

tasks.register<Exec>("buildWasmZstd") {
    group = "build"
    description = "Builds libzstd.a with Emscripten."
    onlyIf { wasmEmsdk.isNotEmpty() }
    dependsOn("configureWasmZstd")
    workingDir = File(wasmOutputDir, "cmake")
    environment(wasmEnv())
    commandLine(cmakeExecutable, "--build", ".", "--config", "Release", "--target", "libzstd_static")
}

tasks.register<Exec>("linkWasmZstd") {
    group = "build"
    description = "Links the Emscripten module used by the js/wasmJs targets."
    onlyIf { wasmEmsdk.isNotEmpty() }
    dependsOn("buildWasmZstd")
    workingDir = wasmGlueDir
    environment(wasmEnv())
    commandLine(
        wasmEmcc.absolutePath,
        File(wasmOutputDir, "libzstd.a").absolutePath,
        "-I", zstdDir.resolve("lib").absolutePath,
        "-o", File(wasmOutputDir, "zstd_wasm.js").absolutePath,
        "--no-entry",
        "-sMODULARIZE=1", "-sEXPORT_NAME=ZstdModule", "-sEXPORT_ES6=1",
        "-sENVIRONMENT=web,worker,node",
        "-sALLOW_MEMORY_GROWTH=1", "-sINITIAL_MEMORY=67108864",
        "-sWASM_BIGINT=1", "-sFILESYSTEM=0", "-sASSERTIONS=0",
        "-sEXPORTED_FUNCTIONS=$wasmExportFunctions",
        "-sEXPORTED_RUNTIME_METHODS=ccall,cwrap,UTF8ToString,stringToUTF8,lengthBytesUTF8,HEAP8,HEAPU8,HEAP16,HEAPU16,HEAP32,HEAPU32",
    )
    inputs.file(File(wasmOutputDir, "libzstd.a"))
    inputs.property("exportedFunctions", wasmExportFunctions)
    outputs.file(File(wasmOutputDir, "zstd_wasm.js"))
    outputs.file(File(wasmOutputDir, "zstd_wasm.wasm"))
}

val npmPackageVersion: String by lazy { rootProject.version.toString() }
val wasmNpmDir = layout.buildDirectory.dir("npm").get().asFile
val wasmGlue = wasmGlueDir.resolve("zstd_kmp_glue.js")

tasks.register("assembleWasmNpm") {
    group = "build"
    description = "Stages the @enaium/zstd-kmp npm package in build/npm."
    dependsOn("linkWasmZstd")
    inputs.file(wasmGlue)
    inputs.property("npmPackageVersion", npmPackageVersion)
    inputs.file(File(wasmOutputDir, "zstd_wasm.js"))
    inputs.file(File(wasmOutputDir, "zstd_wasm.wasm"))
    outputs.dir(wasmNpmDir)
    doLast {
        wasmNpmDir.deleteRecursively()
        wasmNpmDir.mkdirs()
        wasmGlue.copyTo(File(wasmNpmDir, "zstd_kmp_glue.js"), overwrite = true)
        rootProject.file("LICENSE").copyTo(File(wasmNpmDir, "LICENSE"), overwrite = true)
        File(wasmOutputDir, "zstd_wasm.js").copyTo(File(wasmNpmDir, "zstd_wasm.js"), overwrite = true)
        File(wasmOutputDir, "zstd_wasm.wasm").copyTo(File(wasmNpmDir, "zstd_wasm.wasm"), overwrite = true)
        File(wasmNpmDir, "package.json").writeText(
            """
            {
              "name": "@enaium/zstd-kmp",
              "version": "$npmPackageVersion",
              "description": "Emscripten-compiled zstd module and JS glue for the zstd-kmp js/wasmJs targets",
              "license": "MIT",
              "type": "module",
              "exports": {
                ".": "./zstd_kmp_glue.js",
                "./zstd_wasm.js": "./zstd_wasm.js",
                "./package.json": "./package.json"
              },
              "files": ["LICENSE", "zstd_kmp_glue.js", "zstd_wasm.js", "zstd_wasm.wasm"],
              "homepage": "https://github.com/Enaium/zstd-kmp",
              "repository": {
                "type": "git",
                "url": "git+https://github.com/Enaium/zstd-kmp.git"
              }
            }
            """.trimIndent() + "\n",
        )
    }
}

tasks.register<Exec>("publishWasmNpm") {
    group = "publishing"
    description = "Publishes @enaium/zstd-kmp to npm (token: npm.publish.key)."
    dependsOn("assembleWasmNpm")
    workingDir = wasmNpmDir
    val npmKey = providers.gradleProperty("npm.publish.key")
    doFirst {
        val key = npmKey.orNull?.takeIf { it.isNotBlank() }
            ?: throw GradleException(
                "npm.publish.key is not set: add it to ~/.gradle/gradle.properties " +
                    "or pass -Pnpm.publish.key=<token>",
            )
        environment("NODE_AUTH_TOKEN", key)
        File(wasmNpmDir, ".npmrc").writeText(
            "//registry.npmjs.org/:_authToken=\${NODE_AUTH_TOKEN}\n",
        )
    }
    commandLine("npm", "publish", "--access", "public", "--tag", "latest")
}
