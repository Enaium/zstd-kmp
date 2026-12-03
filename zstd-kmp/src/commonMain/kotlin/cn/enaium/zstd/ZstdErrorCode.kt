package cn.enaium.zstd

/**
 * Stable `ZSTD_ErrorCode` values (`zstd_errors.h`). Values after
 * [STABILITY_CONDITION_NOT_RESPECTED] are not part of zstd's stable ABI.
 */
object ZstdErrorCode {
    const val NO_ERROR = 0
    const val GENERIC = 1
    const val PREFIX_UNKNOWN = 10
    const val VERSION_UNSUPPORTED = 12
    const val FRAME_PARAMETER_UNSUPPORTED = 14
    const val FRAME_PARAMETER_WINDOW_TOO_LARGE = 16
    const val CORRUPTION_DETECTED = 20
    const val CHECKSUM_WRONG = 22
    const val LITERALS_HEADER_WRONG = 24
    const val DICTIONARY_CORRUPTED = 30
    const val DICTIONARY_WRONG = 32
    const val DICTIONARY_CREATION_FAILED = 34
    const val PARAMETER_UNSUPPORTED = 40
    const val PARAMETER_COMBINATION_UNSUPPORTED = 41
    const val PARAMETER_OUT_OF_BOUND = 42
    const val TABLE_LOG_TOO_LARGE = 44
    const val MAX_SYMBOL_VALUE_TOO_LARGE = 46
    const val MAX_SYMBOL_VALUE_TOO_SMALL = 48
    const val CANNOT_PRODUCE_UNCOMPRESSED_BLOCK = 49
    const val STABILITY_CONDITION_NOT_RESPECTED = 50
    const val STAGE_WRONG = 60
    const val INIT_MISSING = 62
    const val MEMORY_ALLOCATION = 64
    const val WORK_SPACE_TOO_SMALL = 66
    const val DST_SIZE_TOO_SMALL = 70
    const val SRC_SIZE_WRONG = 72
    const val DST_BUFFER_NULL = 74
    const val NO_FORWARD_PROGRESS_DEST_FULL = 80
    const val NO_FORWARD_PROGRESS_INPUT_EMPTY = 82
    const val FRAME_INDEX_TOO_LARGE = 100
    const val SEEKABLE_IO = 102
    const val DST_BUFFER_WRONG = 104
    const val SRC_BUFFER_WRONG = 105
    const val SEQUENCE_PRODUCER_FAILED = 106
    const val EXTERNAL_SEQUENCES_INVALID = 107
}
