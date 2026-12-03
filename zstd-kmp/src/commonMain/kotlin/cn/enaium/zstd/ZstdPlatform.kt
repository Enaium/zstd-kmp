package cn.enaium.zstd

/**
 * Result of one buffered streaming step.
 *
 * @property data decompressed/compressed bytes produced by the step
 * @property hint the raw `size_t` hint returned by zstd. `0` means the frame
 *   is finished (compression with [ZstdEndDirective.END], or decompression).
 * @property consumed number of source bytes consumed by the step
 */
class ZstdStreamChunk(
    val data: ByteArray,
    val hint: Long,
    val consumed: Int,
)

/**
 * Platform bridge. Every implementation normalizes zstd's `size_t` error
 * results to `-ZSTD_ErrorCode` and throws [ZstdException] for public
 * operations that cannot return a status.
 */
internal expect object ZstdPlatform {
    val versionNumber: Int
    val versionString: String
    val minCompressionLevel: Int
    val maxCompressionLevel: Int
    val defaultCompressionLevel: Int

    val cStreamInSize: Int
    val cStreamOutSize: Int
    val dStreamInSize: Int
    val dStreamOutSize: Int

    fun compressBound(sourceSize: Int): Int

    fun compress(source: ByteArray, level: Int): ByteArray
    fun decompress(source: ByteArray, capacity: Int): ByteArray

    fun compressUsingDict(source: ByteArray, dict: ByteArray, level: Int): ByteArray
    fun decompressUsingDict(source: ByteArray, dict: ByteArray, capacity: Int): ByteArray

    fun frameContentSize(source: ByteArray): Long
    fun findFrameCompressedSize(source: ByteArray): Int
    fun dictIdFromFrame(source: ByteArray): Int
    fun dictIdFromDictionary(dict: ByteArray): Int

    fun errorName(errorCode: Int): String

    // ---- compression contexts ----
    fun createCCtx(): ZstdCCtxHandle
    fun freeCCtx(handle: ZstdCCtxHandle)
    fun cctxSetParameter(handle: ZstdCCtxHandle, parameter: Int, value: Int)
    fun cctxSetPledgedSourceSize(handle: ZstdCCtxHandle, size: Long)
    fun cctxReset(handle: ZstdCCtxHandle, directive: Int)
    fun cctxLoadDictionary(handle: ZstdCCtxHandle, dict: ByteArray)
    fun cctxRefCDict(handle: ZstdCCtxHandle, cdict: ZstdCDictHandle)
    fun cctxCompress2(handle: ZstdCCtxHandle, source: ByteArray, capacity: Int): ByteArray
    fun cctxMemoryUsage(handle: ZstdCCtxHandle): Long
    fun cctxCompressStream(
        handle: ZstdCCtxHandle,
        source: ByteArray,
        endOp: Int,
        outputChunkSize: Int,
    ): ZstdStreamChunk

    // ---- decompression contexts ----
    fun createDCtx(): ZstdDCtxHandle
    fun freeDCtx(handle: ZstdDCtxHandle)
    fun dctxSetParameter(handle: ZstdDCtxHandle, parameter: Int, value: Int)
    fun dctxReset(handle: ZstdDCtxHandle, directive: Int)
    fun dctxLoadDictionary(handle: ZstdDCtxHandle, dict: ByteArray)
    fun dctxRefDDict(handle: ZstdDCtxHandle, ddict: ZstdDDictHandle)
    fun dctxDecompressDCtx(handle: ZstdDCtxHandle, source: ByteArray, capacity: Int): ByteArray
    fun dctxMemoryUsage(handle: ZstdDCtxHandle): Long
    fun dctxDecompressStream(
        handle: ZstdDCtxHandle,
        source: ByteArray,
        outputChunkSize: Int,
    ): ZstdStreamChunk

    // ---- dictionaries ----
    fun createCDict(dict: ByteArray, level: Int): ZstdCDictHandle
    fun freeCDict(handle: ZstdCDictHandle)
    fun createDDict(dict: ByteArray): ZstdDDictHandle
    fun freeDDict(handle: ZstdDDictHandle)
    fun compressUsingCDict(handle: ZstdCCtxHandle, source: ByteArray, cdict: ZstdCDictHandle): ByteArray
    fun decompressUsingDDict(handle: ZstdDCtxHandle, source: ByteArray, ddict: ZstdDDictHandle, capacity: Int): ByteArray
    fun dictIdFromCDict(handle: ZstdCDictHandle): Int
    fun dictIdFromDDict(handle: ZstdDDictHandle): Int

    // ---- memory estimation (ZSTD_sizeof_* / ZSTD_estimate*Size*) ----
    fun estimateCompressionMemory(level: Int, windowLog: Int): Long
    fun estimateDecompressionMemory(frame: ByteArray): Long

    // ---- multithreading ----
    val threadPoolSupported: Boolean
    fun createThreadPool(numThreads: Int): ZstdThreadPoolHandle
    fun freeThreadPool(handle: ZstdThreadPoolHandle)
    fun cctxRefThreadPool(handle: ZstdCCtxHandle, pool: ZstdThreadPoolHandle)
}
