package cn.enaium.zstd

/**
 * JNI bridge for the JVM/Android targets. Every `external fun` maps 1:1 to a
 * `Java_cn_enaium_zstd_Jni_<name>` function in `jni/zstd_jni.c`.
 *
 * All members are public so their JVM names are not mangled.
 */
internal object Jni {

    init {
        NativeLoader.load()
    }

    external fun versionNumber(): Int
    external fun versionString(): String
    external fun minCLevel(): Int
    external fun maxCLevel(): Int
    external fun defaultCLevel(): Int
    external fun cStreamInSize(): Int
    external fun cStreamOutSize(): Int
    external fun dStreamInSize(): Int
    external fun dStreamOutSize(): Int
    external fun compressBound(sourceSize: Int): Int
    external fun errorName(errorCode: Int): String

    external fun compress(dst: ByteArray, source: ByteArray, level: Int): Int
    external fun decompress(dst: ByteArray, source: ByteArray): Int
    external fun compressUsingDict(
        dst: ByteArray,
        source: ByteArray,
        dict: ByteArray,
        level: Int,
    ): Int
    external fun decompressUsingDict(dst: ByteArray, source: ByteArray, dict: ByteArray): Int

    external fun frameContentSize(source: ByteArray): Long
    external fun findFrameCompressedSize(source: ByteArray): Int
    external fun dictIdFromFrame(source: ByteArray): Int
    external fun dictIdFromDictionary(dict: ByteArray): Int

    external fun createCCtx(): Long
    external fun freeCCtx(handle: Long)
    external fun cctxSetParameter(handle: Long, parameter: Int, value: Int): Int
    external fun cctxSetPledgedSourceSize(handle: Long, size: Long): Int
    external fun cctxReset(handle: Long, directive: Int): Int
    external fun cctxLoadDictionary(handle: Long, dict: ByteArray): Int
    external fun cctxRefCDict(handle: Long, cdict: Long): Int
    external fun cctxCompress2(dst: ByteArray, handle: Long, source: ByteArray): Int
    external fun cctxMemoryUsage(handle: Long): Long
    external fun cctxCompressStream(
        dst: ByteArray,
        handle: Long,
        source: ByteArray,
        srcOffset: Int,
        srcSize: Int,
        endOp: Int,
        result: IntArray,
    ): Int

    external fun createDCtx(): Long
    external fun freeDCtx(handle: Long)
    external fun dctxSetParameter(handle: Long, parameter: Int, value: Int): Int
    external fun dctxReset(handle: Long, directive: Int): Int
    external fun dctxLoadDictionary(handle: Long, dict: ByteArray): Int
    external fun dctxRefDDict(handle: Long, ddict: Long): Int
    external fun dctxDecompressDCtx(dst: ByteArray, handle: Long, source: ByteArray): Int
    external fun dctxMemoryUsage(handle: Long): Long
    external fun dctxDecompressStream(
        dst: ByteArray,
        handle: Long,
        source: ByteArray,
        srcOffset: Int,
        srcSize: Int,
        result: IntArray,
    ): Int

    external fun createCDict(dict: ByteArray, level: Int): Long
    external fun freeCDict(handle: Long)
    external fun createDDict(dict: ByteArray): Long
    external fun freeDDict(handle: Long)
    external fun compressUsingCDict(
        dst: ByteArray,
        handle: Long,
        source: ByteArray,
        cdict: Long,
    ): Int
    external fun decompressUsingDDict(
        dst: ByteArray,
        handle: Long,
        source: ByteArray,
        ddict: Long,
    ): Int
    external fun dictIdFromCDict(handle: Long): Int
    external fun dictIdFromDDict(handle: Long): Int

    external fun estimateCompressionMemory(level: Int, windowLog: Int): Long
    external fun estimateDecompressionMemory(frame: ByteArray): Long

    external fun createThreadPool(numThreads: Int): Long
    external fun freeThreadPool(pool: Long)
    external fun cctxRefThreadPool(handle: Long, pool: Long): Int
}
