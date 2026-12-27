package com.suare.launcher.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Kart açılırken geçtiği için Nuvio Alpha'daki 550 ms'den biraz uzun. */
const val GLASS_SWEEP_MS = 850
val GlassSweepEasing = CubicBezierEasing(.42f, 0f, .58f, 1f)

/**
 * Nuvio Alpha'daki "Cam Parıltısı" (GlassFocusLight.kt): yumuşak geniş bir ışık bandı ve arkasındaki ince parlak çizgi
 * kartı soldan sağa geçer, kenar hafifçe aydınlanır, sol üstte küçük bir pırıltı kalır. Ölçüler oradakiyle aynıdır.
 */
class Glass {
    private val matrix = Matrix()
    private val box = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val veil = LinearGradient(0f, 0f, 0f, 1f, 0x18FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
    private val rim = LinearGradient(0f, 0f, 0f, 1f, 0xFFFFFFFF.toInt(), 0x59FFFFFF, Shader.TileMode.CLAMP)
    private val glint = RadialGradient(0f, 0f, 1f, intArrayOf(-1, 0xB2FFFFFF.toInt(), 0x40FFFFFF, 0x0AFFFFFF, 0x00FFFFFF), floatArrayOf(0f, .25f, .5f, .75f, 1f), Shader.TileMode.CLAMP)

    private fun wash(c: Canvas, b: RectF, r: Float, s: Shader, a: Float) {
        s.setLocalMatrix(matrix)
        paint.shader = s
        paint.alpha = (a * 255).toInt().coerceIn(0, 255)
        if (paint.alpha > 0) c.drawRoundRect(b, r, r, paint)
    }

    /** @param progress ışığın yolu, 0..1 */
    fun draw(c: Canvas, b: RectF, r: Float, u: Float, progress: Float, strength: Float) {
        if (strength < .01f) return
        val w = b.width(); val h = b.height()
        val q = progress.coerceIn(0f, 1f)
        val light = (40f * q + 56f * sin(PI.toFloat() * q)) / 255f * strength
        val at = -.2f + q

        matrix.setScale(1f, h); matrix.postTranslate(0f, b.top)
        wash(c, b, r, veil, strength)

        matrix.setScale(BAND_SPAN * w / BAND_W, h / BAND_H)
        matrix.postTranslate(b.left + (SLANT_SPAN * at + BAND_FROM) * w, b.top)
        wash(c, b, r, band, light)

        val t = 1.5f * u
        box.set(b); box.inset(t / 2, t / 2)
        matrix.setScale(1f, h); matrix.postTranslate(0f, b.top)
        rim.setLocalMatrix(matrix)
        line.shader = rim
        line.strokeWidth = t
        line.alpha = (light * .8f * 255).toInt().coerceIn(0, 255)
        c.drawRoundRect(box, r - t / 2, r - t / 2, line)

        val reach = .24f * w
        matrix.setScale(reach, reach * 9 / 22)
        matrix.postRotate(24.2f)
        matrix.postTranslate(b.left + (.12f + .05f * at) * w, b.top + .09f * h)
        // Pırıltı yalnızca sol üst köşede; bütün kartı boyamaya gerek yok.
        c.save()
        c.clipRect(b.left, b.top, b.left + w * .45f, b.top + h * .45f)
        wash(c, b, r, glint, .9f * light * (.35f + .65f * (1f - smooth(.3f, abs(at - .12f)))))
        c.restore()
    }

    private companion object {
        const val SLANT_SPAN = 1.45f
        const val SLANT = .45f
        const val BAND_FROM = -.84f
        const val BAND_SPAN = 1.23f
        const val BAND_W = 256
        const val BAND_H = 96

        fun smooth(edge: Float, value: Float): Float {
            val t = (value / edge).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        /** Bir kez çizilir: beyaz ışık ve ince çizginin iki yanındaki hafif gölge tek resimde. */
        val band by lazy {
            val px = IntArray(BAND_W * BAND_H)
            for (row in 0 until BAND_H) {
                val y = (row + .5f) / BAND_H
                for (col in 1 until BAND_W - 1) { // kenar sütunları saydam kalır, doku dışına taşan yer boyanmaz
                    val d = (BAND_FROM + (col + .5f) / BAND_W * BAND_SPAN + SLANT * (1f - y)) / SLANT_SPAN
                    val wide = 1f - smooth(.26f, abs(d))
                    val away = abs(d + .17f)
                    val light = ((.6f * wide * wide + 1f - smooth(.035f, away)) * (1f - .3f * y)).coerceIn(0f, 1f)
                    val a = light + .9f * smooth(.035f, away) * (1f - smooth(.098f, away)) * (1f - light)
                    val g = if (a > 0f) (light / a * 255f).roundToInt() else 255
                    px[row * BAND_W + col] = ((a * 255f).roundToInt() shl 24) or (g shl 16) or (g shl 8) or g
                }
            }
            BitmapShader(Bitmap.createBitmap(px, BAND_W, BAND_H, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
    }
}
