package com.suare.launcher.ui

import com.suare.launcher.data.say
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.suare.launcher.data.Apps
import com.suare.launcher.data.Settings
import com.suare.launcher.data.Shelf
import com.suare.launcher.remote.PhoneServer
import com.suare.launcher.system.Sys
import kotlinx.coroutines.launch

@Composable
private fun Sheet(content: @Composable ColumnScope.() -> Unit) = Side {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 28.dp), Arrangement.spacedBy(4.dp), content = content)
}

@Composable
private fun focusOnOpen(): FocusRequester {
    val r = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { r.requestFocus() } }
    return r
}

@Composable
fun AppMenu(state: HomeState, o: Overlay.AppMenu) {
    val context = LocalContext.current
    val c = LocalConfig.current
    val app = o.app
    val first = focusOnOpen()
    fun act(f: () -> Unit) { state.close(); f() }
    Sheet {
        T(app.label, Type.title, Modifier.padding(start = 12.dp, bottom = 12.dp), maxLines = 2)
        val installed by Apps.list.collectAsStateWithLifecycle()
        val hero = primaryApp(installed, c)?.pkg == app.pkg
        if (hero) Nav(say("Aç", "Open"), icon = Icons.Play, at = first) { act { state.launch(app) } }
        else Nav(say("Taşı", "Move"), icon = Icons.ArrowsOutCardinal, at = first) { act { state.startMoving(app) } }
        val sources by com.suare.launcher.data.Shelf.sources.collectAsStateWithLifecycle()
        if (!hero && spotlightApps(installed, c, sources).any { it.pkg == app.pkg }) Nav(say("Baş Köşeye Al", "Put in Spotlight"), icon = Icons.PushPin) { act { Settings.update { it.copy(primary = app.pkg) } } }
        if (!hero) Nav(say("İkonu Değiştir", "Change Icon"), icon = Icons.Image) { state.overlay = Overlay.IconPicker(app) }
        Nav(say("Gizle", "Hide"), icon = Icons.EyeSlash) { act { Settings.update { it.copy(hidden = it.hidden + app.pkg) }; state.toast(say("Ayarlar > Uygulamalar'dan geri getirebilirsin", "You can bring it back in Settings > Apps")) } }
        val locked = app.pkg in c.locked
        Nav(if (locked) say("Kilidi Kaldır", "Unlock") else say("PIN ile Kilitle", "Lock with PIN"), icon = if (locked) Icons.LockKeyOpen else Icons.LockKey) {
            val lock = { state.close(); Settings.update { it.copy(locked = if (locked) it.locked - app.pkg else it.locked + app.pkg) } }
            if (c.pin == null) state.overlay = Overlay.Pin(setup = true, onDone = lock) else lock()
        }
        Nav(say("Uygulama Bilgisi", "App Info"), icon = Icons.Info) { act { Sys.appInfo(context, app.pkg) } }
        if (remember { !Apps.isSystem(app.pkg) }) Nav(say("Kaldır", "Uninstall"), icon = Icons.Trash) { act { Sys.uninstall(context, app.pkg) } }
    }
}

@Composable
fun ShelfMenu(state: HomeState, o: Overlay.ShelfMenu) {
    val first = focusOnOpen()
    val app = remember(o) { Apps.list.value.firstOrNull { it.pkg == o.item.pkg } }
    Sheet {
        T(o.item.title, Type.title, Modifier.padding(start = 12.dp, bottom = 8.dp), maxLines = 2)
        Nav(if (o.item.resume) say("Devam Et", "Resume") else say("Aç", "Open"), icon = Icons.Play, at = first) { state.close(); state.launch(o.item) }
        if (o.item.borrowed) Nav(say("Bu Afişi Kullanma", "Don't Use This Poster"), icon = Icons.Image) { state.close(); com.suare.launcher.data.Posters.reject(o.item) }
        Nav(say("Satırdan Kaldır", "Remove from Row"), icon = Icons.X) { state.close(); Shelf.dismiss(o.item) }
        if (app != null) Nav(if (o.item.resume) say("${app.label} Burada Görünmesin", "Hide ${app.label} from This Row") else say("${app.label} Keşfet'te Görünmesin", "Hide ${app.label} from Discover"), icon = Icons.EyeSlash) {
            state.close(); Settings.update { if (o.item.resume) it.copy(shelfMuted = it.shelfMuted + app.pkg) else it.copy(discoverMuted = it.discoverMuted + app.pkg) }
        }
    }
}

@Composable
fun PinPad(state: HomeState, o: Overlay.Pin) {
    var entry by remember { mutableStateOf("") }
    var firstEntry by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val first = focusOnOpen()

    fun fail(text: String) {
        error = text
        scope.launch { for (x in listOf(10f, -10f, 6f, -6f, 0f)) shake.animateTo(x, androidx.compose.animation.core.tween(45)) }
    }
    fun type(d: Int) {
        if (entry.length >= 4) return
        entry += d
        error = null
        if (entry.length < 4) return
        val pin = entry
        entry = ""
        when {
            !o.setup -> if (Settings.checkPin(pin)) o.onDone() else fail(say("Yanlış PIN", "Wrong PIN"))
            firstEntry == null -> firstEntry = pin
            firstEntry == pin -> { Settings.update { it.copy(pin = Settings.hashPin(pin)) }; o.onDone() }
            else -> { firstEntry = null; fail(say("Eşleşmedi, baştan gir", "Didn't match, start again")) }
        }
    }
    Box(Modifier.onPreviewKeyEvent { // kumandasında sayı tuşu olanlar için
        val n = it.nativeKeyEvent.keyCode - android.view.KeyEvent.KEYCODE_0
        if (n in 0..9) { if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) type(n); true } else false
    }) {
        Sheet {
            Spacer(Modifier.weight(1f))
            Column(Modifier.align(Alignment.CenterHorizontally), horizontalAlignment = Alignment.CenterHorizontally) {
                T(if (!o.setup) "PIN" else if (firstEntry == null) say("Yeni PIN", "New PIN") else say("PIN'i Tekrar Gir", "Enter PIN Again"), Type.title)
                Row(Modifier.padding(vertical = 16.dp).offset(x = shake.value.dp), Arrangement.spacedBy(14.dp)) {
                    repeat(4) { i -> Box(Modifier.size(13.dp).clip(CircleShape).background(if (i < entry.length) LocalAccent.current else Color(0x40FFFFFF))) }
                }
                T(error ?: " ", Type.label, Modifier.padding(bottom = 10.dp), Color(0xFFFF9D92))
                for (row in listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-1, 0, -2))) Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                    for (n in row) PinKey(n, if (n == 5) first else null) {
                        when (n) { -1 -> state.close(); -2 -> entry = entry.dropLast(1); else -> type(n) }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun PinKey(n: Int, at: FocusRequester?, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        (if (at != null) Modifier.focusRequester(at) else Modifier).onFocusChanged { focused = it.isFocused }.pressable(onClick)
            .size(64.dp, 46.dp).clip(RoundedCornerShape(14.dp)).background(if (focused) Color(0x47FFFFFF) else Ink.fill), Alignment.Center,
    ) {
        val c = if (focused) Ink.text else Ink.rest
        when (n) { -1 -> Glyph(Icons.X, 17.dp, c); -2 -> Glyph(Icons.Backspace, 19.dp, c); else -> T("$n", Type.title, color = c) }
    }
}

@Composable
fun PhoneScreen(state: HomeState) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(say("Telefon bekleniyor", "Waiting for phone")) }
    val server = remember { PhoneServer(context.applicationContext) { status = it } }
    val url = remember { server.start() }
    DisposableEffect(Unit) { onDispose { server.stop() } }
    val first = focusOnOpen()
    Box(Modifier.fillMaxSize().background(LocalTone.current.room), Alignment.Center) {
        Row(Modifier.width(720.dp).trapFocus(), Arrangement.spacedBy(48.dp), Alignment.CenterVertically) {
            Box(Modifier.size(264.dp).clip(RoundedCornerShape(24.dp)).background(if (url != null) Color.White else Ink.fill).padding(18.dp), Alignment.Center) {
                if (url != null) Image(remember(url) { qr(url) }, say("Bağlantı QR kodu", "Connection QR code"), Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                else Glyph(Icons.WarningCircle, 56.dp, Ink.dim)
            }
            Column(Modifier.weight(1f)) {
                T(say("Telefondan Yönet", "Manage from Phone"), Type.hero, maxLines = 2)
                Spacer(Modifier.height(12.dp))
                if (url != null) {
                    T(say("Aynı Wi-Fi'daki telefonunun kamerasıyla kodu okut. Arka plan, afiş ve yazı tipi yükleyebilir, uygulamaları sıralayabilir, APK gönderebilir, yedek alabilirsin.", "Scan the code with a phone on the same Wi-Fi. You can upload backgrounds, posters and fonts, reorder apps, send APKs and make a backup."), Type.body, color = Ink.soft, maxLines = 6)
                    T(url, Type.label, Modifier.padding(top = 12.dp), Ink.dim, 2)
                    T(status, Type.section, Modifier.padding(top = 18.dp, bottom = 18.dp), LocalAccent.current)
                } else T(say("Kutu yerel ağa bağlı görünmüyor. Wi-Fi veya kabloyu bağlayıp yeniden dene.", "The box doesn't seem to be on a local network. Connect Wi-Fi or a cable and try again."), Type.body, Modifier.padding(bottom = 18.dp), Ink.soft, 4)
                Box(Modifier.width(150.dp)) { Nav(say("Bağlantıyı Kapat", "Disconnect"), at = first) { state.close() } }
            }
        }
    }
}

private fun qr(text: String): androidx.compose.ui.graphics.ImageBitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
    val px = IntArray(m.width * m.height) { if (m[it % m.width, it / m.width]) 0xFF0B090E.toInt() else -1 }
    return android.graphics.Bitmap.createBitmap(px, m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}
