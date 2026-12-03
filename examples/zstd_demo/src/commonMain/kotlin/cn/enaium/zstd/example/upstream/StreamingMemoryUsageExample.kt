package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdDecompressionContext
import cn.enaium.zstd.ZstdDecompressionParameter
import cn.enaium.zstd.ZstdEndDirective
import cn.enaium.zstd.ZstdParameter
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/streaming_memory_usage.c. */
internal fun streamingMemoryUsageExample(maxLevel: Int = 12, windowLog: Int = 0): DemoResult =
    upstreamExample("streaming_memory_usage") {
        val data = "abcde".encodeToByteArray()
        val lines = mutableListOf<String>()
        for (level in 1..maxLevel) {
            val cctx = ZstdCompressionContext()
            try {
                cctx.setParameter(ZstdParameter.COMPRESSION_LEVEL, level)
                cctx.setParameter(ZstdParameter.WINDOW_LOG, windowLog)
                val compressed = cctx.compressStream(
                    data,
                    ZstdEndDirective.END,
                    outputChunkSize = 128,
                ).data
                val cActual = cctx.memoryUsageBytes
                val cEstimate = Zstd.estimateCompressionMemory(level, windowLog)
                check(cActual <= cEstimate) {
                    "compression mem ($cActual) > estimated ($cEstimate)"
                }

                val dctx = ZstdDecompressionContext()
                try {
                    dctx.setParameter(ZstdDecompressionParameter.WINDOW_LOG_MAX, windowLog)
                    val restored = dctx.decompressStream(compressed, outputChunkSize = 5)
                    check(restored.hint == 0L) { "frame not complete" }
                    check(restored.data.contentEquals(data)) { "bad decompression" }
                    val dActual = dctx.memoryUsageBytes
                    val dEstimate = Zstd.estimateDecompressionMemory(compressed)
                    check(dActual <= dEstimate) {
                        "decompression mem ($dActual) > estimated ($dEstimate)"
                    }
                    lines += "L${level.toString().padStart(2)}: " +
                        "C ${cActual / 1024}KB (est ${cEstimate / 1024}KB), " +
                        "D ${dActual / 1024}KB (est ${dEstimate / 1024}KB)"
                } finally {
                    dctx.close()
                }
            } finally {
                cctx.close()
            }
        }
        lines.joinToString("\n")
    }
