package com.suare.launcher.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suare.launcher.R
import com.suare.launcher.data.Config
import com.suare.launcher.data.Settings
import java.io.DataInputStream
import java.io.File

val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private fun family(medium: Int, semibold: Int, bold: Int) =
    FontFamily(Font(medium, FontWeight.Medium), Font(semibold, FontWeight.SemiBold), Font(bold, FontWeight.Bold))

/** Son üçü Suare için çizildi; kaynağı yazi-tipi/uret.py. Sıra ayar dosyasında saklandığı için değişmemeli. */
val Fonts = listOf(
    "Figtree" to Figtree,
    "Funnel" to family(R.font.funnel_medium, R.font.funnel_semibold, R.font.funnel_bold),
    "Perde" to family(R.font.perde_medium, R.font.perde_semibold, R.font.perde_bold),
    "Kemer" to family(R.font.kemer_medium, R.font.kemer_semibold, R.font.kemer_bold),
    "Işık" to family(R.font.isik_medium, R.font.isik_semibold, R.font.isik_bold),
)

/** @param quiet küçük yazıların yüzü: kendi çizdiğimiz tipler başlıkta konuşur, açıklamada sakin olan okunur */
class TypeSet(private val face: FontFamily, private val quiet: FontFamily = face) {
    private fun s(size: Int, w: FontWeight, line: Int, track: Float = 0f, face: FontFamily = this.face) =
        TextStyle(fontFamily = face, fontSize = size.sp, fontWeight = w, lineHeight = line.sp, letterSpacing = track.em)

    val clock = s(116, FontWeight.Medium, 116, -0.045f)
    val hero = s(40, FontWeight.Bold, 44, -0.025f).copy(shadow = Shadow(Color(0x66000000), blurRadius = 12f))
    val heroSmall = s(29, FontWeight.Bold, 34, -0.02f).copy(shadow = Shadow(Color(0x66000000), blurRadius = 12f))
    val time = s(34, FontWeight.Medium, 38, -0.04f)
    val title = s(24, FontWeight.Bold, 29, -0.015f)
    val section = s(17, FontWeight.SemiBold, 22, -0.005f)
    /** Ana ekrandaki satır başlıkları */
    val head = s(15, FontWeight.Medium, 21)
    val body = s(15, FontWeight.Medium, 21, face = quiet)
    val label = s(13, FontWeight.Medium, 17, face = quiet)
}

/** [Config.font] bu değerdeyken kullanıcının kendi dosyası kullanılır. */
const val USER_FONT = 100
private const val HOUSE_FONT = 3

/** Kullanıcının yazı tipi dosyası; okunamıyorsa null döner. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
fun userFamily(file: File): FontFamily? = runCatching {
    val tables = DataInputStream(file.inputStream().buffered()).use { d ->
        if (d.readInt() !in listOf(0x00010000, 0x74727565, 0x4F54544F)) return null // yalnızca TTF ve OTF
        val n = d.readUnsignedShort()
        d.skipBytes(6)
        List(n) { ByteArray(4).also(d::readFully).decodeToString().also { d.skipBytes(12) } }
    }
    if (Build.VERSION.SDK_INT >= 26) { if (android.graphics.Typeface.Builder(file).build() == null) return null }
    else if (android.graphics.Typeface.createFromFile(file) == android.graphics.Typeface.DEFAULT) return null
    // Değişken yazı tipinde gerçek kalınlıklar kullanılır; tek kalınlıklıda kalın yazıyı sistem türetir.
    if ("fvar" in tables && Build.VERSION.SDK_INT >= 26) FontFamily(listOf(FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(file, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    }) else FontFamily(Font(file, FontWeight.Medium))
}.getOrNull()

/** Seçili yazı tipinin ölçüleri; ayar değişince okuyan her yer yenilenir. */
object Type {
    private val sets = Fonts.mapIndexed { i, f -> TypeSet(f.second, if (i >= 2) Figtree else f.second) }
    private var userPath: String? = null
    private var user: TypeSet? = null
    var now by mutableStateOf(sets[HOUSE_FONT])
        private set

    fun use(font: Int, file: String?) {
        if (font == USER_FONT && file != userPath) { userPath = file; user = file?.let { userFamily(File(it)) }?.let(::TypeSet) }
        val next = (if (font == USER_FONT) user else sets.getOrNull(font)) ?: sets[HOUSE_FONT]
        if (next !== now) now = next
    }

    val clock get() = now.clock
    val hero get() = now.hero
    val heroSmall get() = now.heroSmall
    val time get() = now.time
    val title get() = now.title
    val section get() = now.section
    val head get() = now.head
    val body get() = now.body
    val label get() = now.label
}

object Ink {
    val text = Color(0xFFF7F4F2)
    val soft = Color(0xD1F7F4F2)
    val dim = Color(0x99F7F4F2)
    val line = Color(0x1FFFFFFF)
    val fill = Color(0x17FFFFFF)
    /** Odaktaki öğenin üstüne düşen ışık; renkli dolgu yerine */
    val glow = Color(0x2EFFFFFF)
    /** Odakta olmayan satır yazısı */
    val rest = Color(0xADF7F4F2)
    val panel = Color(0xFF131217)
    val onLight = Color(0xFF18141A)
}

/** Ad (Türkçe, İngilizce) ve renk */
val Accents = listOf(
    ("İçerikten" to "From the title") to Color(0xFFF7F4F2), ("Kâğıt" to "Paper") to Color(0xFFF7F4F2), ("Şeftali" to "Peach") to Color(0xFFFFB38A), ("Kehribar" to "Amber") to Color(0xFFFFCB57),
    ("Fıstık" to "Pistachio") to Color(0xFFB5DB7F), ("Turkuaz" to "Turquoise") to Color(0xFF66D9CC), ("Gökyüzü" to "Sky") to Color(0xFF8CC4FF),
    ("Lavanta" to "Lavender") to Color(0xFFC0AEFF), ("Erguvan" to "Orchid") to Color(0xFFFF8FBE),
)

/** Vurgu renginin üstünde okunacak renk. */
fun inkOn(c: Color) = if (c.luminance() > .30f) Ink.onLight else Ink.text

val LocalConfig = staticCompositionLocalOf { Config() }
val LocalAccent = compositionLocalOf { Accents[0].second }

/**
 * Kutular aynı 1080p görüntüyü 160 ile 320 dpi arasında bildirebiliyor. Arayüz her zaman 960 dp
 * genişliğinde çizilir ki her cihazda aynı oranda görünsün.
 */
@Composable
fun SuareTheme(content: @Composable () -> Unit) {
    val config by Settings.state.collectAsStateWithLifecycle()
    Type.use(config.font, config.userFont)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth / 960f, 1f)
        CompositionLocalProvider(
            LocalConfig provides config,
            LocalAccent provides Accents[config.accent.coerceIn(Accents.indices)].second,
            LocalDensity provides density,
            content = content,
        )
    }
}

@Composable
fun T(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Ink.text, maxLines: Int = 1) =
    BasicText(text, modifier, style.copy(color = color), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
fun Glyph(icon: ImageVector, size: Dp = 20.dp, color: Color = Ink.text, modifier: Modifier = Modifier) =
    Image(icon, null, modifier.size(size), colorFilter = ColorFilter.tint(color))
