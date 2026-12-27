package com.suare.launcher.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.suare.launcher.data.AppItem
import com.suare.launcher.data.Apps
import com.suare.launcher.data.Config
import com.suare.launcher.data.Settings
import com.suare.launcher.data.Shelf
import com.suare.launcher.data.ShelfItem
import com.suare.launcher.data.SortMode
import com.suare.launcher.system.Sys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface Overlay {
    data object None : Overlay
    data class Panel(val page: Page = Page.ROOT) : Overlay
    data class AppMenu(val app: AppItem) : Overlay
    data class IconPicker(val app: AppItem) : Overlay
    data class ShelfMenu(val item: ShelfItem) : Overlay
    /** @param setup yeni PIN belirleniyor, doğrulama değil */
    data class Pin(val setup: Boolean = false, val onDone: () -> Unit) : Overlay
    data object Phone : Overlay

    /** Sağdan açılan perdede mi gösteriliyor; ana sahne ona yer açar. */
    val isSide get() = this !is None && this !is Phone
}

/** Kanal değişirken görüntünün beklediği çizgi */
const val LINE = .3f

/** Perdedeki bir dilim. */
sealed interface Slice {
    val key: String
    /** Baş köşedeki uygulamanın kendisi */
    data class Door(val app: AppItem) : Slice { override val key get() = "door" }
    data class Content(val item: ShelfItem) : Slice { override val key get() = item.id }
    /** TV kayıtları izni henüz yok */
    data object Ask : Slice { override val key get() = "ask" }
}

/** Ekranı bölen üç perde ve üst çubuk. */
enum class Zone { TOP, RESUME, APPS, DISCOVER }

/**
 * Ana ekranın odak modeli. Odak, görünüm ağacında değil burada yaşar: bir sayı çifti (bölüm, sıra) ve
 * onları izleyen yaylar. Liste değişse de odak kaybolamaz, basılı tutulan tuş yayın hızını korur.
 */
class HomeState(private val context: Context, private val scope: CoroutineScope) {
    private var overlayState by mutableStateOf<Overlay>(Overlay.None)
    var overlay: Overlay
        get() = overlayState
        set(value) { overlayState = value }
    var ambient by mutableStateOf(false)
    var moving by mutableStateOf<String?>(null)
    var panelUnlocked = false
    var lastInput = System.currentTimeMillis()

    var zone by mutableStateOf(Zone.RESUME)
        private set
    var resume by mutableStateOf<List<Slice>>(emptyList())
    var discover by mutableStateOf<List<Slice>>(emptyList())
    var apps by mutableStateOf<List<AppItem>>(emptyList())
    var topCount by mutableIntStateOf(1)
    var columns by mutableIntStateOf(6)

    var resumeAt by mutableIntStateOf(0); private set
    var discoverAt by mutableIntStateOf(0); private set
    var appAt by mutableIntStateOf(0); private set
    var topAt by mutableIntStateOf(0); private set

    /** Kadran ve Tüp'te her uygulamanın kendi yapımları; ızgarada boştur. */
    var shows by mutableStateOf<Map<String, List<ShelfItem>>>(emptyMap())
    /** Sahnede odaktaki yapım; -1: odak uygulama sırasında */
    var cardAt by mutableIntStateOf(-1); private set
    val cards: List<ShelfItem> get() = focusedApp?.let { shows[it.pkg] }.orEmpty()
    val focusedCard: ShelfItem? get() = if (zone == Zone.APPS && cardAt >= 0) cards.getOrNull(cardAt) else null
    val cardPos = Animatable(0f)
    val cardOn = Animatable(0f)

    /** Tüp düzeninde ekrandaki kanal; odak hızla gezerken geride kalır, tuş durunca yetişir. */
    var airing by mutableStateOf<String?>(null)
    /** Tüpün görüntüsü: 0 kapalı, [LINE] tek çizgi, 1 tam açık */
    val tune = Animatable(0f)
    /** Yayını olmayan kanalın karı: her artışta taneler yer değiştirir */
    var snow by mutableIntStateOf(0)
    /** 0: ekran karla dolu, 1: kar çekilmiş, uygulamanın ikonu görünür */
    val signal = Animatable(1f)

    val resumePos = Animatable(0f)
    val discoverPos = Animatable(0f)
    /** Keşfet bir halkadır: sona gelince baştan sürer. Bu sayı dönüşleri de sayar, [discoverAt] ise listedeki sıradır. */
    var discoverTurn = 0; private set
    val loops get() = discover.size >= 10
    /** Zincirin ucu: odağı biraz geriden izler, uzak halkalar buna uyar. */
    val discoverTail = Animatable(0f)
    val colPos = Animatable(0f)
    val rowPos = Animatable(0f)
    /** 0: devam et açık, 1: uygulamalar, 2: keşfet */
    val zonePos = Animatable(0f)
    /** Seçilen dilimin tam ekrana açılması */
    val opening = Animatable(0f)
    /** Ana ekrana gelişte perdelerin inişi */
    val reveal = Animatable(0f)
    /** Dönüşte odaktaki kartın yeniden açılması */
    val wake = Animatable(1f)
    /** Ana ekrana kaçıncı geliş; cam parıltısı her dönüşte bir kez geçer. */
    var visits by mutableIntStateOf(0); private set
    private var touched = false
    /** İçerik ve görselleri hazır; perde ancak o zaman iner ki boş dilim görünmesin. */
    var contentReady by mutableStateOf(false)

    /** Perde ya da bölümler hareket hâlinde mi? */
    val gliding get() = wake.isRunning || resumePos.isRunning || discoverPos.isRunning || discoverTail.isRunning || colPos.isRunning || rowPos.isRunning || zonePos.isRunning || opening.isRunning || cardPos.isRunning || cardOn.isRunning || tune.isRunning

    private fun <T> glide(stiffness: Float = 420f, damping: Float = .88f): AnimationSpec<T> =
        if (Settings.value.performance) snap() else spring(dampingRatio = damping, stiffness = stiffness)

    val focusedSlice: Slice? get() = when (zone) {
        Zone.DISCOVER -> discover.getOrNull(discoverAt)
        else -> resume.getOrNull(resumeAt)
    }
    val focusedApp: AppItem? get() = apps.getOrNull(appAt)

    private fun go(z: Zone) {
        zone = z
        leaveCards()
        if (z != Zone.TOP) scope.launch { zonePos.animateTo((z.ordinal - 1).toFloat(), glide(300f)) }
    }

    fun focusSlice(z: Zone, i: Int) {
        touched = true
        if (zone != z) go(z)
        if (z == Zone.RESUME) { resumeAt = i; scope.launch { resumePos.animateTo(i.toFloat(), glide()) } }
        else {
            var d = i - discoverAt
            if (loops) { d = d.mod(discover.size); if (d > discover.size / 2) d -= discover.size } // halkada kısa yoldan
            discoverAt = i
            discoverTurn += d
            val to = discoverTurn.toFloat()
            scope.launch { discoverPos.animateTo(to, glide(300f)) }
            scope.launch { discoverTail.animateTo(to, glide(90f, .7f)) }
        }
    }

    fun focusCard(i: Int) {
        if (zone != Zone.APPS) go(Zone.APPS)
        cardAt = i
        scope.launch { cardOn.animateTo(1f, glide()) }
        scope.launch { cardPos.animateTo(i.toFloat(), glide()) }
    }

    private fun leaveCards() {
        if (cardAt < 0) return
        cardAt = -1
        scope.launch { cardOn.animateTo(0f, glide()) }
        scope.launch { cardPos.animateTo(0f, glide()) }
    }

    fun focusApp(i: Int) {
        if (zone != Zone.APPS) go(Zone.APPS)
        leaveCards()
        appAt = i
        scope.launch { colPos.animateTo((i % columns).toFloat(), glide()) }
        scope.launch { rowPos.animateTo((i / columns).toFloat(), glide()) }
    }

    fun focusTop(i: Int) { go(Zone.TOP); topAt = i }

    /** @return tuş kullanıldıysa true */
    fun move(dx: Int, dy: Int): Boolean {
        moving?.let { return carry(it, dx, dy) }
        when (zone) {
            Zone.TOP -> {
                if (dy > 0) go(Zone.RESUME) else if (dx != 0) topAt = (topAt + dx).coerceIn(0, topCount - 1)
            }
            Zone.RESUME -> when {
                dx != 0 -> (resumeAt + dx).let { if (it in resume.indices) focusSlice(Zone.RESUME, it) }
                dy > 0 && apps.isNotEmpty() -> focusApp(appAt.coerceIn(apps.indices))
                dy < 0 -> focusTop(topCount - 1)
            }
            Zone.APPS -> if (cardAt >= 0) when {
                dx != 0 -> (cardAt + dx).let { if (it in cards.indices) focusCard(it) }
                dy < 0 -> if (appAt >= columns) focusApp(appAt - columns) else go(Zone.RESUME) // alt sıradan önce üst sıraya
                else -> leaveCards()
            } else if (dy < 0 && cards.isNotEmpty()) focusCard(0)
            else {
                val next = appAt + dx + dy * columns
                when {
                    dx != 0 -> if (next in apps.indices && next / columns == appAt / columns) focusApp(next)
                    dy < 0 && next < 0 -> go(Zone.RESUME)
                    dy > 0 && appAt / columns == apps.lastIndex / columns -> if (discover.isNotEmpty()) focusSlice(Zone.DISCOVER, discoverAt.coerceIn(discover.indices))
                    else -> focusApp(next.coerceIn(apps.indices))
                }
            }
            Zone.DISCOVER -> when {
                dx != 0 -> (if (loops) (discoverAt + dx).mod(discover.size) else discoverAt + dx).let { if (it in discover.indices) focusSlice(Zone.DISCOVER, it) }
                dy < 0 -> focusApp(appAt.coerceIn(apps.indices))
            }
        }
        return true
    }

    private fun carry(pkg: String, dx: Int, dy: Int): Boolean {
        val from = apps.indexOfFirst { it.pkg == pkg }
        val to = from + dx + dy * columns
        if (from < 0 || to !in apps.indices) return true
        val target = apps[to].pkg
        // Gizli uygulamaların sıradaki yeri korunur.
        val order = (Settings.value.order.takeIf { Settings.value.sort == SortMode.MANUAL } ?: (resume.filterIsInstance<Slice.Door>().map { it.app.pkg } + apps.map { it.pkg }).distinct()).toMutableList() // baş köşe listede görünmez ama ilk sırasını korur
        val at = order.indexOf(target)
        order.remove(pkg); order.add(at.coerceIn(0, order.size), pkg)
        Settings.update { it.copy(order = (order + it.order).distinct(), sort = SortMode.MANUAL) }
        apps = apps.toMutableList().apply { add(to, removeAt(from)) }
        focusApp(to)
        return true
    }

    /** Veri değişince odağı aynı öğede tut; öğe gittiyse en yakın komşuda. */
    fun update(newResume: List<Slice>, newDiscover: List<Slice>, newApps: List<AppItem>, cols: Int) {
        val r = resume.getOrNull(resumeAt)?.key
        val d = discover.getOrNull(discoverAt)?.key
        val a = apps.getOrNull(appAt)?.pkg
        resume = newResume; discover = newDiscover; apps = newApps
        // Kullanıcı henüz dokunmadıysa baş köşede dur.
        resumeAt = if (!touched) 0 else newResume.indexOfFirst { it.key == r }.takeIf { it >= 0 } ?: resumeAt.coerceIn(0, newResume.lastIndex.coerceAtLeast(0))
        discoverAt = newDiscover.indexOfFirst { it.key == d }.coerceAtLeast(0)
        appAt = newApps.indexOfFirst { it.pkg == a }.takeIf { it >= 0 } ?: appAt.coerceIn(0, newApps.lastIndex.coerceAtLeast(0))
        if (cardAt > cards.lastIndex) { if (cards.isEmpty()) leaveCards() else focusCard(cards.lastIndex) }
        val reflow = cols != columns
        columns = cols
        if (zone == Zone.DISCOVER && newDiscover.isEmpty()) go(Zone.APPS)
        scope.launch {
            if (resumePos.targetValue != resumeAt.toFloat()) resumePos.snapTo(resumeAt.toFloat())
            if (discover.isNotEmpty() && discoverTurn.mod(discover.size) != discoverAt) {
                discoverTurn = discoverAt
                discoverPos.snapTo(discoverAt.toFloat()); discoverTail.snapTo(discoverAt.toFloat())
            }
            if (reflow || moving == null) {
                val c = (appAt % cols).toFloat(); val row = (appAt / cols).toFloat()
                if (colPos.targetValue != c) colPos.snapTo(c)
                if (rowPos.targetValue != row) rowPos.snapTo(row)
            }
        }
    }

    /** Açılış, Ana Ekran, Geri tuşu ve ayarlardan çıkış: baş köşeye dön. */
    fun home() {
        moving = null
        touched = false
        focusSlice(Zone.RESUME, 0)
        touched = false
        if (zonePos.targetValue != 0f) go(Zone.RESUME)
        if (appAt != 0) { appAt = 0; scope.launch { colPos.snapTo(0f); rowPos.snapTo(0f) } }
    }

    fun settle() { scope.launch { opening.snapTo(0f) } }
    fun appear() {
        visits++
        scope.launch {
            if (Settings.value.performance) { reveal.snapTo(1f); wake.snapTo(1f) }
            else {
                reveal.snapTo(0f)
                wake.snapTo(0f)
                withTimeoutOrNull(1500) { snapshotFlow { contentReady }.first { it } }
                launch {
                    snapshotFlow { reveal.value > .8f }.first { it } // önce sahne kurulur, sonra kart açılır
                    wake.animateTo(1f, spring(dampingRatio = .82f, stiffness = 130f))
                }
                reveal.animateTo(1f, spring(dampingRatio = .9f, stiffness = 90f))
            }
        }
    }

    // ---- Açma ----

    fun activate(onAsk: () -> Unit) {
        when (zone) {
            Zone.APPS -> focusedCard?.let(::launch) ?: focusedApp?.let { if (moving != null) moving = null else launch(it) }
            Zone.RESUME, Zone.DISCOVER -> when (val s = focusedSlice) {
                is Slice.Content -> launch(s.item)
                is Slice.Door -> launch(s.app)
                Slice.Ask -> onAsk()
                null -> Unit
            }
            Zone.TOP -> Unit
        }
    }

    fun menu() {
        when (zone) {
            Zone.APPS -> focusedCard?.let { overlay = Overlay.ShelfMenu(it) } ?: focusedApp?.let(::openAppMenu)
            Zone.RESUME, Zone.DISCOVER -> when (val s = focusedSlice) {
                is Slice.Content -> overlay = Overlay.ShelfMenu(s.item)
                is Slice.Door -> openAppMenu(s.app)
                else -> Unit
            }
            Zone.TOP -> Unit
        }
    }

    fun launch(app: AppItem) = guarded(app.pkg) {
        Settings.update { it.copy(launches = it.launches + (app.pkg to (it.launches[app.pkg] ?: 0) + 1)) }
        Sys.open(context, Apps.launchIntent(app))
    }

    fun launch(item: ShelfItem) = guarded(item.pkg) {
        val app = Apps.list.value.firstOrNull { it.pkg == item.pkg }
        val intents = listOfNotNull(Shelf.intentFor(item), app?.let(Apps::launchIntent),
            context.packageManager.getLeanbackLaunchIntentForPackage(item.pkg))
        Sys.open(context, *intents.toTypedArray())
    }

    private fun guarded(pkg: String, action: () -> Unit) {
        val c = Settings.value
        if (pkg in c.locked && c.pin != null) { overlay = Overlay.Pin { overlay = Overlay.None; action() }; return }
        if (c.performance || opening.isRunning) { action(); return }
        scope.launch {
            // Perde sonuna kadar açılır, uygulama onun arkasından gelir.
            opening.animateTo(1f, spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = .02f))
            action()
            kotlinx.coroutines.delay(1500) // uygulama açılmadıysa ekran öyle kalmasın
            opening.snapTo(0f)
        }
    }

    fun openPanel(page: Page = Page.ROOT) {
        if (Settings.value.pin == null || panelUnlocked) overlay = Overlay.Panel(page)
        else overlay = Overlay.Pin { panelUnlocked = true; overlay = Overlay.Panel(page) }
    }

    private fun openAppMenu(app: AppItem) {
        if (app.pkg in Settings.value.locked && Settings.value.pin != null) overlay = Overlay.Pin { overlay = Overlay.AppMenu(app) }
        else overlay = Overlay.AppMenu(app)
    }

    fun startMoving(app: AppItem) {
        val i = apps.indexOfFirst { it.pkg == app.pkg }
        if (i >= 0) { focusApp(i); moving = app.pkg }
    }

    fun close() {
        val settings = overlay is Overlay.Panel
        overlay = Overlay.None
        if (settings) home()
        panelUnlocked = false
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

fun orderedApps(apps: List<AppItem>, c: Config): List<AppItem> {
    val shown = apps.filter { it.pkg !in c.hidden }
    return when (c.sort) {
        SortMode.NAME -> shown
        SortMode.USAGE -> shown.sortedByDescending { c.launches[it.pkg] ?: 0 }
        SortMode.MANUAL -> {
            val index = c.order.withIndex().associate { it.value to it.index }
            shown.sortedBy { index[it.pkg] ?: Int.MAX_VALUE }
        }
    }
}

/** Baş köşeye alınabilecekler: içeriği satırda gösterilen medya uygulamaları. İçerik izni yokken bütün medya uygulamaları. */
fun spotlightApps(apps: List<AppItem>, c: Config, sources: Set<String>): List<AppItem> {
    val media = apps.filter { it.category == com.suare.launcher.data.Category.MEDIA && it.pkg !in c.hidden && it.pkg !in c.shelfMuted }
    return if (sources.isEmpty()) media else media.filter { it.pkg in sources }
}

fun primaryApp(apps: List<AppItem>, c: Config): AppItem? =
    apps.firstOrNull { it.pkg == c.primary && it.pkg !in c.hidden } ?: orderedApps(apps, c.copy(sort = SortMode.MANUAL)).firstOrNull()
