package ly.anoma.hex.keyboard

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import ly.anoma.hex.speech.AiCallResult
import ly.anoma.hex.speech.AiErrorKind
import ly.anoma.hex.speech.AiExample
import ly.anoma.hex.speech.AiOptions
import ly.anoma.hex.speech.AiPrompts
import ly.anoma.hex.speech.AiTool
import ly.anoma.hex.speech.AiToolCatalog
import ly.anoma.hex.speech.AiToolConfig
import ly.anoma.hex.speech.CancelToken
import ly.anoma.hex.speech.OpenCodeClient

/** Runs assistant requests on one background daemon thread with a sequence number and per-request [CancelToken],
 * posting results back on the main looper only when the request is still current. */
internal class AssistantController {
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "Hex assistant").apply { isDaemon = true } }
    private var seq = 0L
    private var activeToken: CancelToken? = null
    private var activeWarmToken: CancelToken? = null
    private var autoSeq = 0L
    private var activeAutoToken: CancelToken? = null

    /** Main thread: cancels any in-flight request (manual, warm, or auto-check) and invalidates pending callbacks. */
    fun cancel() {
        seq++
        activeToken?.cancel()
        activeToken = null
        cancelWarm()
        cancelAutoCheck()
    }

    fun cancelWarm() {
        activeWarmToken?.cancel()
        activeWarmToken = null
    }

    /** Main thread: pre-warms the OpenCode connection on the background thread (no Keystore decrypt on main thread). */
    fun warm(optionsProvider: () -> AiOptions?) {
        cancelWarm()
        val token = CancelToken()
        activeWarmToken = token
        executor.execute {
            if (token.isCancelled) return@execute
            val options = optionsProvider() ?: return@execute
            if (token.isCancelled) return@execute
            OpenCodeClient.warm(options, token)
            main.post { if (activeWarmToken === token) activeWarmToken = null }
        }
    }

    /** Main thread: cancels any in-flight auto-check without disturbing a manual request. */
    fun cancelAutoCheck() {
        autoSeq++
        activeAutoToken?.cancel()
        activeAutoToken = null
    }

    /** Main thread: starts [tool] on [input]; [optionsProvider] and [examplesProvider] run on the background thread. */
    fun run(
        tool: AiTool,
        input: String,
        keyboardLanguage: String,
        optionsProvider: () -> AiOptions?,
        about: String,
        examplesProvider: () -> List<AiExample>,
        config: AiToolConfig,
        retryBusy: Boolean = true,
        readTimeoutMs: Int = 15_000,
        translationTarget: TranslateTarget = TranslateTarget.Auto,
        onResult: (AiCallResult) -> Unit,
    ) {
        cancel()
        val token = CancelToken()
        activeToken = token
        val mySeq = seq
        dispatch(tool, input, keyboardLanguage, optionsProvider, about, examplesProvider, config,
            retryBusy, readTimeoutMs, translationTarget, token, { mySeq == seq }, {
                if (activeToken === token) activeToken = null
            }, onResult)
    }

    /** Main thread: starts an auto-check request on the background thread without disturbing manual state. */
    fun runAutoCheck(
        tool: AiTool,
        input: String,
        keyboardLanguage: String,
        optionsProvider: () -> AiOptions?,
        about: String,
        examplesProvider: () -> List<AiExample>,
        config: AiToolConfig,
        retryBusy: Boolean = false,
        readTimeoutMs: Int = AutoCheckRules.READ_TIMEOUT_MS,
        onResult: (AiCallResult) -> Unit,
    ) {
        cancelAutoCheck()
        val token = CancelToken()
        activeAutoToken = token
        val mySeq = autoSeq
        dispatch(tool, input, keyboardLanguage, optionsProvider, about, examplesProvider, config,
            retryBusy, readTimeoutMs, TranslateTarget.Auto, token, { mySeq == autoSeq }, {
                if (activeAutoToken === token) activeAutoToken = null
            }, onResult)
    }

    private fun dispatch(
        tool: AiTool,
        input: String,
        keyboardLanguage: String,
        optionsProvider: () -> AiOptions?,
        about: String,
        examplesProvider: () -> List<AiExample>,
        config: AiToolConfig,
        retryBusy: Boolean,
        readTimeoutMs: Int,
        translationTarget: TranslateTarget,
        token: CancelToken,
        isCurrent: () -> Boolean,
        clearActive: () -> Unit,
        onResult: (AiCallResult) -> Unit,
    ) {
        executor.execute {
            val options = optionsProvider()
            if (options == null) {
                main.post {
                    if (isCurrent() && !token.isCancelled) {
                        clearActive()
                        onResult(AiCallResult.Failure(AiErrorKind.NotConfigured))
                    }
                }
                return@execute
            }
            val examples = if (tool.learnStyle) examplesProvider() else emptyList()
            val target = if (tool.id == "translate") AiPrompts.resolveTranslationTarget(translationTarget, input, keyboardLanguage) else null
            val toolPrompt = AiToolCatalog.promptFor(tool, config, target ?: "English")
            val system = AiPrompts.systemPrompt(
                toolPrompt = toolPrompt,
                source = tool.source,
                about = about,
                examples = examples,
                targetLanguage = target,
            )
            val result = OpenCodeClient.complete(
                ai = options,
                system = system,
                user = input,
                token = token,
                retryBusy = retryBusy,
                readTimeoutMs = readTimeoutMs,
            )
            main.post {
                if (isCurrent() && !token.isCancelled) {
                    clearActive()
                    onResult(result)
                }
            }
        }
    }

    fun close() {
        cancel()
        executor.shutdownNow()
    }
}
