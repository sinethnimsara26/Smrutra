package com.smrutra.app

import org.junit.Assert.*
import org.junit.Test

class RecognitionTest {
    private fun item(form: String, meaning: String, part: String = "noun", id: String = form) =
        Item(id, id, 1, "en", form, meaning, "[]", part)

    @Test fun usesDistinctSamePartChoicesAndSkipsAmbiguousForms() {
        val target = item("harbor", "A sheltered inlet")
        val kiln = item("kiln", "An oven for firing pottery")
        val orchard = item("orchard", "Land planted with fruit trees")
        val verb = item("float", "Remain on the surface", "verb")
        val alias = item("port", "A sheltered inlet")
        assertEquals(setOf(target.meaning, kiln.meaning, orchard.meaning),
            RecognitionBank(listOf(target, kiln, orchard, verb)).choices(target)?.toSet())
        assertNull(RecognitionBank(listOf(target, kiln, orchard, alias)).choices(target))
        assertNull(RecognitionBank(listOf(target, kiln, orchard,
            item("harbor", "Personal refuge", id = "harbor-other"))).choices(target))
    }
}
