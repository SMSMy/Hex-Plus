#include <jni.h>

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <string>
#include <vector>

#include "tinyasr.h"
#include "tinylid.h"

// Lightweight on-device dictation engine (dkaraush/tinyasr, Apache-2.0).
// Strict single-language rule: tinyasr_file_new accepts strictly one language code ("ar" or "en").
// Automatic AR/EN detection uses tinylid_detect(..., "ar,en", ...) before calling decode().

static std::atomic<jlong> abandoned{0};

static bool readFileBytes(const std::string &path, std::vector<uint8_t> &out) {
    FILE *f = std::fopen(path.c_str(), "rb");
    if (!f) return false;
    if (std::fseek(f, 0, SEEK_END) != 0) { std::fclose(f); return false; }
    long sz = std::ftell(f);
    if (sz <= 0) { std::fclose(f); return false; }
    std::rewind(f);
    out.resize(static_cast<size_t>(sz));
    const size_t got = std::fread(out.data(), 1, out.size(), f);
    std::fclose(f);
    return got == out.size();
}

static bool readAndConvertPcm(JNIEnv *env, jshortArray samples, jint count, std::vector<float> &pcm) {
    if (!samples || count < 1 || count > env->GetArrayLength(samples)) return false;
    pcm.resize(static_cast<size_t>(count));
    jshort page[2048];
    for (int i = 0; i < count; i += 2048) {
        const int n = std::min(2048, count - i);
        env->GetShortArrayRegion(samples, i, n, page);
        if (env->ExceptionCheck()) return false;
        for (int j = 0; j < n; ++j) {
            pcm[static_cast<size_t>(i + j)] = static_cast<float>(page[j]) / 32768.0f;
        }
    }
    return true;
}

extern "C" JNIEXPORT jlong JNICALL
Java_ly_anoma_hex_speech_TinyAsr_load(JNIEnv *env, jobject, jstring asrPath, jstring vadPath, jint threads) {
    try {
        (void)threads;
        if (!asrPath || !vadPath) return 0;
        const char *asr = env->GetStringUTFChars(asrPath, nullptr);
        if (!asr) return 0;
        const char *vad = env->GetStringUTFChars(vadPath, nullptr);
        if (!vad) { env->ReleaseStringUTFChars(asrPath, asr); return 0; }
        std::string asrStr(asr), vadStr(vad);
        env->ReleaseStringUTFChars(vadPath, vad);
        env->ReleaseStringUTFChars(asrPath, asr);
        std::vector<uint8_t> asrBytes, vadBytes;
        if (!readFileBytes(asrStr, asrBytes) || !readFileBytes(vadStr, vadBytes)) return 0;
        char err[512] = {0};
        tinyasr_models *m = tinyasr_load(asrBytes.data(), asrBytes.size(), vadBytes.data(), vadBytes.size(), err, sizeof(err));
        if (!m) return 0;
        return reinterpret_cast<jlong>(m);
    } catch (...) {
        return 0;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_ly_anoma_hex_speech_TinyAsr_free(JNIEnv *, jobject, jlong handle) {
    if (handle != 0) {
        try { tinyasr_free(reinterpret_cast<tinyasr_models *>(handle)); } catch (...) {}
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_ly_anoma_hex_speech_TinyAsr_loadLid(JNIEnv *env, jobject, jstring lidPath, jstring vadPath, jint threads) {
    try {
        if (!lidPath || !vadPath) return 0;
        const char *lp = env->GetStringUTFChars(lidPath, nullptr);
        if (!lp) return 0;
        const char *vp = env->GetStringUTFChars(vadPath, nullptr);
        if (!vp) { env->ReleaseStringUTFChars(lidPath, lp); return 0; }
        std::string lidStr(lp), vadStr(vp);
        env->ReleaseStringUTFChars(vadPath, vp);
        env->ReleaseStringUTFChars(lidPath, lp);
        std::vector<uint8_t> lidBytes, vadBytes;
        if (!readFileBytes(lidStr, lidBytes) || !readFileBytes(vadStr, vadBytes)) return 0;
        TinylidModel *m = tinylid_load(lidBytes.data(), lidBytes.size());
        if (!m) return 0;
        if (tinylid_set_vad(m, vadBytes.data(), vadBytes.size()) != 0) {
            tinylid_free(m);
            return 0;
        }
        return reinterpret_cast<jlong>(m);
    } catch (...) {
        return 0;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_ly_anoma_hex_speech_TinyAsr_freeLid(JNIEnv *, jobject, jlong handle) {
    if (handle != 0) {
        try { tinylid_free(reinterpret_cast<TinylidModel *>(handle)); } catch (...) {}
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_ly_anoma_hex_speech_TinyAsr_detectLanguage(JNIEnv *env, jobject, jlong lidHandle, jshortArray samples,
                                                 jint count, jstring candidates) {
    try {
        auto *lid = reinterpret_cast<TinylidModel *>(lidHandle);
        if (!lid || !samples || !candidates) return nullptr;
        std::vector<float> pcm;
        if (!readAndConvertPcm(env, samples, count, pcm)) return nullptr;
        const char *candChars = env->GetStringUTFChars(candidates, nullptr);
        if (!candChars) return nullptr;
        std::string candStr(candChars);
        env->ReleaseStringUTFChars(candidates, candChars);
        char lang[32] = {0};
        float prob = 0.0f;
        const int32_t rc = tinylid_detect(lid, pcm.data(), pcm.size(), candStr.c_str(), lang, sizeof(lang), &prob);
        if (rc != 1 || lang[0] == '\0') return nullptr;
        return env->NewStringUTF(lang);
    } catch (...) {
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_ly_anoma_hex_speech_TinyAsr_abort(JNIEnv *, jobject, jlong job) {
    abandoned.store(job);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_ly_anoma_hex_speech_TinyAsr_decode(JNIEnv *env, jobject, jlong handle, jshortArray samples, jint count,
                                        jstring language, jint beam, jlong job) {
    try {
        auto *m = reinterpret_cast<tinyasr_models *>(handle);
        if (!m || !samples || !language || abandoned.load() == job) return nullptr;
        const char *langChars = env->GetStringUTFChars(language, nullptr);
        if (!langChars) return nullptr;
        std::string lang(langChars);
        env->ReleaseStringUTFChars(language, langChars);
        // Strict single-language validation: tinyasr requires exactly one language code.
        if (lang.empty() || lang.find(',') != std::string::npos) return nullptr;

        std::vector<float> pcm;
        if (!readAndConvertPcm(env, samples, count, pcm)) return nullptr;

        char err[512] = {0};
        tinyasr_file *f = tinyasr_file_new(m, lang.c_str(), static_cast<uint32_t>(std::max(1, beam)), err, sizeof(err));
        if (!f) return nullptr;
        struct FileGuard {
            tinyasr_file *file;
            ~FileGuard() { tinyasr_file_free(file); }
        } guard{f};

        std::string out;
        const size_t chunk = 16000;
        bool aborted = false;
        for (size_t off = 0; off < pcm.size(); off += chunk) {
            if (abandoned.load() == job) { aborted = true; break; }
            const size_t n = std::min(chunk, pcm.size() - off);
            tinyasr_file_push(f, pcm.data() + off, n);
            while (const char *piece = tinyasr_file_next(f)) {
                if (piece[0] == '\0' || std::strcmp(piece, "[]") == 0) continue;
                if (!out.empty()) out.push_back('\n');
                out.append(piece);
            }
        }
        if (aborted || abandoned.load() == job) return nullptr;
        tinyasr_file_finish(f);
        while (const char *piece = tinyasr_file_next(f)) {
            if (piece[0] == '\0' || std::strcmp(piece, "[]") == 0) continue;
            if (!out.empty()) out.push_back('\n');
            out.append(piece);
        }
        if (abandoned.load() == job) return nullptr;

        auto result = env->NewByteArray(static_cast<jsize>(out.size()));
        if (result && !out.empty()) {
            env->SetByteArrayRegion(result, 0, static_cast<jsize>(out.size()),
                                    reinterpret_cast<const jbyte *>(out.data()));
        }
        return result;
    } catch (...) {
        return nullptr;
    }
}
