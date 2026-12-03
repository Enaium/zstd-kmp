package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdDecompressionContext
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/streaming_decompression.c. */
internal fun streamingDecompressionExample(
    store: MemoryFileStore,
    inputName: String,
    compressedName: String,
): DemoResult = upstreamExample("streaming_decompression") {
    val compressed = store.read(compressedName)
    check(compressed.isNotEmpty()) { "input is empty" }
    val dctx = ZstdDecompressionContext()
    try {
        val (restored, lastHint) = decompressStreaming(
            dctx,
            compressed,
            chunkSize = Zstd.dStreamInSize,
        )
        check(lastHint == 0L) { "EOF before end of stream: $lastHint" }
        check(restored.contentEquals(store.read(inputName))) { "content mismatch" }
        "$compressedName : ${compressed.size} -> ${restored.size}"
    } finally {
        dctx.close()
    }
}
