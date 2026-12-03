package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdDecompressionContext
import cn.enaium.zstd.ZstdEndDirective
import cn.enaium.zstd.example.DemoResult

/**
 * KMP port of the examples in zstd's `examples/` directory
 * (https://github.com/meta/zstd/tree/dev/examples).
 *
 * The C examples read and write real files. For a portable KMP demo this
 * directory uses an in-memory file store with the same names, so every target
 * (JVM, native, Android, js, wasmJs) executes the same logic.
 */
fun runUpstreamExamples(): List<DemoResult> {
    val store = MemoryFileStore()
    val sample = buildString {
        repeat(600) { append("upstream zstd example line $it: the quick brown fox jumps over the lazy dog\n") }
    }.encodeToByteArray()
    store.write("input.txt", sample)
    store.write("input2.txt", sample.reversedArray())
    store.write("input3.txt", ByteArray(24 * 1024) { (it * 31 + 7).toByte() })
    store.write(
        "dictionary.bin",
        buildString { repeat(256) { append("dictionary token $it\n") } }.encodeToByteArray(),
    )

    val inputs = listOf("input.txt", "input2.txt", "input3.txt")
    return listOf(
        simpleCompressionExample(store, "input.txt", "input.txt.zst"),
        simpleDecompressionExample(store, "input.txt", "input.txt.zst"),
        dictionaryCompressionExample(store, "input.txt", "input.txt.dict.zst", "dictionary.bin"),
        dictionaryDecompressionExample(store, "input.txt", "input.txt.dict.zst", "dictionary.bin"),
        multipleSimpleCompressionExample(store, inputs, ".multi.zst"),
        multipleStreamingCompressionExample(store, inputs, ".multi-stream.zst"),
        streamingCompressionExample(store, "input.txt", "input.txt.stream.zst", level = 1, threads = 1),
        streamingDecompressionExample(store, "input.txt", "input.txt.stream.zst"),
        streamingCompressionThreadPoolExample(store, inputs, poolSize = 2, level = 3),
        streamingMemoryUsageExample(),
    )
}

internal inline fun upstreamExample(name: String, block: () -> String): DemoResult =
    try {
        DemoResult("upstream/$name", passed = true, detail = block())
    } catch (t: Throwable) {
        DemoResult("upstream/$name", passed = false, detail = t.message ?: t::class.simpleName ?: "failure")
    }

internal class MemoryFileStore {
    private val files = mutableMapOf<String, ByteArray>()

    fun read(name: String): ByteArray =
        files[name]?.copyOf() ?: error("missing file: $name")

    fun write(name: String, data: ByteArray) {
        files[name] = data.copyOf()
    }

    fun exists(name: String): Boolean = files.containsKey(name)
    fun names(): Set<String> = files.keys.toSet()
}

internal class UpstreamByteArrayBuilder {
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

internal fun compressStreaming(
    context: ZstdCompressionContext,
    data: ByteArray,
    chunkSize: Int,
): ByteArray {
    val output = UpstreamByteArrayBuilder()
    if (data.isEmpty()) {
        val chunk = context.compressStream(ByteArray(0), ZstdEndDirective.END)
        check(chunk.hint == 0L) { "frame not finished" }
        return chunk.data
    }
    var offset = 0
    var lastHint = 0L
    while (offset < data.size) {
        val end = minOf(offset + chunkSize, data.size)
        val last = end == data.size
        val chunk = context.compressStream(
            data.copyOfRange(offset, end),
            if (last) ZstdEndDirective.END else ZstdEndDirective.CONTINUE,
        )
        output.append(chunk.data)
        lastHint = chunk.hint
        offset = end
    }
    check(lastHint == 0L) { "frame not finished: hint=$lastHint" }
    return output.toByteArray()
}

internal fun decompressStreaming(
    context: ZstdDecompressionContext,
    data: ByteArray,
    chunkSize: Int,
    outputChunkSize: Int = Zstd.dStreamOutSize,
): Pair<ByteArray, Long> {
    val output = UpstreamByteArrayBuilder()
    var offset = 0
    var lastHint = 0L
    while (offset < data.size) {
        val end = minOf(offset + chunkSize, data.size)
        val chunk = context.decompressStream(data.copyOfRange(offset, end), outputChunkSize)
        output.append(chunk.data)
        lastHint = chunk.hint
        offset = end
    }
    return output.toByteArray() to lastHint
}
