package com.suare.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb

/** Bir görselin renginden türetilen üçlü: oda, yüzey ve vurgu hep aynı ailedendir. */
data class Tone(val room: Color, val surface: Color, val accent: Color) {
    companion object {
        val Neutral = of(Color(0xFFB59A86))

        fun of(c: Color): Tone {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
            fun tone(s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], s, v)))
            val s = hsv[1]
            return Tone(tone((s * .72f).coerceAtMost(.62f), .125f), tone((s * .6f).coerceAtMost(.48f), .235f), tone((s * .85f).coerceIn(.08f, .66f), .98f))
        }

        fun lerp(a: Tone, b: Tone, t: Float) = Tone(lerp(a.room, b.room, t), lerp(a.surface, b.surface, t), lerp(a.accent, b.accent, t))
    }
}

/** Tonlar arasında yumuşak geçiş; değer çizim anında okunur. */
class ToneState {
    var target by mutableStateOf(Tone.Neutral)
        private set
    private var from by mutableStateOf(Tone.Neutral)
    private val t = Animatable(1f)
    val current: Tone get() = if (t.value >= 1f) target else Tone.lerp(from, target, t.value)

    suspend fun go(next: Tone, instant: Boolean) {
        if (next == target) { t.animateTo(1f, tween(400)); return }
        val now = current
        t.snapTo(0f)
        from = now
        target = next
        if (instant) t.snapTo(1f) else t.animateTo(1f, tween(650))
    }
}

val LocalTone = compositionLocalOf { Tone.Neutral }
