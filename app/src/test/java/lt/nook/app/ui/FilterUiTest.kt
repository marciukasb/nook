package lt.nook.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import lt.nook.app.data.CategoryMemory
import lt.nook.app.data.Filters
import lt.nook.app.data.Kind
import lt.nook.app.data.MemoryFilters
import lt.nook.app.data.NookDb
import lt.nook.app.data.Settings
import lt.nook.app.sync.FakeTodoist
import lt.nook.app.sync.Status
import lt.nook.app.sync.SyncEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FilterUiTest {
    @get:Rule val rule = createComposeRule(StandardTestDispatcher())
    private lateinit var db: NookDb
    private val fake = FakeTodoist()
    private lateinit var engine: SyncEngine
    private val filters: Filters = MemoryFilters()

    @Before fun up() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NookDb::class.java)
            .allowMainThreadQueries().build()
        engine = SyncEngine(db, fake, { "good" }, { Settings.DEFAULTS }, { 1L }, CategoryMemory(db) { 1L })
    }
    @After fun down() { waitFor { engine.state.value.status == Status.Synced }; db.close() }

    private fun waitFor(cond: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); cond() }
    private fun shown(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private fun waitText(t: String) = waitFor { shown(t) }
    private fun waitGone(t: String) = waitFor { !shown(t) }

    private fun start(fill: () -> Unit) {
        fake.addAchievementsProject()
        fill()
        runBlocking { engine.flush() }
        rule.setContent { NookApp(engine, CategoryMemory(db) { 1L }, onSettings = {}, onSignOut = {}, autoRefresh = false, filters = filters) }
    }
    private fun tab(name: String) = rule.onNodeWithText(name).performClick()

    @Test fun noChipsOnGroceries() {
        start { fake.item(fake.groceries, "Milk") }
        waitText("Milk")
        assertEquals(0, rule.onAllNodesWithTag("filter_All").fetchSemanticsNodes().size)
    }

    @Test fun tasks_personShowsOwnAndUnassigned_allShowsAgain() {
        start {
            fake.item(fake.tasks, "Mine", responsible = fake.me)
            fake.item(fake.tasks, "Theirs", responsible = fake.partner)
            fake.item(fake.tasks, "Free")
        }
        tab("Tasks")
        waitText("Theirs")
        rule.onNodeWithTag("filter_All").assertIsSelected()
        rule.onNodeWithTag("filter_Alex").performClick()
        waitGone("Theirs")
        assert(shown("Mine") && shown("Free"))
        assertEquals(fake.me, filters.get(Kind.TASKS))
        rule.onNodeWithTag("filter_All").performClick()
        waitText("Theirs")
        assertEquals(null, filters.get(Kind.TASKS))
    }

    @Test fun eachPageKeepsItsOwnChoice() {
        start {
            fake.item(fake.tasks, "T mine", responsible = fake.me)
            fake.item(fake.tasks, "T theirs", responsible = fake.partner)
            fake.item(fake.achievements, "A mine", responsible = fake.me)
            fake.item(fake.achievements, "A theirs", responsible = fake.partner)
        }
        tab("Tasks")
        waitText("T theirs")
        rule.onNodeWithTag("filter_Sam").performClick()
        waitGone("T mine")
        tab("Achievements")
        waitText("A mine")                                   // its own choice: still All
        assert(shown("A theirs"))
        tab("Tasks")
        waitText("T theirs")
        assert(!shown("T mine"))
        rule.onNodeWithTag("filter_Sam").assertIsSelected()
    }

    @Test fun achievements_doneListAndCountFiltered() {
        start {
            val done = fake.section(fake.achievements, "Done")
            fake.item(fake.achievements, "Old mine", section = done, responsible = fake.me, description = "Done: 1 Nov 2026")
            fake.item(fake.achievements, "Old theirs", section = done, responsible = fake.partner, description = "Done: 2 Nov 2026")
        }
        tab("Achievements")
        waitText("Done · 2")
        rule.onNodeWithTag("filter_Alex").performClick()
        waitText("Done · 1")
        rule.onNodeWithText("Done · 1").performClick()
        waitText("Old mine")
        assert(!shown("Old theirs"))
    }

    @Test fun rememberedPersonNotAMember_showsAll() {
        filters.set(Kind.TASKS, "someone-gone")
        start {
            fake.item(fake.tasks, "Theirs", responsible = fake.partner)
            fake.item(fake.tasks, "Mine", responsible = fake.me)
        }
        tab("Tasks")
        waitText("Theirs")
        assert(shown("Mine"))
        rule.onNodeWithTag("filter_All").assertIsSelected()
    }
}
