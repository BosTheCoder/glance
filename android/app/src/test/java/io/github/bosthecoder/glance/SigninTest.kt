package io.github.bosthecoder.glance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/** Any web page can open a glance-signin: link, so these checks are what stops one asking for a real site's password. */
class SigninTest {
    @Test fun onlyASignInCardOnTheTailnetOpens() {
        val card = "https://box.tail.ts.net/claude/api/threads/4/signin?msg=12"
        assertEquals(card, Signin.url(card.replace("https", "glance-signin")))
        for (bad in listOf(card, "glance-signin://evil.com/api/threads/4/signin?msg=12", "glance-signin://box.tail.ts.net@evil.com/signin?msg=12",
                "glance-signin://box.tail.ts.net/api/threads/4/say?msg=12", "glance-signin://box.tail.ts.net/signin?msg=12&x=1", "glance-signin://%%%", ""))
            assertNull(bad, Signin.url(bad))
        assertEquals(12L, Signin.msg(card))
        assertEquals(card.replace("12", "13"), Signin.next(card, 13))
    }

    @Test fun onlyTailscaleAddressesGetWhatIsTyped() {
        for (ok in listOf("100.64.0.1", "100.127.255.254", "fd7a:115c:a1e0::1")) assertTrue(ok, Signin.tailnet(InetAddress.getByName(ok)))
        for (bad in listOf("100.63.0.1", "100.128.0.1", "208.111.34.178", "127.0.0.1", "192.168.1.2", "2606:4700::1", "fd7a::1")) assertFalse(bad, Signin.tailnet(InetAddress.getByName(bad)))
    }

    @Test fun aSiteIsAHostNameOrNothing() {
        assertEquals(Signin("www.openrent.co.uk", false, "Why", "", "id.openrent.co.uk"),
            Signin.parse("""{"site":"www.openrent.co.uk","hosts":["www.openrent.co.uk","id.openrent.co.uk"],"step":"password","text":"Why"}"""))
        assertTrue(Signin.parse("""{"site":"a.com","step":"code"}""")!!.code)
        for (bad in listOf("", "[]", """{"step":"password"}""", """{"site":"a b","step":"password"}""")) assertNull(bad, Signin.parse(bad))
    }
}
