package cn.enaium.zstd

// Opaque platform handles. Native wraps cinterop pointers, JVM wraps the JNI
// pointer as Long, js/wasm wraps the Emscripten heap pointer as Int.

internal expect class ZstdCCtxHandle
internal expect class ZstdDCtxHandle
internal expect class ZstdCDictHandle
internal expect class ZstdDDictHandle
internal expect class ZstdThreadPoolHandle
