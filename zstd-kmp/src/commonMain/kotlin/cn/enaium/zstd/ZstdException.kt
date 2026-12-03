package cn.enaium.zstd

/** Thrown when zstd reports an error for an operation. */
class ZstdException(
    /** Stable `ZSTD_ErrorCode` (see [ZstdErrorCode]). */
    val errorCode: Int,
    /** Human-readable name reported by `ZSTD_getErrorString`. */
    val errorName: String,
    message: String = "zstd error: $errorName (code $errorCode)",
    cause: Throwable? = null,
) : RuntimeException(message, cause)

internal fun fail(errorCode: Int): Nothing =
    throw ZstdException(errorCode, ZstdPlatform.errorName(errorCode))

internal fun fail(errorCode: Int, message: String): Nothing =
    throw ZstdException(errorCode, ZstdPlatform.errorName(errorCode), message)
