package cn.enaium.zstd

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ZstdTest {

    private val sample = buildString {
        repeat(2000) { append("zstd-kmp round-trip sample line $it\n") }
    }.encodeToByteArray()

    private fun randomBytes(size: Int, seed: Int = 42): ByteArray {
        val random = Random(seed)
        return ByteArray(size) { random.nextInt(256).toByte() }
    }

    @Test
    fun versionIsPinnedZstdRelease() {
        assertEquals(1, Zstd.versionNumber / 10000)
        assertEquals(6, (Zstd.versionNumber / 100) % 100)
        assertEquals(0, Zstd.versionNumber % 100)
        assertEquals("1.6.0", Zstd.versionString)
        assertTrue(Zstd.maxCompressionLevel > 0)
        assertTrue(Zstd.minCompressionLevel < 0)
    }

    @Test
    fun oneShotRoundTrip() {
        assertContentEquals(ByteArray(0), Zstd.decompress(Zstd.compress(ByteArray(0))))
        for (level in listOf(Zstd.minCompressionLevel, 0, 1, 3, 9, Zstd.maxCompressionLevel)) {
            val compressed = Zstd.compress(sample, level)
            assertContentEquals(sample, Zstd.decompress(compressed))
            assertContentEquals(sample, Zstd.decompress(compressed, sample.size))
            assertEquals(sample.size.toLong(), Zstd.frameContentSize(compressed))
            assertEquals(compressed.size, Zstd.findFrameCompressedSize(compressed))
        }
    }

    @Test
    fun incompressibleDataRoundTrip() {
        val bytes = randomBytes(64 * 1024)
        val compressed = Zstd.compress(bytes)
        assertContentEquals(bytes, Zstd.decompress(compressed))
    }

    @Test
    fun compressBoundCoversWorstCase() {
        for (size in listOf(0, 1, 1024, 64 * 1024, 1024 * 1024)) {
            val bound = Zstd.compressBound(size)
            assertTrue(bound >= size)
            val compressed = Zstd.compress(randomBytes(size))
            assertTrue(compressed.size <= bound)
        }
    }

    @Test
    fun tooSmallDestinationIsReportedAsZstdException() {
        val compressed = Zstd.compress(sample)
        val error = assertFailsWith<ZstdException> {
            Zstd.decompress(compressed, sample.size - 1)
        }
        assertEquals(ZstdErrorCode.DST_SIZE_TOO_SMALL, error.errorCode)
        assertEquals("Destination buffer is too small", error.errorName)
    }

    @Test
    fun corruptedFrameThrows() {
        val compressed = Zstd.compress(sample).copyOf()
        compressed[0] = (compressed[0] + 1).toByte()
        val error = assertFailsWith<ZstdException> {
            Zstd.decompress(compressed, sample.size)
        }
        assertEquals(ZstdErrorCode.PREFIX_UNKNOWN, error.errorCode)
    }

    @Test
    fun emptyInputIsRejected() {
        assertFailsWith<ZstdException> { Zstd.decompress(ByteArray(0)) }
        assertEquals(Zstd.CONTENTSIZE_ERROR, Zstd.frameContentSize(ByteArray(0)))
    }

    @Test
    fun streamingCompressorWritesUnknownSizeFrame() {
        val compressor = ZstdCompressor(level = 5)
        try {
            compressor.setParameter(ZstdParameter.CONTENT_SIZE_FLAG, false)
            val output = TestByteArraySink()
            for (offset in sample.indices step 777) {
                val end = minOf(offset + 777, sample.size)
                output.append(compressor.compress(sample.copyOfRange(offset, end)))
            }
            output.append(compressor.finish())
            val compressed = output.toByteArray()
            assertEquals(Zstd.CONTENTSIZE_UNKNOWN, Zstd.frameContentSize(compressed))
            // Zstd.decompress falls back to streaming when the size is unknown.
            assertContentEquals(sample, Zstd.decompress(compressed))
        } finally {
            compressor.close()
        }
    }

    @Test
    fun streamingDecompressorHandlesSmallChunks() {
        val compressed = Zstd.compress(sample)
        val decompressor = ZstdDecompressor()
        try {
            val output = TestByteArraySink()
            for (offset in compressed.indices step 3) {
                val end = minOf(offset + 3, compressed.size)
                output.append(decompressor.decompress(compressed.copyOfRange(offset, end)))
            }
            assertTrue(decompressor.isFinished)
            assertContentEquals(sample, output.toByteArray())
        } finally {
            decompressor.close()
        }
    }

    @Test
    fun streamingDecompressorHandlesConcatenatedFrames() {
        val first = Zstd.compress(sample)
        val second = Zstd.compress("second frame".encodeToByteArray())
        val concatenated = first + second
        val decompressor = ZstdDecompressor()
        try {
            val output = decompressor.decompress(concatenated)
            assertTrue(decompressor.isFinished)
            assertContentEquals(sample + "second frame".encodeToByteArray(), output)
        } finally {
            decompressor.close()
        }
    }

    @Test
    fun rawDictionaryRoundTrip() {
        val dict = ByteArray(8192) { (it * 31 + 7).toByte() }
        val compressed = Zstd.compressUsingDict(sample, dict)
        assertContentEquals(sample, Zstd.decompressUsingDict(compressed, dict, sample.size))
        assertContentEquals(sample, Zstd.decompressUsingDict(compressed, dict))
        assertEquals(0, Zstd.dictIdFromDictionary(dict))
    }

    @Test
    fun precomputedDictionariesAndReusableContexts() {
        val dict = ByteArray(4096) { (it * 17 + 3).toByte() }
        val cd = ZstdCompressionDictionary(dict, level = 7)
        val dd = ZstdDecompressionDictionary(dict)
        try {
            val cctx = ZstdCompressionContext()
            try {
                cctx.loadDictionary(cd)
                val first = cctx.compress(sample)
                val second = cctx.compress(sample)
                assertContentEquals(first, second)
                val dctx = ZstdDecompressionContext()
                try {
                    dctx.loadDictionary(dd)
                    assertContentEquals(sample, dctx.decompress(first, sample.size))
                    assertContentEquals(sample, dctx.decompress(second, sample.size))
                } finally {
                    dctx.close()
                }
            } finally {
                cctx.close()
            }
        } finally {
            cd.close()
            dd.close()
        }
    }

    @Test
    fun unknownSizeFrameWithDictionaryDecompresses() {
        val dict = ByteArray(2048) { (it * 13 + 1).toByte() }
        val compressor = ZstdCompressor()
        try {
            compressor.setParameter(ZstdParameter.CONTENT_SIZE_FLAG, false)
            compressor.loadDictionary(dict)
            val compressed = compressor.compress(sample) + compressor.finish()
            assertEquals(Zstd.CONTENTSIZE_UNKNOWN, Zstd.frameContentSize(compressed))
            assertContentEquals(sample, Zstd.decompressUsingDict(compressed, dict))
        } finally {
            compressor.close()
        }
    }

    @Test
    fun streamingLoopsWithTinyOutputChunks() {
        val input = sample.copyOf(8 * 1024)
        val cctx = ZstdCompressionContext()
        val compressed = try {
            cctx.setParameter(ZstdParameter.CONTENT_SIZE_FLAG, false)
            cctx.compressStream(input, ZstdEndDirective.END, outputChunkSize = 7).data
        } finally {
            cctx.close()
        }
        assertEquals(Zstd.CONTENTSIZE_UNKNOWN, Zstd.frameContentSize(compressed))

        val dctx = ZstdDecompressionContext()
        val output = try {
            dctx.decompressStream(compressed, outputChunkSize = 5)
        } finally {
            dctx.close()
        }
        assertEquals(0L, output.hint)
        assertContentEquals(input, output.data)
    }

    @Test
    fun memoryEstimatesCoverAllocatedContexts() {
        val cctx = ZstdCompressionContext()
        try {
            val compressed = cctx.compress(sample)
            val estimated = Zstd.estimateCompressionMemory(Zstd.defaultCompressionLevel)
            assertTrue(cctx.memoryUsageBytes <= estimated, "actual ${cctx.memoryUsageBytes} > $estimated")

            val dctx = ZstdDecompressionContext()
            try {
                assertContentEquals(sample, dctx.decompress(compressed, sample.size))
                val estimatedDecompression = Zstd.estimateDecompressionMemory(compressed)
                assertTrue(
                    dctx.memoryUsageBytes <= estimatedDecompression,
                    "actual ${dctx.memoryUsageBytes} > $estimatedDecompression",
                )
            } finally {
                dctx.close()
            }
        } finally {
            cctx.close()
        }
    }

    @Test
    fun exactOutputBufferSizeDoesNotLeaveFrameOpen() {
        val data = "abcde".encodeToByteArray()
        val cctx = ZstdCompressionContext()
        try {
            // 1-byte compression chunks exercise the "frame ended exactly on a
            // full output buffer" path.
            val compressed = cctx.compressStream(
                data,
                ZstdEndDirective.END,
                outputChunkSize = 1,
            ).data
            val dctx = ZstdDecompressionContext()
            try {
                // The output buffer is exactly the decompressed size, and the
                // whole frame is consumed in the first call.
                val restored = dctx.decompressStream(compressed, outputChunkSize = data.size)
                assertEquals(0L, restored.hint)
                assertContentEquals(data, restored.data)
            } finally {
                dctx.close()
            }
        } finally {
            cctx.close()
        }
    }

    @Test
    fun externalThreadPoolWorksWhenSupported() {
        if (!Zstd.threadPoolSupported) return
        val pool = ZstdThreadPool(2)
        try {
            val cctx = ZstdCompressionContext()
            try {
                cctx.referenceThreadPool(pool)
                cctx.setParameter(ZstdParameter.NB_WORKERS, 2)
                val compressed = cctx.compress(sample)
                assertContentEquals(sample, Zstd.decompress(compressed))
            } finally {
                cctx.close()
            }
        } finally {
            pool.close()
        }
    }

    @Test
    fun errorNamesComeFromZstd() {
        assertEquals("No error detected", Zstd.errorName(ZstdErrorCode.NO_ERROR))
        assertEquals("Unknown frame descriptor", Zstd.errorName(ZstdErrorCode.PREFIX_UNKNOWN))
    }

    @Test
    fun contextParametersAreApplied() {
        val cctx = ZstdCompressionContext()
        try {
            cctx.setParameter(ZstdParameter.COMPRESSION_LEVEL, 10)
            cctx.setParameter(ZstdParameter.CHECKSUM_FLAG, true)
            val compressed = cctx.compress(sample)
            // Checksum adds 4 bytes to the frame; the stream still decodes.
            assertContentEquals(sample, Zstd.decompress(compressed))
        } finally {
            cctx.close()
        }
    }
}

/** Test-local sink (the library's sink is internal to the main compilation). */
private class TestByteArraySink {
    private val chunks = mutableListOf<ByteArray>()

    fun append(bytes: ByteArray) {
        if (bytes.isNotEmpty()) chunks += bytes
    }

    fun toByteArray(): ByteArray {
        val size = chunks.sumOf { it.size }
        val out = ByteArray(size)
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(out, offset)
            offset += chunk.size
        }
        return out
    }
}
