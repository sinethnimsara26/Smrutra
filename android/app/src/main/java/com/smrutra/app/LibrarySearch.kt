package com.smrutra.app

internal class LibrarySearch(library: Library) {
    private val membership = library.deckByItem
    private val reviewed = library.reviewedItems
    private val metadata = library.senseMetadata
    val words = library.items.groupBy { Triple(membership[it.id], it.language, it.form) }
        .values.associateBy { it.first().id }
    private val searchable = words.mapValues { (_, senses) ->
        senses.joinToString("\n") { sense ->
            val tags = metadata[sense.id]?.optJSONArray("tags")
            val labels = if (tags == null) "" else (0 until tags.length()).joinToString(" ") { tags.getString(it) }
            "${sense.form} ${sense.meaning} ${sense.language} ${sense.partOfSpeech} $labels"
        }
    }

    fun matching(query: String, deck: String?, state: String, memories: Map<String, Memory>, now: Long,
        reviewedItems: Set<String> = reviewed): List<List<Item>> =
        words.values.filter { senses ->
            val id = senses.first().id
            (deck == null || deck == membership[id]) &&
                searchable.getValue(id).contains(query, ignoreCase = true) &&
                (state == "All" || senses.any { itemStatus(it, memories, now, reviewedItems) == state })
        }
}

internal fun itemStatus(item: Item, memories: Map<String, Memory>, now: Long, reviewedItems: Set<String>): String =
    memories[item.id]?.let { if (it.due <= now) "Due" else "Scheduled" }
        ?: if (item.id in reviewedItems) "To retry" else "New"
