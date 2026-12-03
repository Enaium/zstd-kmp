package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdException
import cn.enaium.zstd.ZstdParameter
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/streaming_compression.c. */
internal fun streamingCompressionExample(
    store: MemoryFileStore,
    inputName: String,
    outputName: String,
    level: Int,
    threads: Int,
): DemoResult = upstreamExample("streaming_compression") {
    val data = store.read(inputName)
    val cctx = ZstdCompressionContext()
    try {
        cctx.setParameter(ZstdParameter.COMPRESSION_LEVEL, level)
        cctx.setParameter(ZstdParameter.CHECKSUM_FLAG, true)
        var note = "threads=$threads"
        if (threads > 1) {
            note = try {
                cctx.setParameter(ZstdParameter.NB_WORKERS, threads)
                "threads=$threads (zstd multithreading enabled)"
            } catch (e: ZstdException) {
                "threads=$threads (linked zstd is single-threaded, using 1)"
            }
        }
        val compressed = compressStreaming(cctx, data, chunkSize = Zstd.cStreamInSize)
        store.write(outputName, compressed)
        check(Zstd.decompress(compressed).contentEquals(data)) { "round-trip failed" }
        "$inputName : ${data.size} -> ${compressed.size} ($note)"
    } finally {
        cctx.close()
    }
}
