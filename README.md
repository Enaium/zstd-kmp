# zstd-kmp

Kotlin Multiplatform bindings for [Zstandard](https://github.com/facebook/zstd),
pinned to zstd **1.6.0** (commit `916e8e70b33317d469a41ee837e47317807815c8`).

```
cn.enaium.zstd:zstd-kmp:1.0.0-fixed.1.6.0
```

The wrapper is versioned on its own; the `-fixed.1.6.0` suffix records the
exact upstream release it wraps.

## Supported targets

| Target | How zstd is delivered |
|---|---|
| JVM (Windows x64, Linux x64/arm64, macOS arm64/x64) | `zstd-kmp-jni-jvm-<os>-<arch>` artifacts ship `libzstd_jni` (zstd + JNI bridge), extracted and loaded automatically |
| Android (JVM) | `zstd-kmp-android-jvm` AAR ships `libzstd_jni.so` for arm64-v8a, armeabi-v7a, x86_64, x86 |
| `linuxX64`, `linuxArm64`, `mingwX64`, `macosArm64` | static zstd embedded in the cinterop klib |
| `iosArm64`, `iosX64`, `iosSimulatorArm64`, `tvosArm64`, `tvosSimulatorArm64` | static zstd embedded in the cinterop klib (iOS/tvOS 15.0 deployment target) |
| `androidNativeArm64`, `androidNativeArm32`, `androidNativeX64`, `androidNativeX86` | static zstd embedded in the cinterop klib |
| `js`, `wasmJs` | Emscripten-compiled zstd module + JS glue, packaged as the `@enaium/zstd-kmp` npm package |

Kotlin **2.4.21**, Gradle **9.9.3**.

> Maven Central coordinates are immutable. The published
> `1.0.0-fixed.1.6.0` release predates the iOS/tvOS targets; they are part of
> the source and the CI matrix, and will be included in the next release after
> the project version is bumped.

## Usage

```kotlin
import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressor
import cn.enaium.zstd.ZstdDecompressor

// one-shot
val compressed = Zstd.compress(payload, level = 9)
val restored = Zstd.decompress(compressed)

// explicit destination size (one-shot)
val restored2 = Zstd.decompress(compressed, payload.size)

// streaming (unknown content size, arbitrary chunking)
val compressor = ZstdCompressor(level = 7)
compressor.setParameter(ZstdParameter.CONTENT_SIZE_FLAG, false)
val frame = compressor.compress(payload.copyOfRange(0, 4096)) +
    compressor.compress(payload.copyOfRange(4096, payload.size)) +
    compressor.finish()
compressor.close()

val decompressor = ZstdDecompressor()
val out = decompressor.decompress(frame)
decompressor.close()

// dictionaries
val dict = dictionaryBytes
val withDict = Zstd.compressUsingDict(payload, dict, level = 9)
val plain = Zstd.decompressUsingDict(withDict, dict)

// frame introspection
val contentSize = Zstd.frameContentSize(compressed)   // -1 unknown, -2 error
val frameSize = Zstd.findFrameCompressedSize(compressed)

// errors
try {
    Zstd.decompress(corrupted, payload.size)
} catch (e: ZstdException) {
    println("${e.errorCode} ${e.errorName}")
}

// multithreading (JVM / Android / native; false on js/wasmJs)
if (Zstd.threadPoolSupported) {
    val pool = ZstdThreadPool(numThreads = 4)
    try {
        val cctx = ZstdCompressionContext()
        try {
            cctx.referenceThreadPool(pool)
            cctx.setParameter(ZstdParameter.NB_WORKERS, 4)
            val parallel = cctx.compress(payload)
            check(Zstd.decompress(parallel).contentEquals(payload))
        } finally {
            cctx.close()
        }
    } finally {
        pool.close()
    }
}

// memory accounting / estimates
val cctx = ZstdCompressionContext()
val allocated = cctx.memoryUsageBytes
val estimated = Zstd.estimateCompressionMemory(level = 3)
```

`ZstdCompressionContext`, `ZstdDecompressionContext`,
`ZstdCompressionDictionary` and `ZstdDecompressionDictionary` expose reusable
contexts/CDict/DDicts; all `AutoCloseable` types must be closed.

## JVM / Android

`zstd-kmp` depends on the per-OS/arch JNI artifacts at runtime; `NativeLoader`
picks the matching resource by `os.name`/`os.arch`. On Android the `.so` comes
from `zstd-kmp-android-jvm`'s `jniLibs`, and loading falls back to
`System.loadLibrary("zstd_jni")`.

No extra setup is required. zstd is linked statically into the JNI library.

## js / wasmJs

Kotlin/Wasm has no cinterop, and Kotlin/JS cannot link C, so both drive an
Emscripten module through the npm package. Add:

```json
{
  "dependencies": {
    "@enaium/zstd-kmp": "1.0.0-fixed.1.6.0"
  }
}
```

and initialize the module **before** starting the Kotlin application:

```html
<script type="module">
    import { initZstdKmp } from '@enaium/zstd-kmp';

    await initZstdKmp();
    await import('./my-kotlin-app.mjs');
</script>
```

The package contains `zstd_kmp_glue.js` (globals the Kotlin actuals call),
`zstd_wasm.js` and `zstd_wasm.wasm`.

## Native

The published klib embeds `libzstd.a`; consumers need no extra linker flags.
The upstream zstd sources are compiled with:

* static library only; multithreading is enabled on JVM, Android and native
  targets (`ZstdThreadPool` / `ZstdParameter.NB_WORKERS`), while the
  js/wasmJs module is single-threaded (`Zstd.threadPoolSupported == false`)
* dict builder, CLI, tests and legacy formats disabled
* position-independent code enabled

## Upstream zstd examples

All examples from
[zstd/examples](https://github.com/meta/zstd/tree/dev/examples) are ported to
common Kotlin under
`examples/zstd_demo/src/commonMain/kotlin/cn/enaium/zstd/example/upstream/`:

| Upstream file | KMP port |
|---|---|
| `simple_compression.c` | `SimpleCompressionExample.kt` |
| `simple_decompression.c` | `SimpleDecompressionExample.kt` |
| `dictionary_compression.c` | `DictionaryCompressionExample.kt` |
| `dictionary_decompression.c` | `DictionaryDecompressionExample.kt` |
| `multiple_simple_compression.c` | `MultipleSimpleCompressionExample.kt` |
| `multiple_streaming_compression.c` | `MultipleStreamingCompressionExample.kt` |
| `streaming_compression.c` | `StreamingCompressionExample.kt` |
| `streaming_decompression.c` | `StreamingDecompressionExample.kt` |
| `streaming_compression_thread_pool.c` | `StreamingCompressionThreadPoolExample.kt` |
| `streaming_memory_usage.c` | `StreamingMemoryUsageExample.kt` |

The C examples use real files; the KMP port uses an in-memory file store so
the same code runs on JVM, native, Android, js and wasmJs. The thread-pool
example uses `ZstdThreadPool` where supported and falls back to an
application-level context pool on the single-threaded web target.

## Repository layout

```
zstd/                  pinned zstd submodule (not modified)
zstd-kmp/              KMP library (common/jvm/native/web sources)
zstd-kmp/wasm/         JS glue for the Emscripten module
jni/                   JNI bridge + per-platform JNI artifacts
examples/zstd_demo/    demo scenarios (JVM, native, Android, browser, Node)
.github/workflows/     test (signed Maven local) and publish (Maven Central)
```

## Building

Requires JDK 21+, CMake, and the toolchains for the targets you want:

* Apple targets (`macosArm64`, iOS, tvOS): macOS with Xcode command line tools and the matching SDKs
* `linuxX64`: Linux host
* `linuxArm64`: Linux host with `aarch64-linux-gnu-gcc` (or an arm64 host)
* `mingwX64`: `x86_64-w64-mingw32-gcc` (Linux, or macOS with Homebrew mingw-w64)
* Android: Android SDK + NDK
* js/wasmJs: Emscripten SDK (`EMSDK` or `-Pwasm.emsdk=/path/to/emsdk`)

```bash
git submodule update --init --recursive

./gradlew :zstd-kmp:jvmTest
./gradlew :zstd-kmp:macosArm64Test
./gradlew :examples:zstd_demo:jvmRun
./gradlew :examples:zstd_demo:runDebugExecutableMacosArm64
./gradlew :examples:zstd_demo:android:assembleDebug

# web
./gradlew -Pwasm.emsdk="$HOME/emsdk" :zstd-kmp:assembleWasmNpm
./gradlew -Pwasm.emsdk="$HOME/emsdk" :examples:zstd_demo:browser:copyWebAssets
node examples/zstd_demo/browser/build/browserApp/browser-node-test.mjs
```

Signed local publication (same as the test workflow):

```bash
./gradlew \
  -Psigning.keyId=<8-hex> \
  -Psigning.secretKeyRingFile=</path/to/secret.gpg> \
  -Psigning.password=<passphrase> \
  :zstd-kmp:publishKotlinMultiplatformPublicationToMavenLocal \
  :zstd-kmp:publishJvmPublicationToMavenLocal \
  :zstd-kmp:publishMacosArm64PublicationToMavenLocal \
  :jni-jvm-darwin-aarch64:publishToMavenLocal
```

## Publishing

`.github/workflows/test.yml` builds, tests, and signs artifacts on the runner
that can build each target, publishes them to a throwaway Maven local
repository, and verifies the `.asc` signatures.

`.github/workflows/publish.yml` publishes the same artifacts to Maven Central.
The npm package is still staged by `:zstd-kmp:assembleWasmNpm`; publishing it
is a manual step (`:zstd-kmp:publishWasmNpm`, token via `npm.publish.key`)
and is no longer part of the publish workflow.

Secrets for the publish workflow: `MAVEN_CENTRAL_USERNAME`,
`MAVEN_CENTRAL_PASSWORD`, `SIGNING_KEY` (base64 binary secret key ring),
`SIGNING_KEY_ID`, `SIGNING_PASSWORD`.

## License

The binding is MIT-licensed. zstd itself is BSD-3-Clause/GPLv2 dual-licensed;
see the `zstd` submodule's `LICENSE` and `COPYING`.
