package com.bench.hs

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class Box(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val score: Float)

// Pure functions, screen space: +x right, +y down, pixels.
object Detect {

    /** RGB ints (0xRRGGBB) -> boxes around blobs whose colour is within tol of rgb. */
    fun colourBoxes(
        px: IntArray, w: Int, h: Int, rgb: Int, tol: Int,
        dilateIter: Int, minCells: Int, maxMaskCells: Int, maxBoxFrac: Float,
    ): List<Box> {
        if (w <= 0 || h <= 0 || px.size < w * h) return emptyList()
        val tr = (rgb shr 16) and 0xFF
        val tg = (rgb shr 8) and 0xFF
        val tb = rgb and 0xFF

        var mask = BooleanArray(w * h)
        for (i in 0 until w * h) {
            val p = px[i]
            mask[i] = abs(((p shr 16) and 0xFF) - tr) <= tol &&
                abs(((p shr 8) and 0xFF) - tg) <= tol &&
                abs((p and 0xFF) - tb) <= tol
        }
        repeat(dilateIter) { mask = dilate(mask, w, h) }

        var count = 0
        for (m in mask) if (m) count++
        if (count == 0 || count > maxMaskCells) return emptyList()

        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        val out = ArrayList<Box>()
        val pad = dilateIter
        for (start in mask.indices) {
            if (!mask[start] || seen[start]) continue
            var sp = 0
            stack[sp++] = start
            seen[start] = true
            var minX = w
            var minY = h
            var maxX = -1
            var maxY = -1
            var n = 0
            while (sp > 0) {
                val i = stack[--sp]
                val x = i % w
                val y = i / w
                n++
                minX = min(minX, x); maxX = max(maxX, x)
                minY = min(minY, y); maxY = max(maxY, y)
                if (x > 0 && mask[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[sp++] = i - 1 }
                if (x < w - 1 && mask[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[sp++] = i + 1 }
                if (y > 0 && mask[i - w] && !seen[i - w]) { seen[i - w] = true; stack[sp++] = i - w }
                if (y < h - 1 && mask[i + w] && !seen[i + w]) { seen[i + w] = true; stack[sp++] = i + w }
            }
            if (n < minCells) continue
            var x1 = minX
            var y1 = minY
            var x2 = maxX + 1
            var y2 = maxY + 1
            if (x2 - x1 > 2 * pad + 2) { x1 += pad; x2 -= pad }
            if (y2 - y1 > 2 * pad + 2) { y1 += pad; y2 -= pad }
            if (x2 - x1 < 2 || y2 - y1 < 2) continue
            if ((x2 - x1) * (y2 - y1) > maxBoxFrac * w * h) continue
            out.add(Box(x1, y1, x2, y2, min(1f, n / (minCells * 10f))))
        }
        return out
    }

    private fun dilate(m: BooleanArray, w: Int, h: Int): BooleanArray {
        val out = m.copyOf()
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (!m[y * w + x]) continue
                if (x > 0) out[y * w + x - 1] = true
                if (x < w - 1) out[y * w + x + 1] = true
                if (y > 0) out[(y - 1) * w + x] = true
                if (y < h - 1) out[(y + 1) * w + x] = true
            }
        }
        return out
    }

    fun pickTarget(boxes: List<Box>, cx: Float, cy: Float): Box? =
        boxes.minByOrNull { b ->
            hypot((b.x1 + b.x2) / 2f - cx, (b.y1 + b.y2) / 2f - cy) - b.score * 400f
        }

    fun aimDelta(t: Box, cx: Float, cy: Float, sens: Float, yFrac: Float, maxStep: Int): Pair<Int, Int> {
        val tx = (t.x1 + t.x2) / 2f
        val ty = t.y1 + (t.y2 - t.y1) * yFrac
        val m = maxStep.toFloat()
        val dx = ((tx - cx) * sens).coerceIn(-m, m)
        val dy = ((ty - cy) * sens).coerceIn(-m, m)
        return dx.toInt() to dy.toInt()
    }
}
