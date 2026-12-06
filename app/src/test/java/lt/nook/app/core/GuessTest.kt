package lt.nook.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GuessTest {
    private fun s(vararg names: String) = names.mapIndexed { i, n -> SectionV("s$i", n, i) }
    private val groceries = s("Fruit and vegetables 🍎", "Bread, cereal and rice 🍞", "Dairy 🥛", "Drinks 💧", "Rice cakes")

    @Test fun aNameInOneCategoryGoesThere() {
        assertEquals("s1", guessSection("Cereal", groceries)?.id)
        assertEquals("s1", guessSection("  CEREAL ", groceries)?.id)
        assertEquals("s3", guessSection("drinks", groceries)?.id)
    }

    @Test fun wholeWordsOnly() {
        assertEquals(null, guessSection("Oreos", groceries))
        assertEquals(null, guessSection("Ice", groceries))          // not inside "rice"
        assertEquals(null, guessSection("and", s("A and B")))       // filler words never match
    }

    @Test fun twoMatchingCategoriesIsNoGuess() = assertEquals(null, guessSection("Rice", groceries))

    @Test fun diacriticsDontMatter() = assertEquals("s0", guessSection("suris", s("Pienas ir sūris"))?.id)
}
