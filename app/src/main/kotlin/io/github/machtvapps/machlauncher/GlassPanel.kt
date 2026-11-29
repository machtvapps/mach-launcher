/*
 * FLauncher
 * Copyright (C) 2021  Étienne Fesser
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.machtvapps.machlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.widget.FrameLayout
import kotlin.math.roundToInt

class GlassPanel(
    context: Context,
    private val d: Float,
    private val screenWidth: Int,
    private val screenHeight: Int,
    private val bends: Boolean,
) : FrameLayout(context) {
    private val radius = 24 * d
    private val spread = (2 * d).roundToInt()
    val switcher = FadeSwitcher<Bitmap>(600f) { invalidate() }
    private var shadow: BakedShadow? = null
    private var rim: RimLight? = null
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tints = HashMap<Bitmap, Int>()
    var day = false
        set(value) {
            if (field == value) return
            field = value
            tints.clear()
            invalidate()
        }
    private val location = IntArray(2)
    private var lens: GlassLens? = null
    private val refractions = HashMap<Bitmap, GlassLens.Refraction>()
    private val flats = HashMap<Bitmap, BitmapShader>()
    private val flatMatrix = Matrix()
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        shadow = BakedShadow(w + 2 * spread, h + 2 * spread, radius + spread, 20f, d)
        rim = if (w > 0 && h > 0) RimLight(w, h, radius, d) else null
        lens = if (bends && w > 0 && h > 0) GlassLens(w, h, radius, d) else null
        refractions.clear()
        tints.clear()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        shadow?.draw(canvas, -spread.toFloat(), -spread.toFloat(), 0x4D000000)
        getLocationInWindow(location)
        val shown = switcher.entries.map { it.item }.toSet()
        refractions.keys.retainAll(shown)
        flats.keys.retainAll(shown)
        tints.keys.retainAll(shown)
        val left = location[0].toFloat()
        val top = location[1].toFloat()
        for (entry in switcher.entries) {
            glassPaint.shader = glassShader(entry.item, left, top)
            glassPaint.alpha = (entry.opacity * 255).toInt()
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, glassPaint)
            val tint = tints.getOrPut(entry.item) { glassTint(entry.item, left, top, width, height, screenWidth, screenHeight, day) }
            tintPaint.color = glassTintColor((tint * entry.opacity).toInt(), day)
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, tintPaint)
        }
        rim?.draw(canvas, 0f, 0f)
    }

    private fun glassShader(texture: Bitmap, left: Float, top: Float): Shader {
        val lens = lens
        if (lens != null) return refractions.getOrPut(texture) { lens.Refraction(texture) }.at(left, top, screenWidth, screenHeight)
        flatMatrix.setScale(screenWidth.toFloat() / texture.width, screenHeight.toFloat() / texture.height)
        flatMatrix.postTranslate(-left, -top)
        return flats.getOrPut(texture) { BitmapShader(texture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }.apply { setLocalMatrix(flatMatrix) }
    }
}
