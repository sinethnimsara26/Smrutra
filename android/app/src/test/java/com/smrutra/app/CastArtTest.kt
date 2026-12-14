package com.smrutra.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CastArtTest {
    @Test fun candidatesPreferExactPoseThenSameGuideNeutral() {
        assertEquals(listOf("cast/context/hint.webp", "cast/context/neutral.webp"),
            castPaths("context", "hint"))
        assertEquals(listOf("cast/recall/neutral.webp"), castPaths("recall", "neutral"))
        assertTrue(castPaths("review", "correct").isEmpty())
        assertTrue(castPaths("recall", "../../hint").isEmpty())
    }
}
