package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/simple_decompression.c. */
internal fun simpleDecompressionExample(
    store: MemoryFileStore,
    inputName: String,
    compressedName: String,
): DemoResult = upstreamExample("simple_decompression") {
    val compressed = store.read(compressedName)
    val rSize = Zstd.frameContentSize(compressed)
    check(rSize != Zstd.CONTENTSIZE_ERROR) { "$compressedName: not compressed by zstd" }
    check(rSize != Zstd.CONTENTSIZE_UNKNOWN) { "$compressedName: original size unknown" }
    val restored = Zstd.decompress(compressed, rSize.toInt())
    check(restored.size.toLong() == rSize) { "size mismatch" }
    check(restored.contentEquals(store.read(inputName))) { "content mismatch" }
    "$compressedName : ${compressed.size} -> ${rSize.toInt()}"
}
