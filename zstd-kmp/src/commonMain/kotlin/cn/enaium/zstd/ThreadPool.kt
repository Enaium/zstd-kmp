package cn.enaium.zstd

/**
 * External zstd thread pool (`ZSTD_createThreadPool`), shareable by multiple
 * compression contexts. Only available when [Zstd.threadPoolSupported].
 *
 * The pool must outlive every context that references it.
 */
class ZstdThreadPool(numThreads: Int) : AutoCloseable {
    private val handle: ZstdThreadPoolHandle
    private var closed = false

    init {
        require(numThreads > 0) { "numThreads must be positive: $numThreads" }
        check(Zstd.threadPoolSupported) {
            "zstd was built without multithreading; ZstdThreadPool is unavailable"
        }
        handle = ZstdPlatform.createThreadPool(numThreads)
    }

    internal fun requireHandle(): ZstdThreadPoolHandle {
        check(!closed) { "ZstdThreadPool is closed" }
        return handle
    }

    override fun close() {
        if (!closed) {
            closed = true
            ZstdPlatform.freeThreadPool(handle)
        }
    }
}
