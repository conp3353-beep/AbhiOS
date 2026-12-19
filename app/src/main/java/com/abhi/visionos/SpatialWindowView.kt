package com.abhi.visionos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
class SpatialWindowView(
    context: Context,
    val appTitle: String,
    startUrl: String,
    initialWidthDp: Int = 460,
    initialHeightDp: Int = 300,
    private val onClose: (SpatialWindowView) -> Unit
) : LinearLayout(context) {

    val webView: WebView
    private var currentScale = 1.0f
    private var dX = 0f
    private var dY = 0f

    init {
        orientation = VERTICAL
        val density = resources.displayMetrics.density
        val wPx = (initialWidthDp * density).toInt()
        val hPx = (initialHeightDp * density).toInt()
        layoutParams = FrameLayout.LayoutParams(wPx, hPx)

        background = GradientDrawable().apply {
            setColor(Color.parseColor("#E60F172A"))
            cornerRadius = 18f * density
            setStroke((2f * density).toInt(), Color.parseColor("#6638BDF8"))
        }
        elevation = 16f * density
        cameraDistance = 8000f * density
        clipToOutline = true

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12 * density).toInt(), (6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
            setBackgroundColor(Color.parseColor("#FF1E293B"))
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (42 * density).toInt())
        }

        val titleView = TextView(context).apply {
            text = appTitle
            setTextColor(Color.WHITE)
            textSize = 13f
            layoutParams = LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(titleView)

        webView = WebView(context).apply {
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.parseColor("#0B1120"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString() ?: return false
                    return if (url.startsWith("http://") || url.startsWith("https://")) {
                        false
                    } else {
                        true
                    }
                }
            }
            loadUrl(startUrl)
        }

        fun makeBtn(label: String, bgHex: String, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 14f
                gravity = Gravity.CENTER
                val size = (30 * density).toInt()
                layoutParams = LayoutParams(size, size).apply {
                    marginStart = (5 * density).toInt()
                }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = 15f * density
                }
                setOnClickListener {
                    bringToFront()
                    onClick()
                }
            }
        }

        header.addView(makeBtn("◀", "#334155") { if (webView.canGoBack()) webView.goBack() })
        header.addView(makeBtn("⟳", "#334155") { webView.reload() })
        header.addView(makeBtn("−", "#334155") { setSpatialScale(currentScale - 0.15f) })
        header.addView(makeBtn("+", "#334155") { setSpatialScale(currentScale + 0.15f) })
        header.addView(makeBtn("✕", "#EF4444") {
            webView.destroy()
            onClose(this)
        })

        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    bringToFront()
                    dX = x - event.rawX
                    dY = y - event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val newX = event.rawX + dX
                    val newY = event.rawY + dY
                    x = newX
                    y = newY
                    applySpatialWallTilt()
                    true
                }
                else -> false
            }
        }

        addView(header)
        addView(webView)
    }

    fun setSpatialScale(newScale: Float) {
        currentScale = max(0.55f, min(1.65f, newScale))
        animate().scaleX(currentScale).scaleY(currentScale).setDuration(120).start()
    }

    fun applySpatialWallTilt() {
        val parentView = parent as? View ?: return
        val parentW = parentView.width.toFloat()
        if (parentW <= 0f) return
        val centerX = x + width / 2f
        val norm = ((centerX / parentW) - 0.5f) * 2f
        val targetRotY = (-norm * 28f).coerceIn(-32f, 32f)
        rotationY = targetRotY
    }
}
