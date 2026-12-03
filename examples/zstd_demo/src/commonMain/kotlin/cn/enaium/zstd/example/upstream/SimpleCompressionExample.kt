package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/simple_compression.c. */
internal fun simpleCompressionExample(
    store: MemoryFileStore,
    inputName: String,
    outputName: String,
): DemoResult = upstreamExample("simple_compression") {
    val data = store.read(inputName)
    val compressed = Zstd.compress(data, level = 1)
    store.write(outputName, compressed)
    check(Zstd.decompress(compressed).contentEquals(data)) { "round-trip failed" }
    "$inputName : ${data.size} -> ${compressed.size} - $outputName"
}
