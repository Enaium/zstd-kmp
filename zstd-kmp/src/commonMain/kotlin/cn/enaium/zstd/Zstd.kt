package cn.enaium.zstd

/**
 * Zstandard (zstd) compression/decompression.
 *
 * All functions operate on `ByteArray`s and throw [ZstdException] when zstd
 * reports an error. Streaming and reusable contexts live in
 * [ZstdCompressor], [ZstdDecompressor], [ZstdCompressionContext] and
 * [ZstdDecompressionContext].
 */
object Zstd {
    /** Returned by [frameContentSize] when the frame does not encode its size. */
    const val CONTENTSIZE_UNKNOWN: Long = -1L

    /** Returned by [frameContentSize] when the input is not a valid frame header. */
    const val CONTENTSIZE_ERROR: Long = -2L

    /** `ZSTD_CLEVEL_DEFAULT`. */
    const val DEFAULT_COMPRESSION_LEVEL: Int = 3

    /** `ZSTD_versionNumber()` of the linked library. */
    val versionNumber: Int get() = ZstdPlatform.versionNumber

    /** `ZSTD_versionString()` of the linked library. */
    val versionString: String get() = ZstdPlatform.versionString

    /** Minimum (most negative) compression level accepted by the library. */
    val minCompressionLevel: Int get() = ZstdPlatform.minCompressionLevel

    /** Maximum compression level accepted by the library. */
    val maxCompressionLevel: Int get() = ZstdPlatform.maxCompressionLevel

    /** Default compression level (`ZSTD_defaultCLevel()`). */
    val defaultCompressionLevel: Int get() = ZstdPlatform.defaultCompressionLevel

    /**
     * True when the linked zstd was compiled with multithreading
     * (`ZSTD_MULTITHREAD`). False on the wasm/js build, which is
     * single-threaded.
     */
    val threadPoolSupported: Boolean get() = ZstdPlatform.threadPoolSupported

    /** Recommended input chunk size for streaming compression. */
    val cStreamInSize: Int get() = ZstdPlatform.cStreamInSize

    /** Recommended output chunk size for streaming compression. */
    val cStreamOutSize: Int get() = ZstdPlatform.cStreamOutSize

    /** Recommended input chunk size for streaming decompression. */
    val dStreamInSize: Int get() = ZstdPlatform.dStreamInSize

    /** Recommended output chunk size for streaming decompression. */
    val dStreamOutSize: Int get() = ZstdPlatform.dStreamOutSize

    /** `ZSTD_compressBound()`: worst-case compressed size for a one-shot call. */
    fun compressBound(sourceSize: Int): Int {
        require(sourceSize >= 0) { "sourceSize must be non-negative: $sourceSize" }
        return ZstdPlatform.compressBound(sourceSize)
    }

    /**
     * Compresses [source] into a single zstd frame.
     *
     * [level] is a regular zstd level (negative values are fast modes).
     */
    fun compress(source: ByteArray, level: Int = defaultCompressionLevel): ByteArray =
        ZstdPlatform.compress(source, level)

    /**
     * Decompresses [source] into a buffer of exactly [capacity] bytes.
     * Throws [ZstdException] if the frame is larger than [capacity].
     */
    fun decompress(source: ByteArray, capacity: Int): ByteArray {
        require(capacity >= 0) { "capacity must be non-negative: $capacity" }
        return ZstdPlatform.decompress(source, capacity)
    }

    /**
     * Decompresses [source]. Uses the frame's declared content size when
     * present; otherwise falls back to streaming (so frames produced without
     * a content size, e.g. by [ZstdCompressor], also work).
     */
    fun decompress(source: ByteArray): ByteArray {
        if (source.isEmpty()) fail(ZstdErrorCode.SRC_SIZE_WRONG, "Input is empty")
        val size = frameContentSize(source)
        if (size >= 0) {
            if (size > Int.MAX_VALUE) {
                fail(ZstdErrorCode.GENERIC, "Declared content size is too large: $size")
            }
            return decompress(source, size.toInt())
        }
        val decompressor = ZstdDecompressor()
        try {
            val data = decompressor.decompress(source)
            if (!decompressor.isFinished) {
                fail(ZstdErrorCode.SRC_SIZE_WRONG, "Input does not contain a complete zstd frame")
            }
            return data
        } finally {
            decompressor.close()
        }
    }

    /** One-shot compression with a raw dictionary (content-only or trained). */
    fun compressUsingDict(
        source: ByteArray,
        dict: ByteArray,
        level: Int = defaultCompressionLevel,
    ): ByteArray = ZstdPlatform.compressUsingDict(source, dict, level)

    /** One-shot decompression with a raw dictionary into a buffer of [capacity] bytes. */
    fun decompressUsingDict(source: ByteArray, dict: ByteArray, capacity: Int): ByteArray {
        require(capacity >= 0) { "capacity must be non-negative: $capacity" }
        return ZstdPlatform.decompressUsingDict(source, dict, capacity)
    }

    /** One-shot decompression with a raw dictionary, using the frame's declared size when present. */
    fun decompressUsingDict(source: ByteArray, dict: ByteArray): ByteArray {
        if (source.isEmpty()) fail(ZstdErrorCode.SRC_SIZE_WRONG, "Input is empty")
        val size = frameContentSize(source)
        if (size >= 0) {
            if (size > Int.MAX_VALUE) {
                fail(ZstdErrorCode.GENERIC, "Declared content size is too large: $size")
            }
            return decompressUsingDict(source, dict, size.toInt())
        }
        val decompressor = ZstdDecompressor()
        try {
            decompressor.loadDictionary(dict)
            val data = decompressor.decompress(source)
            if (!decompressor.isFinished) {
                fail(ZstdErrorCode.SRC_SIZE_WRONG, "Input does not contain a complete zstd frame")
            }
            return data
        } finally {
            decompressor.close()
        }
    }

    /**
     * `ZSTD_getFrameContentSize()`: [CONTENTSIZE_UNKNOWN], [CONTENTSIZE_ERROR],
     * or the declared decompressed size.
     */
    fun frameContentSize(source: ByteArray): Long {
        if (source.isEmpty()) return CONTENTSIZE_ERROR
        return ZstdPlatform.frameContentSize(source)
    }

    /** `ZSTD_findFrameCompressedSize()`: compressed size of the first frame, without decompressing. */
    fun findFrameCompressedSize(source: ByteArray): Int {
        if (source.isEmpty()) fail(ZstdErrorCode.SRC_SIZE_WRONG, "Input is empty")
        return ZstdPlatform.findFrameCompressedSize(source)
    }

    /** `ZSTD_getDictID_fromFrame()`: dictionary id declared by the frame, or 0. */
    fun dictIdFromFrame(source: ByteArray): Int {
        if (source.isEmpty()) return 0
        return ZstdPlatform.dictIdFromFrame(source)
    }

    /** `ZSTD_getDictID_fromDict()`: dictionary id of a raw/trained dictionary, or 0. */
    fun dictIdFromDictionary(dict: ByteArray): Int =
        ZstdPlatform.dictIdFromDictionary(dict)

    /** Human-readable error name for a [ZstdErrorCode] value (`ZSTD_getErrorString`). */
    fun errorName(errorCode: Int): String = ZstdPlatform.errorName(errorCode)

    /**
     * `ZSTD_estimateCStreamSize_usingCCtxParams()`: estimated memory a
     * streaming compressor at [level] (and optional [windowLog], 0 = default)
     * allocates.
     */
    fun estimateCompressionMemory(
        level: Int = defaultCompressionLevel,
        windowLog: Int = 0,
    ): Long {
        require(windowLog >= 0) { "windowLog must be non-negative: $windowLog" }
        return ZstdPlatform.estimateCompressionMemory(level, windowLog)
    }

    /**
     * `ZSTD_estimateDStreamSize_fromFrame()`: estimated memory a streaming
     * decompressor allocates for this frame.
     */
    fun estimateDecompressionMemory(frame: ByteArray): Long {
        if (frame.isEmpty()) fail(ZstdErrorCode.SRC_SIZE_WRONG, "Input is empty")
        return ZstdPlatform.estimateDecompressionMemory(frame)
    }
}
