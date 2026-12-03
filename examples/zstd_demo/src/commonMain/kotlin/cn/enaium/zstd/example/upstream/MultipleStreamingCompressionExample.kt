package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdParameter
import cn.enaium.zstd.ZstdResetDirective
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/multiple_streaming_compression.c. */
internal fun multipleStreamingCompressionExample(
    store: MemoryFileStore,
    inputNames: List<String>,
    outputSuffix: String,
): DemoResult = upstreamExample("multiple_streaming_compression") {
    val cctx = ZstdCompressionContext()
    try {
        cctx.setParameter(ZstdParameter.COMPRESSION_LEVEL, 7)
        cctx.setParameter(ZstdParameter.CHECKSUM_FLAG, true)
        var totalIn = 0
        var totalOut = 0
        for (name in inputNames) {
            cctx.reset(ZstdResetDirective.SESSION_ONLY)
            val data = store.read(name)
            val compressed = compressStreaming(cctx, data, chunkSize = 16 * 1024)
            store.write("$name$outputSuffix", compressed)
            check(Zstd.decompress(compressed).contentEquals(data)) { "$name round-trip failed" }
            totalIn += data.size
            totalOut += compressed.size
        }
        "${inputNames.size} frames from one CCtx: $totalIn -> $totalOut bytes"
    } finally {
        cctx.close()
    }
}
