package com.example.service

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.EmaaIconType
import com.example.model.HudOverlayEvent
import kotlin.math.abs

/**
 * Renders two iPhone-style Liquid Glass overlays above any app via TYPE_ACCESSIBILITY_OVERLAY
 * (zero SYSTEM_ALERT_WINDOW permission required):
 * 1) iOS Translucent Notification Banner: custom app icon, title, 1-line subtitle, "الآن",
 *    spring slide-down, swipe up to dismiss, auto-hide after ~2.5s.
 * 2) iOS Vertical Volume HUD: translucent vertical glass pill on the screen edge.
 */
class HudOverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    // Top iOS Notification Banner
    private var bannerRoot: LinearLayout? = null
    private var bannerIconView: OverlayLineIconView? = null
    private var bannerTitle: TextView? = null
    private var bannerSubtitle: TextView? = null
    private var isBannerAttached = false

    // Side iOS Vertical Volume HUD Pill
    private var volumeRoot: LinearLayout? = null
    private var volumePillView: VerticalVolumePillView? = null
    private var isVolumeAttached = false

    private val hideBannerRunnable = Runnable { animateBannerOut() }
    private val hideVolumeRunnable = Runnable { animateVolumeOut() }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    fun show(event: HudOverlayEvent) {
        mainHandler.post {
            showIosBanner(event)
            val vol = event.volumePercent
            if (vol != null) {
                showVerticalVolumeHud(vol, event.icon == EmaaIconType.VOLUME_MUTE)
            }
        }
    }

    private fun showIosBanner(event: HudOverlayEvent) {
        mainHandler.removeCallbacks(hideBannerRunnable)
        ensureBannerAttached()

        bannerIconView?.setIconType(event.icon)
        bannerTitle?.text = event.title

        if (!event.subtitle.isNullOrBlank()) {
            bannerSubtitle?.text = event.subtitle
            bannerSubtitle?.visibility = View.VISIBLE
        } else {
            bannerSubtitle?.visibility = View.GONE
        }

        animateBannerIn()
        val duration = if (event.isListening) 6000L else 2500L
        mainHandler.postDelayed(hideBannerRunnable, duration)
    }

    private fun showVerticalVolumeHud(percent: Int, isMuted: Boolean) {
        mainHandler.removeCallbacks(hideVolumeRunnable)
        ensureVolumeAttached()
        volumePillView?.updateVolume(percent, isMuted)
        animateVolumeIn()
        mainHandler.postDelayed(hideVolumeRunnable, 2100L)
    }

    private fun ensureBannerAttached() {
        if (isBannerAttached && bannerRoot != null) return

        val ibmFont = try {
            ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic)
        } catch (_: Exception) {
            Typeface.DEFAULT_BOLD
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = createLiquidBannerBg()
            elevation = dp(14).toFloat()
            alpha = 0f
            translationY = -dp(24).toFloat()
        }

        // Swipe up to dismiss gesture on banner
        var touchStartY = 0f
        container.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.rawY - touchStartY
                    if (dy < 0f) {
                        v.translationY = dy
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dy = ev.rawY - touchStartY
                    if (dy < -dp(24)) {
                        mainHandler.removeCallbacks(hideBannerRunnable)
                        animateBannerOut()
                    } else {
                        v.animate().translationY(0f).setDuration(160L).start()
                    }
                    true
                }
                else -> false
            }
        }

        val iconView = OverlayLineIconView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                marginEnd = dp(12)
            }
        }

        val textColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val topLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleTv = TextView(context).apply {
            setTextColor(Color.parseColor("#F5F7FA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = ibmFont
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val nowTv = TextView(context).apply {
            text = context.getString(R.string.now_label)
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = ibmFont
            setPadding(dp(8), 0, 0, 0)
        }

        topLine.addView(titleTv)
        topLine.addView(nowTv)

        val subtitleTv = TextView(context).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = ibmFont
            maxLines = 1
            visibility = View.GONE
        }

        textColumn.addView(topLine)
        textColumn.addView(subtitleTv)

        container.addView(iconView)
        container.addView(textColumn)

        val screenWidth = context.resources.displayMetrics.widthPixels
        val bannerWidth = (screenWidth - dp(28)).coerceAtMost(dp(420))

        val params = WindowManager.LayoutParams(
            bannerWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(42)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurBehindRadius = dp(20)
            }
        }

        try {
            windowManager.addView(container, params)
            bannerRoot = container
            bannerIconView = iconView
            bannerTitle = titleTv
            bannerSubtitle = subtitleTv
            isBannerAttached = true
        } catch (_: Exception) {
            isBannerAttached = false
        }
    }

    private fun ensureVolumeAttached() {
        if (isVolumeAttached && volumeRoot != null) return

        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            alpha = 0f
            scaleX = 0.85f
            scaleY = 0.85f
        }

        val pill = VerticalVolumePillView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(164))
        }
        wrapper.addView(pill)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(14)
        }

        try {
            windowManager.addView(wrapper, params)
            volumeRoot = wrapper
            volumePillView = pill
            isVolumeAttached = true
        } catch (_: Exception) {
            isVolumeAttached = false
        }
    }

    private fun createLiquidBannerBg(): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#E3151B2B"),
                Color.parseColor("#E31D1A33")
            )
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.parseColor("#47FFFFFF"))
        }
    }

    private fun animateBannerIn() {
        val view = bannerRoot ?: return
        view.visibility = View.VISIBLE
        view.animate().cancel()
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(view, View.ALPHA, view.alpha, 1f),
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, view.translationY, 0f)
            )
            duration = 260L
            interpolator = OvershootInterpolator(1.1f)
        }.start()
    }

    private fun animateBannerOut() {
        val view = bannerRoot ?: return
        view.animate()
            .alpha(0f)
            .translationY(-dp(28).toFloat())
            .setDuration(200L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction { view.visibility = View.GONE }
            .start()
    }

    private fun animateVolumeIn() {
        val view = volumeRoot ?: return
        view.visibility = View.VISIBLE
        view.animate().cancel()
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(view, View.ALPHA, view.alpha, 1f),
                ObjectAnimator.ofFloat(view, View.SCALE_X, view.scaleX, 1f),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, view.scaleY, 1f)
            )
            duration = 220L
            interpolator = OvershootInterpolator(1.15f)
        }.start()
    }

    private fun animateVolumeOut() {
        val view = volumeRoot ?: return
        view.animate()
            .alpha(0f)
            .scaleX(0.88f)
            .scaleY(0.88f)
            .setDuration(200L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction { view.visibility = View.GONE }
            .start()
    }

    fun destroy() {
        mainHandler.post {
            mainHandler.removeCallbacks(hideBannerRunnable)
            mainHandler.removeCallbacks(hideVolumeRunnable)
            if (isBannerAttached && bannerRoot != null) {
                try {
                    windowManager.removeViewImmediate(bannerRoot)
                } catch (_: Exception) {
                }
            }
            if (isVolumeAttached && volumeRoot != null) {
                try {
                    windowManager.removeViewImmediate(volumeRoot)
                } catch (_: Exception) {
                }
            }
            bannerRoot = null
            volumeRoot = null
            isBannerAttached = false
            isVolumeAttached = false
        }
    }
}

/**
 * Custom rounded-line icon badge rendered on native Canvas for the iOS translucent system banner.
 * Zero emojis.
 */
private class OverlayLineIconView(context: Context) : View(context) {
    private var iconType: EmaaIconType = EmaaIconType.APP_EMBLEM

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF0A84FF")
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()

    fun setIconType(type: EmaaIconType) {
        iconType = type
        bgPaint.color = when (type) {
            EmaaIconType.MIC -> Color.parseColor("#FFBF5AF2")
            EmaaIconType.HEART_LIKE -> Color.parseColor("#FFFF375F")
            EmaaIconType.WARNING, EmaaIconType.ACCESSIBILITY -> Color.parseColor("#FFFF9F0A")
            EmaaIconType.VOLUME_UP, EmaaIconType.VOLUME_DOWN, EmaaIconType.VOLUME_MUTE -> Color.parseColor("#FF32D4FF")
            else -> Color.parseColor("#FF0A84FF")
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val r = w * 0.30f
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, bgPaint)

        val pad = w * 0.24f
        val u = (w - pad * 2f) / 24f
        linePaint.strokeWidth = 2.0f * u
        canvas.save()
        canvas.translate(pad, pad)

        when (iconType) {
            EmaaIconType.VOLUME_UP, EmaaIconType.VOLUME_DOWN, EmaaIconType.VOLUME_MUTE -> {
                val p = Path().apply {
                    moveTo(4f * u, 9.5f * u); lineTo(8f * u, 9.5f * u)
                    lineTo(12.5f * u, 5.5f * u); lineTo(12.5f * u, 18.5f * u)
                    lineTo(8f * u, 14.5f * u); lineTo(4f * u, 14.5f * u); close()
                }
                canvas.drawPath(p, linePaint)
                if (iconType == EmaaIconType.VOLUME_MUTE) {
                    canvas.drawLine(15.5f * u, 9f * u, 20.5f * u, 15f * u, linePaint)
                    canvas.drawLine(20.5f * u, 9f * u, 15.5f * u, 15f * u, linePaint)
                } else {
                    canvas.drawArc(RectF(13f * u, 8f * u, 19f * u, 16f * u), -45f, 90f, false, linePaint)
                }
            }
            EmaaIconType.MIC -> {
                canvas.drawRoundRect(RectF(9f * u, 3.5f * u, 15f * u, 13.5f * u), 3f * u, 3f * u, linePaint)
                canvas.drawArc(RectF(6f * u, 8.5f * u, 18f * u, 17.5f * u), 0f, 180f, false, linePaint)
                canvas.drawLine(12f * u, 17.5f * u, 12f * u, 21f * u, linePaint)
            }
            EmaaIconType.NEXT_VIDEO, EmaaIconType.PALM_SWIPE_UP -> {
                canvas.drawLine(12f * u, 19f * u, 12f * u, 5f * u, linePaint)
                canvas.drawLine(7f * u, 10f * u, 12f * u, 5f * u, linePaint)
                canvas.drawLine(17f * u, 10f * u, 12f * u, 5f * u, linePaint)
            }
            EmaaIconType.PREV_VIDEO, EmaaIconType.PALM_SWIPE_DOWN -> {
                canvas.drawLine(12f * u, 5f * u, 12f * u, 19f * u, linePaint)
                canvas.drawLine(7f * u, 14f * u, 12f * u, 19f * u, linePaint)
                canvas.drawLine(17f * u, 14f * u, 12f * u, 19f * u, linePaint)
            }
            EmaaIconType.HEART_LIKE -> {
                val heart = Path().apply {
                    moveTo(12f * u, 19.5f * u)
                    cubicTo(5f * u, 14.5f * u, 3.8f * u, 10f * u, 5.4f * u, 7f * u)
                    cubicTo(6.8f * u, 4.6f * u, 10.2f * u, 4.8f * u, 12f * u, 7.6f * u)
                    cubicTo(13.8f * u, 4.8f * u, 17.2f * u, 4.6f * u, 18.6f * u, 7f * u)
                    cubicTo(20.2f * u, 10f * u, 19f * u, 14.5f * u, 12f * u, 19.5f * u)
                    close()
                }
                canvas.drawPath(heart, linePaint)
            }
            else -> {
                // Stylized gesture wave emblem
                canvas.drawArc(RectF(4f * u, 4f * u, 20f * u, 14f * u), 210f, 120f, false, linePaint)
                canvas.drawLine(9f * u, 15f * u, 9f * u, 9.5f * u, linePaint)
                canvas.drawLine(12f * u, 15f * u, 12f * u, 8.2f * u, linePaint)
                canvas.drawLine(15f * u, 15f * u, 15f * u, 9.5f * u, linePaint)
                canvas.drawArc(RectF(7f * u, 12f * u, 17f * u, 20f * u), 0f, 180f, false, linePaint)
            }
        }
        canvas.restore()
    }
}

/**
 * Authentic iPhone vertical translucent volume HUD pill.
 */
private class VerticalVolumePillView(context: Context) : View(context) {
    private var volumeFraction = 0.5f
    private var muted = false

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D8151B2B")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#52FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5F7FA")
        style = Paint.Style.FILL
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF0A84FF")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val clipPath = Path()
    private val pillRect = RectF()

    fun updateVolume(percent: Int, isMuted: Boolean) {
        volumeFraction = (percent / 100f).coerceIn(0f, 1f)
        muted = isMuted
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = w * 0.5f
        pillRect.set(1f, 1f, w - 1f, h - 1f)

        canvas.drawRoundRect(pillRect, radius, radius, trackPaint)

        clipPath.reset()
        clipPath.addRoundRect(pillRect, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)

        val fillHeight = h * volumeFraction
        canvas.drawRect(0f, h - fillHeight, w, h, fillPaint)
        canvas.restore()

        canvas.drawRoundRect(pillRect, radius, radius, borderPaint)

        // Subtle speaker glyph at bottom of vertical pill
        val cx = w * 0.5f
        val cy = h - w * 0.52f
        val u = w * 0.022f
        iconPaint.strokeWidth = 2.1f * u
        iconPaint.color = if (volumeFraction > 0.2f) Color.parseColor("#FF0F172A") else Color.WHITE

        val spk = Path().apply {
            moveTo(cx - 5f * u, cy - 2.4f * u)
            lineTo(cx - 1.8f * u, cy - 2.4f * u)
            lineTo(cx + 2f * u, cy - 5.5f * u)
            lineTo(cx + 2f * u, cy + 5.5f * u)
            lineTo(cx - 1.8f * u, cy + 2.4f * u)
            lineTo(cx - 5f * u, cy + 2.4f * u)
            close()
        }
        canvas.drawPath(spk, iconPaint)
        if (muted || abs(volumeFraction) < 0.01f) {
            canvas.drawLine(cx + 4.2f * u, cy - 2.5f * u, cx + 8f * u, cy + 2.5f * u, iconPaint)
            canvas.drawLine(cx + 8f * u, cy - 2.5f * u, cx + 4.2f * u, cy + 2.5f * u, iconPaint)
        }
    }
}
