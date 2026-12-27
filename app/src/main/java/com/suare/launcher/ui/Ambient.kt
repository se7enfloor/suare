package com.suare.launcher.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.suare.launcher.data.Shelf
import com.suare.launcher.data.ShelfItem
import com.suare.launcher.data.Weather
import com.suare.launcher.data.say
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private class Slide(val item: ShelfItem, val image: ImageBitmap, val logo: ImageBitmap?)

/**
 * Bekleme ekranı: büyük saat, film ve dizi afişleri. Afiş ancak yüklenince ekrana gelir, yüklenemeyen atlanır;
 * sade zemin yalnızca gösterecek hiç afiş yokken görünür. Logo hep sol altta, saat hep sağ alttadır.
 */
@Composable
fun Ambient() {
    val config = LocalConfig.current
    val context = LocalContext.current
    val now by rememberNow()
    val weather by Weather.now.collectAsStateWithLifecycle()
    val shelf by Shelf.items.collectAsStateWithLifecycle()
    val seed = remember { System.nanoTime() } // her gelişte başka sıra
    val items = remember(shelf) {
        val wide = shelf.filter { it.backdrop != null || it.art != null && it.aspect > 1.4f }.distinctBy { it.title.lowercase() }
        val films = wide.filter { it.film }.ifEmpty { wide }
        // Adı ve rozetleri görselin içine gömülü afişler saatle çakışır; yazısız görsel yeterince varsa yalnızca onlar.
        films.filter { it.backdrop != null }.takeIf { it.size >= 3 }.orEmpty().ifEmpty { films }.shuffled(Random(seed))
    }
    val latest by rememberUpdatedState(items)
    var slide by remember { mutableStateOf<Slide?>(null) }
    var plain by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        suspend fun load(url: String?, w: Int, h: Int) = url?.let {
            withTimeoutOrNull(15_000) { context.imageLoader.execute(ImageRequest.Builder(context).data(it).size(w, h).build()).image?.toBitmap()?.asImageBitmap() }
        }
        var next = 0; var missed = 0
        while (true) {
            val list = latest
            if (missed >= list.size) { plain = slide == null; missed = 0; delay(10_000); continue }
            val item = list[next++ % list.size]
            val image = load(item.backdrop ?: item.art, 1920, 1080)
            if (image == null) { missed++; continue }
            missed = 0
            // Logo yalnızca yazısız görselin üstüne konur; diğer uygulamaların afişinde ad zaten görselin içindedir.
            slide = Slide(item, image, if (item.backdrop != null) load(item.logo, 640, 260) else null)
            plain = false
            delay(25_000)
        }
    }
    val fade = tween<Float>(if (config.performance) 300 else 2200)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (plain) BaseBackdrop()
        Crossfade(slide, animationSpec = fade, label = "slide") { s ->
            if (s != null) Box(Modifier.fillMaxSize()) {
                Image(s.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66000000), Color(0x33000000), Color(0xB3000000)))))
                // Yapımın imzası
                Box(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 58.dp), Alignment.BottomStart) {
                    if (s.logo != null) Image(s.logo, s.item.title, Modifier.size(260.dp, 104.dp), Alignment.BottomStart, ContentScale.Fit)
                    else if (s.item.backdrop != null) T(s.item.title, Type.title, Modifier.widthIn(max = 320.dp), maxLines = 2)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(horizontal = 64.dp, vertical = 52.dp), horizontalAlignment = Alignment.End) {
            Row {
                T(clockText(now, config.clock24), Type.clock, Modifier.alignByBaseline(), Color(0xF2FFFFFF))
                clockMark(now, config.clock24)?.let { T(it, Type.title, Modifier.alignByBaseline().padding(start = 8.dp), Ink.soft) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(format(now, say("d MMMM EEEE", "EEEE, MMMM d")), Type.title, color = Ink.soft)
                weather?.let {
                    Spacer(Modifier.width(18.dp)); Glyph(weatherIcon(it), 24.dp, Ink.soft)
                    T("${it.temp}°", Type.title, Modifier.padding(start = 6.dp), Ink.soft)
                }
            }
        }
    }
}
