package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTest {
    @Test
    fun capitalsAtSentenceStartsAndLoneI() {
        assertEquals("Call mom tomorrow. I think she's free", Dictation.tidy("call mom tomorrow. i think she's free"))
        assertEquals("I'm going to the gym", Dictation.tidy("i'm going to the gym"))
        assertEquals("Is it ready? Yes", Dictation.tidy("is it ready? yes"))
    }

    @Test
    fun spokenPunctuationBecomesMarks() {
        assertEquals("Buy milk, eggs and bread.", Dictation.tidy("buy milk comma eggs and bread full stop"))
        assertEquals("Did you pay? Ask Riya", Dictation.tidy("did you pay question mark ask Riya"))
        assertEquals("First thing\nSecond thing", Dictation.tidy("first thing new line second thing"))
    }

    @Test
    fun leavesWordsAndHinglishAlone() {
        assertEquals("Kal 5 baje mummy ko call karna hai", Dictation.tidy("kal 5 baje mummy ko call karna hai"))
        assertEquals("The iPhone is in the bag", Dictation.tidy("the iPhone is in the bag"))
        assertEquals("Visit IIT Delhi", Dictation.tidy("Visit IIT Delhi"))
        assertEquals("Commander,", Dictation.tidy("commander comma"))
    }

    @Test
    fun tidyIsStableAndJoinsSegments() {
        val once = Dictation.tidy("buy milk comma eggs  full stop  then call i guess")
        assertEquals(once, Dictation.tidy(once))
        assertEquals("Buy milk, eggs. Then call I guess", once)
        assertEquals("Buy milk and eggs", Dictation.join("Buy milk", "and eggs"))
        assertEquals("Line one\nline two", Dictation.join("Line one\n", " line two"))
    }
}
