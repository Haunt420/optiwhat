package com.example.data.perchance

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.example.util.AppDebugLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

data class PerchanceImageResult(
    val imageBytes: ByteArray,
    val seed: Long,
    val resolvedPrompt: String
)

data class PerchanceTextChunk(
    val deltaText: String,
    val fullText: String,
    val isFinished: Boolean,
    val error: String? = null
)

data class VerificationChallengeState(
    val active: Boolean = false,
    val channel: String = "",
    val reason: String = ""
)

/**
 * Native Android WebView bridge speaking Perchance's exact `ai-text-plugin` and
 * `text-to-image-plugin` postMessage + text-encoder host protocols on a synthetic
 * `https://optihaunt.perchance.org/__bridge__` origin. Zero Gemini / Zero public gallery.
 *
 * Initializes Chromium WebView lazily on first generation request, uses MutableContextWrapper
 * to avoid Activity leaks across rotation while supporting interactive verification dialogs,
 * and handles RenderProcessGone recovery and verification-aware timeouts cleanly.
 */
class PerchanceAiBridge(private val appContext: Context) {

    companion object {
        private const val TAG = "PerchanceAiBridge"
        private const val BRIDGE_ORIGIN = "https://optihaunt.perchance.org"
        private const val BRIDGE_URL = "$BRIDGE_ORIGIN/__bridge__"
        private const val TEXT_SERVER_ORIGIN = "https://text-generation.perchance.org"
        private const val IMAGE_SERVER_ORIGIN = "https://image-generation.perchance.org"

        private const val TEXT_IDLE_TIMEOUT_MS = 45_000L
        private const val IMAGE_TIMEOUT_MS = 180_000L

        private fun isProbablyEmulator(): Boolean {
            return Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.startsWith("unknown") ||
                Build.MODEL.contains("google_sdk") ||
                Build.MODEL.contains("Emulator") ||
                Build.MODEL.contains("Android SDK built for x86") ||
                Build.MANUFACTURER.contains("Genymotion") ||
                Build.HARDWARE.contains("goldfish") ||
                Build.HARDWARE.contains("ranchu") ||
                Build.PRODUCT.contains("sdk_gphone") ||
                Build.PRODUCT.contains("emulator")
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mutableContext = MutableContextWrapper(appContext.applicationContext)
    private var webView: WebView? = null
    @Volatile
    private var readyDeferred = CompletableDeferred<Unit>()
    private var initialized = false

    private val _verificationState = MutableStateFlow(VerificationChallengeState())
    val verificationState: StateFlow<VerificationChallengeState> = _verificationState.asStateFlow()

    private val _imageStatus = MutableStateFlow("")
    val imageStatus: StateFlow<String> = _imageStatus.asStateFlow()

    private val textCallbacks = ConcurrentHashMap<String, (PerchanceTextChunk) -> Unit>()
    private val imageWaiters = ConcurrentHashMap<String, (Result<PerchanceImageResult>) -> Unit>()

    private var hostContainer: ViewGroup? = null

    @Volatile
    private var forceSafeWasm: Boolean = true

    @Volatile
    private var lastRendererCrashAtMs: Long = 0L

    fun isRendererCoolingDown(): Boolean {
        val crashAt = lastRendererCrashAtMs
        return crashAt > 0L && (System.currentTimeMillis() - crashAt) < 4_000L
    }

    fun diagnosticsSummary(): String {
        val ultraSafe = AppDebugLogger.shouldUseUltraSafeFallback()
        return "initialized=$initialized hasWebView=${webView != null} forceSafeWasm=$forceSafeWasm ultraSafe=$ultraSafe " +
            "textCallbacks=${textCallbacks.size} imageWaiters=${imageWaiters.size} " +
            "verify=${_verificationState.value.active}:${_verificationState.value.channel} " +
            "imgStatus='${_imageStatus.value}'"
    }

    /**
     * Attaches the single permanent host container in MainActivity without ever reparenting
     * WebView across Dialog Windows. WebView itself initializes lazily on first AI call.
     */
    fun attachHostContainer(container: ViewGroup) {
        hostContainer = container
        mutableContext.baseContext = container.context
        AppDebugLogger.bridge("BridgeHost", "attachHostContainer ctx=${container.context.javaClass.simpleName} hasWv=${webView != null}")
        val wv = webView ?: return
        mainHandler.post {
            if (wv.parent !== container) {
                (wv.parent as? ViewGroup)?.removeView(wv)
                container.removeAllViews()
                container.addView(wv, fullLayoutParams())
            }
        }
    }

    fun detachHostContainer(container: ViewGroup) {
        if (hostContainer === container) {
            hostContainer = null
            mutableContext.baseContext = appContext.applicationContext
            AppDebugLogger.bridge("BridgeHost", "detachHostContainer hasWv=${webView != null}")
            mainHandler.post {
                val wv = webView ?: return@post
                (wv.parent as? ViewGroup)?.removeView(wv)
            }
        }
    }

    fun dismissVerificationManually() {
        AppDebugLogger.bridge("Verify", "dismissVerificationManually")
        _verificationState.value = VerificationChallengeState(active = false)
        mainHandler.post {
            webView?.evaluateJavascript("window.optihauntSetManualInspect && window.optihauntSetManualInspect(false);", null)
        }
    }

    fun openManualVerification(reason: String = "Inspect or complete Perchance verification below, then tap Done.") {
        AppDebugLogger.bridge("Verify", "openManualVerification reason=$reason")
        _verificationState.value = VerificationChallengeState(
            active = true,
            channel = "manual",
            reason = reason
        )
        mainHandler.post {
            initWebViewInternal()
            val wv = webView
            wv?.requestFocus()
            wv?.evaluateJavascript("window.optihauntSetManualInspect && window.optihauntSetManualInspect(true);", null)
        }
    }

    fun reloadVerificationFrames() {
        AppDebugLogger.bridge("Verify", "reloadVerificationFrames")
        mainHandler.post {
            initWebViewInternal()
            val wv = webView
            if (wv == null) return@post
            wv.evaluateJavascript(
                "if (window.optihauntReloadVerification) { window.optihauntReloadVerification(); } else { window.location.reload(); }",
                null
            )
        }
    }

    private fun fullLayoutParams() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebViewInternal() {
        if (initialized && webView != null) return
        initialized = true
        if (readyDeferred.isCompleted) {
            readyDeferred = CompletableDeferred()
        }

        val ultraSafe = AppDebugLogger.shouldUseUltraSafeFallback()
        AppDebugLogger.memSnapshot("before_webview_init")
        AppDebugLogger.bridge(
            "WebView",
            "initWebViewInternal emulator=${isProbablyEmulator()} forceSafeWasm=$forceSafeWasm ultraSafe=$ultraSafe " +
                "crashStreak=${AppDebugLogger.nativeCrashStreak()} hostAttached=${hostContainer != null}"
        )

        val wv = WebView(mutableContext).apply {
            if (isProbablyEmulator() || ultraSafe) {
                // Avoid hardware SurfaceControl / rendernode allocation issues on emulators or after native crash fallback
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        wv.addJavascriptInterface(JsBridgeInterface(), "AndroidBridge")
        wv.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                consoleMessage?.let {
                    val rawMsg = it.message().orEmpty()
                    val src = it.sourceId()?.substringAfterLast('/')?.take(40) ?: "js"
                    // Filter noisy Cloudflare Turnstile anti-devtools console probes so diagnostics stay readable
                    val isTurnstileDevtoolsProbe = src.startsWith("normal") && (
                        rawMsg.contains("%c%") ||
                            rawMsg == "Error" ||
                            rawMsg == "console.groupEnd" ||
                            rawMsg.startsWith("[object ") ||
                            rawMsg.startsWith("_") ||
                            rawMsg.trimStart().startsWith(":")
                        )
                    if (!isTurnstileDevtoolsProbe) {
                        val lvl = when (it.messageLevel()) {
                            ConsoleMessage.MessageLevel.ERROR -> "E"
                            ConsoleMessage.MessageLevel.WARNING -> "W"
                            else -> "D"
                        }
                        AppDebugLogger.log(lvl, "WebConsole", "$src:${it.lineNumber()} ${rawMsg.take(450)}")
                    }
                    if (it.messageLevel() == ConsoleMessage.MessageLevel.ERROR && !isTurnstileDevtoolsProbe) {
                        Log.w(TAG, "JS[${it.lineNumber()}]: $rawMsg")
                    }
                }
                return true
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                result?.confirm()
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                result?.confirm()
                return true
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (url == BRIDGE_URL || url.startsWith("$BRIDGE_URL?")) {
                    return WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        200,
                        "OK",
                        mapOf("Cache-Control" to "no-store"),
                        ByteArrayInputStream(buildBridgeHtml().toByteArray(Charsets.UTF_8))
                    )
                }
                if (url == "$BRIDGE_ORIGIN/favicon.ico") {
                    return WebResourceResponse(
                        "image/x-icon",
                        "UTF-8",
                        204,
                        "No Content",
                        mapOf("Cache-Control" to "max-age=86400"),
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return null
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                AppDebugLogger.bridge("WebView", "onPageStarted url=${url?.take(120)}")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                AppDebugLogger.bridge("WebView", "onPageFinished url=${url?.take(120)}")
                if (url?.startsWith(BRIDGE_URL) == true && !readyDeferred.isCompleted) {
                    readyDeferred.complete(Unit)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                val reqUrl = request?.url?.toString().orEmpty()
                if (reqUrl.contains("perchance.org") || request?.isForMainFrame == true) {
                    val msg = "WebView error (${error?.errorCode}) main=${request?.isForMainFrame} url=${reqUrl.take(140)}: ${error?.description}"
                    Log.w(TAG, msg)
                    AppDebugLogger.w("WebView", msg)
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                super.onReceivedHttpError(view, request, errorResponse)
                val reqUrl = request?.url?.toString().orEmpty()
                if (reqUrl.contains("perchance.org")) {
                    AppDebugLogger.w("WebViewHTTP", "HTTP ${errorResponse?.statusCode} for ${reqUrl.take(140)}")
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val crashed = detail?.didCrash()
                val prio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.rendererPriorityAtExit() else null
                Log.e(TAG, "WebView renderer gone (didCrash=$crashed prio=$prio)")
                AppDebugLogger.memSnapshot("render_process_gone")
                AppDebugLogger.log(
                    "E",
                    "WebViewRenderer",
                    "onRenderProcessGone didCrash=$crashed prioAtExit=$prio textWaiters=${textCallbacks.size} imgWaiters=${imageWaiters.size}",
                    fsync = true
                )
                handleRendererCrash(view)
                return true
            }
        }

        hostContainer?.let { container ->
            container.removeAllViews()
            container.addView(wv, fullLayoutParams())
        }
        webView = wv
        wv.loadUrl(BRIDGE_URL)
    }

    private fun handleRendererCrash(crashedView: WebView?) {
        val activeView = crashedView ?: webView
        (activeView?.parent as? ViewGroup)?.removeView(activeView)
        runCatching { activeView?.destroy() }
        webView = null
        initialized = false
        forceSafeWasm = true
        lastRendererCrashAtMs = System.currentTimeMillis()
        val oldReady = readyDeferred
        readyDeferred = CompletableDeferred()
        if (!oldReady.isCompleted) {
            oldReady.completeExceptionally(IllegalStateException("WebView renderer restarted"))
        }
        _verificationState.value = VerificationChallengeState(active = false)
        _imageStatus.value = "Renderer restarted (safe WASM mode)…"

        val textEntries = textCallbacks.entries.toList()
        textCallbacks.clear()
        textEntries.forEach { (_, cb) ->
            cb(
                PerchanceTextChunk(
                    deltaText = "",
                    fullText = "",
                    isFinished = true,
                    error = "WebView renderer restarted; retrying..."
                )
            )
        }

        val imgEntries = imageWaiters.entries.toList()
        imageWaiters.clear()
        imgEntries.forEach { (_, waiter) ->
            waiter(Result.failure(IllegalStateException("WebView renderer restarted")))
        }
    }

    private suspend fun awaitBridgeReady() {
        withContext(Dispatchers.Main) { initWebViewInternal() }
        val deferred = readyDeferred
        if (!deferred.isCompleted) deferred.await()
    }

    fun streamText(
        instruction: String,
        startWith: String = "",
        stopSequences: List<String> = emptyList()
    ): Flow<PerchanceTextChunk> = callbackFlow {
        awaitBridgeReady()
        val requestId = "txt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val lastActivityAt = AtomicLong(System.currentTimeMillis())

        textCallbacks[requestId] = { chunk ->
            lastActivityAt.set(System.currentTimeMillis())
            trySend(chunk)
            if (chunk.isFinished || chunk.error != null) {
                textCallbacks.remove(requestId)
                close()
            }
        }

        // Exact ai-text-plugin whitespace marker: replace first space with non-breaking space,
        // or append one if the instruction has no spaces.
        val replaced = instruction.replaceFirst(" ", "\u00a0")
        val safeInstruction = if (replaced.contains('\u00a0')) replaced else "$replaced\u00a0"
        val cleanStartWith = startWith.replace(Regex(" +$"), "")

        val payload = JSONObject().apply {
            put("requestId", requestId)
            put("instruction", safeInstruction)
            put("startWith", cleanStartWith)
            put("stopSequences", JSONArray(stopSequences))
        }.toString()

        withContext(Dispatchers.Main) {
            webView?.evaluateJavascript("window.optihauntStartText($payload);", null)
        }

        // Verification-aware idle timeout so a dead network or wedged embed never hangs forever
        val timeoutJob = launch {
            while (isActive) {
                delay(2_000L)
                if (_verificationState.value.active) {
                    lastActivityAt.set(System.currentTimeMillis())
                    continue
                }
                if (System.currentTimeMillis() - lastActivityAt.get() >= TEXT_IDLE_TIMEOUT_MS) {
                    val cb = textCallbacks.remove(requestId)
                    if (cb != null) {
                        withContext(Dispatchers.Main) {
                            webView?.evaluateJavascript(
                                "window.optihauntStopText(${JSONObject.quote(requestId)});",
                                null
                            )
                        }
                        trySend(
                            PerchanceTextChunk(
                                deltaText = "",
                                fullText = "",
                                isFinished = true,
                                error = "Perchance text request timed out — check network connection"
                            )
                        )
                        close()
                    }
                    break
                }
            }
        }

        awaitClose {
            timeoutJob.cancel()
            textCallbacks.remove(requestId)
            mainHandler.post {
                webView?.evaluateJavascript(
                    "window.optihauntStopText(${JSONObject.quote(requestId)});",
                    null
                )
            }
        }
    }

    suspend fun generateTextOnce(
        instruction: String,
        startWith: String = "",
        stopSequences: List<String> = emptyList()
    ): Result<String> {
        var finalText = ""
        var errMsg: String? = null
        streamText(instruction, startWith, stopSequences).collect { chunk ->
            finalText = chunk.fullText
            if (chunk.error != null) errMsg = chunk.error
        }
        return if (errMsg != null) Result.failure(IllegalStateException(errMsg)) else Result.success(finalText)
    }

    suspend fun generateImage(
        prompt: String,
        negativePrompt: String,
        resolution: String,
        guidanceScale: Int,
        seed: Long = -1L
    ): Result<PerchanceImageResult> {
        awaitBridgeReady()
        val requestId = "img_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = JSONObject().apply {
            put("requestId", requestId)
            put("prompt", prompt.replace(Regex("^[ ,]+|[ ,]+$"), "").take(4000))
            put("negativePrompt", negativePrompt)
            put("resolution", resolution)
            put("guidanceScale", guidanceScale.coerceIn(1, 30))
            put("seed", seed)
        }.toString()

        return suspendCancellableCoroutine { cont ->
            var activeElapsedMs = 0L
            val timeoutTick = object : Runnable {
                override fun run() {
                    if (!imageWaiters.containsKey(requestId)) return
                    if (!_verificationState.value.active) {
                        activeElapsedMs += 2_000L
                    }
                    if (activeElapsedMs >= IMAGE_TIMEOUT_MS) {
                        val waiter = imageWaiters.remove(requestId)
                        webView?.evaluateJavascript(
                            "window.optihauntCancelImage(${JSONObject.quote(requestId)});",
                            null
                        )
                        waiter?.invoke(Result.failure(IllegalStateException("Image generation timed out")))
                    } else {
                        mainHandler.postDelayed(this, 2_000L)
                    }
                }
            }

            imageWaiters[requestId] = { result ->
                mainHandler.removeCallbacks(timeoutTick)
                if (cont.isActive) cont.resume(result)
            }
            cont.invokeOnCancellation {
                mainHandler.removeCallbacks(timeoutTick)
                imageWaiters.remove(requestId)
                mainHandler.post {
                    webView?.evaluateJavascript(
                        "window.optihauntCancelImage(${JSONObject.quote(requestId)});",
                        null
                    )
                }
            }
            mainHandler.post {
                webView?.evaluateJavascript("window.optihauntStartImage($payload);", null)
                mainHandler.postDelayed(timeoutTick, 2_000L)
            }
        }
    }

    fun reloadBridge() {
        mainHandler.post { webView?.loadUrl(BRIDGE_URL) }
    }

    private inner class JsBridgeInterface {
        @JavascriptInterface
        fun onTextEvent(jsonStr: String) {
            runCatching {
                val obj = JSONObject(jsonStr)
                val reqId = obj.getString("requestId")
                val type = obj.getString("type")
                val cb = textCallbacks[reqId] ?: return
                when (type) {
                    "chunk" -> cb(
                        PerchanceTextChunk(
                            deltaText = obj.optString("delta", ""),
                            fullText = obj.optString("fullText", ""),
                            isFinished = false
                        )
                    )
                    "end" -> cb(
                        PerchanceTextChunk(
                            deltaText = "",
                            fullText = obj.optString("fullText", ""),
                            isFinished = true
                        )
                    )
                    "error" -> cb(
                        PerchanceTextChunk(
                            deltaText = "",
                            fullText = obj.optString("fullText", ""),
                            isFinished = true,
                            error = obj.optString("message", "Text generation error")
                        )
                    )
                }
            }
        }

        @JavascriptInterface
        fun onDebugLog(level: String, tag: String, message: String) {
            val lvl = when (level.uppercase()) {
                "E", "F" -> "E"
                "W" -> "W"
                "M" -> "M"
                else -> "B"
            }
            AppDebugLogger.log(lvl, "JS/$tag", message)
        }

        @JavascriptInterface
        fun onDebugCritical(level: String, tag: String, message: String) {
            val lvl = when (level.uppercase()) {
                "E", "F" -> "E"
                "W" -> "W"
                "M" -> "M"
                else -> "B"
            }
            AppDebugLogger.log(lvl, "JS/$tag", message, fsync = true)
        }

        @JavascriptInterface
        fun onImagePipelineActive() {
            AppDebugLogger.markImagePipelineActive()
        }

        @JavascriptInterface
        fun onImageResult(jsonStr: String) {
            var reqId = ""
            runCatching {
                val obj = JSONObject(jsonStr)
                reqId = obj.getString("requestId")
                val waiter = imageWaiters.remove(reqId) ?: return
                if (!obj.optBoolean("ok", false)) {
                    val errStr = obj.optString("error", "Image generation failed")
                    AppDebugLogger.w("BridgeImage", "onImageResult FAIL reqId=$reqId error=$errStr")
                    waiter(Result.failure(IllegalStateException(errStr)))
                    return
                }
                val dataUrl = obj.optString("dataUrl", "")
                val base64Part = dataUrl.substringAfter("base64,", "")
                if (base64Part.isBlank()) {
                    AppDebugLogger.w("BridgeImage", "onImageResult FAIL reqId=$reqId empty payload")
                    waiter(Result.failure(IllegalStateException("Empty image payload returned")))
                    return
                }
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                if (bytes.isEmpty()) {
                    AppDebugLogger.w("BridgeImage", "onImageResult FAIL reqId=$reqId decoded 0 bytes")
                    waiter(Result.failure(IllegalStateException("Decoded image payload was empty")))
                    return
                }
                val actualSeed = obj.optLong("seed", -1L)
                val prompt = obj.optString("prompt", "")
                AppDebugLogger.markImagePipelineHealthy()
                AppDebugLogger.bridge("BridgeImage", "onImageResult OK reqId=$reqId bytes=${bytes.size} seed=$actualSeed")
                waiter(Result.success(PerchanceImageResult(bytes, actualSeed, prompt)))
            }.onFailure { err ->
                AppDebugLogger.e("BridgeImage", "onImageResult decode exception reqId=$reqId", err)
                if (reqId.isNotEmpty()) {
                    imageWaiters.remove(reqId)?.invoke(Result.failure(err))
                }
            }
        }

        @JavascriptInterface
        fun onVerificationState(channel: String, active: Boolean, reason: String) {
            val current = _verificationState.value
            AppDebugLogger.bridge("Verify", "onVerificationState channel=$channel active=$active currentActive=${current.active}:${current.channel} reason=${reason.take(100)}")
            if (!active && current.active && current.channel == "manual") {
                return
            }
            if (!active && current.active && current.channel.isNotEmpty() && current.channel != channel) {
                return
            }
            _verificationState.value = VerificationChallengeState(
                active = active,
                channel = if (active) channel else "",
                reason = if (active) reason else ""
            )
        }

        @JavascriptInterface
        fun onImageStatus(status: String) {
            if (status.isNotBlank() && status != _imageStatus.value) {
                AppDebugLogger.bridge("ImageStatus", status)
            }
            _imageStatus.value = status
        }
    }

    internal fun buildBridgeHtml(): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<style>
  html, body { margin:0; padding:0; width:100%; height:100%; background:#14161a; color:#f2f2f2; font-family:sans-serif; overflow:auto; }
  #inspect-banner { display:none; order:0; background:#1f242c; color:#e6edf3; padding:8px 10px; border-radius:8px; font-size:12px; border:1px solid #30363d; }
  .verify-host { position:fixed; top:0; left:0; width:100%; height:100%; border:0; background:transparent; opacity:0; pointer-events:none; z-index:1; }
  .verify-host.active-challenge { opacity:1 !important; pointer-events:auto !important; z-index:9999 !important; background:#ffffff !important; }
  body.manual-inspect { display:flex; flex-direction:column; gap:10px; padding:10px; box-sizing:border-box; height:auto; min-height:100%; }
  body.manual-inspect #inspect-banner { display:block; }
  body.manual-inspect .img-verify-host { position:relative !important; order:1; width:100%; height:420px; min-height:420px; opacity:1 !important; pointer-events:auto !important; z-index:10 !important; background:#ffffff !important; border-radius:8px; display:block; }
  body.manual-inspect #aiTextPluginEmbedIframe { position:relative !important; order:2; width:100%; height:140px; min-height:140px; opacity:1 !important; pointer-events:auto !important; z-index:5 !important; background:#ffffff !important; border-radius:8px; display:block; }
</style>
</head>
<body>
<div id="inspect-banner">Perchance Verify Inspector</div>
<script>
(function() {
  window.generatorName = "optihaunt";
  const TEXT_ORIGIN = "$TEXT_SERVER_ORIGIN";
  const IMAGE_ORIGIN = "$IMAGE_SERVER_ORIGIN";
  const FORCE_SAFE_WASM = $forceSafeWasm;
  const ULTRA_SAFE_MODE = ${AppDebugLogger.shouldUseUltraSafeFallback()};

  function jsLog(lvl, tag, msg, critical) {
    try {
      if (critical && AndroidBridge.onDebugCritical) {
        AndroidBridge.onDebugCritical(lvl, tag, String(msg || ""));
      } else {
        AndroidBridge.onDebugLog(lvl, tag, String(msg || ""));
      }
    } catch (ex) {}
  }
  function jsMemNote() {
    try {
      const m = performance && performance.memory;
      if (!m) return "";
      const mb = v => Math.round(v / 1048576);
      return "jsHeap=" + mb(m.usedJSHeapSize) + "/" + mb(m.jsHeapSizeLimit) + "MB";
    } catch (ex) { return ""; }
  }
  window.addEventListener("error", function(ev) {
    jsLog("E", "WinError", (ev.message || "error") + " @" + (ev.filename || "?") + ":" + (ev.lineno || 0), true);
  });
  window.addEventListener("unhandledrejection", function(ev) {
    const r = ev && ev.reason ? (ev.reason.stack || ev.reason.message || String(ev.reason)) : "unknown";
    jsLog("E", "UnhandledRejection", r.slice(0, 400), true);
  });
  jsLog("B", "Boot", "Bridge JS started safeWasm=" + FORCE_SAFE_WASM + " ultraSafe=" + ULTRA_SAFE_MODE + " hadGpu=" + (!!navigator.gpu) + " " + jsMemNote(), true);

  // Prevent Chromium WebView in-process GPU (Dawn/Vulkan WebGPU or Adreno WebGL2) native SIGSEGVs
  // by disabling GPU/WebGL on the bridge window AND forcing Perchance text-encoder Worker onto safe CPU WASM.
  if (FORCE_SAFE_WASM) {
    try {
      Object.defineProperty(navigator, "gpu", { get: () => undefined, configurable: true });
    } catch (ex) {}
    try {
      Object.defineProperty(window, "WebGL2RenderingContext", { get: () => undefined, configurable: true });
      Object.defineProperty(window, "WebGLRenderingContext", { get: () => undefined, configurable: true });
    } catch (ex) {}
    try {
      const origGetContext = HTMLCanvasElement.prototype.getContext;
      HTMLCanvasElement.prototype.getContext = function(type, attrs) {
        if (type === "webgl2" || type === "webgl" || type === "experimental-webgl") {
          return null;
        }
        return origGetContext.call(this, type, attrs);
      };
    } catch (ex) {}
    try {
      if (typeof OffscreenCanvas !== "undefined") {
        const origOffGetCtx = OffscreenCanvas.prototype.getContext;
        OffscreenCanvas.prototype.getContext = function(type, attrs) {
          if (type === "webgl2" || type === "webgl" || type === "experimental-webgl") {
            return null;
          }
          return origOffGetCtx.call(this, type, attrs);
        };
      }
    } catch (ex) {}
  }

  // Intercept text-encoder Worker spawn/init so host.js never initializes WebGPU or WebGL2 inside Android WebView
  const OrigWorker = window.Worker;
  if (typeof OrigWorker === "function") {
    const PatchedWorker = function(scriptURL, options) {
      const w = new OrigWorker(scriptURL, options);
      const isTextEnc = options && options.name === "text-encoder";
      if (isTextEnc) {
        jsLog("B", "EncWorker", "spawned name=text-encoder ultraSafe=" + ULTRA_SAFE_MODE + " " + jsMemNote(), true);
        try {
          w.addEventListener("message", function(ev) {
            const m = ev && ev.data;
            if (!m || typeof m !== "object") return;
            if (m.type === "backend" || m.type === "progress" || m.type === "running" || m.type === "ran" || m.type === "reset" || m.type === "restart") {
              jsLog(
                "B",
                "EncWorker",
                "msg type=" + m.type +
                  (m.backend ? " backend=" + m.backend : "") +
                  (m.build ? " build=" + m.build : "") +
                  (m.phase ? " phase=" + m.phase : "") +
                  (m.why ? " why=" + m.why : "") +
                  " " + jsMemNote(),
                m.type === "backend" || m.type === "restart" || m.type === "reset"
              );
            } else if (m.type === "gl") {
              jsLog("W", "EncWorker", "gl msg op=" + m.op, true);
            } else if (m.type === "result") {
              jsLog(m.error ? "W" : "B", "EncWorker", "result ok=" + (!!m.result) + (m.error ? " err=" + m.error : "") + " " + jsMemNote(), true);
            }
          });
          w.addEventListener("error", function(ev) {
            jsLog("E", "EncWorker", "worker onerror: " + (ev && ev.message ? ev.message : "unknown"), true);
          });
        } catch (ex) {}
        const origPost = w.postMessage.bind(w);
        w.postMessage = function(msg, transfer) {
          try {
            if (FORCE_SAFE_WASM && msg && typeof msg === "object" && msg.type === "init" && msg.settings && typeof msg.settings === "object") {
              msg.settings.backend = "wasm";
              msg.settings.left = ["webgpu", "webgl"];
              msg.settings.gl = false;
              msg.settings.wasmOom = false;
              msg.settings.threads = 1;
              if (ULTRA_SAFE_MODE) {
                msg.settings.low = true;
                msg.settings.own = true;
              }
              jsLog("B", "EncWorker", "init forced settings=" + JSON.stringify({
                backend: msg.settings.backend,
                left: msg.settings.left,
                gl: msg.settings.gl,
                threads: msg.settings.threads,
                low: !!msg.settings.low,
                own: !!msg.settings.own
              }), true);
            }
          } catch (ex) {}
          return transfer !== undefined ? origPost(msg, transfer) : origPost(msg);
        };
      }
      return w;
    };
    PatchedWorker.prototype = OrigWorker.prototype;
    try { window.Worker = PatchedWorker; } catch (ex) {}
  }

  // -------- TEXT GENERATION (exact ai-text-plugin protocol) --------
  let textIframe = null;
  let textReady = false;
  let sentInitialVerify = false;
  let cacheBustArmed = false;
  const activeText = new Map();
  const pendingTextStarts = [];

  function ensureTextIframe() {
    if (textIframe && textIframe.isConnected) return textIframe;
    textReady = false;
    textIframe = document.createElement("iframe");
    textIframe.id = "aiTextPluginEmbedIframe";
    textIframe.src = TEXT_ORIGIN + "/embed";
    textIframe.className = "verify-host";
    document.body.appendChild(textIframe);
    if (!cacheBustArmed) {
      cacheBustArmed = true;
      setTimeout(() => {
        if (!textReady && textIframe) {
          textIframe.src = TEXT_ORIGIN + "/embed?__cacheBust=" + Math.random();
        }
      }, 15000);
    }
    return textIframe;
  }

  function dispatchTextRecord(rec) {
    if (!textIframe || !textIframe.contentWindow) return;
    try {
      textIframe.contentWindow.postMessage(rec.payload, TEXT_ORIGIN);
      clearInterval(rec.keepAliveId);
      rec.keepAliveId = setInterval(() => {
        try {
          if (textIframe && textIframe.contentWindow && activeText.has(rec.requestId)) {
            textIframe.contentWindow.postMessage({ type: "streamKeepAlive", requestId: rec.requestId }, TEXT_ORIGIN);
          } else {
            clearInterval(rec.keepAliveId);
          }
        } catch (e) {}
      }, 800);
    } catch (e) {}
  }

  // -------- IMAGE GENERATION (exact text-to-image-plugin protocol) --------
  let encHost = null;
  let encLoading = false;
  let encTries = 0;
  let encFailedAt = -Infinity;
  const encWaiting = [];
  const activeImages = new Map();      // requestId -> entry
  const iframeIdToReqId = new Map();   // privateIframeId -> requestId
  const verifyingImgFrames = new Set();
  let manualProbeIframe = null;

  function reportImageStatus(msg) {
    try { AndroidBridge.onImageStatus(String(msg || "")); } catch (ex) {}
  }

  function updateInspectBanner() {
    const banner = document.getElementById("inspect-banner");
    if (!banner) return;
    const readyCount = Array.from(activeImages.values()).filter(x => x.gotReadyForData).length;
    const encState = encHost ? "Encoder ready" : (encLoading ? "Loading encoder…" : "Encoder idle");
    banner.textContent = "Image frames: " + activeImages.size + " active (" + readyCount + " ready) · " + encState + " · Scroll below if needed";
  }

  function setActiveChallenge(el, active) {
    if (!el) return;
    if (active) el.classList.add("active-challenge");
    else el.classList.remove("active-challenge");
  }

  function removeManualProbe() {
    if (manualProbeIframe) {
      try { manualProbeIframe.remove(); } catch (ex) {}
      manualProbeIframe = null;
    }
  }

  function ensureManualProbeIfEmpty() {
    if (activeImages.size > 0) {
      removeManualProbe();
      return;
    }
    if (manualProbeIframe && manualProbeIframe.isConnected) return;
    const probeId = "probe" + Math.random().toString().replace(".", "");
    const hashData = {
      saveChannel: "optihaunt",
      saveTitle: "",
      saveDescription: "",
      prompt: "",
      seed: -1,
      resolution: "512x512",
      guidanceScale: 7,
      defaultGuidanceScale: 7,
      negativePrompt: "",
      requestId: probeId,
      forceColorScheme: "dark",
      verifyOnly: true,
      iframeId: probeId,
      hideGalleryButtons: true,
      removeBackground: false,
      referenceImage: null
    };
    const ifr = document.createElement("iframe");
    ifr.id = probeId;
    ifr.className = "verify-host img-verify-host " + probeId;
    ifr.src = IMAGE_ORIGIN + "/embed#" + encodeURIComponent(JSON.stringify(hashData));
    manualProbeIframe = ifr;
    document.body.appendChild(ifr);
  }

  window.optihauntSetManualInspect = function(enabled) {
    if (enabled) {
      document.body.classList.add("manual-inspect");
      ensureManualProbeIfEmpty();
      updateInspectBanner();
    } else {
      document.body.classList.remove("manual-inspect");
      removeManualProbe();
    }
  };

  window.optihauntReloadVerification = function() {
    let reloaded = 0;
    for (const entry of activeImages.values()) {
      if (!entry.gotReadyForData && entry.iframe) {
        entry.iframe.src = entry.src;
        reloaded++;
      }
    }
    if (manualProbeIframe) {
      manualProbeIframe.src = manualProbeIframe.src;
      reloaded++;
    }
    if (reloaded === 0 && textIframe && !textReady) {
      textIframe.src = TEXT_ORIGIN + "/embed?__cacheBust=" + Math.random();
    }
    updateInspectBanner();
  };

  function failEncoderEvent(ev) {
    try {
      ev.source.postMessage({ type: "textEncoderResult", key: ev.data.key, error: "host_load" }, IMAGE_ORIGIN);
    } catch (ex) {}
  }

  function blobToDataUrl(blob) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(reader.result);
      reader.onerror = () => reject(new Error("Failed converting image blob"));
      reader.readAsDataURL(blob);
    });
  }

  async function resolveImageDataUrl(rawUrl) {
    if (!rawUrl || typeof rawUrl !== "string") return "";
    if (rawUrl.startsWith("data:") && rawUrl.includes("base64,")) return rawUrl;
    const resp = await fetch(rawUrl);
    const blob = await resp.blob();
    return await blobToDataUrl(blob);
  }

  function loadTextEncoder() {
    if (encHost || encLoading) return;
    encLoading = true;
    const encStartMs = Date.now();
    reportImageStatus("Loading encoder…");
    jsLog("B", "Encoder", "loadTextEncoder start try=" + encTries + " " + jsMemNote());
    let timer = 0;
    const url = IMAGE_ORIGIN + "/text-encoder/host.js?cloudflareCacheEverything=true" + (encTries ? "&try=" + encTries : "");
    Promise.race([
      import(url),
      new Promise((_, reject) => { timer = setTimeout(() => reject(new Error("timeout")), 20000); })
    ]).then(m => {
      clearTimeout(timer);
      encLoading = false;
      encHost = m.createHost({ serverOrigin: IMAGE_ORIGIN });
      reportImageStatus("Encoder ready");
      jsLog("B", "Encoder", "encHost ready in " + (Date.now() - encStartMs) + "ms " + jsMemNote());
      updateInspectBanner();
      for (const ev of encWaiting.splice(0)) encHost.receive(ev, true);
    }).catch((err) => {
      clearTimeout(timer);
      jsLog("W", "Encoder", "loadTextEncoder err try=" + encTries + " msg=" + (err && err.message ? err.message : "network"));
      if (++encTries < 3) {
        encLoading = false;
        reportImageStatus("Retrying encoder (" + encTries + ")…");
        setTimeout(loadTextEncoder, 1000);
        return;
      }
      encTries = 0;
      encLoading = false;
      encFailedAt = performance.now();
      reportImageStatus("Encoder load failed: " + (err && err.message ? err.message : "network"));
      updateInspectBanner();
      for (const ev of encWaiting.splice(0)) failEncoderEvent(ev);
    });
  }

  window.optihauntStartText = function(cfg) {
    ensureTextIframe();
    const rec = {
      requestId: cfg.requestId,
      fullText: cfg.startWith || "",
      receivedAnyChunk: false,
      keepAliveId: null,
      retried: false,
      payload: {
        type: "startStream",
        url: TEXT_ORIGIN + "/api/generate",
        postData: {
          instruction: cfg.instruction,
          startWith: cfg.startWith || "",
          stopSequences: cfg.stopSequences || [],
          generatorName: "optihaunt"
        },
        requestId: cfg.requestId,
        perchanceGeneratorOrigin: window.location.origin
      }
    };
    activeText.set(cfg.requestId, rec);
    const dispatch = () => {
      if (activeText.has(cfg.requestId)) dispatchTextRecord(rec);
    };
    if (textReady) dispatch(); else pendingTextStarts.push(dispatch);
  };

  window.optihauntStopText = function(reqId) {
    const rec = activeText.get(reqId);
    if (!rec) return;
    clearInterval(rec.keepAliveId);
    activeText.delete(reqId);
    try {
      if (textIframe && textIframe.contentWindow) {
        textIframe.contentWindow.postMessage({ type: "stopStream", requestId: reqId }, TEXT_ORIGIN);
      }
    } catch (e) {}
  };

  window.optihauntStartImage = function(cfg) {
    try { AndroidBridge.onImagePipelineActive(); } catch (ex) {}
    loadTextEncoder();
    removeManualProbe();
    const iframeId = "id" + Math.random().toString().replace(".", "");
    const hashData = {
      saveChannel: "optihaunt",
      saveTitle: "",
      saveDescription: "",
      prompt: cfg.prompt,
      seed: cfg.seed,
      resolution: cfg.resolution,
      guidanceScale: cfg.guidanceScale,
      defaultGuidanceScale: 7,
      negativePrompt: cfg.negativePrompt || "",
      requestId: cfg.requestId,
      forceColorScheme: "dark",
      verifyOnly: false,
      iframeId: iframeId,
      hideGalleryButtons: true,
      removeBackground: false,
      referenceImage: null
    };
    const srcUrl = IMAGE_ORIGIN + "/embed#" + encodeURIComponent(JSON.stringify(hashData));
    const ifr = document.createElement("iframe");
    ifr.id = iframeId;
    ifr.className = "verify-host img-verify-host " + iframeId;
    ifr.src = srcUrl;
    const entry = {
      iframe: ifr,
      src: srcUrl,
      iframeId: iframeId,
      requestId: cfg.requestId,
      prompt: cfg.prompt,
      gotReadyForData: false
    };
    activeImages.set(cfg.requestId, entry);
    iframeIdToReqId.set(iframeId, cfg.requestId);
    jsLog("B", "ImageStart", "reqId=" + cfg.requestId + " iframeId=" + iframeId + " active=" + activeImages.size + " res=" + cfg.resolution + " encReady=" + (!!encHost) + " " + jsMemNote());
    reportImageStatus("Connecting to Perchance…");
    updateInspectBanner();
    ifr.addEventListener("load", () => {
      jsLog("B", "ImageIframe", "load fired reqId=" + cfg.requestId + " readyForData=" + entry.gotReadyForData);
      setTimeout(() => {
        if (activeImages.has(cfg.requestId) && !entry.gotReadyForData) {
          jsLog("W", "ImageIframe", "still waiting readyForData after 6s reqId=" + cfg.requestId);
          reportImageStatus("Waiting for embed (tap Verify if stuck)");
          updateInspectBanner();
        }
      }, 6000);
    });
    document.body.appendChild(ifr);
  };

  window.optihauntCancelImage = function(reqId) {
    const entry = activeImages.get(reqId);
    if (entry) {
      activeImages.delete(reqId);
      iframeIdToReqId.delete(entry.iframeId);
      verifyingImgFrames.delete(entry.iframeId);
      try { entry.iframe.remove(); } catch (e) {}
      if (verifyingImgFrames.size === 0) {
        AndroidBridge.onVerificationState("image", false, "");
      }
      updateInspectBanner();
    }
  };

  function findImageEntry(d, sourceWin) {
    if (d.id && iframeIdToReqId.has(d.id)) {
      return activeImages.get(iframeIdToReqId.get(d.id));
    }
    if (d.requestId && activeImages.has(d.requestId)) {
      return activeImages.get(d.requestId);
    }
    if (sourceWin) {
      for (const entry of activeImages.values()) {
        try {
          if (entry.iframe && entry.iframe.contentWindow === sourceWin) return entry;
        } catch (ex) {}
      }
    }
    return null;
  }

  window.addEventListener("message", function(e) {
    const d = e.data;
    if (!d || typeof d !== "object") return;

    if (e.origin === TEXT_ORIGIN) {
      if (textIframe && textIframe.contentWindow && e.source !== textIframe.contentWindow) return;

      if (d.type === "embedIsReady" || d.type === "ready" || d.ready) {
        textReady = true;
        if (!sentInitialVerify) {
          sentInitialVerify = true;
          try { textIframe.contentWindow.postMessage({ type: "verifyUser" }, TEXT_ORIGIN); } catch (ex) {}
        }
        while (pendingTextStarts.length) {
          try { (pendingTextStarts.shift())(); } catch (ex) {}
        }
        for (const rec of activeText.values()) {
          if (!rec.receivedAnyChunk) {
            dispatchTextRecord(rec);
          }
        }
      }
      if (d.type === "verifying" || d.type === "verifyUser") {
        setActiveChallenge(textIframe, true);
        AndroidBridge.onVerificationState("text", true, "Perchance needs quick human verification for text generation.");
      } else if (d.type === "verified") {
        setActiveChallenge(textIframe, false);
        AndroidBridge.onVerificationState("text", false, "");
      }

      const reqId = d.requestId;
      const rec = reqId ? activeText.get(reqId) : null;
      if (!rec) return;

      if (d.type === "streamData") {
        const valObj = (d.value && typeof d.value === "object") ? d.value : d;
        const delta = typeof valObj.text === "string" ? valObj.text : "";
        rec.receivedAnyChunk = true;
        rec.fullText += delta;
        AndroidBridge.onTextEvent(JSON.stringify({ requestId: reqId, type: "chunk", delta: delta, fullText: rec.fullText }));
        if (valObj.final) {
          clearInterval(rec.keepAliveId);
          activeText.delete(reqId);
          AndroidBridge.onTextEvent(JSON.stringify({ requestId: reqId, type: "end", fullText: rec.fullText }));
        }
      } else if (d.type === "streamEnd") {
        clearInterval(rec.keepAliveId);
        activeText.delete(reqId);
        AndroidBridge.onTextEvent(JSON.stringify({ requestId: reqId, type: "end", fullText: rec.fullText }));
      } else if (d.type === "streamError") {
        if (d.status === "unknown_request_id" && !rec.retried && !rec.receivedAnyChunk) {
          rec.retried = true;
          setTimeout(() => {
            if (activeText.has(reqId)) dispatchTextRecord(rec);
          }, 900);
          return;
        }
        clearInterval(rec.keepAliveId);
        activeText.delete(reqId);
        AndroidBridge.onTextEvent(JSON.stringify({
          requestId: reqId,
          type: "error",
          fullText: rec.fullText,
          message: String(d.status || d.message || "streamError")
        }));
      }
    } else if (e.origin === IMAGE_ORIGIN) {
      // CRITICAL: forward ALL textEncoder* messages (Request, Got, Gone, Wrong) to encHost!
      if (typeof d.type === "string" && d.type.startsWith("textEncoder")) {
        if (d.type === "textEncoderRequest" || d.type === "textEncoderWrong") {
          jsLog("B", "EncoderMsg", "type=" + d.type + " encHost=" + (!!encHost));
        }
        if (encHost) {
          encHost.receive(e);
        } else if (d.type === "textEncoderRequest" && typeof d.key === "string" && encWaiting.length < 256) {
          try { e.source.postMessage({ type: "textEncoderAck", key: d.key }, IMAGE_ORIGIN); } catch (ex) {}
          if (performance.now() - encFailedAt < 15000) {
            failEncoderEvent(e);
          } else {
            encWaiting.push(e);
            loadTextEncoder();
          }
        } else if (d.type === "textEncoderGone" && typeof d.key === "string") {
          for (let i = encWaiting.length - 1; i >= 0; i--) {
            if (encWaiting[i].data && encWaiting[i].data.key === d.key && encWaiting[i].source === e.source) {
              encWaiting.splice(i, 1);
            }
          }
        }
        return;
      }

      const entry = findImageEntry(d, e.source);

      if ((d.type === "readyForData" || d.readyForData) && e.source) {
        if (entry) entry.gotReadyForData = true;
        const frameId = (entry && entry.iframeId) || d.id || "";
        jsLog("B", "ImageEmbed", "readyForData frameId=" + frameId + " reqId=" + (entry ? entry.requestId : "?"));
        reportImageStatus("Rendering on Perchance…");
        updateInspectBanner();
        try { e.source.postMessage({ type: "originNotify", frameId: frameId }, IMAGE_ORIGIN); } catch (ex) {}
      }
      if (
        d.type === "verifying" ||
        d.type === "verifyUser" ||
        d.type === "ticketNeedsInteraction" ||
        d.type === "needsInteraction" ||
        d.type === "verifyRequired" ||
        d.verifyUser === true
      ) {
        jsLog("W", "ImageVerify", "challenge event=" + (d.type || "verifyUser") + " frameId=" + (entry ? entry.iframeId : "probe"));
        if (entry && entry.iframe) {
          verifyingImgFrames.add(entry.iframeId);
          setActiveChallenge(entry.iframe, true);
        } else if (manualProbeIframe && e.source === manualProbeIframe.contentWindow) {
          setActiveChallenge(manualProbeIframe, true);
        }
        AndroidBridge.onVerificationState("image", true, "Perchance needs quick human verification for image generation.");
      } else if (d.type === "verified") {
        jsLog("B", "ImageVerify", "verified frameId=" + (entry ? entry.iframeId : "probe"));
        if (entry && entry.iframe) {
          verifyingImgFrames.delete(entry.iframeId);
          setActiveChallenge(entry.iframe, false);
        } else if (manualProbeIframe && e.source === manualProbeIframe.contentWindow) {
          setActiveChallenge(manualProbeIframe, false);
        }
        if (verifyingImgFrames.size === 0) {
          AndroidBridge.onVerificationState("image", false, "");
        }
      }

      if (!entry) return;
      const reqId = entry.requestId;

      if (d.type === "finished" || d.finished === true) {
        jsLog("B", "ImageEmbed", "finished reqId=" + reqId + " seed=" + (d.seedUsed ?? (d.inputs && d.inputs.seed)) + " " + jsMemNote(), true);
        activeImages.delete(reqId);
        iframeIdToReqId.delete(entry.iframeId);
        verifyingImgFrames.delete(entry.iframeId);
        try { entry.iframe.remove(); } catch (ex) {}
        if (verifyingImgFrames.size === 0) {
          AndroidBridge.onVerificationState("image", false, "");
        }
        reportImageStatus("");
        updateInspectBanner();
        const rawSeed = (d.seedUsed != null) ? Number(d.seedUsed)
          : ((d.inputs && d.inputs.seed != null) ? Number(d.inputs.seed) : -1);
        const seedVal = Number.isFinite(rawSeed) ? Math.trunc(rawSeed) : -1;
        resolveImageDataUrl(d.dataUrl || "").then(dataUrl => {
          AndroidBridge.onImageResult(JSON.stringify({
            requestId: reqId,
            ok: true,
            dataUrl: dataUrl,
            seed: seedVal,
            prompt: entry.prompt
          }));
        }).catch(err => {
          AndroidBridge.onImageResult(JSON.stringify({
            requestId: reqId,
            ok: false,
            error: (err && err.message) ? err.message : "Image decode failed"
          }));
        });
      } else if (d.type === "failed" || d.type === "error" || d.failed === true) {
        jsLog("W", "ImageEmbed", "failed reqId=" + reqId + " reason=" + (d.message || d.reason || d.error || "unknown"), true);
        activeImages.delete(reqId);
        iframeIdToReqId.delete(entry.iframeId);
        verifyingImgFrames.delete(entry.iframeId);
        try { entry.iframe.remove(); } catch (ex) {}
        if (verifyingImgFrames.size === 0) {
          AndroidBridge.onVerificationState("image", false, "");
        }
        const errText = d.message || d.reason || d.error || "Image generation failed";
        reportImageStatus(errText);
        updateInspectBanner();
        AndroidBridge.onImageResult(JSON.stringify({
          requestId: reqId,
          ok: false,
          error: errText
        }));
      }
    }
  });

  ensureTextIframe();
  loadTextEncoder();
})();
</script>
</body>
</html>
""".trimIndent()
}
