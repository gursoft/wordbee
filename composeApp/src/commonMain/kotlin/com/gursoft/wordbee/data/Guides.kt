package com.gursoft.wordbee.data

import com.gursoft.wordbee.AppConfig
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os

/** Telefon ayarlarından küçük bir kesit; [highlight] dokunulacak satır. */
class Peek(val title: String, val rows: List<Pair<String, String>>, val highlight: Int)

class Step(val text: String, val peek: Peek? = null)

enum class GuideAction { AddShortcut, OpenShortcuts, StartBubble, OpenSettings, None }

class Guide(
    val id: String,
    val title: String,
    val summary: String,
    val intro: String,
    val steps: List<Step>,
    val note: String? = null,
    val action: GuideAction = GuideAction.None,
)

/** Metinler dile göre değiştiği için her çağrıda yeniden kurulur. */
fun guides(os: Os): List<Guide> = if (os == Os.Ios) iosGuides() else androidGuides()

private fun iosGuides(): List<Guide> {
    val onOff = t("Açık", "On")
    return listOf(
        Guide(
            "shortcut", t("Kestirmeyi ekle", "Add the shortcut"),
            t("Ekran resmini alıp WordBee'ye verir", "Takes a screenshot and hands it to WordBee"),
            t(
                "Kestirme, bulunduğunuz uygulamadan çıkmadan ekranı çevirir. Bir kez eklemeniz yeterli.",
                "The shortcut translates the screen without leaving the app you're in. You only add it once.",
            ),
            if (AppConfig.SHORTCUT_URL.isNotEmpty()) listOf(
                Step(t("Aşağıdaki düğmeye dokunun, Kestirmeler uygulaması açılır.", "Tap the button below. The Shortcuts app opens.")),
                Step(t("Açılan sayfada \"Kestirme Ekle\"ye dokunun.", "On that page, tap \"Add Shortcut\".")),
                Step(t("WordBee'ye dönüp çalıştırma yolunu seçin: AssistiveTouch ya da arkaya dokunma.", "Come back and pick how to run it: AssistiveTouch or Back Tap.")),
            ) else listOf(
                Step(t("Kestirmeler uygulamasını açın ve sağ üstteki + düğmesine dokunun.", "Open the Shortcuts app and tap + at the top right.")),
                Step(
                    t("\"Ekran Resmi Çek\" eylemini arayıp ekleyin.", "Search for \"Take Screenshot\" and add it."),
                    Peek(t("Eylem ara", "Search actions"), listOf(t("Ekran Resmi Çek", "Take Screenshot") to "", t("Ekranı Kilitle", "Lock Screen") to ""), 0),
                ),
                Step(
                    t("WordBee'nin \"Ekran resmini çevir\" eylemini ekleyin. Ekran resmi alanı kendiliğinden dolar.", "Add WordBee's \"Translate screenshot\" action. The screenshot field fills in by itself."),
                    Peek("WordBee", listOf(t("Ekran resmini çevir", "Translate screenshot") to ""), 0),
                ),
                Step(t("Kestirmeye \"WordBee\" adını verip kaydedin.", "Name the shortcut \"WordBee\" and save it.")),
            ),
            action = if (AppConfig.SHORTCUT_URL.isNotEmpty()) GuideAction.AddShortcut else GuideAction.OpenShortcuts,
        ),
        Guide(
            "assistive", t("AssistiveTouch'ı ayarla", "Set up AssistiveTouch"),
            t("Yüzen düğmeye çift dokunup çevirin", "Double-tap the floating button to translate"),
            t("Ekranda duran yuvarlak düğmeye çift dokunduğunuzda kestirme çalışır.", "The shortcut runs when you double-tap the round button on your screen."),
            listOf(
                Step(
                    t("Ayarlar > Erişilebilirlik > Dokunma > AssistiveTouch bölümüne gidin.", "Go to Settings > Accessibility > Touch > AssistiveTouch."),
                    Peek(t("Ayarlar", "Settings"), listOf(t("Genel", "General") to "", t("Erişilebilirlik", "Accessibility") to "", t("Kamera", "Camera") to ""), 1),
                ),
                Step(
                    t("AssistiveTouch'ı açın.", "Turn on AssistiveTouch."),
                    Peek("AssistiveTouch", listOf("AssistiveTouch" to onOff, t("En Üst Menüyü Özelleştir", "Customize Top Level Menu") to ""), 0),
                ),
                Step(
                    t("Özel Eylemler altında Çift Dokunma'yı seçin.", "Under Custom Actions, choose Double-Tap."),
                    Peek(t("Özel Eylemler", "Custom Actions"), listOf(t("Tek Dokunma", "Single-Tap") to t("Menüyü Aç", "Open Menu"), t("Çift Dokunma", "Double-Tap") to "WordBee", t("Uzun Basma", "Long Press") to t("Yok", "None")), 1),
                ),
                Step(t("Listenin sonundaki Kestirmeler bölümünden WordBee'yi seçin.", "At the end of the list, under Shortcuts, choose WordBee.")),
            ),
        ),
        Guide(
            "backtap", t("Arkaya dokunmayı ayarla", "Set up Back Tap"),
            t("Telefonun arkasına iki kez vurun", "Tap the back of your phone twice"),
            t("Ekranda düğme istemiyorsanız telefonun arkasına vurarak çevirebilirsiniz. iPhone 8 ve sonrası.", "If you don't want a button on screen, tap the back of the phone instead. iPhone 8 or later."),
            listOf(
                Step(
                    t("Ayarlar > Erişilebilirlik > Dokunma bölümünün en altında Arkaya Dokunma'yı açın.", "Go to Settings > Accessibility > Touch and open Back Tap at the bottom."),
                    Peek(t("Dokunma", "Touch"), listOf(t("Sallayarak Geri Al", "Shake to Undo") to onOff, t("Arkaya Dokunma", "Back Tap") to ""), 1),
                ),
                Step(t("İki Kez Dokunma'yı seçin.", "Choose Double Tap.")),
                Step(t("Kestirmeler bölümünden WordBee'yi seçin.", "Under Shortcuts, choose WordBee.")),
            ),
            t("Kalın kılıflarda biraz daha sert vurmanız gerekebilir.", "With a thick case you may need to tap a little harder."),
        ),
        Guide(
            "first", t("İlk çalıştırmada", "The first time you run it"),
            t("iPhone'un soracağı izinler", "What your iPhone will ask"),
            t("iPhone, kestirmenin ekran resmini WordBee'ye vermesi için bir kez izin ister.", "Your iPhone asks once before the shortcut can pass a screenshot to WordBee."),
            listOf(
                Step(t("Çevrilecek bir sayfa açıp kestirmeyi çalıştırın.", "Open a page to translate and run the shortcut.")),
                Step(t("Ekran resmi paylaşma sorusunda \"Her Zaman İzin Ver\"i seçin. Diğer seçenekte her seferinde sorulur.", "When asked about sharing the screenshot, choose \"Always Allow\". Otherwise it asks every time.")),
                Step(t("Sonucu kaydetmek isterseniz fotoğraf ekleme izni ayrıca sorulur.", "If you save a result, you'll be asked for permission to add photos.")),
            ),
        ),
        Guide(
            "update", t("Kestirmeyi yenile", "Refresh the shortcut"),
            t("Çalışmayı bırakırsa", "If it stops working"),
            t("Kestirme çalışmıyorsa eskisini silip yeniden ekleyin.", "If the shortcut stops working, delete it and add it again."),
            listOf(
                Step(t("Kestirmeler uygulamasında WordBee'ye basılı tutup silin.", "In the Shortcuts app, touch and hold WordBee and delete it.")),
                Step(t("Bu bölümdeki \"Kestirmeyi ekle\" adımlarını yeniden uygulayın.", "Follow \"Add the shortcut\" in this tab again.")),
                Step(t("AssistiveTouch ya da arkaya dokunmada yeni kestirmeyi seçin.", "Choose the new shortcut in AssistiveTouch or Back Tap.")),
            ),
            action = GuideAction.OpenShortcuts,
        ),
    )
}

private fun androidGuides(): List<Guide> = listOf(
    Guide(
        "bubble", t("Arı düğmesini kullan", "Use the bee button"),
        t("Her uygulamanın üstünde durur", "Stays on top of every app"),
        t("Arı düğmesi açıkken hangi uygulamada olursanız olun ona dokunup ekranı çevirebilirsiniz.", "While the bee button is on, tap it in any app to translate what's on screen."),
        listOf(
            Step(t("Çevir sekmesinde \"Arı düğmesini aç\"a dokunun.", "In the Translate tab, tap \"Turn on the bee button\".")),
            Step(
                t("Diğer uygulamaların üzerinde gösterme iznini açın.", "Allow WordBee to display over other apps."),
                Peek(t("Diğer uygulamaların üzerinde göster", "Display over other apps"), listOf("WordBee" to t("Açık", "On")), 0),
            ),
            Step(t("Ekran paylaşma penceresinde tüm ekranı seçip başlatın.", "In the screen sharing prompt, choose the entire screen and start.")),
            Step(t("Çevrilecek sayfada arıya dokunun. Arıyı sürükleyip taşıyabilirsiniz.", "On the page you want to translate, tap the bee. Drag it to move it.")),
            Step(t("Kapatmak için arıyı ekranın altındaki çarpıya sürükleyin.", "To turn it off, drag the bee onto the cross at the bottom.")),
        ),
        action = GuideAction.StartBubble,
    ),
    Guide(
        "tile", t("Hızlı Ayarlar'a ekle", "Add to Quick Settings"),
        t("Bildirim panelinden tek dokunuş", "One tap from the notification shade"),
        t("WordBee kutucuğu, uygulamayı açmadan arı düğmesini açıp kapatır.", "The WordBee tile turns the bee button on and off without opening the app."),
        listOf(
            Step(t("Ekranı üstten iki kez aşağı kaydırın.", "Swipe down twice from the top of the screen.")),
            Step(t("Kalem simgesine dokunup kutucukları düzenleyin.", "Tap the pencil to edit your tiles.")),
            Step(t("WordBee kutucuğunu yukarı sürükleyin.", "Drag the WordBee tile up.")),
        ),
    ),
    Guide(
        "why", t("Ekran paylaşma izni neden gerekli?", "Why screen sharing?"),
        t("Android'in ekranı okumak için tek yolu", "It's how Android lets apps read the screen"),
        t("Android, ekrandaki yazıyı okumayı ekran paylaşma izniyle verir ve her açılışta yeniden sorar.", "Android grants screen reading through the screen sharing prompt and asks each time you turn it on."),
        listOf(
            Step(t("WordBee yalnız arıya dokunduğunuz anda tek bir görüntü alır.", "WordBee takes a single image, only at the moment you tap the bee.")),
            Step(t("Görüntü telefonda işlenir, sunucuya gönderilmez.", "The image is processed on your phone and not sent to a server.")),
            Step(t("Banka ve bazı film uygulamaları ekranını gizler, oralarda çeviri çalışmaz.", "Banking and some streaming apps hide their screen, so translation doesn't work there.")),
        ),
    ),
    Guide(
        "battery", t("Arı kendiliğinden kapanıyorsa", "If the bee turns itself off"),
        t("Pil ayarını değiştirin", "Change the battery setting"),
        t("Bazı telefonlar arka plandaki uygulamaları pil için kapatır. Android 15'te ekranı kilitlemek de arıyı kapatır.", "Some phones close background apps to save battery. On Android 15, locking the screen also turns the bee off."),
        listOf(
            Step(t("WordBee'nin uygulama bilgisi sayfasını açın.", "Open WordBee's app info page.")),
            Step(
                t("Pil bölümünde \"Kısıtlanmamış\"ı seçin.", "Under Battery, choose \"Unrestricted\"."),
                Peek(t("Uygulama pil kullanımı", "App battery usage"), listOf(t("Kısıtlanmamış", "Unrestricted") to "", t("Optimize edilmiş", "Optimized") to ""), 0),
            ),
        ),
        action = GuideAction.OpenSettings,
    ),
)
