package com.suare.launcher.data

import android.content.Context
import android.util.Log
import com.suare.launcher.BuildConfig
import com.suare.launcher.SuareApp
import com.suare.launcher.system.Sys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** @param last son başarılı denetimin zamanı, @param found o denetimde bulunan yeni sürüm */
@Serializable
data class UpdateState(val last: Long = 0, val found: Release? = null)

@Serializable
data class Release(val version: String, val url: String, val sha256: String, val size: Long, val notes: String)

/**
 * GitHub'daki son sürümü günde bir kez sorar. İndirme ve kurulum yalnızca kullanıcı isteyince başlar; son onay
 * Android'in kendi kurulum ekranındadır ve farklı imzalı bir APK'yı sistem zaten kurmaz.
 */
object Updates : JsonStore<UpdateState>("update.json", UpdateState.serializer(), UpdateState()) {
    enum class Step { IDLE, CHECKING, LOADING, FAILED }

    private const val LATEST = "https://api.github.com/repos/se7enfloor/suare/releases/latest"
    private const val DAY = 24 * 3600_000L

    val step = MutableStateFlow(Step.IDLE)
    /** İndirmenin yüzdesi */
    val percent = MutableStateFlow(0)
    private val busy = Mutex()
    private lateinit var context: Context

    fun start(ctx: Context) {
        context = ctx
        // Güncelleme kurulduysa bekleyen kayıt ve indirilen dosya artık gereksiz.
        if (value.found?.let { newer(it.version) } == false) update { it.copy(found = null) }
        SuareApp.scope.launch(Dispatchers.IO) {
            file().delete()
            delay(20_000) // açılışla yarışmasın
            while (true) {
                val age = System.currentTimeMillis() - value.last
                if (Settings.value.updates && (age > DAY || age < 0)) check()
                delay(3600_000)
            }
        }
    }

    private fun file() = File(context.cacheDir, "apk/suare.apk")

    /** @return denetim yapılabildiyse true; sonuç [value] içindedir */
    suspend fun check(): Boolean = withContext(Dispatchers.IO) {
        if (!busy.tryLock()) return@withContext false
        try {
            step.value = Step.CHECKING
            val body = open(LATEST) { it.inputStream.bufferedReader().readText() }
            val r = json.decodeFromString(Answer.serializer(), body)
            val apk = r.assets.firstOrNull { it.name == "Suare.apk" } ?: r.assets.firstOrNull { it.name.endsWith(".apk") }
            val version = r.tag_name.removePrefix("v")
            val found = apk?.takeIf { newer(version) }?.let { Release(version, it.browser_download_url, it.digest.orEmpty().removePrefix("sha256:"), it.size, r.body.orEmpty().trim()) }
            update { UpdateState(System.currentTimeMillis(), found) }
            step.value = Step.IDLE
            true
        } catch (e: Exception) {
            Log.w("Suare", "Güncelleme denetlenemedi", e)
            step.value = Step.IDLE
            false
        } finally { busy.unlock() }
    }

    /** İndirir, denetler ve Android'in kurulum ekranını açar. */
    suspend fun install(r: Release) {
        if (!busy.tryLock()) return
        try {
            percent.value = 0
            step.value = Step.LOADING
            val f = file()
            withContext(Dispatchers.IO) {
                f.parentFile?.mkdirs()
                val sum = MessageDigest.getInstance("SHA-256")
                open(r.url) { c ->
                    c.inputStream.use { from -> f.outputStream().use { to ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = from.read(buffer)
                            if (n < 0) break
                            to.write(buffer, 0, n); sum.update(buffer, 0, n)
                            done += n
                            if (r.size > 0) percent.value = (done * 100 / r.size).toInt().coerceAtMost(100)
                        }
                    } }
                }
                check(sum.digest().joinToString("") { "%02x".format(it) } == r.sha256) { "Dosya özeti tutmuyor" }
                check(context.packageManager.getPackageArchiveInfo(f.path, 0)?.packageName == context.packageName) { "Başka bir uygulamanın paketi" }
            }
            step.value = Step.IDLE
            withContext(Dispatchers.Main) { Sys.install(context, f) }
        } catch (e: Exception) {
            step.value = Step.FAILED
            Log.w("Suare", "Güncelleme indirilemedi", e)
            file().delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally { busy.unlock() }
    }

    private fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }

    internal fun newer(version: String): Boolean {
        val a = parts(version); val b = parts(BuildConfig.VERSION_NAME)
        for (i in 0 until maxOf(a.size, b.size)) { val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
        return false
    }

    private fun <T> open(url: String, read: (HttpURLConnection) -> T): T {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Suare")
        try { return read(c) } finally { c.disconnect() }
    }

    @Suppress("PropertyName")
    @Serializable
    private class Answer(val tag_name: String, val body: String? = null, val assets: List<Asset> = emptyList())
    @Suppress("PropertyName")
    @Serializable
    private class Asset(val name: String, val size: Long = 0, val digest: String? = null, val browser_download_url: String)
}
