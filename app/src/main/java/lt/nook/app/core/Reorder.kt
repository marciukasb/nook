package lt.nook.app.core

/**
 * Hold and drag (Tasks): the full order of [siblings] (ids, current order) after [moved] is dropped right after
 * [after] (null = first). Everything else keeps its relative place, also items the page doesn't show (person filter).
 */
fun placeAfter(siblings: List<String>, moved: String, after: String?): List<String> {
    if (moved !in siblings || moved == after || (after != null && after !in siblings)) return siblings
    val rest = siblings - moved
    val at = if (after == null) 0 else rest.indexOf(after) + 1
    return rest.take(at) + moved + rest.drop(at)
}
