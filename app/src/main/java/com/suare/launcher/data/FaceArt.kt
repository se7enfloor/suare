package com.suare.launcher.data

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.sqrt

/**
 * Suare'nin kendi ikonu, iki saydamlık katmanı olarak: mürekkep ve tek renkli parça. Renkler çizilirken verilir,
 * böylece aynı ikon açık panelde de koyu panelde de basılı durur.
 */
class FaceArt(val ink: Bitmap, val hue: Bitmap, val accent: Int, /** simgenin sol ve sağ ucu, 320 birimlik tuvalde */ val left: Float, val right: Float,
    /** Hazır görsel (paketten, afişten ya da kullanıcıdan); varsa katmanların yerine bu çizilir */ val picture: Bitmap? = null) {
    /** Seçicideki küçük hâli: tuvalin ortası, koyu zemine göre renkli. */
    fun preview(): Bitmap {
        val b = Bitmap.createBitmap(204, 126, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val to = RectF(-61f, -36f, 265f, 162f).apply { inset(0f, (height() - width() * 9 / 16) / 2) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (picture != null) c.drawBitmap(picture, null, to, p)
        else {
            p.color = 0xFFF4EFE9.toInt(); c.drawBitmap(ink, null, to, p)
            p.color = accent; c.drawBitmap(hue, null, to, p)
        }
        return b
    }

    companion object {
        const val W = 640
        const val H = 360
        /** Her ikon ~450 KB; seçici bütün takımı gezerken bellek dolmasın diye yalnızca son kullanılanlar durur. */
        private val cache = android.util.LruCache<String, FaceArt>(24)

        @Synchronized fun of(pkg: String): FaceArt? = cache[pkg] ?: Faces.of(pkg)?.let(::bake)?.also { cache.put(pkg, it) }

        private val none by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8) }

        /** Hazır görseli takımın tuvaline oturtur: uzun logo ince, kare simge yüksek durur ama göze aynı ağırlıkta gelir. */
        fun picture(src: Bitmap): FaceArt {
            val clear = listOf(0 to 0, src.width - 1 to 0, 0 to src.height - 1, src.width - 1 to src.height - 1).any { (x, y) -> src.getPixel(x, y) ushr 24 < 200 }
            val sw = src.width.toFloat(); val sh = src.height.toFloat()
            val s = minOf(sqrt((if (clear) 8200f else 11200f) / (sw * sh)), 150f / sw, 96f / sh)
            val box = RectF(160 - sw * s / 2, 90 - sh * s / 2, 160 + sw * s / 2, 90 + sh * s / 2)
            val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            p.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate(box.left, box.top) })
            }
            val r = if (clear) 0f else 9f
            Canvas(b).apply { scale(W / 320f, H / 180f); drawRoundRect(box, r, r, p) }
            b.setHasMipMap(true)
            return FaceArt(none, none, Apps.dominant(src).toArgb(), box.left, box.right, b)
        }

        private fun bake(face: Face): FaceArt {
            val ink = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val hue = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val onInk = Canvas(ink); val onHue = Canvas(hue)
            val solid = Paint(Paint.ANTI_ALIAS_FLAG)
            val erase = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
            listOf(onInk, onHue).forEach { it.scale(W / 320f, H / 180f) }
            var left = 320f; var right = 0f
            val reach = android.graphics.RectF()
            for (p in face.parts) {
                val path: Path = PathParser().parsePathString(p.path).toPath().asAndroidPath()
                fun Paint.shape() = apply {
                    style = if (p.stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
                    strokeWidth = p.stroke
                    strokeJoin = Paint.Join.ROUND
                }
                // Üstteki parça alttakini siler: iki katman hiçbir yerde üst üste binmez, panel renkli parça ikisini de deler.
                val color = p.color
                if (color == Faces.INK || color == face.accent) {
                    path.computeBounds(reach, true)
                    left = minOf(left, reach.left - p.stroke / 2); right = maxOf(right, reach.right + p.stroke / 2)
                }
                (if (color == Faces.INK) onInk.drawPath(path, solid.shape()) else onInk.drawPath(path, erase.shape()))
                (if (color == face.accent) onHue.drawPath(path, solid.shape()) else onHue.drawPath(path, erase.shape()))
            }
            return FaceArt(ink.extractAlpha(), hue.extractAlpha(), face.accent.toInt(), left, right)
        }
    }
}
