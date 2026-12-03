package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdParameter
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/multiple_simple_compression.c. */
internal fun multipleSimpleCompressionExample(
    store: MemoryFileStore,
    inputNames: List<String>,
    outputSuffix: String,
): DemoResult = upstreamExample("multiple_simple_compression") {
    val cctx = ZstdCompressionContext()
    try {
        cctx.setParameter(ZstdParameter.COMPRESSION_LEVEL, 1)
        var totalIn = 0
        var totalOut = 0
        for (name in inputNames) {
            val data = store.read(name)
            val compressed = cctx.compress(data)
            store.write("$name$outputSuffix", compressed)
            check(Zstd.decompress(compressed).contentEquals(data)) { "$name round-trip failed" }
            totalIn += data.size
            totalOut += compressed.size
        }
        "${inputNames.size} files shared one CCtx: $totalIn -> $totalOut bytes"
    } finally {
        cctx.close()
    }
}
