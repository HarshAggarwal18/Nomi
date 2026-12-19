package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ShareCodecTest {
    private val now = LocalDateTime.of(2026, 12, 18, 10, 30)

    private val thoughts = listOf(
        SharedThought("Bring the extension cord for the lab", flavour = Flavour.STUDY, remindAt = now.plusDays(1).withHour(9).withMinute(0)),
        SharedThought("Snacks: chips, juice, \u0915\u0941\u091B \u092E\u0940\u0920\u093E \uD83C\uDF6A", flavour = Flavour.SHOPPING),
        SharedThought("Idea: practise the demo twice", kind = Kind.NOTE),
    )

    @Test
    fun roundTripKeepsWordsKindsFlavoursAndTimes() {
        val payload = ShareCodec.encode(thoughts, withTimes = true)
        assertEquals(thoughts, ShareCodec.decode(payload, now))
    }

    @Test
    fun timesCanBeLeftOut() {
        val payload = ShareCodec.encode(thoughts, withTimes = false)
        assertTrue(ShareCodec.decode(payload, now)!!.all { it.remindAt == null })
    }

    @Test
    fun linksAndCustomSchemeGiveBackThePayload() {
        val payload = ShareCodec.encode(thoughts, withTimes = true)
        assertEquals(payload, ShareCodec.payloadFrom(ShareCodec.link(payload)))
        assertEquals(payload, ShareCodec.payloadFrom("nomi://add?d=$payload"))
        assertNull(ShareCodec.payloadFrom("https://example.com/add#$payload"))
        assertNull(ShareCodec.payloadFrom("${ShareCodec.WEB}#"))
        assertEquals(payload, ShareCodec.payloadFrom("https://harshaggarwal18.github.io/Nomi/add#$payload"))
    }

    @Test
    fun aWholeSharedMessageStillFindsItsLink() {
        val payload = ShareCodec.encode(thoughts, withTimes = true)
        val message = ShareCodec.message(thoughts, withTimes = true, link = ShareCodec.link(payload))
        assertEquals(payload, ShareCodec.find(message))
        assertNull(ShareCodec.find("Buy milk tomorrow"))
    }

    @Test
    fun atMostTenThoughtsTravelAndLongTextIsCut() {
        val many = (1..15).map { SharedThought("Thought $it " + "x".repeat(600)) }
        val back = ShareCodec.decode(ShareCodec.encode(many, withTimes = false), now)!!
        assertEquals(ShareCodec.MAX_THOUGHTS, back.size)
        assertEquals(ShareCodec.MAX_TEXT, back[0].text.length)
    }

    @Test
    fun pastRemindersAreDroppedButTheThoughtIsKept() {
        val payload = ShareCodec.encode(listOf(SharedThought("Old one", remindAt = now.minusDays(1))), withTimes = true)
        assertEquals(listOf(SharedThought("Old one")), ShareCodec.decode(payload, now))
    }

    @Test
    fun brokenLinksAreRejected() {
        listOf("", "1.", "2.abc", "1.!!!!", "1.AAAA", "hello").forEach { assertNull("\"$it\"", ShareCodec.decode(it, now)) }
    }

    @Test
    fun messageReadsWithoutNomi() {
        val text = ShareCodec.message(thoughts.take(1), withTimes = true, link = "LINK")
        assertEquals("A thought from my Nomi:\n\u2022 Bring the extension cord for the lab (Sat 19 Dec, 9:00 AM)\n\nAdd it to your Nomi: LINK", text)
    }
}

class PutOffTest {
    @Test
    fun morningOffersTonightTomorrowAndSaturday() {
        val friday = LocalDateTime.of(2026, 12, 18, 10, 30)
        assertEquals(
            listOf(
                PutOffChoice.TONIGHT to LocalDateTime.of(2026, 12, 18, 20, 0),
                PutOffChoice.TOMORROW to LocalDateTime.of(2026, 12, 19, 9, 0),
                PutOffChoice.WEEKEND to LocalDateTime.of(2026, 12, 19, 10, 0),
            ),
            PutOff.choices(friday),
        )
    }

    @Test
    fun lateEveningOffersAnHourInstead() {
        val late = LocalDateTime.of(2026, 12, 16, 21, 15, 40)
        assertEquals(PutOffChoice.IN_AN_HOUR to LocalDateTime.of(2026, 12, 16, 22, 15), PutOff.choices(late).first())
    }

    @Test
    fun onAWeekendItMeansTheNextOne() {
        val saturday = LocalDateTime.of(2026, 12, 19, 8, 0)
        assertEquals(LocalDateTime.of(2026, 12, 26, 10, 0), PutOff.choices(saturday).last().second)
    }
}
