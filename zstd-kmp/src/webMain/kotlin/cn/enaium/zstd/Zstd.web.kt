@file:OptIn(ExperimentalJsExport::class)

package cn.enaium.zstd

import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray
import org.khronos.webgl.toInt8Array
import kotlin.js.ExperimentalJsExport

/*
 * Declarations for the zstd_kmp_glue.js globals. The host page initializes
 * the Emscripten module with initZstdKmp() from the @enaium/zstd-kmp npm
 * package before starting the Kotlin module.
 */

internal external fun zstdKmp_versionNumber(): Int
internal external fun zstdKmp_versionString(): String
internal external fun zstdKmp_minCLevel(): Int
internal external fun zstdKmp_maxCLevel(): Int
internal external fun zstdKmp_defaultCLevel(): Int
internal external fun zstdKmp_cStreamInSize(): Int
internal external fun zstdKmp_cStreamOutSize(): Int
internal external fun zstdKmp_dStreamInSize(): Int
internal external fun zstdKmp_dStreamOutSize(): Int
internal external fun zstdKmp_compressBound(size: Int): Int
internal external fun zstdKmp_errorName(code: Int): String
internal external fun zstdKmp_takeError(): Int
internal external fun zstdKmp_lastHint(): Int

internal external fun zstdKmp_compress(src: Int8Array, level: Int): Int8Array
internal external fun zstdKmp_decompress(src: Int8Array, capacity: Int): Int8Array
internal external fun zstdKmp_compressUsingDict(src: Int8Array, dict: Int8Array, level: Int): Int8Array
internal external fun zstdKmp_decompressUsingDict(src: Int8Array, dict: Int8Array, capacity: Int): Int8Array

internal external fun zstdKmp_frameContentSize(src: Int8Array): Double
internal external fun zstdKmp_findFrameCompressedSize(src: Int8Array): Int
internal external fun zstdKmp_dictIdFromFrame(src: Int8Array): Int
internal external fun zstdKmp_dictIdFromDictionary(dict: Int8Array): Int

internal external fun zstdKmp_createCCtx(): Int
internal external fun zstdKmp_freeCCtx(handle: Int)
internal external fun zstdKmp_cctxSetParameter(handle: Int, parameter: Int, value: Int): Int
internal external fun zstdKmp_cctxSetPledgedSourceSize(handle: Int, low: Int, high: Int): Int
internal external fun zstdKmp_cctxReset(handle: Int, directive: Int): Int
internal external fun zstdKmp_cctxLoadDictionary(handle: Int, dict: Int8Array): Int
internal external fun zstdKmp_cctxRefCDict(handle: Int, cdict: Int): Int
internal external fun zstdKmp_cctxCompress2(handle: Int, src: Int8Array, capacity: Int): Int8Array
internal external fun zstdKmp_cctxCompressStream(
    handle: Int,
    src: Int8Array,
    endOp: Int,
    outputChunkSize: Int,
): Int8Array

internal external fun zstdKmp_createDCtx(): Int
internal external fun zstdKmp_freeDCtx(handle: Int)
internal external fun zstdKmp_dctxSetParameter(handle: Int, parameter: Int, value: Int): Int
internal external fun zstdKmp_dctxReset(handle: Int, directive: Int): Int
internal external fun zstdKmp_dctxLoadDictionary(handle: Int, dict: Int8Array): Int
internal external fun zstdKmp_dctxRefDDict(handle: Int, ddict: Int): Int
internal external fun zstdKmp_dctxDecompressDCtx(handle: Int, src: Int8Array, capacity: Int): Int8Array
internal external fun zstdKmp_dctxDecompressStream(
    handle: Int,
    src: Int8Array,
    outputChunkSize: Int,
): Int8Array

internal external fun zstdKmp_createCDict(dict: Int8Array, level: Int): Int
internal external fun zstdKmp_freeCDict(handle: Int)
internal external fun zstdKmp_createDDict(dict: Int8Array): Int
internal external fun zstdKmp_freeDDict(handle: Int)
internal external fun zstdKmp_compressUsingCDict(
    cctx: Int,
    src: Int8Array,
    cdict: Int,
    capacity: Int,
): Int8Array
internal external fun zstdKmp_decompressUsingDDict(
    dctx: Int,
    src: Int8Array,
    ddict: Int,
    capacity: Int,
): Int8Array
internal external fun zstdKmp_dictIdFromCDict(handle: Int): Int
internal external fun zstdKmp_dictIdFromDDict(handle: Int): Int
internal external fun zstdKmp_cctxMemoryUsage(handle: Int): Double
internal external fun zstdKmp_dctxMemoryUsage(handle: Int): Double
internal external fun zstdKmp_estimateCompressionMemory(level: Int, windowLog: Int): Double
internal external fun zstdKmp_estimateDecompressionMemory(frame: Int8Array): Double

internal actual class ZstdCCtxHandle internal constructor(internal val handle: Int)
internal actual class ZstdDCtxHandle internal constructor(internal val handle: Int)
internal actual class ZstdCDictHandle internal constructor(internal val handle: Int)
internal actual class ZstdDDictHandle internal constructor(internal val handle: Int)
internal actual class ZstdThreadPoolHandle internal constructor()

private fun checkStatus(status: Int) {
    if (status < 0) fail(-status)
}

private fun takeResult(result: Int8Array): ByteArray {
    val error = zstdKmp_takeError()
    if (error != 0) fail(-error)
    return result.toByteArray()
}

internal actual object ZstdPlatform {
    actual val versionNumber: Int get() = zstdKmp_versionNumber()
    actual val versionString: String get() = zstdKmp_versionString()
    actual val minCompressionLevel: Int get() = zstdKmp_minCLevel()
    actual val maxCompressionLevel: Int get() = zstdKmp_maxCLevel()
    actual val defaultCompressionLevel: Int get() = zstdKmp_defaultCLevel()

    actual val cStreamInSize: Int get() = zstdKmp_cStreamInSize()
    actual val cStreamOutSize: Int get() = zstdKmp_cStreamOutSize()
    actual val dStreamInSize: Int get() = zstdKmp_dStreamInSize()
    actual val dStreamOutSize: Int get() = zstdKmp_dStreamOutSize()

    actual fun compressBound(sourceSize: Int): Int {
        val result = zstdKmp_compressBound(sourceSize)
        if (result < 0) fail(-result)
        return result
    }

    actual fun compress(source: ByteArray, level: Int): ByteArray =
        takeResult(zstdKmp_compress(source.toInt8Array(), level))

    actual fun decompress(source: ByteArray, capacity: Int): ByteArray =
        takeResult(zstdKmp_decompress(source.toInt8Array(), capacity))

    actual fun compressUsingDict(source: ByteArray, dict: ByteArray, level: Int): ByteArray =
        takeResult(zstdKmp_compressUsingDict(source.toInt8Array(), dict.toInt8Array(), level))

    actual fun decompressUsingDict(source: ByteArray, dict: ByteArray, capacity: Int): ByteArray =
        takeResult(
            zstdKmp_decompressUsingDict(source.toInt8Array(), dict.toInt8Array(), capacity),
        )

    actual fun frameContentSize(source: ByteArray): Long =
        zstdKmp_frameContentSize(source.toInt8Array()).toLong()

    actual fun findFrameCompressedSize(source: ByteArray): Int {
        val result = zstdKmp_findFrameCompressedSize(source.toInt8Array())
        if (result < 0) fail(-result)
        return result
    }

    actual fun dictIdFromFrame(source: ByteArray): Int =
        zstdKmp_dictIdFromFrame(source.toInt8Array())

    actual fun dictIdFromDictionary(dict: ByteArray): Int =
        zstdKmp_dictIdFromDictionary(dict.toInt8Array())

    actual fun errorName(errorCode: Int): String = zstdKmp_errorName(errorCode)

    actual fun createCCtx(): ZstdCCtxHandle {
        val handle = zstdKmp_createCCtx()
        if (handle == 0) throw IllegalStateException("zstd: failed to allocate CCtx")
        return ZstdCCtxHandle(handle)
    }

    actual fun freeCCtx(handle: ZstdCCtxHandle) = zstdKmp_freeCCtx(handle.handle)

    actual fun cctxSetParameter(handle: ZstdCCtxHandle, parameter: Int, value: Int) {
        checkStatus(zstdKmp_cctxSetParameter(handle.handle, parameter, value))
    }

    actual fun cctxSetPledgedSourceSize(handle: ZstdCCtxHandle, size: Long) {
        checkStatus(
            zstdKmp_cctxSetPledgedSourceSize(
                handle.handle,
                size.toInt(),
                (size ushr 32).toInt(),
            ),
        )
    }

    actual fun cctxReset(handle: ZstdCCtxHandle, directive: Int) {
        checkStatus(zstdKmp_cctxReset(handle.handle, directive))
    }

    actual fun cctxLoadDictionary(handle: ZstdCCtxHandle, dict: ByteArray) {
        checkStatus(zstdKmp_cctxLoadDictionary(handle.handle, dict.toInt8Array()))
    }

    actual fun cctxRefCDict(handle: ZstdCCtxHandle, cdict: ZstdCDictHandle) {
        checkStatus(zstdKmp_cctxRefCDict(handle.handle, cdict.handle))
    }

    actual fun cctxCompress2(handle: ZstdCCtxHandle, source: ByteArray, capacity: Int): ByteArray =
        takeResult(zstdKmp_cctxCompress2(handle.handle, source.toInt8Array(), capacity))

    actual fun cctxMemoryUsage(handle: ZstdCCtxHandle): Long =
        zstdKmp_cctxMemoryUsage(handle.handle).toLong()

    actual fun cctxCompressStream(
        handle: ZstdCCtxHandle,
        source: ByteArray,
        endOp: Int,
        outputChunkSize: Int,
    ): ZstdStreamChunk {
        val data = takeResult(
            zstdKmp_cctxCompressStream(handle.handle, source.toInt8Array(), endOp, outputChunkSize),
        )
        return ZstdStreamChunk(data, zstdKmp_lastHint().toLong(), source.size)
    }

    actual fun createDCtx(): ZstdDCtxHandle {
        val handle = zstdKmp_createDCtx()
        if (handle == 0) throw IllegalStateException("zstd: failed to allocate DCtx")
        return ZstdDCtxHandle(handle)
    }

    actual fun freeDCtx(handle: ZstdDCtxHandle) = zstdKmp_freeDCtx(handle.handle)

    actual fun dctxSetParameter(handle: ZstdDCtxHandle, parameter: Int, value: Int) {
        checkStatus(zstdKmp_dctxSetParameter(handle.handle, parameter, value))
    }

    actual fun dctxReset(handle: ZstdDCtxHandle, directive: Int) {
        checkStatus(zstdKmp_dctxReset(handle.handle, directive))
    }

    actual fun dctxLoadDictionary(handle: ZstdDCtxHandle, dict: ByteArray) {
        checkStatus(zstdKmp_dctxLoadDictionary(handle.handle, dict.toInt8Array()))
    }

    actual fun dctxRefDDict(handle: ZstdDCtxHandle, ddict: ZstdDDictHandle) {
        checkStatus(zstdKmp_dctxRefDDict(handle.handle, ddict.handle))
    }

    actual fun dctxDecompressDCtx(handle: ZstdDCtxHandle, source: ByteArray, capacity: Int): ByteArray =
        takeResult(zstdKmp_dctxDecompressDCtx(handle.handle, source.toInt8Array(), capacity))

    actual fun dctxMemoryUsage(handle: ZstdDCtxHandle): Long =
        zstdKmp_dctxMemoryUsage(handle.handle).toLong()

    actual fun dctxDecompressStream(
        handle: ZstdDCtxHandle,
        source: ByteArray,
        outputChunkSize: Int,
    ): ZstdStreamChunk {
        val data = takeResult(
            zstdKmp_dctxDecompressStream(handle.handle, source.toInt8Array(), outputChunkSize),
        )
        return ZstdStreamChunk(data, zstdKmp_lastHint().toLong(), source.size)
    }

    actual fun createCDict(dict: ByteArray, level: Int): ZstdCDictHandle {
        val handle = zstdKmp_createCDict(dict.toInt8Array(), level)
        if (handle == 0) throw IllegalStateException("zstd: failed to allocate CDict")
        return ZstdCDictHandle(handle)
    }

    actual fun freeCDict(handle: ZstdCDictHandle) = zstdKmp_freeCDict(handle.handle)

    actual fun createDDict(dict: ByteArray): ZstdDDictHandle {
        val handle = zstdKmp_createDDict(dict.toInt8Array())
        if (handle == 0) throw IllegalStateException("zstd: failed to allocate DDict")
        return ZstdDDictHandle(handle)
    }

    actual fun freeDDict(handle: ZstdDDictHandle) = zstdKmp_freeDDict(handle.handle)

    actual fun compressUsingCDict(
        handle: ZstdCCtxHandle,
        source: ByteArray,
        cdict: ZstdCDictHandle,
    ): ByteArray = takeResult(
        zstdKmp_compressUsingCDict(
            handle.handle,
            source.toInt8Array(),
            cdict.handle,
            compressBound(source.size),
        ),
    )

    actual fun decompressUsingDDict(
        handle: ZstdDCtxHandle,
        source: ByteArray,
        ddict: ZstdDDictHandle,
        capacity: Int,
    ): ByteArray = takeResult(
        zstdKmp_decompressUsingDDict(
            handle.handle,
            source.toInt8Array(),
            ddict.handle,
            capacity,
        ),
    )

    actual fun dictIdFromCDict(handle: ZstdCDictHandle): Int =
        zstdKmp_dictIdFromCDict(handle.handle)

    actual fun dictIdFromDDict(handle: ZstdDDictHandle): Int =
        zstdKmp_dictIdFromDDict(handle.handle)

    actual fun estimateCompressionMemory(level: Int, windowLog: Int): Long {
        val result = zstdKmp_estimateCompressionMemory(level, windowLog)
        if (result < 0) fail(-result.toInt())
        return result.toLong()
    }

    actual fun estimateDecompressionMemory(frame: ByteArray): Long {
        val result = zstdKmp_estimateDecompressionMemory(frame.toInt8Array())
        if (result < 0) fail(-result.toInt())
        return result.toLong()
    }

    actual val threadPoolSupported: Boolean get() = false

    actual fun createThreadPool(numThreads: Int): ZstdThreadPoolHandle {
        throw UnsupportedOperationException("zstd-kmp wasm build is single-threaded")
    }

    actual fun freeThreadPool(handle: ZstdThreadPoolHandle) = Unit

    actual fun cctxRefThreadPool(handle: ZstdCCtxHandle, pool: ZstdThreadPoolHandle): Unit {
        throw UnsupportedOperationException("zstd-kmp wasm build is single-threaded")
    }
}
