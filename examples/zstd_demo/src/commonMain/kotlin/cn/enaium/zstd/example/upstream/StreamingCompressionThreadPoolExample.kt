package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdException
import cn.enaium.zstd.ZstdParameter
import cn.enaium.zstd.ZstdResetDirective
import cn.enaium.zstd.ZstdThreadPool
import cn.enaium.zstd.example.DemoResult

/**
 * Port of zstd examples/streaming_compression_thread_pool.c.
 *
 * Creates a shared [ZstdThreadPool] and lets each per-file context reference
 * it (`ZSTD_createThreadPool` / `ZSTD_CCtx_refThreadPool`), then sets
 * `nbWorkers = 16` exactly like the C example. The js/wasmJs build is
 * single-threaded, so it falls back to an application-level context pool.
 */
internal fun streamingCompressionThreadPoolExample(
    store: MemoryFileStore,
    inputNames: List<String>,
    poolSize: Int,
    level: Int,
): DemoResult = upstreamExample("streaming_compression_thread_pool") {
    require(poolSize > 0) { "poolSize must be positive" }
    val contexts = List(poolSize) { ZstdCompressionContext() }
    var pool: ZstdThreadPool? = null
    try {
        val note: String
        if (Zstd.threadPoolSupported) {
            pool = ZstdThreadPool(poolSize)
            for (context in contexts) {
                context.referenceThreadPool(pool)
                context.setParameter(ZstdParameter.COMPRESSION_LEVEL, level)
                context.setParameter(ZstdParameter.CHECKSUM_FLAG, true)
                context.setParameter(ZstdParameter.NB_WORKERS, 16)
            }
            note = "shared zstd thread pool=$poolSize, nbWorkers=16"
        } else {
            for (context in contexts) {
                context.setParameter(ZstdParameter.COMPRESSION_LEVEL, level)
                context.setParameter(ZstdParameter.CHECKSUM_FLAG, true)
            }
            note = "linked zstd is single-threaded; contexts reused as an application-level pool"
        }

        var totalIn = 0
        var totalOut = 0
        inputNames.forEachIndexed { index, name ->
            val context = contexts[index % contexts.size]
            context.reset(ZstdResetDirective.SESSION_ONLY)
            val data = store.read(name)
            val compressed = compressStreaming(context, data, chunkSize = 16 * 1024)
            store.write("$name.pool.zst", compressed)
            check(Zstd.decompress(compressed).contentEquals(data)) { "$name round-trip failed" }
            totalIn += data.size
            totalOut += compressed.size
        }
        "pool=$poolSize level=$level files=${inputNames.size}: $totalIn -> $totalOut bytes; $note"
    } finally {
        contexts.forEach { it.close() }
        pool?.close()
    }
}
