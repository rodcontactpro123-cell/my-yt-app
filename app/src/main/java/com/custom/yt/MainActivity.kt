package com.custom.yt

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private lateinit var modSettingsScreen: ScrollView
    private lateinit var channelsContainer: LinearLayout
    private lateinit var floatingWidget: FrameLayout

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
            setBackgroundColor(Color.parseColor("#0B0B0C"))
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

        val doubleTapDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (floatingWidget.visibility != View.VISIBLE) {
                    floatingWidget.visibility = View.VISIBLE
                    prefs.edit().putBoolean("hide_bubble", false).apply()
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

        floatingWidget = buildFloatingIconWidget(prefs, rootLayout)
        rootLayout.addView(
            floatingWidget,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = dp(240)
                topMargin = dp(380)
            }
        )

        modSettingsScreen = buildModSettingsScreen(prefs)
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

    @SuppressLint("ClickableViewAccessibility")
    private fun buildFloatingIconWidget(prefs: android.content.SharedPreferences, parent: FrameLayout): FrameLayout {
        val wrapper = FrameLayout(this)

        val iconCircle = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = roundedBox("#FFFFFF", 26f, "#E50914")
            clipToOutline = true
            elevation = dp(8).toFloat()
        }

        var downRawX = 0f
        var downRawY = 0f
        var startLeft = 0
        var startTop = 0
        var isDragging = false

        iconCircle.setOnTouchListener { v, event ->
            val lp = wrapper.layoutParams as FrameLayout.LayoutParams
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startLeft = lp.leftMargin
                    startTop = lp.topMargin
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val maxX = (parent.width - wrapper.width).coerceAtLeast(0)
                        val maxY = (parent.height - wrapper.height).coerceAtLeast(0)
                        lp.leftMargin = (startLeft + dx.toInt()).coerceIn(0, maxX)
                        lp.topMargin = (startTop + dy.toInt()).coerceIn(0, maxY)
                        wrapper.layoutParams = lp
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        v.performClick()
                        refreshChannelChips()
                        modSettingsScreen.visibility = View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }

        wrapper.addView(
            iconCircle,
            FrameLayout.LayoutParams(dp(52), dp(52)).apply {
                setMargins(dp(4), dp(6), dp(6), dp(4))
            }
        )

        val hideBadge = TextView(this).apply {
            text = "✕"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBox("#18181A", 10f, "#555555")
            elevation = dp(10).toFloat()
            setOnClickListener {
                wrapper.visibility = View.GONE
                prefs.edit().putBoolean("hide_bubble", true).apply()
                Toast.makeText(
                    this@MainActivity,
                    "Icon hidden (double-tap screen to show again)",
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

    private fun shieldGearDrawable(): Drawable = object : Drawable() {
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            val cx = w * 0.48f
            val cy = h * 0.50f

            // Red shield body
            val shieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E50914")
                style = Paint.Style.FILL
            }
            val shieldPath = Path().apply {
                moveTo(cx, h * 0.06f)
                lineTo(w * 0.86f, h * 0.20f)
                lineTo(w * 0.80f, h * 0.56f)
                quadTo(w * 0.68f, h * 0.82f, cx, h * 0.94f)
                quadTo(w * 0.24f, h * 0.82f, w * 0.12f, h * 0.56f)
                lineTo(w * 0.06f, h * 0.20f)
                close()
            }
            canvas.drawPath(shieldPath, shieldPaint)

            // White play triangle inside shield
            val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val triPath = Path().apply {
                moveTo(cx - w * 0.09f, cy - h * 0.15f)
                lineTo(cx + w * 0.18f, cy)
                lineTo(cx - w * 0.09f, cy + h * 0.15f)
                close()
            }
            canvas.drawPath(triPath, triPaint)

            // White gear badge at bottom-right
            val gx = w * 0.78f
            val gy = h * 0.78f
            val outerR = w * 0.19f
            val innerR = w * 0.13f
            val gearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val teeth = 8
            for (i in 0 until teeth) {
                val angle = (i * 2.0 * Math.PI / teeth).toFloat()
                val tx = gx + cos(angle) * outerR
                val ty = gy + sin(angle) * outerR
                canvas.drawCircle(tx, ty, w * 0.045f, gearPaint)
            }
            canvas.drawCircle(gx, gy, innerR, gearPaint)
            val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#18181A")
                style = Paint.Style.FILL
            }
            canvas.drawCircle(gx, gy, w * 0.055f, holePaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun crownDrawable(): Drawable = object : Drawable() {
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F5B800")
                style = Paint.Style.FILL
            }
            val path = Path().apply {
                moveTo(w * 0.14f, h * 0.72f)
                lineTo(w * 0.10f, h * 0.30f)
                lineTo(w * 0.34f, h * 0.50f)
                lineTo(w * 0.50f, h * 0.24f)
                lineTo(w * 0.66f, h * 0.50f)
                lineTo(w * 0.90f, h * 0.30f)
                lineTo(w * 0.86f, h * 0.72f)
                close()
            }
            canvas.drawPath(path, paint)
            canvas.drawRoundRect(w * 0.14f, h * 0.76f, w * 0.86f, h * 0.85f, 4f, 4f, paint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun scissorsDrawable(): Drawable = object : Drawable() {
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            val whiteStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = dp(2).toFloat()
                strokeCap = Paint.Cap.ROUND
            }
            val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E50914")
                style = Paint.Style.FILL
            }
            canvas.drawCircle(w * 0.28f, h * 0.28f, w * 0.11f, whiteStroke)
            canvas.drawCircle(w * 0.28f, h * 0.72f, w * 0.11f, whiteStroke)
            canvas.drawLine(w * 0.37f, h * 0.34f, w * 0.82f, h * 0.68f, whiteStroke)
            canvas.drawLine(w * 0.37f, h * 0.66f, w * 0.82f, h * 0.32f, whiteStroke)
            val tri = Path().apply {
                moveTo(w * 0.66f, h * 0.64f)
                lineTo(w * 0.86f, h * 0.75f)
                lineTo(w * 0.66f, h * 0.86f)
                close()
            }
            canvas.drawPath(tri, redPaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun usersDrawable(): Drawable = object : Drawable() {
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            canvas.drawCircle(w * 0.38f, h * 0.34f, w * 0.14f, paint)
            val p1 = Path().apply {
                moveTo(w * 0.12f, h * 0.78f)
                quadTo(w * 0.38f, h * 0.52f, w * 0.64f, h * 0.78f)
                close()
            }
            canvas.drawPath(p1, paint)

            canvas.drawCircle(w * 0.68f, h * 0.38f, w * 0.11f, paint)
            val p2 = Path().apply {
                moveTo(w * 0.50f, h * 0.78f)
                quadTo(w * 0.68f, h * 0.56f, w * 0.88f, h * 0.78f)
                close()
            }
            canvas.drawPath(p2, paint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun buildModSettingsScreen(prefs: android.content.SharedPreferences): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0B0C"))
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
            setPadding(dp(4), dp(4), dp(18), dp(4))
            setOnClickListener {
                modSettingsScreen.visibility = View.GONE
            }
        }

        val topTitle = TextView(this).apply {
            text = "Mod settings"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val menuDots = TextView(this).apply {
            text = "⋮"
            textSize = 22f
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(4), dp(4), dp(4))
            setOnClickListener {
                val shouldHide = floatingWidget.visibility == View.VISIBLE
                floatingWidget.visibility = if (shouldHide) View.GONE else View.VISIBLE
                prefs.edit().putBoolean("hide_bubble", shouldHide).apply()
                Toast.makeText(
                    this@MainActivity,
                    if (shouldHide) "Floating icon hidden (double-tap screen to restore)" else "Floating icon shown",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        topBar.addView(backBtn)
        topBar.addView(topTitle)
        topBar.addView(menuDots)
        container.addView(topBar)

        // Banner Card
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBox("#18181A", 16f, "#262629")
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        val bannerIcon = ImageView(this).apply {
            setImageDrawable(shieldGearDrawable())
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                marginEnd = dp(16)
            }
        }

        val bannerTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        bannerTextCol.addView(TextView(this).apply {
            text = "Mod settings"
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        bannerTextCol.addView(TextView(this).apply {
            text = "Customize your YouTube experience"
            textSize = 13.5f
            setTextColor(Color.parseColor("#A1A1A6"))
        })

        banner.addView(bannerIcon)
        banner.addView(bannerTextCol)
        container.addView(
            banner,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        )

        fun createToggleCard(
            iconView: View,
            title: String,
            subtitle: String,
            prefKey: String,
            defaultVal: Boolean
        ): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBox("#18181A", 16f, "#262629")
                setPadding(dp(16), dp(16), dp(16), dp(16))
            }

            iconView.layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                marginEnd = dp(14)
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(10)
                }
            }
            textCol.addView(TextView(this).apply {
                text = title
                textSize = 16.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            textCol.addView(TextView(this).apply {
                text = subtitle
                textSize = 12.5f
                setTextColor(Color.parseColor("#9E9EA4"))
            })

            val sw = Switch(this).apply {
                isChecked = prefs.getBoolean(prefKey, defaultVal)
                thumbTintList = ColorStateList.valueOf(Color.WHITE)
                trackTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Color.parseColor("#E50914"), Color.parseColor("#48484A"))
                )
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean(prefKey, checked).apply()
                    injectModScript()
                }
            }

            card.addView(iconView)
            card.addView(textCol)
            card.addView(sw)
            return card
        }

        val cardMargin = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }

        // 1. Ad-Blocker
        val adIcon = TextView(this).apply {
            text = "AD"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBox("#18181A", 21f, "#E50914")
        }
        container.addView(
            createToggleCard(
                adIcon,
                "Ad-Blocker",
                "Block ads in YouTube for a smoother experience.",
                "adblock",
                true
            ),
            cardMargin
        )

        // 2. Premium Features
        val crownIcon = ImageView(this).apply {
            setImageDrawable(crownDrawable())
        }
        container.addView(
            createToggleCard(
                crownIcon,
                "Premium Features",
                "Unlock premium features like background play, downloads and more.",
                "premium",
                true
            ),
            cardMargin
        )

        // 3. Short Remover
        val scissorsIcon = ImageView(this).apply {
            setImageDrawable(scissorsDrawable())
        }
        container.addView(
            createToggleCard(
                scissorsIcon,
                "Short Remover",
                "Automatically skip YouTube Shorts.",
                "shorts",
                false
            ),
            cardMargin
        )

        // 4. Enable Channel Whitelist
        val whitelistCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBox("#18181A", 16f, "#262629")
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val wlHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wlIcon = ImageView(this).apply {
            setImageDrawable(usersDrawable())
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(14) }
        }
        val wlTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
        }
        wlTextCol.addView(TextView(this).apply {
            text = "Enable Channel Whitelist"
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        wlTextCol.addView(TextView(this).apply {
            text = "Only allow videos from specific channels (if enabled)."
            textSize = 12.5f
            setTextColor(Color.parseColor("#9E9EA4"))
        })

        val wlSwitch = Switch(this).apply {
            isChecked = prefs.getBoolean("filter_on", false)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.parseColor("#E50914"), Color.parseColor("#48484A"))
            )
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("filter_on", checked).apply()
                if (checked) {
                    modSettingsScreen.visibility = View.GONE
                    webView.loadUrl("https://m.youtube.com")
                } else {
                    injectModScript()
                }
            }
        }
        wlHeader.addView(wlIcon)
        wlHeader.addView(wlTextCol)
        wlHeader.addView(wlSwitch)
        whitelistCard.addView(wlHeader)

        whitelistCard.addView(TextView(this).apply {
            text = "Add user + (Allowed channels, seperated by commas):"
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
            hint = "Type channel name her"
            setHintTextColor(Color.parseColor("#7A7A80"))
            setTextColor(Color.WHITE)
            textSize = 14f
            background = roundedBox("#121214", 22f, "#3A3A3C")
            setPadding(dp(16), dp(11), dp(16), dp(11))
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
                    if (prefs.getBoolean("filter_on", false)) {
                        injectModScript()
                    }
                }
            }
        }

        inputRow.addView(channelInput)
        inputRow.addView(addBtn)
        whitelistCard.addView(inputRow)

        whitelistCard.addView(TextView(this).apply {
            text = "Allowed channels:"
            textSize = 13f
            setTextColor(Color.parseColor("#C7C7CC"))
            setPadding(0, dp(14), 0, dp(8))
        })

        channelsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        whitelistCard.addView(channelsContainer)
        refreshChannelChips()

        container.addView(whitelistCard, cardMargin)

        // Info Footer
        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBox("#18181A", 16f, "#262629")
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
            setTextColor(Color.parseColor("#9E9EA4"))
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
                setTextColor(Color.parseColor("#7A7A80"))
            })
            return
        }

        for (ch in list) {
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBox("#262629", 18f)
                setPadding(dp(12), dp(8), dp(14), dp(8))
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
            }

            val removeTv = TextView(this).apply {
                text = "✕"
                textSize = 14f
                setTextColor(Color.parseColor("#B0B0B6"))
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
        val shorts = prefs.getBoolean("shorts", false)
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

                function toHandle(str) {
                    const clean = (str || '').trim().replace(/^@+/, '').replace(/\s+/g, '');
                    return clean ? '@' + clean : '';
                }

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
                    btn.style.cssText = 'position:fixed;left:14px;bottom:84px;z-index:99999;background:rgba(28,28,30,0.92);color:#fff;border:1px solid rgba(255,255,255,0.22);border-radius:14px;padding:5px 10px;font-size:12px;font-weight:700;cursor:pointer;';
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

                async function buildWhitelistedHomepageFeed() {
                    const path = window.location.pathname || '/';
                    if (path !== '/' && !path.startsWith('/feed')) return;

                    let box = document.getElementById('myyt-whitelist-feed');
                    if (!box) {
                        box = document.createElement('div');
                        box.id = 'myyt-whitelist-feed';
                        box.style.cssText = 'padding:12px 14px 40px 14px;background:#0F0F0F;color:#FFFFFF;min-height:70vh;';
                        const mainTarget = document.querySelector('ytm-browse, #app, main') || document.body;
                        mainTarget.prepend(box);
                    }

                    if (box.dataset.loadedFor === allowedRaw.join(',')) return;
                    box.dataset.loadedFor = allowedRaw.join(',');
                    box.innerHTML = '<div style="padding:16px;color:#A1A1A6;font-size:14px;">Loading videos & Shorts from whitelisted channels...</div>';

                    let cardsHtml = '';
                    for (const rawCh of allowedRaw) {
                        const handle = toHandle(rawCh);
                        if (!handle) continue;
                        try {
                            const res = await fetch('https://m.youtube.com/' + encodeURIComponent(handle) + '/videos', { credentials: 'include' });
                            const html = await res.text();
                            const doc = new DOMParser().parseFromString(html, 'text/html');
                            const anchors = Array.from(doc.querySelectorAll('a[href*="/watch?v="], a[href*="/shorts/"]'));
                            const seen = new Set();
                            let count = 0;

                            for (const a of anchors) {
                                const href = a.getAttribute('href') || '';
                                const matchId = href.match(/(?:v=|\/shorts\/)([a-zA-Z0-9_-]{6,})/);
                                if (!matchId) continue;
                                const vidId = matchId[1];
                                if (seen.has(vidId)) continue;
                                seen.add(vidId);

                                const title = (a.getAttribute('aria-label') || a.textContent || '').trim();
                                if (!title || title.length < 3) continue;

                                const isShort = href.includes('/shorts/');
                                const url = isShort
                                    ? 'https://m.youtube.com/shorts/' + vidId
                                    : 'https://m.youtube.com/watch?v=' + vidId;

                                cardsHtml += '<a href="' + url + '" style="display:flex;gap:12px;align-items:center;padding:10px;margin-bottom:10px;background:#18181A;border-radius:12px;text-decoration:none;color:#FFF;">'
                                    + '<img src="https://i.ytimg.com/vi/' + vidId + '/hqdefault.jpg" style="width:128px;height:72px;object-fit:cover;border-radius:8px;flex-shrink:0;" />'
                                    + '<div style="flex:1;min-width:0;">'
                                    + '<div style="font-size:14px;font-weight:600;line-height:1.3;color:#FFF;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;">' + title.replace(/</g, '&lt;') + '</div>'
                                    + '<div style="font-size:12px;color:#A1A1A6;margin-top:4px;">' + rawCh.replace(/</g, '&lt;') + (isShort ? ' • Short' : ' • Video') + '</div>'
                                    + '</div></a>';

                                count++;
                                if (count >= 8) break;
                            }
                        } catch (_) {}
                    }

                    if (!cardsHtml) {
                        box.innerHTML = '<div style="padding:18px;background:#18181A;border-radius:14px;color:#A1A1A6;font-size:13px;">Could not load videos for: ' + allowedRaw.join(', ').replace(/</g, '&lt;') + '. Check the channel name or @handle.</div>';
                    } else {
                        box.innerHTML = '<div style="font-size:15px;font-weight:700;margin-bottom:12px;color:#FFF;">Whitelisted Channels</div>' + cardsHtml;
                    }
                }

                window.modInterval = setInterval(() => {
                    ensureSpeedControl();

                    if (adBlock) {
                        const skip = document.querySelector(
                            '.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-overlay-close-button, button[aria-label*="Skip"], button[aria-label*="skip"]'
                        );
                        if (skip) skip.click();

                        document.querySelectorAll(
                            'ytm-promoted-sparkles-web-renderer, ytm-ad-slot-renderer, ytm-companion-slot'
                        ).forEach(el => {
                            el.style.display = 'none';
                        });

                        const video = document.querySelector('video');
                        const player = document.querySelector('#movie_player, .html5-video-player, ytm-player');
                        const isAd = Boolean(
                            document.querySelector('.ad-showing, .ad-interrupting, .ytp-ad-player-overlay, .ytm-ad-badge') ||
                            (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')))
                        );

                        if (video && isAd) {
                            video.muted = true;
                            if (isFinite(video.duration) && video.duration > 0) {
                                video.currentTime = Math.max(video.duration - 0.05, 0);
                            }
                        } else if (video && !isAd) {
                            video.muted = false;
                        }
                    }

                    const path = window.location.pathname || '/';
                    const isHomeOrFeed = path === '/' || path.startsWith('/feed');

                    if (whitelistActive && isHomeOrFeed) {
                        document.querySelectorAll('ytm-rich-item-renderer, ytm-reel-shelf-renderer, ytm-rich-section-renderer, ytm-browse > ytm-single-column-browse-results-renderer').forEach(el => {
                            if (!el.closest('#myyt-whitelist-feed')) {
                                el.style.display = 'none';
                            }
                        });
                        buildWhitelistedHomepageFeed();
                    } else {
                        const existingBox = document.getElementById('myyt-whitelist-feed');
                        if (existingBox) existingBox.remove();
                        document.querySelectorAll('ytm-browse > ytm-single-column-browse-results-renderer').forEach(el => {
                            el.style.display = '';
                        });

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
                    }
                }, 300);
            })();
        """.trimIndent()

        webView.evaluateJavascript(js, null)
    }
}
