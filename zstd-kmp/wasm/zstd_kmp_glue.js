/*
 * Glue between the Emscripten-compiled zstd module (zstd_wasm.js) and the
 * Kotlin js/wasmJs actuals. Call initZstdKmp() before running Kotlin code;
 * afterwards every zstdKmp_* function is a global that Kotlin's external
 * declarations resolve against.
 *
 * Errors: byte-producing functions set a pending error (negative
 * ZSTD_ErrorCode) and return an empty array; Kotlin reads it with
 * zstdKmp_takeError(). Scalar setters return the negative code directly.
 */

export async function initZstdKmp() {
    const imported = await import('./zstd_wasm.js');
    const factory = typeof imported.default === 'function' ? imported.default : imported;
    const Module = await factory();

    const mallocPtr = (len) => Module._malloc(len > 0 ? len : 1);
    const readBytes = (ptr, len) => {
        const out = new Int8Array(len);
        if (len > 0) out.set(Module.HEAP8.subarray(ptr, ptr + len));
        return out;
    };
    const writeBytes = (ptr, bytes) => {
        if (bytes.length > 0) Module.HEAP8.set(bytes, ptr);
    };
    const isErr = (result) => Module._ZSTD_isError(result) !== 0;
    const codeOf = (result) => Module._ZSTD_getErrorCode(result) >>> 0;
    const concat = (chunks, total) => {
        const out = new Int8Array(total);
        let offset = 0;
        for (const chunk of chunks) {
            out.set(chunk, offset);
            offset += chunk.length;
        }
        return out;
    };

    let lastError = 0;
    let lastHint = 0;
    const empty = () => new Int8Array(0);
    const failWith = (negativeCode) => {
        lastError = negativeCode;
        return empty();
    };
    const failFrom = (result) => failWith(-codeOf(result));
    const genericError = () => failWith(-1); // ZSTD_error_GENERIC

    /* ------------------------------------------------------------ version */

    globalThis.zstdKmp_versionNumber = () => Module._ZSTD_versionNumber();
    globalThis.zstdKmp_versionString = () => Module.UTF8ToString(Module._ZSTD_versionString());
    globalThis.zstdKmp_minCLevel = () => Module._ZSTD_minCLevel();
    globalThis.zstdKmp_maxCLevel = () => Module._ZSTD_maxCLevel();
    globalThis.zstdKmp_defaultCLevel = () => Module._ZSTD_defaultCLevel();
    globalThis.zstdKmp_cStreamInSize = () => Module._ZSTD_CStreamInSize();
    globalThis.zstdKmp_cStreamOutSize = () => Module._ZSTD_CStreamOutSize();
    globalThis.zstdKmp_dStreamInSize = () => Module._ZSTD_DStreamInSize();
    globalThis.zstdKmp_dStreamOutSize = () => Module._ZSTD_DStreamOutSize();
    globalThis.zstdKmp_errorName = (code) =>
        Module.UTF8ToString(Module._ZSTD_getErrorString(code));
    globalThis.zstdKmp_takeError = () => {
        const error = lastError;
        lastError = 0;
        return error;
    };
    globalThis.zstdKmp_lastHint = () => lastHint;

    globalThis.zstdKmp_compressBound = (size) => {
        const result = Module._ZSTD_compressBound(size);
        return isErr(result) ? -codeOf(result) : result;
    };

    /* ---------------------------------------------------------- one-shot */

    globalThis.zstdKmp_compress = (src, level) => {
        lastError = 0;
        const srcLen = src.length;
        const srcPtr = mallocPtr(srcLen);
        writeBytes(srcPtr, src);
        const capacity = Module._ZSTD_compressBound(srcLen);
        if (isErr(capacity)) {
            Module._free(srcPtr);
            return failFrom(capacity);
        }
        const dstPtr = mallocPtr(capacity);
        const result = Module._ZSTD_compress(dstPtr, capacity, srcPtr, srcLen, level);
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        if (failed) return failFrom(result);
        return out;
    };

    globalThis.zstdKmp_decompress = (src, capacity) => {
        lastError = 0;
        const srcLen = src.length;
        const srcPtr = mallocPtr(srcLen);
        writeBytes(srcPtr, src);
        const dstPtr = mallocPtr(capacity);
        const result = Module._ZSTD_decompress(dstPtr, capacity, srcPtr, srcLen);
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        if (failed) return failFrom(result);
        return out;
    };

    globalThis.zstdKmp_compressUsingDict = (src, dict, level) => {
        lastError = 0;
        const srcPtr = mallocPtr(src.length);
        const dictPtr = mallocPtr(dict.length);
        writeBytes(srcPtr, src);
        writeBytes(dictPtr, dict);
        const capacity = Module._ZSTD_compressBound(src.length);
        if (isErr(capacity)) {
            Module._free(srcPtr);
            Module._free(dictPtr);
            return failFrom(capacity);
        }
        const dstPtr = mallocPtr(capacity);
        const cctx = Module._ZSTD_createCCtx();
        if (!cctx) {
            Module._free(dstPtr);
            Module._free(srcPtr);
            Module._free(dictPtr);
            return genericError();
        }
        const result = Module._ZSTD_compress_usingDict(
            cctx, dstPtr, capacity, srcPtr, src.length, dictPtr, dict.length, level,
        );
        Module._ZSTD_freeCCtx(cctx);
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        Module._free(dictPtr);
        if (failed) return failFrom(result);
        return out;
    };

    globalThis.zstdKmp_decompressUsingDict = (src, dict, capacity) => {
        lastError = 0;
        const srcPtr = mallocPtr(src.length);
        const dictPtr = mallocPtr(dict.length);
        writeBytes(srcPtr, src);
        writeBytes(dictPtr, dict);
        const dstPtr = mallocPtr(capacity);
        const dctx = Module._ZSTD_createDCtx();
        if (!dctx) {
            Module._free(dstPtr);
            Module._free(srcPtr);
            Module._free(dictPtr);
            return genericError();
        }
        const result = Module._ZSTD_decompress_usingDict(
            dctx, dstPtr, capacity, srcPtr, src.length, dictPtr, dict.length,
        );
        Module._ZSTD_freeDCtx(dctx);
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        Module._free(dictPtr);
        if (failed) return failFrom(result);
        return out;
    };

    /* ----------------------------------------------------- introspection */

    globalThis.zstdKmp_frameContentSize = (src) => {
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const result = Number(Module._ZSTD_getFrameContentSize(srcPtr, src.length));
        Module._free(srcPtr);
        return result;
    };

    globalThis.zstdKmp_findFrameCompressedSize = (src) => {
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const result = Module._ZSTD_findFrameCompressedSize(srcPtr, src.length);
        Module._free(srcPtr);
        return isErr(result) ? -codeOf(result) : result;
    };

    globalThis.zstdKmp_dictIdFromFrame = (src) => {
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const result = Module._ZSTD_getDictID_fromFrame(srcPtr, src.length);
        Module._free(srcPtr);
        return result;
    };

    globalThis.zstdKmp_dictIdFromDictionary = (dict) => {
        const dictPtr = mallocPtr(dict.length);
        writeBytes(dictPtr, dict);
        const result = Module._ZSTD_getDictID_fromDict(dictPtr, dict.length);
        Module._free(dictPtr);
        return result;
    };

    /* ------------------------------------------------------- compression */

    globalThis.zstdKmp_createCCtx = () => Module._ZSTD_createCCtx();
    globalThis.zstdKmp_freeCCtx = (handle) => {
        if (handle) Module._ZSTD_freeCCtx(handle);
    };
    globalThis.zstdKmp_cctxSetParameter = (handle, parameter, value) => {
        if (!handle) return -1;
        const result = Module._ZSTD_CCtx_setParameter(handle, parameter, value);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_cctxSetPledgedSourceSize = (handle, low, high) => {
        if (!handle) return -1;
        const size = BigInt(low >>> 0) | (BigInt(high >>> 0) << 32n);
        const result = Module._ZSTD_CCtx_setPledgedSrcSize(handle, size);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_cctxReset = (handle, directive) => {
        if (!handle) return -1;
        const result = Module._ZSTD_CCtx_reset(handle, directive);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_cctxLoadDictionary = (handle, dict) => {
        if (!handle) return -1;
        const dictPtr = mallocPtr(dict.length);
        writeBytes(dictPtr, dict);
        const result = Module._ZSTD_CCtx_loadDictionary(handle, dictPtr, dict.length);
        Module._free(dictPtr);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_cctxRefCDict = (handle, cdict) => {
        if (!handle) return -1;
        const result = Module._ZSTD_CCtx_refCDict(handle, cdict);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_cctxCompress2 = (handle, src, capacity) => {
        lastError = 0;
        if (!handle) return genericError();
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const dstPtr = mallocPtr(capacity);
        const result = Module._ZSTD_compress2(handle, dstPtr, capacity, srcPtr, src.length);
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        if (failed) return failFrom(result);
        return out;
    };

    globalThis.zstdKmp_cctxCompressStream = (handle, src, endOp, outputChunkSize) => {
        lastError = 0;
        if (!handle) return genericError();
        const srcLen = src.length;
        const srcPtr = mallocPtr(srcLen);
        writeBytes(srcPtr, src);
        const outPtr = mallocPtr(outputChunkSize);
        const outStruct = Module._malloc(12);
        const inStruct = Module._malloc(12);
        Module.HEAPU32[inStruct >> 2] = srcPtr;
        Module.HEAPU32[(inStruct + 4) >> 2] = srcLen;
        Module.HEAPU32[(inStruct + 8) >> 2] = 0;
        Module.HEAPU32[outStruct >> 2] = outPtr;
        Module.HEAPU32[(outStruct + 4) >> 2] = outputChunkSize;
        Module.HEAPU32[(outStruct + 8) >> 2] = 0;

        const chunks = [];
        let total = 0;
        let inputPos = 0;
        let produced = 0;
        let hint = 0;
        const terminal = endOp === 1 || endOp === 2;
        do {
            Module.HEAPU32[(outStruct + 8) >> 2] = 0;
            const raw = Module._ZSTD_compressStream2(handle, outStruct, inStruct, endOp);
            if (isErr(raw)) {
                Module._free(outStruct);
                Module._free(inStruct);
                Module._free(outPtr);
                Module._free(srcPtr);
                return failFrom(raw);
            }
            hint = raw;
            produced = Module.HEAPU32[(outStruct + 8) >> 2];
            inputPos = Module.HEAPU32[(inStruct + 8) >> 2];
            if (produced > 0) {
                chunks.push(readBytes(outPtr, produced));
                total += produced;
            }
        } while (
            inputPos < srcLen ||
            (terminal && hint !== 0) ||
            (!terminal && produced === outputChunkSize)
        );
        lastHint = hint | 0;
        Module._free(outStruct);
        Module._free(inStruct);
        Module._free(outPtr);
        Module._free(srcPtr);
        return concat(chunks, total);
    };

    /* ----------------------------------------------------- decompression */

    globalThis.zstdKmp_createDCtx = () => Module._ZSTD_createDCtx();
    globalThis.zstdKmp_freeDCtx = (handle) => {
        if (handle) Module._ZSTD_freeDCtx(handle);
    };
    globalThis.zstdKmp_dctxSetParameter = (handle, parameter, value) => {
        if (!handle) return -1;
        const result = Module._ZSTD_DCtx_setParameter(handle, parameter, value);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_dctxReset = (handle, directive) => {
        if (!handle) return -1;
        const result = Module._ZSTD_DCtx_reset(handle, directive);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_dctxLoadDictionary = (handle, dict) => {
        if (!handle) return -1;
        const dictPtr = mallocPtr(dict.length);
        writeBytes(dictPtr, dict);
        const result = Module._ZSTD_DCtx_loadDictionary(handle, dictPtr, dict.length);
        Module._free(dictPtr);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_dctxRefDDict = (handle, ddict) => {
        if (!handle) return -1;
        const result = Module._ZSTD_DCtx_refDDict(handle, ddict);
        return isErr(result) ? -codeOf(result) : 0;
    };
    globalThis.zstdKmp_dctxDecompressDCtx = (handle, src, capacity) => {
        lastError = 0;
        if (!handle) return genericError();
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const dstPtr = mallocPtr(capacity);
        const result = Module._ZSTD_decompressDCtx(handle, dstPtr, capacity, srcPtr, src.length);
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        if (failed) return failFrom(result);
        return out;
    };

    globalThis.zstdKmp_dctxDecompressStream = (handle, src, outputChunkSize) => {
        lastError = 0;
        if (!handle) return genericError();
        const srcLen = src.length;
        const srcPtr = mallocPtr(srcLen);
        writeBytes(srcPtr, src);
        const outPtr = mallocPtr(outputChunkSize);
        const outStruct = Module._malloc(12);
        const inStruct = Module._malloc(12);
        Module.HEAPU32[inStruct >> 2] = srcPtr;
        Module.HEAPU32[(inStruct + 4) >> 2] = srcLen;
        Module.HEAPU32[(inStruct + 8) >> 2] = 0;
        Module.HEAPU32[outStruct >> 2] = outPtr;
        Module.HEAPU32[(outStruct + 4) >> 2] = outputChunkSize;
        Module.HEAPU32[(outStruct + 8) >> 2] = 0;

        const chunks = [];
        let total = 0;
        let inputPos = 0;
        let produced = 0;
        let hint = 0;
        do {
            Module.HEAPU32[(outStruct + 8) >> 2] = 0;
            const raw = Module._ZSTD_decompressStream(handle, outStruct, inStruct);
            if (isErr(raw)) {
                Module._free(outStruct);
                Module._free(inStruct);
                Module._free(outPtr);
                Module._free(srcPtr);
                return failFrom(raw);
            }
            hint = raw;
            produced = Module.HEAPU32[(outStruct + 8) >> 2];
            inputPos = Module.HEAPU32[(inStruct + 8) >> 2];
            if (produced > 0) {
                chunks.push(readBytes(outPtr, produced));
                total += produced;
            }
        } while (inputPos < srcLen || (produced === outputChunkSize && hint !== 0));
        lastHint = hint | 0;
        Module._free(outStruct);
        Module._free(inStruct);
        Module._free(outPtr);
        Module._free(srcPtr);
        return concat(chunks, total);
    };

    /* ------------------------------------------------------- dictionaries */

    globalThis.zstdKmp_createCDict = (dict, level) => {
        const dictPtr = mallocPtr(dict.length);
        writeBytes(dictPtr, dict);
        const result = Module._ZSTD_createCDict(dictPtr, dict.length, level);
        Module._free(dictPtr);
        return result;
    };
    globalThis.zstdKmp_freeCDict = (handle) => {
        if (handle) Module._ZSTD_freeCDict(handle);
    };
    globalThis.zstdKmp_createDDict = (dict) => {
        const dictPtr = mallocPtr(dict.length);
        writeBytes(dictPtr, dict);
        const result = Module._ZSTD_createDDict(dictPtr, dict.length);
        Module._free(dictPtr);
        return result;
    };
    globalThis.zstdKmp_freeDDict = (handle) => {
        if (handle) Module._ZSTD_freeDDict(handle);
    };
    globalThis.zstdKmp_compressUsingCDict = (cctx, src, cdict, capacity) => {
        lastError = 0;
        if (!cctx) return genericError();
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const dstPtr = mallocPtr(capacity);
        const result = Module._ZSTD_compress_usingCDict(
            cctx, dstPtr, capacity, srcPtr, src.length, cdict,
        );
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        if (failed) return failFrom(result);
        return out;
    };
    globalThis.zstdKmp_decompressUsingDDict = (dctx, src, ddict, capacity) => {
        lastError = 0;
        if (!dctx) return genericError();
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const dstPtr = mallocPtr(capacity);
        const result = Module._ZSTD_decompress_usingDDict(
            dctx, dstPtr, capacity, srcPtr, src.length, ddict,
        );
        const failed = isErr(result);
        const out = failed ? empty() : readBytes(dstPtr, result);
        Module._free(dstPtr);
        Module._free(srcPtr);
        if (failed) return failFrom(result);
        return out;
    };
    globalThis.zstdKmp_dictIdFromCDict = (handle) => Module._ZSTD_getDictID_fromCDict(handle);
    globalThis.zstdKmp_dictIdFromDDict = (handle) => Module._ZSTD_getDictID_fromDDict(handle);

    /* --------------------------------------------------- memory accounting */

    globalThis.zstdKmp_cctxMemoryUsage = (handle) =>
        handle ? Module._ZSTD_sizeof_CStream(handle) : 0;
    globalThis.zstdKmp_dctxMemoryUsage = (handle) =>
        handle ? Module._ZSTD_sizeof_DStream(handle) : 0;
    globalThis.zstdKmp_estimateCompressionMemory = (level, windowLog) => {
        const params = Module._ZSTD_createCCtxParams();
        if (!params) return -64; // ZSTD_error_memory_allocation
        let result = Module._ZSTD_CCtxParams_setParameter(params, 100, level);
        if (!isErr(result)) {
            result = Module._ZSTD_CCtxParams_setParameter(params, 101, windowLog);
        }
        if (!isErr(result)) {
            result = Module._ZSTD_estimateCStreamSize_usingCCtxParams(params);
        }
        Module._ZSTD_freeCCtxParams(params);
        return isErr(result) ? -codeOf(result) : result;
    };
    globalThis.zstdKmp_estimateDecompressionMemory = (src) => {
        const srcPtr = mallocPtr(src.length);
        writeBytes(srcPtr, src);
        const result = Module._ZSTD_estimateDStreamSize_fromFrame(srcPtr, src.length);
        Module._free(srcPtr);
        return isErr(result) ? -codeOf(result) : result;
    };
}
