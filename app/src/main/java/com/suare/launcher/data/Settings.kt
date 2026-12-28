package com.suare.launcher.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom

enum class SortMode(private val tr: String, private val en: String) {
    MANUAL("Elle", "Manual"), USAGE("Sık kullanılan", "Most used"), NAME("Alfabetik", "Alphabetical");

    val label get() = say(tr, en)
}
enum class SliceSize(val label: String, val width: Float) { S("İnce", 46f), M("Orta", 62f), L("Geniş", 84f) }

@Immutable
@Serializable
data class Config(
    /** Bütün uygulamaların elle dizilmiş sırası; boşsa Apps ilk taramada doldurur. */
    val order: List<String> = emptyList(),
    /** Baş köşedeki uygulama: perdede kendi dilimi olur, içerikleri öne geçer. null: ilk uygulama. */
    val primary: String? = null,
    /** 1.x'teki dock; yalnızca sıraya taşınmak için okunur. */
    val dock: List<String>? = null,
    val hidden: Set<String> = emptySet(),
    val locked: Set<String> = emptySet(),
    val launches: Map<String, Int> = emptyMap(),
    val banners: Map<String, String> = emptyMap(),
    /** Uygulamaya özel ikon: "std" kendi afişi, "face:<paket>" Suare ikonu, "pack:<paket>/<çizim>" ikon paketi,
     *  "auto" yüklenmiş görsele rağmen düzenin ikonu. Kayıt yoksa varsa yüklenen görsel, yoksa düzenin ikonu. */
    val icons: Map<String, String> = emptyMap(),
    /** Bütün uygulamalara uygulanan ikon paketi; [icons]'ta kaydı olanlara ve pakette bulunmayanlara dokunmaz */
    val pack: String? = null,
    /** Standart düzende uygulamaların kendi afişleri yerine Suare'nin ikonları */
    val faces: Boolean = false,
    /** Uygulamalar bir radyo kadranı gibi tek panele basılıdır */
    val dial: Boolean = false,
    /** Ortada tek ekran, altında kanal tuşları; [dial] ile birlikte açık olmaz */
    val tube: Boolean = false,
    /** Tüpte yayını olmayan uygulamanın karı: 0 kapalı, 1 hafif, 2 yoğun */
    val snow: Int = 1,
    val pin: String? = null,
    /** Arayüz dili: "tr", "en" ya da boş (televizyonun dili) */
    val language: String = "",

    val backdrop: String = TONE,
    val photo: String? = null,
    val accent: Int = 0,
    val corner: Int = 10,
    /** Yazı tipi; ui/Theme.kt içindeki Fonts sırası */
    val font: Int = 3,
    /** Kullanıcının telefondan eklediği yazı tipi dosyası ve adı */
    val userFont: String? = null,
    val userFontName: String = "",
    /** 2.4 ve öncesinin dilim genişliği; eski ayar dosyaları okunabilsin diye durur. */
    val slice: SliceSize = SliceSize.M,
    /** Afişler odaktakinin arkasına mı saklanır, yoksa yan yana mı durur? */
    val deck: Boolean = false,
    val columns: Int = 6,
    /** Standart düzende uygulama adları: 0 kapalı, değilse her ikonun altında (1, eski sürümlerin başlıktaki adı) */
    val appNames: Int = 1,
    /** Odaktaki afişin üstünden geçen cam parıltısı */
    val glass: Boolean = true,
    val performance: Boolean = false,

    val shelfChannels: Boolean = true,
    val capture: Boolean = true,
    /** Kullanıcının kendi TMDB anahtarı; yoksa afiş aranmaz */
    val tmdb: String? = null,
    val findPosters: Boolean = true,
    /** Yapımları İzlemeye Devam Et'te gösterilmeyen uygulamalar */
    val shelfMuted: Set<String> = emptySet(),
    /** Yapımları Keşfet'te gösterilmeyen uygulamalar */
    val discoverMuted: Set<String> = emptySet(),
    val dismissed: Set<String> = emptySet(),

    val sort: SortMode = SortMode.MANUAL,

    val clock24: Boolean = true,
    val showDate: Boolean = true,
    /** Saat, tarih ve hava ayrı ayrı sola ya da sağa (düğmelerin soluna) alınır. null: saatin yanında. */
    val clockRight: Boolean = false,
    val dateRight: Boolean? = null,
    val weatherRight: Boolean? = null,
    val city: String = "",
    val lat: Double? = null,
    val lon: Double? = null,

    val ambientMinutes: Int = 5,
    val homeKey: Boolean = true,
    /** Yeni sürümü günde bir kez GitHub'a sor */
    val updates: Boolean = true,
    /** Tasarım kuşağı; eski ayar dosyalarını yeni arayüze taşımak için. */
    val design: Int = 1,
) {
    val dateOnRight get() = dateRight ?: clockRight
    /** Uygulamalar tek sıra mı? Değilse standart düzendeki gibi satır satırdır. */
    val strip get() = dial || tube
    val weatherOnRight get() = weatherRight ?: clockRight
}

/** Zemin rengi seçili içerikten gelir. */
const val TONE = "icerik"
/** Zemin, odaktaki afişin buğulu hâli. */
const val HAZE = "afis"
/** Zemin, odaktaki afişin kendisi: hafif bulanık ve kısık. */
const val BLUR = "afis-bulanik"

object Settings : JsonStore<Config>("settings.json", Config.serializer(), Config()) {
    fun migrate() {
        if (value.design < 2) update { it.copy(design = 2, backdrop = TONE, accent = 0, corner = 10, order = (it.dock.orEmpty() + it.order).distinct(), dock = null) }
        // Döşemeler artık geniş afiş; eski dokuzlu düzende küçücük kalırlar.
        if (value.design < 3) update { it.copy(design = 3, columns = if (it.columns == 9) 6 else it.columns) }
        // İki satırın uygulama listesi ayrıldı; önceden kapatılanlar ikisinde de kapalı kalır.
        if (value.design < 4) update { it.copy(design = 4, discoverMuted = it.discoverMuted + it.shelfMuted) }
    }

    /** "tuz:özet" biçiminde saklanır; amaç çocuk kilidi, kasa değil. */
    fun hashPin(pin: String, salt: String = ByteArray(8).also { SecureRandom().nextBytes(it) }.hex()): String =
        salt + ":" + MessageDigest.getInstance("SHA-256").digest((salt + pin).encodeToByteArray()).hex()

    fun checkPin(pin: String): Boolean {
        val stored = value.pin ?: return true
        return hashPin(pin, stored.substringBefore(':')) == stored
    }

    /** Yedeği yükler. PIN ve bu cihaza özgü dosya yolları yedekten alınmaz. */
    fun restore(text: String) {
        val c = decode(text)
        update { c.copy(pin = it.pin, locked = it.locked, photo = it.photo, banners = it.banners, userFont = it.userFont, userFontName = it.userFontName, tmdb = it.tmdb) }
        migrate()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
}
