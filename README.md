# WordBee

Ekrandaki yazıyı olduğu yerde çeviren uygulama. Tek Android Studio projesi, Android ve iOS (Kotlin Multiplatform, Compose Multiplatform).

- Paket / bundle ID: `com.gursoft.wordbee`
- Android 8.0 ve üstü, iOS 26 ve üstü (yüzen sonuç penceresi ve arka planda Apple çevirisi iOS 26 ile geldi)
- Arayüz: Türkçe ve İngilizce, açık ve koyu tema

## Android'de çalıştırma

1. Android Studio'da **Open** ile bu klasörü açın, Gradle eşitlemesini bekleyin.
2. Telefonu bağlayıp `composeApp` ile **Run**.
3. Uygulamada dilleri indirin, **Arı düğmesini aç**a dokunun, izinleri verin.

APK ve AAB: `./scripts/build-apk.sh` (çıktı `dist/`). Mağaza imzası için köke `keystore.properties` koyun:
`storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

## iOS'ta çalıştırma

Mac'te:

```
brew install xcodegen cocoapods
cd iosApp && xcodegen && pod install
open iosApp.xcworkspace
```

Google ML Kit yüzünden gerçek iPhone'da deneyin, Apple Silicon simülatöründe derlenmeyebilir.

Mac yoksa: projeyi GitHub'a yükleyin, `build.yml` APK'yı, `ios-release.yml` imzalı IPA'yı üretir (Actions > son çalışma > Artifacts). İkincisini elle çalıştırıp `upload` alanına 1 yazarsanız App Store Connect'e de yükler.

### Kestirmeyi hazırlama (bir kez)

Apple, uygulamaların kendi kestirmesini hazır kurmasına izin vermiyor; bağlantıyı bir iPhone'dan oluşturmanız gerekir.

1. WordBee yüklü iPhone'da **Kestirmeler** > **+**.
2. **Ekran Resmi Çek** eylemini ekleyin.
3. WordBee'nin **Ekran resmini çevir** eylemini ekleyin.
4. Adını **WordBee** yapın, çalıştırıp deneyin.
5. **Paylaş** > **iCloud Bağlantısını Kopyala**.
6. Bağlantıyı `composeApp/src/commonMain/kotlin/com/gursoft/wordbee/AppConfig.kt` içindeki `SHORTCUT_URL` alanına yapıştırın.

Alan boşken uygulama kullanıcıya elle kurma adımlarını gösterir, yani uygulama bağlantısız da çalışır.

## Yayından önce

- `AppConfig.kt`: `SHORTCUT_URL`, `APP_STORE_URL`
- Gizlilik politikasını web sitenizde yayımlayın (metni: `data/LegalTexts.kt`), mağazalar adres ister.
- Google Play: ön plan hizmeti türü `mediaProjection` için kısa bir tanıtım videosu istenir.

## Yapı

```
composeApp/src/
  commonMain/   ekranlar, tasarım, diller, paragraf birleştirme (core/ScreenLayout.kt)
  commonTest/   paragraf ve renk testleri
  androidMain/  arı düğmesi, ekran yakalama, ML Kit, Hızlı Ayarlar kutucuğu
  iosMain/      Swift köprüsü (IosNative)
iosApp/iosApp/  Kestirme eylemi, Vision, Apple ve Google çeviri, yüzen pencere
```

Yeni arayüz dili: `i18n/Lang.kt` içindeki `extra` tablosu.

## Bilinen sınırlar

- Android'de Kiril, Arap ve Yunan alfabesi gibi yazılar ekrandan okunamaz (ML Kit desteklemiyor); bu dillere çeviri yapılır.
- Ekranını gizleyen uygulamalar (banka, bazı film uygulamaları) çevrilemez.
- Android 15'te ekran kilitlenince sistem ekran paylaşımını keser, arı düğmesi yeniden açılmalıdır.
