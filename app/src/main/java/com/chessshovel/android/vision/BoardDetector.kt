package com.chessshovel.android.vision

import android.graphics.*
import kotlin.math.*

data class BoardRegion(
    val left: Int,
    val top: Int,
    val size: Int,
    val confidence: Float,
    val flipped: Boolean = false,
)

data class DetectedBoard(
    val fen: String,
    val region: BoardRegion,
    val sideToMove: String = "w",
)

// Piece character encoding — same as ChessShovel / standard FEN
private const val EMPTY = '.'

class BoardDetector {

    // ── Public API ────────────────────────────────────────────────

    /**
     * Detect the chess board region inside a full-screen bitmap.
     * Returns null if no confident board found.
     */
    fun detectBoardRegion(bitmap: Bitmap): BoardRegion? {
        val gray = toGrayscale(bitmap)
        return findLargestChessGrid(gray, bitmap.width, bitmap.height)
    }

    /**
     * Given a bitmap and a known board region, extract and classify all 64 squares,
     * returning the FEN position string.
     */
    fun extractFen(bitmap: Bitmap, region: BoardRegion, boardSkin: String = "auto"): String {
        val boardBmp = cropAndResize(bitmap, region, 512)
        val grid = classifyAllSquares(boardBmp, boardSkin)
        return gridToFen(grid, region.flipped)
    }

    /**
     * Full pipeline: detect board then extract FEN.
     */
    fun analyze(
        bitmap: Bitmap,
        boardSkin: String = "auto",
        forcedRegion: BoardRegion? = null,
    ): DetectedBoard? {
        val region = forcedRegion ?: detectBoardRegion(bitmap) ?: return null
        val fen = extractFen(bitmap, region, boardSkin)
        return DetectedBoard(fen = fen, region = region)
    }

    // ── Board detection via grid-line analysis ────────────────────

    private fun toGrayscale(src: Bitmap): IntArray {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        return IntArray(px.size) { i ->
            val c = px[i]
            (77 * ((c shr 16) and 0xFF) + 150 * ((c shr 8) and 0xFF) + 29 * (c and 0xFF)) shr 8
        }
    }

    private fun findLargestChessGrid(gray: IntArray, w: Int, h: Int): BoardRegion? {
        // Downscale for speed — work at max 512px
        val scale = if (w > 512) 512f / w else 1f
        val sw = (w * scale).toInt(); val sh = (h * scale).toInt()
        val sg = downsample(gray, w, h, sw, sh)

        // Edge detect (Sobel-lite) → find horizontal/vertical line candidates
        val sobelH = sobelEdges(sg, sw, sh, horizontal = true)
        val sobelV = sobelEdges(sg, sw, sh, horizontal = false)

        // Project edges → find 9 evenly-spaced lines in each axis
        val hLines = findGridLines(sobelH, sw, sh, horizontal = true)
        val vLines = findGridLines(sobelV, sw, sh, horizontal = false)

        if (hLines.size < 9 || vLines.size < 9) return null

        // Check regularity (8 equal intervals) — chess boards are square
        val hSpan = hLines.last() - hLines.first()
        val vSpan = vLines.last() - vLines.first()
        val aspectRatio = hSpan.toFloat() / vSpan.coerceAtLeast(1)
        if (aspectRatio < 0.7f || aspectRatio > 1.3f) return null

        // Convert back to original pixel coordinates
        val invScale = if (scale < 1f) (1f / scale) else 1f
        val left  = (vLines.first() * invScale).toInt()
        val top   = (hLines.first() * invScale).toInt()
        val size  = ((hSpan + vSpan) / 2 * invScale).toInt()
        val conf  = calculateConfidence(hLines, vLines)

        return BoardRegion(left = left, top = top, size = size, confidence = conf)
    }

    private fun downsample(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        val dst = IntArray(dw * dh)
        for (y in 0 until dh) {
            val sy = (y * sh / dh)
            for (x in 0 until dw) {
                val sx = (x * sw / dw)
                dst[y * dw + x] = src[sy * sw + sx]
            }
        }
        return dst
    }

    private fun sobelEdges(gray: IntArray, w: Int, h: Int, horizontal: Boolean): IntArray {
        val out = IntArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val g = if (horizontal) {
                    // Horizontal edge = vertical gradient
                    val t = gray[(y - 1) * w + x]
                    val b = gray[(y + 1) * w + x]
                    abs(b - t)
                } else {
                    val l = gray[y * w + (x - 1)]
                    val r = gray[y * w + (x + 1)]
                    abs(r - l)
                }
                out[y * w + x] = g.coerceIn(0, 255)
            }
        }
        return out
    }

    private fun findGridLines(edges: IntArray, w: Int, h: Int, horizontal: Boolean): List<Int> {
        val projection = if (horizontal) {
            IntArray(h) { y -> (0 until w).sumOf { x -> edges[y * w + x] } }
        } else {
            IntArray(w) { x -> (0 until h).sumOf { y -> edges[y * w + x] } }
        }

        // Find peaks in projection
        val size = if (horizontal) h else w
        val threshold = (projection.maxOrNull() ?: 0) * 0.3f
        val peaks = mutableListOf<Int>()
        val minGap = size / 20

        var lastPeak = -minGap
        for (i in 1 until size - 1) {
            if (projection[i] > threshold &&
                projection[i] >= projection[i - 1] &&
                projection[i] >= projection[i + 1] &&
                i - lastPeak > minGap
            ) {
                peaks.add(i)
                lastPeak = i
            }
        }

        // We need exactly 9 peaks (8 ranks/files + borders)
        return if (peaks.size >= 9) {
            // Keep the 9 most evenly spaced
            findBestNinePeaks(peaks)
        } else peaks
    }

    private fun findBestNinePeaks(peaks: List<Int>): List<Int> {
        if (peaks.size == 9) return peaks
        // Try all combinations of 9 from the detected peaks and pick most uniform
        // For perf, just take first+last and interpolate 7 interior points
        val span = peaks.last() - peaks.first()
        val step = span / 8f
        return List(9) { i -> (peaks.first() + i * step).toInt() }
    }

    private fun calculateConfidence(hLines: List<Int>, vLines: List<Int>): Float {
        fun uniformity(lines: List<Int>): Float {
            val gaps = lines.zipWithNext { a, b -> (b - a).toFloat() }
            val mean = gaps.average().toFloat()
            val variance = gaps.map { (it - mean).pow(2) }.average().toFloat()
            val cv = sqrt(variance) / mean.coerceAtLeast(1f)
            return (1f - cv.coerceIn(0f, 1f))
        }
        return (uniformity(hLines) + uniformity(vLines)) / 2f
    }

    // ── Square classification ─────────────────────────────────────

    private fun cropAndResize(src: Bitmap, region: BoardRegion, targetSize: Int): Bitmap {
        val cropped = Bitmap.createBitmap(
            src,
            region.left.coerceAtLeast(0),
            region.top.coerceAtLeast(0),
            region.size.coerceAtMost(src.width - region.left),
            region.size.coerceAtMost(src.height - region.top),
        )
        return Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
    }

    private fun classifyAllSquares(boardBmp: Bitmap, boardSkin: String): Array<CharArray> {
        val sqSize = boardBmp.width / 8
        val grid = Array(8) { CharArray(8) { EMPTY } }

        for (rank in 0 until 8) {
            for (file in 0 until 8) {
                val sq = Bitmap.createBitmap(boardBmp, file * sqSize, rank * sqSize, sqSize, sqSize)
                grid[rank][file] = classifySquare(sq, file, rank)
            }
        }
        return grid
    }

    // Template-matching based piece classifier.
    // Uses color histogram signature per piece type — lightweight, no ML dependency.
    // For production: swap this with a MobileNet-tiny ONNX model at same interface.
    private fun classifySquare(sq: Bitmap, file: Int, rank: Int): Char {
        val isLightSquare = (file + rank) % 2 == 0
        val pixels = IntArray(sq.width * sq.height)
        sq.getPixels(pixels, 0, sq.width, 0, 0, sq.width, sq.height)

        // Compute center crop pixel stats (avoid border noise)
        val cx = sq.width / 4; val cy = sq.height / 4
        val cw = sq.width / 2; val ch = sq.height / 2
        var rSum = 0; var gSum = 0; var bSum = 0; var n = 0

        for (y in cy until cy + ch) {
            for (x in cx until cx + cw) {
                val c = pixels[y * sq.width + x]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
                n++
            }
        }

        if (n == 0) return EMPTY
        val avgR = rSum / n; val avgG = gSum / n; val avgB = bSum / n
        val brightness = (avgR * 77 + avgG * 150 + avgB * 29) shr 8

        // Variance = how much content vs empty square
        var variance = 0.0
        for (y in cy until cy + ch) {
            for (x in cx until cx + cw) {
                val c = pixels[y * sq.width + x]
                val lum = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                variance += (lum - brightness).toDouble().pow(2)
            }
        }
        variance /= n

        // Low variance = likely empty square
        if (variance < 180) return EMPTY

        // White pieces are lighter than board, black pieces are darker
        // These thresholds are calibrated for chess.com/lichess default skins
        val isWhitePiece = when {
            isLightSquare -> brightness > 220
            else -> brightness > 180
        }

        // Shape-based classification via edge density per region
        val piece = classifyPieceShape(pixels, sq.width, isWhitePiece)
        return piece
    }

    private fun classifyPieceShape(pixels: IntArray, sqW: Int, isWhite: Boolean): Char {
        // Compute vertical silhouette profile (column heights of piece content)
        val colHeight = IntArray(sqW) { col ->
            var top = -1
            for (row in 0 until sqW) {
                val c = pixels[row * sqW + col]
                val lum = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                if (abs(lum - (if (isWhite) 220 else 60)) < 60) {
                    if (top == -1) top = row
                }
            }
            if (top == -1) 0 else sqW - top
        }

        val maxH = colHeight.maxOrNull() ?: 0
        val midH = colHeight[sqW / 2]
        val centerWidth = colHeight.count { it > maxH * 0.6f }
        val topWidth = colHeight.count { h ->
            h > maxH * 0.9f
        }

        // Heuristic shape rules (approximates silhouette of each piece type)
        // King: tallest, wide base, crown notch at top
        // Queen: tallest+wide top from crown
        // Rook: flat top, wide body
        // Bishop: narrow, pointed top
        // Knight: irregular/distinctive profile
        // Pawn: short, narrow
        val heightRatio = maxH.toFloat() / sqW
        return when {
            heightRatio > 0.85f && topWidth > sqW * 0.3f -> if (isWhite) 'Q' else 'q'
            heightRatio > 0.85f && topWidth <= sqW * 0.3f -> if (isWhite) 'K' else 'k'
            heightRatio > 0.65f && centerWidth < sqW * 0.35f -> if (isWhite) 'B' else 'b'
            heightRatio > 0.65f && centerWidth >= sqW * 0.35f -> if (isWhite) 'R' else 'r'
            heightRatio > 0.50f -> if (isWhite) 'N' else 'n'
            else -> if (isWhite) 'P' else 'p'
        }
    }

    // ── FEN serialization ─────────────────────────────────────────

    private fun gridToFen(grid: Array<CharArray>, flipped: Boolean): String {
        val sb = StringBuilder()
        for (rankIdx in 0 until 8) {
            val r = if (flipped) rankIdx else 7 - rankIdx
            var empty = 0
            for (fileIdx in 0 until 8) {
                val f = if (flipped) 7 - fileIdx else fileIdx
                val pc = grid[r][f]
                if (pc == EMPTY) {
                    empty++
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(pc)
                }
            }
            if (empty > 0) sb.append(empty)
            if (rankIdx < 7) sb.append('/')
        }
        sb.append(" w KQkq - 0 1")  // side/castling unknown — caller overrides
        return sb.toString()
    }

    // FEN side-to-move patch
    fun patchFen(fen: String, sideToMove: String, castling: String = "KQkq"): String {
        val parts = fen.split(" ").toMutableList()
        while (parts.size < 6) parts.add("-")
        parts[1] = sideToMove
        parts[2] = castling
        return parts.joinToString(" ")
    }
}
