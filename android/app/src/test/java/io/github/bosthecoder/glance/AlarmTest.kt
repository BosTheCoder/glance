package io.github.bosthecoder.glance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Fails if: a non-tailnet URL is trusted (the anti-spam guarantee), a malformed alarm parses, an id fires twice, or the
// topic drifts from the contract the concierge app posts to (Windows' AlarmTests asserts the same string).
class AlarmTest {
    @Test fun onlyTailnetHttpsIsTrusted() {
        for ((url, ok) in listOf(
            "https://box.tail1234.ts.net:18787/api/alarms/1" to true,
            "  https://x.ts.net/a\n" to true,
            "http://box.tail1234.ts.net/a" to false,
            "https://ts.net.evil.com/a" to false,
            "https://box.ts.net.evil.com/a" to false,
            "https://evil.com/x.ts.net" to false,
            "https://x.ts.net@evil.com/a" to false,
            "not a url" to false,
        )) assertEquals(url, ok, Alarm.trusted(url))
    }

    @Test fun parsesWellFormedAlarmsOnly() {
        assertEquals(Alarm("a1", "critical", "T", "B", "https://x.ts.net/t/1"),
            Alarm.parse("""{"id":"a1","level":"critical","title":"T","body":"B","open":"https://x.ts.net/t/1"}"""))
        assertEquals("", Alarm.parse("""{"id":"a1","level":"needs","open":"javascript:alert(1)"}""")!!.open)
        assertEquals("Concierge", Alarm.parse("""{"id":"a1","level":"needs","from":"Concierge"}""")!!.from)   // who sent it, shown on the alert
        assertNull(Alarm.parse("""{"id":"a1","level":"loud"}"""))
        assertNull(Alarm.parse("""{"level":"urgent"}"""))
        assertNull(Alarm.parse("<html>"))
    }

    // The concierge's reminder JSON. The labels are posted back exactly as sent, so one too long to show whole is dropped, not cut.
    @Test fun parsesButtonsAndKeepsTheirLabelsExact() {
        val a = Alarm.parse("""{"id":"a1","level":"urgent","buttons":["Yes, given","","${"x".repeat(41)}","Stop reminding me","C","D"],"dismiss":"Not yet","replaces":"reminder-7"}""")!!
        assertEquals(listOf("Yes, given", "Stop reminding me", "C"), a.buttons)
        assertEquals("Not yet" to "reminder-7", a.dismiss to a.replaces)
    }

    // Fails if a tapped alarm goes to the default browser (Edge) while Chrome or its Concierge web app is installed, or to
    // another web app on the same host.
    @Test fun linksOpenInTheWebAppThatCoversThem() {
        val url = "https://box.ts.net/claude/app?d=1#t=183"
        val apks = mapOf("org.chromium.webapk.sessions" to "https://box.ts.net/", "org.chromium.webapk.concierge" to "https://box.ts.net/claude/app")
        assertEquals("org.chromium.webapk.concierge", Alarm.opener(url, apks, chrome = true))
        assertEquals("org.chromium.webapk.x", Alarm.opener(url, mapOf("org.chromium.webapk.x" to ""), chrome = true))
        assertEquals(Alarm.CHROME, Alarm.opener(url, emptyMap(), chrome = true))
        assertNull(Alarm.opener(url, emptyMap(), chrome = false))
    }

    @Test fun eachIdFiresOnceAndTheSetStaysSmall() {
        var seen = Alarm.remember(emptyList(), "a", keep = 3)!!
        assertNull(Alarm.remember(seen, "a", keep = 3))
        for (id in listOf("b", "c", "d")) seen = Alarm.remember(seen, id, keep = 3)!!
        assertEquals(listOf("b", "c", "d"), seen)
    }

    @Test fun alarmTopicIsTheContract() = assertEquals("glance-b961b409ea7e67871153", Sync.alarmTopic("Someone@Example.com"))

    // Fails if a reminder with a number on it shows no Call button, or an order number, tracking code or URL gets one.
    @Test fun findsTheNumberToCall() {
        assertEquals("020 3808 9016" to "02038089016", Alarm.phone("Call ASICS Canary Wharf: 020 3808 9016. Ask for UK 9.5"))
        assertEquals("+44 20 4571 9413" to "+442045719413", Alarm.phone("Oxford St\n+44 20 4571 9413"))
        assertEquals("07700 900123" to "07700900123", Alarm.phone("mobile 07700 900123."))
        for (t in listOf("Order ASCGB37387165", "ref 59989870", "2026-12-09 10:00", "JJD0002234221551335", "1203A537-200", "https://x.co/?q=02038089016"))
            assertNull(t, Alarm.phone(t))
    }
}
