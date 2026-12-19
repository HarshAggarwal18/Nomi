package io.github.harshaggarwal18.nomi.core

import java.time.Duration
import java.time.LocalDateTime

/**
 * Finished tasks don't stay in the list for ever. After a while (a day by default) they move
 * to Recently deleted, where they can still be brought back for 30 days.
 */
object DoneCleanup {
    /**
     * Ids of the tasks to clear at [now]: done at least [after] ago. Null [after] keeps them all.
     * Private ones are cleared too: they move as they are, still private.
     */
    fun due(thoughts: List<Thought>, now: LocalDateTime, after: Duration?): List<Long> {
        if (after == null) return emptyList()
        val cutoff = now.minus(after)
        return thoughts
            .filter { !it.isDeleted && it.doneAt != null && !it.doneAt.isAfter(cutoff) }
            .map { it.id }
    }

    /** A short line under the Done group, so it is clear what will happen. */
    fun note(after: Duration?): String = when {
        after == null -> "Finished tasks stay until you clear them"
        after.isZero -> "Finished tasks clear away next time you open Nomi"
        after.toDays() == 1L -> "Finished tasks clear away after a day"
        after.toDays() == 7L -> "Finished tasks clear away after a week"
        else -> "Finished tasks clear away after ${after.toDays()} days"
    }
}
