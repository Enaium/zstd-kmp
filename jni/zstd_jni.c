/*
 * JNI bridge for the zstd-kmp JVM/Android targets.
 *
 * All functions exchange primitives and byte arrays only. zstd's size_t
 * results are normalized to:
 *   >= 0 : successful byte count
 *   <  0 : -ZSTD_ErrorCode
 * so the Kotlin common layer can construct a ZstdException without
 * platform-specific knowledge.
 */
#include <jni.h>
#include <stdint.h>
#include <stddef.h>
#define ZSTD_STATIC_LINKING_ONLY
#include "zstd.h"
#include "zstd_errors.h"

static jbyte empty_byte = 0;

static jint normalize(size_t result) {
    if (ZSTD_isError(result)) {
        return -(jint)ZSTD_getErrorCode(result);
    }
    return (jint)result;
}

static jlong normalize_long(size_t result) {
    if (ZSTD_isError(result)) {
        return -(jlong)ZSTD_getErrorCode(result);
    }
    return (jlong)result;
}

static jbyte* get_bytes(JNIEnv* env, jbyteArray array, jsize* length) {
    *length = (*env)->GetArrayLength(env, array);
    if (*length == 0) {
        return &empty_byte;
    }
    return (*env)->GetByteArrayElements(env, array, NULL);
}

static void release_bytes(JNIEnv* env, jbyteArray array, jbyte* bytes, jint mode) {
    if (bytes != &empty_byte && bytes != NULL) {
        (*env)->ReleaseByteArrayElements(env, array, bytes, mode);
    }
}

#define ERROR_OOM (-(jint)ZSTD_error_memory_allocation)

/* ---------------------------------------------------------------- version */

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_versionNumber(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_versionNumber();
}

JNIEXPORT jstring JNICALL Java_cn_enaium_zstd_Jni_versionString(JNIEnv* env, jobject self) {
    (void)self;
    return (*env)->NewStringUTF(env, ZSTD_versionString());
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_minCLevel(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_minCLevel();
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_maxCLevel(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_maxCLevel();
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_defaultCLevel(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_defaultCLevel();
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cStreamInSize(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_CStreamInSize();
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cStreamOutSize(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_CStreamOutSize();
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dStreamInSize(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_DStreamInSize();
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dStreamOutSize(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jint)ZSTD_DStreamOutSize();
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_compressBound(JNIEnv* env, jobject self, jint sourceSize) {
    (void)env; (void)self;
    return normalize(ZSTD_compressBound((size_t)sourceSize));
}

JNIEXPORT jstring JNICALL Java_cn_enaium_zstd_Jni_errorName(JNIEnv* env, jobject self, jint errorCode) {
    (void)self;
    const char* name = ZSTD_getErrorString((ZSTD_ErrorCode)errorCode);
    if (name == NULL) name = "Unknown error code";
    return (*env)->NewStringUTF(env, name);
}

/* ------------------------------------------------------------- one-shot */

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_compress(
        JNIEnv* env, jobject self, jbyteArray dstArray, jbyteArray srcArray, jint level) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || src == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_compress(dst, (size_t)dstLen, src, (size_t)srcLen, level));
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_decompress(
        JNIEnv* env, jobject self, jbyteArray dstArray, jbyteArray srcArray) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || src == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_decompress(dst, (size_t)dstLen, src, (size_t)srcLen));
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_compressUsingDict(
        JNIEnv* env, jobject self, jbyteArray dstArray, jbyteArray srcArray,
        jbyteArray dictArray, jint level) {
    (void)self;
    jsize dstLen, srcLen, dictLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    jbyte* dict = get_bytes(env, dictArray, &dictLen);
    if (dst == NULL || src == NULL || dict == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        release_bytes(env, dictArray, dict, JNI_ABORT);
        return ERROR_OOM;
    }
    ZSTD_CCtx* cctx = ZSTD_createCCtx();
    if (cctx == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        release_bytes(env, dictArray, dict, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_compress_usingDict(
            cctx, dst, (size_t)dstLen, src, (size_t)srcLen, dict, (size_t)dictLen, level));
    ZSTD_freeCCtx(cctx);
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    release_bytes(env, dictArray, dict, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_decompressUsingDict(
        JNIEnv* env, jobject self, jbyteArray dstArray, jbyteArray srcArray, jbyteArray dictArray) {
    (void)self;
    jsize dstLen, srcLen, dictLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    jbyte* dict = get_bytes(env, dictArray, &dictLen);
    if (dst == NULL || src == NULL || dict == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        release_bytes(env, dictArray, dict, JNI_ABORT);
        return ERROR_OOM;
    }
    ZSTD_DCtx* dctx = ZSTD_createDCtx();
    if (dctx == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        release_bytes(env, dictArray, dict, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_decompress_usingDict(
            dctx, dst, (size_t)dstLen, src, (size_t)srcLen, dict, (size_t)dictLen));
    ZSTD_freeDCtx(dctx);
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    release_bytes(env, dictArray, dict, JNI_ABORT);
    return result;
}

/* ---------------------------------------------------------- introspection */

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_frameContentSize(
        JNIEnv* env, jobject self, jbyteArray srcArray) {
    (void)self;
    jsize srcLen;
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (src == NULL) return (jlong)ZSTD_CONTENTSIZE_ERROR;
    unsigned long long result = ZSTD_getFrameContentSize(src, (size_t)srcLen);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return (jlong)result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_findFrameCompressedSize(
        JNIEnv* env, jobject self, jbyteArray srcArray) {
    (void)self;
    jsize srcLen;
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (src == NULL) return ERROR_OOM;
    jint result = normalize(ZSTD_findFrameCompressedSize(src, (size_t)srcLen));
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dictIdFromFrame(
        JNIEnv* env, jobject self, jbyteArray srcArray) {
    (void)self;
    jsize srcLen;
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (src == NULL) return 0;
    jint result = (jint)ZSTD_getDictID_fromFrame(src, (size_t)srcLen);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dictIdFromDictionary(
        JNIEnv* env, jobject self, jbyteArray dictArray) {
    (void)self;
    jsize dictLen;
    jbyte* dict = get_bytes(env, dictArray, &dictLen);
    if (dict == NULL) return 0;
    jint result = (jint)ZSTD_getDictID_fromDict(dict, (size_t)dictLen);
    release_bytes(env, dictArray, dict, JNI_ABORT);
    return result;
}

/* ----------------------------------------------------------- compression */

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_createCCtx(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jlong)(uintptr_t)ZSTD_createCCtx();
}

JNIEXPORT void JNICALL Java_cn_enaium_zstd_Jni_freeCCtx(JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    ZSTD_freeCCtx((ZSTD_CCtx*)(uintptr_t)handle);
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxSetParameter(
        JNIEnv* env, jobject self, jlong handle, jint parameter, jint value) {
    (void)env; (void)self;
    return normalize(ZSTD_CCtx_setParameter(
            (ZSTD_CCtx*)(uintptr_t)handle, (ZSTD_cParameter)parameter, value));
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxSetPledgedSourceSize(
        JNIEnv* env, jobject self, jlong handle, jlong size) {
    (void)env; (void)self;
    return normalize(ZSTD_CCtx_setPledgedSrcSize(
            (ZSTD_CCtx*)(uintptr_t)handle, (unsigned long long)size));
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxReset(
        JNIEnv* env, jobject self, jlong handle, jint directive) {
    (void)env; (void)self;
    return normalize(ZSTD_CCtx_reset(
            (ZSTD_CCtx*)(uintptr_t)handle, (ZSTD_ResetDirective)directive));
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxLoadDictionary(
        JNIEnv* env, jobject self, jlong handle, jbyteArray dictArray) {
    (void)self;
    jsize dictLen;
    jbyte* dict = get_bytes(env, dictArray, &dictLen);
    if (dict == NULL) return ERROR_OOM;
    jint result = normalize(ZSTD_CCtx_loadDictionary(
            (ZSTD_CCtx*)(uintptr_t)handle, dict, (size_t)dictLen));
    release_bytes(env, dictArray, dict, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxRefCDict(
        JNIEnv* env, jobject self, jlong handle, jlong cdict) {
    (void)env; (void)self;
    return normalize(ZSTD_CCtx_refCDict(
            (ZSTD_CCtx*)(uintptr_t)handle, (const ZSTD_CDict*)(uintptr_t)cdict));
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxCompress2(
        JNIEnv* env, jobject self, jbyteArray dstArray, jlong handle, jbyteArray srcArray) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || src == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_compress2(
            (ZSTD_CCtx*)(uintptr_t)handle, dst, (size_t)dstLen, src, (size_t)srcLen));
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxCompressStream(
        JNIEnv* env, jobject self, jbyteArray dstArray, jlong handle,
        jbyteArray srcArray, jint srcOffset, jint srcSize, jint endOp, jintArray resultArray) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* srcBase = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || srcBase == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, srcBase, JNI_ABORT);
        return ERROR_OOM;
    }
    jbyte* src = srcSize > 0 ? srcBase + srcOffset : &empty_byte;
    ZSTD_outBuffer out = { dst, (size_t)dstLen, 0 };
    ZSTD_inBuffer in = { src, (size_t)srcSize, 0 };
    size_t raw = ZSTD_compressStream2(
            (ZSTD_CCtx*)(uintptr_t)handle, &out, &in, (ZSTD_EndDirective)endOp);
    jint values[2] = { (jint)out.pos, (jint)in.pos };
    (*env)->SetIntArrayRegion(env, resultArray, 0, 2, values);
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, srcBase, JNI_ABORT);
    return normalize(raw);
}

/* --------------------------------------------------------- decompression */

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_createDCtx(JNIEnv* env, jobject self) {
    (void)env; (void)self;
    return (jlong)(uintptr_t)ZSTD_createDCtx();
}

JNIEXPORT void JNICALL Java_cn_enaium_zstd_Jni_freeDCtx(JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    ZSTD_freeDCtx((ZSTD_DCtx*)(uintptr_t)handle);
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dctxSetParameter(
        JNIEnv* env, jobject self, jlong handle, jint parameter, jint value) {
    (void)env; (void)self;
    return normalize(ZSTD_DCtx_setParameter(
            (ZSTD_DCtx*)(uintptr_t)handle, (ZSTD_dParameter)parameter, value));
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dctxReset(
        JNIEnv* env, jobject self, jlong handle, jint directive) {
    (void)env; (void)self;
    return normalize(ZSTD_DCtx_reset(
            (ZSTD_DCtx*)(uintptr_t)handle, (ZSTD_ResetDirective)directive));
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dctxLoadDictionary(
        JNIEnv* env, jobject self, jlong handle, jbyteArray dictArray) {
    (void)self;
    jsize dictLen;
    jbyte* dict = get_bytes(env, dictArray, &dictLen);
    if (dict == NULL) return ERROR_OOM;
    jint result = normalize(ZSTD_DCtx_loadDictionary(
            (ZSTD_DCtx*)(uintptr_t)handle, dict, (size_t)dictLen));
    release_bytes(env, dictArray, dict, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dctxRefDDict(
        JNIEnv* env, jobject self, jlong handle, jlong ddict) {
    (void)env; (void)self;
    return normalize(ZSTD_DCtx_refDDict(
            (ZSTD_DCtx*)(uintptr_t)handle, (const ZSTD_DDict*)(uintptr_t)ddict));
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dctxDecompressDCtx(
        JNIEnv* env, jobject self, jbyteArray dstArray, jlong handle, jbyteArray srcArray) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || src == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_decompressDCtx(
            (ZSTD_DCtx*)(uintptr_t)handle, dst, (size_t)dstLen, src, (size_t)srcLen));
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dctxDecompressStream(
        JNIEnv* env, jobject self, jbyteArray dstArray, jlong handle,
        jbyteArray srcArray, jint srcOffset, jint srcSize, jintArray resultArray) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* srcBase = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || srcBase == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, srcBase, JNI_ABORT);
        return ERROR_OOM;
    }
    jbyte* src = srcSize > 0 ? srcBase + srcOffset : &empty_byte;
    ZSTD_outBuffer out = { dst, (size_t)dstLen, 0 };
    ZSTD_inBuffer in = { src, (size_t)srcSize, 0 };
    size_t raw = ZSTD_decompressStream((ZSTD_DCtx*)(uintptr_t)handle, &out, &in);
    jint values[2] = { (jint)out.pos, (jint)in.pos };
    (*env)->SetIntArrayRegion(env, resultArray, 0, 2, values);
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, srcBase, JNI_ABORT);
    return normalize(raw);
}

/* ------------------------------------------------------------ dictionaries */

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_createCDict(
        JNIEnv* env, jobject self, jbyteArray dictArray, jint level) {
    (void)self;
    jsize dictLen;
    jbyte* dict = get_bytes(env, dictArray, &dictLen);
    if (dict == NULL) return 0;
    ZSTD_CDict* cdict = ZSTD_createCDict(dict, (size_t)dictLen, level);
    release_bytes(env, dictArray, dict, JNI_ABORT);
    return (jlong)(uintptr_t)cdict;
}

JNIEXPORT void JNICALL Java_cn_enaium_zstd_Jni_freeCDict(JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    ZSTD_freeCDict((ZSTD_CDict*)(uintptr_t)handle);
}

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_createDDict(
        JNIEnv* env, jobject self, jbyteArray dictArray) {
    (void)self;
    jsize dictLen;
    jbyte* dict = get_bytes(env, dictArray, &dictLen);
    if (dict == NULL) return 0;
    ZSTD_DDict* ddict = ZSTD_createDDict(dict, (size_t)dictLen);
    release_bytes(env, dictArray, dict, JNI_ABORT);
    return (jlong)(uintptr_t)ddict;
}

JNIEXPORT void JNICALL Java_cn_enaium_zstd_Jni_freeDDict(JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    ZSTD_freeDDict((ZSTD_DDict*)(uintptr_t)handle);
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_compressUsingCDict(
        JNIEnv* env, jobject self, jbyteArray dstArray, jlong handle,
        jbyteArray srcArray, jlong cdict) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || src == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_compress_usingCDict(
            (ZSTD_CCtx*)(uintptr_t)handle, dst, (size_t)dstLen, src, (size_t)srcLen,
            (const ZSTD_CDict*)(uintptr_t)cdict));
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_decompressUsingDDict(
        JNIEnv* env, jobject self, jbyteArray dstArray, jlong handle,
        jbyteArray srcArray, jlong ddict) {
    (void)self;
    jsize dstLen, srcLen;
    jbyte* dst = get_bytes(env, dstArray, &dstLen);
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (dst == NULL || src == NULL) {
        release_bytes(env, dstArray, dst, 0);
        release_bytes(env, srcArray, src, JNI_ABORT);
        return ERROR_OOM;
    }
    jint result = normalize(ZSTD_decompress_usingDDict(
            (ZSTD_DCtx*)(uintptr_t)handle, dst, (size_t)dstLen, src, (size_t)srcLen,
            (const ZSTD_DDict*)(uintptr_t)ddict));
    release_bytes(env, dstArray, dst, 0);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dictIdFromCDict(
        JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    return (jint)ZSTD_getDictID_fromCDict((const ZSTD_CDict*)(uintptr_t)handle);
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_dictIdFromDDict(
        JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    return (jint)ZSTD_getDictID_fromDDict((const ZSTD_DDict*)(uintptr_t)handle);
}

/* ------------------------------------------------------ memory accounting */

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_cctxMemoryUsage(
        JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    return (jlong)ZSTD_sizeof_CStream((const ZSTD_CStream*)(uintptr_t)handle);
}

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_dctxMemoryUsage(
        JNIEnv* env, jobject self, jlong handle) {
    (void)env; (void)self;
    return (jlong)ZSTD_sizeof_DStream((const ZSTD_DStream*)(uintptr_t)handle);
}

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_estimateCompressionMemory(
        JNIEnv* env, jobject self, jint level, jint windowLog) {
    (void)env; (void)self;
    ZSTD_CCtx_params* params = ZSTD_createCCtxParams();
    if (params == NULL) return -(jlong)ZSTD_error_memory_allocation;
    size_t result = ZSTD_CCtxParams_setParameter(params, ZSTD_c_compressionLevel, level);
    if (!ZSTD_isError(result)) {
        result = ZSTD_CCtxParams_setParameter(params, ZSTD_c_windowLog, windowLog);
    }
    if (!ZSTD_isError(result)) {
        result = ZSTD_estimateCStreamSize_usingCCtxParams(params);
    }
    ZSTD_freeCCtxParams(params);
    return normalize_long(result);
}

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_estimateDecompressionMemory(
        JNIEnv* env, jobject self, jbyteArray srcArray) {
    (void)self;
    jsize srcLen;
    jbyte* src = get_bytes(env, srcArray, &srcLen);
    if (src == NULL) return -(jlong)ZSTD_error_memory_allocation;
    size_t result = ZSTD_estimateDStreamSize_fromFrame(src, (size_t)srcLen);
    release_bytes(env, srcArray, src, JNI_ABORT);
    return normalize_long(result);
}

/* -------------------------------------------------------- thread pool */

JNIEXPORT jlong JNICALL Java_cn_enaium_zstd_Jni_createThreadPool(
        JNIEnv* env, jobject self, jint numThreads) {
    (void)env; (void)self;
    return (jlong)(uintptr_t)ZSTD_createThreadPool((size_t)numThreads);
}

JNIEXPORT void JNICALL Java_cn_enaium_zstd_Jni_freeThreadPool(
        JNIEnv* env, jobject self, jlong pool) {
    (void)env; (void)self;
    ZSTD_freeThreadPool((ZSTD_threadPool*)(uintptr_t)pool);
}

JNIEXPORT jint JNICALL Java_cn_enaium_zstd_Jni_cctxRefThreadPool(
        JNIEnv* env, jobject self, jlong handle, jlong pool) {
    (void)env; (void)self;
    return normalize(ZSTD_CCtx_refThreadPool(
            (ZSTD_CCtx*)(uintptr_t)handle, (ZSTD_threadPool*)(uintptr_t)pool));
}
