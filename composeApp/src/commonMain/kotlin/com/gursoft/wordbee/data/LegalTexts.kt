package com.gursoft.wordbee.data

import com.gursoft.wordbee.AppConfig
import com.gursoft.wordbee.i18n.t

class LegalText(val id: String, val title: String, val parts: List<Pair<String, String>>)

fun legalTexts(): List<LegalText> = listOf(
    LegalText(
        "privacy", t("Gizlilik politikası", "Privacy policy"),
        listOf(
            t("Ekran görüntüleri", "Screenshots") to t(
                "Metin tanıma ve çeviri telefonunuzda yapılır. Ekran görüntüleri, okunan yazılar ve çeviriler Gursoft'a ya da başka bir sunucuya gönderilmez.",
                "Text recognition and translation run on your phone. Screenshots, recognized text and translations are not sent to Gursoft or any other server.",
            ),
            t("Telefonda tutulanlar", "What stays on your phone") to t(
                "Yalnız son çevirinin görüntüsü uygulamanın geçici klasöründe tutulur ve yeni çeviride üzerine yazılır. Dil seçimi gibi ayarlar telefonda saklanır. Uygulamayı silince hepsi silinir.",
                "Only the image of your latest translation is kept in the app's temporary folder, and the next one replaces it. Settings such as your languages are stored on the phone. Deleting the app deletes all of it.",
            ),
            t("Tarayıcı", "Browser") to t(
                "Sayfalar doğrudan kendi sitelerinden, adres çubuğundaki aramalar Google'dan açılır; bu siteler kendi gizlilik kurallarını uygular. Sayfanın yazısı telefonunuzda çevrilir. Çerezler telefonda kalır, tarayıcının ilk ekranından silinebilir. Gursoft gezdiğiniz sayfaları görmez.",
                "Pages load directly from their own sites, and searches in the address bar open in Google; those sites follow their own privacy rules. The page's text is translated on your phone. Cookies stay on the phone and can be cleared from the browser's first screen. Gursoft doesn't see the pages you visit.",
            ),
            t("Dil dosyaları", "Language files") to t(
                "Dil dosyaları Google'ın ya da Apple'ın sunucularından indirilir. Google ML Kit, kitaplığın çalışmasıyla ilgili kullanım ve tanılama verilerini Google'a gönderebilir; bunlar ekran içeriğinizi kapsamaz.",
                "Language files are downloaded from Google's or Apple's servers. Google ML Kit may send Google usage and diagnostic data about how the library performs; this does not include what's on your screen.",
            ),
            t("İzinler", "Permissions") to t(
                "Ekran paylaşma (Android) ve ekran resmi (iPhone) yalnız siz çeviri başlattığınızda kullanılır. Fotoğraf izni yalnız sonucu kaydetmek içindir.",
                "Screen sharing (Android) and screenshots (iPhone) are used only when you start a translation. Photo access is only for saving a result.",
            ),
            t("İletişim", "Contact") to AppConfig.SUPPORT_EMAIL,
        ),
    ),
    LegalText(
        "disclaimer", t("Sorumluluk reddi", "Disclaimer"),
        listOf(
            t("Çeviri doğruluğu", "Accuracy") to t(
                "Çeviriler otomatik üretilir ve yanlış ya da eksik olabilir. Sağlık, hukuk, para veya güvenlikle ilgili kararlarda WordBee'nin çevirisine dayanmayın; bir uzmana ya da yeminli çevirmene danışın.",
                "Translations are automatic and can be wrong or incomplete. Don't rely on WordBee for medical, legal, financial or safety decisions; ask a professional or a certified translator.",
            ),
            t("Başkalarının içerikleri", "Other people's content") to t(
                "Çevirdiğiniz içeriğin hakları sahibine aittir. Çevirileri kaydeder ya da paylaşırken bu haklara uymak sizin sorumluluğunuzdadır.",
                "Rights in the content you translate belong to its owner. You're responsible for respecting them when you save or share a translation.",
            ),
            t("Markalar", "Trademarks") to t(
                "Google ve ML Kit, Google LLC'nin; Apple, iPhone ve AssistiveTouch, Apple Inc.'in markalarıdır. WordBee bu şirketlerle bağlantılı değildir.",
                "Google and ML Kit are trademarks of Google LLC. Apple, iPhone and AssistiveTouch are trademarks of Apple Inc. WordBee is not affiliated with either company.",
            ),
        ),
    ),
    LegalText(
        "licenses", t("Açık kaynak lisansları", "Open source licenses"),
        listOf(
            "Onest" to "SIL Open Font License 1.1",
            "Lucide" to "ISC License",
            "Compose Multiplatform, Kotlin, kotlinx" to "Apache License 2.0",
            "AndroidX" to "Apache License 2.0",
        ),
    ),
)
