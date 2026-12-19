package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class BoardTest {

    private val now = LocalDateTime.of(2024, 12, 18, 10, 30)
    private val created = now.minusDays(2)

    private val mess = Thought(1, "Pay the hostel mess bill", remindAt = now.minusHours(16), createdAt = created)
    private val mom = Thought(2, "Call Mom back", remindAt = now.withHour(19), createdAt = created)
    private val lab = Thought(3, "Ask the lab assistant", remindAt = now.plusDays(2), createdAt = created)
    private val charger = Thought(4, "Buy a charger", createdAt = created)
    private val note = Thought(5, "3NF removes transitive dependencies", kind = Kind.NOTE, createdAt = created)
    private val gone = Thought(6, "deleted one", createdAt = created, deletedAt = now)

    @Test fun `groups follow the detailed view`() {
        val g = Board.group(listOf(lab, note, charger, mom, mess, gone), now)
        assertEquals(listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME, Group.NOTES), g.keys.toList())
        assertEquals(listOf(mess), g[Group.OVERDUE])
        assertEquals(listOf(note), g[Group.NOTES])
    }

    @Test fun `simple order puts overdue first and leaves out notes and done`() {
        val done = charger.copy(id = 7, doneAt = now)
        assertEquals(listOf(mess, mom, lab, charger), Board.simpleOrder(listOf(charger, lab, mom, mess, note, done), now))
    }

    @Test fun `face is worried while something is overdue`() {
        assertEquals(RestingFace.WORRIED, Board.restingFace(listOf(mess, mom), now, quietHours = false))
        assertEquals(1, Board.badge(listOf(mess, mom), now))
    }

    @Test fun `face is full once every task is done today`() {
        val all = listOf(mess, mom).map { it.copy(doneAt = now) } + note
        assertEquals(RestingFace.FULL, Board.restingFace(all, now, quietHours = false))
    }

    @Test fun `face is happy with open tasks and nothing late`() {
        assertEquals(RestingFace.HAPPY, Board.restingFace(listOf(mom, lab), now, quietHours = false))
        assertEquals(RestingFace.HAPPY, Board.restingFace(emptyList(), now, quietHours = false))
    }

    @Test fun `quiet hours win`() {
        assertEquals(RestingFace.SLEEPY, Board.restingFace(listOf(mess), now, quietHours = true))
    }
}
