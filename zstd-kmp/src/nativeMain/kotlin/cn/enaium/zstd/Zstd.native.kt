@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package cn.enaium.zstd

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import zstd.ZSTD_CCtx
import zstd.ZSTD_CCtx_refThreadPool
import zstd.ZSTD_CCtxParams_setParameter
import zstd.ZSTD_CCtx_params
import zstd.ZSTD_CCtx_loadDictionary
import zstd.ZSTD_CCtx_refCDict
import zstd.ZSTD_CCtx_reset
import zstd.ZSTD_CCtx_setParameter
import zstd.ZSTD_CCtx_setPledgedSrcSize
import zstd.ZSTD_CDict
import zstd.ZSTD_CStreamInSize
import zstd.ZSTD_CStreamOutSize
import zstd.ZSTD_DCtx
import zstd.ZSTD_DCtx_loadDictionary
import zstd.ZSTD_DCtx_refDDict
import zstd.ZSTD_DCtx_reset
import zstd.ZSTD_DCtx_setParameter
import zstd.ZSTD_DDict
import zstd.ZSTD_DStreamInSize
import zstd.ZSTD_DStreamOutSize
import zstd.ZSTD_compress
import zstd.ZSTD_compress2
import zstd.ZSTD_compressBound
import zstd.ZSTD_compressStream2
import zstd.ZSTD_compress_usingCDict
import zstd.ZSTD_compress_usingDict
import zstd.ZSTD_createCCtx
import zstd.ZSTD_createCCtxParams
import zstd.ZSTD_createThreadPool
import zstd.ZSTD_createCDict
import zstd.ZSTD_createDCtx
import zstd.ZSTD_createDDict
import zstd.ZSTD_decompress
import zstd.ZSTD_decompressDCtx
import zstd.ZSTD_decompressStream
import zstd.ZSTD_decompress_usingDDict
import zstd.ZSTD_decompress_usingDict
import zstd.ZSTD_defaultCLevel
import zstd.ZSTD_estimateCStreamSize_usingCCtxParams
import zstd.ZSTD_estimateDStreamSize_fromFrame
import zstd.ZSTD_findFrameCompressedSize
import zstd.ZSTD_freeCCtx
import zstd.ZSTD_freeCCtxParams
import zstd.ZSTD_freeThreadPool
import zstd.ZSTD_freeCDict
import zstd.ZSTD_freeDCtx
import zstd.ZSTD_freeDDict
import zstd.ZSTD_getDictID_fromCDict
import zstd.ZSTD_getDictID_fromDDict
import zstd.ZSTD_getDictID_fromDict
import zstd.ZSTD_getDictID_fromFrame
import zstd.ZSTD_getErrorCode
import zstd.ZSTD_getErrorString
import zstd.ZSTD_getFrameContentSize
import zstd.ZSTD_inBuffer
import zstd.ZSTD_isError
import zstd.ZSTD_maxCLevel
import zstd.ZSTD_minCLevel
import zstd.ZSTD_sizeof_CStream
import zstd.ZSTD_sizeof_DStream
import zstd.ZSTD_threadPool
import zstd.ZSTD_outBuffer
import zstd.ZSTD_versionNumber
import zstd.ZSTD_versionString

internal actual class ZstdCCtxHandle internal constructor(internal val ptr: CPointer<ZSTD_CCtx>)
internal actual class ZstdDCtxHandle internal constructor(internal val ptr: CPointer<ZSTD_DCtx>)
internal actual class ZstdCDictHandle internal constructor(internal val ptr: CPointer<ZSTD_CDict>)
internal actual class ZstdDDictHandle internal constructor(internal val ptr: CPointer<ZSTD_DDict>)
internal actual class ZstdThreadPoolHandle internal constructor(internal val ptr: CPointer<ZSTD_threadPool>)

private inline fun <T> withPinnedSource(bytes: ByteArray, block: (CPointer<ByteVar>?) -> T): T =
    if (bytes.isEmpty()) block(null) else bytes.usePinned { block(it.addressOf(0)) }

private inline fun <T> ByteArray.withDstPointer(block: (CPointer<ByteVar>) -> T): T {
    val array = if (isEmpty()) ByteArray(1) else this
    return array.usePinned { block(it.addressOf(0)) }
}

private fun check(raw: ULong): Int {
    if (ZSTD_isError(raw.convert()) != 0u) fail(ZSTD_getErrorCode(raw.convert()).toInt())
    return raw.toInt()
}

private fun check(raw: UInt): Int {
    if (ZSTD_isError(raw.convert()) != 0u) fail(ZSTD_getErrorCode(raw.convert()).toInt())
    return raw.toInt()
}

private fun checkLong(raw: ULong): Long {
    if (ZSTD_isError(raw.convert()) != 0u) fail(ZSTD_getErrorCode(raw.convert()).toInt())
    return raw.toLong()
}

private fun checkLong(raw: UInt): Long {
    if (ZSTD_isError(raw.convert()) != 0u) fail(ZSTD_getErrorCode(raw.convert()).toInt())
    return raw.toLong()
}

internal actual object ZstdPlatform {
    actual val versionNumber: Int get() = ZSTD_versionNumber().toInt()
    actual val versionString: String get() = ZSTD_versionString()?.toKString() ?: ""
    actual val minCompressionLevel: Int get() = ZSTD_minCLevel()
    actual val maxCompressionLevel: Int get() = ZSTD_maxCLevel()
    actual val defaultCompressionLevel: Int get() = ZSTD_defaultCLevel()

    actual val cStreamInSize: Int get() = ZSTD_CStreamInSize().toInt()
    actual val cStreamOutSize: Int get() = ZSTD_CStreamOutSize().toInt()
    actual val dStreamInSize: Int get() = ZSTD_DStreamInSize().toInt()
    actual val dStreamOutSize: Int get() = ZSTD_DStreamOutSize().toInt()

    actual fun compressBound(sourceSize: Int): Int =
        check(ZSTD_compressBound(sourceSize.convert()))

    actual fun compress(source: ByteArray, level: Int): ByteArray {
        val capacity = compressBound(source.size)
        val dst = ByteArray(capacity)
        val written = dst.withDstPointer { d ->
            withPinnedSource(source) { s ->
                check(ZSTD_compress(d, capacity.convert(), s, source.size.convert(), level))
            }
        }
        return dst.copyOf(written)
    }

    actual fun decompress(source: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val written = dst.withDstPointer { d ->
            withPinnedSource(source) { s ->
                check(ZSTD_decompress(d, capacity.convert(), s, source.size.convert()))
            }
        }
        return dst.copyOf(written)
    }

    actual fun compressUsingDict(source: ByteArray, dict: ByteArray, level: Int): ByteArray {
        val capacity = compressBound(source.size)
        val dst = ByteArray(capacity)
        val cctx = ZstdCCtxHandle(
            ZSTD_createCCtx() ?: throw OutOfMemoryError("zstd: failed to allocate CCtx"),
        )
        try {
            val written = dst.withDstPointer { d ->
                withPinnedSource(source) { s ->
                    withPinnedSource(dict) { dictPtr ->
                        check(
                            ZSTD_compress_usingDict(
                                cctx.ptr, d, capacity.convert(), s, source.size.convert(),
                                dictPtr, dict.size.convert(), level,
                            ),
                        )
                    }
                }
            }
            return dst.copyOf(written)
        } finally {
            ZSTD_freeCCtx(cctx.ptr)
        }
    }

    actual fun decompressUsingDict(source: ByteArray, dict: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val dctx = ZstdDCtxHandle(
            ZSTD_createDCtx() ?: throw OutOfMemoryError("zstd: failed to allocate DCtx"),
        )
        try {
            val written = dst.withDstPointer { d ->
                withPinnedSource(source) { s ->
                    withPinnedSource(dict) { dictPtr ->
                        check(
                            ZSTD_decompress_usingDict(
                                dctx.ptr, d, capacity.convert(), s, source.size.convert(),
                                dictPtr, dict.size.convert(),
                            ),
                        )
                    }
                }
            }
            return dst.copyOf(written)
        } finally {
            ZSTD_freeDCtx(dctx.ptr)
        }
    }

    actual fun frameContentSize(source: ByteArray): Long =
        withPinnedSource(source) { s ->
            ZSTD_getFrameContentSize(s, source.size.convert()).toLong()
        }

    actual fun findFrameCompressedSize(source: ByteArray): Int =
        check(
            withPinnedSource(source) { s ->
                ZSTD_findFrameCompressedSize(s, source.size.convert())
            },
        )

    actual fun dictIdFromFrame(source: ByteArray): Int =
        withPinnedSource(source) { s ->
            ZSTD_getDictID_fromFrame(s, source.size.convert()).toInt()
        }

    actual fun dictIdFromDictionary(dict: ByteArray): Int =
        withPinnedSource(dict) { d ->
            ZSTD_getDictID_fromDict(d, dict.size.convert()).toInt()
        }

    actual fun errorName(errorCode: Int): String =
        ZSTD_getErrorString(errorCode.toUInt())?.toKString() ?: "Unknown error code"

    actual fun createCCtx(): ZstdCCtxHandle =
        ZstdCCtxHandle(ZSTD_createCCtx() ?: throw OutOfMemoryError("zstd: failed to allocate CCtx"))

    actual fun freeCCtx(handle: ZstdCCtxHandle) {
        ZSTD_freeCCtx(handle.ptr)
    }

    actual fun cctxSetParameter(handle: ZstdCCtxHandle, parameter: Int, value: Int) {
        check(ZSTD_CCtx_setParameter(handle.ptr, parameter.toUInt(), value))
    }

    actual fun cctxSetPledgedSourceSize(handle: ZstdCCtxHandle, size: Long) {
        check(ZSTD_CCtx_setPledgedSrcSize(handle.ptr, size.toULong()))
    }

    actual fun cctxReset(handle: ZstdCCtxHandle, directive: Int) {
        check(ZSTD_CCtx_reset(handle.ptr, directive.toUInt()))
    }

    actual fun cctxLoadDictionary(handle: ZstdCCtxHandle, dict: ByteArray) {
        check(
            withPinnedSource(dict) { d ->
                ZSTD_CCtx_loadDictionary(handle.ptr, d, dict.size.convert())
            },
        )
    }

    actual fun cctxRefCDict(handle: ZstdCCtxHandle, cdict: ZstdCDictHandle) {
        check(ZSTD_CCtx_refCDict(handle.ptr, cdict.ptr))
    }

    actual fun cctxCompress2(handle: ZstdCCtxHandle, source: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val written = dst.withDstPointer { d ->
            withPinnedSource(source) { s ->
                check(ZSTD_compress2(handle.ptr, d, capacity.convert(), s, source.size.convert()))
            }
        }
        return dst.copyOf(written)
    }

    actual fun cctxMemoryUsage(handle: ZstdCCtxHandle): Long =
        ZSTD_sizeof_CStream(handle.ptr).toLong()

    actual fun cctxCompressStream(
        handle: ZstdCCtxHandle,
        source: ByteArray,
        endOp: Int,
        outputChunkSize: Int,
    ): ZstdStreamChunk {
        val sink = ByteArraySink()
        var inputPos = 0
        var produced = 0
        var hint = 0L
        val terminal = endOp == ZstdEndDirective.FLUSH.value || endOp == ZstdEndDirective.END.value
        do {
            val dst = ByteArray(outputChunkSize)
            val step = dst.usePinned { d ->
                withPinnedSource(source) { s ->
                    memScoped {
                        val outBuf = alloc<ZSTD_outBuffer>()
                        outBuf.dst = d.addressOf(0)
                        outBuf.size = outputChunkSize.convert()
                        outBuf.pos = 0.convert()
                        val inBuf = alloc<ZSTD_inBuffer>()
                        inBuf.src = s
                        inBuf.size = source.size.convert()
                        inBuf.pos = inputPos.convert()
                        val raw = ZSTD_compressStream2(handle.ptr, outBuf.ptr, inBuf.ptr, endOp.toUInt())
                        if (ZSTD_isError(raw) != 0u) fail(ZSTD_getErrorCode(raw).toInt())
                        hint = raw.toLong()
                        produced = outBuf.pos.toInt()
                        inputPos = inBuf.pos.toInt()
                        produced
                    }
                }
            }
            if (step > 0) sink.append(dst, 0, step)
        } while (
            inputPos < source.size ||
            (terminal && hint != 0L) ||
            (!terminal && produced == outputChunkSize)
        )
        return ZstdStreamChunk(sink.toByteArray(), hint, inputPos)
    }

    actual fun createDCtx(): ZstdDCtxHandle =
        ZstdDCtxHandle(ZSTD_createDCtx() ?: throw OutOfMemoryError("zstd: failed to allocate DCtx"))

    actual fun freeDCtx(handle: ZstdDCtxHandle) {
        ZSTD_freeDCtx(handle.ptr)
    }

    actual fun dctxSetParameter(handle: ZstdDCtxHandle, parameter: Int, value: Int) {
        check(ZSTD_DCtx_setParameter(handle.ptr, parameter.toUInt(), value))
    }

    actual fun dctxReset(handle: ZstdDCtxHandle, directive: Int) {
        check(ZSTD_DCtx_reset(handle.ptr, directive.toUInt()))
    }

    actual fun dctxLoadDictionary(handle: ZstdDCtxHandle, dict: ByteArray) {
        check(
            withPinnedSource(dict) { d ->
                ZSTD_DCtx_loadDictionary(handle.ptr, d, dict.size.convert())
            },
        )
    }

    actual fun dctxRefDDict(handle: ZstdDCtxHandle, ddict: ZstdDDictHandle) {
        check(ZSTD_DCtx_refDDict(handle.ptr, ddict.ptr))
    }

    actual fun dctxDecompressDCtx(handle: ZstdDCtxHandle, source: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val written = dst.withDstPointer { d ->
            withPinnedSource(source) { s ->
                check(ZSTD_decompressDCtx(handle.ptr, d, capacity.convert(), s, source.size.convert()))
            }
        }
        return dst.copyOf(written)
    }

    actual fun dctxMemoryUsage(handle: ZstdDCtxHandle): Long =
        ZSTD_sizeof_DStream(handle.ptr).toLong()

    actual fun dctxDecompressStream(
        handle: ZstdDCtxHandle,
        source: ByteArray,
        outputChunkSize: Int,
    ): ZstdStreamChunk {
        val sink = ByteArraySink()
        var inputPos = 0
        var produced = 0
        var hint = 0L
        do {
            val dst = ByteArray(outputChunkSize)
            val step = dst.usePinned { d ->
                withPinnedSource(source) { s ->
                    memScoped {
                        val outBuf = alloc<ZSTD_outBuffer>()
                        outBuf.dst = d.addressOf(0)
                        outBuf.size = outputChunkSize.convert()
                        outBuf.pos = 0.convert()
                        val inBuf = alloc<ZSTD_inBuffer>()
                        inBuf.src = s
                        inBuf.size = source.size.convert()
                        inBuf.pos = inputPos.convert()
                        val raw = ZSTD_decompressStream(handle.ptr, outBuf.ptr, inBuf.ptr)
                        if (ZSTD_isError(raw) != 0u) fail(ZSTD_getErrorCode(raw).toInt())
                        hint = raw.toLong()
                        produced = outBuf.pos.toInt()
                        inputPos = inBuf.pos.toInt()
                        produced
                    }
                }
            }
            if (step > 0) sink.append(dst, 0, step)
        } while (inputPos < source.size || (produced == outputChunkSize && hint != 0L))
        return ZstdStreamChunk(sink.toByteArray(), hint, inputPos)
    }

    actual fun createCDict(dict: ByteArray, level: Int): ZstdCDictHandle =
        ZstdCDictHandle(
            withPinnedSource(dict) { d ->
                ZSTD_createCDict(d, dict.size.convert(), level)
            } ?: throw OutOfMemoryError("zstd: failed to allocate CDict"),
        )

    actual fun freeCDict(handle: ZstdCDictHandle) {
        ZSTD_freeCDict(handle.ptr)
    }

    actual fun createDDict(dict: ByteArray): ZstdDDictHandle =
        ZstdDDictHandle(
            withPinnedSource(dict) { d ->
                ZSTD_createDDict(d, dict.size.convert())
            } ?: throw OutOfMemoryError("zstd: failed to allocate DDict"),
        )

    actual fun freeDDict(handle: ZstdDDictHandle) {
        ZSTD_freeDDict(handle.ptr)
    }

    actual fun compressUsingCDict(handle: ZstdCCtxHandle, source: ByteArray, cdict: ZstdCDictHandle): ByteArray {
        val capacity = compressBound(source.size)
        val dst = ByteArray(capacity)
        val written = dst.withDstPointer { d ->
            withPinnedSource(source) { s ->
                check(
                    ZSTD_compress_usingCDict(
                        handle.ptr, d, capacity.convert(), s, source.size.convert(), cdict.ptr,
                    ),
                )
            }
        }
        return dst.copyOf(written)
    }

    actual fun decompressUsingDDict(
        handle: ZstdDCtxHandle,
        source: ByteArray,
        ddict: ZstdDDictHandle,
        capacity: Int,
    ): ByteArray {
        val dst = ByteArray(capacity)
        val written = dst.withDstPointer { d ->
            withPinnedSource(source) { s ->
                check(
                    ZSTD_decompress_usingDDict(
                        handle.ptr, d, capacity.convert(), s, source.size.convert(), ddict.ptr,
                    ),
                )
            }
        }
        return dst.copyOf(written)
    }

    actual fun dictIdFromCDict(handle: ZstdCDictHandle): Int =
        ZSTD_getDictID_fromCDict(handle.ptr).toInt()

    actual fun dictIdFromDDict(handle: ZstdDDictHandle): Int =
        ZSTD_getDictID_fromDDict(handle.ptr).toInt()

    actual fun estimateCompressionMemory(level: Int, windowLog: Int): Long {
        val params: CPointer<ZSTD_CCtx_params> =
            ZSTD_createCCtxParams() ?: throw OutOfMemoryError("zstd: failed to allocate CCtxParams")
        try {
            check(
                ZSTD_CCtxParams_setParameter(
                    params,
                    ZstdParameter.COMPRESSION_LEVEL.value.toUInt(),
                    level,
                ),
            )
            check(
                ZSTD_CCtxParams_setParameter(
                    params,
                    ZstdParameter.WINDOW_LOG.value.toUInt(),
                    windowLog,
                ),
            )
            return checkLong(ZSTD_estimateCStreamSize_usingCCtxParams(params))
        } finally {
            ZSTD_freeCCtxParams(params)
        }
    }

    actual fun estimateDecompressionMemory(frame: ByteArray): Long =
        withPinnedSource(frame) { s ->
            checkLong(ZSTD_estimateDStreamSize_fromFrame(s, frame.size.convert()))
        }

    actual val threadPoolSupported: Boolean get() = true

    actual fun createThreadPool(numThreads: Int): ZstdThreadPoolHandle =
        ZstdThreadPoolHandle(
            ZSTD_createThreadPool(numThreads.convert())
                ?: throw OutOfMemoryError("zstd: failed to allocate thread pool"),
        )

    actual fun freeThreadPool(handle: ZstdThreadPoolHandle) {
        ZSTD_freeThreadPool(handle.ptr)
    }

    actual fun cctxRefThreadPool(handle: ZstdCCtxHandle, pool: ZstdThreadPoolHandle) {
        check(ZSTD_CCtx_refThreadPool(handle.ptr, pool.ptr))
    }
}
