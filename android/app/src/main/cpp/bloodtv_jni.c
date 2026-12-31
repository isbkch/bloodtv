#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include "bloodtv_core.h"

static jstring take_blood_string(JNIEnv *env, uint8_t *ptr, uint64_t len) {
    if (ptr == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    (void)len;
    jstring result = (*env)->NewStringUTF(env, (const char *)ptr);
    bloodtv_free(ptr);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeVersion(JNIEnv *env, jclass clazz) {
    (void)clazz;
    blood_thread_enter();
    uint64_t len = 0;
    uint8_t *ptr = bloodtv_version(&len);
    jstring out = take_blood_string(env, ptr, len);
    blood_thread_leave();
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeSampleChannelsJson(JNIEnv *env, jclass clazz) {
    (void)clazz;
    blood_thread_enter();
    uint64_t len = 0;
    uint8_t *ptr = bloodtv_sample_channels_json(&len);
    jstring out = take_blood_string(env, ptr, len);
    blood_thread_leave();
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeParseM3uJson(JNIEnv *env, jclass clazz, jbyteArray rawBytes) {
    (void)clazz;
    if (rawBytes == NULL) {
        return (*env)->NewStringUTF(env, "{\"epg_url\":\"\",\"channels\":[],\"groups\":[]}");
    }
    jsize n = (*env)->GetArrayLength(env, rawBytes);
    jbyte *buf = (*env)->GetByteArrayElements(env, rawBytes, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_parse_m3u_json((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, rawBytes, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeParseXtreamJson(JNIEnv *env, jclass clazz, jbyteArray reqJson) {
    (void)clazz;
    if (reqJson == NULL) {
        return (*env)->NewStringUTF(env, "{\"epg_url\":\"\",\"channels\":[],\"groups\":[]}");
    }
    jsize n = (*env)->GetArrayLength(env, reqJson);
    jbyte *buf = (*env)->GetByteArrayElements(env, reqJson, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_parse_xtream_json((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, reqJson, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeFilterChannelsJson(JNIEnv *env, jclass clazz, jbyteArray reqJson) {
    (void)clazz;
    if (reqJson == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }
    jsize n = (*env)->GetArrayLength(env, reqJson);
    jbyte *buf = (*env)->GetByteArrayElements(env, reqJson, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_filter_channels_json((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, reqJson, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeParseXmltvJson(
    JNIEnv *env,
    jclass clazz,
    jbyteArray xmlBytes,
    jbyteArray channelIdsJson,
    jlong nowUnix,
    jlong windowSecs
) {
    (void)clazz;
    if (xmlBytes == NULL || channelIdsJson == NULL) {
        return (*env)->NewStringUTF(env, "{\"total_programs\":0,\"entries\":[]}");
    }
    jsize xml_n = (*env)->GetArrayLength(env, xmlBytes);
    jbyte *xml_buf = (*env)->GetByteArrayElements(env, xmlBytes, NULL);
    jsize ids_n = (*env)->GetArrayLength(env, channelIdsJson);
    jbyte *ids_buf = (*env)->GetByteArrayElements(env, channelIdsJson, NULL);

    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_parse_xmltv_json(
        (const uint8_t *)xml_buf,
        (size_t)(xml_n > 0 ? xml_n : 0),
        (const uint8_t *)ids_buf,
        (size_t)(ids_n > 0 ? ids_n : 0),
        (int64_t)nowUnix,
        (int64_t)windowSecs,
        &out_len
    );
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();

    (*env)->ReleaseByteArrayElements(env, xmlBytes, xml_buf, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, channelIdsJson, ids_buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeParseXtreamSeriesJson(JNIEnv *env, jclass clazz, jbyteArray reqJson) {
    (void)clazz;
    if (reqJson == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }
    jsize n = (*env)->GetArrayLength(env, reqJson);
    jbyte *buf = (*env)->GetByteArrayElements(env, reqJson, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_parse_xtream_series_json((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, reqJson, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeParseXtreamSeriesInfoJson(JNIEnv *env, jclass clazz, jbyteArray reqJson) {
    (void)clazz;
    if (reqJson == NULL) {
        return (*env)->NewStringUTF(env, "{\"series_id\":\"\",\"name\":\"\",\"plot\":\"\",\"cover\":\"\",\"seasons\":[],\"episodes\":[]}");
    }
    jsize n = (*env)->GetArrayLength(env, reqJson);
    jbyte *buf = (*env)->GetByteArrayElements(env, reqJson, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_parse_xtream_series_info_json((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, reqJson, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeParseBackupJson(JNIEnv *env, jclass clazz, jbyteArray rawBytes) {
    (void)clazz;
    if (rawBytes == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    jsize n = (*env)->GetArrayLength(env, rawBytes);
    jbyte *buf = (*env)->GetByteArrayElements(env, rawBytes, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_parse_backup_json((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, rawBytes, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeSyncAddressJson(JNIEnv *env, jclass clazz, jbyteArray rawBytes) {
    (void)clazz;
    if (rawBytes == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    jsize n = (*env)->GetArrayLength(env, rawBytes);
    jbyte *buf = (*env)->GetByteArrayElements(env, rawBytes, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_sync_address_json((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, rawBytes, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeSyncRequestPath(JNIEnv *env, jclass clazz, jbyteArray rawBytes) {
    (void)clazz;
    if (rawBytes == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    jsize n = (*env)->GetArrayLength(env, rawBytes);
    jbyte *buf = (*env)->GetByteArrayElements(env, rawBytes, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_sync_request_path((const uint8_t *)buf, (size_t)(n > 0 ? n : 0), &out_len);
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, rawBytes, buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeOpenSyncReplyJson(JNIEnv *env, jclass clazz, jbyteArray sealed, jbyteArray reqJson) {
    (void)clazz;
    if (sealed == NULL || reqJson == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    jsize sealed_n = (*env)->GetArrayLength(env, sealed);
    jbyte *sealed_buf = (*env)->GetByteArrayElements(env, sealed, NULL);
    jsize req_n = (*env)->GetArrayLength(env, reqJson);
    jbyte *req_buf = (*env)->GetByteArrayElements(env, reqJson, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_open_sync_reply_json(
        (const uint8_t *)sealed_buf,
        (size_t)(sealed_n > 0 ? sealed_n : 0),
        (const uint8_t *)req_buf,
        (size_t)(req_n > 0 ? req_n : 0),
        &out_len
    );
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, sealed, sealed_buf, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, reqJson, req_buf, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_bloodtv_tv_NativeCore_nativeAndroidReleaseJson(JNIEnv *env, jclass clazz, jbyteArray raw, jbyteArray current) {
    (void)clazz;
    if (raw == NULL || current == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    jsize raw_n = (*env)->GetArrayLength(env, raw);
    jbyte *raw_buf = (*env)->GetByteArrayElements(env, raw, NULL);
    jsize current_n = (*env)->GetArrayLength(env, current);
    jbyte *current_buf = (*env)->GetByteArrayElements(env, current, NULL);
    blood_thread_enter();
    uint64_t out_len = 0;
    uint8_t *ptr = bloodtv_android_release_json(
        (const uint8_t *)raw_buf,
        (size_t)(raw_n > 0 ? raw_n : 0),
        (const uint8_t *)current_buf,
        (size_t)(current_n > 0 ? current_n : 0),
        &out_len
    );
    jstring out = take_blood_string(env, ptr, out_len);
    blood_thread_leave();
    (*env)->ReleaseByteArrayElements(env, raw, raw_buf, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, current, current_buf, JNI_ABORT);
    return out;
}
