package com.suare.launcher.data

import com.suare.launcher.SuareApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class WeatherNow(val temp: Int, val code: Int, val day: Boolean)

/** Open-Meteo: anahtar ve hesap istemez. Şehir seçilmedikçe hiçbir istek yapılmaz. */
object Weather {
    val now = MutableStateFlow<WeatherNow?>(null)

    fun init() {
        SuareApp.scope.launch(Dispatchers.IO) {
            Settings.state.map { it.lat to it.lon }.distinctUntilChanged().collectLatest { (lat, lon) ->
                now.value = null
                if (lat == null || lon == null) return@collectLatest
                while (true) {
                    val ok = runCatching {
                        val c = get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day")
                            .getValue("current").jsonObject
                        now.value = WeatherNow(
                            c.getValue("temperature_2m").jsonPrimitive.double.roundToInt(),
                            c.getValue("weather_code").jsonPrimitive.int,
                            c.getValue("is_day").jsonPrimitive.int == 1,
                        )
                    }.isSuccess
                    delay(if (ok) 30 * 60_000L else 60_000L)
                }
            }
        }
    }

    /** Şehri bulup kaydeder; bulunamazsa false. */
    suspend fun setCity(name: String): Boolean = withContext(Dispatchers.IO) {
        if (name.isBlank()) {
            Settings.update { it.copy(city = "", lat = null, lon = null) }
            return@withContext true
        }
        runCatching {
            val r = search(name.trim()) ?: error("bulunamadı")
            val town = r.text("name")!!
            Settings.update {
                it.copy(
                    city = listOfNotNull(town, r.text("admin1")?.takeIf { a -> a != town }).joinToString(", "),
                    lat = r.getValue("latitude").jsonPrimitive.double,
                    lon = r.getValue("longitude").jsonPrimitive.double,
                )
            }
        }.isSuccess
    }

    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.contentOrNull

    /**
     * Aynı adda birçok yer olabilir: önce kutunun ülkesi, sonra o adı taşıyan ilçe ya da il, sonra kalabalık olan.
     * "İstanbul Kadıköy" gibi yazımlar servisin anladığı "Kadıköy, İstanbul" biçiminde de denenir.
     */
    private fun search(name: String): JsonObject? {
        val words = name.split(' ', ',', '/').filter { it.isNotBlank() }
        val forms = buildList {
            add(name)
            if (words.size > 1) { add(words.last() + ", " + words.dropLast(1).joinToString(" ")); add(words.first() + ", " + words.drop(1).joinToString(" ")) }
        }.distinct()
        val home = Locale.getDefault().country
        for (form in forms) {
            val q = URLEncoder.encode(form, "UTF-8")
            val near = if (home.isNotEmpty()) results("name=$q&countryCode=$home") else emptyList()
            val found = near.ifEmpty { results("name=$q") }
            found.maxByOrNull { r ->
                val town = r.text("name")
                (if (town == r.text("admin1")) 2e10 else if (town == r.text("admin2")) 1e10 else 0.0) + (r["population"]?.jsonPrimitive?.doubleOrNull ?: 0.0)
            }?.let { return it }
        }
        return null
    }

    private fun results(query: String) =
        get("https://geocoding-api.open-meteo.com/v1/search?$query&count=20&language=${Lang.locale.language}")["results"]?.jsonArray.orEmpty().map { it.jsonObject }

    private fun get(url: String): JsonObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        try {
            return JsonStore.json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
        } finally {
            c.disconnect()
        }
    }
}
