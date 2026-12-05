package com.custom.yt

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private lateinit var modSettingsScreen: ScrollView
    private lateinit var channelsContainer: LinearLayout
    private lateinit var floatingWidget: FrameLayout
    private lateinit var hideBubbleSwitch: Switch

    private val adHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com"
    )

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0F0F0F"))
        }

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

        // Double-tap anywhere on the WebView to bring back the floating icon if hidden
        val doubleTapDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (floatingWidget.visibility != View.VISIBLE) {
                    floatingWidget.visibility = View.VISIBLE
                    prefs.edit().putBoolean("hide_bubble", false).apply()
                    if (::hideBubbleSwitch.isInitialized) hideBubbleSwitch.isChecked = false
                    Toast.makeText(this@MainActivity, "Mod icon restored", Toast.LENGTH_SHORT).show()
                }
                return true
            }
        })

        webView.setOnTouchListener { _, event ->
            doubleTapDetector.onTouchEvent(event)
            false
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

        rootLayout.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // Floating App Icon Button + Quick Hide Badge
        floatingWidget = buildFloatingIconWidget(prefs)
        rootLayout.addView(
            floatingWidget,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                marginEnd = dp(12)
            }
        )

        // Full-Screen Dark Mod Settings UI
        modSettingsScreen = buildModSettingsScreen()
        modSettingsScreen.visibility = View.GONE
        rootLayout.addView(
            modSettingsScreen,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(rootLayout)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (modSettingsScreen.visibility == View.VISIBLE) {
                    modSettingsScreen.visibility = View.GONE
                } else if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })

        webView.loadUrl("https://m.youtube.com")
    }

    private fun buildFloatingIconWidget(prefs: android.content.SharedPreferences): FrameLayout {
        val wrapper = FrameLayout(this)

        val iconCircle = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = roundedBox("#FFFFFF", 24f, "#E50914")
            clipToOutline = true
            elevation = dp(6).toFloat()
            setOnClickListener {
                refreshChannelChips()
                modSettingsScreen.visibility = View.VISIBLE
            }
        }

        wrapper.addView(
            iconCircle,
            FrameLayout.LayoutParams(dp(48), dp(48)).apply {
                setMargins(dp(4), dp(6), dp(6), dp(4))
            }
        )

        // Small '×' hide button on the top-right corner of the floating icon
        val hideBadge = TextView(this).apply {
            text = "✕"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBox("#1C1C1E", 10f, "#555555")
            elevation = dp(8).toFloat()
            setOnClickListener {
                wrapper.visibility = View.GONE
                prefs.edit().putBoolean("hide_bubble", true).apply()
                if (::hideBubbleSwitch.isInitialized) hideBubbleSwitch.isChecked = true
                Toast.makeText(
                    this@MainActivity,
                    "Mod icon hidden (double-tap screen to show again)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        wrapper.addView(
            hideBadge,
            FrameLayout.LayoutParams(dp(20), dp(20)).apply {
                gravity = Gravity.TOP or Gravity.END
            }
        )

        if (prefs.getBoolean("hide_bubble", false)) {
            wrapper.visibility = View.GONE
        }

        return wrapper
    }

    private fun roundedBox(fillColor: String, radiusDp: Float, strokeColor: String? = null): GradientDrawable {
        val density = resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillColor))
            cornerRadius = radiusDp * density
            if (strokeColor != null) {
                setStroke((1.5f * density).toInt(), Color.parseColor(strokeColor))
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildModSettingsScreen(): ScrollView {
        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            isFillViewport = true
            isClickable = true
            isFocusable = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(16))
        }

        val backBtn = TextView(this).apply {
            text = "←"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(dp(4), dp(4), dp(16), dp(4))
            setOnClickListener {
                modSettingsScreen.visibility = View.GONE
            }
        }

        val topTitle = TextView(this).apply {
            text = "Mod settings"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }

        topBar.addView(backBtn)
        topBar.addView(topTitle)
        container.addView(topBar)

        // Hero Banner Card
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBox("#1C1C1E", 16f)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        val shieldBadge = TextView(this).apply {
            text = "▶"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBox("#E50914", 14f)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginEnd = dp(16)
            }
        }

        val bannerTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        bannerTextCol.addView(TextView(this).apply {
            text = "Mod settings"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        bannerTextCol.addView(TextView(this).apply {
            text = "Customize your YouTube experience"
            textSize = 13f
            setTextColor(Color.parseColor("#AAAAAA"))
        })

        banner.addView(shieldBadge)
        banner.addView(bannerTextCol)
        container.addView(
            banner,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        )

        fun createToggleCard(
            iconText: String,
            iconBg: String,
            title: String,
            subtitle: String,
            prefKey: String,
            defaultVal: Boolean,
            customListener: ((Boolean) -> Unit)? = null
        ): Pair<LinearLayout, Switch> {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBox("#1C1C1E", 16f)
                setPadding(dp(16), dp(16), dp(16), dp(16))
            }

            val iconView = TextView(this).apply {
                text = iconText
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = roundedBox(iconBg, 20f)
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                    marginEnd = dp(14)
                }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(10)
                }
            }
            textCol.addView(TextView(this).apply {
                text = title
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            textCol.addView(TextView(this).apply {
                text = subtitle
                textSize = 12.5f
                setTextColor(Color.parseColor("#9E9E9E"))
            })

            val sw = Switch(this).apply {
                isChecked = prefs.getBoolean(prefKey, defaultVal)
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean(prefKey, checked).apply()
                    if (customListener != null) {
                        customListener(checked)
                    } else {
                        injectModScript()
                    }
                }
            }

            card.addView(iconView)
            card.addView(textCol)
            card.addView(sw)
            return Pair(card, sw)
        }

        val cardMargin = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }

        container.addView(
            createToggleCard("AD", "#B71C1C", "Ad-Blocker", "Block ads in YouTube for a smoother experience.", "adblock", true).first,
            cardMargin
        )
        container.addView(
            createToggleCard("★", "#C79100", "Premium Features", "Background play, 3x speed & media controls.", "premium", true).first,
            cardMargin
        )
        container.addView(
            createToggleCard("✂", "#2C2C2E", "Short Remover", "Hide YouTube Shorts shelves and tab.", "shorts", true).first,
            cardMargin
        )

        // Hide Floating Icon Toggle
        val hideBubblePair = createToggleCard(
            "👁",
            "#2C2C2E",
            "Hide Floating Icon",
            "Hide the floating button (double-tap screen to restore).",
            "hide_bubble",
            false
        ) { checked ->
            floatingWidget.visibility = if (checked) View.GONE else View.VISIBLE
            if (checked) {
                modSettingsScreen.visibility = View.GONE
                Toast.makeText(this, "Double-tap anywhere to bring the icon back", Toast.LENGTH_SHORT).show()
            }
        }
        hideBubbleSwitch = hideBubblePair.second
        container.addView(hideBubblePair.first, cardMargin)

        // Channel Whitelist Card
        val whitelistCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBox("#1C1C1E", 16f)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val wlHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wlIcon = TextView(this).apply {
            text = "👥"
            textSize = 16f
            gravity = Gravity.CENTER
            background = roundedBox("#2C2C2E", 20f)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(14) }
        }
        val wlTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
        }
        wlTextCol.addView(TextView(this).apply {
            text = "Enable Channel Whitelist"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        wlTextCol.addView(TextView(this).apply {
            text = "Only show videos & Shorts from typed channels."
            textSize = 12.5f
            setTextColor(Color.parseColor("#9E9E9E"))
        })

        val wlSwitch = Switch(this).apply {
            isChecked = prefs.getBoolean("filter_on", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("filter_on", checked).apply()
                injectModScript()
                if (checked) {
                    val channels = getSavedChannels()
                    if (channels.isNotEmpty()) {
                        val handle = channels.first().removePrefix("@").replace(" ", "")
                        modSettingsScreen.visibility = View.GONE
                        webView.loadUrl("https://m.youtube.com/@$handle/videos")
                    }
                }
            }
        }
        wlHeader.addView(wlIcon)
        wlHeader.addView(wlTextCol)
        wlHeader.addView(wlSwitch)
        whitelistCard.addView(wlHeader)

        whitelistCard.addView(TextView(this).apply {
            text = "Add user + (Channel name or @handle):"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(16), 0, dp(8))
        })

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val channelInput = EditText(this).apply {
            hint = "Type channel name here"
            setHintTextColor(Color.parseColor("#777777"))
            setTextColor(Color.WHITE)
            textSize = 14f
            background = roundedBox("#141416", 22f, "#3A3A3C")
            setPadding(dp(16), dp(10), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }

        val addBtn = TextView(this).apply {
            text = "+"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBox("#2C2C2E", 21f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            setOnClickListener {
                val raw = channelInput.text.toString().trim()
                if (raw.isNotEmpty()) {
                    val existing = getSavedChannels().toMutableList()
                    raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { item ->
                        if (existing.none { it.equals(item, ignoreCase = true) }) {
                            existing.add(item)
                        }
                    }
                    prefs.edit().putString("allowed_channels", existing.joinToString(",")).apply()
                    channelInput.setText("")
                    refreshChannelChips()
                    injectModScript()
                }
            }
        }

        inputRow.addView(channelInput)
        inputRow.addView(addBtn)
        whitelistCard.addView(inputRow)

        whitelistCard.addView(TextView(this).apply {
            text = "Allowed channels (tap to open Videos):"
            textSize = 13f
            setTextColor(Color.parseColor("#BBBBBB"))
            setPadding(0, dp(14), 0, dp(8))
        })

        channelsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        whitelistCard.addView(channelsContainer)
        refreshChannelChips()

        container.addView(whitelistCard, cardMargin)

        // Info Footer Card
        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBox("#1C1C1E", 16f)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        infoCard.addView(TextView(this).apply {
            text = "i"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBox("#2C2C2E", 15f)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(12) }
        })
        infoCard.addView(TextView(this).apply {
            text = "These options help you control what you see on YouTube."
            textSize = 12.5f
            setTextColor(Color.parseColor("#9E9E9E"))
        })
        container.addView(infoCard)

        scroll.addView(container)
        return scroll
    }

    private fun getSavedChannels(): List<String> {
        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val raw = prefs.getString("allowed_channels", "") ?: ""
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun refreshChannelChips() {
        if (!::channelsContainer.isInitialized) return
        channelsContainer.removeAllViews()
        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val list = getSavedChannels()

        if (list.isEmpty()) {
            channelsContainer.addView(TextView(this).apply {
                text = "No channels added yet"
                textSize = 12.5f
                setTextColor(Color.parseColor("#777777"))
            })
            return
        }

        for (ch in list) {
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBox("#262629", 18f)
                setPadding(dp(12), dp(8), dp(12), dp(8))
            }

            val badge = TextView(this).apply {
                text = "▶"
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = roundedBox("#E50914", 6f)
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(16)).apply { marginEnd = dp(8) }
            }

            val nameTv = TextView(this).apply {
                text = ch
                textSize = 13.5f
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val handle = ch.removePrefix("@").replace(" ", "")
                    modSettingsScreen.visibility = View.GONE
                    webView.loadUrl("https://m.youtube.com/@$handle/videos")
                }
            }

            val removeTv = TextView(this).apply {
                text = "✕"
                textSize = 14f
                setTextColor(Color.parseColor("#AAAAAA"))
                setPadding(dp(10), 0, dp(2), 0)
                setOnClickListener {
                    val updated = getSavedChannels().filterNot { it.equals(ch, ignoreCase = true) }
                    prefs.edit().putString("allowed_channels", updated.joinToString(",")).apply()
                    refreshChannelChips()
                    injectModScript()
                }
            }

            pill.addView(badge)
            pill.addView(nameTv)
            pill.addView(removeTv)

            channelsContainer.addView(
                pill,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            )
        }
    }

    private fun injectModScript() {
        val prefs = getSharedPreferences("ModSettings", Context.MODE_PRIVATE)
        val adBlock = prefs.getBoolean("adblock", true)
        val premiumOn = prefs.getBoolean("premium", true)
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
                const premiumOn = $premiumOn;
                const removeShorts = $shorts;
                const filterOn = $filterOn;

                function norm(str) {
                    return (str || '').toLowerCase().replace(/[@\s._-]+/g, '');
                }

                const allowedRaw = '$escapedChannels'.split(',').map(s => s.trim()).filter(Boolean);
                const allowedNorm = allowedRaw.map(norm).filter(Boolean);
                const whitelistActive = filterOn && allowedNorm.length > 0;

                function ensureSpeedControl() {
                    const existing = document.getElementById('myyt-3x-btn');
                    if (!premiumOn) {
                        if (existing) existing.remove();
                        return;
                    }
                    if (existing) return;
                    const btn = document.createElement('button');
                    btn.id = 'myyt-3x-btn';
                    btn.textContent = '3x';
                    btn.style.cssText = 'position:fixed;right:14px;bottom:84px;z-index:99999;background:rgba(28,28,30,0.92);color:#fff;border:1px solid rgba(255,255,255,0.22);border-radius:14px;padding:5px 10px;font-size:12px;font-weight:700;cursor:pointer;';
                    let is3x = false;
                    btn.addEventListener('click', function() {
                        const vid = document.querySelector('video');
                        is3x = !is3x;
                        if (vid) {
                            vid.playbackRate = is3x ? 3.0 : 1.0;
                        }
                        btn.style.background = is3x ? '#E50914' : 'rgba(28,28,30,0.92)';
                    });
                    document.body.appendChild(btn);
                }

                window.modInterval = setInterval(() => {
                    ensureSpeedControl();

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

                    if (removeShorts && !whitelistActive) {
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

                    const path = window.location.pathname || '';
                    const isWatch = path.includes('/watch');
                    const isSettings = path.includes('/account') || path.includes('/settings');

                    if (whitelistActive && !isWatch && !isSettings) {
                        document.querySelectorAll('ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-reel-item-renderer').forEach(card => {
                            const cardNorm = norm(card.innerText);
                            const links = Array.from(card.querySelectorAll('a[href]')).map(a => norm(a.getAttribute('href')));
                            const match = allowedNorm.some(ch => cardNorm.includes(ch) || links.some(h => h.includes(ch)));
                            card.style.display = match ? '' : 'none';
                        });
                    }
                }, 700);
            })();
        """.trimIndent()

        webView.evaluateJavascript(js, null)
    }
}
