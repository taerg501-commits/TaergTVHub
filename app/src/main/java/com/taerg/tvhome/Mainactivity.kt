package com.taerg.tvhome

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.tv.TvContract
import android.media.tv.TvInputManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#05060b"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isFocusable = true
            isFocusableInTouchMode = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    requestFocus()
                    evaluateJavascript("if(window.tvInitFocus){window.tvInitFocus();}", null)
                }
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                textZoom = 100
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            addJavascriptInterface(AndroidTVBridge(), "AndroidTV")
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        if (::webView.isInitialized) {
            webView.onResume()
            webView.requestFocus()
        }
    }

    override fun onPause() {
        if (::webView.isInitialized) {
            webView.onPause()
        }
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            webView.evaluateJavascript("if(window.tvHandleBack){window.tvHandleBack();}else if(window.tvGoHome){window.tvGoHome();}", null)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    inner class AndroidTVBridge {
        @JavascriptInterface
        fun openApp(packagesCsv: String): Boolean {
            val candidates = packagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            for (pkg in candidates) {
                val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                    ?: packageManager.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runOnUiThread { startActivity(intent) }
                    return true
                }
            }
            return false
        }

        @JavascriptInterface
        fun getInstalledApps(): String {
            val arr = JSONArray()
            try {
                val seen = HashSet<String>()
                val items = mutableListOf<Pair<String, String>>()

                val intents = listOf(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                )

                for (i in intents) {
                    val resolved = packageManager.queryIntentActivities(i, 0)
                    for (ri in resolved) {
                        val pkg = ri.activityInfo?.packageName ?: continue
                        if (pkg == packageName || !seen.add(pkg)) continue
                        val label = try {
                            ri.loadLabel(packageManager).toString().trim()
                        } catch (_: Exception) {
                            pkg
                        }
                        if (label.isNotEmpty()) {
                            items.add(label to pkg)
                        }
                    }
                }

                items.sortBy { it.first.lowercase() }
                for ((label, pkg) in items) {
                    val obj = JSONObject()
                    obj.put("name", label)
                    obj.put("pkg", pkg)
                    arr.put(obj)
                }
            } catch (_: Exception) {
                // return empty array on error
            }
            return arr.toString()
        }

        @JavascriptInterface
        fun getHdmiInputs(): String {
            val arr = JSONArray()
            try {
                val tvInputManager = getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
                val inputs = tvInputManager?.tvInputList ?: emptyList()
                for (input in inputs) {
                    if (!input.isPassthroughInput) continue
                    val customLabel = try {
                        input.loadCustomLabel(this@MainActivity)?.toString()?.trim()
                    } catch (_: Exception) { null }
                    val defaultLabel = try {
                        input.loadLabel(this@MainActivity)?.toString()?.trim()
                    } catch (_: Exception) { null }
                    val label = if (!customLabel.isNullOrEmpty()) customLabel else (defaultLabel ?: input.id)

                    val obj = JSONObject()
                    obj.put("id", input.id)
                    obj.put("name", label)
                    arr.put(obj)
                }
            } catch (_: Exception) {
                // return empty array if TvInputManager is restricted
            }
            return arr.toString()
        }

        @JavascriptInterface
        fun openInput(inputId: String): Boolean {
            return try {
                val uri = TvContract.buildChannelUriForPassthroughInput(inputId)
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runOnUiThread { startActivity(intent) }
                true
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun openInputSwitcher(): Boolean {
            val candidates = listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("content://android.media.tv/passthrough")),
                Intent("android.settings.TV_INPUT_SETTINGS"),
                Intent("com.mitv.tvhome.action.INPUT_SOURCE"),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in candidates) {
                try {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent.resolveActivity(packageManager) != null) {
                        runOnUiThread { startActivity(intent) }
                        return true
                    }
                } catch (_: Exception) {
                }
            }
            return false
        }

        @JavascriptInterface
        fun openUrl(url: String) {
            runOnUiThread {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openSettings() {
            runOnUiThread {
                try {
                    startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "تعذر فتح الإعدادات", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}