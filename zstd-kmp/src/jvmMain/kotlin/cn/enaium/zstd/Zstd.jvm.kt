package cn.enaium.zstd

internal actual class ZstdCCtxHandle internal constructor(internal val handle: Long)
internal actual class ZstdDCtxHandle internal constructor(internal val handle: Long)
internal actual class ZstdCDictHandle internal constructor(internal val handle: Long)
internal actual class ZstdDDictHandle internal constructor(internal val handle: Long)
internal actual class ZstdThreadPoolHandle internal constructor(internal val handle: Long)

private inline fun checkResult(result: Int): Int {
    if (result < 0) fail(-result)
    return result
}

private inline fun checkResultLong(result: Long): Long {
    if (result < 0) fail(-result.toInt())
    return result
}

internal actual object ZstdPlatform {
    actual val versionNumber: Int get() = Jni.versionNumber()
    actual val versionString: String get() = Jni.versionString()
    actual val minCompressionLevel: Int get() = Jni.minCLevel()
    actual val maxCompressionLevel: Int get() = Jni.maxCLevel()
    actual val defaultCompressionLevel: Int get() = Jni.defaultCLevel()

    actual val cStreamInSize: Int get() = Jni.cStreamInSize()
    actual val cStreamOutSize: Int get() = Jni.cStreamOutSize()
    actual val dStreamInSize: Int get() = Jni.dStreamInSize()
    actual val dStreamOutSize: Int get() = Jni.dStreamOutSize()

    actual fun compressBound(sourceSize: Int): Int = checkResult(Jni.compressBound(sourceSize))

    actual fun compress(source: ByteArray, level: Int): ByteArray {
        val dst = ByteArray(compressBound(source.size))
        val written = checkResult(Jni.compress(dst, source, level))
        return dst.copyOf(written)
    }

    actual fun decompress(source: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val written = checkResult(Jni.decompress(dst, source))
        return dst.copyOf(written)
    }

    actual fun compressUsingDict(source: ByteArray, dict: ByteArray, level: Int): ByteArray {
        val dst = ByteArray(compressBound(source.size))
        val written = checkResult(Jni.compressUsingDict(dst, source, dict, level))
        return dst.copyOf(written)
    }

    actual fun decompressUsingDict(source: ByteArray, dict: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val written = checkResult(Jni.decompressUsingDict(dst, source, dict))
        return dst.copyOf(written)
    }

    actual fun frameContentSize(source: ByteArray): Long = Jni.frameContentSize(source)
    actual fun findFrameCompressedSize(source: ByteArray): Int =
        checkResult(Jni.findFrameCompressedSize(source))
    actual fun dictIdFromFrame(source: ByteArray): Int = Jni.dictIdFromFrame(source)
    actual fun dictIdFromDictionary(dict: ByteArray): Int = Jni.dictIdFromDictionary(dict)
    actual fun errorName(errorCode: Int): String = Jni.errorName(errorCode)

    actual fun createCCtx(): ZstdCCtxHandle {
        val handle = Jni.createCCtx()
        if (handle == 0L) throw OutOfMemoryError("zstd: failed to allocate CCtx")
        return ZstdCCtxHandle(handle)
    }

    actual fun freeCCtx(handle: ZstdCCtxHandle) = Jni.freeCCtx(handle.handle)

    actual fun cctxSetParameter(handle: ZstdCCtxHandle, parameter: Int, value: Int) {
        checkResult(Jni.cctxSetParameter(handle.handle, parameter, value))
    }

    actual fun cctxSetPledgedSourceSize(handle: ZstdCCtxHandle, size: Long) {
        checkResult(Jni.cctxSetPledgedSourceSize(handle.handle, size))
    }

    actual fun cctxReset(handle: ZstdCCtxHandle, directive: Int) {
        checkResult(Jni.cctxReset(handle.handle, directive))
    }

    actual fun cctxLoadDictionary(handle: ZstdCCtxHandle, dict: ByteArray) {
        checkResult(Jni.cctxLoadDictionary(handle.handle, dict))
    }

    actual fun cctxRefCDict(handle: ZstdCCtxHandle, cdict: ZstdCDictHandle) {
        checkResult(Jni.cctxRefCDict(handle.handle, cdict.handle))
    }

    actual fun cctxCompress2(handle: ZstdCCtxHandle, source: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val written = checkResult(Jni.cctxCompress2(dst, handle.handle, source))
        return dst.copyOf(written)
    }

    actual fun cctxMemoryUsage(handle: ZstdCCtxHandle): Long = Jni.cctxMemoryUsage(handle.handle)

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
        val positions = IntArray(2)
        val terminal = endOp == ZstdEndDirective.FLUSH.value || endOp == ZstdEndDirective.END.value
        do {
            val dst = ByteArray(outputChunkSize)
            val raw = Jni.cctxCompressStream(
                dst, handle.handle, source, inputPos, source.size - inputPos, endOp, positions,
            )
            if (raw < 0) fail(-raw)
            hint = raw.toLong()
            produced = positions[0]
            inputPos += positions[1]
            if (produced > 0) sink.append(dst, 0, produced)
        } while (
            inputPos < source.size ||
            (terminal && hint != 0L) ||
            (!terminal && produced == outputChunkSize)
        )
        return ZstdStreamChunk(sink.toByteArray(), hint, inputPos)
    }

    actual fun createDCtx(): ZstdDCtxHandle {
        val handle = Jni.createDCtx()
        if (handle == 0L) throw OutOfMemoryError("zstd: failed to allocate DCtx")
        return ZstdDCtxHandle(handle)
    }

    actual fun freeDCtx(handle: ZstdDCtxHandle) = Jni.freeDCtx(handle.handle)

    actual fun dctxSetParameter(handle: ZstdDCtxHandle, parameter: Int, value: Int) {
        checkResult(Jni.dctxSetParameter(handle.handle, parameter, value))
    }

    actual fun dctxReset(handle: ZstdDCtxHandle, directive: Int) {
        checkResult(Jni.dctxReset(handle.handle, directive))
    }

    actual fun dctxLoadDictionary(handle: ZstdDCtxHandle, dict: ByteArray) {
        checkResult(Jni.dctxLoadDictionary(handle.handle, dict))
    }

    actual fun dctxRefDDict(handle: ZstdDCtxHandle, ddict: ZstdDDictHandle) {
        checkResult(Jni.dctxRefDDict(handle.handle, ddict.handle))
    }

    actual fun dctxDecompressDCtx(handle: ZstdDCtxHandle, source: ByteArray, capacity: Int): ByteArray {
        val dst = ByteArray(capacity)
        val written = checkResult(Jni.dctxDecompressDCtx(dst, handle.handle, source))
        return dst.copyOf(written)
    }

    actual fun dctxMemoryUsage(handle: ZstdDCtxHandle): Long = Jni.dctxMemoryUsage(handle.handle)

    actual fun dctxDecompressStream(
        handle: ZstdDCtxHandle,
        source: ByteArray,
        outputChunkSize: Int,
    ): ZstdStreamChunk {
        val sink = ByteArraySink()
        var inputPos = 0
        var produced = 0
        var hint = 0L
        val positions = IntArray(2)
        do {
            val dst = ByteArray(outputChunkSize)
            val raw = Jni.dctxDecompressStream(
                dst, handle.handle, source, inputPos, source.size - inputPos, positions,
            )
            if (raw < 0) fail(-raw)
            hint = raw.toLong()
            produced = positions[0]
            inputPos += positions[1]
            if (produced > 0) sink.append(dst, 0, produced)
        } while (inputPos < source.size || (produced == outputChunkSize && hint != 0L))
        return ZstdStreamChunk(sink.toByteArray(), hint, inputPos)
    }

    actual fun createCDict(dict: ByteArray, level: Int): ZstdCDictHandle {
        val handle = Jni.createCDict(dict, level)
        if (handle == 0L) throw OutOfMemoryError("zstd: failed to allocate CDict")
        return ZstdCDictHandle(handle)
    }

    actual fun freeCDict(handle: ZstdCDictHandle) = Jni.freeCDict(handle.handle)

    actual fun createDDict(dict: ByteArray): ZstdDDictHandle {
        val handle = Jni.createDDict(dict)
        if (handle == 0L) throw OutOfMemoryError("zstd: failed to allocate DDict")
        return ZstdDDictHandle(handle)
    }

    actual fun freeDDict(handle: ZstdDDictHandle) = Jni.freeDDict(handle.handle)

    actual fun compressUsingCDict(
        handle: ZstdCCtxHandle,
        source: ByteArray,
        cdict: ZstdCDictHandle,
    ): ByteArray {
        val dst = ByteArray(compressBound(source.size))
        val written = checkResult(Jni.compressUsingCDict(dst, handle.handle, source, cdict.handle))
        return dst.copyOf(written)
    }

    actual fun decompressUsingDDict(
        handle: ZstdDCtxHandle,
        source: ByteArray,
        ddict: ZstdDDictHandle,
        capacity: Int,
    ): ByteArray {
        val dst = ByteArray(capacity)
        val written = checkResult(Jni.decompressUsingDDict(dst, handle.handle, source, ddict.handle))
        return dst.copyOf(written)
    }

    actual fun dictIdFromCDict(handle: ZstdCDictHandle): Int = Jni.dictIdFromCDict(handle.handle)
    actual fun dictIdFromDDict(handle: ZstdDDictHandle): Int = Jni.dictIdFromDDict(handle.handle)

    actual fun estimateCompressionMemory(level: Int, windowLog: Int): Long =
        checkResultLong(Jni.estimateCompressionMemory(level, windowLog))

    actual fun estimateDecompressionMemory(frame: ByteArray): Long =
        checkResultLong(Jni.estimateDecompressionMemory(frame))

    actual val threadPoolSupported: Boolean get() = true

    actual fun createThreadPool(numThreads: Int): ZstdThreadPoolHandle {
        val handle = Jni.createThreadPool(numThreads)
        if (handle == 0L) throw OutOfMemoryError("zstd: failed to allocate thread pool")
        return ZstdThreadPoolHandle(handle)
    }

    actual fun freeThreadPool(handle: ZstdThreadPoolHandle) = Jni.freeThreadPool(handle.handle)

    actual fun cctxRefThreadPool(handle: ZstdCCtxHandle, pool: ZstdThreadPoolHandle) {
        checkResult(Jni.cctxRefThreadPool(handle.handle, pool.handle))
    }
}
