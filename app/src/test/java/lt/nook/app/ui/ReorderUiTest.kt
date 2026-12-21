package lt.nook.app.ui

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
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
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Hold and drag to reorder (Tasks only, owner 2026-12-03); hold without moving still opens the move sheet. */
@RunWith(RobolectricTestRunner::class)
class ReorderUiTest {
    @get:Rule val rule = createComposeRule(StandardTestDispatcher())
    private lateinit var db: NookDb
    private val fake = FakeTodoist()
    private lateinit var engine: SyncEngine

    @Before fun up() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NookDb::class.java)
            .allowMainThreadQueries().build()
        engine = SyncEngine(db, fake, { "good" }, { Settings.DEFAULTS }, { 1L }, CategoryMemory(db) { 1L })
    }
    @After fun down() { waitFor { engine.state.value.status == Status.Synced }; db.close() }

    private fun waitFor(cond: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); cond() }
    private fun shown(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private fun start(fill: () -> Unit) {
        fill(); runBlocking { engine.flush() }
        rule.setContent { NookApp(engine, CategoryMemory(db) { 1L }, onSettings = {}, onSignOut = {}, autoRefresh = false) }
        rule.onNodeWithText("Tasks").performClick()
    }
    private fun order() = fake.open(fake.tasks).sortedBy { it.childOrder }.map { it.content }

    /** Holds the row, then drags it by [dy] in small steps, then lets go. */
    private fun holdAndDrag(text: String, dy: Float) = rule.onNodeWithText(text).performTouchInput {
        down(center)
        advanceEventTime(800)
        repeat(20) { moveBy(Offset(0f, dy / 20)) }
        up()
    }

    @Test fun holdAndDragUp_putsTheTaskFirst_inTodoistToo() {
        start { listOf("Plumber", "Taxes", "Dentist").forEach { fake.item(fake.tasks, it) } }
        waitFor { shown("Dentist") }
        holdAndDrag("Dentist", -2000f)
        waitFor { order() == listOf("Dentist", "Plumber", "Taxes") }
    }

    @Test fun holdAndDragDown_onePlace() {
        start { listOf("Plumber", "Taxes", "Dentist").forEach { fake.item(fake.tasks, it) } }
        waitFor { shown("Plumber") }
        val row = rule.onNodeWithText("Taxes").fetchSemanticsNode().boundsInRoot.top -
            rule.onNodeWithText("Plumber").fetchSemanticsNode().boundsInRoot.top
        holdAndDrag("Plumber", row)            // exactly one row down
        waitFor { order() == listOf("Taxes", "Plumber", "Dentist") }
    }

    @Test fun otherListsKeepTheirHoldMenu() {
        start { fake.item(fake.groceries, "Milk") }
        rule.onNodeWithText("Groceries").performClick()
        waitFor { shown("Milk") }
        rule.onNodeWithText("Milk").performTouchInput { longClick() }
        waitFor { shown("Move Milk to") }
        rule.onNodeWithTag("for_Anyone").assertDoesNotExist()          // groceries aren't anyone's
    }

    @Test fun holdWithoutMoving_stillOpensTheMoveSheet() {
        start { fake.section(fake.tasks, "Home"); fake.item(fake.tasks, "Plumber") }
        waitFor { shown("Plumber") }
        rule.onNodeWithText("Plumber").performTouchInput { longClick() }
        waitFor { shown("Move Plumber to") }
        assertEquals(listOf("Plumber"), order())          // still open: a hold never ticks
    }

    /** Owner, 2026-12-21: a task can be given to someone else after it was made. */
    @Test fun holdSheet_changesWhoItIsFor() {
        lateinit var id: String
        start { id = fake.item(fake.tasks, "Plumber", responsible = fake.me) }
        waitFor { shown("Plumber") }
        rule.onNodeWithText("Plumber").performTouchInput { longClick() }
        waitFor { rule.onAllNodesWithTag("for_Sam").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("for_Alex").assertIsSelected()
        rule.onNodeWithTag("for_Sam").performClick()
        waitFor { fake.get(id)!!.responsibleUid == fake.partner }
        waitFor { rule.onAllNodesWithTag("for_Sam").fetchSemanticsNodes().isEmpty() }       // the sheet closed
        waitFor { rule.onAllNodesWithText("Sam", substring = true).fetchSemanticsNodes().size >= 2 }   // chip + row
    }

    /** 2026-12-08: the lifted row followed only about half of the finger's way (measured against itself while moving). */
    @Test fun theLiftedRowFollowsTheFinger() {
        start { listOf("Plumber", "Taxes", "Dentist").forEach { fake.item(fake.tasks, it) } }
        waitFor { shown("Dentist") }
        val node = rule.onNodeWithText("Plumber")
        val top0 = node.fetchSemanticsNode().boundsInRoot.top
        val row = rule.onNodeWithText("Taxes").fetchSemanticsNode().boundsInRoot.top - top0
        val dy = row * 0.4f                    // less than half a row: no swap, the row should just follow
        node.performTouchInput { down(center); advanceEventTime(800); repeat(10) { moveBy(Offset(0f, dy / 10)) } }
        rule.waitForIdle()
        val moved = rule.onNodeWithText("Plumber").fetchSemanticsNode().boundsInRoot.top - top0
        rule.onNodeWithText("Plumber").performTouchInput { up() }
        assertEquals(dy, moved, 2f)
    }
}
