package com.example.bingebang

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

internal data class CinejoyServerStream(
    val serverName: String,
    val url: String,
    val sourceType: String,
    val language: String?
)

internal object CinejoyWebResolver {
    private const val APP_ORIGIN = "https://cinejoy.pk"
    private const val RESOLVER_MODULE = "$APP_ORIGIN/_app/immutable/chunks/CmLbC6Wk.js"
    private const val SERVERS = "https://api2.wing.st/servers"
    private const val TIMEOUT_MS = 25_000L
    private const val MAX_SERVERS = 20
    private const val MAX_URL_LENGTH = 8_192

    suspend fun resolve(
        type: String,
        tmdbId: String,
        season: Int?,
        episode: Int?
    ): List<CinejoyServerStream> {
        if (type != "movie" && type != "tv") return emptyList()
        if (!tmdbId.matches(Regex("""\d+"""))) return emptyList()
        if (type == "tv" && (season == null || season <= 0 || episode == null || episode <= 0)) return emptyList()

        val context = applicationContext() ?: return emptyList()
        val handler = Handler(Looper.getMainLooper())
        return suspendCancellableCoroutine { continuation ->
            handler.post {
                if (!continuation.isActive) return@post
                val webView = try {
                    createWebView(context)
                } catch (_: Throwable) {
                    continuation.resumeWith(Result.success(emptyList()))
                    return@post
                }
                val completed = AtomicBoolean(false)
                val payload = JSONObject().apply {
                    put("tmdbId", tmdbId)
                    if (type == "tv") {
                        put("season", season)
                        put("episode", episode)
                    }
                }.toString()
                val script = resolverScript(type, payload)

                var timeout: Runnable? = null
                fun finish(streams: List<CinejoyServerStream>) {
                    if (!completed.compareAndSet(false, true)) return
                    try {
                        webView.removeJavascriptInterface("CinejoyBridge")
                        webView.stopLoading()
                        webView.destroy()
                    } catch (_: Throwable) {
                    }
                    timeout?.let(handler::removeCallbacks)
                    if (continuation.isActive) continuation.resumeWith(Result.success(streams))
                }

                timeout = Runnable { finish(emptyList()) }.also { handler.postDelayed(it, TIMEOUT_MS) }
                continuation.invokeOnCancellation { handler.post { finish(emptyList()) } }
                try {
                    webView.addJavascriptInterface(object {
                        @JavascriptInterface
                        fun resolve(json: String) {
                            val streams = parseStreams(json.take(MAX_JSON_CHARS))
                            handler.post { finish(streams) }
                        }
                    }, "CinejoyBridge")
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (view != null) runCatching { view.evaluateJavascript(script, null) }
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                    }
                    webView.loadDataWithBaseURL(
                        APP_ORIGIN,
                        "<!doctype html><html><head></head><body></body></html>",
                        "text/html",
                        "UTF-8",
                        null
                    )
                } catch (_: Throwable) {
                    finish(emptyList())
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context): WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = false
        settings.databaseEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.allowFileAccessFromFileURLs = false
        settings.allowUniversalAccessFromFileURLs = false
        settings.blockNetworkImage = true
        settings.loadsImagesAutomatically = false
        settings.setSupportMultipleWindows(false)
        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
    }

    private fun resolverScript(type: String, payloadJson: String): String {
        val typeLiteral = JSONObject.quote(type)
        return """
            (async () => {
              try {
                const mod = await import(${JSONObject.quote(RESOLVER_MODULE)});
                const type = $typeLiteral;
                const payload = $payloadJson;
                const response = await fetch(${JSONObject.quote(SERVERS)}, {cache: 'no-store'});
                if (!response.ok) throw new Error('server list unavailable');
                const providers = await response.json();
                const servers = (Array.isArray(providers.servers) ? providers.servers : [])
                  .filter(s => s && s.status === 'ok' && typeof s.name === 'string' && s.name.length > 0)
                  .slice(0, $MAX_SERVERS);
                const links = [];
                for (const server of servers) {
                  try {
                    const events = [];
                    const resolved = await mod.s(type, payload, event => events.push(event), server.name);
                    const found = [...events].reverse().find(e =>
                      e && e.status === 'found' && e.provider === server.name
                    );
                    const stream = resolved && resolved.result;
                    if (!found || !stream || typeof stream.url !== 'string') continue;
                    links.push({
                      serverName: server.name,
                      url: stream.url,
                      sourceType: typeof stream.sourceType === 'string' ? stream.sourceType : 'hls',
                      language: typeof server.language === 'string' ? server.language : null
                    });
                  } catch (_) {}
                }
                CinejoyBridge.resolve(JSON.stringify({links}));
              } catch (_) {
                CinejoyBridge.resolve(JSON.stringify({links: []}));
              }
            })();
        """.trimIndent()
    }

    private fun parseStreams(json: String): List<CinejoyServerStream> {
        val array = runCatching { JSONObject(json).optJSONArray("links") }.getOrNull() ?: return emptyList()
        return (0 until array.length().coerceAtMost(MAX_SERVERS)).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val serverName = item.optString("serverName").trim().take(100).ifBlank { return@mapNotNull null }
            val url = item.optString("url").trim().takeIf { it.length <= MAX_URL_LENGTH && isHttpsUrl(it) }
                ?: return@mapNotNull null
            CinejoyServerStream(
                serverName = serverName,
                url = url,
                sourceType = item.optString("sourceType").lowercase().take(20),
                language = item.optString("language").takeIf { it.isNotBlank() }?.take(100)
            )
        }.distinctBy { it.serverName to it.url }
    }

    internal fun isHttpsUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
            uri.userInfo.isNullOrBlank() && value.trim().none { it.isISOControl() }
    }

    private fun applicationContext(): Context? {
        val activityThread = runCatching {
            Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null)
        }.getOrNull()
        val appGlobals = runCatching {
            Class.forName("android.app.AppGlobals").getMethod("getInitialApplication").invoke(null)
        }.getOrNull()
        return (activityThread as? Context ?: appGlobals as? Context)?.applicationContext
    }

    private const val MAX_JSON_CHARS = 262_144
}
