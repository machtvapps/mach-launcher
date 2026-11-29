package io.github.machtvapps.machlauncher

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

class MenuColors(
    val day: Boolean,
    val ink: Int,
    val secondary: Int,
    val chevron: Int,
    val separator: Int,
    val rowTop: Int,
    val rowBottom: Int,
    val rowBorder: Int,
    val rowHighlight: Int,
    val box: Int,
    val knob: Int,
    val focusFill: Int,
    val focusBox: Int,
    val focusInk: Int,
    val focusChevron: Int,
)

val NIGHT_MENU = MenuColors(
    day = false,
    ink = 0xFFE8E9EC.toInt(),
    secondary = 0xFFAEAEB2.toInt(),
    chevron = 0xFF8E8E93.toInt(),
    separator = 0x1AE8E9EC,
    rowTop = 0x0FFFFFFF,
    rowBottom = 0x05FFFFFF,
    rowBorder = 0x14FFFFFF,
    rowHighlight = 0x14FFFFFF,
    box = 0x14FFFFFF,
    knob = 0xFF1C1C1E.toInt(),
    focusFill = Color.WHITE,
    focusBox = 0xFFE5E5EA.toInt(),
    focusInk = 0xFF15171B.toInt(),
    focusChevron = 0xFF8E8E93.toInt(),
)

val DAY_MENU = MenuColors(
    day = true,
    ink = 0xFF15171B.toInt(),
    secondary = 0xFF5E5E5E.toInt(),
    chevron = 0xFF6C6C70.toInt(),
    separator = 0x1A15171B,
    rowTop = 0x8CFFFFFF.toInt(),
    rowBottom = 0x8CFFFFFF.toInt(),
    rowBorder = 0xBFFFFFFF.toInt(),
    rowHighlight = 0xE6FFFFFF.toInt(),
    box = 0x0F15171B,
    knob = Color.WHITE,
    focusFill = 0xFF15171B.toInt(),
    focusBox = 0xFF3A3A3C.toInt(),
    focusInk = Color.WHITE,
    focusChevron = 0xFFAEAEB2.toInt(),
)

private const val MIRROR_GRAIN = 2f
private const val FROST_GRAIN = 6f

private class Noise(private var state: Int) {
    fun next(): Float {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        return (state ushr 8) / 16777216f
    }
}

private class Mottling(private val w: Int, private val h: Int) {
    private val gx = 12
    private val gy = 17
    private val grid = Random(7).let { random -> FloatArray(gx * gy) { random.nextFloat() } }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)

    fun alpha(px: Float, py: Float): Float {
        val fy = ((py - 0.5f) / (h - 1).coerceAtLeast(1)).coerceIn(0f, 1f) * (gy - 1)
        val y0 = fy.toInt().coerceAtMost(gy - 2)
        val ty = smooth(fy - y0)
        val fx = ((px - 0.5f) / (w - 1).coerceAtLeast(1)).coerceIn(0f, 1f) * (gx - 1)
        val x0 = fx.toInt().coerceAtMost(gx - 2)
        val tx = smooth(fx - x0)
        val top = grid[y0 * gx + x0] + (grid[y0 * gx + x0 + 1] - grid[y0 * gx + x0]) * tx
        val bottom = grid[(y0 + 1) * gx + x0] + (grid[(y0 + 1) * gx + x0 + 1] - grid[(y0 + 1) * gx + x0]) * tx
        val v = top + (bottom - top) * ty
        return ((v * 0.55f - 0.12f) * 0.5f).coerceIn(0f, 1f)
    }
}

private fun toward(c: Float, target: Float, a: Float) = c + (target - c) * a

private fun glow(x: Float, y: Float, cx: Float, cy: Float, rx: Float, ry: Float): Float {
    val dx = (x - cx) / rx
    val dy = (y - cy) / ry
    return exp(-(dx * dx + dy * dy))
}

private fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun level(v: Float) = v.roundToInt().coerceIn(0, 255)

private const val LIGHT_STEP = 8

private fun light(day: Boolean, fx: Float, fy: Float, fw: Float, fh: Float, mottling: Mottling?, out: FloatArray) {
    val v = fy / fh
    var r: Float
    var g: Float
    var b: Float
    if (day) {
        r = 244f - 17f * v
        g = 245f - 15f * v
        b = 247f - 13f * v
        val ex = (fx - 0.5f * fw) / (1.4f * fw)
        val ey = (fy - 0.4f * fh) / fh
        val edgeA = ((sqrt(ex * ex + ey * ey) - 0.55f) / 0.45f).coerceIn(0f, 1f) * 0.16f
        r = toward(r, 140f, edgeA); g = toward(g, 150f, edgeA); b = toward(b, 168f, edgeA)
        val sx = (fx - fw) / (0.7f * fw)
        val sy = (fy - fh) / (0.6f * fh)
        val shadeA = (1f - sqrt(sx * sx + sy * sy) / 0.7f).coerceIn(0f, 1f) * 0.38f
        r = toward(r, 178f, shadeA); g = toward(g, 190f, shadeA); b = toward(b, 208f, shadeA)
        val kx = (fx - 0.18f * fw) / (0.8f * fw)
        val ky = fy / (0.6f * fh)
        val keyA = (1f - sqrt(kx * kx + ky * ky) / 0.7f).coerceIn(0f, 1f) * 0.95f
        r = toward(r, 255f, keyA); g = toward(g, 255f, keyA); b = toward(b, 255f, keyA)
        val frostA = mottling!!.alpha(fx, fy)
        r = toward(r, 255f, frostA); g = toward(g, 255f, frostA); b = toward(b, 255f, frostA)
    } else {
        r = 5f - 3f * v
        g = 6f - 4f * v
        b = 8f - 5f * v
        val lightA = glow(fx, fy, 0.42f * fw, -0.05f * fh, 0.55f * fw, 0.42f * fh) * 0.085f
        r = toward(r, 205f, lightA); g = toward(g, 215f, lightA); b = toward(b, 230f, lightA)
        val roomA = glow(fx, fy, 0.78f * fw, 0.95f * fh, 0.6f * fw, 0.35f * fh) * 0.03f
        r = toward(r, 170f, roomA); g = toward(g, 182f, roomA); b = toward(b, 200f, roomA)
        val ex = (fx - 0.5f * fw) / (0.75f * fw)
        val ey = (fy - 0.45f * fh) / (0.7f * fh)
        val edgeA = smoothstep(0.35f, 1.15f, sqrt(ex * ex + ey * ey)) * 0.75f
        r *= 1f - edgeA
        g *= 1f - edgeA
        b *= 1f - edgeA
    }
    out[0] = r
    out[1] = g
    out[2] = b
}

fun bakeMaterial(width: Int, height: Int, day: Boolean): Bitmap {
    val w = width.coerceAtLeast(1)
    val h = height.coerceAtLeast(1)
    val fw = w.toFloat()
    val fh = h.toFloat()
    val mottling = if (day) Mottling(w, h) else null
    val gw = w / LIGHT_STEP + 2
    val gh = h / LIGHT_STEP + 2
    val grid = FloatArray(gw * gh * 3)
    val sample = FloatArray(3)
    for (j in 0 until gh) {
        for (i in 0 until gw) {
            light(day, i * LIGHT_STEP + 0.5f, j * LIGHT_STEP + 0.5f, fw, fh, mottling, sample)
            val k = (j * gw + i) * 3
            grid[k] = sample[0]
            grid[k + 1] = sample[1]
            grid[k + 2] = sample[2]
        }
    }
    val pixels = IntArray(w * h)
    val noise = Noise(if (day) 0x2F6E2B1 else 0x1B873593)
    val grain = if (day) FROST_GRAIN else MIRROR_GRAIN
    for (y in 0 until h) {
        val j = y / LIGHT_STEP
        val ty = (y % LIGHT_STEP) / LIGHT_STEP.toFloat()
        for (x in 0 until w) {
            val i = x / LIGHT_STEP
            val tx = (x % LIGHT_STEP) / LIGHT_STEP.toFloat()
            val k00 = (j * gw + i) * 3
            val k10 = k00 + 3
            val k01 = k00 + gw * 3
            val k11 = k01 + 3
            val n = (noise.next() - 0.5f) * grain + noise.next() + noise.next() - 1f
            var argb = 0xFF shl 24
            for (c in 0 until 3) {
                val top = grid[k00 + c] + (grid[k10 + c] - grid[k00 + c]) * tx
                val bottom = grid[k01 + c] + (grid[k11 + c] - grid[k01 + c]) * tx
                argb = argb or (level(top + (bottom - top) * ty + n) shl (16 - 8 * c))
            }
            pixels[y * w + x] = argb
        }
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).also { it.prepareToDraw() }
}

class MenuCardPainter(private val d: Float) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = d
    }
    private val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = d }
    private var shader: Shader? = null
    private var shaderHeight = -1f
    private var shaderColors: MenuColors? = null

    fun draw(canvas: Canvas, w: Float, h: Float, radius: Float, colors: MenuColors, opacity: Float) {
        if (opacity <= 0f) return
        if (shaderHeight != h || shaderColors !== colors) {
            shader = LinearGradient(0f, 0f, 0f, h, colors.rowTop, colors.rowBottom, Shader.TileMode.CLAMP)
            shaderHeight = h
            shaderColors = colors
        }
        fill.shader = shader
        fill.alpha = (opacity * 255).roundToInt()
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fill)
        val half = d / 2f
        edge.color = colors.rowBorder
        edge.alpha = (Color.alpha(colors.rowBorder) * opacity).roundToInt()
        canvas.drawRoundRect(half, half, w - half, h - half, radius - half, radius - half, edge)
        highlight.color = colors.rowHighlight
        highlight.alpha = (Color.alpha(colors.rowHighlight) * opacity).roundToInt()
        canvas.drawLine(radius, 1.5f * d, w - radius, 1.5f * d, highlight)
    }
}

class MaterialPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()

    fun draw(canvas: Canvas, shape: Path, sheet: Bitmap, width: Float, height: Float) {
        matrix.setScale(width / sheet.width, height / sheet.height)
        paint.shader = BitmapShader(sheet, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        canvas.drawPath(shape, paint)
    }
}
