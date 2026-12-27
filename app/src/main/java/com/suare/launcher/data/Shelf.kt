package com.suare.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.media.tv.TvContract
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.Immutable
import com.suare.launcher.SuareApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ShelfItem(
    val id: String,
    val pkg: String,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val art: String?,
    val aspect: Float,
    val positionMs: Long,
    val durationMs: Long,
    val intentUri: String?,
    val time: Long,
    /** true: izlemeye devam et; false: uygulamanın kanal önerisi. */
    val resume: Boolean,
    val channel: String? = null,
    /** Üzerinde yazı olmayan geniş görsel ve yapımın logosu; uygulama verdiyse. */
    val backdrop: String? = null,
    val logo: String? = null,
    /** Dikey afiş; kapalı dilimde yatay görselin yerine geçer. */
    val poster: String? = null,
    /** Film ya da dizi mi; klip, müzik ve canlı kanal değil */
    val film: Boolean = true,
    /** Bölümü ya da sezonu olan yapım */
    val series: Boolean = false,
    /** Dikey afişi uygulamadan değil TMDB'den geldi */
    val borrowed: Boolean = false,
) {
    val progress: Float? get() = if (positionMs > 0 && durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null
    val remainingMinutes: Int? get() = if (durationMs > positionMs && positionMs > 0) ((durationMs - positionMs) / 60_000).toInt().coerceAtLeast(1) else null
}

/**
 * Uygulamaların TV veritabanına yazdığı içerikler.
 *
 * İki kaynak birleşir: standart "Watch Next" tablosu ve uygulamaların önizleme kanalları. Bazı
 * uygulamalar (ör. Nuvio) izleme ilerlemesini yalnızca kendi kanalına yazdığından, konumu olan
 * kanal kayıtları da "izlemeye devam et" sayılır.
 */
object Shelf {
    const val PERMISSION = "android.permission.READ_TV_LISTINGS"

    private lateinit var context: Context
    private val published = MutableStateFlow<List<ShelfItem>>(emptyList())
    private val refresh = MutableSharedFlow<Unit>(1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    lateinit var items: StateFlow<List<ShelfItem>>
        private set

    /** Sessize alınmış olsa bile içerik yayınlayan bütün paketler (ayar listesi için). */
    val sources = MutableStateFlow<Set<String>>(emptySet())

    fun hasPermission(c: Context = context) =
        c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    val supported get() = Build.VERSION.SDK_INT >= 26

    @OptIn(FlowPreview::class)
    fun init(ctx: Context) {
        context = ctx
        items = combine(published, History.state, Settings.state, Posters.state) { pub, hist, cfg, posters ->
            // Zaten kendi kaydını yayınlayan uygulama için yakalanan oturumu gösterme.
            val publishers = pub.filter { it.resume }.map { it.pkg }.toSet()
            val captured = if (cfg.capture) hist.sessions.filter { it.pkg !in publishers }.map { it.toItem() } else emptyList()
            val all = pub + captured
            sources.value = all.map { it.pkg }.toSet()
            all.filter {
                it.pkg !in cfg.shelfMuted && it.pkg !in cfg.hidden && it.pkg !in cfg.locked &&
                    dismissKey(it) !in cfg.dismissed
            }.map { Posters.dress(it, posters, cfg) }.sortedWith(compareByDescending<ShelfItem> { it.resume }.thenByDescending { if (it.resume) it.time else 0L })
        }.stateIn(SuareApp.scope, SharingStarted.Eagerly, emptyList())

        if (!supported) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        runCatching {
            ctx.contentResolver.registerContentObserver(Uri.parse("content://${TvContract.AUTHORITY}"), true, observer)
        }
        SuareApp.scope.launch(Dispatchers.IO) {
            published.value = load() // ilk açılış beklemesin
            refresh.debounce(400).collect { published.value = load() }
        }
        refresh()
    }

    fun refresh() {
        refresh.tryEmit(Unit)
    }

    /** İlerleme değiştiğinde (yeniden izlenince) kaldırılan içerik geri gelsin diye konumu da içerir. */
    fun dismissKey(i: ShelfItem) = "${i.id}@${i.positionMs / 60_000}"

    fun dismiss(i: ShelfItem) {
        History.remove(i.id)
        Settings.update { it.copy(dismissed = (it.dismissed + dismissKey(i)).toList().takeLast(200).toSet()) }
    }

    @SuppressLint("NewApi", "InlinedApi")
    private fun load(): List<ShelfItem> {
        if (!hasPermission()) return emptyList()
        val resolver = context.contentResolver
        fun <T> query(uri: Uri, map: (Cursor) -> T?): List<T> = try {
            // Sağlayıcı üçüncü taraflara seçim/sıralama izni vermiyor; süzme burada yapılır.
            resolver.query(uri, null, null, null, null)?.use { c ->
                buildList { while (c.moveToNext()) runCatching { map(c) }.getOrNull()?.let(::add) }
            }.orEmpty()
        } catch (e: RuntimeException) { // Sağlayıcısı olmayan veya kısıtlı kutular
            Log.w("Suare", "TV kayıtları okunamadı: $uri", e)
            emptyList()
        }

        val channels = query(TvContract.Channels.CONTENT_URI) { c ->
            c.long("_id") to c.str(TvContract.Channels.COLUMN_DISPLAY_NAME)
        }.toMap()

        val watchNext = query(TvContract.WatchNextPrograms.CONTENT_URI) { c ->
            val type = c.long(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE)
            c.item("wn", resume = type <= 1, channel = null)
        }
        val previews = query(TvContract.PreviewPrograms.CONTENT_URI) { c ->
            val pos = c.long(TvContract.PreviewPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS)
            val weight = c.long(TvContract.PreviewPrograms.COLUMN_WEIGHT)
            c.item("pp", resume = pos > 0, channel = channels[c.long(TvContract.PreviewPrograms.COLUMN_CHANNEL_ID)])
                ?.let { weight to it }
        }.sortedByDescending { it.first }.map { it.second }

        return (watchNext + previews).distinctBy { Triple(it.pkg, it.title, it.subtitle) }
    }

    @SuppressLint("InlinedApi")
    private fun Cursor.item(prefix: String, resume: Boolean, channel: String?): ShelfItem? {
        if (str(TvContract.PreviewPrograms.COLUMN_BROWSABLE) == "0") return null
        val pkg = str("package_name") ?: return null
        val title = str(TvContract.PreviewPrograms.COLUMN_TITLE) ?: return null
        val season = str(TvContract.PreviewPrograms.COLUMN_SEASON_DISPLAY_NUMBER)
        val episode = str(TvContract.PreviewPrograms.COLUMN_EPISODE_DISPLAY_NUMBER)
        val code = listOfNotNull(season?.let { "S$it" }, episode?.let { say("B$it", "E$it") }).joinToString(" ").ifEmpty { null }
        val aspect = when (long(TvContract.PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO).toInt()) {
            TvContract.PreviewPrograms.ASPECT_RATIO_3_2 -> 3f / 2
            TvContract.PreviewPrograms.ASPECT_RATIO_4_3 -> 4f / 3
            TvContract.PreviewPrograms.ASPECT_RATIO_1_1 -> 1f
            TvContract.PreviewPrograms.ASPECT_RATIO_2_3 -> 2f / 3
            5 /* ASPECT_RATIO_MOVIE_POSTER */ -> 0.694f
            else -> 16f / 9
        }
        val duration = long(TvContract.PreviewPrograms.COLUMN_DURATION_MILLIS)
        val intent = str(TvContract.PreviewPrograms.COLUMN_INTENT_URI)
        // Nuvio temiz arka planı ve yapım logosunu derin bağlantının içinde de taşıyor.
        val extras = intent?.takeIf { "S.backdrop=" in it || "S.logo=" in it || "S.poster=" in it }
            ?.let { runCatching { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) }.getOrNull() }
        return ShelfItem(
            id = "$prefix:$pkg:" + (str(TvContract.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID) ?: str("_id")),
            pkg = pkg,
            title = title,
            subtitle = listOfNotNull(code, str(TvContract.PreviewPrograms.COLUMN_EPISODE_TITLE)).joinToString("  ").ifEmpty { null },
            description = str(TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION),
            art = (str(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI) ?: str(TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI))?.let(::resolveArt),
            aspect = aspect,
            positionMs = long(TvContract.PreviewPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS),
            durationMs = duration,
            intentUri = intent,
            time = long(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS),
            resume = resume,
            series = season != null || episode != null || long(TvContract.PreviewPrograms.COLUMN_TYPE) in 1L..3L,
            channel = channel,
            backdrop = extras?.webImage("backdrop"),
            logo = extras?.webImage("logo"),
            poster = extras?.webImage("poster"),
            film = long(TvContract.PreviewPrograms.COLUMN_TYPE) in 0L..3L && "youtube" !in pkg && "spotify" !in pkg && "twitch" !in pkg, // film, dizi, sezon, bölüm
        )
    }

    private fun Intent.webImage(name: String) = getStringExtra(name)?.takeIf { it.startsWith("https://") || it.startsWith("http://") }

    /** android.resource://paket/drawable/ad -> android.resource://paket/123 (Coil yalnızca sayıyı kabul eder) */
    @SuppressLint("DiscouragedApi")
    private fun resolveArt(raw: String): String? {
        val uri = Uri.parse(raw)
        if (uri.scheme != "android.resource" || uri.pathSegments.size != 2) return raw
        val pkg = uri.authority ?: return null
        val id = runCatching {
            context.packageManager.getResourcesForApplication(pkg).getIdentifier(uri.pathSegments[1], uri.pathSegments[0], pkg)
        }.getOrDefault(0)
        return if (id != 0) "android.resource://$pkg/$id" else null
    }

    private fun Cursor.str(name: String): String? =
        getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let(::getString)?.trim()?.ifEmpty { null }

    private fun Cursor.long(name: String): Long =
        getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let(::getLong) ?: 0L

    /**
     * Kayıttaki derin bağlantıyı çözer. Metin başka uygulamadan geldiği için yalnızca o uygulamaya
     * açılmasına izin verilir; Suare'nin kendi bileşenlerine veya URI izinlerine kapı aralamaz.
     */
    fun intentFor(item: ShelfItem): Intent? {
        val raw = item.intentUri ?: return null
        return runCatching {
            Intent.parseUri(raw, Intent.URI_INTENT_SCHEME).apply {
                selector = null
                component?.let { if (it.packageName != item.pkg) component = null }
                setPackage(item.pkg)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }.getOrNull()?.takeIf { it.resolveActivity(context.packageManager) != null }
    }
}
