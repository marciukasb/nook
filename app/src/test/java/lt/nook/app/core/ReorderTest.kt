package lt.nook.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ReorderTest {
    private val s = listOf("a", "b", "c", "d")

    @Test fun movesAfterTheGivenItem() {
        assertEquals(listOf("b", "c", "a", "d"), placeAfter(s, "a", "c"))
        assertEquals(listOf("a", "d", "b", "c"), placeAfter(s, "d", "a"))
    }

    @Test fun nullMeansFirst() = assertEquals(listOf("c", "a", "b", "d"), placeAfter(s, "c", null))

    @Test fun hiddenItemsKeepTheirPlaces() =
        // only a, c, d are shown (b is someone else's): d dragged above c -> after a; b stays right after a
        assertEquals(listOf("a", "d", "b", "c"), placeAfter(s, "d", "a"))

    @Test fun unknownIdsChangeNothing() {
        assertEquals(s, placeAfter(s, "x", "a"))
        assertEquals(s, placeAfter(s, "a", "a"))
    }
}
