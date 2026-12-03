package cn.enaium.zstd

/** Stable `ZSTD_cParameter` values. Use [ZstdCompressionContext.setParameter] with the raw id for experimental parameters. */
enum class ZstdParameter(val value: Int) {
    COMPRESSION_LEVEL(100),
    WINDOW_LOG(101),
    HASH_LOG(102),
    CHAIN_LOG(103),
    SEARCH_LOG(104),
    MIN_MATCH(105),
    TARGET_LENGTH(106),
    STRATEGY(107),
    TARGET_C_BLOCK_SIZE(130),
    ENABLE_LONG_DISTANCE_MATCHING(160),
    LDM_HASH_LOG(161),
    LDM_MIN_MATCH(162),
    LDM_BUCKET_SIZE_LOG(163),
    LDM_HASH_RATE_LOG(164),
    CONTENT_SIZE_FLAG(200),
    CHECKSUM_FLAG(201),
    DICT_ID_FLAG(202),
    NB_WORKERS(400),
    JOB_SIZE(401),
    OVERLAP_LOG(402),
}

/** Stable `ZSTD_dParameter` values. */
enum class ZstdDecompressionParameter(val value: Int) {
    WINDOW_LOG_MAX(100),
}

/** `ZSTD_strategy`; pass its [value] to [ZstdParameter.STRATEGY]. */
enum class ZstdStrategy(val value: Int) {
    FAST(1),
    DFAST(2),
    GREEDY(3),
    LAZY(4),
    LAZY2(5),
    BTLAZY2(6),
    BT_OPT(7),
    BT_ULTRA(8),
    BT_ULTRA2(9),
}

/** `ZSTD_EndDirective` for streaming compression. */
enum class ZstdEndDirective(val value: Int) {
    CONTINUE(0),
    FLUSH(1),
    END(2),
}

/** `ZSTD_ResetDirective` for context reuse. */
enum class ZstdResetDirective(val value: Int) {
    SESSION_ONLY(1),
    PARAMETERS(2),
    SESSION_AND_PARAMETERS(3),
}
