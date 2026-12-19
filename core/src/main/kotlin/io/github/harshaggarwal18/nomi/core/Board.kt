package io.github.harshaggarwal18.nomi.core

import java.time.LocalDateTime

/** The groups of the Detailed list, in the order they are shown. */
enum class Group { OVERDUE, TODAY, LATER, ANYTIME, NOTES, DONE }

/** Nomi's still face while resting at the edge. Moments (eating, excited) are separate. */
enum class RestingFace { HAPPY, WORRIED, FULL, SLEEPY }

/** A short animation that plays once and then returns to the resting face. */
enum class Moment {
    HUNGRY, EATING, EXCITED, FULL, SAD,
    /** Pushed into the edge, and back out. */
    PEEK_IN, PEEK_OUT,
    /** Hello on the first screen, popping onto the screen, dozing off. */
    WAVE, POP_IN, SLEEP,
    /** Shared a link, settled up in Money, saved a thought. */
    SEND, COIN, SAVED,
}

/** How much Nomi animates. Battery saver and "remove animations" force [STILL]. */
enum class Motion { LIVELY, CALM, STILL;

    /** Whether a moment may animate at this motion level. */
    fun allows(moment: Moment): Boolean = when (this) {
        LIVELY -> true
        CALM -> moment == Moment.SAD
        STILL -> false
    }
}

/** Sorting and grouping rules for the list, and the face that sums it up. */
object Board {

    /** Everything that is not deleted, grouped for the Detailed view. Empty groups are left out. */
    fun group(thoughts: List<Thought>, now: LocalDateTime): Map<Group, List<Thought>> {
        val live = thoughts.filterNot { it.isDeleted }
        val out = linkedMapOf<Group, MutableList<Thought>>()
        Group.entries.forEach { out[it] = mutableListOf() }
        for (t in live) {
            val g = when {
                t.isDone -> Group.DONE
                t.kind == Kind.NOTE -> Group.NOTES
                t.remindAt == null -> Group.ANYTIME
                t.remindAt.isBefore(now) -> Group.OVERDUE
                t.remindAt.toLocalDate() == now.toLocalDate() -> Group.TODAY
                else -> Group.LATER
            }
            out.getValue(g) += t
        }
        out[Group.OVERDUE]?.sortBy { it.remindAt }
        out[Group.TODAY]?.sortBy { it.remindAt }
        out[Group.LATER]?.sortBy { it.remindAt }
        out[Group.ANYTIME]?.sortByDescending { it.createdAt }
        out[Group.NOTES]?.sortByDescending { it.createdAt }
        out[Group.DONE]?.sortByDescending { it.doneAt }
        return out.filterValues { it.isNotEmpty() }
    }

    /**
     * The Simple view: one flat list of open tasks (overdue first, then by time, then newest),
     * then notes. Done items are counted separately and folded away.
     */
    fun simpleOrder(thoughts: List<Thought>, now: LocalDateTime): List<Thought> {
        val g = group(thoughts, now)
        return listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME).flatMap { g[it].orEmpty() }
    }

    fun restingFace(thoughts: List<Thought>, now: LocalDateTime, quietHours: Boolean): RestingFace {
        if (quietHours) return RestingFace.SLEEPY
        val live = thoughts.filterNot { it.isDeleted }
        if (live.any { it.isOverdue(now) }) return RestingFace.WORRIED
        val tasks = live.filter { it.kind == Kind.TASK }
        val doneToday = tasks.any { it.doneAt?.toLocalDate() == now.toLocalDate() }
        if (doneToday && tasks.none { !it.isDone }) return RestingFace.FULL
        return RestingFace.HAPPY
    }

    /** Number shown on Nomi's badge: tasks that are overdue right now. */
    fun badge(thoughts: List<Thought>, now: LocalDateTime): Int =
        thoughts.count { !it.isDeleted && it.isOverdue(now) }
}
