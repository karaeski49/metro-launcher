# Metro Launcher (Windows Phone tarzı)

Android için Windows Phone / Metro görünümlü ana ekran. Hiçbir dış kütüphane kullanmaz.
Samsung Galaxy M31 + crDroid için yazıldı (Android 8.0+ üzerinde çalışır).

## Özellikler

- Siyah zemin, düz renkli kutucuklar, ince yazı tipi, küçük harfli kutucuk adları
- 6 sütunlu Metro ızgarası: küçük (1x1), orta (2x2), geniş (4x2)
- Kutucuğa dokununca hafif 3B eğilme efekti
- Rastgele kutucuklar arada çevrilir (simge ↔ uygulama adı)
- Canlı saat kutucuğu
- Sağa kaydır veya sağ alttaki oka dokun: alfabetik uygulama listesi
- Listede harf başlığına dokun: harf atlama ekranı
- Listede uygulamaya uzun bas: başlangıca sabitle / kaldır / uygulama bilgisi
- Kutucuğa uzun bas: düzenleme modu (sürükleyerek sırala, ✕ kaldır, ↔ boyutlandır, ● renk değiştir)
- Başlangıç ekranında boş bir yere uzun bas: vurgu rengini seç (20 Windows Phone rengi)
- Bildirim sayaçları: kutucuğun köşesinde okunmamış bildirim sayısı (bir kerelik izin gerekir: boş yere uzun bas → "bildirim sayaçlarını aç" → Metro Launcher'ı aç)
- Duvar kâğıdı: boş yere uzun bas → "arka plan: duvar kâğıdını göster" (kutucuklar hafif saydam olur)
- Uygulama listesinin üstünde arama kutusu (yazdıkça süzer)
- Duvar kâğıdı açıkken sayfalar arasında kaydırınca duvar kâğıdı hafifçe kayar (parallax)
- Son uygulamalar: başlangıç ekranının sol altındaki ≡ düğmesi (ya da boş yere uzun bas → "son uygulamalar"). Her uygulamayı ✕ ile ya da "tümünü kapat" ile arka plandan kapatabilirsin. İlk kullanımda "kullanım erişimi" izni ister.
  Not: Bu, sistemin kendi görev tuşunun yerine geçmez; Android normal uygulamaların onu devralmasına izin vermez. Kapatma, arka plandaki işlemleri sonlandırır; ön plandaki uygulamayı kapatamaz.
- Akıcı animasyonlar (Windows Phone "turnstile"): kutucuklar ekranın sol kenarından dönerek girer, uygulama açılırken sola dönerek çıkar; liste satırları sağdan kayarak gelir; kutucuğu bırakınca yaylı geri dönüş; uzun basınca titreşim
- Kendimize özgü kutucuklar: **Tarih** (büyük gün sayısı, dokununca takvim) ve **Pil** (yüzde + şarj durumu, dokununca pil ekranı). Boş yere uzun bas → "tarih kutucuğu ekle" / "pil kutucuğu ekle"
- Ana ekran tuşu her zaman başlangıç ekranına döner

## Derleme

### Yol 1: Android Studio
1. Klasörü Android Studio ile aç, Gradle senkronizasyonunu bekle.
2. Telefonu USB ile bağla (USB hata ayıklama açık), Run'a bas.

### Yol 2: GitHub Actions (bilgisayarsız APK)
1. Bu klasörü yeni bir GitHub deposuna yükle.
2. Actions sekmesinde "Build APK" iş akışı otomatik çalışır (ya da elle başlat).
3. Bitince "MetroLauncher" çıktısından `app-release.apk` dosyasını indir ve telefona kur.

### İmza ve güncelleme
APK, `keystore/metro.jks` ile her derlemede aynı anahtarla imzalanır; yeni sürümler eskisinin üstüne sorunsuz kurulur.
Daha önce başka bir imzayla kurduğun sürüm varsa, bir kereliğine onu sil.
Anahtar depoda durduğu için depoyu **özel (private)** tut. Bu anahtarı Play Store gibi herkese açık dağıtım için kullanma.

## Varsayılan ana ekran yapma
Ayarlar → Uygulamalar → Varsayılan uygulamalar → Ana ekran uygulaması → Metro Launcher.
(Ya da ana ekran tuşuna basınca çıkan seçiciden "Her zaman" de.)

## Dosyalar
- `MainActivity.kt`: ana mantık, uygulama listesi, düzenleme modu
- `TileViews.kt`: kutucuk görünümü ve yerleşim (ızgara + sürükle-bırak)
- `PagerLayout.kt`: iki sayfalı kaydırma
- `Rows.kt`: uygulama listesi satırları
- `Models.kt`: veri sınıfları, renk paleti, kayıt
