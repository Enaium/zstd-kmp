package cn.enaium.zstd

/** Minimal growable byte buffer used by the platform streaming loops. */
internal class ByteArraySink(initialCapacity: Int = 64) {
    private var buffer = ByteArray(initialCapacity.coerceAtLeast(1))
    private var size = 0

    fun append(source: ByteArray, offset: Int = 0, length: Int = source.size - offset) {
        if (length <= 0) return
        ensureCapacity(size + length)
        source.copyInto(buffer, size, offset, offset + length)
        size += length
    }

    private fun ensureCapacity(required: Int) {
        if (required <= buffer.size) return
        var newSize = buffer.size
        while (newSize < required) newSize *= 2
        buffer = buffer.copyOf(newSize)
    }

    fun toByteArray(): ByteArray = buffer.copyOf(size)
}
