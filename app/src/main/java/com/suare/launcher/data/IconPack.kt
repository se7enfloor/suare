package com.suare.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Cihazda kurulu ikon paketleri. Görseller Suare'ye kopyalanmaz, paketin kendisinden okunur;
 * paket güncellenince ya da kaldırılınca döşemeler de ona uyar.
 */
object IconPack {
    data class Info(val pkg: String, val label: String)

    /** @param exact bileşen adına, @param loose yalnızca paket adına göre çizim adları */
    private class Filter(val pkg: String, val exact: Map<ComponentName, List<String>>, val loose: Map<String, List<String>>)

    private val markers = listOf("com.novalauncher.THEME", "org.adw.launcher.THEMES", "com.gau.go.launcherex.theme")

    @Volatile private var filter: Filter? = null

    fun forget() { filter = null }

    fun installed(ctx: Context): List<Info> {
        val pm = ctx.packageManager
        return markers.flatMap { pm.queryIntentActivities(Intent(it), 0) + pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .distinctBy { it.activityInfo.packageName }
            .map { Info(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(pm).toString()) }
            .sortedBy { it.label }
    }

    @Synchronized private fun filter(ctx: Context, pack: String) = filter?.takeIf { it.pkg == pack } ?: read(ctx, pack).also { filter = it }

    /** Paketin bu uygulama için önerdiği çizimler. Paketlerde yanlış yazılmış adlar olabiliyor; yalnızca gerçekten var olanlar döner. */
    fun matches(ctx: Context, pack: String, app: AppItem): List<String> = runCatching {
        val f = filter(ctx, pack)
        val res = ctx.packageManager.getResourcesForApplication(pack)
        (f.exact[ComponentName(app.pkg, app.activity)].orEmpty() + f.loose[app.pkg].orEmpty()).distinct()
            .filter { res.getIdentifier(it, "drawable", pack) != 0 }
    }.getOrDefault(emptyList())

    /** Paketteki bütün çizimler, alfabetik. */
    fun all(ctx: Context, pack: String): List<String> = runCatching {
        val res = ctx.packageManager.getResourcesForApplication(pack)
        val names = LinkedHashSet<String>()
        runCatching { open(res, pack, "drawable") { x -> if (x.name == "item") x.getAttributeValue(null, "drawable")?.let(names::add) } }
        if (names.isEmpty()) filter(ctx, pack).exact.values.forEach(names::addAll)
        names.filter { res.getIdentifier(it, "drawable", pack) != 0 }.sorted()
    }.getOrDefault(emptyList())

    /** Çizimin kendisi, saydam payı atılmış; pakette yoksa null. */
    fun draw(ctx: Context, pack: String, name: String): Bitmap? = runCatching {
        val res = ctx.packageManager.getResourcesForApplication(pack)
        val id = res.getIdentifier(name, "drawable", pack)
        if (id == 0) return null
        @Suppress("DEPRECATION") val d: Drawable = res.getDrawable(id, null)
        val iw = d.intrinsicWidth.takeIf { it > 0 } ?: 320
        val ih = d.intrinsicHeight.takeIf { it > 0 } ?: 180
        val fit = 480f / maxOf(iw, ih)
        val raw = Bitmap.createBitmap((iw * fit).toInt().coerceAtLeast(1), (ih * fit).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, raw.width, raw.height)
        d.draw(Canvas(raw))
        trim(raw)
    }.getOrNull()

    private fun trim(raw: Bitmap): Bitmap? {
        val px = IntArray(raw.width * raw.height).also { raw.getPixels(it, 0, raw.width, 0, 0, raw.width, raw.height) }
        if (lift(px, raw.width, raw.height)) raw.setPixels(px, 0, raw.width, 0, 0, raw.width, raw.height)
        var l = raw.width; var t = raw.height; var r = -1; var b = -1
        for (y in 0 until raw.height) for (x in 0 until raw.width) if (px[y * raw.width + x] ushr 24 > 24) {
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > b) b = y
        }
        return if (r < l) null else Bitmap.createBitmap(raw, l, t, r - l + 1, b - t + 1)
    }

    /**
     * Bazı paketler logonun arkasına boydan boya yarı saydam siyah bir zemin çizer. Zeminin o satırdaki
     * saydamlığı kenardan okunur ve karışım geri çözülür; geriye yalnızca logo kalır.
     */
    private fun lift(px: IntArray, w: Int, h: Int): Boolean {
        fun ground(y: Int): Int? {
            val a = px[y * w]; val b = px[y * w + w - 1]
            fun dark(c: Int) = (c shr 16 and 255) < 24 && (c shr 8 and 255) < 24 && (c and 255) < 24
            return (a ushr 24).takeIf { it in 8..246 && dark(a) && dark(b) && kotlin.math.abs(it - (b ushr 24)) < 6 }
        }
        val rows = IntArray(h) { ground(it) ?: -1 }
        if (rows.count { it < 0 } > h / 20) return false
        for (y in 0 until h) for (x in 0 until w) {
            val under = rows[y].coerceAtLeast(0) / 255f
            val c = px[y * w + x]
            val whole = (c ushr 24) / 255f
            val own = (whole - under) / (1 - under)
            px[y * w + x] = if (own < .03f) 0 else {
                fun part(shift: Int) = ((c shr shift and 255) * whole / own).toInt().coerceIn(0, 255) shl shift
                ((own * 255).toInt().coerceAtMost(255) shl 24) or part(16) or part(8) or part(0)
            }
        }
        return true
    }

    /** Paketin listesi ya derlenmiş kaynak ya da assets içinde düz XML'dir. */
    private fun open(res: Resources, pack: String, file: String, tag: (XmlPullParser) -> Unit) {
        fun parse(x: XmlPullParser) { while (x.next() != XmlPullParser.END_DOCUMENT) if (x.eventType == XmlPullParser.START_TAG) tag(x) }
        val id = res.getIdentifier(file, "xml", pack)
        if (id != 0) res.getXml(id).use(::parse)
        else res.assets.open("$file.xml").use { s -> parse(XmlPullParserFactory.newInstance().newPullParser().apply { setInput(s, null) }) }
    }

    private fun read(ctx: Context, pack: String): Filter {
        val exact = HashMap<ComponentName, MutableList<String>>()
        val loose = HashMap<String, MutableList<String>>()
        open(ctx.packageManager.getResourcesForApplication(pack), pack, "appfilter") { x ->
            val name = x.getAttributeValue(null, "drawable")
            val c = x.getAttributeValue(null, "component")?.substringAfter('{', "")?.substringBefore('}')?.let(ComponentName::unflattenFromString)
            if (x.name == "item" && name != null && c != null) {
                exact.getOrPut(c) { ArrayList(1) } += name
                loose.getOrPut(c.packageName) { ArrayList(1) } += name
            }
        }
        return Filter(pack, exact, loose)
    }
}
