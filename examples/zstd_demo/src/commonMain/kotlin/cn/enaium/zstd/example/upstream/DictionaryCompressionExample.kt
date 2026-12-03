package cn.enaium.zstd.example.upstream

import cn.enaium.zstd.Zstd
import cn.enaium.zstd.ZstdCompressionContext
import cn.enaium.zstd.ZstdCompressionDictionary
import cn.enaium.zstd.example.DemoResult

/** Port of zstd examples/dictionary_compression.c. */
internal fun dictionaryCompressionExample(
    store: MemoryFileStore,
    inputName: String,
    outputName: String,
    dictionaryName: String,
): DemoResult = upstreamExample("dictionary_compression") {
    val data = store.read(inputName)
    val dict = store.read(dictionaryName)
    val cdict = ZstdCompressionDictionary(dict, level = 3)
    try {
        val cctx = ZstdCompressionContext()
        try {
            val compressed = cctx.compressUsingCDict(data, cdict)
            store.write(outputName, compressed)
            val dictId = Zstd.dictIdFromFrame(compressed)
            "$inputName : ${data.size} -> ${compressed.size} - $outputName (dictId=$dictId)"
        } finally {
            cctx.close()
        }
    } finally {
        cdict.close()
    }
}
