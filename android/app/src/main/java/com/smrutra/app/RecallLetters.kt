package com.smrutra.app

internal const val LETTER_SLOT = '＿'

internal fun completeLetterClue(mask: String, missing: String): String? {
    if (missing.length != mask.count { it == LETTER_SLOT } || missing.any { it !in '!'..'~' }) return null
    val letters = missing.iterator()
    return mask.map { if (it == LETTER_SLOT) letters.nextChar() else it }.joinToString("")
}

internal fun letterPreview(mask: String, missing: String): String {
    val letters = missing.iterator()
    return mask.map { if (it == LETTER_SLOT && letters.hasNext()) letters.nextChar() else it }
        .joinToString("\u2009")
}
