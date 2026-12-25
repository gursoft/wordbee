// Ortak çekirdeği Kotlin/Native ile sınar. iPhone aynı standart kütüphaneyi kullanır; Android'de geçen bir
// düzenli ifade orada çalışmayabilir. Çalıştırma: ./gradlew -p native-tests linuxX64Test
plugins { kotlin("multiplatform") version "2.1.0" }

kotlin {
    linuxX64()
    sourceSets {
        commonMain { kotlin.srcDir("../composeApp/src/commonMain/kotlin/com/gursoft/wordbee/core") }
        commonTest {
            kotlin.srcDir("../composeApp/src/commonTest/kotlin")
            dependencies { implementation(kotlin("test")) }
        }
    }
}
