package lt.nook.app.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import lt.nook.app.data.CategoryMemory
import lt.nook.app.data.NookDb
import lt.nook.app.data.Settings
import lt.nook.app.sync.FakeTodoist
import lt.nook.app.sync.Status
import lt.nook.app.sync.SyncEngine
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 2026-12-06: with many categories on a short screen the Add button was squeezed to "…", and pressing it while the
 *  sheet asked for a category looked broken. A short screen on purpose. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h480dp")
class AddSheetUiTest {
    @get:Rule val rule = createComposeRule(StandardTestDispatcher())
    private lateinit var db: NookDb
    private val fake = FakeTodoist()
    private lateinit var engine: SyncEngine
    private lateinit var memory: CategoryMemory

    @Before fun up() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NookDb::class.java)
            .allowMainThreadQueries().build()
        memory = CategoryMemory(db) { 1L }
        engine = SyncEngine(db, fake, { "good" }, { Settings.DEFAULTS }, { 1L }, memory)
        listOf("Fruit and vegetables", "Bread, cereal and rice", "Dairy", "Spices", "Drinks", "Household", "Baking & cooking",
            "Frozen", "Snacks").forEach { fake.section(fake.groceries, it) }
        runBlocking { engine.flush() }
        rule.setContent { NookApp(engine, memory, onSettings = {}, onSignOut = {}, autoRefresh = false) }
        rule.onNodeWithContentDescription("Add").performClick()
        rule.onNodeWithTag("addField").performTextInput("Oreos")
    }
    @After fun down() { rule.waitUntil(5_000) { rule.waitForIdle(); engine.state.value.status == Status.Synced }; db.close() }

    private fun addButtons() = rule.onAllNodesWithTag("addButton").fetchSemanticsNodes()

    @Test fun theAddButtonKeepsItsSize() {
        rule.waitForIdle()
        val b = addButtons().single()
        val minPx = with(b.layoutInfo.density) { 40.dp.toPx() }
        assertTrue("Add button is ${b.size.height}px high", b.size.height >= minPx)
    }

    @Test fun add_unknownItem_goesToOther_straightAway() {
        rule.onNodeWithTag("addButton").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.waitForIdle(); fake.open(fake.groceries).any { it.content == "Oreos" && it.sectionId == null } }
        assertTrue(rule.onAllNodesWithText("Pick a category").fetchSemanticsNodes().isEmpty())
    }

    @Test fun add_nameInACategory_goesThere() {
        rule.onNodeWithTag("addField").performTextReplacement("Cereal")
        rule.onNodeWithTag("addButton").performScrollTo().performClick()
        val bread = fake.sectionsOf(fake.groceries).single { it.name.startsWith("Bread") }.id
        rule.waitUntil(5_000) { rule.waitForIdle(); fake.open(fake.groceries).any { it.content == "Cereal" && it.sectionId == bread } }
    }

    @Test fun keyboardCheckmark_addsLikeTheButton() {
        rule.onNodeWithTag("addField").performImeAction()
        rule.waitUntil(5_000) { rule.waitForIdle(); fake.open(fake.groceries).any { it.content == "Oreos" } }
        rule.onNodeWithTag("addField").assertTextContains("")          // cleared, ready for the next one
    }
}
