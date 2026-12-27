package com.suare.launcher.ui

import com.suare.launcher.data.say
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import coil3.size.Size
import coil3.transform.Transformation
import com.suare.launcher.data.BLUR
import com.suare.launcher.data.HAZE
import com.suare.launcher.data.TONE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.exp
import kotlin.math.sin

/** x, y (0..1), yayılım ve renk */
private class Blob(val x: Float, val y: Float, val r: Float, val c: Int)
class Palette(val id: String, val tr: String, val en: String, internal val base: Int, internal vararg val blobs: Any)

private fun b(x: Double, y: Double, r: Double, c: Long) = Blob(x.toFloat(), y.toFloat(), r.toFloat(), c.toInt())

val Palettes = listOf(
    Palette("erguvan", "Erguvan", "Judas tree", 0xFF1B0D22.toInt(), b(.78, .12, .42, 0xFFB8447F), b(.98, .62, .38, 0xFFE58A74), b(.22, .30, .42, 0xFF3E1B55), b(.45, 1.0, .40, 0xFF45163F)),
    Palette("bogaz", "Boğaz", "Bosphorus", 0xFF04161C.toInt(), b(.72, .10, .40, 0xFF1F8A8C), b(1.0, .55, .40, 0xFF6FB7A2), b(.18, .25, .45, 0xFF0B3C4E), b(.50, 1.0, .42, 0xFF0A2C3E)),
    Palette("kapadokya", "Kapadokya", "Cappadocia", 0xFF1C0F12.toInt(), b(.80, .10, .42, 0xFFD9794A), b(.98, .70, .36, 0xFFA8434A), b(.25, .20, .45, 0xFF5B3151), b(.40, 1.0, .42, 0xFF3A1B27)),
    Palette("zeytin", "Zeytin", "Olive", 0xFF0D130C.toInt(), b(.76, .10, .42, 0xFF7E9150), b(1.0, .60, .36, 0xFFC2A862), b(.20, .28, .44, 0xFF26402F), b(.50, 1.0, .40, 0xFF17281E)),
    Palette("gece", "Gece mavisi", "Midnight blue", 0xFF070A1A.toInt(), b(.76, .08, .42, 0xFF3B4FA8), b(1.0, .62, .38, 0xFF6F55B0), b(.20, .28, .44, 0xFF16245A), b(.50, 1.0, .40, 0xFF0D1638)),
    Palette("grafit", "Grafit", "Graphite", 0xFF101114.toInt(), b(.78, .10, .44, 0xFF50535C), b(1.0, .60, .36, 0xFF3A3D45), b(.20, .28, .44, 0xFF23252B)),
)
private val Dawn = Palette("", "", "", 0xFF171126.toInt(), b(.80, .14, .42, 0xFFE59A83), b(1.0, .66, .36, 0xFFC97A9A), b(.22, .24, .46, 0xFF3C4679), b(.50, 1.0, .40, 0xFF2A1F45))
private val Day = Palette("", "", "", 0xFF0A1B2B.toInt(), b(.76, .08, .44, 0xFF4B9CC4), b(1.0, .62, .36, 0xFF86B9A6), b(.20, .26, .46, 0xFF1D4F78), b(.50, 1.0, .40, 0xFF113350))

/** Ayarlarda sunulan arka plan seçenekleri: kimlik ve ad */
val BackdropChoices get() = listOf(TONE to say("İçeriğin rengi", "Color of the title"), HAZE to say("Buğulu afiş", "Misty poster"), BLUR to say("Bulanık afiş", "Blurred poster"), "akis" to say("Günün akışı", "Time of day")) + Palettes.map { it.id to say(it.tr, it.en) } + listOf("siyah" to say("Saf siyah", "Pure black"), "foto" to say("Fotoğrafım", "My photo"))

private fun paletteFor(id: String, hour: Int): Palette = Palettes.firstOrNull { it.id == id } ?: when (hour) {
    in 5..8 -> Dawn
    in 9..16 -> Day
    in 17..20 -> Palettes[2]
    else -> Palettes[4]
}

/**
 * Renk alanını bir kez küçük bir bitmap'e pişirir. Ekranda tek bir doku çizildiği için zayıf GPU'da
 * bile bedelsizdir; gürültü eklenmesi koyu geçişlerde bantlaşmayı önler.
 */
private fun paint(p: Palette, w: Int = 384, h: Int = 216): Bitmap {
    val blobs = p.blobs.map { it as Blob }
    val px = IntArray(w * h)
    var seed = 0x2545F491
    for (y in 0 until h) for (x in 0 until w) {
        val u0 = x / w.toFloat()
        val v0 = y / h.toFloat()
        val u = u0 + .045f * sin(v0 * 5.1f + u0 * 2.3f)
        val v = v0 + .070f * sin(u0 * 4.3f + 1.1f)
        var r = (p.base shr 16 and 255) * .35f; var g = (p.base shr 8 and 255) * .35f; var bl = (p.base and 255) * .35f
        var sum = .35f
        for (b in blobs) {
            val dx = u - b.x; val dy = (v - b.y) * .75f
            val k = exp(-(dx * dx + dy * dy) / (b.r * b.r * .5f))
            r += k * (b.c shr 16 and 255); g += k * (b.c shr 8 and 255); bl += k * (b.c and 255); sum += k
        }
        seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5)
        val n = (seed and 255) / 255f * 2.2f - 1.1f
        fun ch(c: Float) = (c / sum + n).toInt().coerceIn(0, 255)
        px[y * w + x] = (255 shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(bl)
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}

/** API 31 altı için bulanıklaştırma: küçült, üç kez kutu süzgecinden geçir, GPU büyütsün. */
object SoftBlur : Blur(120, 68, 5)
/** Afişin ne olduğu seçilir ama ayrıntısı göz yormaz. */
object LightBlur : Blur(320, 180, 3)

open class Blur(private val w: Int, private val h: Int, private val r: Int) : Transformation() {
    override val cacheKey = "soft-blur-$w-$r"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        // Dikey afişin üst yarısından 16:9 kırp; yüzler genelde orada.
        val cropH = (input.width * 9 / 16).coerceAtMost(input.height)
        val crop = Bitmap.createBitmap(input, 0, (input.height - cropH) / 4, input.width, cropH)
        val s = Bitmap.createScaledBitmap(crop, w, h, true)
        val px = IntArray(w * h).also { s.getPixels(it, 0, w, 0, 0, w, h) }
        repeat(3) { box(px, w, h, 1, w, r); box(px, h, w, w, 1, r) }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun box(px: IntArray, len: Int, lines: Int, step: Int, lineStep: Int, r: Int) {
        val tmp = IntArray(len)
        for (l in 0 until lines) {
            val o = l * lineStep
            for (i in 0 until len) {
                var a = 0; var b = 0; var c = 0
                for (k in -r..r) {
                    val p = px[o + (i + k).coerceIn(0, len - 1) * step]
                    a += p shr 16 and 255; b += p shr 8 and 255; c += p and 255
                }
                val n = 2 * r + 1
                tmp[i] = (255 shl 24) or (a / n shl 16) or (b / n shl 8) or (c / n)
            }
            for (i in 0 until len) px[o + i * step] = tmp[i]
        }
    }
}

@Composable
private fun rememberHour(): Int {
    var hour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) } }
    return hour
}

@Composable
fun BaseBackdrop(modifier: Modifier = Modifier) {
    val config = LocalConfig.current
    val hour = rememberHour()
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    val palette = paletteFor(config.backdrop, hour)

    LaunchedEffect(config.backdrop, palette, config.photo) {
        image = withContext(Dispatchers.Default) {
            when {
                config.backdrop == "siyah" -> null
                config.backdrop == "foto" && config.photo != null -> BitmapFactory.decodeFile(config.photo) ?: paint(palette)
                else -> paint(palette)
            }?.asImageBitmap()
        }
    }

    Crossfade(image, modifier.fillMaxSize().background(if (config.backdrop == "siyah") Color.Black else Color(0xFF07080B)),
        if (config.performance) snap() else tween(700), label = "base") { img ->
        if (img != null) Image(
            img, null,
            Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }
}
