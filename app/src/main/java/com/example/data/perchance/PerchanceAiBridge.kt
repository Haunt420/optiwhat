package com.example.data.perchance

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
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
 * and handles RenderProcessGone recovery cleanly.
 */
class PerchanceAiBridge(private val appContext: Context) {

    companion object {
        private const val BRIDGE_ORIGIN = "https://optihaunt.perchance.org"
        private const val BRIDGE_URL = "$BRIDGE_ORIGIN/__bridge__"
        private const val TEXT_SERVER_ORIGIN = "https://text-generation.perchance.org"
        private const val IMAGE_SERVER_ORIGIN = "https://image-generation.perchance.org"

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

    private val textCallbacks = ConcurrentHashMap<String, (PerchanceTextChunk) -> Unit>()
    private val imageWaiters = ConcurrentHashMap<String, (Result<PerchanceImageResult>) -> Unit>()

    private var offscreenContainer: ViewGroup? = null
    private var verificationContainer: ViewGroup? = null

    /**
     * Registers the offscreen host container without eagerly booting Chromium WebView
     * until generation is actually started.
     */
    fun attachHostContainer(hostContainer: ViewGroup) {
        offscreenContainer = hostContainer
        mutableContext.baseContext = hostContainer.context
        val wv = webView ?: return
        mainHandler.post {
            if (verificationContainer == null) {
                (wv.parent as? ViewGroup)?.removeView(wv)
                hostContainer.removeAllViews()
                hostContainer.addView(wv, backgroundLayoutParams())
            }
        }
    }

    fun detachHostContainer(hostContainer: ViewGroup) {
        if (offscreenContainer === hostContainer) {
            offscreenContainer = null
            if (verificationContainer == null) {
                mutableContext.baseContext = appContext.applicationContext
                mainHandler.post {
                    val wv = webView ?: return@post
                    (wv.parent as? ViewGroup)?.removeView(wv)
                }
            }
        }
    }

    fun attachForVerification(container: ViewGroup) {
        verificationContainer = container
        mutableContext.baseContext = container.context
        mainHandler.post {
            initWebViewInternal()
            val wv = webView ?: return@post
            (wv.parent as? ViewGroup)?.removeView(wv)
            container.removeAllViews()
            container.addView(
                wv,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    fun detachVerificationToBackground() {
        verificationContainer = null
        mainHandler.post {
            val wv = webView ?: return@post
            (wv.parent as? ViewGroup)?.removeView(wv)
            val bg = offscreenContainer
            if (bg != null) {
                mutableContext.baseContext = bg.context
                bg.removeAllViews()
                bg.addView(wv, backgroundLayoutParams())
            } else {
                mutableContext.baseContext = appContext.applicationContext
            }
        }
    }

    fun dismissVerificationManually() {
        _verificationState.value = VerificationChallengeState(active = false)
        detachVerificationToBackground()
    }

    private fun backgroundLayoutParams() = FrameLayout.LayoutParams(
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

        val wv = WebView(mutableContext).apply {
            if (isProbablyEmulator()) {
                // Avoid hardware SurfaceControl / rendernode allocation issues on headless emulators
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.userAgentString = settings.userAgentString + " OptiHauntStudio/1.0"
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        wv.addJavascriptInterface(JsBridgeInterface(), "AndroidBridge")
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
                return null
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url?.startsWith(BRIDGE_URL) == true && !readyDeferred.isCompleted) {
                    readyDeferred.complete(Unit)
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                handleRendererCrash(view)
                return true
            }
        }

        val targetContainer = verificationContainer ?: offscreenContainer
        targetContainer?.let { container ->
            container.removeAllViews()
            val lp = if (verificationContainer != null) {
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            } else {
                backgroundLayoutParams()
            }
            container.addView(wv, lp)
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
        readyDeferred = CompletableDeferred()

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
        textCallbacks[requestId] = { chunk ->
            trySend(chunk)
            if (chunk.isFinished || chunk.error != null) {
                textCallbacks.remove(requestId)
                close()
            }
        }

        // Exact ai-text-plugin whitespace fix: replace first space with non-breaking space
        val safeInstruction = instruction.replaceFirst(" ", "\u00a0")
        val payload = JSONObject().apply {
            put("requestId", requestId)
            put("instruction", safeInstruction)
            put("startWith", startWith)
            put("stopSequences", JSONArray(stopSequences))
        }.toString()

        withContext(Dispatchers.Main) {
            webView?.evaluateJavascript("window.optihauntStartText($payload);", null)
        }

        awaitClose {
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
            imageWaiters[requestId] = { result ->
                if (cont.isActive) cont.resume(result)
            }
            cont.invokeOnCancellation {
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
        fun onImageResult(jsonStr: String) {
            var reqId = ""
            runCatching {
                val obj = JSONObject(jsonStr)
                reqId = obj.getString("requestId")
                val waiter = imageWaiters.remove(reqId) ?: return
                if (!obj.optBoolean("ok", false)) {
                    waiter(Result.failure(IllegalStateException(obj.optString("error", "Image generation failed"))))
                    return
                }
                val dataUrl = obj.optString("dataUrl", "")
                val base64Part = dataUrl.substringAfter("base64,", "")
                if (base64Part.isBlank()) {
                    waiter(Result.failure(IllegalStateException("Empty image payload returned")))
                    return
                }
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                if (bytes.isEmpty()) {
                    waiter(Result.failure(IllegalStateException("Decoded image payload was empty")))
                    return
                }
                val actualSeed = obj.optLong("seed", -1L)
                val prompt = obj.optString("prompt", "")
                waiter(Result.success(PerchanceImageResult(bytes, actualSeed, prompt)))
            }.onFailure { err ->
                if (reqId.isNotEmpty()) {
                    imageWaiters.remove(reqId)?.invoke(Result.failure(err))
                }
            }
        }

        @JavascriptInterface
        fun onVerificationState(channel: String, active: Boolean, reason: String) {
            _verificationState.value = VerificationChallengeState(
                active = active,
                channel = channel,
                reason = reason
            )
        }
    }

    private fun buildBridgeHtml(): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<style>
  html, body { margin:0; padding:0; width:100%; height:100%; background:#0b0b0b; color:#f2f2f2; font-family:sans-serif; overflow:auto; }
  .verify-host { width:100%; min-height:320px; border:0; background:#141414; }
</style>
</head>
<body>
<script>
(function() {
  window.generatorName = "optihaunt";
  const TEXT_ORIGIN = "$TEXT_SERVER_ORIGIN";
  const IMAGE_ORIGIN = "$IMAGE_SERVER_ORIGIN";

  // -------- TEXT GENERATION (ai-text-plugin protocol) --------
  let textIframe = null;
  let textReady = false;
  const activeText = new Map();
  const pendingTextStarts = [];

  function ensureTextIframe() {
    if (textIframe) return textIframe;
    textIframe = document.createElement("iframe");
    textIframe.src = TEXT_ORIGIN + "/embed";
    textIframe.className = "verify-host";
    textIframe.style.cssText = "width:100%;height:340px;border:0;";
    document.body.appendChild(textIframe);
    return textIframe;
  }

  // -------- IMAGE GENERATION (text-to-image-plugin protocol) --------
  let encHost = null;
  let encLoading = false;
  const encWaiting = [];
  const activeImages = new Map();

  function loadTextEncoder() {
    if (encHost || encLoading) return;
    encLoading = true;
    import(IMAGE_ORIGIN + "/text-encoder/host.js").then(m => {
      encHost = m.createHost({ serverOrigin: IMAGE_ORIGIN });
      for (const ev of encWaiting.splice(0)) encHost.receive(ev, true);
    }).catch(() => {
      encLoading = false;
    });
  }

  window.optihauntStartText = function(cfg) {
    ensureTextIframe();
    const rec = {
      requestId: cfg.requestId,
      fullText: cfg.startWith || "",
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
      try {
        textIframe.contentWindow.postMessage(rec.payload, TEXT_ORIGIN);
        rec.keepAliveId = setInterval(() => {
          try {
            if (textIframe && textIframe.contentWindow) {
              textIframe.contentWindow.postMessage({ type: "streamKeepAlive", requestId: cfg.requestId }, TEXT_ORIGIN);
            }
          } catch (e) {}
        }, 800);
      } catch (e) {}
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
    loadTextEncoder();
    const iframeId = "if_" + cfg.requestId;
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
      removeBackground: false
    };
    const ifr = document.createElement("iframe");
    ifr.id = iframeId;
    ifr.className = "verify-host";
    ifr.style.cssText = "width:100%;height:360px;border:0;";
    ifr.src = IMAGE_ORIGIN + "/embed#" + encodeURIComponent(JSON.stringify(hashData));
    activeImages.set(cfg.requestId, { iframe: ifr, iframeId: iframeId, prompt: cfg.prompt });
    document.body.appendChild(ifr);
  };

  window.optihauntCancelImage = function(reqId) {
    const entry = activeImages.get(reqId);
    if (entry) {
      activeImages.delete(reqId);
      try { entry.iframe.remove(); } catch (e) {}
    }
  };

  window.addEventListener("message", function(e) {
    const d = e.data;
    if (!d || typeof d !== "object") return;

    if (e.origin === TEXT_ORIGIN) {
      if (d.type === "ready" || d.ready) {
        textReady = true;
        while (pendingTextStarts.length) (pendingTextStarts.shift())();
      }
      if (d.type === "verifying" || d.type === "verifyUser") {
        AndroidBridge.onVerificationState("text", true, "Perchance needs quick human verification for text generation.");
      } else if (d.type === "verified") {
        AndroidBridge.onVerificationState("text", false, "");
      }
      const reqId = d.requestId;
      const rec = reqId ? activeText.get(reqId) : null;
      if (!rec) return;

      if (d.type === "streamData" && d.value) {
        const delta = d.value.text || "";
        rec.fullText += delta;
        AndroidBridge.onTextEvent(JSON.stringify({ requestId: reqId, type: "chunk", delta: delta, fullText: rec.fullText }));
      } else if (d.type === "streamEnd") {
        clearInterval(rec.keepAliveId);
        activeText.delete(reqId);
        AndroidBridge.onTextEvent(JSON.stringify({ requestId: reqId, type: "end", fullText: rec.fullText }));
      } else if (d.type === "streamError") {
        if (d.status === "unknown_request_id" && !rec.retried && !rec.fullText) {
          rec.retried = true;
          setTimeout(() => {
            try { textIframe.contentWindow.postMessage(rec.payload, TEXT_ORIGIN); } catch (ex) {}
          }, 900);
          return;
        }
        clearInterval(rec.keepAliveId);
        activeText.delete(reqId);
        AndroidBridge.onTextEvent(JSON.stringify({
          requestId: reqId,
          type: "error",
          fullText: rec.fullText,
          message: String(d.status || "streamError")
        }));
      }
    } else if (e.origin === IMAGE_ORIGIN) {
      if (d.type === "textEncoderRequest") {
        if (encHost) {
          encHost.receive(e);
        } else {
          try { e.source.postMessage({ type: "textEncoderAck", key: d.key }, IMAGE_ORIGIN); } catch (ex) {}
          encWaiting.push(e);
          loadTextEncoder();
        }
        return;
      }
      if (d.readyForData && e.source) {
        try { e.source.postMessage({ type: "originNotify", origin: window.location.origin }, IMAGE_ORIGIN); } catch (ex) {}
      }
      if (d.type === "verifying" || d.verifyUser) {
        AndroidBridge.onVerificationState("image", true, "Perchance needs quick human verification for image generation.");
      } else if (d.type === "verified") {
        AndroidBridge.onVerificationState("image", false, "");
      }
      const reqId = d.requestId;
      if (!reqId) return;
      const entry = activeImages.get(reqId);
      if (!entry) return;

      if (d.finished) {
        activeImages.delete(reqId);
        try { entry.iframe.remove(); } catch (ex) {}
        const rawSeed = (d.inputs && d.inputs.seed != null) ? Number(d.inputs.seed) : -1;
        AndroidBridge.onImageResult(JSON.stringify({
          requestId: reqId,
          ok: true,
          dataUrl: d.dataUrl || "",
          seed: Number.isFinite(rawSeed) ? Math.trunc(rawSeed) : -1,
          prompt: entry.prompt
        }));
      } else if (d.failed) {
        activeImages.delete(reqId);
        try { entry.iframe.remove(); } catch (ex) {}
        AndroidBridge.onImageResult(JSON.stringify({
          requestId: reqId,
          ok: false,
          error: d.message || d.reason || "Image generation failed"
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
