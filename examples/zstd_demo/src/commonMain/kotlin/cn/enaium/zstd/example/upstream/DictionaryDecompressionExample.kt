package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdDecompressionContext
import cn.enaium.zstd.ZstdDecompressionDictionary
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/dictionary_decompression.c. */
internal fun dictionaryDecompressionExample(
    store: MemoryFileStore,
    inputName: String,
    compressedName: String,
    dictionaryName: String,
): DemoResult = upstreamExample("dictionary_decompression") {
    val compressed = store.read(compressedName)
    val dict = store.read(dictionaryName)
    val ddict = ZstdDecompressionDictionary(dict)
    try {
        val rSize = Zstd.frameContentSize(compressed)
        check(rSize != Zstd.CONTENTSIZE_ERROR) { "$compressedName: not compressed by zstd" }
        check(rSize != Zstd.CONTENTSIZE_UNKNOWN) { "$compressedName: original size unknown" }
        val expectedDictId = ddict.dictId
        val actualDictId = Zstd.dictIdFromFrame(compressed)
        check(actualDictId == expectedDictId) {
            "DictID mismatch: expected $expectedDictId got $actualDictId"
        }
        val dctx = ZstdDecompressionContext()
        try {
            val restored = dctx.decompressUsingDDict(compressed, ddict, rSize.toInt())
            check(restored.size.toLong() == rSize) { "size mismatch" }
            check(restored.contentEquals(store.read(inputName))) { "content mismatch" }
            "$compressedName : ${compressed.size} -> ${rSize.toInt()} (dictId=$actualDictId)"
        } finally {
            dctx.close()
        }
    } finally {
        ddict.close()
    }
}
