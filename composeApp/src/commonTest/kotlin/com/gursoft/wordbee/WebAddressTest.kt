package com.gursoft.wordbee

import com.gursoft.wordbee.core.WebAddress
import kotlin.test.Test
import kotlin.test.assertEquals

class WebAddressTest {
    private fun r(s: String) = WebAddress.resolve(s, "https://ara/?q=")

    @Test fun addressesOpenAndWordsAreSearched() {
        assertEquals("https://bbc.com", r(" bbc.com "))
        assertEquals("https://en.wikipedia.org/wiki/Bee?x=1", r("en.wikipedia.org/wiki/Bee?x=1"))
        assertEquals("http://eski.site/a", r("http://eski.site/a"))
        assertEquals("https://ara/?q=ar%C4%B1%20nedir", r("arı nedir"))
        assertEquals("https://ara/?q=bee", r("bee"))
        assertEquals("https://ara/?q=javascript%3Aalert%281%29", r("javascript:alert(1)"))
        assertEquals(null, r("  "))
    }

    @Test fun sharedLinkIsFound() {
        assertEquals("https://a.com/b", WebAddress.find("Buna bak: https://a.com/b."))
        assertEquals("https://en.wikipedia.org/wiki/Bee_(insect)", WebAddress.find("(https://en.wikipedia.org/wiki/Bee_(insect))"))
        assertEquals(null, WebAddress.find("yalnız metin"))
    }

    @Test fun sharedTextCannotRunCode() =
        assertEquals(true, "<p>&lt;script&gt;x&lt;/script&gt;<br>iki</p><p>üç</p>" in WebAddress.page("<script>x</script>\niki\n\nüç"))

    @Test fun labelIsShort() = assertEquals("bbc.com", WebAddress.label("https://www.bbc.com/news?x"))
}
