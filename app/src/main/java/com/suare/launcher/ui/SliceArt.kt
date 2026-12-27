package com.suare.launcher.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.FaceDetector
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import com.suare.launcher.data.Apps
import com.suare.launcher.data.ShelfItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Yarı saydam bir dilimde alttaki katmanın saydamlığı: iki katmanın toplam örtüsü geçiş boyunca hep [a] kalır.
 * İkisi de [a] ile çizilirse üst üste binip dilimi bir an parlatırlar.
 */
fun beneath(a: Float, over: Float) = if (a * over >= .999f) 0f else a * (1f - over) / (1f - a * over)

/** Kapalı dilimin görselde baktığı yer (0..1). Önizleme ve tam boy aynı nesneyi paylaşır. */
class Focal(at: Float) { val x = Animatable(at) }

/** Kapalı dilimin dikey afişi; bütün hâliyle. */
class Tall(val bitmap: Bitmap) {
    private val matrix = Matrix()
    private val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, box: RectF, radius: Float, a: Float) {
        val scale = maxOf(box.height() / bitmap.height, box.width() / bitmap.width)
        matrix.setScale(scale, scale)
        // Dilim genişlerken afişin üst yarısı (yüzler) yerinde kalsın.
        matrix.postTranslate(box.left - (bitmap.width * scale - box.width()) / 2, box.top - (bitmap.height * scale - box.height()) * .3f)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.alpha = (a * 255).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(box, radius, radius, paint)
    }

    /** Kutu dikeyken afiş, genişledikçe yatay görsel. */
    fun weight(box: RectF): Float {
        val t = ((1.15f - box.width() / box.height()) / .38f).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }
}

/** Bir dilimin çizime hazır görseli. Karartma içine pişmiştir; ekranda tek doku olarak çizilir. */
class SliceArt(val bitmap: Bitmap?, val logo: Bitmap?, val focal: Focal, val tone: Tone, ready: Boolean = false, private val under: SliceArt? = null, val tall: Tall? = null,
    /** Logonun küçük kartlara birebir hazırlanmış boyları, büyükten küçüğe */
    val marks: List<Bitmap> = emptyList()) {
    /** Bu ende en net duran logo: GPU büyük görseli küçülürken pikselleri atlar, hazır boyda atlamaz. */
    fun mark(width: Float): Bitmap? = marks.lastOrNull { it.width >= width * .97f } ?: logo

    val alpha = Animatable(if (ready) 1f else 0f)
    /** Arkasını tümüyle örtüyor mu? */
    val solid: Boolean get() = cover >= 1f
    /** Katmanların birlikte örtme oranı */
    val cover: Float get() = under?.cover?.let { it + (1f - it) * alpha.value } ?: alpha.value
    private val matrix = Matrix()
    private val shader = bitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /**
     * Dilim bir pencere gibidir: görsel yerinde durur, pencere genişler. Kapalıyken en dolu bölgeyi
     * (çoğunlukla yüz) gösterir, açıldıkça ortalanır.
     */
    fun draw(canvas: Canvas, box: RectF, open: Float, radius: Float, a: Float) {
        // Küçücük kartta tam boy doku okumak GPU'yu boşuna yorar; önizleme orada zaten bire birdir.
        val lite = under?.takeIf { it.bitmap != null && it.solid && box.width() < it.bitmap.width }
        if (lite != null) return lite.draw(canvas, box, open, radius, a)
        val t = if (tall == null) 0f else tall.weight(box) * cover
        if (t < .999f) wide(canvas, box, open, radius, beneath(a, t))
        if (t > .001f) tall!!.draw(canvas, box, radius, a * t)
    }

    private fun wide(canvas: Canvas, box: RectF, open: Float, radius: Float, a: Float) {
        val b = bitmap ?: return
        if (alpha.value < 1f) under?.wide(canvas, box, open, radius, beneath(a, alpha.value))
        val scale = maxOf(box.height() / b.height, box.width() / b.width)
        val w = b.width * scale
        val h = b.height * scale
        val closed = (focal.x.value * w - box.width() / 2).coerceIn(0f, (w - box.width()).coerceAtLeast(0f))
        val crop = closed + ((w - box.width()) / 2 - closed) * open
        matrix.setScale(scale, scale)
        matrix.postTranslate(box.left - crop, box.top - (h - box.height()) / 2)
        shader!!.setLocalMatrix(matrix)
        paint.shader = shader
        paint.alpha = (a * alpha.value * 255).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(box, radius, radius, paint)
    }
}

/**
 * Yalnızca odağın çevresindeki dilimleri bellekte tutar. İki katmanlıdır: hareket sürerken GPU'ya yalnızca küçük
 * önizlemeler gider, tam boy görsel ekran durunca onun üstüne belirir.
 */
class SliceStore(context: Context, private val scope: CoroutineScope, private val still: suspend () -> Unit) {
    private val context = context.applicationContext
    private val small = mutableStateMapOf<String, SliceArt>()
    private val sharp = mutableStateMapOf<String, SliceArt>()
    private var wantSmall = emptyList<ShelfItem>()
    private var wantSharp = emptyList<ShelfItem>()
    private var instant = false
    /** Bir bölümün ilk görselleri tek tek değil, görünenlerin hepsi hazır olunca birlikte belirir. */
    private inner class Gate(val resume: Boolean, val visible: Int, val patience: Long) {
        val opened = CompletableDeferred<Unit>()
        var up by mutableStateOf(false)
        private var gathering = false
        fun gather() {
            if (gathering || wantSmall.none { it.resume == resume }) return
            gathering = true
            scope.launch {
                withTimeoutOrNull(patience) {
                    snapshotFlow { 
                        wantSmall.filter { it.resume == resume }.take(visible).all { keyOf(it) in small } &&
                            (!resume || wantSharp.firstOrNull { it.resume }?.let { keyOf(it) in sharp || small[keyOf(it)]?.bitmap == null } != false)
                    }.first { it }
                }
                up = true
                opened.complete(Unit)
            }
        }
    }
    private val resumeGate = Gate(true, 6, 3000)
    private val discoverGate = Gate(false, 12, 9000)
    private fun gate(i: ShelfItem) = if (i.resume) resumeGate else discoverGate
    private val busy = HashSet<String>()
    private val failed = HashSet<String>()
    /** Yüzü henüz derinlemesine aranmamış görseller */
    private val unsure = HashMap<String, Focal>()
    private val wakeSmall = List(2) { Channel<Unit>(Channel.CONFLATED) }
    private val wakeSharp = Channel<Unit>(Channel.CONFLATED)
    // Az bellekli kutularda daha küçük görsel
    private val low = context.getSystemService(ActivityManager::class.java).isLowRamDevice
    /** Keşfet dilimi daha alçaktır, 848 piksel orada bire birdir; yer kazandırır, daha çoğu önceden hazır durabilir. */
    private fun fullWidth(i: ShelfItem) = if (i.resume) (if (low) 720 else 1068) else (if (low) 640 else 848)
    /** Hareket sürerken gösterilen boy: GPU'ya takılmadan gidecek kadar küçük, göze batmayacak kadar net. */
    private fun previewWidth(i: ShelfItem) = if (low) 448 else 576

    init {
        wakeSmall.forEach { wake -> scope.launch { while (true) if (!nextSmall()) wake.receive() } }
        scope.launch { while (true) if (!nextSharp() && !nextSearch()) wakeSharp.receive() }
    }

    operator fun get(item: ShelfItem): SliceArt? = if (!gate(item).up) null else keyOf(item).let { sharp[it] ?: small[it] }
    private fun keyOf(i: ShelfItem) = i.id + (i.backdrop ?: i.art) + i.poster.orEmpty()

    /** "Kaldığın yer" dilimlerinin görselleri çizime hazır mı? */
    val ready get() = resumeGate.up

    /** Listeler öncelik sırasındadır: odağa en yakın öğe başta. */
    fun keep(previews: List<ShelfItem>, full: List<ShelfItem>, instant: Boolean) {
        this.instant = instant
        wantSmall = previews
        wantSharp = full
        val s = previews.mapTo(HashSet(), ::keyOf)
        val f = full.mapTo(HashSet(), ::keyOf)
        small.keys.filter { it !in s }.forEach { small.remove(it) }
        sharp.keys.filter { it !in f }.forEach { sharp.remove(it) }
        failed.retainAll(f)
        resumeGate.gather()
        discoverGate.gather()
        wakeSmall.forEach { it.trySend(Unit) }
        wakeSharp.trySend(Unit)
    }

    private suspend fun nextSmall(): Boolean {
        val item = wantSmall.firstOrNull { keyOf(it) !in small && keyOf(it) !in busy } ?: return false
        val key = keyOf(item)
        busy += key
        try {
            val made = attempt { preview(item) } ?: blank(item)
            if (wantSmall.any { keyOf(it) == key }) { small[key] = made; show(made, item) }
        } finally { busy -= key }
        wakeSharp.trySend(Unit)
        return true
    }

    private suspend fun nextSharp(): Boolean {
        fun next() = wantSharp.firstOrNull { val k = keyOf(it); k !in sharp && k !in failed && small[k]?.bitmap != null }
        val first = next() ?: return false
        // Odaktaki afiş perde inmeden net olsun; gerisi önce her yerde bir şey görünsün diye bekler.
        val opening = !resumeGate.up && first.resume && keyOf(first) == wantSharp.firstOrNull { it.resume }?.let(::keyOf)
        if (!opening) { wantSmall.map(::gate).distinct().forEach { it.opened.await() }; still() }
        val item = next() ?: return false
        val key = keyOf(item)
        val base = small[key] ?: return true
        val file = File(shelf, fileOf(item).name + ".full")
        val saved = attempt { if (file.exists()) file.readBytes() else null }
        val baked = if (saved != null) null else attempt { bake(item, fullWidth(item))?.image?.also { keepFull(file, it) } }
        if (saved == null && baked == null) { failed += key; return true }
        if (!opening) still()
        // Beklerken odak uzaklaştıysa GPU'yu hiç yorma.
        if (wantSharp.none { keyOf(it) == key }) return true
        val image = attempt { baked?.onGpu() ?: BitmapFactory.decodeByteArray(saved!!, 0, saved.size, direct()) }
        if (image == null) { file.delete(); failed += key; return true }
        val made = SliceArt(image, base.logo, base.focal, base.tone, under = base, tall = base.tall, marks = base.marks)
        if (wantSharp.any { keyOf(it) == key }) { sharp[key] = made; show(made, item) }
        return true
    }

    private suspend fun show(a: SliceArt, item: ShelfItem) {
        if (instant) a.alpha.snapTo(1f) else scope.launch { gate(item).opened.await(); a.alpha.animateTo(1f, tween(350)) }
    }

    private suspend fun <T : Any> attempt(work: suspend () -> T?): T? =
        try { withContext(backstage) { work() } } catch (e: CancellationException) { throw e } catch (e: Throwable) {
            Log.w("Suare", "Görsel hazırlanamadı", e); null
        }

    private fun blank(item: ShelfItem) = SliceArt(null, null, Focal(.5f), Apps.cachedArt(item.pkg)?.let { Tone.of(it.color) } ?: Tone.Neutral)

    /** Hazır görselin diskteki kopyası: sonraki açılışta indirme, çözme ve yüz arama yapılmaz. */
    private val shelf = File(this.context.cacheDir, "dilim").apply { mkdirs() }
    private fun fileOf(item: ShelfItem): File {
        val id = "12|${previewWidth(item)}|${item.poster}|${item.backdrop}|${item.art}|${item.logo}"
        return File(shelf, MessageDigest.getInstance("SHA-1").digest(id.encodeToByteArray()).joinToString("") { "%02x".format(it) })
    }

    private fun direct() = BitmapFactory.Options().apply { if (Build.VERSION.SDK_INT >= 26) inPreferredConfig = Bitmap.Config.HARDWARE }

    private fun keepFull(f: File, b: Bitmap) {
        runCatching {
            val tmp = File(shelf, f.name + ".tmp")
            tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            tmp.renameTo(f)
        }
    }

    private fun recall(f: File, key: String): SliceArt? = if (!f.exists()) null else runCatching {
        DataInputStream(f.inputStream().buffered()).use { d ->
            val at = Focal(d.readFloat())
            if (!d.readBoolean()) synchronized(unsure) { unsure[key] = at }
            val color = Color(d.readInt())
            val o = direct()
            fun picture(o: BitmapFactory.Options?) = d.readInt().takeIf { it > 0 }?.let { n -> ByteArray(n).also(d::readFully) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size, o)!! }
            val image = picture(o)!!
            val logo = picture(null)
            val marks = marksOf(logo)
            SliceArt(image, logo?.onGpu(), at, Tone.of(color), tall = picture(o)?.let(::Tall), marks = marks)
        }.also { f.setLastModified(System.currentTimeMillis()) }
    }.getOrElse { f.delete(); null }

    private fun store(f: File, image: Bitmap, logo: Bitmap?, focal: Float, sure: Boolean, color: Color, tall: Tall?) {
        runCatching {
            val tmp = File(shelf, f.name + ".tmp")
            DataOutputStream(tmp.outputStream().buffered()).use { d ->
                fun picture(b: Bitmap?, format: Bitmap.CompressFormat) {
                    val bytes = b?.let { ByteArrayOutputStream().also { out -> it.compress(format, 92, out) }.toByteArray() } ?: ByteArray(0)
                    d.writeInt(bytes.size); d.write(bytes)
                }
                d.writeFloat(focal); d.writeBoolean(sure); d.writeInt(color.toArgb())
                picture(image, Bitmap.CompressFormat.JPEG); picture(logo, Bitmap.CompressFormat.PNG)
                picture(tall?.bitmap, Bitmap.CompressFormat.JPEG)
            }
            tmp.renameTo(f)
            val all = shelf.listFiles().orEmpty()
            if (all.size > 260) all.sortedBy { it.lastModified() }.take(all.size - 200).forEach { it.delete() }
        }
    }

    private suspend fun preview(item: ShelfItem): SliceArt? {
        val file = fileOf(item)
        recall(file, keyOf(item))?.let { return it }
        val b = bake(item, previewWidth(item), locate = true) ?: return null
        // Uygulama logoyu afişe gömmüş olabilir; yalnızca temiz görsel varken ayrıca çiz.
        val logo = if (b.clean) item.logo?.let { load(it, 520, 190) } else null
        // Renkli bir logo yapımın kendi rengidir; beyaz ya da gri logoda görsele dön.
        val color = logo?.let(Apps::vivid) ?: b.color
        val poster = item.poster?.let { load(it, 480, 720) }
        val tall = poster?.let(::whole) ?: if (item.resume && !b.clean) fitted(item) else null
        val sure = b.sure || tall != null // dikey afiş varken yatay görsel hiç kırpılmaz
        if ((!b.clean || item.logo == null || logo != null) && (item.poster == null || poster != null)) store(file, b.image, logo, b.focal, sure, color, tall)
        val tone = Tone.of(color)
        val at = Focal(b.focal)
        if (!sure) synchronized(unsure) { unsure[keyOf(item)] = at }
        val marks = marksOf(logo)
        return SliceArt(b.image.onGpu(), logo?.onGpu(), at, tone, tall = tall?.let { Tall(it.bitmap.onGpu()) }, marks = marks)
    }

    /** Ekranın dp başına pikseli; arayüz her zaman 960 dp genişliktedir. */
    private val unit = this.context.resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) } / 960f

    private fun marksOf(logo: Bitmap?): List<Bitmap> = if (logo == null) emptyList() else MARKS.mapNotNull { (w, h) ->
        val s = minOf(w * unit / logo.width, h * unit / logo.height)
        if (s >= .9f) null else shrink(logo, (logo.width * s).roundToInt().coerceAtLeast(1), (logo.height * s).roundToInt().coerceAtLeast(1)).onGpu()
    }

    /** Yarı yarıya inerek küçültür; tek adımda ince çizgiler kaybolur. */
    private fun shrink(src: Bitmap, w: Int, h: Int): Bitmap {
        var b = src
        while (b.width > w * 2 && b.height > h * 2) b = Bitmap.createScaledBitmap(b, (b.width + 1) / 2, (b.height + 1) / 2, true)
        return if (b.width == w && b.height == h) b.copy(Bitmap.Config.ARGB_8888, false) else Bitmap.createScaledBitmap(b, w, h, true)
    }

    /** Dikey afişi olmayan yapım: yatay görsel kırpılmaz, içindeki ad kesilmesin diye karta sığdırılır; boşluğu buğulu hâli doldurur. */
    private suspend fun fitted(item: ShelfItem): Tall? {
        val url = item.art ?: return null
        val src = load(url, 640, 360)?.takeIf { it.width > it.height * 1.2f } ?: return null
        val w = (CLOSED_W * REST * unit).roundToInt().coerceIn(1, if (low) 240 else 480)
        val h = w * 3 / 2
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        load(url, 240, 360, SoftBlur)?.let { c.fill(it, RectF(0f, 0f, w.toFloat(), h.toFloat()), p) }
        c.drawColor(0x4D000000)
        val high = w * src.height / src.width.toFloat()
        val top = (h - high) / 2
        val box = RectF(0f, top, w.toFloat(), top + high)
        c.saveLayer(box, null)
        c.drawBitmap(src, null, box, p)
        val fade = Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(0, -1, -1, 0), floatArrayOf(0f, .09f, .91f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(box, fade)
        c.restore()
        return Tall(out)
    }

    private fun whole(poster: Bitmap): Tall? {
        if (poster.height < poster.width * 1.2f) return null
        // Odakta olmayan afişin ekrandaki eni; bir daha ölçeklenmediği için üstündeki yazı net kalır.
        val w = (CLOSED_W * REST * unit).roundToInt().coerceIn(1, if (low) 240 else poster.width.coerceAtLeast(240))
        return Tall(Bitmap.createScaledBitmap(poster, w, w * poster.height / poster.width, true))
    }

    /** Karartmasız küçük görsel; baş köşenin duvarı için. */
    suspend fun plain(item: ShelfItem): Bitmap? = attempt { (item.backdrop ?: item.art)?.let { load(it, 384, 216) } }

    private val hazes = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(24)

    /** Afişin buğulu, karartılmış hâli. Küçücüktür; GPU büyütürken kendiliğinden yumuşar. */
    suspend fun haze(item: ShelfItem, clear: Boolean) = hazes[keyOf(item) + clear] ?: attempt {
        (item.backdrop ?: item.art)?.let { load(it, if (clear) 640 else 240, if (clear) 360 else 135, if (clear) LightBlur else SoftBlur) }?.let { b ->
            val w = b.width; val h = b.height
            val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
            val room = Tone.of(Apps.dominant(b)).room
            // Aydınlık afiş yazıları boğmasın: parlaklık ortalamaya göre kısılır.
            val mean = px.sumOf { (it shr 16 and 255) * 3 + (it shr 8 and 255) * 6 + (it and 255) } / (px.size * 2550f)
            val gain = (.17f / mean.coerceAtLeast(.05f)).coerceAtMost(.62f)
            for (y in 0 until h) {
                val k = gain * (1f - .45f * (y / (h - 1f))) // aşağı indikçe sönükleşir
                for (x in 0 until w) {
                    val c = px[y * w + x]
                    fun ch(s: Int, base: Float) = ((c shr s and 255) * k + base * 255 * .55f).toInt().coerceIn(0, 255)
                    px[y * w + x] = (255 shl 24) or (ch(16, room.red) shl 16) or (ch(8, room.green) shl 8) or ch(0, room.blue)
                }
            }
            Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }?.also { hazes.put(keyOf(item) + clear, it) }

    private class Baked(val image: Bitmap, val focal: Float, val sure: Boolean, val color: Color, val clean: Boolean)

    private suspend fun load(url: String, w: Int, h: Int, blur: Blur? = null): Bitmap? {
        val r = ImageRequest.Builder(context).data(url).size(w, h).allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED)
            .decoderCoroutineContext(backstage)
            .apply { if (blur != null) transformations(blur) }.build()
        return runCatching { context.imageLoader.execute(r).image?.toBitmap() }.getOrNull()?.takeIf { it.width > 1 && it.height > 1 }
    }

    private suspend fun bake(item: ShelfItem, W: Int, locate: Boolean = false): Baked? {
        val H = W * 9 / 16
        // Yüzler küçük görselde kaybolur; yer ararken daha büyüğü okunur (sonuç diskte saklandığı için bir kez).
        val w0 = if (locate && !low) 960 else W
        val clean = item.backdrop?.let { load(it, w0, w0 * 9 / 16) }
        val source = clean ?: item.art?.let { load(it, w0, w0 * 9 / 16) } ?: return null
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val full = RectF(0f, 0f, W.toFloat(), H.toFloat())
        var focal = .5f
        var sure = true
        if (source.width > source.height) {
            c.fill(source, full, p)
            if (locate) { val f = best(facesIn(source, Rect(0, 0, source.width, source.height), 1f)); sure = f != null; focal = f ?: focalPoint(out) }
        } else {
            // Dikey afiş: arkada kendi bulanık hâli, sağda afişin aslı.
            val url = item.backdrop.takeIf { clean != null } ?: item.art!!
            load(url, 240, 360, SoftBlur)?.let { c.fill(it, full, p) }
            val w = H * source.width / source.height.toFloat()
            val left = W * .60f
            c.drawBitmap(source, null, RectF(left, 0f, left + w, H.toFloat()), p)
            focal = (left + w / 2) / W
        }
        p.shader = LinearGradient(0f, H * .30f, 0f, H.toFloat(), intArrayOf(0, 0x73000000, 0xE0000000.toInt()), floatArrayOf(0f, .48f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(full, p)
        return Baked(out, focal, sure, Apps.dominant(source), clean != null)
    }

    /** Donanım bitmap'i: Java yığınını boşaltır, GPU'ya bir kez yüklenir. */
    private fun Bitmap.onGpu() = if (Build.VERSION.SDK_INT >= 26) copy(Bitmap.Config.HARDWARE, false)?.also { recycle() } ?: this else this

    private fun Canvas.fill(b: Bitmap, box: RectF, p: Paint) {
        val s = maxOf(box.width() / b.width, box.height() / b.height)
        val w = box.width() / s
        val h = box.height() / s
        val l = (b.width - w) / 2
        val t = (b.height - h) / 2
        drawBitmap(b, Rect(l.toInt(), t.toInt(), (l + w).toInt(), (t + h).toInt()), box, p)
    }

    /** En belirgin yüzün yatay yeri (0..1). Cihazın içinde çalışır; yan yana yüzler birbirini destekler. */
    private fun best(faces: List<Found>): Float? =
        faces.maxByOrNull { f -> f.size + .4f * faces.filter { abs(it.x - f.x) < .05f }.sumOf { it.size.toDouble() }.toFloat() }?.x

    /** Uzaktaki kişiler için: örtüşen parçalar büyütülüp yeniden taranır. Saniyeler sürer. */
    private suspend fun distantFace(src: Bitmap): Float? {
        val w = src.width * 2 / 5
        val h = src.height * 2 / 3
        suspend fun scan(zoom: Float) = buildList {
            for (i in 0..3) for (y in listOf(0, src.height - h)) { still(); addAll(facesIn(src, Rect(i * w / 2, y, i * w / 2 + w, y + h), zoom)) }
        }
        // Büyütme olmayan yüzler de uydurur; gerçek yüz iki ayrı büyütmede aynı yerde çıkar.
        val again = scan(1.9f)
        if (again.isEmpty()) return null
        return best(scan(2.6f).filter { f -> again.any { abs(it.x - f.x) < .012f && abs(it.y - f.y) < .03f && it.size in f.size * .7f..f.size * 1.4f } })
    }

    /** Başka iş kalmadığında bir görselin yüzünü derinlemesine arar; sonuç diske yazılır, bir daha aranmaz. */
    private suspend fun nextSearch(): Boolean {
        val item = wantSmall.firstOrNull { i -> keyOf(i) in small && synchronized(unsure) { keyOf(i) in unsure } } ?: return false
        still()
        val at = synchronized(unsure) { unsure.remove(keyOf(item)) } ?: return true
        val found = attempt { (item.backdrop?.let { load(it, 960, 540) } ?: item.art?.let { load(it, 960, 540) })?.let { distantFace(it) } }
        withContext(backstage) {
            val f = fileOf(item)
            if (f.exists()) runCatching { RandomAccessFile(f, "rw").use { it.writeFloat(found ?: at.x.value); it.writeBoolean(true) } }
        }
        if (found != null) { still(); if (instant) at.x.snapTo(found) else scope.launch { at.x.animateTo(found, tween(900)) } }
        return true
    }

    private class Found(val x: Float, val y: Float, val size: Float)

    private fun facesIn(src: Bitmap, part: Rect, zoom: Float): List<Found> = runCatching {
        val s = Bitmap.createBitmap((part.width() * zoom).toInt() and 1.inv(), (part.height() * zoom).toInt(), Bitmap.Config.RGB_565)
        Canvas(s).drawBitmap(src, part, Rect(0, 0, s.width, s.height), Paint(Paint.FILTER_BITMAP_FLAG))
        val found = arrayOfNulls<FaceDetector.Face>(10)
        val n = FaceDetector(s.width, s.height, found.size).findFaces(s, found)
        s.recycle()
        val mid = PointF()
        found.take(n).filterNotNull().filter { it.confidence() > .45f }
            .map { it.getMidPoint(mid); Found((part.left + mid.x / zoom) / src.width, (part.top + mid.y / zoom) / src.height, it.eyesDistance() / zoom) }
    }.getOrDefault(emptyList())

    /** Yüz bulunamazsa ayrıntının ve ten renginin en yoğun olduğu dikey bant (0..1). Ayaklar öne çıkmasın diye üst yarı daha değerlidir. */
    private fun focalPoint(src: Bitmap): Float {
        val w = 64
        val h = 36
        val s = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h).also { s.getPixels(it, 0, w, 0, 0, w, h) }
        fun lum(i: Int) = (px[i] shr 16 and 255) * 3 + (px[i] shr 8 and 255) * 6 + (px[i] and 255)
        val col = FloatArray(w)
        for (y in 1 until h * 3 / 4) for (x in 1 until w) {
            val i = y * w + x
            val r = px[i] shr 16 and 255; val g = px[i] shr 8 and 255; val b = px[i] and 255
            val skin = r > 80 && r > g + 12 && g > b && r - b in 25..130
            col[x] += (abs(lum(i) - lum(i - 1)) + abs(lum(i) - lum(i - w))) / 10f * (if (skin) 2.5f else 1f) * (if (y < h / 2) 1.6f else .6f)
        }
        val band = 9
        return (band / 2 until w - band / 2).maxBy { m ->
            var e = 0f
            for (x in m - band / 2..m + band / 2) e += col[x]
            e * (1f - .5f * abs(m - w / 2f) / (w / 2f))
        } / w.toFloat()
    }

    companion object {
        /** Görsel hazırlığı, çizim iş parçacıklarının önüne geçmesin. */
        val backstage = Executors.newFixedThreadPool(2) { work ->
            Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); work.run() }, "perde-arkasi").apply { isDaemon = true }
        }.asCoroutineDispatcher()
    }
}
