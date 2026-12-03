plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

// Kotlin/JS (Node) runner for the zstd_demo scenarios. Both js and wasmJs use
// the same Emscripten zstd module + JS glue from @enaium/zstd-kmp; the Node
// wrapper initializes the glue before importing the Kotlin bundle.
kotlin {
    js(IR) {
        nodejs()
        binaries.executable()
    }

    sourceSets {
        jsMain {
            dependencies {
                implementation(project(":examples:zstd_demo"))
            }
        }
    }
}

val zstdKmpProject = project(":zstd-kmp")
val kotlinJsOutput = layout.buildDirectory.dir("compileSync/js/main/developmentExecutable/kotlin")
val stagedNpmPackage = zstdKmpProject.layout.buildDirectory.dir("npm")

val copyJsAssets = tasks.register<Copy>("copyJsAssets") {
    group = "build"
    description = "Assembles the Node.js js demo into build/jsApp."
    dependsOn("compileDevelopmentExecutableKotlinJs")
    dependsOn(zstdKmpProject.tasks.named("assembleWasmNpm"))
    from(layout.projectDirectory) {
        include("js-node-test.mjs")
    }
    from(provider { stagedNpmPackage.get().asFile }) {
        into("node_modules/@enaium/zstd-kmp")
    }
    from(kotlinJsOutput) {
        into("kotlin")
    }
    into(layout.buildDirectory.dir("jsApp"))
}
