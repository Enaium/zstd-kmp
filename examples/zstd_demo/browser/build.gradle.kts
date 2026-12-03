plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

// Browser (wasmJs) runner for the zstd_demo scenarios. The Emscripten zstd
// module and its JS glue come from the @enaium/zstd-kmp npm package staged by
// :zstd-kmp:assembleWasmNpm; the loader page initializes the glue before the
// Kotlin/Wasm module runs.
kotlin {
    wasmJs {
        binaries.executable()
        browser()
    }

    sourceSets {
        commonMain {
            dependencies {
                implementation(project(":examples:zstd_demo"))
                implementation(libs.kotlinx.browser)
            }
        }
    }
}

val zstdKmpProject = project(":zstd-kmp")
val kotlinWasmOutput = layout.buildDirectory.dir("compileSync/wasmJs/main/developmentExecutable/kotlin")
val stagedNpmPackage = zstdKmpProject.layout.buildDirectory.dir("npm")

// Static app layout:
//   build/browserApp/
//     index.html
//     node_modules/@enaium/zstd-kmp/   (glue + Emscripten module)
//     kotlin/*.mjs, *.wasm             (Kotlin/Wasm executable)
//     browser-node-test.mjs            (headless Node runner)
val copyWebAssets = tasks.register<Copy>("copyWebAssets") {
    group = "build"
    description = "Assembles the browser demo into build/browserApp."
    dependsOn("compileDevelopmentExecutableKotlinWasmJs")
    dependsOn(zstdKmpProject.tasks.named("assembleWasmNpm"))
    from("src/wasmJsMain/resources/web")
    from(layout.projectDirectory) {
        include("browser-node-test.mjs")
    }
    from(provider { stagedNpmPackage.get().asFile }) {
        into("node_modules/@enaium/zstd-kmp")
    }
    from(kotlinWasmOutput) {
        into("kotlin")
    }
    into(layout.buildDirectory.dir("browserApp"))
}
