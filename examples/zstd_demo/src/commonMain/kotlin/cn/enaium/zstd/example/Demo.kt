package cn.enaium.zstd.example

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdCompressionDictionary
import cn.enaium.zstd.ZstdCompressor
import cn.enaium.zstd.ZstdDecompressionContext
import cn.enaium.zstd.ZstdDecompressionDictionary
import cn.enaium.zstd.ZstdDecompressor
import cn.enaium.zstd.ZstdErrorCode
import cn.enaium.zstd.ZstdException
import cn.enaium.zstd.ZstdParameter
import cn.enaium.zstd.example.upstream.runUpstreamExamples

data class DemoResult(val name: String, val passed: Boolean, val detail: String)

private val payload: ByteArray = buildString {
    repeat(600) { append("zstd-kmp demo line $it: the quick brown fox jumps over the lazy dog\n") }
}.encodeToByteArray()

fun runAllDemos(): List<DemoResult> {
    val results = mutableListOf<DemoResult>()
    results += oneShot()
    results += frameIntrospection()
    results += streamingUnknownSize()
    results += streamingDecompressor()
    results += dictionary()
    results += reusableContexts()
    results += concatenatedFrames()
    results += errorHandling()
    return results
}

fun demoReport(): String = buildString {
    appendLine("zstd-kmp demo")
    appendLine("zstd version: ${Zstd.versionString} (${Zstd.versionNumber})")
    appendLine("levels: ${Zstd.minCompressionLevel}..${Zstd.maxCompressionLevel}, default=${Zstd.defaultCompressionLevel}")
    appendLine("payload: ${payload.size} bytes")
    appendLine("upstream examples: in-memory file store (KMP port)")
    appendLine()
    var allPassed = true
    for (result in runAllDemos() + runUpstreamExamples()) {
        allPassed = allPassed && result.passed
        appendLine("${if (result.passed) "PASS" else "FAIL"} ${result.name}: ${result.detail}")
    }
    appendLine()
    appendLine(if (allPassed) "ALL DEMOS PASSED" else "SOME DEMOS FAILED")
}

private fun oneShot(): DemoResult = runDemo("one-shot levels") {
    val details = mutableListOf<String>()
    for (level in listOf(1, 3, 9, 19)) {
        val compressed = Zstd.compress(payload, level)
        check(Zstd.decompress(compressed).contentEquals(payload)) { "round-trip failed at level $level" }
        details += "L$level ${compressed.size}B (${ratio(payload.size, compressed.size)}x)"
    }
    details.joinToString(", ")
}

private fun frameIntrospection(): DemoResult = runDemo("frame introspection") {
    val compressed = Zstd.compress(payload)
    check(Zstd.frameContentSize(compressed) == payload.size.toLong()) { "content size mismatch" }
    check(Zstd.findFrameCompressedSize(compressed) == compressed.size) { "frame size mismatch" }
    "contentSize=${payload.size}, frameSize=${compressed.size}, dictId=${Zstd.dictIdFromFrame(compressed)}"
}

private fun streamingUnknownSize(): DemoResult = runDemo("streaming (unknown content size)") {
    val compressor = ZstdCompressor(level = 7)
    val output = ByteArrayBuilder()
    try {
        compressor.setParameter(ZstdParameter.CONTENT_SIZE_FLAG, false)
        var offset = 0
        while (offset < payload.size) {
            val end = minOf(offset + 4096, payload.size)
            output.append(compressor.compress(payload.copyOfRange(offset, end)))
            offset = end
        }
        output.append(compressor.finish())
    } finally {
        compressor.close()
    }
    val compressed = output.toByteArray()
    check(Zstd.frameContentSize(compressed) == Zstd.CONTENTSIZE_UNKNOWN) { "expected unknown content size" }
    check(Zstd.decompress(compressed).contentEquals(payload)) { "streaming round-trip failed" }
    "compressed=${compressed.size} bytes, declaredSize=unknown"
}

private fun streamingDecompressor(): DemoResult = runDemo("streaming decompressor") {
    val compressed = Zstd.compress(payload, 5)
    val decompressor = ZstdDecompressor()
    val output = ByteArrayBuilder()
    try {
        var offset = 0
        while (offset < compressed.size) {
            val end = minOf(offset + 7, compressed.size)
            output.append(decompressor.decompress(compressed.copyOfRange(offset, end)))
            offset = end
        }
        check(decompressor.isFinished) { "frame did not finish" }
    } finally {
        decompressor.close()
    }
    check(output.toByteArray().contentEquals(payload)) { "chunked decompression mismatch" }
    "fed ${compressed.size} compressed bytes in 7-byte chunks"
}

private fun dictionary(): DemoResult = runDemo("raw dictionary") {
    val dict = buildString {
        repeat(200) { append("domain-specific dictionary token $it\n") }
    }.encodeToByteArray()
    val compressed = Zstd.compressUsingDict(payload, dict, level = 9)
    check(Zstd.decompressUsingDict(compressed, dict).contentEquals(payload)) { "dictionary round-trip failed" }
    "dictId=${Zstd.dictIdFromDictionary(dict)}, compressed=${compressed.size} bytes"
}

private fun reusableContexts(): DemoResult = runDemo("reusable contexts + CDict/DDict") {
    val dict = ByteArray(4096) { (it * 37 + 11).toByte() }
    val cdict = ZstdCompressionDictionary(dict, level = 6)
    val ddict = ZstdDecompressionDictionary(dict)
    try {
        val cctx = ZstdCompressionContext()
        try {
            cctx.loadDictionary(cdict)
            val first = cctx.compress(payload)
            val second = cctx.compress(payload)
            check(first.contentEquals(second)) { "context output is not deterministic" }
            val dctx = ZstdDecompressionContext()
            try {
                dctx.loadDictionary(ddict)
                check(dctx.decompress(first, payload.size).contentEquals(payload)) { "context round-trip failed" }
            } finally {
                dctx.close()
            }
            "reused one context for 2 frames, ${first.size} bytes each"
        } finally {
            cctx.close()
        }
    } finally {
        cdict.close()
        ddict.close()
    }
}

private fun concatenatedFrames(): DemoResult = runDemo("concatenated frames") {
    val first = Zstd.compress(payload)
    val second = Zstd.compress("second frame".encodeToByteArray())
    val decompressor = ZstdDecompressor()
    try {
        val out = decompressor.decompress(first + second)
        check(decompressor.isFinished) { "concatenated stream did not finish" }
        check(out.contentEquals(payload + "second frame".encodeToByteArray())) { "concatenated output mismatch" }
        "decoded ${first.size}+${second.size} bytes as one stream"
    } finally {
        decompressor.close()
    }
}

private fun errorHandling(): DemoResult = runDemo("error handling") {
    val compressed = Zstd.compress(payload).copyOf()
    compressed[0] = (compressed[0] + 1).toByte()
    val error = try {
        Zstd.decompress(compressed, payload.size)
        null
    } catch (e: ZstdException) {
        e
    }
    check(error != null) { "corrupted frame did not throw" }
    check(error.errorCode == ZstdErrorCode.PREFIX_UNKNOWN) { "unexpected error code ${error.errorCode}" }
    "corruption -> ${error.errorCode} ${error.errorName}"
}

private inline fun runDemo(name: String, block: () -> String): DemoResult =
    try {
        DemoResult(name, passed = true, detail = block())
    } catch (t: Throwable) {
        DemoResult(name, passed = false, detail = t.message ?: t::class.simpleName ?: "failure")
    }

private fun ratio(original: Int, compressed: Int): String {
    if (compressed == 0) return "n/a"
    val tenths = original * 10 / compressed
    return "${tenths / 10}.${tenths % 10}"
}

private class ByteArrayBuilder {
    private val chunks = mutableListOf<ByteArray>()

    fun append(bytes: ByteArray) {
        if (bytes.isNotEmpty()) chunks += bytes
    }

    fun toByteArray(): ByteArray {
        val out = ByteArray(chunks.sumOf { it.size })
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(out, offset)
            offset += chunk.size
        }
        return out
    }
}
