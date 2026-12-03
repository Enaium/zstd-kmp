package cn.enaium.zstd

/**
 * Reusable compression context. Not thread-safe: use one context per thread.
 *
 * Parameters set via [setParameter] are sticky across frames. [compress]
 * uses them (`ZSTD_compress2`); [compressStream] drives
 * `ZSTD_compressStream2`.
 */
class ZstdCompressionContext : AutoCloseable {
    private val handle: ZstdCCtxHandle = ZstdPlatform.createCCtx()
    private var closed = false

    private fun requireOpen(): ZstdCCtxHandle {
        check(!closed) { "ZstdCompressionContext is closed" }
        return handle
    }

    fun setParameter(parameter: ZstdParameter, value: Int) {
        ZstdPlatform.cctxSetParameter(requireOpen(), parameter.value, value)
    }

    fun setParameter(parameter: ZstdParameter, value: Boolean) {
        setParameter(parameter, if (value) 1 else 0)
    }

    /** Raw parameter id, for `ZSTD_c_experimentalParam*` values. */
    fun setParameter(parameterId: Int, value: Int) {
        ZstdPlatform.cctxSetParameter(requireOpen(), parameterId, value)
    }

    /** Pledged source size for the next frame, used for frame-header/size hints. */
    fun setPledgedSourceSize(size: Long) {
        require(size >= 0) { "size must be non-negative: $size" }
        ZstdPlatform.cctxSetPledgedSourceSize(requireOpen(), size)
    }

    fun reset(directive: ZstdResetDirective = ZstdResetDirective.SESSION_ONLY) {
        ZstdPlatform.cctxReset(requireOpen(), directive.value)
    }

    /** Loads a raw/trained dictionary (copied into the context). */
    fun loadDictionary(dict: ByteArray) {
        ZstdPlatform.cctxLoadDictionary(requireOpen(), dict)
    }

    /** References a precomputed CDict. The dictionary must outlive this context. */
    fun loadDictionary(dict: ZstdCompressionDictionary) {
        ZstdPlatform.cctxRefCDict(requireOpen(), dict.requireHandle())
    }

    /**
     * One-shot frame using the context's sticky parameters
     * (`ZSTD_compress2`). The session is reset afterwards.
     */
    fun compress(source: ByteArray): ByteArray {
        val h = requireOpen()
        ZstdPlatform.cctxSetPledgedSourceSize(h, source.size.toLong())
        val out = ZstdPlatform.cctxCompress2(h, source, Zstd.compressBound(source.size))
        ZstdPlatform.cctxReset(h, ZstdResetDirective.SESSION_ONLY.value)
        return out
    }

    /** Sets [ZstdParameter.COMPRESSION_LEVEL] and compresses one frame. */
    fun compress(source: ByteArray, level: Int): ByteArray {
        setParameter(ZstdParameter.COMPRESSION_LEVEL, level)
        return compress(source)
    }

    /**
     * One-shot frame using a precomputed CDict
     * (`ZSTD_compress_usingCDict`). Other sticky parameters are ignored, as
     * with the C API.
     */
    fun compressUsingCDict(source: ByteArray, dict: ZstdCompressionDictionary): ByteArray =
        ZstdPlatform.compressUsingCDict(requireOpen(), source, dict.requireHandle())

    /** Bytes currently allocated by this context (`ZSTD_sizeof_CStream`). */
    val memoryUsageBytes: Long
        get() = ZstdPlatform.cctxMemoryUsage(requireOpen())

    /**
     * References an external zstd thread pool (`ZSTD_CCtx_refThreadPool`).
     * Requires [Zstd.threadPoolSupported]. The pool must outlive this context.
     * Configure `ZstdParameter.NB_WORKERS` afterwards as usual.
     */
    fun referenceThreadPool(pool: ZstdThreadPool) {
        ZstdPlatform.cctxRefThreadPool(requireOpen(), pool.requireHandle())
    }

    /**
     * Drives `ZSTD_compressStream2` until all input is consumed (and, for
     * [ZstdEndDirective.FLUSH]/[ZstdEndDirective.END], until zstd reports
     * completion). Produced bytes are returned as one array.
     */
    fun compressStream(
        source: ByteArray,
        endDirective: ZstdEndDirective = ZstdEndDirective.CONTINUE,
        outputChunkSize: Int = Zstd.cStreamOutSize,
    ): ZstdStreamChunk {
        require(outputChunkSize > 0) { "outputChunkSize must be positive" }
        return ZstdPlatform.cctxCompressStream(requireOpen(), source, endDirective.value, outputChunkSize)
    }

    override fun close() {
        if (!closed) {
            closed = true
            ZstdPlatform.freeCCtx(handle)
        }
    }
}

/**
 * Reusable decompression context. Not thread-safe: use one context per thread.
 */
class ZstdDecompressionContext : AutoCloseable {
    private val handle: ZstdDCtxHandle = ZstdPlatform.createDCtx()
    private var closed = false

    private fun requireOpen(): ZstdDCtxHandle {
        check(!closed) { "ZstdDecompressionContext is closed" }
        return handle
    }

    fun setParameter(parameter: ZstdDecompressionParameter, value: Int) {
        ZstdPlatform.dctxSetParameter(requireOpen(), parameter.value, value)
    }

    /** Raw parameter id, for `ZSTD_d_experimentalParam*` values. */
    fun setParameter(parameterId: Int, value: Int) {
        ZstdPlatform.dctxSetParameter(requireOpen(), parameterId, value)
    }

    fun reset(directive: ZstdResetDirective = ZstdResetDirective.SESSION_ONLY) {
        ZstdPlatform.dctxReset(requireOpen(), directive.value)
    }

    /** Loads a raw/trained dictionary (copied into the context). */
    fun loadDictionary(dict: ByteArray) {
        ZstdPlatform.dctxLoadDictionary(requireOpen(), dict)
    }

    /** References a precomputed DDict. The dictionary must outlive this context. */
    fun loadDictionary(dict: ZstdDecompressionDictionary) {
        ZstdPlatform.dctxRefDDict(requireOpen(), dict.requireHandle())
    }

    /** One-shot decompression with the context (`ZSTD_decompressDCtx`). */
    fun decompress(source: ByteArray, capacity: Int): ByteArray {
        require(capacity >= 0) { "capacity must be non-negative: $capacity" }
        return ZstdPlatform.dctxDecompressDCtx(requireOpen(), source, capacity)
    }

    /**
     * One-shot decompression using a precomputed DDict
     * (`ZSTD_decompress_usingDDict`).
     */
    fun decompressUsingDDict(
        source: ByteArray,
        dict: ZstdDecompressionDictionary,
        capacity: Int,
    ): ByteArray {
        require(capacity >= 0) { "capacity must be non-negative: $capacity" }
        return ZstdPlatform.decompressUsingDDict(
            requireOpen(),
            source,
            dict.requireHandle(),
            capacity,
        )
    }

    /** Bytes currently allocated by this context (`ZSTD_sizeof_DStream`). */
    val memoryUsageBytes: Long
        get() = ZstdPlatform.dctxMemoryUsage(requireOpen())

    /** Drives `ZSTD_decompressStream` until all input is consumed or output is drained. */
    fun decompressStream(
        source: ByteArray,
        outputChunkSize: Int = Zstd.dStreamOutSize,
    ): ZstdStreamChunk {
        require(outputChunkSize > 0) { "outputChunkSize must be positive" }
        return ZstdPlatform.dctxDecompressStream(requireOpen(), source, outputChunkSize)
    }

    override fun close() {
        if (!closed) {
            closed = true
            ZstdPlatform.freeDCtx(handle)
        }
    }
}

/**
 * Streaming compressor. [close] releases the native context.
 *
 * Typical use: feed chunks with `compress(chunk)`, finish with [finish].
 */
class ZstdCompressor(level: Int = Zstd.defaultCompressionLevel) : AutoCloseable {
    private val context = ZstdCompressionContext()

    init {
        context.setParameter(ZstdParameter.COMPRESSION_LEVEL, level)
    }

    fun setParameter(parameter: ZstdParameter, value: Int) = context.setParameter(parameter, value)
    fun setParameter(parameter: ZstdParameter, value: Boolean) = context.setParameter(parameter, value)
    fun setParameter(parameterId: Int, value: Int) = context.setParameter(parameterId, value)
    fun setPledgedSourceSize(size: Long) = context.setPledgedSourceSize(size)
    fun loadDictionary(dict: ByteArray) = context.loadDictionary(dict)
    fun loadDictionary(dict: ZstdCompressionDictionary) = context.loadDictionary(dict)

    /** Compresses [chunk]; with [end] = true, finishes the frame. */
    fun compress(chunk: ByteArray, end: Boolean = false): ByteArray =
        context.compressStream(
            chunk,
            if (end) ZstdEndDirective.END else ZstdEndDirective.CONTINUE,
        ).data

    /** Flushes pending data; pass a final non-empty [chunk] to emit it first. */
    fun flush(chunk: ByteArray = ByteArray(0)): ByteArray =
        context.compressStream(chunk, ZstdEndDirective.FLUSH).data

    /** Finishes the current frame and returns the remaining compressed bytes. */
    fun finish(): ByteArray = compress(ByteArray(0), end = true)

    override fun close() = context.close()
}

/**
 * Streaming decompressor. Feed chunks with [decompress]; [isFinished] reports
 * whether the last frame ended.
 */
class ZstdDecompressor : AutoCloseable {
    private val context = ZstdDecompressionContext()

    /** True when zstd reported the end of a frame after the last [decompress] call. */
    var isFinished: Boolean = false
        private set

    fun loadDictionary(dict: ByteArray) = context.loadDictionary(dict)
    fun loadDictionary(dict: ZstdDecompressionDictionary) = context.loadDictionary(dict)
    fun setParameter(parameter: ZstdDecompressionParameter, value: Int) = context.setParameter(parameter, value)
    fun reset() {
        context.reset(ZstdResetDirective.SESSION_ONLY)
        isFinished = false
    }

    /** Feeds [chunk] and returns all decompressed bytes it produced. */
    fun decompress(chunk: ByteArray): ByteArray {
        if (chunk.isEmpty()) return ByteArray(0)
        val result = context.decompressStream(chunk)
        isFinished = result.hint == 0L
        return result.data
    }

    override fun close() = context.close()
}

/** Precomputed compression dictionary (`ZSTD_CDict`), reusable across contexts. */
class ZstdCompressionDictionary(
    dict: ByteArray,
    level: Int = Zstd.defaultCompressionLevel,
) : AutoCloseable {
    private val handle: ZstdCDictHandle = ZstdPlatform.createCDict(dict, level)
    private var closed = false

    /** `ZSTD_getDictID_fromCDict()`. */
    val dictId: Int get() = ZstdPlatform.dictIdFromCDict(requireHandle())

    internal fun requireHandle(): ZstdCDictHandle {
        check(!closed) { "ZstdCompressionDictionary is closed" }
        return handle
    }

    override fun close() {
        if (!closed) {
            closed = true
            ZstdPlatform.freeCDict(handle)
        }
    }
}

/** Precomputed decompression dictionary (`ZSTD_DDict`), reusable across contexts. */
class ZstdDecompressionDictionary(dict: ByteArray) : AutoCloseable {
    private val handle: ZstdDDictHandle = ZstdPlatform.createDDict(dict)
    private var closed = false

    /** `ZSTD_getDictID_fromDDict()`. */
    val dictId: Int get() = ZstdPlatform.dictIdFromDDict(requireHandle())

    internal fun requireHandle(): ZstdDDictHandle {
        check(!closed) { "ZstdDecompressionDictionary is closed" }
        return handle
    }

    override fun close() {
        if (!closed) {
            closed = true
            ZstdPlatform.freeDDict(handle)
        }
    }
}
