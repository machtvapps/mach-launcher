package io.github.machtvapps.machlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.view.View
import java.util.Calendar
import java.util.Date
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SCRIM = 0x59000000
private const val GLASS_SHADOW = 0x4D000000
private const val DATE_COLOR = 0xD9FFFFFF.toInt()
private const val LOW_BASELINE = 0.62f
private const val HIGH_BASELINE = 0.28f

class PeaksScreensaver : DreamService() {
    private val scope = MainScope()
    private var clock: Job? = null
    private var shownAsset: String? = null
    private lateinit var view: PeaksClockView
    private lateinit var baker: GlassBaker
    private lateinit var settings: SettingsService

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val metrics = resources.displayMetrics
        baker = GlassBaker(metrics.widthPixels, metrics.heightPixels, metrics.density)
        settings = SettingsService(getSharedPreferences("mach", Context.MODE_PRIVATE))
        view = PeaksClockView(
            this, metrics.density, metrics.widthPixels, metrics.heightPixels,
            Typeface.createFromAsset(assets, "fonts/Inter-ExtraBold.ttf"),
            Typeface.createFromAsset(assets, "fonts/Inter-Medium.ttf"),
        )
        setContentView(view)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        clock = scope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                show(now)
                delay(millisToNextMinute(now))
            }
        }
    }

    override fun onDreamingStopped() {
        clock?.cancel()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        scope.cancel()
        super.onDetachedFromWindow()
    }

    private suspend fun show(now: Long) {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val minutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        val lightFrom = settings.lightFromMinutes
        val darkFrom = settings.darkFromMinutes
        val day = isDaytime(settings.backgroundChoice, minutes, lightFrom, darkFrom)
        val asset = if (day) PEAKS_BY_DAY else PEAKS_BY_NIGHT
        if (asset != shownAsset) {
            val density = resources.displayMetrics.density
            val peaks = withContext(Dispatchers.Default) {
                val source = assets.open(bundledVariant(asset, density)).use { BitmapFactory.decodeStream(it) }
                val cover = baker.screenCover(source)
                view.dimmed(cover) to baker.glassFrom(cover)
            }
            shownAsset = asset
            view.setPeaks(peaks.first, peaks.second)
        }
        val time = Date(now)
        val clock = statusClock(time, DateFormat.is24HourFormat(this))
        val position = skyPosition(minutes, lightFrom, darkFrom)
        view.setClock(withContext(Dispatchers.Default) { view.bakeClock(clock, statusDate(time), position, day) })
    }
}

class BakedClock(val bitmap: Bitmap, val left: Int, val top: Int)

class PeaksClockView(
    context: Context,
    private val d: Float,
    private val screenWidth: Int,
    private val screenHeight: Int,
    extraBold: Typeface,
    medium: Typeface,
) : View(context) {
    private val radius = 24 * d
    private val spread = 2 * d
    private val pad = ceil(blurPx(20f, d) * 1.8f + spread).toInt()
    private val tilePadX = 32 * d
    private val tilePadY = 22 * d
    private val margin = 32 * d
    private val dateGap = 14 * d
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scrimPaint = Paint().apply { color = SCRIM }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = extraBold
        textSize = 88 * d
        letterSpacing = -0.02f
        color = Color.WHITE
    }
    private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = medium
        textSize = 20 * d
        color = DATE_COLOR
        textAlign = Paint.Align.CENTER
        setShadowLayer(4 * d, 0f, d, 0x80000000.toInt())
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GLASS_SHADOW
        maskFilter = BlurMaskFilter(blurPx(20f, d), BlurMaskFilter.Blur.NORMAL)
    }
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val capHeight = Rect().also { timePaint.getTextBounds("0", 0, 1, it) }.height()
    private var peaks: Bitmap? = null
    private var glass: Bitmap? = null
    private var clock: BakedClock? = null

    fun dimmed(cover: Bitmap): Bitmap {
        val dimmed = Bitmap.createBitmap(screenWidth, screenHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(dimmed)
        canvas.drawBitmap(cover, 0f, 0f, null)
        canvas.drawRect(0f, 0f, screenWidth.toFloat(), screenHeight.toFloat(), scrimPaint)
        dimmed.prepareToDraw()
        return dimmed
    }

    fun setPeaks(peaks: Bitmap, glass: Bitmap) {
        this.peaks = peaks
        this.glass = glass
        clock = null
    }

    fun bakeClock(time: String, date: String, position: SkyPosition, day: Boolean): BakedClock? {
        val glass = glass ?: return null
        val timeWidth = timePaint.measureText(time)
        val tileWidth = timeWidth + 2 * tilePadX
        val tileHeight = capHeight + 2 * tilePadY
        val width = ceil(max(tileWidth, datePaint.measureText(date))).toInt() + 2 * pad
        val height = ceil(tileHeight + dateGap + datePaint.textSize).toInt() + 2 * pad
        val baseline = screenHeight * (LOW_BASELINE + (HIGH_BASELINE - LOW_BASELINE) * position.height)
        val left = (margin + (screenWidth - 2 * margin - width) * position.across).roundToInt()
        val top = (baseline - capHeight - tilePadY - pad).roundToInt()
        val tileLeft = (width - tileWidth) / 2f
        val tileTop = pad.toFloat()
        val tileRight = tileLeft + tileWidth
        val tileBottom = tileTop + tileHeight

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRoundRect(tileLeft - spread, tileTop - spread, tileRight + spread, tileBottom + spread, radius + spread, radius + spread, shadowPaint)
        val tilePixelWidth = ceil(tileWidth).toInt()
        val tilePixelHeight = ceil(tileHeight).toInt()
        glassPaint.shader = GlassLens(tilePixelWidth, tilePixelHeight, radius, d).Refraction(glass)
            .at(left + tileLeft, top + tileTop, screenWidth, screenHeight)
        canvas.save()
        canvas.translate(tileLeft, tileTop)
        canvas.drawRoundRect(0f, 0f, tileWidth, tileHeight, radius, radius, glassPaint)
        canvas.restore()
        val tint = glassTint(glass, left + tileLeft, top + tileTop, tilePixelWidth, tilePixelHeight, screenWidth, screenHeight, day)
        tintPaint.color = glassTintColor(tint, day)
        canvas.drawRoundRect(tileLeft, tileTop, tileRight, tileBottom, radius, radius, tintPaint)
        RimLight(tilePixelWidth, tilePixelHeight, radius, d).draw(canvas, tileLeft, tileTop)
        timePaint.color = if (day) FOCUSED_GLYPH_COLOR else Color.WHITE
        canvas.drawText(time, tileLeft + tilePadX, tileTop + tilePadY + capHeight, timePaint)
        canvas.drawText(date, width / 2f, tileBottom + dateGap + datePaint.textSize * 0.8f, datePaint)
        bitmap.prepareToDraw()
        return BakedClock(bitmap, left, top)
    }

    fun setClock(clock: BakedClock?) {
        this.clock = clock
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        peaks?.let { canvas.drawBitmap(it, 0f, 0f, bitmapPaint) }
        clock?.let { canvas.drawBitmap(it.bitmap, it.left.toFloat(), it.top.toFloat(), bitmapPaint) }
    }
}
