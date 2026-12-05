package com.custom.yt

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView

    private val adHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com"
    )

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val rootLayout = FrameLayout(this)

        webView = object : WebView(this) {
            override fun onWindowVisibilityChanged(visibility: Int) {
                val bgPlay = prefs.getBoolean("premium", true)
                if (bgPlay && visibility != View.GONE) {
                    super.onWindowVisibilityChanged(View.VISIBLE)
                } else {
                    super.onWindowVisibilityChanged(visibility)
                }
            }
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val adBlockOn = prefs.getBoolean("adblock", true)
                val host = request?.url?.host?.lowercase() ?: return super.shouldInterceptRequest(view, request)
                if (adBlockOn && adHosts.any { host == it || host.endsWith(".$it") }) {
                    return WebResourceResponse("text/plain", "UTF-8", null)
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectModScript()
            }
        }

        rootLayout.addView(webView)

        val modBtn = Button(this).apply {
            text = "⚙ Mod Settings"
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#CC1F1F1F"))
            setPadding(28, 16, 28, 16)
            setOnClickListener { showModSettingsDialog() }
        }

        val btnParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            setMargins(24, 0, 0, 140)
        }
        rootLayout.addView(modBtn, btnParams)

        setContentView(rootLayout)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        webView.loadUrl("https://youtube.com")
    }

    private fun showModSettingsDialog() {
        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 20)
        }

        val swAdBlock = Switch(this).apply {
            text = "Ad Blocker"
            isChecked = prefs.getBoolean("adblock", true)
            setPadding(0, 16, 0, 16)
        }
        val swPremium = Switch(this).apply {
            text = "Premium Features (Background Play)"
            isChecked = prefs.getBoolean("premium", true)
            setPadding(0, 16, 0, 16)
        }
        val swShorts = Switch(this).apply {
            text = "Shorts Remover"
            isChecked = prefs.getBoolean("shorts", true)
            setPadding(0, 16, 0, 16)
        }
        val swChannelFilter = Switch(this).apply {
            text = "Enable Channel Whitelist"
            isChecked = prefs.getBoolean("filter_on", false)
            setPadding(0, 16, 0, 16)
        }

        val channelLabel = TextView(this).apply {
            text = "\nAdd User + (Allowed channels, separated by commas):"
        }
        val channelInput = EditText(this).apply {
            hint = "e.g. Marques Brownlee, MrBeast, Veritasium"
            setText(prefs.getString("allowed_channels", ""))
        }

        layout.addView(swAdBlock)
        layout.addView(swPremium)
        layout.addView(swShorts)
        layout.addView(swChannelFilter)
        layout.addView(channelLabel)
        layout.addView(channelInput)
        scrollView.addView(layout)

        AlertDialog.Builder(this)
            .setTitle("Mod Settings")
            .setView(scrollView)
            .setPositiveButton("Save & Apply") { _, _ ->
                prefs.edit()
                    .putBoolean("adblock", swAdBlock.isChecked)
                    .putBoolean("premium", swPremium.isChecked)
                    .putBoolean("shorts", swShorts.isChecked)
                    .putBoolean("filter_on", swChannelFilter.isChecked)
                    .putString("allowed_channels", channelInput.text.toString())
                    .apply()
                webView.reload()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun injectModScript() {
        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val adBlock = prefs.getBoolean("adblock", true)
        val shorts = prefs.getBoolean("shorts", true)
        val filterOn = prefs.getBoolean("filter_on", false)
        val rawChannels = prefs.getString("allowed_channels", "") ?: ""
        val escapedChannels = rawChannels
            .replace("\\", "\\\\")
            .replace("'", "\\'")

        val js = """
            (function() {
                if (window.modInterval) clearInterval(window.modInterval);
                const adBlock = $adBlock;
                const removeShorts = $shorts;
                const filterOn = $filterOn;
                const allowed = '$escapedChannels'.split(',').map(s => s.trim().toLowerCase()).filter(Boolean);

                window.modInterval = setInterval(() => {
                    if (adBlock) {
                        const skip = document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern');
                        if (skip) skip.click();
                        const closeOverlay = document.querySelector('.ytp-ad-overlay-close-button');
                        if (closeOverlay) closeOverlay.click();
                        const video = document.querySelector('video');
                        const adShowing = document.querySelector('.ad-showing, .ad-interrupting');
                        if (video && adShowing && isFinite(video.duration)) {
                            video.currentTime = video.duration;
                        }
                    }

                    if (removeShorts) {
                        document.querySelectorAll('ytm-reel-shelf-renderer, ytm-rich-section-renderer, a[href*="/shorts/"]').forEach(el => {
                            const container = el.closest('ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-reel-shelf-renderer, ytm-rich-section-renderer') || el;
                            container.style.display = 'none';
                        });
                        document.querySelectorAll('ytm-pivot-bar-item-renderer').forEach(tab => {
                            if (tab.innerText && tab.innerText.trim().toLowerCase() === 'shorts') {
                                tab.style.display = 'none';
                            }
                        });
                    }

                    const isSearch = window.location.pathname.includes('/results');
                    const isWatch = window.location.pathname.includes('/watch');
                    if (filterOn && allowed.length > 0 && !isSearch && !isWatch) {
                        document.querySelectorAll('ytm-rich-item-renderer, ytm-video-with-context-renderer').forEach(card => {
                            const text = (card.innerText || '').toLowerCase();
                            const match = allowed.some(ch => text.includes(ch));
                            card.style.display = match ? '' : 'none';
                        });
                    }
                }, 600);
            })();
        """.trimIndent()

        webView.evaluateJavascript(js, null)
    }
}
