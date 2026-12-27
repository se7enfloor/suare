package com.suare.launcher.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.hypot

private const val W = 960
private const val H = 540
private const val TILE_W = 212f
private const val TILE_H = TILE_W * 9 / 16
private const val SEAM = 11f
private const val TILT = -12f

/**
 * Baş köşenin zemini: satırdaki yapımların görsellerinden eğik bir duvar. Sağda canlıdır, yazıların durduğu sola ve
 * aşağıya doğru [shade] rengine karışır. Bir kez pişirilir, ekranda tek doku olarak çizilir.
 * @param pictures satırdaki sırayla; en yenisi duvarın en görünür yerine konur.
 */
fun mural(pictures: List<Bitmap>, shade: Color): Bitmap? {
    if (pictures.isEmpty()) return null
    val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val ink = shade.toArgb()
    fun tint(a: Float) = (ink and 0xFFFFFF) or ((a * 255).toInt() shl 24)
    c.drawColor(ink)

    // Merkez duvarın en görünür yeri; kareler oradan dışa doğru sırayla dolar, aynı yapım yan yana gelmez.
    val cx = W * .73f
    val cy = H * .40f
    class Cell(val col: Int, val row: Int) {
        val x = col * (TILE_W + SEAM)
        val y = row * (TILE_H + SEAM) + if (col % 2 != 0) (TILE_H + SEAM) / 2 else 0f
        var use = -1
    }
    val cells = (-3..2).flatMap { col -> (-4..4).map { Cell(col, it) } }.sortedBy { hypot(it.x, it.y * 1.3f) }
    val used = IntArray(pictures.size)
    for (cell in cells) {
        val near = cells.filter { it.use >= 0 && abs(it.x - cell.x) < TILE_W * 1.5f && abs(it.y - cell.y) < TILE_H * 1.8f }.map { it.use }
        cell.use = pictures.indices.minBy { used[it] * 100 + (if (it in near) 1000 else 0) + it }
        used[cell.use]++
    }

    val shaders = pictures.map { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    val m = Matrix()
    c.save()
    c.translate(cx, cy)
    c.rotate(TILT)
    for (cell in cells) {
        val b = pictures[cell.use]
        val box = RectF(cell.x - TILE_W / 2, cell.y - TILE_H / 2, cell.x + TILE_W / 2, cell.y + TILE_H / 2)
        val s = maxOf(TILE_W / b.width, TILE_H / b.height)
        m.setScale(s, s)
        m.postTranslate(box.centerX() - b.width * s / 2, box.centerY() - b.height * s / 2)
        shaders[cell.use].setLocalMatrix(m)
        p.shader = shaders[cell.use]
        c.drawRoundRect(box, 7f, 7f, p)
    }
    c.restore()

    val full = Paint(Paint.DITHER_FLAG)
    full.shader = LinearGradient(W * .18f, 0f, W * .80f, 0f, intArrayOf(tint(1f), tint(.93f), tint(.58f), tint(.2f), tint(.06f)), floatArrayOf(0f, .22f, .52f, .8f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), full)
    full.shader = LinearGradient(0f, H * .42f, 0f, H.toFloat(), intArrayOf(tint(0f), tint(.45f), tint(.94f)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), full)
    return if (Build.VERSION.SDK_INT >= 26) out.copy(Bitmap.Config.HARDWARE, false) ?: out else out
}
