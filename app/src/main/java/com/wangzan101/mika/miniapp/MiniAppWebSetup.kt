package com.wangzan101.mika.miniapp

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.wangzan101.mika.core.miniapp.MiniAppJson
import com.wangzan101.mika.core.miniapp.MiniAppManifest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayInputStream
import java.io.File

/**
 * 小应用页面的 WebView 设置（设计稿 §8.1、§8.3）：界面目录映射到 `https://app.mika.local/`，
 * 随 APK 带的组件库（assets `miniapp-lib/`）映射到 `https://lib.mika.local/`；别的地址只有清单声明了
 * `uses: net` 且是 https 才放行，否则回 403。不许文件地址、不开新窗口、不开调试；离开 app.mika.local 的跳转一律拦下。
 *
 * [install] 只设好 WebView，不加载；加载 [entryUrl]。试跑（`bridge == null`）时在页面脚本之前放一个假的 `window.mika`：
 * 查询给空表、写入回成功但不碰任何库、schema 是清单里的 tables 与 actions；页面调了清单里没有的动作记进
 * `window.__mikaProbeErrors`。
 *
 * 留给真界面（Task 20）的接缝：[bridge] 换成 `MiniAppBridge?`；[documentStartScripts] 里加主题变量与 `window.mikaStrings`；
 * [navigationAllowed] 为 false 的外部链接交给系统浏览器（试跑永远只拦不开）。
 */
object MiniAppWebSetup {
    const val APP_HOST = "app.mika.local"
    const val LIB_HOST = "lib.mika.local"

    /** 小应用界面入口的地址。 */
    fun entryUrl(manifest: MiniAppManifest): String = "https://$APP_HOST/" + manifest.ui.trimStart('/')

    /** [appId] 现在不用；真界面（Task 20）的桥按它认小应用。 */
    @Suppress("UNUSED_PARAMETER")
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    fun install(web: WebView, appId: String, uiDir: File, manifest: MiniAppManifest, bridge: Any?, probeMode: Boolean) {
        val context = web.context.applicationContext
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            setGeolocationEnabled(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        val appLoader = WebViewAssetLoader.Builder().setDomain(APP_HOST)
            .addPathHandler("/", WebViewAssetLoader.InternalStoragePathHandler(context, uiDir))
            .build()
        val assets = WebViewAssetLoader.AssetsPathHandler(context)
        val libLoader = WebViewAssetLoader.Builder().setDomain(LIB_HOST)
            .addPathHandler("/", WebViewAssetLoader.PathHandler { path ->
                if (path.split('/').any { it == ".." }) null else assets.handle("$LIB_ASSETS/$path")
            })
            .build()
        val net = "net" in manifest.uses
        val scripts = documentStartScripts(manifest, bridge == null)
        if (bridge != null) web.addJavascriptInterface(bridge, BRIDGE_NAME)
        val documentStart = scripts.isNotEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (documentStart) scripts.forEach { WebViewCompat.addDocumentStartJavaScript(web, it, setOf("https://$APP_HOST")) }

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url
                return when (url.host) {
                    // 自己的两个地址找不到文件时回 404，不让 WebView 真的去网上取
                    APP_HOST -> if (url.scheme == "https") appLoader.shouldInterceptRequest(url) ?: notFound() else forbidden()
                    LIB_HOST -> if (url.scheme == "https") libLoader.shouldInterceptRequest(url) ?: notFound() else forbidden()
                    else -> if (net && url.scheme == "https") null else forbidden()
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !navigationAllowed(request.url)

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                // 老 WebView 没有文档开始脚本：页面一开始就补上（可能晚于页面最前面的脚本）
                if (!documentStart && url != null && Uri.parse(url).host == APP_HOST) {
                    scripts.forEach { view.evaluateJavascript(it, null) }
                }
            }
        }
    }

    /** 只在小应用自己的地址里跳转；试跑和现在的真界面都拦下别的（真界面以后交系统浏览器）。 */
    private fun navigationAllowed(url: Uri): Boolean = url.scheme == "https" && url.host == APP_HOST

    /** 页面脚本之前要跑的：试跑时的假 `window.mika`。 */
    private fun documentStartScripts(manifest: MiniAppManifest, fakeBridge: Boolean): List<String> =
        if (fakeBridge) listOf(fakeMika(manifest)) else emptyList()

    /** 假的 `window.mika`：和组件库的桥同一套接口，全部返回 Promise，不碰任何库。 */
    internal fun fakeMika(manifest: MiniAppManifest): String {
        val full = MiniAppJson.encodeToJsonElement(MiniAppManifest.serializer(), manifest).jsonObject
        val schema = buildJsonObject {
            put("tables", full["tables"] ?: JsonObject(emptyMap()))
            put("actions", full["actions"] ?: JsonObject(emptyMap()))
        }
        val kinds = buildJsonObject { manifest.actions.forEach { (name, a) -> put(name, JsonPrimitive(a.kind.name)) } }
        return """
            (function () {
              if (window.mika) return;
              var SCHEMA = $schema;
              var KINDS = $kinds;
              var errors = window.__mikaProbeErrors = [];
              function fail(code, detail) {
                errors.push(code + ': ' + detail);
                var e = new Error(code + ': ' + detail);
                e.code = code; e.detail = detail;
                return Promise.reject(e);
              }
              function done(v) { return Promise.resolve(v === undefined ? null : v); }
              window.mika = {
                run: function (action, params) {
                  var kind = KINDS[action];
                  if (!kind) return fail('no_action', String(action));
                  if (kind === 'query' || kind === 'aggregate') return done({ columns: [], rows: [], total: 0 });
                  if (kind === 'insert' || kind === 'update' || kind === 'delete') return done({ batch: 0, op: kind, rows: [] });
                  return done(null);
                },
                query: function () { return done([]); },
                schema: function () { return done(JSON.parse(JSON.stringify(SCHEMA))); },
                undo: function () { return done({ batch: 0, op: 'undo', rows: [] }); },
                onChange: function () { return function () {}; },
                ui: {
                  toast: function () { return done(null); },
                  share: function () { return done(null); },
                  openFile: function () { return done(null); },
                  pickFile: function () { return done(null); }
                }
              };
            })();
        """.trimIndent()
    }

    private fun forbidden() = WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private fun notFound() = WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private const val BRIDGE_NAME = "MikaBridge"
    private const val LIB_ASSETS = "miniapp-lib"
}
