package com.suare.launcher.ui

import com.suare.launcher.data.say
import com.suare.launcher.data.LANGUAGES
import com.suare.launcher.data.Lang
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suare.launcher.BuildConfig
import com.suare.launcher.data.Apps
import com.suare.launcher.data.Config
import com.suare.launcher.data.MediaWatcher
import com.suare.launcher.data.Settings
import com.suare.launcher.data.Shelf
import com.suare.launcher.data.SortMode
import com.suare.launcher.data.Weather
import com.suare.launcher.system.HomeKeyService
import com.suare.launcher.system.Sys
import androidx.compose.runtime.produceState
import com.suare.launcher.data.IconPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

enum class Page(private val tr: String, private val en: String) {
    ROOT("Ayarlar", "Settings"), LOOK("Görünüm", "Appearance"), SHELF("İçerikler", "Content"), APPS("Uygulamalar", "Apps"), HIDDEN("Görünen Uygulamalar", "Visible Apps"),
    CLOCK("Saat ve Hava", "Clock and Weather"), AMBIENT("Ambiyans", "Ambient"), LOCK("Kilit", "Lock"), SYSTEM("Sistem", "System"), HOME("Ana Ekran Yap", "Set as Home Screen"), ABOUT("Hakkında", "About");

    val title get() = say(tr, en)
    /** Geri tuşunun götürdüğü sayfa */
    val parent get() = when (this) { HIDDEN -> APPS; HOME, ABOUT -> SYSTEM; else -> ROOT }
}

@Composable
fun Modifier.trapFocus() = focusProperties { onExit = { cancelFocusChange() } }.focusGroup()

@Composable
fun Panel(state: HomeState, initial: Page, onAskPermission: () -> Unit, back: (handler: () -> Unit) -> Unit) {
    var page by remember { mutableStateOf(initial) }
    var from by remember { mutableStateOf<Page?>(null) }
    back {
        if (page == Page.ROOT || page == initial) state.close()
        else { from = page; page = page.parent }
    }
    Side {
            key(page) {
                val first = remember { FocusRequester() }
                LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp), Arrangement.spacedBy(4.dp)) {
                    T(page.title, Type.title, Modifier.padding(start = 12.dp, bottom = 12.dp))
                    val open = { p: Page -> from = null; page = p }
                    when (page) {
                        Page.ROOT -> Root(state, first, from, open)
                        Page.LOOK -> Look(state, first)
                        Page.SHELF -> ShelfPage(state, first, onAskPermission)
                        Page.APPS -> AppsPage(state, first, from, open)
                        Page.HIDDEN -> HiddenPage(first)
                        Page.CLOCK -> ClockPage(first)
                        Page.AMBIENT -> AmbientPage(first)
                        Page.LOCK -> LockPage(state, first)
                        Page.SYSTEM -> SystemPage(first, from, open)
                        Page.HOME -> HomePage(first)
                        Page.ABOUT -> About(first)
                    }
                }
            }
    }
}

/** Sağdaki perde: ana sahne daralıp ona yer açar, üstüne binmez. */
@Composable
fun Side(content: @Composable ColumnScope.() -> Unit) {
    val tone = LocalTone.current
    Box(Modifier.fillMaxSize(), Alignment.CenterEnd) {
        Column(Modifier.width(PANEL_W.dp).fillMaxHeight().background(androidx.compose.ui.graphics.lerp(tone.room, tone.surface, .55f)).trapFocus(), content = content)
    }
}

// ---- Satır türleri ----

@Composable
private fun RowShell(modifier: Modifier, onClick: () -> Unit, content: @Composable RowScope.(focused: Boolean, main: Color, side: Color) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(LocalConfig.current.corner.dp)
    Row(
        modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.pressable(onClick)
            .clip(shape).background(if (focused) Ink.glow else Color.Transparent)
            .heightIn(min = 46.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content(focused, if (focused) Ink.text else Ink.rest, if (focused) Ink.soft else Ink.dim) }
}

private fun Modifier.at(r: FocusRequester?) = if (r == null) this else focusRequester(r)

@Composable
fun Nav(title: String, value: String? = null, icon: ImageVector? = null, at: FocusRequester? = null, onClick: () -> Unit) =
    RowShell(Modifier.at(at), onClick) { _, main, side ->
        if (icon != null) { Glyph(icon, 20.dp, main); Spacer(Modifier.width(12.dp)) }
        T(title, Type.body, Modifier.weight(1f), main, 2)
        if (value != null) T(value, Type.label, Modifier.padding(start = 8.dp), side)
    }

@Composable
private fun Toggle(title: String, on: Boolean, at: FocusRequester? = null, note: String? = null, change: (Boolean) -> Unit) =
    RowShell(Modifier.at(at), { change(!on) }) { _, main, side ->
        Column(Modifier.weight(1f)) {
            T(title, Type.body, color = main, maxLines = 2)
            if (note != null) T(note, Type.label, color = side, maxLines = 3)
        }
        val track = if (on) LocalAccent.current else Color(0x40FFFFFF)
        Box(Modifier.padding(start = 12.dp).size(38.dp, 22.dp).clip(CircleShape).background(track).padding(3.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(16.dp).clip(CircleShape).background(if (!on) Color.White else inkOn(LocalAccent.current)))
        }
    }

/** Sol/sağ ile değer değişir, sonuç arkadaki ana ekranda anında görünür. */
@Composable
private fun <V> Choice(title: String, options: List<V>, value: V, label: (V) -> String, at: FocusRequester? = null, swatch: ((V) -> Color)? = null, icon: ImageVector? = null, change: (V) -> Unit) {
    val i = options.indexOf(value).coerceAtLeast(0)
    fun step(d: Int) = change(options[(i + d + options.size) % options.size])
    RowShell(
        Modifier.at(at).onPreviewKeyEvent {
            if (it.key != Key.DirectionLeft && it.key != Key.DirectionRight) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) step(if (it.key == Key.DirectionLeft) -1 else 1)
            true
        }, { step(1) },
    ) { focused, main, side ->
        if (icon != null) { Glyph(icon, 20.dp, main); Spacer(Modifier.width(12.dp)) }
        T(title, Type.body, Modifier.weight(1f), main)
        if (focused) Glyph(Icons.CaretLeft, 13.dp, main)
        if (swatch != null) Box(Modifier.padding(start = 6.dp).size(14.dp).clip(CircleShape).background(swatch(options[i])).border(1.dp, side, CircleShape))
        T(label(options[i]), Type.label, Modifier.padding(horizontal = 6.dp), if (focused) main else side)
        if (focused) Glyph(Icons.CaretRight, 13.dp, main)
    }
}

@Composable
private fun Note(text: String) = T(text, Type.label, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp), Ink.dim, 14)

@Composable
private fun Group(text: String) = T(text, Type.label, Modifier.padding(start = 12.dp, top = 14.dp, bottom = 2.dp), Ink.dim)

private fun set(f: (Config) -> Config) = Settings.update(f)

// ---- Sayfalar ----

@Composable
private fun ColumnScope.Root(state: HomeState, first: FocusRequester, from: Page?, open: (Page) -> Unit) {
    val context = LocalContext.current
    val config = LocalConfig.current
    val on = { p: Page -> if (from == p) first else null }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween) {
        Quick(Icons.WifiHigh, say("Ağ", "Network"), if (from == null) first else null) { Sys.network(context) }
        Quick(Icons.Bluetooth, "Bluetooth") { Sys.bluetooth(context) }
        Quick(Icons.Monitor, say("Ekran", "Display")) { Sys.display(context) }
        Quick(Icons.MoonStars, say("Ambiyans", "Ambient")) { state.close(); state.ambient = true }
        Quick(Icons.Power, say("Güç", "Power")) {
            if (!HomeKeyService.powerMenu() && !HomeKeyService.sleep()) {
                state.toast(say("Güç menüsü için Suare'nin erişilebilirlik iznini aç", "Turn on Suare's accessibility permission to use the power menu"))
                open(Page.HOME)
            }
        }
    }
    val memory = remember { Sys.memory(context) }
    val free = remember { Sys.freeStorage() }
    Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(say("Bellek ${Sys.gb(memory.first)} / ${Sys.gb(memory.second)}", "Memory ${Sys.gb(memory.first)} / ${Sys.gb(memory.second)}"), Type.label, color = Ink.dim)
        Spacer(Modifier.width(18.dp))
        T(say("Boş alan ${Sys.gb(free)}", "Free ${Sys.gb(free)}"), Type.label, color = Ink.dim)
    }
    Nav(say("Telefondan Yönet", "Manage from Phone"), icon = Icons.DeviceMobile) { state.overlay = Overlay.Phone }
    Nav(say("Görünüm", "Appearance"), null, Icons.Palette, on(Page.LOOK)) { open(Page.LOOK) }
    Nav(Page.SHELF.title, null, Icons.FilmSlate, on(Page.SHELF)) { open(Page.SHELF) }
    Nav(say("Uygulamalar", "Apps"), layoutName(if (config.dial) 1 else if (config.tube) 2 else 0), Icons.SquaresFour, on(Page.APPS)) { open(Page.APPS) }
    Nav(say("Saat ve Hava", "Clock and Weather"), config.city.ifEmpty { null }, Icons.Clock, on(Page.CLOCK)) { open(Page.CLOCK) }
    Nav(say("Ambiyans", "Ambient"), if (config.ambientMinutes == 0) say("Kapalı", "Off") else say("${config.ambientMinutes} dk", "${config.ambientMinutes} min"), Icons.Image, on(Page.AMBIENT)) { open(Page.AMBIENT) }
    Nav(say("Kilit", "Lock"), if (config.pin == null) say("Kapalı", "Off") else say("Açık", "On"), Icons.LockKey, on(Page.LOCK)) { open(Page.LOCK) }
    Nav(Page.SYSTEM.title, null, Icons.GearSix, on(Page.SYSTEM)) { open(Page.SYSTEM) }
}

@Composable
private fun Quick(icon: ImageVector, label: String, at: FocusRequester? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.width(60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.at(at).onFocusChanged { focused = it.isFocused }.pressable(onClick).size(48.dp)
                .clip(CircleShape).background(if (focused) Color(0x2EFFFFFF) else Color.Transparent), Alignment.Center,
        ) { Glyph(icon, 21.dp, if (focused) Ink.text else Ink.rest) }
        T(label, Type.label, Modifier.padding(top = 6.dp), if (focused) Ink.text else Ink.dim)
    }
}

@Composable
private fun Look(state: HomeState, first: FocusRequester) {
    val c = LocalConfig.current
    val backdrops = BackdropChoices.filter { it.first != "foto" || c.photo != null }
    Choice(say("Arka Plan", "Background"), backdrops, backdrops.firstOrNull { it.first == c.backdrop } ?: backdrops[0], { it.second }, first) { v -> set { it.copy(backdrop = v.first) } }
    Choice(say("Vurgu Rengi", "Accent Color"), Accents.indices.toList(), c.accent, { Accents[it].first.let { (tr, en) -> say(tr, en) } }, swatch = { Accents[it].second }) { v -> set { it.copy(accent = v) } }
    val fonts = Fonts.indices.toList() + if (c.userFont != null) listOf(USER_FONT) else emptyList()
    Choice(say("Yazı Tipi", "Font"), fonts, c.font, { if (it == USER_FONT) c.userFontName.take(18) else Fonts[it].first }) { v -> set { it.copy(font = v) } }
    Note(say("Kendi fotoğrafını ya da yazı tipini eklemek için Telefondan Yönet'i kullan.", "Use Manage from Phone to add your own photo or font."))
    Choice(say("Köşeler", "Corners"), listOf(0, 5, 10, 18), c.corner, { mapOf(0 to say("Keskin", "Sharp"), 5 to say("Hafif", "Slight"), 10 to say("Yumuşak", "Soft"), 18 to say("Yuvarlak", "Round"))[it] ?: "$it" }) { v -> set { it.copy(corner = v) } }
    Choice(say("Afiş Dizilişi", "Poster Layout"), listOf(false, true), c.deck, { if (it) say("Arkada saklı", "Tucked behind") else say("Yan yana", "Side by side") }) { v -> set { it.copy(deck = v) } }
    Toggle(say("Cam Parıltısı", "Glass Shine"), c.glass, note = say("Işık, odaktaki afişin üstünden camdan yansır gibi geçer", "Light sweeps over the focused poster like a reflection on glass")) { v -> set { it.copy(glass = v) } }
}

@Composable
private fun ShelfPage(state: HomeState, first: FocusRequester, onAskPermission: () -> Unit) {
    val c = LocalConfig.current
    val context = LocalContext.current
    val sources by Shelf.sources.collectAsStateWithLifecycle()
    val apps by Apps.list.collectAsStateWithLifecycle()
    val main = primaryApp(apps, c)
    val able = spotlightApps(apps, c, sources).let { l -> if (main == null || main in l) l else listOf(main) + l }
    if (main != null) Choice(say("Baş Köşe", "Spotlight"), able, main, { it.label.take(18) }, first) { v -> set { it.copy(primary = v.pkg) } }
    Note(say("İzlemeye Devam Et'in başında logosuyla duran tek uygulama. Yarım kalanları önce sıralanır; öteki uygulamalarınki arkasından gelir.", "The one app whose logo opens Continue Watching. Its unfinished titles come first, followed by those of your other apps."))
    Toggle(say("Keşfet Satırı", "Discover Row"), c.shelfChannels, if (main == null) first else null, note = say("Uygulamaların kendi önerileri", "Suggestions from your apps")) { v -> set { it.copy(shelfChannels = v) } }
    val tracking = say("Yapımlarını paylaşmayan uygulamalarda kaldığın yeri hatırlar", "Remembers where you left off in apps that don't share their titles")
    if (MediaWatcher.enabled(context)) Toggle(say("Oynatma Takibi", "Playback Tracking"), c.capture, note = tracking) { v -> set { it.copy(capture = v) } }
    else {
        Nav(say("Oynatma Takibi", "Playback Tracking"), say("İzin ver", "Allow")) { set { it.copy(capture = true) }; Sys.notificationAccess(context) }
        Note("$tracking.")
    }
    if (!Shelf.supported) Note(say("Bu kutunun Android sürümü (7) TV kayıtlarını desteklemiyor. Oynatma takibi yine çalışır.", "This box's Android version (7) doesn't support TV listings. Playback tracking still works."))
    else if (!Shelf.hasPermission(context)) Nav(say("TV Kayıtlarını Oku", "Read TV Listings"), say("İzin ver", "Allow")) { onAskPermission() }
    val finds = say("Eksik Afişleri Bul", "Find Missing Posters")
    if (c.tmdb == null) {
        Nav(finds, say("Telefondan", "From phone")) { state.overlay = Overlay.Phone }
        Note(say("Dikey afiş vermeyen uygulamaların afişleri TMDB'den tamamlanır. Ücretsiz TMDB anahtarını Telefondan Yönet'e gir.", "Fills in posters from TMDB for apps that don't provide them. Enter your free TMDB key in Manage from Phone."))
    } else Toggle(finds, c.findPosters, note = say("Afişi eksik yapımların adı TMDB'ye sorulur", "Asks TMDB using the names of titles without posters")) { v -> set { it.copy(findPosters = v) } }
    val rows = sources.mapNotNull { s -> apps.firstOrNull { it.pkg == s } }
    if (rows.isNotEmpty()) {
        Group(say("Yapımları Gösterilen Uygulamalar", "Apps Whose Titles Are Shown"))
        Note(say("Kapattığının film ve dizileri İzlemeye Devam Et'te ve Keşfet'te görünmez. Uygulamanın kendisi ana ekranda kalır.", "Titles from apps you turn off don't appear in Continue Watching or Discover. The app itself stays on the home screen."))
    }
    rows.forEach { a -> Toggle(a.label, a.pkg !in c.shelfMuted) { v -> set { it.copy(shelfMuted = if (v) it.shelfMuted - a.pkg else it.shelfMuted + a.pkg) } } }
    if (c.dismissed.isNotEmpty()) Nav(say("Kaldırılan İçerikleri Geri Getir", "Restore Removed Titles"), "${c.dismissed.size}") { set { it.copy(dismissed = emptySet()) } }
}

/** Standart düzenin seçenekleri: logolar ve adlar. */
@Composable
private fun AppLooks() {
    val c = LocalConfig.current
    Choice(say("Uygulama İkonları", "App Icons"), listOf(false, true), c.faces, { if (it) "Suare" else say("Standart", "Standard") }) { v -> set { it.copy(faces = v) } }
    Note(if (c.faces) say("Radyo ve Tüp'teki ikonlar; ikonu olmayan uygulamanın adı yazılır.", "The icons from Radio and Tube; apps without one show their name.") else say("Uygulamaların kendi afişleri.", "The apps' own banners."))
    Toggle(say("Uygulama Adları", "App Names"), c.appNames != 0, note = say("Adlar ikonların altında yazar", "Names are shown below the icons")) { v -> set { it.copy(appNames = if (v) 2 else 0) } }
}

private fun layoutName(i: Int) = when (i) { 0 -> say("Standart", "Standard"); 1 -> say("Radyo", "Radio"); else -> say("Tüp", "Tube") }

/** Kurulu bir ikon paketini bütün uygulamalara birden uygular; üç düzende de geçerlidir. */
@Composable
private fun PackChoice(state: HomeState) {
    val c = LocalConfig.current
    val context = LocalContext.current
    val packs by produceState<List<IconPack.Info>?>(null) { value = withContext(Dispatchers.IO) { IconPack.installed(context) } }
    val found = packs ?: return
    val name = say("İkon Paketi", "Icon Pack")
    if (found.isEmpty()) {
        Nav(name, say("Telefondan", "From phone")) { state.overlay = Overlay.Phone }
        Note(say("Kurulu ikon paketi yok. Google Play'den kur ya da telefondan APK olarak gönder; sonra burada seçilir.", "No icon packs installed. Get one from Google Play or send its APK from your phone, then choose it here."))
        return
    }
    Choice(name, listOf(null) + found.map { it.pkg }, c.pack, { p -> found.firstOrNull { it.pkg == p }?.label?.take(18) ?: say("Yok", "None") }) { v -> set { it.copy(pack = v) }; Apps.restyle() }
    if (c.pack != null) Note(say("Pakette olmayan uygulamalar kendi ikonunda kalır. Tek tek seçtiğin ikonlar değişmez.", "Apps missing from the pack keep their own icon. Icons you chose one by one don't change."))
}

@Composable
private fun AppsPage(state: HomeState, first: FocusRequester, from: Page?, open: (Page) -> Unit) {
    val c = LocalConfig.current
    Choice(say("Sıralama", "Sort Order"), SortMode.entries, c.sort, { it.label }, first.takeIf { from == null }) { v -> set { it.copy(sort = v) } }
    Choice(say("Satırda Uygulama", "Apps per Row"), (5..9).toList(), c.columns, { "$it" }) { v -> set { it.copy(columns = v) } }
    Choice(say("Düzen", "Layout"), listOf(0, 1, 2), if (c.dial) 1 else if (c.tube) 2 else 0, ::layoutName) { v -> set { it.copy(dial = v == 1, tube = v == 2) } }
    if (c.dial) { if (c.pack == null) Note(say("Radyo kendi ikonlarını kullanır; ikonu olmayan uygulamanın adı panele yazılır.", "The radio uses its own icons; apps without one show their name on the panel.")) }
    else if (c.tube) {
        if (c.pack == null) Note(say("Tüp kendi ikonlarını kullanır; ikonu olmayan uygulamanın adı tuşun üstüne yazılır.", "The tube uses its own icons; apps without one show their name on the key."))
        Choice(say("Karlı Ekran", "TV Static"), listOf(0, 1, 2), c.snow, { when (it) { 0 -> say("Kapalı", "Off"); 1 -> say("Hafif", "Light"); else -> say("Yoğun", "Heavy") } }) { v -> set { it.copy(snow = v) } }
        Note(say("İçerik vermeyen uygulamalarda ekran, yayın çekmiyormuş gibi karlanır.", "Apps that don't share titles show static, as if there were no signal."))
    }
    else AppLooks()
    PackChoice(state)
    val apps by Apps.list.collectAsStateWithLifecycle()
    Nav(Page.HIDDEN.title, "${apps.count { it.pkg !in c.hidden }} / ${apps.size}", at = first.takeIf { from == Page.HIDDEN }) { open(Page.HIDDEN) }
    Note(say("Bir uygulamayı taşımak, ikonunu değiştirmek, gizlemek veya kilitlemek için üzerinde Tamam tuşunu basılı tut.", "To move, hide or lock an app or change its icon, press and hold OK on it."))
}

@Composable
private fun HiddenPage(first: FocusRequester) {
    val c = LocalConfig.current
    val apps by Apps.list.collectAsStateWithLifecycle()
    Note(say("Açık olanlar ana ekranda görünür.", "Apps that are switched on appear on the home screen."))
    apps.forEachIndexed { i, a ->
        Toggle(a.label, a.pkg !in c.hidden, if (i == 0) first else null) { v -> set { it.copy(hidden = if (v) it.hidden - a.pkg else it.hidden + a.pkg) } }
    }
}

@Composable
private fun ClockPage(first: FocusRequester) {
    val c = LocalConfig.current
    Choice(say("Saat Biçimi", "Time Format"), listOf(true, false), c.clock24, { if (it) say("24 saat", "24-hour") else "AM / PM" }, first) { v -> set { it.copy(clock24 = v) } }
    Toggle(say("Tarih", "Date"), c.showDate) { v -> set { it.copy(showDate = v) } }
    Group(say("Üst Çubuktaki Yeri", "Position in the Top Bar"))
    val sides = listOf(false, true)
    val side = { right: Boolean -> if (right) say("Sağ", "Right") else say("Sol", "Left") }
    // Saat taşınırken diğerleri bulundukları yerde kalır.
    Choice(say("Saatin Yeri", "Clock Position"), sides, c.clockRight, side) { v -> set { it.copy(clockRight = v, dateRight = it.dateOnRight, weatherRight = it.weatherOnRight) } }
    if (c.showDate) Choice(say("Tarihin Yeri", "Date Position"), sides, c.dateOnRight, side) { v -> set { it.copy(dateRight = v) } }
    if (c.city.isNotBlank()) Choice(say("Havanın Yeri", "Weather Position"), sides, c.weatherOnRight, side) { v -> set { it.copy(weatherRight = v) } }
    Group(say("Hava Durumu İçin Şehir", "City for Weather"))
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(c.city) }
    var status by remember { mutableStateOf(say("Boş bırakırsan hava durumu kapanır. Yalnızca şehrin konumu open-meteo.com'a gönderilir.", "Leave empty to turn weather off. Only the city's location is sent to open-meteo.com.")) }
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        text, { text = it.take(40) },
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).onFocusChanged { focused = it.isFocused }
            .border(2.dp, if (focused) LocalAccent.current else Ink.line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        textStyle = Type.body.copy(color = Ink.text), singleLine = true, cursorBrush = SolidColor(LocalAccent.current),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            status = say("Aranıyor…", "Searching…")
            scope.launch {
                status = if (Weather.setCity(text)) (if (text.isBlank()) say("Hava durumu kapalı.", "Weather is off.") else say("Kaydedildi: ${Settings.value.city}", "Saved: ${Settings.value.city}"))
                else say("Şehir bulunamadı. Yazımı ve bağlantıyı kontrol et.", "City not found. Check the spelling and your connection.")
            }
        }),
    )
    Note(status)
}

@Composable
private fun AmbientPage(first: FocusRequester) {
    val c = LocalConfig.current
    val context = LocalContext.current
    Choice(say("Bekleyince Aç", "Start When Idle"), listOf(0, 2, 5, 10, 20), c.ambientMinutes, { if (it == 0) say("Kapalı", "Off") else say("$it dk", "$it min") }, first) { v -> set { it.copy(ambientMinutes = v) } }
    Nav(say("Android Ekran Koruyucusu", "Android Screen Saver")) { Sys.dream(context) }
    Note(say("Saat, hava ve uygulamalarından gelen film, dizi afişleriyle sakin bir ekran. Android ekran koruyucusunda Suare'yi seçersen diğer uygulamalarda da çalışır.", "A calm screen with the clock, weather and movie and show art from your apps. Choose Suare as the Android screen saver to use it in other apps too."))
}

@Composable
private fun LockPage(state: HomeState, first: FocusRequester) {
    val c = LocalConfig.current
    val apps by Apps.list.collectAsStateWithLifecycle()
    if (c.pin == null) {
        Nav(say("PIN Belirle", "Set a PIN"), at = first) { state.overlay = Overlay.Pin(setup = true) { state.panelUnlocked = true; state.overlay = Overlay.Panel(Page.LOCK) } }
        Note(say("PIN varken bu panel ve seçtiğin uygulamalar kilitlenir. Çocukları durdurur, teknik bilgisi olanı durdurmaz: Android ayarlarından yine erişilebilir.", "With a PIN, this panel and the apps you choose are locked. It stops children, not technical users: apps can still be reached from Android settings."))
    } else {
        Nav(say("PIN'i Kaldır", "Remove PIN"), at = first) { set { it.copy(pin = null, locked = emptySet()) } }
        Group(say("Kilitli Uygulamalar", "Locked Apps"))
        apps.forEach { a -> Toggle(a.label, a.pkg in c.locked) { v -> set { it.copy(locked = if (v) it.locked + a.pkg else it.locked - a.pkg) } } }
    }
}

@Composable
private fun SystemPage(first: FocusRequester, from: Page?, open: (Page) -> Unit) {
    val c = LocalConfig.current
    val context = LocalContext.current
    Choice(say("Dil", "Language"), LANGUAGES, c.language, { when (it) { "tr" -> "Türkçe"; "en" -> "English"; else -> say("Otomatik", "Automatic") } }, first.takeIf { from == null }) { v -> set { it.copy(language = v) }; Lang.use(v) }
    Toggle(say("Performans Modu", "Performance Mode"), c.performance, note = say("Animasyonları kapatır, zayıf kutular için", "Turns off animations, for slower boxes")) { v -> set { it.copy(performance = v) } }
    Nav(say("Ana Ekran Yap", "Set as Home Screen"), if (Sys.isDefaultHome(context)) say("Etkin", "Active") else null, at = first.takeIf { from == Page.HOME }) { open(Page.HOME) }
    Nav(say("Android Ayarları", "Android Settings")) { Sys.settings(context) }
    Nav(say("Hakkında", "About"), BuildConfig.VERSION_NAME, at = first.takeIf { from == Page.ABOUT }) { open(Page.ABOUT) }
}

@Composable
private fun HomePage(first: FocusRequester) {
    val c = LocalConfig.current
    val context = LocalContext.current
    val service = Sys.homeServiceEnabled(context)
    Nav(say("Varsayılan Ana Ekranı Seç", "Choose Default Home Screen"), if (Sys.isDefaultHome(context)) "Suare" else say("Seç", "Choose"), at = first) { Sys.homeSettings(context) }
    Note(say("Google onaylı kutular Ana Ekran tuşunu çoğu zaman kendi arayüzünde tutar. Bu durumda aşağıdaki servisi aç: tuş her zaman Suare'yi getirir.", "Google certified boxes usually keep the Home button for their own interface. If so, turn on the service below and the button will always open Suare."))
    Nav(say("Ana Ekran Tuşu Servisi", "Home Button Service"), if (service) say("Açık", "On") else say("Aç", "Turn on")) { Sys.accessibility(context) }
    if (service) Toggle(say("Ana Ekran Tuşu Suare'yi Açsın", "Home Button Opens Suare"), c.homeKey) { v -> set { it.copy(homeKey = v) } }
    Note(say("Servis, güç menüsünü de açabilir. Ekran içeriğini okuma yetkisi yoktur.", "The service can also open the power menu. It cannot read screen content."))
}

@Composable
private fun About(first: FocusRequester) {
    Nav("Suare ${BuildConfig.VERSION_NAME}", at = first) { }
    Note(say("Reklam, hesap ve izleme yok. İnternete yalnızca afişleri yüklemek ve şehir seçtiysen hava durumunu almak için bağlanır. TMDB anahtarı girdiysen afişi eksik yapımların adını TMDB'ye sorar.", "No ads, accounts or tracking. It connects to the internet only to load posters and, if you chose a city, to get the weather. If you entered a TMDB key, it sends TMDB the names of titles without posters."))
    Note(say("Yazı tipleri: Figtree, Funnel Display (OFL). Simgeler: Phosphor (MIT). Hava durumu: Open-Meteo (CC BY 4.0). Bu ürün TMDB API'sini kullanır; TMDB tarafından desteklenmez ya da onaylanmaz.", "Fonts: Figtree, Funnel Display (OFL). Icons: Phosphor (MIT). Weather: Open-Meteo (CC BY 4.0). This product uses the TMDB API but is not endorsed or certified by TMDB."))
}
