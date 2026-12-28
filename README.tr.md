<p align="center"><img src="logo/suare-ikon.svg" width="96" alt=""></p>
<h1 align="center">Suare</h1>
<p align="center">Android TV için, izlediklerini öne alan bir ana ekran.</p>
<p align="center"><a href="README.md">English</a> · Türkçe</p>

![Suare ana ekranı](docs/home.gif)

Suare, uygulamalarının Android TV ile paylaştığı yapımları tek bir İzlemeye Devam Et satırında toplar. Ekranın rengi, o an seçili olandan gelir. Uygulamaların altta, seçtiğin düzende durur.

Suare'yi diğer projem [Nuvio Alpha](https://github.com/se7enfloor/NuvioAlpha) ile birlikte kullanmak için yaptım. İkisi ayrı uygulama ve Suare onsuz da çalışır, ama birbirlerine iyi uyarlar: Nuvio Alpha'yı Baş Köşe'ye koyduğunda logosu satırın başında durur, yarım kalan yapımların da kendi görselleri ve ilerlemeleriyle görünür.

## Düzenler

| Radyo | Tüp |
|---|---|
| ![Radyo düzeni](docs/radio.gif) | ![Tüp düzeni](docs/tube.gif) |
| Uygulamalar kadrandaki istasyonlardır. Birine geldiğinde yapımları üstte görünür. | Eski bir ekran ve kanal tuşu olarak uygulamaların. Gösterecek yapımı olmayanda karlı görüntü çıkar. |

Üçüncü düzen Standart, ilk kayıttaki ızgaradır.

## Özellikler

- İlerlemesini paylaşan bütün uygulamalardan **İzlemeye Devam Et**, bir de önerileriyle Keşfet satırı
- Suare için tek çizgide çizilmiş **183 ikon**. İstersen uygulamanın kendi afişini, bir ikon paketini ya da kendi görselini kullan

  ![İkon değiştirme](docs/icons.gif)
- **Telefondan Yönet**: QR kodu okutup uygulamaları sırala, arka plan, afiş ve yazı tipi yükle, APK gönder, yedek al
- Saat, hava ve afişlerle **Ambiyans** ekranı; Android ekran koruyucusu olarak da çalışır
- PIN kilidi, uygulama gizleme ve zayıf kutular için performans modu
- **Güncelleme**: Suare günde bir kez GitHub'a bakar, yeni sürüm çıkınca haber verir ve onayınla kurar. İstersen kapatabilirsin
- Türkçe ve İngilizce
- Reklam, hesap ve izleme yok

Satırda ne göründüğü uygulamalarına bağlı. Bazıları Android TV ile hiçbir şey paylaşmaz; onlarda kaldığın yeri Oynatma Takibi hatırlayabilir.

## Kurulum

Android 7.0 ve üstü gerekir. Tek APK, 32 ve 64 bit ARM ile x86'yı kapsar. Android 9 ve 11 yüklü 32 bit ARM kutularda denendi; x86 denenmedi. Diğer uygulamaların yapımlarını göstermek için Android 8.0 ve üstü gerekir.

1. Televizyonundaki **Downloader** uygulamasına **4975488** kodunu yaz. Kod her zaman son sürümü indirir. 1.0.2'den eski sürümler güncelleme denetleyemez; 1.0.2'yi bir kez bu yolla kur, ayarların korunur.

   APK'yı [Releases](../../releases) sayfasından da indirebilir ya da adb kullanabilirsin:

   ```sh
   adb connect TV_IP
   adb install -r Suare.apk
   ```

2. Suare'de **Ayarlar > İçerikler** sayfasından **TV Kayıtlarını Oku** ve **Oynatma Takibi** izinlerini ver. Kutunda bu ekranlar yoksa:

   ```sh
   adb shell pm grant com.suare.launcher android.permission.READ_TV_LISTINGS
   adb shell cmd notification allow_listener com.suare.launcher/com.suare.launcher.data.MediaWatcher
   ```

   İkinci komut Android 8.1 ve üstünde çalışır.

3. Ana Ekran tuşu hâlâ eski arayüzü açıyorsa **Ayarlar > Sistem > Ana Ekran Yap > Ana Ekran Tuşu Servisi**'ni aç. Bu, yalnızca tuşla ve güç menüsüyle ilgilenen bir erişilebilirlik servisidir; ekranı okuyamaz.

<details>
<summary>Kutunda erişilebilirlik ekranı yok mu?</summary>

Önce mevcut değere bak. İlk komut `null` dışında bir şey yazarsa onu koru ve Suare'yi `:` ile sonuna ekle.

```sh
adb shell settings get secure enabled_accessibility_services
adb shell settings put secure enabled_accessibility_services com.suare.launcher/com.suare.launcher.system.HomeKeyService
adb shell settings put secure accessibility_enabled 1
```
</details>

## Derleme

JDK 17 ve Android SDK gerekir; `local.properties` içinde `sdk.dir` tanımlı olmalı.

```sh
./gradlew :app:assembleRelease
```

`keystore/` klasörü yoksa uygulama senin debug anahtarınla imzalanır; bu yüzden yayınlanan APK'nın üstüne kurulamaz.

## Emeği geçenler

- Yazı tipleri: Figtree ve Funnel Display (OFL)
- Arayüz simgeleri: Phosphor (MIT)
- Hava durumu: Open-Meteo (CC BY 4.0)
- Bu ürün TMDB API'sini kullanır; TMDB tarafından desteklenmez ya da onaylanmaz.
- Kayıtlarda temsilî uygulamalar ve örnek veriler var. Görseller Blender Foundation'ın açık filmlerinden: *Spring*, *Cosmos Laundromat*, *Tears of Steel*, *Sintel*, *Big Buck Bunny*, *Elephants Dream* (CC BY ve CC BY-SA, Wikimedia Commons). Kayıtlar CC BY-SA 4.0 ile paylaşılıyor.

Suare bağımsız bir projedir. Uygulama adları ve markalar sahiplerine aittir; ikonlar resmî logo değil, Suare'nin kendi yorumlarıdır.

## Lisans

[GPL-3.0](LICENSE). Yazı tipleri ve simgeler için: [THIRD_PARTY.md](THIRD_PARTY.md).
