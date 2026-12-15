package com.smrutra.app

import java.util.Locale

internal class RecognitionBank(pool: List<Item>) {
    private val words = Regex("[^\\p{L}]+")
    private fun key(text: String) = text.trim().lowercase(Locale.ROOT)
    private val meanings = pool.groupingBy { key(it.meaning) }.eachCount()
    private val forms = pool.groupingBy { key(it.form) }.eachCount()
    private val tokens = pool.associate { item ->
        item.id to key(item.meaning).split(words).filter { it.length >= 4 }.toSet()
    }
    private val byPartOfSpeech = pool.filter {
        it.partOfSpeech.isNotBlank() && forms[key(it.form)] == 1 && meanings[key(it.meaning)] == 1 &&
            tokens.getValue(it.id).isNotEmpty()
    }.groupBy { it.partOfSpeech }

    fun choices(target: Item): List<String>? {
        val candidates = byPartOfSpeech[target.partOfSpeech].orEmpty()
        if (candidates.size < 3 || forms[key(target.form)] != 1 || meanings[key(target.meaning)] != 1) return null
        val used = tokens.getValue(target.id).toMutableSet()
        if (used.isEmpty()) return null
        val choices = mutableListOf(target.meaning)
        for (candidate in candidates) {
            if (candidate.id == target.id) continue
            val terms = tokens.getValue(candidate.id)
            if (terms.any(used::contains)) continue
            choices.add(candidate.meaning)
            used.addAll(terms)
            if (choices.size == 3) return choices.sortedBy { (target.id + it).hashCode() }
        }
        return null
    }
}
