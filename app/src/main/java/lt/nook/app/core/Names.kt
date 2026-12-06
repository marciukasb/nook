package lt.nook.app.core

import java.text.Normalizer

private val marks = Regex("\\p{M}+")
private val spaces = Regex("\\s+")

/** Matching key for an item name: lowercased, trimmed, diacritics removed, whitespace collapsed. */
fun nameKey(text: String): String =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .replace(marks, "")
        .replace(spaces, " ")

private val nonWord = Regex("[^\\p{L}\\p{N}]+")
private val filler = setOf("and", "or", "the", "ir", "ar")

private fun words(text: String) = nameKey(text).split(nonWord).filter { it.isNotEmpty() }

/**
 * Add without picking a category (owner, 2026-12-06): the one category whose name contains the item's name as whole
 * words ("Cereal" -> "Bread, cereal and rice"); null when none or more than one does (the item goes to Other).
 */
fun guessSection(name: String, sections: List<SectionV>): SectionV? {
    val w = words(name)
    if (w.isEmpty() || w.all { it in filler }) return null
    val hits = sections.filter { s -> words(s.name).windowed(w.size).any { it == w } }
    return hits.singleOrNull()
}
