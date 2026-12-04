package com.chessshovel.android.overlay

import android.content.Context
import android.graphics.*
import android.view.View
import com.chessshovel.android.config.AppConfig
import com.chessshovel.android.engine.EngineResult
import com.chessshovel.android.engine.MoveClass
import com.chessshovel.android.engine.TopMove
import com.chessshovel.android.vision.BoardRegion
import kotlin.math.*

// All 5 arrow styles — matches the spec
enum class ArrowStyle {
    ARROW,          // ChessShovel default — wide polygon arrow with glow halo
    THIN,           // 3–4px stroke, sharp head, 70% opacity
    THICK,          // 10px, rounded caps, soft shadow
    SQUARES,        // glowing rounded-rect on destination, dim fill on origin
    CUBE,           // 3D-ish beveled square (ChessShovel humanStyle=cube)
    GRADIENT_TRAIL, // LinearGradient shader along path, BlurMaskFilter glow
}

data class DrawMove(
    val fromFile: Int, val fromRank: Int,
    val toFile: Int, val toRank: Int,
    val uciStr: String = "",
)

fun uciToDrawMove(uci: String): DrawMove? {
    if (uci.length < 4) return null
    val ff = uci[0] - 'a'; val fr = uci[1] - '1'
    val tf = uci[2] - 'a'; val tr = uci[3] - '1'
    if (ff < 0 || ff > 7 || fr < 0 || fr > 7) return null
    if (tf < 0 || tf > 7 || tr < 0 || tr > 7) return null
    return DrawMove(ff, fr, tf, tr, uci)
}

class OverlayRenderer(context: Context) : View(context) {

    private var boardRegion: BoardRegion? = null
    private var engineResult: EngineResult? = null
    private var config: AppConfig = AppConfig()
    private var humanSafeSquares: Set<Int> = emptySet()
    private var humanUnsafeSquares: Set<Int> = emptySet()
    private var forkSquares: Set<Int> = emptySet()
    private var newMoveReveal = 0f    // 0→1 animation progress for move materialise
    private var scanPulseRadius = 0f  // scan ring animation
    private var scanPulseAlpha = 0f
    private var brilliantPulse = 0f

    // Paints reused across frames
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val squarePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val evalBarBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val evalBarFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scanRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8E0F0.toInt(); textSize = 32f; typeface = Typeface.DEFAULT_BOLD
    }

    private val path = Path()
    private val gradShader get() = LinearGradient(0f, 0f, 1f, 1f,
        intArrayOf(0xFF7B5CFA.toInt(), 0xFF65D9E0.toInt()),
        null, Shader.TileMode.CLAMP)

    init {
        setBackgroundColor(Color.TRANSPARENT)
        setWillNotDraw(false)
    }

    fun update(region: BoardRegion?, result: EngineResult?, cfg: AppConfig) {
        boardRegion = region
        val prevBest = engineResult?.bestMove
        engineResult = result
        config = cfg
        if (result?.bestMove != null && result.bestMove != prevBest) {
            newMoveReveal = 0f
            animateReveal()
        }
        invalidate()
    }

    fun triggerScanPulse() {
        scanPulseRadius = 0f
        scanPulseAlpha = 1f
        animateScanPulse()
    }

    fun updateHumanSquares(safe: Set<Int>, unsafe: Set<Int>) {
        humanSafeSquares = safe
        humanUnsafeSquares = unsafe
        invalidate()
    }

    fun updateForkSquares(squares: Set<Int>) {
        forkSquares = squares
        invalidate()
    }

    // ── Reveal animation (new best move materialises) ─────────────
    private fun animateReveal() {
        postDelayed({
            newMoveReveal = (newMoveReveal + 0.08f).coerceAtMost(1f)
            invalidate()
            if (newMoveReveal < 1f) animateReveal()
        }, 12)
    }

    private fun animateScanPulse() {
        postDelayed({
            scanPulseRadius += 0.04f
            scanPulseAlpha = (1f - scanPulseRadius).coerceAtLeast(0f)
            invalidate()
            if (scanPulseAlpha > 0f) animateScanPulse()
        }, 16)
    }

    // ── Main draw ─────────────────────────────────────────────────
    override fun onDraw(canvas: Canvas) {
        val region = boardRegion ?: return
        val result = engineResult ?: return
        if (!config.enabled || !config.visualsEnabled) return

        val sqSize = region.size / 8f
        fun sqCx(f: Int) = region.left + (f + 0.5f) * sqSize
        fun sqCy(r: Int) = region.top + (7 - r + 0.5f) * sqSize
        fun sqLeft(f: Int) = region.left + f * sqSize
        fun sqTop(r: Int) = region.top + (7 - r) * sqSize

        // Human mode square overlays
        if (config.humanMode) {
            drawHumanSquares(canvas, region, sqSize, sqLeft = ::sqLeft, sqTop = ::sqTop)
        }

        // Fork highlights
        if (config.forkMode) {
            drawForkMarks(canvas, region, sqSize, sqLeft = ::sqLeft, sqTop = ::sqTop)
        }

        // Best/top moves arrows
        val moves = when (config.mode) {
            "top3" -> result.topMoves.take(config.arrowCount)
                .mapNotNull { uciToDrawMove(it.uci)?.let { mv -> Pair(mv, it) } }
            "best" -> result.topMoves.take(1)
                .mapNotNull { uciToDrawMove(it.uci)?.let { mv -> Pair(mv, it) } }
            else -> result.topMoves.take(1)
                .mapNotNull { uciToDrawMove(it.uci)?.let { mv -> Pair(mv, it) } }
        }

        val style = ArrowStyle.entries.find { it.name.lowercase() == config.arrowStyle.uppercase() }
            ?: ArrowStyle.ARROW

        moves.forEachIndexed { idx, (move, topMove) ->
            val alpha = if (idx == 0) newMoveReveal else 1f
            val rankColor = when (idx) {
                0 -> 0xFF65D9E0.toInt()   // best — teal
                1 -> 0xFF7B5CFA.toInt()   // second — violet
                else -> 0xFF4B3A8A.toInt() // third — dim violet
            }
            val opacityMult = when (idx) {
                0 -> config.arrowOpacity
                1 -> config.arrowOpacity * 0.75f
                else -> config.arrowOpacity * 0.55f
            }
            drawMoveArrow(canvas, move, style, rankColor, opacityMult * alpha,
                sqSize, region, topMove, sqCx = ::sqCx, sqCy = ::sqCy,
                sqLeft = ::sqLeft, sqTop = ::sqTop)
        }

        // Eval bar
        if (config.evalBar && config.showEval) {
            drawEvalBar(canvas, result, region)
        }

        // Scan pulse ring
        if (scanPulseAlpha > 0f) {
            drawScanPulse(canvas, region)
        }

        // Brilliant flash
        if (config.brilliantMode && result.classification == MoveClass.BRILLIANT) {
            drawBrilliantFlash(canvas, region)
        }
    }

    // ── Arrow drawing for each style ──────────────────────────────

    private fun drawMoveArrow(
        canvas: Canvas,
        move: DrawMove,
        style: ArrowStyle,
        color: Int,
        opacity: Float,
        sqSize: Float,
        region: BoardRegion,
        topMove: TopMove?,
        sqCx: (Int) -> Float,
        sqCy: (Int) -> Float,
        sqLeft: (Int) -> Float,
        sqTop: (Int) -> Float,
    ) {
        when (style) {
            ArrowStyle.ARROW          -> drawPolygonArrow(canvas, move, color, opacity, sqSize, sqCx, sqCy)
            ArrowStyle.THIN           -> drawThinArrow(canvas, move, color, opacity, sqSize, sqCx, sqCy)
            ArrowStyle.THICK          -> drawThickArrow(canvas, move, color, opacity, sqSize, sqCx, sqCy)
            ArrowStyle.SQUARES        -> drawSquaresStyle(canvas, move, color, opacity, sqSize, sqLeft, sqTop)
            ArrowStyle.CUBE           -> drawCubeStyle(canvas, move, color, opacity, sqSize, sqLeft, sqTop)
            ArrowStyle.GRADIENT_TRAIL -> drawGradientTrail(canvas, move, opacity, sqSize, sqCx, sqCy)
        }
    }

    // ARROW — wide polygon + glow halo (default ChessShovel style, ported to Canvas)
    private fun drawPolygonArrow(
        canvas: Canvas, move: DrawMove, color: Int, opacity: Float,
        sqSize: Float, sqCx: (Int) -> Float, sqCy: (Int) -> Float,
    ) {
        val x1 = sqCx(move.fromFile); val y1 = sqCy(move.fromRank)
        var x2 = sqCx(move.toFile);   var y2 = sqCy(move.toRank)
        val dx = x2 - x1; val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / len; val uy = dy / len
        val px = -uy; val py = ux

        val w = sqSize * 0.14f
        x2 -= ux * sqSize * 0.22f; y2 -= uy * sqSize * 0.22f

        val hl = w * 1.9f; val hw = w * 2.6f
        val bx = x2 - ux * hl; val by = y2 - uy * hl

        val pts = floatArrayOf(
            x1 + px * w / 2, y1 + py * w / 2,
            bx + px * w / 2, by + py * w / 2,
            bx + px * hw / 2, by + py * hw / 2,
            x2, y2,
            bx - px * hw / 2, by - py * hw / 2,
            bx - px * w / 2, by - py * w / 2,
            x1 - px * w / 2, y1 - py * w / 2,
        )

        path.reset()
        path.moveTo(pts[0], pts[1])
        for (i in 1 until 7) path.lineTo(pts[i * 2], pts[i * 2 + 1])
        path.close()

        // Halo
        haloPaint.apply {
            setColor(color); alpha = (opacity * 0.45f * 255).toInt()
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(w * 2.5f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawPath(path, haloPaint)

        // Main polygon
        arrowPaint.apply {
            setColor(color); alpha = (opacity * 0.92f * 255).toInt()
            style = Paint.Style.FILL
            maskFilter = null
        }
        canvas.drawPath(path, arrowPaint)

        // Origin circle
        arrowPaint.apply { alpha = (opacity * 0.9f * 255).toInt() }
        canvas.drawCircle(x1, y1, sqSize * 0.06f, arrowPaint)
    }

    // THIN — 3-4px stroke, sharp SVG-style arrowhead
    private fun drawThinArrow(
        canvas: Canvas, move: DrawMove, color: Int, opacity: Float,
        sqSize: Float, sqCx: (Int) -> Float, sqCy: (Int) -> Float,
    ) {
        val x1 = sqCx(move.fromFile); val y1 = sqCy(move.fromRank)
        var x2 = sqCx(move.toFile);   var y2 = sqCy(move.toRank)
        val dx = x2 - x1; val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / len; val uy = dy / len
        x2 -= ux * sqSize * 0.18f; y2 -= uy * sqSize * 0.18f

        arrowPaint.apply {
            setColor(color); alpha = (opacity * 0.70f * 255).toInt()
            style = Paint.Style.STROKE; strokeWidth = sqSize * 0.04f
            strokeCap = Paint.Cap.ROUND; maskFilter = null
        }
        canvas.drawLine(x1, y1, x2, y2, arrowPaint)

        // Sharp arrowhead
        val hw = sqSize * 0.09f; val hl = sqSize * 0.14f
        val px = -uy; val py = ux
        val hbx = x2 - ux * hl; val hby = y2 - uy * hl
        path.reset()
        path.moveTo(x2, y2)
        path.lineTo(hbx + px * hw, hby + py * hw)
        path.lineTo(hbx - px * hw, hby - py * hw)
        path.close()
        arrowPaint.style = Paint.Style.FILL
        canvas.drawPath(path, arrowPaint)
    }

    // THICK — 10px rounded stroke + destination glow
    private fun drawThickArrow(
        canvas: Canvas, move: DrawMove, color: Int, opacity: Float,
        sqSize: Float, sqCx: (Int) -> Float, sqCy: (Int) -> Float,
    ) {
        val x1 = sqCx(move.fromFile); val y1 = sqCy(move.fromRank)
        var x2 = sqCx(move.toFile);   var y2 = sqCy(move.toRank)
        val dx = x2 - x1; val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / len; val uy = dy / len
        x2 -= ux * sqSize * 0.20f; y2 -= uy * sqSize * 0.20f

        // Soft shadow
        haloPaint.apply {
            setColor(color); alpha = (opacity * 0.30f * 255).toInt()
            style = Paint.Style.STROKE; strokeWidth = sqSize * 0.22f
            strokeCap = Paint.Cap.ROUND
            maskFilter = BlurMaskFilter(sqSize * 0.1f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawLine(x1, y1, x2, y2, haloPaint)

        arrowPaint.apply {
            setColor(color); alpha = (opacity * 0.88f * 255).toInt()
            style = Paint.Style.STROKE; strokeWidth = sqSize * 0.13f
            strokeCap = Paint.Cap.ROUND; maskFilter = null
        }
        canvas.drawLine(x1, y1, x2, y2, arrowPaint)

        // Wide rounded arrowhead
        val hw = sqSize * 0.14f; val hl = sqSize * 0.18f
        val px = -(dy / len); val py = dx / len
        val hbx = x2 - ux * hl; val hby = y2 - uy * hl
        path.reset()
        path.moveTo(x2, y2)
        path.lineTo(hbx + px * hw, hby + py * hw)
        path.lineTo(hbx - px * hw, hby - py * hw)
        path.close()
        arrowPaint.style = Paint.Style.FILL
        canvas.drawPath(path, arrowPaint)
    }

    // SQUARES — glowing rounded rect on dest, dim fill on origin
    private fun drawSquaresStyle(
        canvas: Canvas, move: DrawMove, color: Int, opacity: Float,
        sqSize: Float, sqLeft: (Int) -> Float, sqTop: (Int) -> Float,
    ) {
        val pad = sqSize * 0.08f
        val r = sqSize * 0.14f

        // Origin — dim fill
        squarePaint.apply {
            setColor(color); alpha = (opacity * 0.25f * 255).toInt()
            style = Paint.Style.FILL; maskFilter = null
        }
        canvas.drawRoundRect(
            sqLeft(move.fromFile) + pad, sqTop(move.fromRank) + pad,
            sqLeft(move.fromFile) + sqSize - pad, sqTop(move.fromRank) + sqSize - pad,
            r, r, squarePaint)

        // Destination — bright glow stroke
        haloPaint.apply {
            setColor(color); alpha = (opacity * 0.45f * 255).toInt()
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(sqSize * 0.15f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(
            sqLeft(move.toFile) + pad, sqTop(move.toRank) + pad,
            sqLeft(move.toFile) + sqSize - pad, sqTop(move.toRank) + sqSize - pad,
            r, r, haloPaint)

        squarePaint.apply {
            setColor(color); alpha = (opacity * 0.85f * 255).toInt()
            style = Paint.Style.STROKE; strokeWidth = sqSize * 0.055f; maskFilter = null
        }
        canvas.drawRoundRect(
            sqLeft(move.toFile) + pad, sqTop(move.toRank) + pad,
            sqLeft(move.toFile) + sqSize - pad, sqTop(move.toRank) + sqSize - pad,
            r, r, squarePaint)
    }

    // CUBE — 3D beveled square path (ChessShovel humanStyle=cube, Android port)
    private fun drawCubeStyle(
        canvas: Canvas, move: DrawMove, color: Int, opacity: Float,
        sqSize: Float, sqLeft: (Int) -> Float, sqTop: (Int) -> Float,
    ) {
        val bevel = sqSize * 0.08f
        val pad = sqSize * 0.06f

        fun drawCubeSquare(file: Int, rank: Int, fillAlpha: Float) {
            val l = sqLeft(file) + pad; val t = sqTop(rank) + pad
            val r2 = l + sqSize - pad * 2; val b = t + sqSize - pad * 2

            // Top face
            path.reset()
            path.moveTo(l + bevel, t)
            path.lineTo(r2 - bevel, t)
            path.lineTo(r2, t + bevel)
            path.lineTo(r2, b - bevel)
            path.lineTo(r2 - bevel, b)
            path.lineTo(l + bevel, b)
            path.lineTo(l, b - bevel)
            path.lineTo(l, t + bevel)
            path.close()

            arrowPaint.apply {
                setColor(color); alpha = (opacity * fillAlpha * 255).toInt()
                style = Paint.Style.FILL; maskFilter = null
            }
            canvas.drawPath(path, arrowPaint)

            // Bevel highlight
            arrowPaint.apply {
                alpha = (opacity * (fillAlpha + 0.2f).coerceAtMost(1f) * 255).toInt()
                style = Paint.Style.STROKE; strokeWidth = sqSize * 0.03f
            }
            canvas.drawPath(path, arrowPaint)
        }

        drawCubeSquare(move.fromFile, move.fromRank, 0.30f)
        drawCubeSquare(move.toFile, move.toRank, 0.80f)
    }

    // GRADIENT TRAIL — the "light trail" style with LinearGradient along path
    private fun drawGradientTrail(
        canvas: Canvas, move: DrawMove, opacity: Float,
        sqSize: Float, sqCx: (Int) -> Float, sqCy: (Int) -> Float,
    ) {
        val x1 = sqCx(move.fromFile); val y1 = sqCy(move.fromRank)
        var x2 = sqCx(move.toFile);   var y2 = sqCy(move.toRank)
        val dx = x2 - x1; val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / len; val uy = dy / len
        x2 -= ux * sqSize * 0.20f; y2 -= uy * sqSize * 0.20f

        val strokeW = sqSize * 0.10f

        // Glow blur pass
        haloPaint.apply {
            shader = LinearGradient(
                x1, y1, x2, y2,
                intArrayOf(0x007B5CFA.toInt(), 0xFF7B5CFA.toInt(), 0xFF65D9E0.toInt()),
                floatArrayOf(0f, 0.4f, 1f),
                Shader.TileMode.CLAMP
            )
            alpha = (opacity * 200).toInt()
            style = Paint.Style.STROKE; strokeWidth = strokeW * 2.5f
            strokeCap = Paint.Cap.ROUND
            maskFilter = BlurMaskFilter(strokeW * 1.5f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawLine(x1, y1, x2, y2, haloPaint)

        // Sharp gradient stroke
        arrowPaint.apply {
            shader = LinearGradient(
                x1, y1, x2, y2,
                intArrayOf(0xFF7B5CFA.toInt(), 0xFF65D9E0.toInt()),
                null, Shader.TileMode.CLAMP
            )
            alpha = (opacity * 230).toInt()
            style = Paint.Style.STROKE; strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND; maskFilter = null
        }
        canvas.drawLine(x1, y1, x2, y2, arrowPaint)
        arrowPaint.shader = null

        // Destination burst
        haloPaint.apply {
            shader = null
            setColor(0xFF65D9E0.toInt())
            alpha = (opacity * 0.6f * 255).toInt()
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(sqSize * 0.2f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawCircle(x2, y2, sqSize * 0.1f, haloPaint)
    }

    // ── Human mode safe/unsafe overlays ───────────────────────────
    private fun drawHumanSquares(
        canvas: Canvas, region: BoardRegion, sqSize: Float,
        sqLeft: (Int) -> Float, sqTop: (Int) -> Float,
    ) {
        val safeColor   = Color.parseColor(config.humanSafeColor)
        val unsafeColor = Color.parseColor(config.humanUnsafeColor)
        val pad = sqSize * 0.06f; val r = sqSize * 0.12f

        fun drawSquare(sq: Int, color: Int) {
            val f = sq and 7; val rk = sq shr 3
            // Glow
            squarePaint.apply {
                setColor(color); alpha = 60; style = Paint.Style.FILL
                maskFilter = BlurMaskFilter(sqSize * 0.12f, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawRoundRect(sqLeft(f)+pad, sqTop(rk)+pad,
                sqLeft(f)+sqSize-pad, sqTop(rk)+sqSize-pad, r, r, squarePaint)
            // Fill
            squarePaint.apply { alpha = 55; maskFilter = null }
            canvas.drawRoundRect(sqLeft(f)+pad, sqTop(rk)+pad,
                sqLeft(f)+sqSize-pad, sqTop(rk)+sqSize-pad, r, r, squarePaint)
            // Stroke
            squarePaint.apply {
                alpha = 190; style = Paint.Style.STROKE; strokeWidth = sqSize * 0.04f
            }
            canvas.drawRoundRect(sqLeft(f)+pad, sqTop(rk)+pad,
                sqLeft(f)+sqSize-pad, sqTop(rk)+sqSize-pad, r, r, squarePaint)
        }

        humanSafeSquares.forEach { drawSquare(it, safeColor) }
        humanUnsafeSquares.forEach { drawSquare(it, unsafeColor) }
    }

    // ── Fork marks ────────────────────────────────────────────────
    private fun drawForkMarks(
        canvas: Canvas, region: BoardRegion, sqSize: Float,
        sqLeft: (Int) -> Float, sqTop: (Int) -> Float,
    ) {
        forkSquares.forEach { sq ->
            val f = sq and 7; val rk = sq shr 3
            val cx = sqLeft(f) + sqSize / 2; val cy = sqTop(rk) + sqSize / 2
            val r = sqSize * 0.42f
            squarePaint.apply {
                setColor(0xFFF97316.toInt()); alpha = 180
                style = Paint.Style.STROKE; strokeWidth = sqSize * 0.045f
                maskFilter = null
            }
            canvas.drawRect(sqLeft(f) + sqSize*0.06f, sqTop(rk) + sqSize*0.06f,
                sqLeft(f) + sqSize*0.94f, sqTop(rk) + sqSize*0.94f, squarePaint)
            // ⚡ icon placeholder (use a bitmap in real build)
            textPaint.textSize = sqSize * 0.28f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("⚡", cx, cy - sqSize*0.05f + textPaint.textSize/3, textPaint)
        }
    }

    // ── Eval bar ─────────────────────────────────────────────────
    private fun drawEvalBar(canvas: Canvas, result: EngineResult, region: BoardRegion) {
        val barW = 12f; val barH = region.size.toFloat()
        val x = region.left - barW - 6f; val y = region.top.toFloat()

        canvas.drawRect(x, y, x + barW, y + barH, evalBarBg)

        val cp = result.evalCp.coerceIn(-1200, 1200)
        val whiteFrac = (cp + 1200) / 2400f
        val whiteH = barH * whiteFrac

        evalBarFill.apply {
            shader = LinearGradient(x, y + barH, x, y,
                intArrayOf(0xFFEF5B6B.toInt(), 0xFF888888.toInt(), 0xFFFFFFFF.toInt()),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(x, y + barH - whiteH, x + barW, y + barH, evalBarFill)

        // Mate in N label
        if (result.mateIn != null) {
            textPaint.textSize = 11f; textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("M${abs(result.mateIn)}", x + barW / 2, y + barH / 2, textPaint)
        }
    }

    // ── Scan pulse ring ──────────────────────────────────────────
    private fun drawScanPulse(canvas: Canvas, region: BoardRegion) {
        val cx = region.left + region.size / 2f
        val cy = region.top + region.size / 2f
        val maxR = region.size * 0.75f
        scanRingPaint.apply {
            setColor(0xFF65D9E0.toInt())
            alpha = (scanPulseAlpha * 200).toInt()
            strokeWidth = 3f
            maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawCircle(cx, cy, maxR * scanPulseRadius, scanRingPaint)
    }

    // ── Brilliant flash ───────────────────────────────────────────
    private fun drawBrilliantFlash(canvas: Canvas, region: BoardRegion) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                region.left + region.size / 2f,
                region.top + region.size / 2f,
                region.size * 0.6f,
                intArrayOf(0x40AB8DFF.toInt(), 0x00AB8DFF.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(
            region.left.toFloat(), region.top.toFloat(),
            (region.left + region.size).toFloat(), (region.top + region.size).toFloat(),
            paint
        )
    }
}
