package com.suare.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize

/** Odaktaki afişin buğulu zemini. Yenisi eskisinin üstüne belirir; durunca ekranda tek opak doku kalır. */
class Haze {
    private class Layer(val image: ImageBitmap?) { val alpha = Animatable(0f) }
    private val layers = mutableStateListOf<Layer>()

    /** @param image null ise oda rengine dönülür. */
    suspend fun show(image: ImageBitmap?, instant: Boolean) {
        if (layers.isEmpty() && image == null || layers.isNotEmpty() && layers.last().image === image) return
        val l = Layer(image)
        layers += l
        if (instant) l.alpha.snapTo(1f) else l.alpha.animateTo(1f, tween(600))
        val i = layers.indexOf(l)
        if (i > 0) layers.removeRange(0, i)
    }

    fun clear() = layers.clear()

    fun DrawScope.draw(room: Color) {
        if (layers.firstOrNull()?.let { it.image != null && it.alpha.value >= 1f } != true) drawRect(room)
        val all = IntSize(size.width.toInt(), size.height.toInt())
        for (l in layers) if (l.image == null) drawRect(room, alpha = l.alpha.value)
        else drawImage(l.image, dstSize = all, alpha = l.alpha.value, filterQuality = FilterQuality.Low)
    }
}
