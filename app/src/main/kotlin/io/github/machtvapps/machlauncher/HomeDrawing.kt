package io.github.machtvapps.machlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object Ease {
    val out = PathInterpolator(0.0f, 0.0f, 0.58f, 1.0f)
    val outCubic = PathInterpolator(0.215f, 0.61f, 0.355f, 1.0f)
    val inCubic = PathInterpolator(0.55f, 0.055f, 0.675f, 0.19f)
    val inOut = PathInterpolator(0.42f, 0.0f, 0.58f, 1.0f)
    val inOutCubic = PathInterpolator(0.645f, 0.045f, 0.355f, 1.0f)
    val fastOutSlowIn = PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)
}

fun blurPx(logicalBlur: Float, density: Float): Float {
    if (logicalBlur <= 0f) return 0f
    val sigmaPx = (logicalBlur * 0.57735f + 0.5f) * density
    return (sigmaPx - 0.5f) / 0.57735f
}

fun lerpColor(a: Int, b: Int, t: Float): Int = Color.argb(
    (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).toInt(),
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
)

fun drawCover(canvas: Canvas, source: Bitmap, dst: RectF, paint: Paint) {
    val scale = max(dst.width() / source.width, dst.height() / source.height)
    val srcW = dst.width() / scale
    val srcH = dst.height() / scale
    val left = (source.width - srcW) / 2f
    val top = (source.height - srcH) / 2f
    canvas.drawBitmap(
        source,
        Rect(left.roundToInt(), top.roundToInt(), (left + srcW).roundToInt(), (top + srcH).roundToInt()),
        dst,
        paint,
    )
}

fun roundedCover(source: Bitmap, width: Int, height: Int, radius: Float): Bitmap {
    val cover = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    drawCover(Canvas(cover), source, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
    val rounded = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    Canvas(rounded).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
    rounded.prepareToDraw()
    return rounded
}

class BakedShadow(width: Int, height: Int, radius: Float, blurDp: Float, d: Float) {
    private val blur = blurPx(blurDp, d)
    private val pad = ceil(blur * 1.8).toInt()
    private val bitmap = Bitmap.createBitmap(width + 2 * pad, height + 2 * pad, Bitmap.Config.ALPHA_8).also {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        Canvas(it).drawRoundRect(pad.toFloat(), pad.toFloat(), (pad + width).toFloat(), (pad + height).toFloat(), radius, radius, paint)
        it.prepareToDraw()
    }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, left: Float, top: Float, color: Int) {
        paint.color = color
        canvas.drawBitmap(bitmap, left - pad, top - pad, paint)
    }

    companion object {
        private val cache = HashMap<List<Int>, BakedShadow>()

        fun focus(width: Int, height: Int, radius: Float, d: Float) =
            cache.getOrPut(listOf(width, height, radius.toInt())) { BakedShadow(width, height, radius, 28f, d) }
    }
}

private const val RIM_WIDTH = 1f
private const val RIM_ALPHA = 0.5f
private val RIM_LIGHT_X = cos(Math.toRadians(45.0)).toFloat()
private val RIM_LIGHT_Y = sin(Math.toRadians(45.0)).toFloat()

class RimLight(width: Int, height: Int, radius: Float, d: Float) {
    private val bitmap: Bitmap
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }

    init {
        val w = width.toFloat()
        val h = height.toFloat()
        val stroke = RIM_WIDTH * d
        val outline = Path().apply { addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW) }
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        Canvas(mask).apply {
            clipPath(outline)
            drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2 * stroke
                maskFilter = BlurMaskFilter(stroke / 2f, BlurMaskFilter.Blur.NORMAL)
            })
        }
        val pixels = IntArray(width * height)
        mask.getPixels(pixels, 0, width, 0, 0, width, height)
        mask.recycle()
        val halfW = w / 2f
        val halfH = h / 2f
        val gradRadius = min(radius * 1.5f, min(halfW, halfH))
        val normal = FloatArray(2)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                val coverage = pixels[i] ushr 24
                if (coverage == 0) continue
                edgeNormal(x + 0.5f - halfW, y + 0.5f - halfH, halfW, halfH, gradRadius, normal)
                val intensity = abs(normal[0] * RIM_LIGHT_X + normal[1] * RIM_LIGHT_Y)
                pixels[i] = ((coverage * intensity * RIM_ALPHA).roundToInt() shl 24) or 0xFFFFFF
            }
        }
        bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        bitmap.prepareToDraw()
    }

    fun draw(canvas: Canvas, left: Float, top: Float) {
        canvas.drawBitmap(bitmap, left, top, paint)
    }
}

private const val LENS_DEPTH = 12f
private const val LENS_BEND = 24f

class GlassLens(width: Int, height: Int, radius: Float, private val d: Float) {
    private val cols = ceil(width / d).toInt()
    private val rows = ceil(height / d).toInt()
    private val sampleX = FloatArray(cols * rows)
    private val sampleY = FloatArray(cols * rows)

    init {
        val halfW = width / d / 2f
        val halfH = height / d / 2f
        val r = min(radius / d, min(halfW, halfH))
        val gradRadius = min(r * 1.5f, min(halfW, halfH))
        val normal = FloatArray(2)
        for (y in 0 until rows) {
            for (x in 0 until cols) {
                val i = y * cols + x
                val px = x + 0.5f - halfW
                val py = y + 0.5f - halfH
                val inside = -min(edgeDistance(px, py, halfW, halfH, r), 0f)
                var shift = 0f
                if (inside < LENS_DEPTH) {
                    val k = 1f - inside / LENS_DEPTH
                    shift = (1f - sqrt(1f - k * k)) * LENS_BEND
                    edgeNormal(px, py, halfW, halfH, gradRadius, normal)
                }
                sampleX[i] = x + 0.5f - shift * normal[0]
                sampleY[i] = y + 0.5f - shift * normal[1]
            }
        }
    }

    inner class Refraction(texture: Bitmap) {
        private val textureWidth = texture.width
        private val textureHeight = texture.height
        private val texels = IntArray(textureWidth * textureHeight).also {
            texture.getPixels(it, 0, textureWidth, 0, 0, textureWidth, textureHeight)
        }
        private val pixels = IntArray(cols * rows)
        private val bitmap = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(d, d) })
        }
        private var bakedLeft = Float.NaN
        private var bakedTop = Float.NaN

        fun at(left: Float, top: Float, screenWidth: Int, screenHeight: Int): Shader {
            if (left == bakedLeft && top == bakedTop) return shader
            bakedLeft = left
            bakedTop = top
            val scaleX = textureWidth / screenWidth.toFloat()
            val scaleY = textureHeight / screenHeight.toFloat()
            val maxX = textureWidth - 1f
            val maxY = textureHeight - 1f
            for (i in pixels.indices) {
                val tx = ((left + sampleX[i] * d) * scaleX - 0.5f).coerceIn(0f, maxX)
                val ty = ((top + sampleY[i] * d) * scaleY - 0.5f).coerceIn(0f, maxY)
                val x0 = tx.toInt()
                val y0 = ty.toInt()
                val x1 = min(x0 + 1, textureWidth - 1)
                val y1 = min(y0 + 1, textureHeight - 1)
                val fx = tx - x0
                val fy = ty - y0
                val c00 = texels[y0 * textureWidth + x0]
                val c10 = texels[y0 * textureWidth + x1]
                val c01 = texels[y1 * textureWidth + x0]
                val c11 = texels[y1 * textureWidth + x1]
                pixels[i] = (0xFF shl 24) or
                    (bilinear(c00, c10, c01, c11, fx, fy, 16) shl 16) or
                    (bilinear(c00, c10, c01, c11, fx, fy, 8) shl 8) or
                    bilinear(c00, c10, c01, c11, fx, fy, 0)
            }
            bitmap.setPixels(pixels, 0, cols, 0, 0, cols, rows)
            return shader
        }
    }
}

private const val GLASS_FLOOR = 64
private val LINEAR = FloatArray(256) {
    val v = it / 255f
    if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
}

private fun luminance(r: Int, g: Int, b: Int) = 0.2126f * LINEAR[r] + 0.7152f * LINEAR[g] + 0.0722f * LINEAR[b]

private val DARK_GLASS_LIMIT = 1.05f / 3f - 0.05f
private val LIGHT_GLASS_LIMIT = 3f * (luminance(0x1C, 0x1C, 0x1E) + 0.05f) - 0.05f

fun glassTint(texture: Bitmap, left: Float, top: Float, width: Int, height: Int, screenWidth: Int, screenHeight: Int, day: Boolean): Int {
    val scaleX = texture.width / screenWidth.toFloat()
    val scaleY = texture.height / screenHeight.toFloat()
    val x0 = (left * scaleX).toInt().coerceIn(0, texture.width - 1)
    val y0 = (top * scaleY).toInt().coerceIn(0, texture.height - 1)
    val x1 = ceil((left + width) * scaleX).toInt().coerceIn(x0 + 1, texture.width)
    val y1 = ceil((top + height) * scaleY).toInt().coerceIn(y0 + 1, texture.height)
    val w = x1 - x0
    val h = y1 - y0
    val pixels = IntArray(w * h)
    texture.getPixels(pixels, 0, w, x0, y0, w, h)

    fun passes(alpha: Int): Boolean {
        val k = alpha / 255f
        for (c in pixels) {
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (day) {
                val lit = luminance(r + ((255 - r) * k).roundToInt(), g + ((255 - g) * k).roundToInt(), b + ((255 - b) * k).roundToInt())
                if (lit < LIGHT_GLASS_LIMIT) return false
            } else {
                val dim = luminance((r * (1 - k)).roundToInt(), (g * (1 - k)).roundToInt(), (b * (1 - k)).roundToInt())
                if (dim > DARK_GLASS_LIMIT) return false
            }
        }
        return true
    }

    var lo = GLASS_FLOOR
    var hi = 255
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (passes(mid)) hi = mid else lo = mid + 1
    }
    return lo
}

fun glassTintColor(alpha: Int, day: Boolean): Int = if (day) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 0, 0, 0)

private fun bilinear(c00: Int, c10: Int, c01: Int, c11: Int, fx: Float, fy: Float, shift: Int): Int {
    val top = ((c00 shr shift) and 0xFF) + (((c10 shr shift) and 0xFF) - ((c00 shr shift) and 0xFF)) * fx
    val bottom = ((c01 shr shift) and 0xFF) + (((c11 shr shift) and 0xFF) - ((c01 shr shift) and 0xFF)) * fx
    return (top + (bottom - top) * fy).roundToInt()
}

private fun edgeDistance(px: Float, py: Float, halfW: Float, halfH: Float, radius: Float): Float {
    val cx = abs(px) - (halfW - radius)
    val cy = abs(py) - (halfH - radius)
    return sqrt(max(cx, 0f) * max(cx, 0f) + max(cy, 0f) * max(cy, 0f)) - radius + min(max(cx, cy), 0f)
}

private fun edgeNormal(px: Float, py: Float, halfW: Float, halfH: Float, gradRadius: Float, out: FloatArray) {
    val cx = abs(px) - (halfW - gradRadius)
    val cy = abs(py) - (halfH - gradRadius)
    val len = sqrt(max(cx, 0f) * max(cx, 0f) + max(cy, 0f) * max(cy, 0f))
    var gx: Float
    var gy: Float
    if (len > 0f) {
        gx = max(cx, 0f) / len
        gy = max(cy, 0f) / len
    } else {
        gx = if (cx >= cy) 1f else 0f
        gy = 1f - gx
    }
    out[0] = if (px < 0f) -gx else gx
    out[1] = if (py < 0f) -gy else gy
}

class ImageLayerView(context: Context, bitmap: Bitmap) : View(context) {
    var bitmap = bitmap
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    override fun hasOverlappingRendering() = false

    override fun onDraw(canvas: Canvas) {
        dst.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawBitmap(bitmap, null, dst, paint)
    }
}
