package com.suare.launcher.ui

import com.suare.launcher.data.Lang
import com.suare.launcher.data.say
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suare.launcher.data.AppArt
import com.suare.launcher.data.AppItem
import com.suare.launcher.data.Apps
import com.suare.launcher.data.Config
import com.suare.launcher.data.FaceArt
import com.suare.launcher.data.MediaWatcher
import com.suare.launcher.data.Shelf
import com.suare.launcher.data.ShelfItem
import com.suare.launcher.data.BLUR
import com.suare.launcher.data.HAZE
import com.suare.launcher.data.TONE
import com.suare.launcher.data.Weather
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// Ölçüler dp; ekran her zaman 960 x 540 dp.
private const val LEAD = 48f
private const val GAP = 8f
private const val TOP = 68f
private const val LABEL = 28f
private const val BETWEEN = 24f
private const val STRIP_H = 76f
private const val CARD_W = STRIP_H * 16 / 9
/** Kapalı "İzlemeye Devam Et" şeridinin çerçeve payı, içindeki karenin boyu ve yaklaşık eni */
private const val FRAME = 5f
private const val FILM_H = STRIP_H - FRAME * 2
private const val FILM_W = FILM_H * 16 / 9
/** Yan yana dizilişte odakta olmayan afişin boyu; sahne ışığı tek kartta kalsın */
internal const val REST = .88f
/** Açık afiş ile yanındaki iki dikey afiş, alttaki panelin iki kenarına tam oturur; boy bu eşitlikten çıkar. */
private const val RESUME_H = (960f - LEAD * 2 - GAP * 2) / (16f / 9 + REST * 4 / 3)
private const val DISCOVER_H = 200f
/** Keşfet açıkken perdenin bittiği yer; artan boşluk satır aralarına dağılır */
private const val FLOOR = 488f
/** Zincirde bir halkanın, bir büyüğünün arkasına giren payı */
private const val HOOK = .36f
/** Destede Keşfet'in kapalı kartının açık olana göre yüksekliği */
private const val SMALL = .62f
/** say("İzlemeye devam et", "Continue watching")te kapalı dikey afişin eni */
internal const val CLOSED_W = RESUME_H * 2 / 3
/** Kapalı kartta yapım logosunun sığdığı kutu: açık satırda ve film şeridinde */
internal val MARKS = listOf(130f to 52f, 74f to 26f)
private const val GRID_ROWS = 3
/** Suare ikonlarıyla satırın boyu */
private const val FACE_H = 66f
/** Kutuların altındaki uygulama adının payı */
private const val TAG = 20f
/** Kadran: panelin yeri ve boyu, kapalı boyu, istasyon aralığı, düğmenin çapı */
private const val DIAL_Y = 172f
/** Cihazın penceresi: kenardan payı ve içindeki kareler */
private const val BEZEL = 14f
private const val GLASS = 160f
private const val SEAM = 3f
private const val DIAL_H = 134f
/** Kapalıyken üç düzen de aynı satırdır: FACE_H + PAD * 2 */
private const val DIAL_REST = 90f
/** Bir sırada kaç uygulama durur ve aralıkları; sığmayan alt sıraya iner */
private const val DIAL_COLS = 8
private const val DIAL_PITCH = (960f - LEAD * 2 - 14f - 86f - 44f) / DIAL_COLS
private const val TUBE_COLS = 9
private const val TUBE_PITCH = (960f - LEAD * 2) / TUBE_COLS
/** Sıra değişirken ikonların dikeyde aldığı yol */
private const val BAND = 34f
private const val KNOB = 86f
/** Tüp: ekranın gövdesi, camın çerçeve payı, altındaki tuş şeridi ve bölümün toplam boyu */
private const val SET_H = 232f
private const val RIM = 9f
private const val TUBE_H = SET_H - RIM * 2
private const val TUBE_W = TUBE_H * 16 / 9
private const val SET_W = TUBE_W + RIM * 2
private const val KEYS_H = 64f
private const val TUBE_ALL = SET_H + 10f + KEYS_H
/** Standart düzende döşemelerin panelin kenarına uzaklığı ve bölümün inebileceği en alt nokta */
private const val PAD = 12f
private const val GRID_END = 524f
/** Açık bölümün altında kalan boşluk buraya kadar kullanılır: önce satır araları açılır, sonra panel aşağı iner */
private const val GRID_FLOOR = 514f
/** Tıklama kaydında yapım kartlarını uygulamalardan ayırır */
private const val CARD_HIT = 1000
const val PANEL_W = 372f

private class TopItem(val icon: ImageVector, val label: String, val action: () -> Unit)
private class Hit(val box: RectF, val zone: Zone, val index: Int)

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
/** Açık dilimin yerine oturduğundaki genişliği; yazılar yol boyunca hep buna göre dizilir. */
private fun settled(h: Float, width: Float) = min(h * 16 / 9, width - LEAD * 2)
private fun tileH(width: Float, cols: Int) = (width - (LEAD + PAD) * 2 - GAP * (cols - 1)) / cols * 9 / 16
/** Zincirde odaktan [t] halka uzaktaki kartın boyu: 1 · 0,74 · 0,52 · 0,37 … */
private fun link(t: Float) = exp(-.31f * t.coerceAtMost(3f).pow(1.07f))
private fun near(i: Int, p: Float) = (1f - abs(i - p)).coerceIn(0f, 1f)
private fun ramp(v: Float, from: Float, to: Float) = ((v - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

@Composable
fun Home(state: HomeState, tones: ToneState, onAskPermission: () -> Unit, permissionGranted: Boolean) {
    val config = LocalConfig.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed by Apps.list.collectAsStateWithLifecycle()
    val shelf by Shelf.items.collectAsStateWithLifecycle()
    val version by Apps.artVersion.collectAsStateWithLifecycle()
    val playing by MediaWatcher.nowPlaying.collectAsStateWithLifecycle()
    val weather by Weather.now.collectAsStateWithLifecycle()
    val now by rememberNow()

    // ---- Veri -> odak modeli ----
    val primary = remember(installed, config.primary, config.order, config.hidden) { primaryApp(installed, config) }
    val data = remember(installed, shelf, primary, config.order, config.sort, config.hidden, config.launches, permissionGranted, config.shelfChannels) {
        val (resume, rest) = shelf.partition { it.resume }
        val ask = !permissionGranted && Shelf.supported
        Triple(
            buildList {
                primary?.let { add(Slice.Door(it)) }
                if (ask) add(Slice.Ask)
                resume.sortedByDescending { it.pkg == primary?.pkg }
                    .distinctBy { it.title.lowercase() to it.subtitle } // iki uygulama aynı yapımı bildirebilir; baş köşeninki kalır
                    .take(30).forEach { add(Slice.Content(it)) }
            },
            // Uygulamaları sırayla karıştır ki tek kaynak bölümü doldurmasın.
            (if (config.shelfChannels) rest else emptyList()).groupBy { it.pkg }.values.let { g -> (0 until 8).flatMap { i -> g.mapNotNull { it.getOrNull(i) } } }.take(24).map { Slice.Content(it) },
            // Baş köşedeki uygulama ekranda iki kez durmasın; kapısı zaten yukarıda.
            orderedApps(installed, config).let { l -> if (l.size > 1) l.filter { it.pkg != primary?.pkg } else l },
        )
    }
    val shows = remember(shelf, config.strip) {
        if (!config.strip) emptyMap() else shelf.groupBy { it.pkg }.mapValues { (_, l) -> l.sortedByDescending { it.resume }.distinctBy { it.title.lowercase() }.take(10) }
    }
    // Radyo ve Tüp'te tek sıra görünür; sığmayan uygulamalar alt sıraya iner.
    LaunchedEffect(data, config.columns, config.dial, config.tube, shows) {
        state.shows = shows
        state.update(data.first, data.second, data.third, if (config.dial) DIAL_COLS else if (config.tube) TUBE_COLS else config.columns)
    }

    val art = remember { mutableStateMapOf<String, AppArt>() }
    LaunchedEffect(installed, version) {
        // Döşemeler tek tek değil birlikte belirsin.
        val fresh = installed.mapNotNull { a -> Apps.loadArt(a)?.takeIf { art[a.pkg] !== it }?.let { a.pkg to it } }
        art.putAll(fresh)
    }
    val store = remember { SliceStore(context, scope) {
        // GPU'ya tam boy görsel aktarımı hareketle yarışmasın: ekran kısa bir süre gerçekten durmalı.
        do { snapshotFlow { state.gliding }.first { !it }; delay(120) } while (state.gliding)
    } }
    val tube = config.tube
    LaunchedEffect(store, config.performance, tube) {
        snapshotFlow {
            fun around(l: List<Slice>, at: Int, back: Int, ahead: Int, loop: Boolean = false) =
                (-back..ahead).sortedBy { abs(it) * 2 - if (it > 0) 1 else 0 }
                    .map { if (loop) (at + it).mod(l.size) else at + it }.distinct()
                    .mapNotNull { (l.getOrNull(it) as? Slice.Content)?.item }
            val inDiscover = state.zone == Zone.DISCOVER
            val r = around(state.resume, state.resumeAt, 6, 14)
            val d = around(state.discover, state.discoverAt, 8, 14, state.loops)
            // Keşfet'in tam boy görselleri bölüme gelmeden, ekran dururken hazırlanır; netleşme anı görünmesin.
            val rFull = around(state.resume, state.resumeAt, 6, 10)
            val dFull = around(state.discover, state.discoverAt, 5, 8, state.loops)
            // Sahnede seçilenin ve iki yanındakilerin yapımları önizleme boyunda hazır durur.
            val s = if (state.shows.isEmpty()) emptyList() else listOf(0, 1, -1, 2, -2, state.columns).flatMap { k ->
                val l = state.apps.getOrNull(state.appAt + k)?.let { state.shows[it.pkg] }.orEmpty()
                // Listenin sonunda pencere üç kareyle durur; en soldaki de elde kalsın.
                val at = if (k == 0) (state.cardAt - 2).coerceIn(0, (l.size - 3).coerceAtLeast(0)) else 0
                l.drop(at).take(if (k == 0) 6 else 3).sortedBy { abs(l.indexOf(it) - state.cardAt) }
            }
            // Tüpte tek yapım büyük durur: ekrandaki ve yanındakiler tam boy da ister.
            val big = if (tube && state.zone == Zone.APPS) state.cards.drop((state.cardAt - 1).coerceAtLeast(0)).take(3) else emptyList()
            if (inDiscover) (d + r + s).distinct() to (dFull + rFull)
            else if (state.zone == Zone.APPS) (s + r + d).distinct() to (big + rFull + dFull).distinct()
            else (r + d + s).distinct() to (rFull + dFull)
        }.collect { (previews, full) -> store.keep(previews, full, config.performance) }
    }
    LaunchedEffect(store) { snapshotFlow { store.ready && art.isNotEmpty() }.first { it }; state.contentReady = true }
    // Tüp: kanal değişince görüntü çizgiye kapanır, tuş durunca yeni kanalla açılır. Tuş basılı tutulurken çizgide bekler,
    // geçiş her adımda baştan oynamaz. Bölümden çıkınca ekran söner.
    LaunchedEffect(store, tube, config.performance) {
        if (!tube) { state.tune.snapTo(0f); return@LaunchedEffect }
        suspend fun close(to: Float) {
            val v = state.tune.value
            if (v > to) state.tune.animateTo(to, tween(((v - to) * 320).toInt().coerceAtLeast(1), easing = LinearEasing))
        }
        snapshotFlow { if (state.zone == Zone.APPS) state.focusedApp?.pkg else null }.collectLatest { pkg ->
            if (config.performance) { if (pkg != null) state.airing = pkg; state.tune.snapTo(if (pkg == null) 0f else 1f); return@collectLatest }
            if (pkg == null) return@collectLatest close(0f)
            if (pkg != state.airing) {
                close(LINE)
                delay(110)
                state.airing = pkg
            }
            snapshotFlow { state.zonePos.value > .7f }.first { it }
            // Yayın gelmeden ekran açılmasın; gelmiyorsa da çok bekletmesin.
            state.shows[pkg]?.firstOrNull()?.let { first -> withTimeoutOrNull(500) { snapshotFlow { store[first]?.solid == true }.first { it } } }
            state.tune.animateTo(1f, tween(640, easing = FastOutSlowInEasing))
        }
    }
    // Yayını olmayan kanal karlıdır: önce kar dolar, sonra çekilip ikon belirir. Ekran boşta dururken televizyon
    // durmadan çizmesin diye taneler yarım dakika sonra durur.
    LaunchedEffect(tube, config.performance, config.snow) {
        if (tube) snapshotFlow {
            state.airing.takeIf { state.zone == Zone.APPS && !state.ambient && state.overlay == Overlay.None && state.shows[it].isNullOrEmpty() }
        }.distinctUntilChanged().collectLatest { pkg ->
            if (pkg == null || config.performance || config.snow == 0) { if (config.performance || config.snow == 0) state.signal.snapTo(1f); return@collectLatest }
            state.signal.snapTo(0f)
            launch { delay(420); state.signal.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }
            repeat(450) { state.snow++; delay(66) }
        }
    }
    // Baş köşenin zemini satırdaki yapımların görsellerinden pişer; satır her değiştiğinde ekran dururken yenilenir.
    var mural by remember { mutableStateOf<SliceArt?>(null) }
    val doorShade = primary?.let { art[it.pkg] }?.let { lerp(Tone.of(it.color).surface, Color.Black, .45f) }
    LaunchedEffect(store, primary?.pkg, doorShade) {
        if (primary == null || doorShade == null) { mural = null; return@LaunchedEffect }
        snapshotFlow { state.resume.mapNotNull { (it as? Slice.Content)?.item }.take(12) }
            .distinctUntilChangedBy { l -> l.map { it.id + (it.backdrop ?: it.art) } }
            .collectLatest { items ->
                if (items.isEmpty()) { mural = null; return@collectLatest }
                snapshotFlow { state.contentReady && !state.gliding }.first { it }
                var pictures = emptyList<android.graphics.Bitmap>()
                for (attempt in 0..3) { // ağ henüz gelmediyse biraz sonra yeniden dene
                    pictures = items.mapNotNull { store.plain(it) }
                    if (pictures.size * 2 >= items.size) break
                    delay(15_000)
                }
                val baked = withContext(SliceStore.backstage) { runCatching { mural(pictures, doorShade) }.getOrNull() } ?: return@collectLatest
                snapshotFlow { state.gliding }.first { !it }
                val made = SliceArt(baked, null, Focal(.78f), Tone.Neutral, under = mural)
                mural = made
                if (config.performance) made.alpha.snapTo(1f) else made.alpha.animateTo(1f, tween(450))
                mural = SliceArt(baked, null, made.focal, Tone.Neutral, ready = true) // eski duvar bellekten düşsün
            }
    }
    val measurer = rememberTextMeasurer(0)
    val stage = remember { Stage(measurer) }
    // Yaklaşan dilimlerin yazıları arkada ölçülür; hareket sırasında ana iş parçacığına yük binmez.
    val warmer = rememberTextMeasurer(0)
    val density = LocalDensity.current.density
    LaunchedEffect(stage, density) {
        val full = context.resources.displayMetrics.widthPixels / density
        snapshotFlow {
            fun around(l: List<Slice>, at: Int) = l.subList((at - 3).coerceIn(0, l.size), (at + 8).coerceIn(0, l.size)).mapNotNull { (it as? Slice.Content)?.item }
            around(state.resume, state.resumeAt) to around(state.discover, state.discoverAt)
        }.collectLatest { (r, d) ->
            withContext(SliceStore.backstage) {
                r.forEach { ensureActive(); stage.warm(warmer, it, settled(RESUME_H, full), density) }
                d.forEach { ensureActive(); stage.warm(warmer, it, settled(DISCOVER_H, full), density) }
            }
        }
    }

    // ---- Buğu: odaktaki afişin bulanık hâli odanın duvarına yansır ----
    val haze = remember { Haze() }
    val poster = config.backdrop == HAZE || config.backdrop == BLUR
    LaunchedEffect(store, config.backdrop, config.performance) {
        if (!poster) { haze.clear(); return@LaunchedEffect }
        snapshotFlow { if (state.zone == Zone.APPS) state.focusedCard else (state.focusedSlice as? Slice.Content)?.item }.collectLatest { item ->
            delay(140) // hızlı geçişte her afiş için yeniden boyama
            val image = item?.let { store.haze(it, config.backdrop == BLUR) }
            scope.launch { haze.show(image, config.performance) }
        }
    }

    // ---- Renk: oda, seçili içeriğin tonuna bürünür ----
    val target: Tone = when (state.zone) {
        Zone.APPS -> state.focusedCard?.let { store[it]?.tone } ?: state.focusedApp?.let { art[it.pkg] }?.let { Tone.of(it.color) }
        else -> when (val s = state.focusedSlice) {
            is Slice.Content -> store[s.item]?.tone
            is Slice.Door -> art[s.app.pkg]?.let { Tone.of(it.color) }
            else -> null
        }
    } ?: tones.target
    LaunchedEffect(target) { tones.go(target, config.performance) }

    val top = buildList {
        playing?.let { p -> add(TopItem(if (p.playing) Icons.Pause else Icons.Play, p.title) { p.toggle() }) }
        add(TopItem(Icons.SlidersHorizontal, say("Ayarlar", "Settings")) { state.openPanel() })
    }
    LaunchedEffect(top.size) { state.topCount = top.size }
    val topPainters = top.map { rememberVectorPainter(it.icon) }
    val weatherPainter = weather?.let { rememberVectorPainter(weatherIcon(it)) }
    val lock = rememberVectorPainter(Icons.LockKey)
    val topPos = remember { Animatable(0f) }
    val topOn = remember { Animatable(0f) }
    LaunchedEffect(state.topAt, state.zone == Zone.TOP) {
        val spec = if (config.performance) snap<Float>() else spring(dampingRatio = .88f, stiffness = 420f)
        if (topOn.value < .05f) topPos.snapTo(state.topAt.toFloat())
        launch { topOn.animateTo(if (state.zone == Zone.TOP) 1f else 0f, spec) }
        topPos.animateTo(state.topAt.toFloat(), spec)
    }
    val side = remember { Animatable(0f) }
    val sideOpen = state.overlay.isSide
    LaunchedEffect(sideOpen) { side.animateTo(if (sideOpen) 1f else 0f, if (config.performance) snap() else spring(dampingRatio = .92f, stiffness = 320f)) }

    // Keşfet'te ad ve kaynak yalnızca odaktaki afişin altında, zincir durunca belirir; hareket başlayınca hemen silinir.
    val caption = remember { Animatable(0f) }
    var captioned by remember { mutableStateOf<ShelfItem?>(null) }
    LaunchedEffect(state.discoverAt, state.discover, state.zone == Zone.DISCOVER) {
        val item = (state.discover.getOrNull(state.discoverAt) as? Slice.Content)?.item
        if (state.zone == Zone.DISCOVER && item != null && item == captioned && caption.value == 1f) return@LaunchedEffect
        if (config.performance) caption.snapTo(0f) else caption.animateTo(0f, tween(90))
        if (state.zone != Zone.DISCOVER) return@LaunchedEffect
        snapshotFlow { abs(state.discoverPos.value - state.discoverPos.targetValue) < .02f && state.zonePos.value > .98f }.first { it }
        delay(80)
        captioned = item
        if (config.performance) caption.snapTo(1f) else caption.animateTo(1f, tween(240))
    }

    // Cam parıltısı: odak bir karta varınca ve ana ekrana dönünce bir kez geçer. Tuş basılı tutulurken her kartta yanıp sönmez.
    val shine = remember { Animatable(1f) }
    val lastMove = remember { longArrayOf(0L) }
    LaunchedEffect(state.zone, state.resumeAt, state.discoverAt, state.visits, config.glass) {
        val now = android.os.SystemClock.uptimeMillis()
        val held = now - lastMove[0] < 180
        lastMove[0] = now
        if (!config.glass || config.performance || held || state.zone == Zone.APPS || state.zone == Zone.TOP) { shine.snapTo(1f); return@LaunchedEffect }
        shine.snapTo(0f)
        snapshotFlow { state.reveal.value > .95f && state.wake.value > .7f }.first { it }
        delay(110) // kart önce açılsın, ışık açık kartın üstünden geçsin
        shine.animateTo(1f, tween(GLASS_SWEEP_MS, easing = GlassSweepEasing))
    }

    // ---- Girdi ----
    val requester = remember { FocusRequester() }
    LaunchedEffect(state.overlay, state.ambient) {
        if (state.overlay == Overlay.None && !state.ambient) { androidx.compose.runtime.withFrameNanos { }; runCatching { requester.requestFocus() } }
    }
    val ok = remember { OkKey() }
    val press by rememberUpdatedState { if (state.zone == Zone.TOP) top.getOrNull(state.topAt)?.action?.invoke() else state.activate(onAskPermission); Unit }
    val hits = remember { ArrayList<Hit>() }

    val described = when (state.zone) {
        Zone.TOP -> top.getOrNull(state.topAt)?.label
        Zone.APPS -> state.focusedCard?.title ?: state.focusedApp?.label
        else -> when (val s = state.focusedSlice) { is Slice.Content -> listOfNotNull(s.item.title, s.item.subtitle).joinToString(", "); is Slice.Door -> s.app.label; else -> say("Suare'yi aç", "Open Suare") }
    }.orEmpty()

    Box(
        Modifier.fillMaxSize()
            .focusRequester(requester)
            .onKeyEvent { e ->
                if (state.overlay != Overlay.None) return@onKeyEvent false
                if (ok.handle(e, press, state::menu)) return@onKeyEvent true
                val (dx, dy) = when (e.key) {
                    Key.DirectionLeft -> -1 to 0
                    Key.DirectionRight -> 1 to 0
                    Key.DirectionUp -> 0 to -1
                    Key.DirectionDown -> 0 to 1
                    else -> return@onKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) state.move(dx, dy)
                true
            }
            .focusable()
            .pointerInput(Unit) { // hava faresi: ilk tık odaklar, odaktakine tık açar
                fun at(o: Offset) = hits.lastOrNull { it.box.contains(o.x, o.y) }
                fun focus(h: Hit): Boolean {
                    val already = state.zone == h.zone && h.index == when (h.zone) { Zone.TOP -> state.topAt; Zone.RESUME -> state.resumeAt; Zone.APPS -> if (state.cardAt >= 0) CARD_HIT + state.cardAt else state.appAt; Zone.DISCOVER -> state.discoverAt }
                    when (h.zone) { Zone.TOP -> state.focusTop(h.index); Zone.APPS -> if (h.index >= CARD_HIT) state.focusCard(h.index - CARD_HIT) else state.focusApp(h.index); else -> state.focusSlice(h.zone, h.index) }
                    return already
                }
                detectTapGestures(onLongPress = { o -> at(o)?.let { focus(it); state.menu() } }) { o ->
                    at(o)?.let { if (focus(it) || it.zone == Zone.TOP) press() }
                }
            }
            .semantics { contentDescription = described; liveRegion = LiveRegionMode.Polite },
    ) {
        if (config.backdrop != TONE && !poster) {
            BaseBackdrop()
            Box(Modifier.fillMaxSize().background(Color(0x73000000)))
        }
        Box(Modifier.fillMaxSize().drawBehind {
            val tone = tones.current
            if (config.backdrop == TONE) drawRect(tone.room) else if (poster) with(haze) { draw(tone.room) }
            hits.clear()
            with(stage) {
                begin(this@drawBehind, config, if (config.accent == 0) tone.accent else Accents[config.accent.coerceIn(Accents.indices)].second, tone, hits, mural)
                shine(shine.value, if (config.glass) 1f - topOn.value else 0f)
                scene(this@drawBehind, state, art, store, lock, primary?.pkg, side.value, captioned, caption.value)
                topBar(this@drawBehind, top.map { it.label }, topPainters, topPos.value, topOn.value, clockText(now, config.clock24), clockMark(now, config.clock24),
                    if (config.showDate) format(now, "EEEE") to dayMonth(now) else null, weather?.let { "${it.temp}°" }, weatherPainter, side.value,
                    1f - state.opening.value)
                focusedLast(this@drawBehind)
            }
        })
    }
}

/** Ana ekranın çizeri. Bütün animasyon değerleri çizim anında okunur; yeniden yerleşim olmaz. */
private class Stage(private val measurer: TextMeasurer) {
    private data class Key(val text: String, val face: Any?, val size: Float, val weight: Int?, val width: Int, val lines: Int, val font: TypeSet = Type.now)
    private val texts = object : LinkedHashMap<Key, TextLayoutResult>(64, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Key, TextLayoutResult>?) = size > 160
    }
    private data class LineKey(val item: ShelfItem, val width: Int, val font: TypeSet = Type.now, val lang: Locale = Lang.locale)
    private class Lines(val line: TextLayoutResult?, val remain: TextLayoutResult?, val title: TextLayoutResult?)
    private val lines = ConcurrentHashMap<LineKey, Lines>()
    private val tiles = HashMap<AppArt, TilePaint>()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var icons: Map<String, AppArt> = emptyMap()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowMatrix = Matrix()
    private val shadowShader = android.graphics.LinearGradient(0f, 0f, 1f, 0f, intArrayOf(0x99000000.toInt(), 0x59000000, 0x24000000, 0x0A000000, 0), floatArrayOf(0f, .25f, .52f, .78f, 1f), Shader.TileMode.CLAMP)
    private val box = RectF()
    private var u = 1f // 1 dp
    private var radius = 0f
    private lateinit var config: Config
    private lateinit var tone: Tone
    private var accent = Color.White
    private lateinit var hits: ArrayList<Hit>
    private var top: (() -> Unit)? = null
    private var mural: SliceArt? = null
    private val glass = Glass()
    private var sweep = 1f
    private var gloss = 0f

    /** @param gloss odak üst çubuğa geçince sönen ışık şiddeti */
    fun shine(sweep: Float, gloss: Float) { this.sweep = sweep; this.gloss = gloss }

    fun begin(d: DrawScope, config: Config, accent: Color, tone: Tone, hits: ArrayList<Hit>, mural: SliceArt?) {
        this.mural = mural
        u = d.density; this.config = config; this.accent = accent; this.tone = tone; this.hits = hits
        radius = config.corner * u
        top = null
    }

    /** Tam ekrana açılan öğe her şeyin üstünde. */
    fun focusedLast(@Suppress("UNUSED_PARAMETER") d: DrawScope) { top?.invoke() }

    // ---- Temel araçlar ----

    private fun layout(s: String, style: TextStyle, maxWidth: Float, lines: Int = 1): TextLayoutResult {
        val w = maxWidth.toInt().coerceAtLeast(1)
        return texts.getOrPut(Key(s, style.fontFamily, style.fontSize.value, style.fontWeight?.weight, w, lines)) {
            measurer.measure(s, style, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = w))
        }
    }

    /**
     * Afişin üstüne ad yazılmayacak mı? Temiz görseli ve ayrı logoyu yalnızca Nuvio Alpha verir; diğer uygulamaların
     * afişinde ad zaten görselin içindedir, onlara karışılmaz. Görseli hiç yüklenmeyende ad yine yazılır.
     */
    private fun printed(item: ShelfItem) =
        item.art != null && (!item.pkg.startsWith("com.nuvio.tv.alpha") || !item.resume && item.backdrop == null)

    private fun titleStyle(item: ShelfItem) = if (item.title.length > 26) Type.title else Type.hero

    private fun compose(m: TextMeasurer, item: ShelfItem, inner: Float, u: Float, titled: Boolean): Lines {
        fun one(s: String, style: TextStyle, w: Float, n: Int = 1) =
            m.measure(s, style, TextOverflow.Ellipsis, maxLines = n, constraints = Constraints(maxWidth = w.toInt().coerceAtLeast(1)))
        val remain = item.remainingMinutes?.let { one(say("${duration(it)} kaldı", "${duration(it)} left"), Type.body, 160 * u) }
        // Keşfet afişi kendini anlatır; üstüne ad ya da kaynak yazılmaz.
        val line = item.subtitle?.takeIf { item.resume && it.isNotEmpty() }?.let { one(it, Type.body, inner - (remain?.size?.width ?: 0) - 20 * u) }
        return Lines(line, remain, if (titled) one(item.title, titleStyle(item), inner, 2) else null)
    }

    /** Arka plandan çağrılır; kendi ölçücüsüyle çalışır. */
    fun warm(m: TextMeasurer, item: ShelfItem, wide: Float, u: Float) {
        val inner = (wide - 48f) * u
        if (lines.size > 200) lines.clear()
        val key = LineKey(item, inner.toInt())
        if (!lines.containsKey(key)) lines[key] = compose(m, item, inner, u, !printed(item) && item.logo == null)
    }

    private fun DrawScope.put(t: TextLayoutResult, x: Float, y: Float, color: Color, alpha: Float) {
        if (alpha > .01f) drawText(t, color, Offset(x, y), alpha = color.alpha * alpha)
    }

    private fun DrawScope.icon(p: VectorPainter, x: Float, y: Float, size: Float, color: Color, alpha: Float) {
        if (alpha > .01f) translate(x, y) { with(p) { draw(Size(size, size), alpha, ColorFilter.tint(color)) } }
    }

    private fun DrawScope.block(b: RectF, r: Float, c: Color, a: Float = 1f) = drawIntoCanvas {
        fill.color = c.toArgb()
        fill.alpha = (c.alpha * a * 255).toInt().coerceIn(0, 255)
        it.nativeCanvas.drawRoundRect(b, r, r, fill)
    }

    // ---- Yerleşim ----

    fun scene(d: DrawScope, s: HomeState, art: Map<String, AppArt>, store: SliceStore, lock: VectorPainter, primary: String?, side: Float, captioned: ShelfItem?, caption: Float) = with(d) {
        icons = art
        val z = s.zonePos.value
        val a0 = near(0, z); val a1 = near(1, z); val a2 = near(2, z)
        val open = s.opening.value
        val quiet = 1f - open
        val show = s.reveal.value
        val width = size.width / u - PANEL_W * side

        val th = if (config.faces || config.strip) FACE_H else tileH(width, s.columns)
        // Adlar yalnızca standart düzende ve bölüm açıkken, ikonların altındadır
        val names = if (config.appNames != 0 && !config.strip) TAG else 0f
        val tag = names * a1
        val sag = if (config.faces) (FACE_H - 44f) / 2 * tag / TAG else 0f // ikonun üstündeki boşluk kadarı son adın altında da kalsın
        val airy = ((FLOOR - TOP - STRIP_H - th - tag - LABEL - DISCOVER_H) / 2).coerceIn(12f, 30f)
        val between = mix(BETWEEN, airy, a2)
        var y = TOP
        // Yapımın hangi uygulamadan geldiği afişin üstünde değil burada yazar; afiş temiz kalır, bilgi hep aynı yerdedir.
        val from = (s.resume.getOrNull(s.resumeAt) as? Slice.Content)?.item?.pkg?.let { p -> Apps.list.value.firstOrNull { it.pkg == p }?.label }
        val spot = listOfNotNull(from, if (s.resume.size > 2 && s.resumeAt > 0) "${s.resumeAt} / ${s.resume.size - 1}" else null).joinToString("  ·  ").ifEmpty { null }
        label(say("İzlemeye Devam Et", "Continue Watching"), spot, y, a0, quiet * show, width)
        y += LABEL * a0
        val h0 = mix(STRIP_H, RESUME_H, a0)
        curtain(s.resume, s.resumePos.value, y, h0, a0, width, Zone.RESUME, s, art, store, primary, show, open)
        y += h0 + between

        val rows = ceil(s.apps.size / s.columns.toFloat()).toInt()
        val seen = min(rows, min(GRID_ROWS, ((GRID_END - TOP - STRIP_H - BETWEEN - LABEL - PAD * 2 + GAP) / (th + names + GAP)).toInt())).coerceAtLeast(1)
        val spare = if (config.strip) 0f else (GRID_FLOOR - TOP - STRIP_H - BETWEEN - seen * (th + names + GAP) + GAP - PAD * 2 - (if (config.faces) (FACE_H - 44f) / 2 * names / TAG else 0f)).coerceAtLeast(0f)
        val air = if (seen > 1) min(8f, spare * .75f / (seen - 1)) else 0f
        y += min(10f, spare - air * (seen - 1)) * a1
        val hint = if (s.moving != null) say("Yerini seç, Tamam ile bırak", "Choose a spot, press OK to drop") else null
        if (config.strip) {
            label(hint ?: say("Uygulamalar", "Apps"), null, y, a1, quiet * show, width)
            y += LABEL * a1
        }
        val h1 = when {
            config.dial -> mix(DIAL_REST, DIAL_Y + DIAL_H, a1)
            config.tube -> mix(DIAL_REST, TUBE_ALL, a1)
            else -> mix(1f, seen.toFloat(), a1) * (th + tag + GAP + air * a1) - GAP - air * a1 + PAD * 2 + sag
        }
        if (config.dial) dial(s, y, h1, a1, width, art, store, lock, primary, show, open)
        else if (config.tube) tube(s, y, h1, a1, width, art, store, lock, primary, show, open)
        else grid(s, y, h1, th, tag, sag, air * a1, a1, width, rows, seen, art, lock, show, open)
        if (hint != null && !config.strip) label(hint, null, y + h1 + 8f, a1, quiet * show, width)
        y += h1 + between

        // Keşfet ana sayfada görünmez; aşağı basılınca ekranın altından gelir.
        if (s.discover.isNotEmpty() && a2 > .002f) {
            y += (560f - y).coerceAtLeast(0f) * (1f - a2)
            label(say("Keşfet", "Discover"), null, y, a2, quiet * show, width)
            y += LABEL * a2
            curtain(s.discover, s.discoverPos.value - if (s.loops) 0 else s.discoverTurn - s.discoverAt, y, mix(STRIP_H, DISCOVER_H, a2), a2, width, Zone.DISCOVER, s, art, store, null, show, open)
            if (captioned != null) {
                val name = layout(captioned.title, Type.body, 420 * u)
                val from = listOfNotNull(captioned.subtitle, captioned.channel).filter { it.isNotBlank() && it != captioned.title }.distinct().joinToString("  ·  ")
                    .takeIf { it.isNotEmpty() }?.let { layout(it, Type.body, 300 * u) }
                val gap = if (from == null) 0f else 12 * u
                val x = (width * u - name.size.width - gap - (from?.size?.width ?: 0)) / 2
                val at = (y + DISCOVER_H + 9f) * u
                val a = caption * a2 * quiet * show
                put(name, x, at, Ink.text, a)
                if (from != null) put(from, x + name.size.width + gap, at, Ink.text, a * .55f)
            }
        }
    }

    private fun DrawScope.label(text: String, right: String?, y: Float, active: Float, alpha: Float, width: Float) {
        val a = ramp(active, .5f, 1f) * alpha
        if (a < .01f) return
        put(layout(text, Type.head, 400 * u), LEAD * u, y * u, Ink.text, a * .78f)
        if (right != null) {
            val t = layout(right, Type.head, 400 * u)
            put(t, (width - LEAD) * u - t.size.width, y * u, Ink.text, a * .6f)
        }
    }

    // ---- Perde ----

    private fun DrawScope.curtain(
        list: List<Slice>, p: Float, y0: Float, h0: Float, active: Float, width: Float, zone: Zone, s: HomeState,
        art: Map<String, AppArt>, store: SliceStore, primary: String?, show: Float, opening: Float,
    ) {
        if (list.isEmpty()) return
        val upright = zone == Zone.RESUME
        // Uygulamalar odaktayken "İzlemeye Devam Et" alttaki panelle aynı camda bir film şerididir: kareler tam sığar, hiçbiri kenarda kesilmez.
        val film = if (upright) 1f - active else 0f
        val y = y0 + FRAME * film
        val h = h0 - FRAME * 2 * film
        val edge = LEAD + FRAME * film
        val gap = mix(GAP, SEAM, film)
        val room = width - edge * 2
        val whole = width - (LEAD + FRAME) * 2 + SEAM
        val frame = whole / (whole / (FILM_H * 16 / 9 + SEAM)).roundToInt().coerceAtLeast(1) - SEAM
        val card = if (upright) frame else CARD_W
        val corner = mix(radius, min(radius, 3 * u), film)
        if (film > .01f) {
            val end = min(width - LEAD, LEAD + FRAME * 2 + list.size * (card + SEAM) - SEAM)
            sheet(RectF(LEAD * u, y0 * u, end * u, (y0 + h0 * show) * u), ramp(film, .4f, 1f) * ramp(show, 0f, .6f) * (1f - opening))
        }
        val row = upright && !config.deck
        // Ana ekrana dönünce odaktaki kart kapalı başlar ve gözün önünde açılır; nerede kalındığını hareket söyler.
        val wake = if (row) s.wake.value else 1f
        val slim = mix(card, if (row) CLOSED_W * REST else if (upright) CLOSED_W else DISCOVER_H * SMALL * 16 / 9, active)
        val wide = mix(slim, min(h * 16 / 9, room) + (card - FILM_H * 16 / 9) * film, wake)
        // Hiçbir afiş kırpılmaz. say("İzlemeye devam et", "Continue watching")te kapalı dilim dikey afişin kendisidir; Keşfet'te uygulamalar yalnızca
        // yatay afiş verdiği için küçük bir yatay kart. Bölüm kapanınca ikisi de aynı küçük karta döner.
        val step = slim + gap
        // Odak solda durur; listenin sonunda sağda boşluk bırakmadan kendisi sağa yürür.
        var x = edge - min(p * step, (list.size * step + wide - slim - gap - room).coerceAtLeast(0f))
        val focused = if (zone == Zone.RESUME) s.resumeAt else s.discoverAt
        val opens = opening > 0f && s.zone == zone
        val text = settled(if (zone == Zone.RESUME) RESUME_H else DISCOVER_H, size.width / u - if (s.overlay.isSide) PANEL_W else 0f)
        val deck = if (config.deck) ramp(active, 0f, 1f) else 0f
        // Zincir: her kartın boyu odağa uzaklığından gelir, yeri bir öncekinin bittiği yerdir. Uzun listede halka olur;
        // o zaman "v" dönüşleri de sayan sıradır, listedeki karşılığı v mod boy.
        val chain = !upright && !config.deck
        val pinned = upright && config.deck && list[0] is Slice.Door
        val loop = !upright && s.loops
        val from = if (loop) floor(p).toInt() - 4 else 0
        val count = if (loop) 13 else list.size
        val lefts = FloatArray(count)
        val sizes = FloatArray(if (chain) count else 0) { n ->
            val v = from + n
            val lag = (abs(v - p) / 2f).coerceAtMost(1f)
            val tail = s.discoverTail.value - if (loop) 0 else s.discoverTurn - s.discoverAt
            h * mix(1f, link(abs(v - mix(p, tail, lag))), active)
        }
        if (chain) {
            var end = 0f
            for (n in 0 until count) {
                if (n > 0) {
                    // Sıra değişirken iki kart yan yana gelir (iç içe geçme sıfırlanır), o yüzden öne çıkış sıçramaz.
                    val hooked = ramp(abs(from + n - .5f - p) * 2, 0f, 1f) * active
                    end += mix(GAP, -HOOK * min(sizes[n], sizes[n - 1]) * 16 / 9, hooked)
                }
                lefts[n] = end
                end += sizes[n] * 16 / 9
            }
            val at = (p - from).coerceIn(0f, count - 1f)
            val k = floor(at).toInt()
            val k1 = min(k + 1, count - 1)
            val left = mix(lefts[k], lefts[k1], at - k)
            val middle = left + mix(sizes[k], sizes[k1], at - k) * 8 / 9
            val start = mix(if (loop) LEAD - left else x, width / 2 - middle, active)
            for (n in 0 until count) lefts[n] += start
        } else if (loop) for (n in 0 until count) { // deste de halkadır
            val rel = from + n - p
            lefts[n] = LEAD + rel * step + rel.coerceIn(0f, 1f) * (wide - slim)
        } else if (!pinned) for (i in list.indices) { lefts[i] = x; x += mix(slim, wide, near(i, p)) + gap }
        // Destede baş köşe solda sabittir: odaktayken en öndeki karttır, sonra yerinde kapanıp destenin en altında kalır ve
        // afişler onun üstüne biner. Önde ya da arkada kart azaldıkça deste o yana yaslanır, iki uçta da boşluk kalmaz.
        val entered = p.coerceIn(0f, 1f)
        val pc = (p - 1f).coerceAtLeast(0f)
        val others = list.size - 1
        val door = mix(card, CLOSED_W * .88f, active)
        val shown = door + mix(gap, -40f, active) // baş köşenin açıkta kalan payı
        val pan = (shown + wide - room).coerceAtLeast(0f) * entered // ayar paneli açıkken yer daralır
        val base = edge - pan + shown
        val before = min(pc, 1f)
        val after = (others - 1 - pc).coerceIn(0f, 2f)
        val spare = (room - shown - wide).coerceIn(0f, when (others) { 0, 1 -> 0f; 2 -> 120f; 3 -> 180f; else -> 270f })
        val roomL = if (before + after > 0f) spare * before / (before + after) else 0f
        val roomR = if (before + after > 0f) spare - roomL else 0f
        val both = (1f - after).coerceIn(0f, 1f) * (pc - 1f).coerceIn(0f, 1f) // solda ikinci afiş yalnızca liste sonunda görünür
        val firstL = roomL * mix(1f, .56f, both)
        val firstR = roomR * mix(1f, .56f, (after - 1f).coerceIn(0f, 1f))
        var center = base + roomL + wide / 2
        if (pinned) {
            val now = mix(mix(slim, wide, 1f - entered), door, entered)
            val unit = card + gap
            val scroll = min(pc, ceil((others * unit - gap - (room - unit)) / unit - .01f).coerceAtLeast(0f)) * step // kartlar hep baş köşenin hemen yanından başlar
            lefts[0] = edge - pan
            for (i in 1..others) lefts[i] = edge - pan + now + gap + (i - 1) * step - scroll + (i - 1 - pc).coerceIn(0f, 1f) * (mix(slim, wide, entered) - slim)
            // Sıra değişirken yan yana gelen iki kart destenin sınırından taşmasın.
            var over = 0f; var past = 0f
            for (i in 1..others) {
                val rel = i - 1 - pc
                if (abs(rel) > 1f) continue
                val c = center + sway(rel, wide, CLOSED_W, if (rel < 0) firstL else firstR, if (rel < 0) roomL else roomR)
                val half = girth(rel, wide, CLOSED_W) / 2
                over = maxOf(over, base - (c - half)); past = maxOf(past, c + half - (edge - pan + maxOf(room, shown + wide)))
            }
            center += over - past
        }
        val stacked = if (chain) ramp(active, 0f, 1f) else deck
        val order = when {
            pinned -> (1 until count).sortedByDescending { abs(it - 1 - pc) }.let { if (p < .5f) it + 0 else listOf(0) + it }
            stacked > 0f -> (0 until count).sortedByDescending { abs(from + it - p) }
            else -> 0 until count
        }
        val laid = if (stacked > 0f) arrayOfNulls<RectF>(count) else null // arkadan öne çizilirken yerleşmiş kartlar
        for (n in order) {
            val v = from + n
            val i = if (loop) v.mod(list.size) else v
            val slice = list[i]
            val o = near(v, p) * wake
            val w = if (chain) sizes[n] * 16 / 9 else mix(if (pinned && v == 0) door else slim, wide, near(v, p))
            val left = lefts[n]
            if (deck == 0f && (left > width || left + w < 0f)) continue
            val drop = ((show * 1.6f) - .1f * (if (pinned && v == 0) entered else abs(v - p)).coerceAtMost(6f)).coerceIn(0f, 1f) // odaktan dışa doğru sırayla iner
            val tall = if (pinned && v == 0) h * mix(1f, mix(.88f, 1f, o), active) else if (row) h * mix(1f, mix(REST, 1f, o), active) else if (upright) h else if (chain) sizes[n] else h * mix(1f, mix(SMALL, 1f, o), active)
            val top0 = y + (h - tall) / 2
            val b = RectF(left * u, top0 * u, (left + w) * u, (top0 + tall * drop) * u)
            if (b.height() < 2f) continue
            var solid = 1f
            if (pinned) {
                if (v > 0) {
                    val rel = v - 1 - pc
                    val flat = ((left - (edge - pan + door + gap)) / step + 1f).coerceIn(0f, 1f) // kapalı şeritte baş köşenin altına kayan kart söner
                    val cw = girth(rel, wide, CLOSED_W)
                    var l = center + sway(rel, wide, CLOSED_W, if (rel < 0) firstL else firstR, if (rel < 0) roomL else roomR) - cw / 2
                    var pw = cw
                    var scale = mix(1f - .12f * abs(rel).coerceAtMost(3f), 1f, (1f - abs(rel)).coerceAtLeast(0f))
                    if (rel < -1f) { // soldaki ikinci afiş birinciyle aynı boyda kalır ki baş köşenin kenarı ardından görünmesin
                        scale = .88f
                        pw = CLOSED_W * .88f
                    }
                    if (entered < 1f) { // baş köşe öndeyken bütün afişler onun sağında arkasına dizilir
                        val s0 = 1f - .12f * v.coerceAtMost(3)
                        val peek = when (v) { 1 -> 150f; 2 -> 268f; else -> 380f } * ((room - wide) / 384f).coerceIn(0f, 1f)
                        val l0 = LEAD + wide + peek - CLOSED_W * s0
                        // Yolun ortasında ilk afiş baş köşenin tam yanındadır; hangisinin önde olduğu orada değişir.
                        val beside = if (v == 1) 4 * entered * (1f - entered) * (LEAD - pan + (wide + door) / 2 + GAP - (l0 + l) / 2) else 0f
                        l = mix(l0, l, entered) + beside
                        pw = mix(CLOSED_W * s0, cw, entered)
                        scale = mix(s0, scale, entered)
                    }
                    val high = h * scale
                    val t0 = y + (h - high) / 2
                    b.set(mix(b.left, l * u, deck), mix(b.top, t0 * u, deck), mix(b.right, (l + pw) * u, deck), mix(b.bottom, (t0 + high * drop) * u, deck))
                    solid = mix(ramp(flat, .4f, 1f), (3f - abs(rel)).coerceIn(0f, 1f), deck)
                }
            } else if (deck > 0f) {
                solid = if (upright) place(b, v - p, wide, h, CLOSED_W, 1f, 140f, 212f, width / 2, y, drop, deck)
                else place(b, v - p, wide, h, DISCOVER_H * SMALL * 16 / 9, SMALL, 165f, 237f, width / 2, y, drop, deck)
            }
            // Kapalı satır, Uygulamalar'la aynı hizadan başlar; solundaki kartlar ancak satır açılınca görünür.
            if (!pinned) solid *= mix(ramp(left, edge - step * .7f, edge - 1f), 1f, if (row) 0f else ramp(active, 0f, .7f))
            if (upright) solid *= mix(1f - ramp(left + w - edge - room, 1f, step * .7f), 1f, if (row) 0f else ramp(active, 0f, .7f)) // iki kenarda da yarım afiş kalmaz
            if (solid < .01f || b.right < 0f || b.left > size.width) continue
            if (opening == 0f) hits += Hit(RectF(b), zone, i)
            val dim = solid * mix(mix(.85f, if (chain) .5f + .45f * sizes[n] / h else if (row) .74f else .78f, active), 1f, o * mix(.6f, 1f, active)) * mix(.92f, 1f, active)
            if (opens && i == focused && abs(v - p) < .5f) {
                b.set(mix(b.left, 0f, opening), mix(b.top, 0f, opening), mix(b.right, size.width, opening), mix(b.bottom, size.height, opening))
                top = { slice(slice, b, 1f, (1f - opening * 1.6f).coerceAtLeast(0f), radius * (1f - opening), 1f, art, store, primary, s, text, active) }
            } else {
                if (laid != null) {
                    val a = stacked * solid * (1f - opening)
                    if (pinned && n > 0) { // baş köşeye, soldaki en dıştaki afişin gölgesi düşer
                        val far = abs(v - 1 - pc)
                        val k = if (far <= 1f) 1f else if (far <= 2f) mix(1f, both, far - 1f) else both * (3f - far).coerceAtLeast(0f)
                        laid[0]?.let { shade(it, b, -1, a * k) }
                    }
                    if (!pinned || n > 1) laid.getOrNull(n - 1)?.let { shade(it, b, -1, a) }
                    laid.getOrNull(n + 1)?.let { shade(it, b, 1, a) }
                    if (a > .01f && !(dim > .995f && opaque(slice, store))) block(b, corner, tone.room, a) // karartılmış kart arkasındakini göstermez
                    laid[n] = b
                }
                // Saydam kart arkadaki buğulu zemini içine alıp solar; altına oda rengi serilince yalnızca kararır.
                else if (dim < .995f) block(b, corner, tone.room, solid * (1f - opening))
                slice(slice, b, o, ramp(o, .55f, 1f) * ramp(active, .55f, 1f) * ramp(drop, .8f, 1f), corner, dim * (1f - opening), art, store, primary, s, text, active, mix(dim, solid, .7f) * (1f - opening))
                if (gloss > 0f && i == focused && s.zonePos.targetValue == (zone.ordinal - 1).toFloat()) {
                    val lit = gloss * ramp(o, .5f, 1f) * ramp(active, .5f, 1f) * ramp(drop, .8f, 1f) * (1f - opening)
                    drawIntoCanvas { glass.draw(it.nativeCanvas, b, corner, u, sweep, lit) }
                }
            }
        }
    }

    /**
     * Deste yerleşimi: odaktaki ortada ve önde, komşular iki yandan arkasına saklanır. Geçişin ortasında iki kart
     * yan yana gelir; sıra orada değiştiği için kart ne sıçrar ne de ötekinin içinden geçer.
     * @return görünürlük; üçüncü komşudan sonrası tümüyle arkadadır.
     */
    private fun DrawScope.place(b: RectF, rel: Float, wide: Float, h: Float, slim: Float, low: Float, first: Float, second: Float, mid: Float, y: Float, drop: Float, deck: Float): Float {
        val t = abs(rel)
        val scale = 1f - .12f * t.coerceAtMost(3f)
        val o = (1f - t).coerceAtLeast(0f)
        val w = girth(rel, wide, slim)
        val tall = h * mix(low * scale, 1f, o)
        val c = mid + sway(rel, wide, slim, first, second)
        val top = y + (h - tall) / 2
        b.set(mix(b.left, (c - w / 2) * u, deck), mix(b.top, top * u, deck), mix(b.right, (c + w / 2) * u, deck), mix(b.bottom, (top + tall * drop) * u, deck))
        return mix(1f, (3f - t).coerceIn(0f, 1f), deck)
    }

    /** Destede odaktan [rel] uzaktaki kartın eni. */
    private fun girth(rel: Float, wide: Float, slim: Float): Float {
        val t = abs(rel)
        return mix(slim * (1f - .12f * t.coerceAtMost(3f)), wide, (1f - t).coerceAtLeast(0f))
    }

    /** Destede kartın ortaya uzaklığı. [first], [second]: birinci ve ikinci komşunun odaktakinin kenarından taşan payı. */
    private fun sway(rel: Float, wide: Float, slim: Float, first: Float, second: Float): Float {
        val t = abs(rel)
        val e1 = wide / 2 + first - slim * .88f / 2
        val e2 = wide / 2 + second - slim * .76f / 2
        val half = (slim * .94f + wide) / 4 + GAP / 4
        val bend = 4 * (e1 / 2 - half)
        val off = when {
            t <= 1f -> bend * t * t + (e1 - bend) * t
            t <= 2f -> mix(e1, e2, t - 1)
            else -> mix(e2, e2 - 30f, (t - 2).coerceAtMost(1f))
        }
        return if (rel < 0) -off else off
    }

    /** Görseli tümüyle yerleşmiş dilimin arkasına ayrıca zemin gerekmez. */
    private fun opaque(s: Slice, store: SliceStore) = s is Slice.Content && store[s.item]?.let { it.bitmap != null && it.solid } == true

    /**
     * Öndeki kartın gölgesi yalnızca arkadaki kartın üstüne düşer ve onun köşelerini izler; zemine taşmaz.
     * Kartlar ayrıldıkça söner, sıra değişirken kaybolup belirmez.
     */
    private fun DrawScope.shade(behind: RectF, front: RectF, side: Int, a: Float) {
        val edge = if (side < 0) front.left else front.right
        val over = if (side < 0) behind.right - edge else edge - behind.left
        val k = a * ramp(over, 0f, 28 * u)
        if (k < .01f) return
        val g = 34 * u
        shadow.alpha = (k * 255).toInt().coerceIn(0, 255)
        shadowMatrix.setScale(side * g, 1f); shadowMatrix.postTranslate(edge, 0f)
        shadowShader.setLocalMatrix(shadowMatrix)
        shadow.shader = shadowShader
        // Öndekinin yuvarlak köşesinin altı da gölgede kalsın diye kenarın biraz içinden başlar.
        clipRect(min(edge - side * radius, edge + side * g), behind.top, maxOf(edge - side * radius, edge + side * g), behind.bottom) {
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(behind, radius, radius, shadow) }
        }
    }

    private fun DrawScope.slice(
        slice: Slice, b: RectF, o: Float, words: Float, r: Float, a: Float, art: Map<String, AppArt>, store: SliceStore, primary: String?, s: HomeState, wide: Float, active: Float,
        /** Logoların görünürlüğü: kart kararsa da logo parlak kalır */
        ink: Float = a,
    ) {
        if (a < .01f) return
        when (slice) {
            is Slice.Content -> content(slice.item, b, o, words, r, a, art, store, primary, wide, active, ink = ink)
            is Slice.Door -> door(slice.app, b, o, words, r, a, art, store, s, wide, if (config.deck) 20 * u * active else 0f, ink)
            Slice.Ask -> {
                block(b, r, tone.surface, a)
                if (words > .01f) clip(b) {
                    val w = (wide - 48f) * u
                    val t = layout(say("Yarım kalanlar burada açılsın", "Pick up where you left off"), Type.hero, w, 2)
                    val n = layout(say("Uygulamalarının paylaştığı izleme listesini okumak için izin ver. Tamam tuşuna bas.", "Allow access to the watch list your apps share. Press OK."), Type.body, w, 2)
                    put(n, b.left + 24 * u, b.bottom - 26 * u - n.size.height, Ink.soft, words)
                    put(t, b.left + 24 * u, b.bottom - 38 * u - n.size.height - t.size.height, Ink.text, words)
                }
            }
        }
    }

    private inline fun DrawScope.clip(b: RectF, block: DrawScope.() -> Unit) = clipRect(b.left, b.top, b.right, b.bottom) { block() }

    private fun DrawScope.content(item: ShelfItem, b: RectF, o: Float, words: Float, r: Float, a: Float, art: Map<String, AppArt>, store: SliceStore, primary: String?, wide: Float, active: Float, large: Float = active, ink: Float = a) {
        val image = store[item]
        val loaded = image?.bitmap != null
        if (!loaded || !image!!.solid) block(b, r, (image?.tone?.takeIf { !loaded } ?: tone).surface, if (loaded) beneath(a, image!!.cover) else a)
        if (loaded) drawIntoCanvas { image!!.draw(it.nativeCanvas, b, o, r, a) }
        // Dikey afişi olmayan kapalı dilimde yapımın logosu ya da adı görselin üstünde durur.
        val bare = if (image?.tall == null) (1f - ramp(o, 0f, .35f)) * ramp(active, .6f, 1f) else 0f
        val card = maxOf(ramp(1f - active, .6f, 1f), bare) * ink
        if (card > .01f && !(printed(item) && loaded)) {
            val pad = mix(9f, 14f, large) * u
            val mark = image?.logo
            if (mark != null) {
                val s = min(min(mix(74f, 130f, large) * u, (b.width() - 2 * pad).coerceAtLeast(1f)) / mark.width, mix(26f, 52f, large) * u / mark.height)
                box.set(b.left + pad, b.bottom - pad - mark.height * s, b.left + pad + mark.width * s, b.bottom - pad)
                bitmapPaint.alpha = (card * 255).toInt()
                drawIntoCanvas { it.nativeCanvas.drawBitmap(image.mark(box.width()) ?: mark, null, box, bitmapPaint) }
            } else layout(item.title, Type.label, (if (large < .5f) FILM_W - 18 else CARD_W - 18) * u, 2).let { clip(b) { put(it, b.left + pad, b.bottom - pad - it.size.height, Ink.text, card) } }
        }

        // İlerleme yalnızca açılan dilimde, yazılarla birlikte belirir.
        val pad = mix(10f, 24f, o) * u
        val tall = b.height() > 150 * u
        val bar = b.bottom - (if (tall) mix(12f, 24f, o) else 10f) * u
        if (words > .01f) item.progress?.let { f ->
            val th = mix(3f, 4f, o) * u
            box.set(b.left + pad, bar - th, b.right - pad, bar)
            if (box.width() > 4 * u) {
                block(box, th / 2, Color(0x59FFFFFF), a * words)
                box.right = box.left + box.width() * f
                block(box, th / 2, accent, a * words)
            }
        }
        if (words < .01f) return
        clip(b) {
            val x = b.left + 24 * u
            val inner = (wide - 48f) * u
            val ready = lines.getOrPut(LineKey(item, inner.toInt())) { compose(measurer, item, inner, u, !printed(item) && image?.logo == null) }
            val remain = ready.remain
            val line = ready.line
            val base = (if (item.progress != null) bar - 14 * u else b.bottom - 22 * u)
            var up = base
            if (line != null) put(line, x, base - line.size.height, Ink.text, words * .9f)
            // Açılırken panelin sağ kenarını izler.
            if (remain != null) put(remain, b.right - 24 * u - remain.size.width, base - remain.size.height, Ink.text, words * .72f)
            if (line != null || remain != null) up -= (line ?: remain)!!.size.height + 10 * u

            val logo = image?.logo
            if (logo != null) {
                val s = min(250 * u / logo.width, 84 * u / logo.height)
                box.set(x, up - logo.height * s, x + logo.width * s, up)
                bitmapPaint.alpha = (words * 255).toInt()
                drawIntoCanvas { it.nativeCanvas.drawBitmap(logo, null, box, bitmapPaint) }
            } else if (!printed(item) || !loaded) {
                val t = ready.title ?: layout(item.title, titleStyle(item), inner, 2)
                put(t, x, up - t.size.height, Ink.text, words)
            }
        }
    }

    /** Baş köşe uygulamasının kapısı. [covered]: kapalıyken üstüne binen afişin payının yarısı; simge açıkta kalan yerin ortasında durur. */
    private fun DrawScope.door(app: AppItem, b: RectF, o: Float, words: Float, r: Float, a: Float, art: Map<String, AppArt>, store: SliceStore, s: HomeState, wide: Float, covered: Float, ink: Float) {
        val own = art[app.pkg]
        val shade = own?.let { Tone.of(it.color) } ?: tone
        block(b, r, shade.surface, a)
        // Kapalıyken afişler simgenin arkasında soluk durur, açıldıkça öne çıkar.
        if (s.resume.size > 1) mural?.let { m -> drawIntoCanvas { m.draw(it.nativeCanvas, b, o, r, a * mix(.35f, 1f, o)) } }
        val mark = own?.wordmark
        // Her uygulamada aynı düzen: tek logo, yazısız, sol altta. Radyo ve Tüp'te takımın ikonu; Standart'ta uygulamanın
        // yatay logosu, o yoksa takımın ikonu, o da yoksa kendi afişi.
        val face = if (config.strip || mark == null) mark(app.pkg) else null
        val tall = ramp(b.height() / u, 100f, 200f)
        val grown = o * tall
        val side = b.left / u + mix(mix(12f, 18f, tall), 24f, grown)
        val floor = b.bottom / u - mix(mix(10f, 18f, tall), 24f, grown)
        if (face != null) {
            val size = mix(mix(27f, 40f, tall), 56f, grown)
            clip(b) { print(face, side + (160 - face.left) * size / 96, floor - size / 2, size, Ink.text, 1f, ink) }
        } else if (mark != null) {
            // Tek logo, her durumda sol alt köşede; açılınca biraz büyür.
            val big = o * ramp(b.height() / u, 100f, 200f) // bölüm kapanınca seçili olsa da küçülür
            val w = mix((b.width() / u - 2 * covered / u - 24f).coerceIn(10f, 96f), 168f, big)
            val high = w * u * mark.height / mark.width
            val left = b.left + mix(12f, 23f, big) * u
            val low = b.bottom - mix(mix(8f, 14f, ramp(b.height() / u, 100f, 200f)), 22f, big) * u
            box.set(left, low - high, left + w * u, low)
            bitmapPaint.alpha = (ink * 255).toInt().coerceIn(0, 255)
            clip(b) { drawIntoCanvas { it.nativeCanvas.drawBitmap(mark, null, box, bitmapPaint) } }
        } else if (own != null) {
            val h = mix(mix(27f, 40f, tall), 56f, grown)
            val w = h * 16 / 9
            box.set(side * u, (floor - h) * u, (side + w) * u, floor * u)
            clip(b) { plate(own, box, min(radius, h * .16f * u), ink, box.centerX(), h * u) }
        }
    }

    // ---- Uygulamalar ----

    private class TilePaint(art: AppArt) {
        val shader = BitmapShader(art.tile, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val banner = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val bannerShader = BitmapShader(art.banner, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val cover = art.cover?.let { SliceArt(it, null, Focal(.5f), Tone.Neutral, ready = true) }
        val matrix = Matrix()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).also { it.shader = shader }
    }

    /** @param cx, size simgenin merkezi ve boyu; zemin kenar pikselinden sürdüğü için kutu ne kadar geniş olursa olsun dikiş görünmez. */
    private fun DrawScope.tile(art: AppArt, b: RectF, r: Float, a: Float, cx: Float = b.centerX(), size: Float = b.height()) {
        val t = tiles.getOrPut(art) { TilePaint(art) }
        val s = size / art.tile.width
        t.matrix.setScale(s, s)
        t.matrix.postTranslate(cx - size / 2, b.centerY() - size / 2)
        t.shader.setLocalMatrix(t.matrix)
        t.paint.shader = t.shader
        t.paint.alpha = (a * 255).toInt().coerceIn(0, 255)
        drawIntoCanvas { it.nativeCanvas.drawRoundRect(b, r, r, t.paint) }
    }

    /** Geniş afiş; kutu afişten genişse kenar pikselleri sürer, şerit ve renk geçişleri dikişsiz uzar. */
    private fun DrawScope.plate(art: AppArt, b: RectF, r: Float, a: Float, cx: Float, h: Float) {
        val t = tiles.getOrPut(art) { TilePaint(art) }
        val w = h * art.banner.width / art.banner.height
        val l = cx - w / 2
        val y = b.centerY() - h / 2
        val s = h / art.banner.height
        t.matrix.setScale(s, s)
        t.matrix.postTranslate(l, y)
        t.bannerShader.setLocalMatrix(t.matrix)
        t.banner.shader = t.bannerShader
        t.banner.alpha = (a * 255).toInt().coerceIn(0, 255)
        drawIntoCanvas { it.nativeCanvas.drawRoundRect(b, r, r, t.banner) }
    }

    /** Kadran ve Tüp ile aynı cam: odanın tonunda, üstü daha dolu, altı odaya karışır. */
    private fun DrawScope.sheet(b: RectF, a: Float) {
        val panel = lerp(tone.surface, Color.White, .16f)
        drawRoundRect(Brush.verticalGradient(listOf(panel.copy(alpha = .50f), panel.copy(alpha = .26f)), b.top, b.bottom), Offset(b.left, b.top), Size(b.width(), b.height()), CornerRadius(radius, radius), alpha = a.coerceIn(0f, 1f))
    }

    private fun DrawScope.grid(s: HomeState, y: Float, h: Float, th: Float, tag: Float, sag: Float, air: Float, active: Float, width: Float, rows: Int, seen: Int, art: Map<String, AppArt>, lock: VectorPainter, show: Float, opening: Float) {
        val cols = s.columns
        if (s.apps.isEmpty()) return
        val row = s.rowPos.value
        // Satırlar hep tam görünür; odağın altında bir satır daha varsa o da gözükür.
        val scroll = mix(row, (row - (seen - 2).coerceAtLeast(0)).coerceIn(0f, (rows - seen).coerceAtLeast(0).toFloat()), active)
        val left = LEAD + PAD
        val w = (width - left * 2 - GAP * (cols - 1)) / cols // yerler sabittir; odak komşuları itmez
        val pitch = th + tag + GAP + air
        val live = ramp(active, .35f, 1f)
        val quiet = show * (1f - opening)
        sheet(RectF(LEAD * u, y * u, (width - LEAD) * u, (y + h) * u), quiet)
        clipRect(LEAD * u, (y + PAD - 7f) * u, (width - LEAD) * u, (y + h - PAD - sag + 7f) * u) {
            for (r in floor(scroll).toInt().coerceAtLeast(0)..min(rows - 1, ceil(scroll + h / pitch).toInt())) {
                val ry = y + PAD + (r - scroll) * pitch
                if (ry > y + h || ry + th + tag < y) continue
                val on = near(r, row) * ramp(active, .3f, 1f)
                for (c in 0 until cols) {
                    val i = r * cols + c
                    val app = s.apps.getOrNull(i) ?: break
                    val o = near(c, s.colPos.value) * on
                    val x = left + c * (w + GAP)
                    val b = RectF(x * u, ry * u, (x + w) * u, (ry + th) * u)
                    if (opening == 0f) hits += Hit(RectF(b), Zone.APPS, i)
                    if (opening > 0f && s.zone == Zone.APPS && i == s.appAt) { expand(app, art[app.pkg], b, opening); continue }
                    if (flat(app)) face(app, b, o, live, quiet, s, lock, tag)
                    else appTile(app, art[app.pkg], b, o, quiet * mix(.9f, mix(.8f, 1f, o), active), s, lock)
                    if (tag > 0f && !(flat(app) && mark(app.pkg) == null)) { // adı zaten yazan ikonsuz uygulamada yinelenmez
                        val t = layout(app.label, Type.label, w * u)
                        put(t, b.centerX() - t.size.width / 2f, b.bottom + 4 * u, Ink.text, quiet * ramp(active, .5f, 1f) * mix(.6f, 1f, o))
                    }
                }
            }
        }
    }

    /** Seçilen döşeme tam ekrana açılır. */
    private fun DrawScope.expand(app: AppItem, a: AppArt?, b: RectF, opening: Float) {
        val high = b.height(); val cx0 = b.centerX(); val cy0 = b.centerY()
        b.set(mix(b.left, 0f, opening), mix(b.top, 0f, opening), mix(b.right, size.width, opening), mix(b.bottom, size.height, opening))
        val r = radius * (1 - opening)
        top = {
            if (flat(app)) {
                block(b, r, lerp(lerp(tone.surface, Color.White, .16f), tone.room, opening), 1f)
                val cx = mix(cx0, size.width / 2, opening); val cy = mix(cy0, size.height / 2, opening)
                val f = mark(app.pkg)
                if (f != null) print(f, cx / u, cy / u, mix(44f, 120f, opening), Ink.text, 1f, 1f)
                else layout(app.label, Type.hero, 500 * u).let { put(it, cx - it.size.width / 2f, cy - it.size.height / 2f, Ink.text, opening) }
            } else if (a != null) plate(a, b, r, 1f, mix(cx0, size.width / 2, opening), mix(high, 150 * u, opening))
        }
    }

    /** Panele basılı Suare ikonu; ikonu yoksa adı. Seçilen renklenir ve altında lambası yanar. */
    private fun DrawScope.face(app: AppItem, b: RectF, o: Float, live: Float, quiet: Float, s: HomeState, lock: VectorPainter, tag: Float) {
        val cx = b.centerX() / u; val cy = b.centerY() / u - 3f * live - if (s.moving == app.pkg) 5f else 0f
        val a = quiet * mix(1f, mix(.62f, 1f, o), live)
        val f = mark(app.pkg)
        val base = min(40f, b.height() / u * .62f)
        if (f != null) print(f, cx, cy, base * mix(1f, mix(.95f, 1.12f, o), live), Ink.text, mix(1f, o, live), a)
        else layout(app.label, Type.label.copy(textAlign = TextAlign.Center), b.width() - 12 * u, 2).let { put(it, cx * u - it.size.width / 2f, (cy + tag / 2) * u - it.size.height / 2f, Ink.text, a) }
        if (o > .01f) {
            box.set(b.centerX() - 11 * u, b.bottom - 5 * u, b.centerX() + 11 * u, b.bottom - 2 * u)
            block(box, 1.5f * u, f?.let(::vivid) ?: tone.accent, quiet * o)
        }
        if (app.pkg in config.locked) icon(lock, b.right - 16 * u, b.top + 5 * u, 10 * u, Ink.text, a)
    }

    // ---- Işık ----

    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Işık yalnızca saydamlık olarak bir kez pişer; rengini çizilirken boyadan alır, kenarları kendiliğinden yumuşaktır. */
    private fun bakeLight(w: Int, h: Int, at: (Float, Float) -> Float): android.graphics.Bitmap {
        val px = IntArray(w * h) { k -> (at((k % w + .5f) / w * 2 - 1, (k / w + .5f) / h).coerceIn(0f, 1f) * 255).toInt() shl 24 }
        return android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888).extractAlpha()
    }
    private val pool = bakeLight(96, 96) { x, y -> (1f - ramp(kotlin.math.hypot(x, y * 2 - 1), 0f, .98f)).pow(1.4f) }

    // ---- Kadran ----

    private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Uygulamanın ikonu; görseli henüz yüklenmediyse takımdaki hâli. */
    private fun mark(pkg: String): FaceArt? = icons[pkg].let { if (it == null) FaceArt.of(pkg) else it.face }

    /** Standart düzende kutusuz, cama basılı mı çizilir? */
    private fun flat(app: AppItem) = icons[app.pkg]?.boxed?.not() ?: config.faces

    private val fades = arrayOfNulls<android.graphics.ColorMatrixColorFilter>(9)
    /** Hazır görsel de seçilmeden önce grileşir; basamaklar bir kez kurulur. */
    private fun fade(color: Float): android.graphics.ColorMatrixColorFilter? {
        val i = (color * 8).roundToInt().coerceIn(0, 8)
        if (i == 8) return null
        return fades[i] ?: android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(i / 8f) }).also { fades[i] = it }
    }

    /** Basılı ikon: [size] simgenin boyudur (panelin 96/180'i). [color] tek renkli parçanın kendi renginde görünme payı. */
    private fun DrawScope.print(f: FaceArt, cx: Float, cy: Float, size: Float, ink: Color, color: Float, a: Float) {
        val h = size * 180 / 96; val w = h * 16 / 9
        box.set((cx - w / 2) * u, (cy - h / 2) * u, (cx + w / 2) * u, (cy + h / 2) * u)
        if (f.picture != null) {
            bitmapPaint.alpha = (a * 255).toInt().coerceIn(0, 255)
            bitmapPaint.colorFilter = fade(color)
            drawIntoCanvas { it.nativeCanvas.drawBitmap(f.picture, null, box, bitmapPaint) }
            bitmapPaint.colorFilter = null
            return
        }
        drawIntoCanvas {
            dialPaint.color = ink.toArgb(); dialPaint.alpha = (a * 255).toInt().coerceIn(0, 255)
            it.nativeCanvas.drawBitmap(f.ink, null, box, dialPaint)
            dialPaint.color = lerp(ink, vivid(f), color).toArgb(); dialPaint.alpha = (a * mix(.6f, 1f, color) * 255).toInt().coerceIn(0, 255)
            it.nativeCanvas.drawBitmap(f.hue, null, box, dialPaint)
        }
    }

    /** İkonun rengi koyu odada okunacak kadar açılır (Disney+ laciverti, HBO moru). */
    private fun vivid(f: FaceArt) = Color(f.accent).let { if (it.luminance() < .13f) lerp(it, Color.White, .28f) else it }

    private fun DrawScope.bar(x: Float, y0: Float, y1: Float, w: Float, c: Color, a: Float) {
        box.set((x - w / 2) * u, y0 * u, (x + w / 2) * u, y1 * u)
        block(box, 0f, c, a)
    }

    /** Kapalı satırda [c]. ikonun yeri; standart düzenin sütunlarıyla aynıdır. */
    private fun resting(c: Int, width: Float): Float {
        val w = (width - (LEAD + PAD) * 2 - GAP * (config.columns - 1)) / config.columns
        return LEAD + PAD + c * (w + GAP) + w / 2
    }

    /** Birden çok sıra varsa hangisinde olunduğunu gösteren küçük noktalar */
    private fun DrawScope.bands(n: Int, cols: Int, row: Float, x: Float, mid: Float, a: Float) {
        val rows = (n + cols - 1) / cols
        if (rows > 1) for (r in 0 until rows) drawCircle(Ink.text, 2f * u, Offset(x * u, (mid + (r - (rows - 1) / 2f) * 9f) * u), a * mix(.3f, .95f, near(r, row)))
    }

    /**
     * Bölüm bir radyonun ön yüzüdür: ikonlar panele basılıdır, altlarında skala vardır. Gezmek istasyon aramaktır;
     * iğne kayar, düğme onunla döner. Panelde aynı anda tek renk yanar: seçilen uygulamanınki.
     */
    private fun DrawScope.dial(s: HomeState, y: Float, h: Float, active: Float, width: Float, art: Map<String, AppArt>, store: SliceStore, lock: VectorPainter, primary: String?, show: Float, opening: Float) {
        val n = s.apps.size
        if (n == 0) return
        val p = s.colPos.value
        val row = s.rowPos.value
        val cols = min(n, s.columns)
        val line = Math.round(row)
        val live = ramp(active, .35f, 1f)
        val quiet = show * (1f - opening)
        val cardOn = s.cardOn.value
        // Cihazın kendi rengi yoktur: gövdesi odanın tonunda yarı saydam cam, camı odanın karanlığı
        val panel = lerp(tone.surface, Color.White, .16f)
        val ink = Ink.text
        val room = width - LEAD * 2
        val high = mix(DIAL_REST, DIAL_Y + DIAL_H, active)
        val strip = mix(DIAL_REST, DIAL_H, active)
        val face = y + h - high
        val y0 = y + h - strip // ikonların ve skalanın şeridi, hep cihazın altında
        val at = (line * s.columns + Math.round(p)).coerceIn(0, n - 1)
        val near = near(at % s.columns, p) * near(at / s.columns, row)
        val signal = mark(s.apps[at].pkg)?.let { vivid(it) } ?: tone.accent
        // Yapımlarda gezerken iğne, istasyonla sonraki istasyon arasındaki küçük frekanslarda ilerler: her yapımın bir çentiği vardır
        val stops = s.shows[s.apps[at].pkg].orEmpty().size
        val gap = if (at % s.columns == s.columns - 1) .5f else 1f
        val needle = p + (s.cardPos.value + 1f) / (stops + 1) * gap * if (stops > 0) cardOn else 0f

        // Panel
        val b = RectF(LEAD * u, face * u, (LEAD + room) * u, (y + h) * u)
        val r = radius
        // Üstü daha dolu, altı odaya karışır
        sheet(b, quiet)

        // Düğme: iki daire, bir işaret; yalnızca bölüm açıkken
        val knobOn = quiet * live
        val knob = mix(48f, KNOB, active)
        val kx = LEAD + room - 22f - KNOB / 2; val ky = y0 + strip / 2
        drawCircle(tone.room.copy(alpha = .8f), (knob / 2 + 1.5f) * u, Offset(kx * u, (ky + 1.5f) * u), knobOn)
        drawCircle(lerp(tone.surface, Color.White, .14f), knob / 2 * u, Offset(kx * u, ky * u), knobOn)
        val turn = Math.toRadians(-130.0 + 260.0 * (row * s.columns + needle).coerceAtMost(n - 1f) / (n - 1).coerceAtLeast(1) - 90.0)
        drawCircle(lerp(ink, signal, live), mix(2.2f, 3.6f, active) * u, Offset((kx + kotlin.math.cos(turn).toFloat() * knob * .36f) * u, (ky + kotlin.math.sin(turn).toFloat() * knob * .36f) * u), knobOn)

        // Skala ve istasyonlar, düğmenin solundaki pencerede
        val x0 = LEAD + 14f; val x1 = LEAD + room - KNOB - 44f
        val fits = (x1 - x0) / DIAL_PITCH
        val scroll = (p - floor(fits / 2)).coerceIn(0f, (cols - fits).coerceAtLeast(0f))
        fun station(v: Float) = x0 + (v - scroll + .5f) * DIAL_PITCH
        val iconY = y0 + mix(strip / 2, 43f, active)
        val scale = y0 + 82f
        val xr = mix(LEAD + room, x1, active)
        clipRect(x0 * u, b.top, xr * u, b.bottom) {
            fun tick(v: Float, major: Boolean, a: Float) {
                val x = station(v)
                if (x < x0 || x > x1) return
                val clear = ramp(abs(x - station(needle)), 1.5f, 4f) // iğnenin altından çentik görünmesin
                bar(x, scale, scale + if (major) 15f else 8f, if (major) 1.5f else 1f, ink, quiet * live * clear * a * if (major) .8f else .38f)
            }
            if (live > .01f) {
                for (t in 0..(cols * 6)) {
                    val v = t / 6f - .5f
                    val tuned = stops > 0 && v > at % s.columns + .01f && v < at % s.columns + gap - .01f
                    tick(v, (t - 3).mod(6) == 0, if (tuned) 1f - cardOn else 1f)
                }
                if (cardOn > .01f) for (k in 1..stops) tick(at % s.columns + k * gap / (stops + 1), false, cardOn * 1.5f)
            }
            for (i in 0 until n) {
                val c = i % s.columns
                val here = near(i / s.columns, row)
                if (here < .01f) continue
                val shift = (i / s.columns - row) * BAND
                val x = mix(resting(c, width), station(c.toFloat()), active)
                val more = if (c < config.columns) 1f else ramp(active, .5f, 1f) // kapalı satıra sığmayanlar açılınca belirir
                if (x < x0 - DIAL_PITCH || x > xr + DIAL_PITCH) continue
                val app = s.apps[i]
                val o = near(c, p) * here * live
                val edge = ramp(x - x0, 0f, DIAL_PITCH * .45f) * ramp(xr - x, 0f, DIAL_PITCH * .45f)
                val lift = if (s.moving == app.pkg) -6f else 0f
                if (opening == 0f && here > .5f) hits += Hit(RectF((x - DIAL_PITCH / 2) * u, b.top, (x + DIAL_PITCH / 2) * u, b.bottom), Zone.APPS, i)
                val a = quiet * here * more * edge * mix(1f, mix(.62f, 1f, o), live)
                val f = mark(app.pkg)
                if (f != null) print(f, x, iconY + shift + lift, mix(40f, mix(38f, 46f, o), live), ink, mix(1f, o, live), a)
                else {
                    val t = layout(app.label, Type.label, (DIAL_PITCH - 10f) * u, 2)
                    put(t, x * u - t.size.width / 2f, (iconY + shift + lift) * u - t.size.height / 2f, ink, a)
                }
                if (app.pkg in config.locked) icon(lock, (x + 28f) * u, (iconY - 24f) * u, 10 * u, ink, a)
                if (o > .5f && !s.shows[app.pkg].isNullOrEmpty()) { // yapımı olmayanın adı pencerede yazar
                    val t = layout(app.label, Type.label, 150 * u)
                    val tx = (x * u - t.size.width / 2f).coerceIn(x0 * u, (x1 * u - t.size.width).coerceAtLeast(x0 * u))
                    put(t, tx, (scale + 24f) * u, ink, ramp(o, .7f, 1f) * quiet * .9f * (1f - cardOn))
                }
            }
            if (live > .01f) bar(station(needle), scale - 5f, scale + 21f, 2.5f, signal, quiet * live)
        }
        bands(n, s.columns, row, (x1 + kx - KNOB / 2) / 2, iconY, quiet * live)
        if (opening > 0f && s.zone == Zone.APPS && s.cardAt < 0) {
            b.set(mix(b.left, 0f, opening), mix(b.top, 0f, opening), mix(b.right, size.width, opening), mix(b.bottom, size.height, opening))
            val f = mark(s.apps[s.appAt].pkg); val fromX = station(p); val label = s.apps[s.appAt].label
            top = {
                block(b, r * (1 - opening), lerp(panel.copy(alpha = .5f), tone.room, opening), 1f)
                val cx = mix(fromX, size.width / u / 2, opening); val cy = mix(iconY, size.height / u / 2, opening)
                if (f != null) print(f, cx, cy, mix(46f, 120f, opening), ink, 1f, 1f)
                else layout(label, Type.hero, 500 * u).let { put(it, cx * u - it.size.width / 2f, cy * u - it.size.height / 2f, ink, opening) }
            }
        }

        // Pencere: seçili istasyonun yayını; yayını yoksa ikonu ve adı
        val on = ramp(active, .08f, .55f) * quiet
        val lit = ramp(near, .55f, 1f) * ramp(active, .2f, .9f) * quiet
        val glass = (high - strip - BEZEL + 2f).coerceAtMost(GLASS) // panelle birlikte perde gibi açılır
        if ((on < .01f || glass < 14f) && opening == 0f) return
        val wx = LEAD + BEZEL; val wy = face + BEZEL; val ww = room - BEZEL * 2
        box.set(wx * u, wy * u, (wx + ww) * u, (wy + glass) * u)
        block(box, (r - BEZEL * .5f * u).coerceAtLeast(min(r, 4 * u)), lerp(tone.room, Color.Black, .3f), on * .62f)
        val app = s.apps[at]
        val items = s.shows[app.pkg].orEmpty()
        if (items.isEmpty()) {
            val f = mark(app.pkg)
            val t = layout(app.label, Type.hero, 480 * u)
            val mid = wy + GLASS / 2
            var x = wx + 32f
            clipRect(wx * u, wy * u, (wx + ww) * u, (wy + glass) * u) {
            if (f != null) {
                val k = 92f / 96 // 320'lik tuvalden dp'ye
                print(f, x + (160f - f.left) * k, mid, 92f, ink, 1f, lit)
                x += (f.right - f.left) * k + 28f
            }
            put(t, x * u, mid * u - t.size.height / 2f, ink, lit)
            }
            return
        }
        val gx = wx + 5f; val gw = ww - 10f; val gy = wy + 5f; val gh = GLASS - 10f
        val w = (gw - SEAM * 2) / 3; val step = w + SEAM
        val roll = s.cardPos.value.coerceAtMost((items.size - 3f).coerceAtLeast(0f))
        val round = min(r, 3 * u)
        clipRect(gx * u, gy * u, (gx + gw) * u, (wy + glass - 5f) * u) {
            for (k in items.indices) {
                val x = gx + (k - roll) * step
                if (x > gx + gw || x + w < gx) continue
                val o = near(k, s.cardPos.value) * cardOn
                val c = RectF(x * u, gy * u, (x + w) * u, (gy + gh) * u)
                if (opening == 0f) hits += Hit(RectF(c), Zone.APPS, CARD_HIT + k)
                if (opening > 0f && s.cardAt == k) {
                    c.set(mix(c.left, 0f, opening), mix(c.top, 0f, opening), mix(c.right, size.width, opening), mix(c.bottom, size.height, opening))
                    top = { content(items[k], c, 0f, 0f, round * (1 - opening), 1f, art, store, primary, w, 0f, .8f) }
                    continue
                }
                content(items[k], c, 0f, 0f, round, lit * mix(mix(1f, .38f, cardOn), 1f, o), art, store, primary, w, 0f, .8f)
            }
            // İğnenin penceredeki eşi: seçili karenin altında kayar
            if (cardOn > .01f) {
                val x = gx + (s.cardPos.value - roll) * step
                box.set(x * u, (gy + gh - 3f) * u, (x + w) * u, (gy + gh) * u)
                block(box, 0f, signal, cardOn * on)
            }
        }
        s.cards.getOrNull(s.cardAt)?.let { c ->
            val t = layout(listOfNotNull(c.title, c.subtitle?.takeIf { it.isNotBlank() && it != c.title }, c.remainingMinutes?.takeIf { c.resume }?.let { say("$it dk kaldı", "$it min left") }).joinToString("  ·  "), Type.label, (x1 - x0 - 20f) * u)
            val tx = (station(needle) * u - t.size.width / 2f).coerceIn(x0 * u, (x1 * u - t.size.width).coerceAtLeast(x0 * u)) // yazı iğneyi izler
            put(t, tx, (scale + 24f) * u, ink, cardOn * on)
        }
    }

    // ---- Tüp ----

    /** Kenarları hafif dışa kavisli, köşeleri yumuşak eski ekran biçimi */
    private fun android.graphics.Path.bulge(l: Float, t: Float, w: Float, h: Float, r: Float, e: Float) {
        val x = l + w; val y = t + h; val k = e * .55f; val m = e * 1.3f
        moveTo(l + r, t + e)
        quadTo(l + w / 2, t - e, x - r, t + e)
        quadTo(x - k, t + m, x - e, t + r)
        quadTo(x + e, t + h / 2, x - e, y - r)
        quadTo(x - k, y - m, x - r, y - e)
        quadTo(l + w / 2, y + e, l + r, y - e)
        quadTo(l + k, y - m, l + e, y - r)
        quadTo(l - e, t + h / 2, l + e, t + r)
        quadTo(l + k, t + m, l + r, t + e)
        close()
    }
    private var rimScale = 0f
    /** Gövde: ortası cam biçiminde açık. Görüntünün köşelerini bu örter, kırpma gerekmez. */
    private val rim = android.graphics.Path()
    /** Camın biçimi, kenarı gövdenin altında kalacak kadar geniş: hareket eden görüntü köşelerden taşmaz */
    private val pane = android.graphics.Path()
    private val vignette = bakeLight(192, 108) { x, y ->
        val v = y * 2 - 1
        // Köşede kesilir ki gövdenin dışına taşmasın (birim: camın yarı yüksekliği)
        val cx = (abs(x) * 16 / 9 - (16f / 9 - .14f)).coerceAtLeast(0f); val cy = (abs(v) - .86f).coerceAtLeast(0f)
        .62f * ramp(1f - (1f - x * x) * (1f - v * v), .35f, 1f) * (1f - ramp(kotlin.math.hypot(cx, cy), .125f, .15f))
    }

    private val snowShader by lazy {
        val dice = java.util.Random(7); val n = 256
        val px = IntArray(n * n) { val v = dice.nextFloat(); ((v * v * v * 255).toInt() shl 24) or 0xFFFFFF }
        BitmapShader(android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val snowPaint = Paint().apply { isFilterBitmap = false }
    private val snowMatrix = Matrix()

    /** Anten karı: tek doku, her karede başka yerinden okunur. */
    private fun DrawScope.snow(b: RectF, r: Float, frame: Int, a: Float) {
        snowMatrix.setScale(1.7f * u, 1.15f * u) // taneler tarama çizgisi gibi yatık
        snowMatrix.postTranslate(b.left + (frame * 7919 % 256) * 1.7f * u, b.top + (frame * 4481 % 256) * 1.15f * u)
        snowShader.setLocalMatrix(snowMatrix)
        snowPaint.shader = snowShader
        snowPaint.alpha = (a * 255).toInt().coerceIn(0, 255)
        drawIntoCanvas { it.nativeCanvas.drawRoundRect(b, r, r, snowPaint) }
    }

    /**
     * Bölüm bir televizyondur: ortada tek ekran, altında kanal tuşları. Görüntü [HomeState.tune] ile çizgiye kapanır ve
     * çizgiden açılır; ekrandaki kanal [HomeState.airing], ışığı yanan tuş ise odaktaki uygulamadır.
     */
    private fun DrawScope.tube(s: HomeState, y: Float, h: Float, active: Float, width: Float, art: Map<String, AppArt>, store: SliceStore, lock: VectorPainter, primary: String?, show: Float, opening: Float) {
        val n = s.apps.size
        if (n == 0) return
        val p = s.colPos.value
        val row = s.rowPos.value
        val cols = min(n, s.columns)
        val line = Math.round(row)
        val live = ramp(active, .35f, 1f)
        val quiet = show * (1f - opening)
        val cardOn = s.cardOn.value
        val ink = Ink.text
        val panel = lerp(tone.surface, Color.White, .16f)
        val room = width - LEAD * 2
        val strip = mix(DIAL_REST, KEYS_H, active)
        val y0 = y + h - strip
        val at = (line * s.columns + Math.round(p)).coerceIn(0, n - 1)
        val app = s.apps[at]
        val signal = mark(app.pkg)?.let { vivid(it) } ?: tone.accent

        // Tuş şeridi
        val b = RectF(LEAD * u, y0 * u, (LEAD + room) * u, (y + h) * u)
        sheet(b, quiet)
        val fits = room / TUBE_PITCH
        val scroll = (p - floor(fits / 2)).coerceIn(0f, (cols - fits).coerceAtLeast(0f))
        val lead = LEAD + ((fits - cols) / 2).coerceAtLeast(0f) * TUBE_PITCH * live // az uygulama varsa tuşlar ekranın altında ortalanır
        fun key(v: Float) = lead + (v - scroll + .5f) * TUBE_PITCH
        val iconY = y0 + mix(strip / 2, 28f, active)
        clipRect(b.left, b.top - 8 * u, b.right, b.bottom) {
            for (i in 0 until n) {
                val c = i % s.columns
                val here = near(i / s.columns, row)
                if (here < .01f) continue
                val shift = (i / s.columns - row) * BAND
                val x = mix(resting(c, width), key(c.toFloat()), active)
                val more = if (c < config.columns) 1f else ramp(active, .5f, 1f)
                if (x < LEAD - TUBE_PITCH || x > LEAD + room + TUBE_PITCH) continue
                val it = s.apps[i]
                val o = near(c, p) * here * live
                val edge = ramp(x - LEAD, 0f, TUBE_PITCH * .45f) * ramp(LEAD + room - x, 0f, TUBE_PITCH * .45f)
                val lift = if (s.moving == it.pkg) -6f else 0f
                if (opening == 0f && here > .5f) hits += Hit(RectF((x - TUBE_PITCH / 2) * u, b.top, (x + TUBE_PITCH / 2) * u, b.bottom), Zone.APPS, i)
                if (c > 0) bar(x - TUBE_PITCH / 2, y0 + 16f, y + h - 16f, 1f, ink, quiet * live * edge * .12f)
                val a = quiet * here * more * edge * mix(1f, mix(.62f, 1f, o), live)
                val f = mark(it.pkg)
                if (f != null) print(f, x, iconY + shift + lift, mix(40f, mix(32f, 38f, o), live), ink, mix(1f, o, live), a)
                else {
                    val t = layout(it.label, Type.label.copy(textAlign = TextAlign.Center), (TUBE_PITCH - 14f) * u, 2)
                    put(t, x * u - t.size.width / 2f, (iconY + shift + lift) * u - t.size.height / 2f, ink, a)
                }
                if (it.pkg in config.locked) icon(lock, (x + 28f) * u, (y0 + 7f) * u, 10 * u, ink, a)
            }
            bands(n, s.columns, row, LEAD + room - 7f, y0 + strip / 2, quiet * live)
            if (live > .01f) { // seçili tuşun lambası
                box.set((key(p) - 11f) * u, (y + h - 10f) * u, (key(p) + 11f) * u, (y + h - 7f) * u)
                block(box, 1.5f * u, signal, quiet * live * mix(1f, .45f, cardOn))
            }
        }

        // Ekran, tuşların arkasından yükselir
        val on = ramp(active, .08f, .4f) * quiet
        if (on < .01f && opening == 0f) return
        val sx = LEAD + (room - SET_W) / 2
        val gx = sx + RIM; val gy = y + RIM
        val t = s.tune.value
        val wide = ramp(t, 0f, LINE); val tall = ramp(t, LINE, 1f)
        val floor = mix(y0, y0 - 10f, live)

        // Işığı odaya vurur
        val glow = on * live * mix(.12f, 1f, tall) * mix(.34f, .5f, cardOn)
        if (glow > .01f) drawIntoCanvas {
            lightPaint.color = tone.accent.toArgb()
            lightPaint.alpha = (glow * 255).toInt()
            val cx = LEAD + room / 2; val cy = gy + TUBE_H / 2
            box.set((cx - SET_W * .95f) * u, (cy - SET_H * .92f) * u, (cx + SET_W * .95f) * u, (cy + SET_H * .92f) * u)
            it.nativeCanvas.drawBitmap(pool, null, box, lightPaint)
        }

        val airing = s.apps.firstOrNull { it.pkg == s.airing } ?: app
        val items = s.shows[airing.pkg].orEmpty()
        val glass = RectF(gx * u, gy * u, (gx + TUBE_W) * u, (gy + TUBE_H) * u)
        val round = 14 * u
        if (rimScale != u) {
            rimScale = u
            rim.reset(); rim.fillType = android.graphics.Path.FillType.EVEN_ODD
            rim.bulge(0f, 0f, SET_W * u, SET_H * u, 30 * u, 4 * u)
            rim.bulge(RIM * u, RIM * u, TUBE_W * u, TUBE_H * u, 22 * u, 4 * u)
            pane.reset()
            pane.bulge((RIM - 3f) * u, (RIM - 3f) * u, (TUBE_W + 6f) * u, (TUBE_H + 6f) * u, 24 * u, 4 * u)
        }
        clipRect(0f, 0f, size.width, floor * u) {
            val canvas = drawContext.canvas.nativeCanvas
            canvas.save()
            canvas.translate(sx * u, y * u); canvas.clipPath(pane); canvas.translate(-sx * u, -y * u)
            block(glass, round, lerp(tone.room, Color.Black, .55f), on)
            if (wide > .01f) clipRect(glass.left, glass.top, glass.right, glass.bottom) {
                scale(wide, mix(.012f, 1f, tall), Offset(glass.centerX(), glass.centerY())) {
                    if (items.isEmpty()) {
                        val clear = s.signal.value
                        val f = mark(airing.pkg)
                        block(glass, round, lerp(Tone.of(f?.let { Color(it.accent) } ?: art[airing.pkg]?.color ?: tone.surface).surface, Color.Black, .3f), on)
                        if (config.snow > 0) snow(glass, round, s.snow, on * if (config.snow == 1) mix(.5f, .15f, clear) else mix(.95f, .42f, clear))
                        val seen = on * ramp(clear, .2f, 1f)
                        if (seen > .01f) {
                            drawIntoCanvas { // ikonun arkasında kar seyrelir
                                lightPaint.color = 0xFF000000.toInt(); lightPaint.alpha = (seen * .8f * 255).toInt()
                                box.set(glass.centerX() - 165 * u, glass.centerY() - 100 * u, glass.centerX() + 165 * u, glass.centerY() + 100 * u)
                                it.nativeCanvas.drawBitmap(pool, null, box, lightPaint)
                            }
                            if (f != null) print(f, gx + TUBE_W / 2, gy + TUBE_H / 2, 84f, ink, 1f, seen)
                            else layout(airing.label, (if (airing.label.length > 12) Type.heroSmall else Type.hero).copy(textAlign = TextAlign.Center), (TUBE_W - 110f) * u, 2).let { put(it, glass.centerX() - it.size.width / 2f, glass.centerY() - it.size.height / 2f, ink, seen) }
                        }
                    } else for (k in items.indices) {
                        val off = k - s.cardPos.value
                        if (abs(off) >= .999f) continue
                        val c = RectF(glass).apply { offset(off * glass.width(), 0f) }
                        content(items[k], c, 0f, 0f, if (off == 0f) round else 0f, on, art, store, primary, TUBE_W, 0f, 1f)
                    }
                    if (tall < 1f) block(glass, 0f, lerp(signal, Color.White, .75f), on * (1f - tall) * .9f) // çizgi parlar
                }
            }
            canvas.restore()
            if (opening == 0f && s.zone == Zone.APPS) hits += Hit(RectF(glass), Zone.APPS, if (items.isEmpty()) at else CARD_HIT + s.cardAt.coerceAtLeast(0))
            drawIntoCanvas { // camın bombesi
                lightPaint.color = 0xFF000000.toInt()
                lightPaint.alpha = (on * 255).toInt()
                it.nativeCanvas.drawBitmap(vignette, null, glass, lightPaint)
            }
            // Ekrandaki yapımın sırası
            if (cardOn > .01f && items.size > 1) {
                val w = 14f; val step = w + 4f
                val from = gx + (TUBE_W - items.size * step + 4f) / 2
                for (k in items.indices) {
                    box.set((from + k * step) * u, (gy + TUBE_H - 15f) * u, (from + k * step + w) * u, (gy + TUBE_H - 12.5f) * u)
                    block(box, 1.25f * u, ink, on * cardOn * mix(.32f, 1f, near(k, s.cardPos.value)))
                }
            }
            // Gövde
            translate(sx * u, y * u) {
                drawIntoCanvas {
                    fill.color = lerp(tone.room, panel, .5f).toArgb()
                    fill.alpha = (on * 255).toInt()
                    it.nativeCanvas.drawPath(rim, fill)
                }
            }
        }

        // Yanlar: solda kanalın adı, sağda ekrana geçilince yapımın adı
        val side = (room - SET_W) / 2 - 26f
        if (side > 90f) {
            val low = (gy + TUBE_H - 8f) * u
            val name = layout(app.label, Type.title, side * u, 2)
            // Ekranda zaten adı yazıyorsa yanında yinelenmez
            if (mark(app.pkg) != null || !s.shows[app.pkg].isNullOrEmpty()) put(name, LEAD * u, low - name.size.height, ink, on * live * mix(1f, .5f, cardOn))
            s.cards.getOrNull(s.cardAt)?.let { c ->
                val x = (sx + SET_W + 26f) * u
                val more = listOfNotNull(c.subtitle?.takeIf { it.isNotBlank() && it != c.title }, c.remainingMinutes?.takeIf { c.resume }?.let { say("$it dk kaldı", "$it min left") }).joinToString("  ·  ")
                    .takeIf { it.isNotEmpty() }?.let { layout(it, Type.label, side * u, 2) }
                val title = layout(c.title, Type.title, side * u, 3)
                val up = if (more == null) low else low - more.size.height - 5 * u
                if (more != null) put(more, x, low - more.size.height, ink, on * cardOn * .65f)
                put(title, x, up - title.size.height, ink, on * cardOn)
            }
        }

        if (opening > 0f && s.zone == Zone.APPS) {
            val c = RectF(mix(glass.left, 0f, opening), mix(glass.top, 0f, opening), mix(glass.right, size.width, opening), mix(glass.bottom, size.height, opening))
            val r = round * (1 - opening)
            val card = s.cards.getOrNull(s.cardAt)
            val f = mark(app.pkg)
            top = {
                if (card != null) content(card, c, 0f, 0f, r, 1f, art, store, primary, TUBE_W, 0f, 1f)
                else {
                    block(c, r, tone.room, 1f)
                    if (f != null) print(f, c.centerX() / u, c.centerY() / u, mix(92f, 120f, opening), ink, 1f, 1f)
                    else layout(app.label, Type.hero, 500 * u).let { put(it, c.centerX() - it.size.width / 2f, c.centerY() - it.size.height / 2f, ink, 1f) }
                }
            }
        }
    }

    private fun DrawScope.appTile(app: AppItem, a: AppArt?, b: RectF, o: Float, alpha: Float, s: HomeState, lock: VectorPainter) {
        if (alpha < .01f) return
        if (s.moving == app.pkg) b.offset(0f, -5 * u)
        if (a == null) return block(b, radius, tone.surface, alpha)
        val cover = a.cover?.let { tiles.getOrPut(a) { TilePaint(a) }.cover }
        if (cover != null) drawIntoCanvas {
            cover.draw(it.nativeCanvas, b, o, radius, alpha)
        } else {
            b.inset(-3.5f * u * o * 16 / 9, -3.5f * u * o)
            plate(a, b, radius, alpha, b.centerX(), b.height())
        }
        if (app.pkg in config.locked) {
            box.set(b.right - 25 * u, b.top + 5 * u, b.right - 5 * u, b.top + 25 * u)
            block(box, 10 * u, Color(0xB3000000), alpha)
            icon(lock, box.left + 4 * u, box.top + 4 * u, 12 * u, Ink.text, alpha)
        }
    }

    // ---- Üst çubuk ----

    fun topBar(d: DrawScope, labels: List<String>, icons: List<VectorPainter>, pos: Float, on: Float, time: String, ampm: String?, date: Pair<String, String>?, temp: String?, weather: VectorPainter?, side: Float, a: Float) = with(d) {
        val mid = 38 * u
        val far = (size.width / u - PANEL_W * side) * u
        fun name(i: Int) = layout(labels[i], Type.head, 220 * u)
        fun wide(i: Int) = mix(36 * u, 36 * u + name(i).size.width + 9 * u, near(i, pos) * on)
        // Düğmeler hep sağ köşede durur; sağa alınanlar onların soluna yerleşir, bir düğme açılınca yer verir.
        val t = layout(time, Type.time, 300 * u)
        val mark = ampm?.let { layout(it, Type.label, 60 * u) }
        val day = date?.let { layout(it.first, Type.label, 300 * u) }
        val full = date?.let { layout(it.second, Type.label, 300 * u) }
        val degrees = if (temp != null && weather != null) layout(temp, Type.body, 100 * u) else null
        val dates = maxOf(day?.size?.width ?: 0, full?.size?.width ?: 0)
        // Her parça kendi seçilen yanında durur; aynı yandakiler hep saat, tarih, hava sırasındadır.
        fun group(right: Boolean, x0: Float, draw: Boolean): Float {
            var x = x0
            if (config.clockRight == right) {
                if (draw) put(t, x, mid - t.size.height / 2f, Ink.text, a)
                x += t.size.width
                if (mark != null) {
                    if (draw) put(mark, x + 5 * u, mid - t.size.height / 2f + t.firstBaseline - mark.firstBaseline, Ink.text, a * .7f)
                    x += 5 * u + mark.size.width
                }
            }
            if (day != null && full != null && config.dateOnRight == right) {
                if (x > x0) x += 14 * u
                if (draw) {
                    put(day, x, mid - day.size.height + 1 * u, Ink.text, a * .95f)
                    put(full, x, mid, Ink.text, a * .55f)
                }
                x += dates
            }
            if (degrees != null && config.weatherOnRight == right) {
                if (x > x0) x += 22 * u
                if (draw) {
                    icon(weather!!, x, mid - 11 * u, 22 * u, Ink.text, a * .9f)
                    put(degrees, x + 28 * u, mid - degrees.size.height / 2f + 1 * u, Ink.text, a * .8f)
                }
                x += 28 * u + degrees.size.width
            }
            return x
        }
        group(false, LEAD * u, true)
        val edge = far - (LEAD - 2) * u - labels.indices.sumOf { (wide(it) + GAP * u).toDouble() }.toFloat()
        group(true, edge - group(true, 0f, false), true)
        // Düğmeler de aynı kurala uyar: odaklanan açılır.
        var right = far - (LEAD - 18) * u // simge de açılan ad da aynı kenarda biter
        for (i in labels.indices.reversed()) {
            val o = near(i, pos) * on
            val text = name(i)
            val w = wide(i)
            box.set(right - w, mid - 18 * u, right, mid + 18 * u)
            hits += Hit(RectF(box), Zone.TOP, i)
            // Odak bir zemin değil ışıktır: simge parlar, adı yanında açılır.
            icon(icons[i], box.left + 7 * u, mid - 11 * u, 22 * u, Ink.text, a * mix(.6f, 1f, o))
            if (o > .5f) clip(RectF(box)) { put(text, box.left + 36 * u, mid - text.size.height / 2f, Ink.text, ramp(o, .5f, 1f) * a) }
            right -= w + GAP * u
        }
    }
}
