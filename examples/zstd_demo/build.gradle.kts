import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
        mainRun {
            mainClass = "cn.enaium.zstd.example.Main_jvmKt"
        }
    }

    android {
        namespace = "cn.enaium.zstd.example"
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

    macosArm64 { binaries.executable() }
    linuxX64 { binaries.executable() }
    mingwX64 { binaries.executable() }

    wasmJs {
        browser()
    }

    js {
        nodejs()
    }

    sourceSets {
        commonMain {
            dependencies {
                implementation(project(":zstd-kmp"))
            }
        }
    }
}

// Compile the shared entry point in src/nativeMain into each native target.
kotlin.targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget>().configureEach {
    compilations.getByName("main").defaultSourceSet.kotlin.srcDir("src/nativeMain/kotlin")
}
