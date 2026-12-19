package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime

class DoneCleanupTest {
    private val now = LocalDateTime.of(2026, 12, 19, 18, 0)
    private fun t(id: Long, doneHoursAgo: Long?, deleted: Boolean = false) = Thought(
        id = id,
        text = "t$id",
        createdAt = now.minusDays(3),
        doneAt = doneHoursAgo?.let { now.minusHours(it) },
        deletedAt = if (deleted) now else null,
    )

    private val list = listOf(t(1, null), t(2, 2), t(3, 30), t(4, 200), t(5, 300, deleted = true))

    @Test fun neverKeepsEverything() = assertEquals(emptyList<Long>(), DoneCleanup.due(list, now, null))
    @Test fun rightAwayTakesAllDone() = assertEquals(listOf(2L, 3L, 4L), DoneCleanup.due(list, now, Duration.ZERO))
    @Test fun afterADay() = assertEquals(listOf(3L, 4L), DoneCleanup.due(list, now, Duration.ofDays(1)))
    @Test fun afterAWeek() = assertEquals(listOf(4L), DoneCleanup.due(list, now, Duration.ofDays(7)))
    @Test fun noteSaysWhen() = assertEquals("Finished tasks clear away after a day", DoneCleanup.note(Duration.ofDays(1)))
}
