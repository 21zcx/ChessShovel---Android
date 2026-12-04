package com.chessshovel.android.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.*
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.*

// Floating draggable orb — Repulsor-style breathing glow, ChessShovel violet/teal palette
class FloatingOrb(context: Context) : View(context) {

    var onTap: (() -> Unit)? = null
    var onDrag: ((Int, Int) -> Unit)? = null

    private val orbRadius = 112f   // 56dp ≈ 112px at 2x density
    private val centerX get() = width / 2f
    private val centerY get() = height / 2f

    // Breathing glow animator — opacity 0.4 ↔ 0.8, 2.5s, loop
    private var glowAlpha = 0.4f
    private val breathAnimator = ValueAnimator.ofFloat(0.4f, 0.8f).apply {
        duration = 2500
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            glowAlpha = it.animatedValue as Float
            invalidate()
        }
    }

    // Scan pulse triggered by capture
    private var scanPulse = 0f
    private var scanAlpha = 0f

    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint  = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2.4f; color = 0x33FFFFFF
    }
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f
    }

    // Touch tracking for drag vs tap
    private var downX = 0f; private var downY = 0f
    private var moved = false
    private val DRAG_THRESHOLD = 12f

    init {
        setWillNotDraw(false)
        breathAnimator.start()
    }

    fun triggerScanPulse() {
        scanPulse = 0f; scanAlpha = 1f
        animateScan()
    }

    private fun animateScan() {
        postDelayed({
            scanPulse += 0.03f; scanAlpha = (1f - scanPulse).coerceAtLeast(0f)
            invalidate()
            if (scanAlpha > 0f) animateScan()
        }, 16)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = centerX; val cy = centerY

        // Outer breathing glow — radial gradient, violet→teal
        glowPaint.shader = RadialGradient(cx, cy, orbRadius * 1.6f,
            intArrayOf(
                (((glowAlpha * 255).toInt() shl 24) or 0x7B5CFA),
                (((glowAlpha * 100).toInt() shl 24) or 0x65D9E0),
                0x00000000
            ),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, orbRadius * 1.6f, glowPaint)

        // Glass body — #1A0F2E→#2D1B4E radial gradient
        glassPaint.shader = RadialGradient(cx - orbRadius * 0.3f, cy - orbRadius * 0.3f,
            orbRadius * 1.1f,
            intArrayOf(0xDD2D1B4E.toInt(), 0xDD1A0F2E.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, orbRadius, glassPaint)

        // Glass edge stroke (1px inner, 20% white)
        canvas.drawCircle(cx, cy, orbRadius - 1f, strokePaint)

        // Shine highlight — top-left arc reflection
        shinePaint.shader = RadialGradient(
            cx - orbRadius * 0.35f, cy - orbRadius * 0.4f,
            orbRadius * 0.55f,
            intArrayOf(0x55FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx - orbRadius * 0.2f, cy - orbRadius * 0.25f,
            orbRadius * 0.45f, shinePaint)

        // ♟ Chess icon (simple text placeholder)
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCE8E0F0.toInt(); textSize = orbRadius * 0.9f
            textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("♟", cx, cy + orbRadius * 0.33f, iconPaint)

        // Scan pulse ring
        if (scanAlpha > 0f) {
            val maxR = orbRadius * (1f + scanPulse * 1.8f)
            scanPaint.apply {
                color = 0xFF65D9E0.toInt()
                alpha = (scanAlpha * 200).toInt()
                maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawCircle(cx, cy, maxR, scanPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX; downY = event.rawY; moved = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX; val dy = event.rawY - downY
                if (!moved && hypot(dx, dy) > DRAG_THRESHOLD) moved = true
                if (moved) onDrag?.invoke(event.rawX.toInt(), event.rawY.toInt())
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) onTap?.invoke()
            }
        }
        return true
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val size = (orbRadius * 2 * 1.7f).toInt()  // include glow overflow
        setMeasuredDimension(size, size)
    }

    fun pause() { breathAnimator.pause() }
    fun resume() { breathAnimator.resume() }

    fun destroy() {
        breathAnimator.cancel()
    }
}
