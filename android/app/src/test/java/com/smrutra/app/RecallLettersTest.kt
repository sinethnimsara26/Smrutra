package com.smrutra.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecallLettersTest {
    @Test fun reconstructsFixedLettersAndSeparatorsInOrder() {
        assertEquals("heads-up", completeLetterClue("h＿＿＿s＿＿p", "ead-u"))
        assertEquals("on time", completeLetterClue("o＿ t＿＿e", "nim"))
        assertEquals("I", completeLetterClue("＿", "I"))
        assertEquals("can't", completeLetterClue("c＿＿＿t", "an'"))
    }

    @Test fun rejectsIncompleteOrUnrepresentableInput() {
        assertNull(completeLetterClue("c＿＿t", "a"))
        assertNull(completeLetterClue("c＿＿t", "atx"))
        assertNull(completeLetterClue("c＿＿t", "a "))
        assertNull(completeLetterClue("c＿＿t", "अ"))
    }
}
