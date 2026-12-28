package com.suare.launcher.data

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.suare.launcher.SuareApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

enum class Category(val label: String) { MEDIA("Film, dizi ve müzik"), GAME("Oyunlar"), OTHER("Araçlar ve diğerleri") }

@Immutable
data class AppItem(val pkg: String, val activity: String, val label: String, val category: Category)

/**
 * @param tile kenardan kenara dolu kare simge. Kenar pikselleri yumuşatılmıştır; döşeme genişleyince
 *   zemin bu kenardan dikişsiz uzar.
 * @param banner 16:9 döşeme görseli: uygulamanın kendi TV afişi, yoksa simgesinden kurulmuş hâli
 * @param field afişin kenarının ortalama rengi (üzerine yazı rengi seçmek için)
 * @param cover kullanıcının yüklediği afiş
 */
@Immutable
class AppArt(val tile: Bitmap, val banner: Bitmap, val field: Color, val color: Color, val cover: Bitmap?,
    /** Uygulamanın kendi içindeki, zemini saydam yatay logosu */
    val wordmark: Bitmap? = null,
    /** Panele basılan ikon; yoksa uygulamanın adı yazılır */
    val face: FaceArt? = null,
    /** Standart düzende afiş kutusu mu? null: kararı Logolar ayarı verir */
    val boxed: Boolean? = null,
) {
    fun with(face: FaceArt?, boxed: Boolean?) = AppArt(tile, banner, field, color, cover, wordmark, face, boxed)
}

private const val ICON = 192
private const val BANNER_W = 320
private const val BANNER_H = 180

object Apps {
    val list = MutableStateFlow<List<AppItem>>(emptyList())
    /** Bir uygulama güncellenince artar; döşemeler görselini yeniden yükler. */
    val artVersion = MutableStateFlow(0)

    private lateinit var context: Context
    private val art = LruCache<String, AppArt>(120)
    private val rescan = MutableSharedFlow<Unit>(1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val suggested = listOf(
        "com.nuvio.tv.alpha", "com.nuvio.tv", "com.nuvio.app", "app.onetube.tv", "com.stremio.one", "com.netflix.ninja",
        "com.google.android.youtube.tv", "com.teamsmart.videomanager.tv", "com.disney.disneyplus",
        "com.amazon.amazonvideo.livingroom", "com.wbd.stream", "org.jellyfin.androidtv", "com.plexapp.android",
        "org.xbmc.kodi", "org.videolan.vlc", "com.spotify.tv.android",
    )

    fun init(ctx: Context) {
        context = ctx
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ctx.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                i.data?.schemeSpecificPart?.let { pkg ->
                    IconPack.forget()
                    if (Settings.value.pack == pkg || Settings.value.icons.values.any { it.startsWith("pack:$pkg/") }) restyle() else invalidate(pkg)
                }
                rescan.tryEmit(Unit)
            }
        }, filter)
        rescan.tryEmit(Unit)
        SuareApp.scope.launch(Dispatchers.IO) { rescan.collectLatest { scan() } }
    }

    fun invalidate(pkg: String) {
        art.remove(pkg)
        artVersion.update { it + 1 }
    }

    /** Yedek yüklendi: bütün döşemeler yeniden kurulur. */
    fun restyle() {
        art.evictAll()
        artVersion.update { it + 1 }
    }

    private fun scan() {
        val pm = context.packageManager
        fun query(category: String) =
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)

        // Aynı paket iki listede de varsa TV girişi kazanır.
        val found = LinkedHashMap<String, AppItem>()
        for (info in query(Intent.CATEGORY_LEANBACK_LAUNCHER) + query(Intent.CATEGORY_LAUNCHER)) {
            val a = info.activityInfo
            if (a.packageName == context.packageName || a.packageName in found) continue
            found[a.packageName] = AppItem(
                a.packageName, a.name,
                info.loadLabel(pm).toString().trim().ifEmpty { a.packageName },
                categoryOf(a.applicationInfo),
            )
        }
        val collator = Collator.getInstance(Lang.locale)
        val apps = found.values.sortedWith { x, y -> collator.compare(x.label, y.label) }
        // Tanınan medya uygulamaları öne; sonradan kurulanlar sona eklenir.
        val known = Settings.value.order.toSet()
        if (apps.any { it.pkg !in known }) {
            val media = apps.filter { it.category == Category.MEDIA }.map { it.pkg }
            Settings.update { c ->
                val seed = if (known.isEmpty()) suggested.filter { it in found } + media else emptyList()
                c.copy(order = (c.order + seed + apps.map { it.pkg }).distinct())
            }
        }
        list.value = apps
    }

    @Suppress("DEPRECATION")
    private fun categoryOf(info: ApplicationInfo): Category {
        if (info.flags and ApplicationInfo.FLAG_IS_GAME != 0) return Category.GAME
        if (Build.VERSION.SDK_INT >= 26) when (info.category) {
            ApplicationInfo.CATEGORY_GAME -> return Category.GAME
            ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO -> return Category.MEDIA
        }
        val p = info.packageName.lowercase(Locale.ROOT)
        val media = listOf("nuvio", "onetube", "netflix", "youtube", "video", "stremio", "kodi", "xbmc", "plex", "jellyfin", "emby",
            "disney", "player", "tv.plus", "iptv", "spotify", "music", "mubi", "blutv", "exxen", "gain", "tabii", "puhu",
            "twitch", "cinema", "movie", "smarttube", "hbo", "wbd", "tivimate", "appletv")
        return if (media.any { it in p }) Category.MEDIA else Category.OTHER
    }

    fun cachedArt(pkg: String): AppArt? = art[pkg]

    suspend fun loadArt(app: AppItem): AppArt? = art[app.pkg] ?: withContext(Dispatchers.IO) {
        val at = artVersion.value // bu sırada görünüm değiştiyse eski görsel belleğe girmesin
        runCatching { render(app) }.getOrNull()?.also { if (artVersion.value == at) art.put(app.pkg, it) }
    }

    /** Uygulamanın geçerli ikon seçimi: Config.icons'taki değer, "own" (yüklenen görsel) ya da "auto". */
    fun pick(c: Config, pkg: String) = c.icons[pkg] ?: if (pkg in c.banners) "own" else "auto"

    /** Seçimi kaydeder; yüklenmiş görsel silinmez, seçicide durur. */
    fun choose(pkg: String, pick: String) {
        Settings.update { it.copy(icons = if (pick == "own" || pick == "auto" && pkg !in it.banners) it.icons - pkg else it.icons + (pkg to pick)) }
        invalidate(pkg)
    }

    /** Bir seçimin çizimi; paketi kaldırılmışsa ya da görsel okunamıyorsa null. */
    fun sketch(app: AppItem, pick: String): FaceArt? = when {
        pick == "std" -> FaceArt.picture(base(app, null).banner)
        pick == "own" -> Settings.value.banners[app.pkg]?.let(BitmapFactory::decodeFile)?.let(FaceArt::picture)
        pick.startsWith("face:") -> FaceArt.of(pick.substring(5))
        pick.startsWith("pack:") -> IconPack.draw(context, pick.substring(5).substringBefore('/'), pick.substringAfter('/'))?.let(FaceArt::picture)
        else -> null
    }

    /** Genel ikon paketindeki çizimi; paket seçilmemişse ya da bu uygulamayı içermiyorsa null. */
    private fun packed(app: AppItem): FaceArt? = Settings.value.pack?.let { p ->
        IconPack.matches(context, p, app).firstNotNullOfOrNull { IconPack.draw(context, p, it) }?.let(FaceArt::picture)
    }

    private fun render(app: AppItem): AppArt {
        val pick = pick(Settings.value, app.pkg)
        val art = base(app, if (pick == "own") Settings.value.banners[app.pkg]?.let(BitmapFactory::decodeFile) else null)
        val face = if (pick == "std") FaceArt.picture(art.banner) else if (pick == "own") art.cover?.let(FaceArt::picture) else if (pick == "auto") packed(app) else sketch(app, pick)
        return if (face == null) art.with(FaceArt.of(app.pkg), null) else art.with(face, pick == "std" || pick == "own")
    }

    private fun base(app: AppItem, cover: Bitmap?): AppArt {
        val pm = context.packageManager
        val drawable = runCatching { pm.getActivityIcon(ComponentName(app.pkg, app.activity)) }.getOrElse { pm.defaultActivityIcon }
        // Uyarlanabilir simgeyi sistemin yuvarlak maskesi olmadan, katmanlarından tam kare çiz.
        val icon = if (Build.VERSION.SDK_INT >= 26 && drawable is AdaptiveIconDrawable) fullBleed(drawable) else drawable.toBitmap(ICON, ICON)
        val color = dominant(cover ?: icon)
        val edge = icon.edgeColor()
        val own = ownBanner(app)
        if (edge != null) {
            val field = own?.second ?: if (icon.evenEdges()) edge else lerp(color, Color.Black, .68f)
            val banner = own?.first ?: plate(icon, field, if (icon.evenEdges()) 0f else .17f)
            return AppArt(squareTile(icon, true, color), banner, field, color, cover, wordmark(app.pkg))
        }
        // Serbest biçimli simge: kendi renginden koyu bir zemine oturt.
        val field = lerp(color, Color.Black, .68f)
        return AppArt(squareTile(icon, false, color), own?.first ?: plate(icon, field, .17f), own?.second ?: field, color, cover, wordmark(app.pkg))
    }

    private fun squareTile(icon: Bitmap, full: Boolean, color: Color): Bitmap {
        if (full) return icon.apply { softenEdges() }
        val tile = Bitmap.createBitmap(ICON, ICON, Bitmap.Config.ARGB_8888)
        val inset = ICON * .20f
        Canvas(tile).apply {
            drawColor(lerp(color, Color.Black, .68f).toArgb())
            drawBitmap(icon, null, RectF(inset, inset, ICON - inset, ICON - inset), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return tile
    }

    /** Nuvio ailesi yatay logosunu zeminsiz olarak paketinde taşır; oradan okununca uygulamadaki logo değişirse burada da değişir. */
    private fun wordmark(pkg: String): Bitmap? = runCatching {
        val res = context.packageManager.getResourcesForApplication(pkg)
        val id = res.getIdentifier("app_logo_wordmark", "drawable", pkg)
        if (id == 0) return null
        val raw = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        val w = raw.width.coerceAtMost(720)
        Bitmap.createScaledBitmap(raw, w, raw.height * w / raw.width, true).apply { setHasMipMap(true) }
    }.getOrNull()

    /** Uygulamanın TV için verdiği geniş afiş ve kenar rengi. */
    private fun ownBanner(app: AppItem): Pair<Bitmap, Color>? {
        val pm = context.packageManager
        val d = runCatching { pm.getActivityBanner(ComponentName(app.pkg, app.activity)) }.getOrNull()
            ?: runCatching { pm.getApplicationBanner(app.pkg) }.getOrNull() ?: return null
        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0 && d.intrinsicWidth < d.intrinsicHeight * 1.5f) return null
        val raw = d.toBitmap(BANNER_W, BANNER_H)
        raw.edgeColor()?.let { return raw to it }
        val field = lerp(dominant(raw), Color.Black, .72f)
        val b = Bitmap.createBitmap(BANNER_W, BANNER_H, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(field.toArgb()); drawBitmap(raw, 0f, 0f, null) }
        return b to field
    }

    /** Afişi olmayan uygulama: simgesi kendi renginde bir zeminin ortasında. */
    private fun plate(icon: Bitmap, field: Color, inset: Float): Bitmap {
        val w = BANNER_W; val h = BANNER_H
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val side = h * (1 - 2 * inset)
        val box = RectF((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        p.shader = BitmapShader(icon, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(side / icon.width, side / icon.height); postTranslate(box.left, box.top) })
        }
        val r = if (inset > 0f) side * .2f else 0f
        Canvas(b).apply { drawColor(field.toArgb()); drawRoundRect(box, r, r, p) }
        return b
    }

    /** Kenar boyunca renk değişmiyorsa simge zemine dikişsiz karışır. */
    private fun Bitmap.evenEdges(): Boolean {
        val lo = IntArray(3) { 255 }; val hi = IntArray(3)
        for (y in 4 until height - 4 step 4) for (x in intArrayOf(1, width - 2)) for (k in 0..2) {
            val v = getPixel(x, y) shr (16 - 8 * k) and 255
            if (v < lo[k]) lo[k] = v
            if (v > hi[k]) hi[k] = v
        }
        return (0..2).all { hi[it] - lo[it] < 14 }
    }

    /** Döşeme yana uzadığında kenar pikselleri tekrarlanır; çizgi çizgi görünmesin diye dikeyde bulanıklaştır. */
    private fun Bitmap.softenEdges() {
        for ((edge, inner) in listOf(0 to 1, width - 1 to width - 2)) {
            val col = IntArray(height) { getPixel(inner, it) }
            for (y in 0 until height) {
                var r = 0; var g = 0; var b = 0; var n = 0
                for (k in (y - 28).coerceAtLeast(0)..(y + 28).coerceAtMost(height - 1)) { r += col[k] shr 16 and 255; g += col[k] shr 8 and 255; b += col[k] and 255; n++ }
                setPixel(edge, y, (255 shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n))
            }
        }
    }

    @RequiresApi(26)
    private fun fullBleed(d: AdaptiveIconDrawable): Bitmap {
        val b = Bitmap.createBitmap(ICON, ICON, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val over = ICON / 4 // katmanlar 108 birim, görünen alan 72
        for (layer in listOf(d.background, d.foreground)) layer?.apply { setBounds(-over, -over, ICON + over, ICON + over); draw(c) }
        return b
    }

    /** Kenarlar opaksa ortalama rengi; saydamsa null (serbest biçimli simge). */
    private fun Bitmap.edgeColor(): Color? {
        var r = 0; var g = 0; var b = 0; var n = 0; var clear = 0
        for (i in 4 until height - 4 step 4) for (x in intArrayOf(1, width - 2)) {
            val c = getPixel(x, i)
            if (c ushr 24 < 250) clear++ else { r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255; n++ }
        }
        return if (clear > n / 6) null else Color(r / n, g / n, b / n)
    }

    fun iconPng(pkg: String): ByteArray? = runCatching {
        val out = java.io.ByteArrayOutputStream()
        context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }.getOrNull()

    fun launchIntent(app: AppItem): Intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(ComponentName(app.pkg, app.activity))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    fun isSystem(pkg: String) = try {
        context.packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0
    } catch (_: PackageManager.NameNotFoundException) {
        true
    }

    private fun Drawable.toBitmap(w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val copy = constantState?.newDrawable()?.mutate() ?: this
        copy.setBounds(0, 0, w, h)
        copy.draw(Canvas(b))
        return b
    }

    /** Görselin baskın canlı rengi; gri ve sönükse nötr bir ton. */
    fun dominant(src: Bitmap): Color = hue(src, .012f) ?: Color(0xFF6F6A66)

    /** Yalnızca gerçekten renkliyse. */
    fun vivid(src: Bitmap): Color? = hue(src, .16f)

    /** Doygun tonları oylatır; kazananın payı [share] altındaysa null. */
    private fun hue(src: Bitmap, share: Float): Color? {
        val s = Bitmap.createScaledBitmap(src, 32, 32, true)
        val weight = FloatArray(12)
        val sum = Array(12) { FloatArray(3) }
        val hsv = FloatArray(3)
        var solid = 0
        for (y in 0 until 32) for (x in 0 until 32) {
            val c = s.getPixel(x, y)
            if (c ushr 24 < 140) continue
            solid++
            android.graphics.Color.colorToHSV(c, hsv)
            val w = hsv[1] * hsv[1] * hsv[2]
            if (w < 0.06f) continue
            val i = (hsv[0] / 30f + .5f).toInt() % 12
            weight[i] += w
            sum[i][0] += w * (c shr 16 and 255)
            sum[i][1] += w * (c shr 8 and 255)
            sum[i][2] += w * (c and 255)
        }
        val best = weight.indices.maxBy { weight[it] }
        if (solid == 0 || weight[best] < solid * share) return null
        val w = weight[best] * 255f
        return Color(sum[best][0] / w, sum[best][1] / w, sum[best][2] / w)
    }
}
