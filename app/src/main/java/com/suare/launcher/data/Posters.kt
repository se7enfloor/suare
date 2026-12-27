package com.suare.launcher.data

import com.suare.launcher.SuareApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** @param url bulunan dikey afiş; null: aranmış, yok. @param hidden kullanıcı bu afişi istemedi */
@Serializable
data class Found(val url: String? = null, val at: Long = 0, val hidden: Boolean = false)

/**
 * Dikey afiş vermeyen uygulamaların (ör. Prime Video) afişleri TMDB'den tamamlanır. Kullanıcı kendi anahtarını
 * girmedikçe hiçbir istek yapılmaz; aranan her yapım bir kez sorulur, sonucu saklanır.
 */
object Posters : JsonStore<Map<String, Found>>("posters.json", kotlinx.serialization.serializer(), emptyMap()) {
    private const val WEEK = 7 * 24 * 3600_000L

    private fun key(i: ShelfItem) = "${plain(i.title)}|${i.series}"
    private fun wanted(i: ShelfItem) = i.resume && i.film && i.poster == null && plain(i.title).isNotEmpty()

    /** Yapıma saklanmış afişini ekler. */
    fun dress(i: ShelfItem, saved: Map<String, Found>, c: Config): ShelfItem =
        if (!c.findPosters || c.tmdb == null || !wanted(i)) i else saved[key(i)]?.takeIf { !it.hidden }?.url?.let { i.copy(poster = it, borrowed = true) } ?: i

    fun reject(i: ShelfItem) = update { it + (key(i) to (it[key(i)] ?: Found()).copy(hidden = true)) }

    fun start() {
        SuareApp.scope.launch(Dispatchers.IO) {
            combine(Shelf.items, Settings.state) { items, c -> (if (c.findPosters) c.tmdb else null) to items.filter(::wanted).distinctBy(::key) }
                .distinctUntilChanged().collectLatest { (token, items) ->
                    if (token == null) return@collectLatest
                    delay(1500) // liste açılışta birkaç kez değişir
                    for (i in items) {
                        val old = value[key(i)]
                        if (old != null && (old.url != null || old.hidden || System.currentTimeMillis() - old.at < WEEK)) continue
                        // Ağ hatası "yok" sayılmaz; liste bir daha değişince yeniden sorulur.
                        val url = try { find(i, token) } catch (_: IOException) { return@collectLatest } catch (_: RuntimeException) { null }
                        update { m -> (m + (key(i) to Found(url, System.currentTimeMillis()))).let { if (it.size > 400) it.entries.sortedBy { e -> e.value.at }.drop(100).associate { e -> e.key to e.value } else it } }
                        delay(250)
                    }
                }
        }
    }

    /** Anahtarı dener ve kaydeder; boşsa siler. TMDB kabul etmezse false. */
    suspend fun setToken(text: String): Boolean = withContext(Dispatchers.IO) {
        val t = text.trim()
        if (t.isEmpty()) { Settings.update { it.copy(tmdb = null) }; return@withContext true }
        if (t.length !in 20..600 || !t.all { it.isLetterOrDigit() && it.code < 128 || it in "._-" }) return@withContext false
        if (runCatching { get("configuration", "", t) }.isFailure) return@withContext false
        update { m -> m.filterValues { it.url != null || it.hidden } }
        Settings.update { it.copy(tmdb = t, findPosters = true) }
        true
    }

    /** Adı birebir tutan yapımın afişi. Önce arayüzün dilinde aranır, orada afiş de o dildedir. */
    private fun find(i: ShelfItem, token: String): String? {
        val name = plain(i.title)
        val kind = if (i.series) "tv" else "multi"
        val own = if (Lang.locale.language == "tr") listOf("tr-TR", "en-US") else listOf("en-US", "tr-TR")
        for (language in own) {
            val r = get("search/$kind", "query=${URLEncoder.encode(bare(i.title), "UTF-8")}&language=$language&include_adult=false", token)
            r["results"]?.jsonArray.orEmpty().map { it.jsonObject }
                .filter { x -> x.text("poster_path") != null && listOf("name", "title", "original_name", "original_title").any { k -> x.text(k)?.let(::plain) == name } }
                .maxByOrNull { it["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0 }
                ?.let { return "https://image.tmdb.org/t/p/w500" + it.text("poster_path") }
        }
        return null
    }

    private fun JsonObject.text(k: String) = get(k)?.jsonPrimitive?.contentOrNull

    private val season = Regex("""[\s:,(–-]+(season\s*\d+|s\d+|\d+\.?\s*sezon|sezon\s*\d+)\)?\s*$""", RegexOption.IGNORE_CASE)
    private fun bare(s: String) = s.replace(season, "").trim()
    private fun plain(s: String) = Normalizer.normalize(bare(s).lowercase(Locale.ROOT).replace('ı', 'i'), Normalizer.Form.NFD).filter { it.isLetterOrDigit() }

    /** Kısa anahtar adreste, uzun erişim belirteci başlıkta gider. */
    private fun get(path: String, query: String, token: String): JsonObject {
        val long = token.length > 40
        val c = URL("https://api.themoviedb.org/3/$path?$query" + if (long) "" else "&api_key=$token").openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/json")
        if (long) c.setRequestProperty("Authorization", "Bearer $token")
        try {
            // Adres anahtarı taşıyabilir; hata iletisine yazılmaz.
            if (c.responseCode != 200) throw IOException("TMDB ${c.responseCode}")
            return json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
        } finally {
            c.disconnect()
        }
    }
}
