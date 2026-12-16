package com.smrutra.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LessonFinishTest {
    @Test fun displayPreservesSpellingAfterInitial() {
        assertEquals("Compass", "compass".displayWord())
        assertEquals("École", "école".displayWord())
        assertEquals("NASA", "NASA".displayWord())
        assertEquals("By chance", "by chance".displayWord())
        assertEquals("नमस्ते", "नमस्ते".displayWord())
        assertEquals("", "".displayWord())
    }
    @Test fun resultsReflectSavedAnswers() {
        assertEquals(listOf(ResultStat("Correct", 4, "/4"), ResultStat("Accuracy", 100, "%"),
            ResultStat("Best run", 4)), recognitionStats(List(4) { true }))
        assertEquals(listOf(4, 67, 3), recognitionStats(listOf(true,false,true,true,true,false)).map { it.number })
        assertEquals(listOf(0, 0, 0), recognitionStats(listOf(false,false)).map { it.number })
    }
}
