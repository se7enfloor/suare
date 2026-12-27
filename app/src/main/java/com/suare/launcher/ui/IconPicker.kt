package com.suare.launcher.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.suare.launcher.data.AppItem
import com.suare.launcher.data.Apps
import com.suare.launcher.data.FaceArt
import com.suare.launcher.data.Faces
import com.suare.launcher.data.IconPack
import com.suare.launcher.data.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/** Küçük resimler iki iş parçacığında çizilir; hızlı kaydırınca kumanda takılmasın. */
@OptIn(ExperimentalCoroutinesApi::class)
private val studio = Dispatchers.IO.limitedParallelism(2)

private class Offers(val own: List<String>, val packs: List<IconPack.Info>)

/** Tek uygulamanın ikonu: önce ona uyanlar, sonra Suare'nin takımı, sonra kurulu ikon paketlerinin tamamı. */
@Composable
fun IconPicker(state: HomeState, o: Overlay.IconPicker) {
    val context = LocalContext.current
    val app = o.app
    var pack by remember { mutableStateOf<IconPack.Info?>(null) }
    var from by remember { mutableStateOf<String?>(null) }
    val thumbs = remember { LruCache<String, Bitmap>(140) }
    val current = Apps.pick(LocalConfig.current, app.pkg)
    val offers by produceState<Offers?>(null) {
        value = withContext(studio) {
            val packs = IconPack.installed(context)
            Offers(buildList {
                add("std")
                if (FaceArt.of(app.pkg) != null) add("face:${app.pkg}")
                if (app.pkg in com.suare.launcher.data.Settings.value.banners) add("own")
                for (p in packs) IconPack.matches(context, p.pkg, app).take(3).forEach { add("pack:${p.pkg}/$it") }
            }, packs)
        }
    }
    fun choose(pick: String) { state.close(); Apps.choose(app.pkg, pick) }
    BackHandler { if (pack != null) { from = pack?.pkg; pack = null } else state.close() }

    Side {
        val found = offers ?: return@Side
        key(pack) {
            val first = remember { FocusRequester() }
            val p = pack
            var caption by remember { mutableStateOf("") }
            val names by produceState<List<String>?>(null, p) { if (p != null) value = withContext(studio) { IconPack.all(context, p.pkg) } }
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                T(p?.label ?: say("İkonu Değiştir", "Change Icon"), Type.title, Modifier.padding(start = 12.dp, top = 28.dp))
                T(if (p == null) app.label else if (names?.isEmpty() == true) say("Bu pakette okunabilen ikon yok", "No readable icons in this pack") else caption.ifEmpty { " " }, Type.label, Modifier.padding(start = 12.dp, top = 2.dp, bottom = 8.dp), Ink.dim)
                if (p == null || names != null) {
                    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
                    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (p != null) items(names.orEmpty(), { it }) { n ->
                            val pick = "pack:${p.pkg}/$n"
                            Swatch(app, pick, pick == current, thumbs, first.takeIf { n == names?.first() }, { caption = pretty(n) }) { choose(pick) }
                        } else {
                            items(found.own, { it }) { pick ->
                                Swatch(app, pick, pick == current, thumbs, first.takeIf { from == null && pick == "std" }) { choose(pick) }
                            }
                            wide("phone") { Nav(say("Telefondan Görsel Ekle", "Add Image from Phone"), icon = Icons.DeviceMobile) { state.overlay = Overlay.Phone } }
                            if (current != "auto") wide("auto") { Nav(say("Varsayılana Dön", "Back to Default"), icon = Icons.X) { choose("auto") } }
                            if (found.packs.isNotEmpty()) wide("packs") { Heading(say("İkon Paketleri", "Icon Packs")) }
                            for (i in found.packs) wide(i.pkg) { Nav(i.label, icon = Icons.Package, at = first.takeIf { from == i.pkg }) { pack = i } }
                            wide("ours") { Heading(say("Suare İkonları", "Suare Icons")) }
                            items(Faces.ALL.filter { Faces.of(it) !== Faces.of(app.pkg) }.map { "face:$it" }, { it }) { pick ->
                                Swatch(app, pick, pick == current, thumbs, null) { choose(pick) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key, { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Heading(text: String) = T(text, Type.label, Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp), Ink.dim)

/** "amazon_prime_video" → "Amazon Prime Video" */
private fun pretty(name: String) = name.split('_').filter { it.isNotEmpty() }.joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(java.util.Locale.ROOT) } }

@Composable
private fun Swatch(app: AppItem, pick: String, on: Boolean, thumbs: LruCache<String, Bitmap>, at: FocusRequester?, onFocus: () -> Unit = {}, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val image by produceState(thumbs[pick], pick) {
        if (value == null) value = withContext(studio) { runCatching { Apps.sketch(app, pick)?.preview() }.getOrNull() }?.also { thumbs.put(pick, it) }
    }
    val shape = RoundedCornerShape(LocalConfig.current.corner.dp)
    Box(
        (if (at != null) Modifier.focusRequester(at) else Modifier).onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }.pressable(onClick)
            .fillMaxWidth().aspectRatio(1.62f).clip(shape).background(if (focused) Ink.glow else Ink.fill)
            .border(2.dp, if (focused) Ink.text else Color.Transparent, shape),
        Alignment.Center,
    ) {
        image?.let { Image(remember(it) { it.asImageBitmap() }, null, Modifier.fillMaxSize()) }
        if (on) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { Glyph(Icons.Check, 13.dp, LocalAccent.current) }
    }
}
