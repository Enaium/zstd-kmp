plugins {
    `java-library`
    alias(libs.plugins.maven.publish)
}

extra["jniOs"] = "darwin"
extra["jniArch"] = "aarch64"
extra["jniLibFile"] = "libzstd_jni.dylib"
extra["jniArtifactId"] = "zstd-kmp-jni-jvm-darwin-aarch64"

apply(from = rootProject.file("gradle/jni-jvm-module.gradle.kts"))

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()
    coordinates(
        groupId = rootProject.group.toString(),
        artifactId = "zstd-kmp-jni-jvm-darwin-aarch64",
        version = rootProject.version.toString(),
    )
    pom {
        name.set("zstd-kmp-jni-jvm-darwin-aarch64")
        description.set(
            "Prebuilt JNI shared library for zstd-kmp on darwin/aarch64. " +
                "Loaded automatically by NativeLoader; not intended to be depended on directly.",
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
