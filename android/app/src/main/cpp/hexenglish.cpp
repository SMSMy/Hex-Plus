#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstring>
#include <new>
#include <string>
#include <vector>

#include "transcribe.h"

// Faster English dictation (Labs): NVIDIA's Parakeet TDT-CTC 110M through transcribe.cpp, on the CPU only, from the
// file ModelStore verified. The library is loaded only while that switch is on.

// The dictation the person discarded (✕, or Home's Cancel), by MicCapture's job number, as in hexspeech.cpp.
// transcribe.cpp asks before each stretch of speech it decodes, so a discarded dictation ends there.
static std::atomic<jlong> abandoned{0};
// Why the last load failed (transcribe_status), so the app can tell running out of memory from an unusable file.
static std::atomic<int> failure{TRANSCRIBE_OK};

extern "C" JNIEXPORT jlong JNICALL
Java_ly_anoma_hex_speech_Parakeet_load(JNIEnv *env, jobject, jstring file, jint threads) {
    try {
        // Nothing transcribe.cpp logs reaches logcat: some of it names words it heard.
        static const bool quiet = [] { transcribe_log_set([](transcribe_log_level, const char *, void *) {}, nullptr); return true; }();
        (void) quiet;
        const char *path = env->GetStringUTFChars(file, nullptr);
        if (!path) { failure.store(TRANSCRIBE_ERR_OOM); return 0; }
        transcribe_model_load_params load;
        transcribe_model_load_params_init(&load);
        load.backend = TRANSCRIBE_BACKEND_CPU;
        transcribe_session_params options;
        transcribe_session_params_init(&options);
        options.n_threads = std::clamp<int>(threads, 1, 4);
        transcribe_session *session = nullptr;
        transcribe_status status = TRANSCRIBE_ERR_OOM;
        try {
            status = transcribe_open(path, &load, &options, &session);
        } catch (const std::bad_alloc &) {
            env->ReleaseStringUTFChars(file, path);
            failure.store(TRANSCRIBE_ERR_OOM);
            return 0;
        } catch (...) {
            env->ReleaseStringUTFChars(file, path);
            failure.store(-1);
            return 0;
        }
        env->ReleaseStringUTFChars(file, path);
        failure.store(status);
        return status == TRANSCRIBE_OK ? reinterpret_cast<jlong>(session) : 0;
    } catch (const std::bad_alloc &) {
        failure.store(TRANSCRIBE_ERR_OOM);
        return 0;
    } catch (...) {
        failure.store(-1);
        return 0;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_ly_anoma_hex_speech_Parakeet_outOfMemory(JNIEnv *, jobject) { return failure.load() == TRANSCRIBE_ERR_OOM; }

extern "C" JNIEXPORT void JNICALL
Java_ly_anoma_hex_speech_Parakeet_free(JNIEnv *, jobject, jlong handle) {
    try { transcribe_close(reinterpret_cast<transcribe_session *>(handle)); } catch (...) {}
}

extern "C" JNIEXPORT void JNICALL
Java_ly_anoma_hex_speech_Parakeet_abort(JNIEnv *, jobject, jlong job) { abandoned.store(job); }

extern "C" JNIEXPORT jbyteArray JNICALL
Java_ly_anoma_hex_speech_Parakeet_decode(JNIEnv *env, jobject, jlong handle, jshortArray samples, jint count,
                                          jobjectArray vocabulary, jlong job) {
    try {
    auto session = reinterpret_cast<transcribe_session *>(handle);
    if (!session || !samples || count < 1 || count > env->GetArrayLength(samples)) return nullptr;
    std::vector<float> pcm(count);
    jshort page[2048];
    for (int i = 0; i < count; i += 2048) {
        const int n = std::min(2048, count - i);
        env->GetShortArrayRegion(samples, i, n, page);
        if (env->ExceptionCheck()) return nullptr;
        for (int j = 0; j < n; ++j) pcm[i + j] = page[j] / 32768.0f;
    }
    // Custom vocabulary: transcribe.cpp rescores Parakeet's reading of these terms, in priority order.
    std::vector<std::string> terms;
    const jsize n = vocabulary ? env->GetArrayLength(vocabulary) : 0;
    for (jsize i = 0; i < n; ++i) {
        auto term = static_cast<jstring>(env->GetObjectArrayElement(vocabulary, i));
        if (!term) continue;
        const char *chars = env->GetStringUTFChars(term, nullptr);
        if (chars) { terms.emplace_back(chars); env->ReleaseStringUTFChars(term, chars); }
        env->DeleteLocalRef(term);
        if (env->ExceptionCheck()) return nullptr;
    }
    std::vector<const char *> words;
    for (const auto &term : terms) words.push_back(term.c_str());
    transcribe_run_params params;
    transcribe_run_params_init(&params);
    params.vocabulary = words.empty() ? nullptr : words.data();
    params.n_vocabulary = static_cast<int32_t>(words.size());
    // Each word's start and end, for SentenceEnds (Kotlin): the text is the same with or without them, and they cost
    // no measurable time.
    params.timestamps = TRANSCRIBE_TIMESTAMPS_WORD;
    struct AbortGuard {
        transcribe_session *s;
        ~AbortGuard() { transcribe_set_abort_callback(s, nullptr, nullptr); }
    } clear_abort{session};
    transcribe_set_abort_callback(session, [](void *mine) { return abandoned.load() == *static_cast<const jlong *>(mine); }, &job);
#ifndef NDEBUG
    const auto started = std::chrono::steady_clock::now();
#endif
    const transcribe_status status = transcribe_run(session, pcm.data(), count, &params);
#ifndef NDEBUG
    // As hexspeech.cpp's line: the engine and outcome only, never audio or words.
    const auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - started).count();
    __android_log_print(ANDROID_LOG_DEBUG, "HexSpeech", "english %s in %lld ms, %d samples, %d terms",
                        status == TRANSCRIBE_OK ? "complete" : status == TRANSCRIBE_ERR_ABORTED ? "abandoned" : "failed",
                        static_cast<long long>(ms), count, static_cast<int>(words.size()));
#endif
    if (status != TRANSCRIBE_OK) return nullptr;
    const char *text = transcribe_full_text(session);
    if (!text) return nullptr;
    // The text on the first line, then one "start\tend\tword" line (milliseconds) per word.
    std::string bytes(text);
    for (char &ch : bytes) if (ch == '\n') ch = ' ';
    const int n_words = transcribe_n_words(session);
    for (int i = 0; i < n_words; ++i) {
        transcribe_word word;
        transcribe_word_init(&word);
        if (transcribe_get_word(session, i, &word) != TRANSCRIBE_OK || !word.text) continue;
        bytes += '\n' + std::to_string(word.t0_ms) + '\t' + std::to_string(word.t1_ms) + '\t' + word.text;
    }
    // JNI's modified UTF-8 is not standard UTF-8 (notably for supplementary code points).
    auto result = env->NewByteArray(static_cast<jsize>(bytes.size()));
    if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(bytes.size()), reinterpret_cast<const jbyte *>(bytes.data()));
    return result;
    } catch (...) {
        return nullptr;
    }
}

// Primary on-device speech model: Cohere Transcribe 2 Nano (cohere_v2) through transcribe.cpp. Supports either one
// explicit language ("ar", "en") or automatic language detection over comma-separated allowed_languages ("ar,en"),
// falling back to the first listed language. Text-only output (no word timestamps) with clean style when enabled.
// Returns UTF-8 "<detected_or_empty>\n<transcript_text>", or nullptr on failure/abort.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_ly_anoma_hex_speech_Parakeet_decodeCohere(JNIEnv *env, jobject, jlong handle, jshortArray samples, jint count,
                                               jstring language, jboolean clean, jlong job) {
    try {
    auto session = reinterpret_cast<transcribe_session *>(handle);
    if (!session || !samples || count < 1 || count > env->GetArrayLength(samples) || !language) return nullptr;
    std::vector<float> pcm(count);
    jshort page[2048];
    for (int i = 0; i < count; i += 2048) {
        const int n = std::min(2048, count - i);
        env->GetShortArrayRegion(samples, i, n, page);
        if (env->ExceptionCheck()) return nullptr;
        for (int j = 0; j < n; ++j) pcm[i + j] = page[j] / 32768.0f;
    }
    const char *lang_chars = env->GetStringUTFChars(language, nullptr);
    if (!lang_chars) return nullptr;
    std::string lang_str(lang_chars);
    env->ReleaseStringUTFChars(language, lang_chars);
    std::vector<std::string> languages;
    for (size_t at = 0; languages.size() < 3;) {
        const size_t comma = std::min(lang_str.find(',', at), lang_str.size());
        std::string code = lang_str.substr(at, comma - at);
        if (!code.empty()) languages.push_back(code);
        if (comma == lang_str.size()) break;
        at = comma + 1;
    }
    if (languages.empty()) return nullptr;
    std::vector<const char *> allowed;
    for (const auto &code : languages) allowed.push_back(code.c_str());

    transcribe_run_params params;
    transcribe_run_params_init(&params);
    params.timestamps = TRANSCRIBE_TIMESTAMPS_NONE;
    params.transcript_style = clean ? TRANSCRIBE_TRANSCRIPT_STYLE_CLEAN : TRANSCRIBE_TRANSCRIPT_STYLE_VERBATIM;
    if (languages.size() == 1) {
        params.language = languages[0].c_str();
    } else {
        params.language = nullptr;
        params.allowed_languages = allowed.data();
        params.n_allowed_languages = static_cast<int32_t>(allowed.size());
        params.fallback_language = languages[0].c_str();
        params.min_allowed_mass = 0.0f; // cohere_v2 default 0.9f
    }
    struct AbortGuard {
        transcribe_session *s;
        ~AbortGuard() { transcribe_set_abort_callback(s, nullptr, nullptr); }
    } clear_abort{session};
    transcribe_set_abort_callback(session, [](void *mine) { return abandoned.load() == *static_cast<const jlong *>(mine); }, &job);
#ifndef NDEBUG
    const auto started = std::chrono::steady_clock::now();
#endif
    const transcribe_status status = transcribe_run(session, pcm.data(), count, &params);
#ifndef NDEBUG
    const auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - started).count();
    __android_log_print(ANDROID_LOG_DEBUG, "HexSpeech", "cohere %s in %lld ms, %d samples, lang=%s style=%s",
                        status == TRANSCRIBE_OK ? "complete" : status == TRANSCRIBE_ERR_ABORTED ? "abandoned" : "failed",
                        static_cast<long long>(ms), count, lang_str.c_str(), clean ? "clean" : "verbatim");
#endif
    const bool salvage = status == TRANSCRIBE_ERR_OUTPUT_TRUNCATED || status == TRANSCRIBE_ERR_OUTPUT_REPETITION;
    if (status != TRANSCRIBE_OK && !(salvage && abandoned.load() != job)) return nullptr;
    const char *text = transcribe_full_text(session);
    if (!text || !*text) return nullptr;
    const char *detected = languages.size() > 1 ? transcribe_detected_language(session) : nullptr;
    std::string bytes;
    if (detected && std::strchr(detected, '\n') == nullptr) bytes.append(detected);
    bytes.push_back('\n');
    bytes.append(text);
    auto result = env->NewByteArray(static_cast<jsize>(bytes.size()));
    if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(bytes.size()), reinterpret_cast<const jbyte *>(bytes.data()));
    return result;
    } catch (...) {
        return nullptr;
    }
}
