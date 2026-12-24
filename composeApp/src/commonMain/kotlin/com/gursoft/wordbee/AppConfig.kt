package com.gursoft.wordbee

/** Yayından önce doldurulacak adresler. */
object AppConfig {
    const val SUPPORT_EMAIL = "info@gursoft.com"
    const val WEBSITE = "https://www.gursoft.com"

    /**
     * iOS: kendi iPhone'unuzda hazırladığınız "Translate Screen" kestirmesinin iCloud bağlantısı
     * (https://www.icloud.com/shortcuts/...). Boşken uygulama, kestirmeyi elle kurma adımlarını gösterir.
     */
    const val SHORTCUT_URL = "https://www.icloud.com/shortcuts/4fb4300e5ee54191a943a3559f1902da"

    /** Tarayıcının adres çubuğuna adres yerine sözcük yazılınca açılan arama */
    const val SEARCH_URL = "https://www.google.com/search?q="

    /** App Store / Google Play bağlantıları; boşken paylaşımda web sitesi gönderilir. */
    const val APP_STORE_URL = "https://apps.apple.com/app/id6850681924"
    const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.gursoft.wordbee"
}
