package com.suare.launcher.remote

import com.suare.launcher.data.say
import com.suare.launcher.data.Lang
import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.suare.launcher.data.Apps
import com.suare.launcher.data.JsonStore
import com.suare.launcher.data.Posters
import com.suare.launcher.data.Settings
import com.suare.launcher.data.SortMode
import com.suare.launcher.data.Weather
import com.suare.launcher.system.Sys
import com.suare.launcher.ui.USER_FONT
import com.suare.launcher.ui.userFamily
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Telefondan yönetim için küçük HTTP sunucusu. Yalnızca eşleştirme ekranı açıkken çalışır ve her
 * açılışta değişen anahtar (QR kodunun içinde) olmadan hiçbir isteğe yanıt vermez.
 */
class PhoneServer(private val context: Context, private val onEvent: (String) -> Unit) {
    private val key = ByteArray(6).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private var socket: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())

    /** Bağlantı adresini döndürür; ağ yoksa null. */
    fun start(): String? {
        val host = Sys.localAddress() ?: return null
        val server = (8787..8797).firstNotNullOfOrNull { port ->
            runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(port)) } }.getOrNull()
        } ?: return null
        socket = server
        Thread({
            while (!server.isClosed) {
                val client = try { server.accept() } catch (_: IOException) { break }
                runCatching { pool.execute { client.use(::serve) } }
            }
        }, "phone-server").start()
        return "http://$host:${server.localPort}/?k=$key"
    }

    fun stop() {
        runCatching { socket?.close() }
        pool.shutdownNow()
    }

    private fun event(text: String) = main.post { onEvent(text) }

    private class HttpError(val code: Int, message: String) : Exception(message)

    private fun serve(client: Socket) {
        client.soTimeout = 20_000
        val input = BufferedInputStream(client.getInputStream())
        val out = client.getOutputStream()
        try {
            val (method, target) = input.line().split(' ').let { if (it.size < 3) return else it[0] to it[1] }
            var length = 0L
            var headers = 0
            while (true) {
                val h = input.line()
                if (h.isEmpty()) break
                if (++headers > 100) throw HttpError(431, say("Çok fazla başlık", "Too many headers"))
                if (h.startsWith("content-length:", true)) length = h.substringAfter(':').trim().toLongOrNull() ?: 0
            }
            handle(method, target, length, input, out)
        } catch (e: HttpError) {
            reply(out, e.code, "text/plain", e.message!!.encodeToByteArray())
        } catch (e: IOException) {
            Log.w("Suare", "Telefon bağlantısı kesildi: ${e.message}")
        } catch (e: RuntimeException) {
            Log.w("Suare", "Telefon isteği işlenemedi", e)
            runCatching { reply(out, 400, "text/plain", say("İstek işlenemedi", "The request could not be processed").encodeToByteArray()) }
        }
    }

    private fun handle(method: String, target: String, length: Long, input: InputStream, out: OutputStream) {
        val path = target.substringBefore('?')
        val q = target.substringAfter('?', "").split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        if (!MessageDigest.isEqual(q["k"].orEmpty().encodeToByteArray(), key.encodeToByteArray()))
            throw HttpError(403, say("Bağlantının süresi doldu. TV'deki QR kodunu yeniden okut.", "This link has expired. Scan the QR code on the TV again."))

        fun json(text: String) = reply(out, 200, "application/json", text.encodeToByteArray())
        fun text() = input.readExact(length.capped(1 shl 20)).decodeToString()
        fun ok() = json("{\"ok\":true}")

        when ("$method $path") {
            "GET /" -> {
                event(say("Telefon bağlandı", "Phone connected"))
                reply(out, 200, "text/html", context.assets.open("phone.html").use { it.readBytes() }.decodeToString().replace("<html lang=\"tr\">", "<html lang=\"${Lang.locale.language}\">").encodeToByteArray())
            }
            "GET /api/state" -> json(state())
            "GET /api/icon" -> reply(out, 200, "image/png", Apps.iconPng(q["pkg"].orEmpty()) ?: throw HttpError(404, "yok"))
            "POST /api/config" -> { applyConfig(JsonStore.json.parseToJsonElement(text()).jsonObject); ok() }
            "POST /api/city" -> {
                val found = runBlocking { Weather.setCity(text()) }
                if (!found) throw HttpError(404, say("Şehir bulunamadı", "City not found"))
                event(say("Şehir güncellendi", "City updated")); ok()
            }
            "POST /api/tmdb" -> {
                val typed = text()
                if (!runBlocking { Posters.setToken(typed) }) throw HttpError(422, say("TMDB bu anahtarı kabul etmedi. Anahtarı ve televizyonun internetini kontrol et.", "TMDB did not accept this key. Check the key and the TV's internet connection."))
                event(if (typed.isBlank()) say("TMDB anahtarı silindi", "TMDB key removed") else say("TMDB anahtarı kaydedildi", "TMDB key saved")); ok()
            }
            "POST /api/wallpaper" -> {
                val f = image("wallpaper", input, length)
                Settings.value.photo?.let { File(it).delete() }
                Settings.update { it.copy(photo = f.path, backdrop = "foto") }
                event(say("Arka plan güncellendi", "Background updated")); ok()
            }
            "POST /api/banner" -> {
                val pkg = known(q["pkg"])
                val f = image("banner", input, length)
                Settings.value.banners[pkg]?.let { File(it).delete() }
                Settings.update { it.copy(banners = it.banners + (pkg to f.path), icons = it.icons - pkg) }
                Apps.invalidate(pkg)
                event(say("Afiş güncellendi", "Poster updated")); ok()
            }
            "POST /api/banner/reset" -> {
                val pkg = known(q["pkg"])
                Settings.value.banners[pkg]?.let { File(it).delete() }
                Settings.update { it.copy(banners = it.banners - pkg) }
                Apps.invalidate(pkg); ok()
            }
            "POST /api/font" -> {
                val dir = context.filesDir.resolve("fonts").apply { mkdirs() }
                // Ekrandaki yazı tipi hâlâ okunuyor olabilir; ondan eskiler silinir.
                dir.listFiles()?.filter { it.path != Settings.value.userFont }?.forEach { it.delete() }
                val f = dir.resolve("yazi-${System.currentTimeMillis()}.font")
                f.outputStream().use { input.copyExact(it, length.capped(20 shl 20).toLong()) }
                if (userFamily(f) == null) { f.delete(); throw HttpError(415, say("Bu yazı tipi açılamadı. TTF veya OTF dosyası dene.", "This font could not be opened. Try a TTF or OTF file.")) }
                val name = q["name"].orEmpty().substringBeforeLast('.').filter { it.isLetterOrDigit() || it in " -_" }.trim().take(24).ifEmpty { say("Kendi yazı tipim", "My font") }
                Settings.update { it.copy(font = USER_FONT, userFont = f.path, userFontName = name) }
                event(say("Yazı tipi eklendi", "Font added")); ok()
            }
            "POST /api/font/reset" -> {
                Settings.update { it.copy(font = if (it.font == USER_FONT) 3 else it.font, userFont = null, userFontName = "") }
                event(say("Yazı tipi kaldırıldı", "Font removed")); ok()
            }
            "POST /api/apk" -> {
                val dir = context.cacheDir.resolve("apk").apply { deleteRecursively(); mkdirs() }
                val f = dir.resolve("gelen.apk")
                event(say("APK alınıyor…", "Receiving APK…"))
                f.outputStream().use { input.copyExact(it, length.capped(600 shl 20).toLong()) }
                if (context.packageManager.getPackageArchiveInfo(f.path, 0) == null) {
                    f.delete(); throw HttpError(415, say("Bu dosya geçerli bir APK değil", "This file is not a valid APK"))
                }
                event(say("APK hazır, yükleme onayı bekleniyor", "APK ready, waiting for install approval"))
                main.post { Sys.install(context, f) }
                ok()
            }
            "GET /api/backup" -> json(Settings.encode(Settings.value.copy(pin = null, locked = emptySet(), photo = null, banners = emptyMap(), userFont = null, userFontName = "", tmdb = null)))
            "POST /api/restore" -> {
                Settings.restore(text()); Apps.restyle()
                event(say("Yedek geri yüklendi", "Backup restored")); ok()
            }
            else -> throw HttpError(404, "yok")
        }
    }

    private fun known(pkg: String?) = pkg?.takeIf { p -> Apps.list.value.any { it.pkg == p } } ?: throw HttpError(404, say("Uygulama yok", "No such app"))

    private fun state(): String {
        val c = Settings.value
        return buildJsonObject {
            put("city", c.city)
            put("tmdb", c.tmdb != null)
            put("font", if (c.userFont != null) c.userFontName else "")
            put("order", buildJsonArray { com.suare.launcher.ui.orderedApps(Apps.list.value, c.copy(hidden = emptySet())).map { it.pkg }.forEach { add(JsonPrimitive(it)) } })
            put("hidden", buildJsonArray { c.hidden.forEach { add(JsonPrimitive(it)) } })
            put("apps", buildJsonArray {
                // Kilitli uygulamalar yalnızca PIN ile, TV'den yönetilir.
                Apps.list.value.filter { it.pkg !in c.locked }.forEach {
                    add(buildJsonObject { put("pkg", it.pkg); put("label", it.label); put("custom", it.pkg in c.banners) })
                }
            })
        }.toString()
    }

    private fun applyConfig(o: JsonObject) {
        fun list(name: String) = (o[name] as? JsonArray)?.jsonArray?.map { it.jsonPrimitive.content }
        val installed = Apps.list.value.map { it.pkg }.toSet()
        val order = list("order")?.filter { it in installed }?.distinct()
        val hidden = list("hidden")?.toSet()
        Settings.update { it.copy(order = ((order ?: emptyList()) + it.order).distinct(), sort = if (order != null) SortMode.MANUAL else it.sort, hidden = hidden ?: it.hidden) }
        event(say("Düzen güncellendi", "Layout updated"))
    }

    private fun image(prefix: String, input: InputStream, length: Long): File {
        val dir = context.filesDir.resolve("images").apply { mkdirs() }
        val f = dir.resolve("$prefix-${System.currentTimeMillis()}.img")
        f.outputStream().use { input.copyExact(it, length.capped(25 shl 20).toLong()) }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) { f.delete(); throw HttpError(415, say("Bu görsel açılamadı. JPG veya PNG dene.", "This image could not be opened. Try JPG or PNG.")) }
        // Kutunun belleğini korumak için büyük fotoğrafları TV boyutuna indir.
        val max = if (prefix == "banner") 480 else 1920
        // Telefonlar dik fotoğrafı yatık kaydedip yönünü EXIF'e yazar; yeniden kaydederken bu bilgi kaybolur, o yüzden görsel çevrilir.
        val turn = turn(f)
        val width = if (turn.first % 180 == 0) o.outWidth else o.outHeight
        var sample = 1
        while (width / (sample * 2) >= max) sample *= 2
        val raw = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: run { f.delete(); throw HttpError(415, say("Bu görsel açılamadı. JPG veya PNG dene.", "This image could not be opened. Try JPG or PNG.")) }
        val b = if (turn == 0 to false) raw else android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height,
            android.graphics.Matrix().apply { postRotate(turn.first.toFloat()); if (turn.second) postScale(-1f, 1f) }, true)
        val scaled = if (b.width > max) android.graphics.Bitmap.createScaledBitmap(b, max, max * b.height / b.width, true) else b
        val png = prefix == "banner"
        f.outputStream().use {
            scaled.compress(if (png) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG, 90, it)
        }
        return f
    }

    /** Fotoğrafın düz durması için saat yönünde kaç derece döneceği ve sonra yatayda aynalanıp aynalanmayacağı. */
    private fun turn(f: File): Pair<Int, Boolean> = when (runCatching { ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
        2 -> 0 to true
        3 -> 180 to false
        4 -> 180 to true
        5 -> 90 to true
        6 -> 90 to false
        7 -> 270 to true
        8 -> 270 to false
        else -> 0 to false
    }

    private fun Long.capped(max: Int): Int = if (this in 1..max.toLong()) toInt() else throw HttpError(413, say("Dosya boş ya da çok büyük", "The file is empty or too large"))

    private fun InputStream.line(): String {
        val sb = StringBuilder()
        while (sb.length < 8192) {
            val b = read()
            if (b < 0) throw IOException("kapandı")
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
        }
        throw HttpError(431, say("Başlık çok uzun", "Header too long"))
    }

    private fun InputStream.readExact(n: Int): ByteArray =
        java.io.ByteArrayOutputStream(n).also { copyExact(it, n.toLong()) }.toByteArray()

    private fun InputStream.copyExact(out: OutputStream, n: Long) {
        val buf = ByteArray(64 * 1024)
        var left = n
        while (left > 0) {
            val r = read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (r < 0) throw IOException("yarıda kesildi")
            out.write(buf, 0, r)
            left -= r
        }
    }

    private fun reply(out: OutputStream, code: Int, type: String, body: ByteArray) {
        out.write(
            ("HTTP/1.1 $code X\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
                "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").encodeToByteArray()
        )
        out.write(body)
        out.flush()
    }
}
