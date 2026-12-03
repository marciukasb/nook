package lt.nook.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lt.nook.app.core.Group
import lt.nook.app.core.ItemV
import lt.nook.app.core.group
import lt.nook.app.data.CategoryMemory
import lt.nook.app.data.Kind
import lt.nook.app.data.Filters
import lt.nook.app.data.MemoryFilters
import lt.nook.app.core.forPerson
import lt.nook.app.sync.Status
import lt.nook.app.sync.SyncEngine
import lt.nook.app.sync.TickResult
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val Kind.title get() = when (this) { Kind.GROCERIES -> "Groceries"; Kind.SHOPPING -> "Shopping"; Kind.TASKS -> "Tasks"; Kind.ACHIEVEMENTS -> "Achievements" }
private val Kind.icon: ImageVector get() = when (this) {
    Kind.GROCERIES -> Icons.Filled.ShoppingCart; Kind.SHOPPING -> Icons.Filled.Place; Kind.TASKS -> Icons.Filled.CheckCircle
    Kind.ACHIEVEMENTS -> Icons.Filled.Star
}

private val nextFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
fun nextDateText(date: String?): String =
    date?.let { runCatching { "Next: " + LocalDate.parse(it.take(10)).format(nextFmt) }.getOrNull() } ?: "Moved to its next date"

/** The whole app once signed in: four tabs, a floating + and nothing else. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NookApp(
    engine: SyncEngine,
    memory: CategoryMemory,
    onSettings: () -> Unit,
    onSignOut: () -> Unit,
    autoRefresh: Boolean = true,
    updateBanner: @Composable () -> Unit = {},
    openRequest: lt.nook.app.OpenRequest? = null,
    onRequestHandled: () -> Unit = {},
    filters: Filters = MemoryFilters(),
) {
    var tab by rememberSaveable { mutableStateOf(Kind.GROCERIES) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var addForMe by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var unsaved by rememberSaveable { mutableStateOf(false) }      // a description is being written (details or add sheet)
    LaunchedEffect(openRequest) {   // from the home-screen widget: a tab, maybe adding for me or one item's details
        val r = openRequest ?: return@LaunchedEffect
        if (unsaved) { onRequestHandled(); return@LaunchedEffect }   // text being written stays on the screen
        detail = r.itemId
        tab = r.tab
        if (r.add) { addForMe = engine.meId(); adding = true }
        onRequestHandled()
    }
    var moving by remember { mutableStateOf<ItemV?>(null) }
    var confirm by remember { mutableStateOf<Pair<ItemV, Int>?>(null) }
    var menu by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val state by engine.state.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    if (autoRefresh) LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { engine.flush(); delay(30_000) }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let { snack.showSnackbar(it); engine.clearMessage() }
    }

    fun sync() = scope.launch { engine.flush(force = true) }

    fun tickResult(item: ItemV, tick: suspend () -> TickResult) = scope.launch {
        // Normal items: the row goes and Undo shows at once; the network happens in the background.
        // Repeating tasks wait for the sync so the snackbar can name the next date (the row stays meanwhile).
        when (val r = tick()) {
            is TickResult.Hidden -> {
                sync()
                snack.currentSnackbarData?.dismiss()
                val res = snack.showSnackbar("${item.content} ticked off", "Undo", duration = SnackbarDuration.Short)
                if (res == SnackbarResult.ActionPerformed) { engine.undo(r.undo, sync = false); sync() }
            }
            TickResult.AlreadyQueued -> {
                snack.currentSnackbarData?.dismiss()
                snack.showSnackbar("Will move to its next date when back online")
            }
            is TickResult.Advanced -> {
                snack.currentSnackbarData?.dismiss()
                snack.showSnackbar(nextDateText(r.nextDate))
            }
            is TickResult.Achieved -> {
                sync()
                snack.currentSnackbarData?.dismiss()
                val res = snack.showSnackbar("Achieved: ${item.content}", "Undo", duration = SnackbarDuration.Short)
                if (res == SnackbarResult.ActionPerformed) { engine.undoAchieve(r.undo, sync = false); sync() }
            }
            TickResult.NotFound -> {}
        }
    }

    fun doTick(item: ItemV) = tickResult(item) { engine.tick(item.id, sync = item.recurring) }

    fun onTick(item: ItemV) = scope.launch {
        val kids = engine.openChildren(item.id)
        if (kids > 0 && !item.recurring) confirm = item to kids else doTick(item)
    }

    Box(Modifier.fillMaxSize()) {
    // Under the details screen the list stays as it was, but isn't read out or reachable.
    Scaffold(
        modifier = if (detail != null) Modifier.clearAndSetSemantics {} else Modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tab.title)
                        StatusLine(state.status, state.pending, onSettings)
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Settings") }, { menu = false; onSettings() })
                            DropdownMenuItem({ Text("Sign out") }, {
                                menu = false
                                if (state.pending > 0) confirmSignOut = true else onSignOut()
                            })
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Kind.entries.forEach { k ->
                    NavigationBarItem(selected = tab == k, onClick = { tab = k },
                        icon = { Icon(k.icon, null) }, label = { Text(k.title) })
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, "Add") }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            updateBanner()
            PullToRefreshBox(refreshing, onRefresh = {
                scope.launch { refreshing = true; engine.flush(force = true); refreshing = false }
            }, Modifier.fillMaxSize()) {
                if (tab == Kind.ACHIEVEMENTS) AchievementsContent(engine,
                    onAchieve = { i -> tickResult(i) { engine.achieve(i.id, LocalDate.now(), sync = false) } },
                    onTick = { onTick(it) },
                    onReopen = { i -> scope.launch { engine.reopen(i.id, sync = false); sync() } },
                    onOpen = { detail = it.id }, onLongPress = { moving = it }, filters = filters)
                else ListContent(engine, tab, filters, onTick = { onTick(it) }, onLongPress = { moving = it },
                    onReorder = { i, after -> scope.launch { engine.reorder(i.id, after, sync = false); sync() } })
            }
        }
    }

    detail?.let { id -> DetailSheet(engine, id, scope, onUnsaved = { unsaved = it }, onDismiss = { detail = null; unsaved = false }) }
    }

    if (adding) androidx.compose.runtime.key(tab, addForMe) {   // reopened from the widget: fresh sheet, me preselected
        AddSheet(engine, memory, tab, scope, initialAssignee = addForMe, onUnsaved = { unsaved = it },
            onDismiss = { adding = false; addForMe = null; unsaved = false })
    }
    moving?.let { item -> MoveSheet(engine, tab, item, scope, onDismiss = { moving = null }) }
    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Sign out?") },
        text = { Text("${state.pending} changes not synced yet will be lost.") },
        confirmButton = { TextButton({ confirmSignOut = false; onSignOut() }) { Text("Sign out") } },
        dismissButton = { TextButton({ confirmSignOut = false }) { Text("Cancel") } },
    )
    confirm?.let { (item, n) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Tick ${item.content}?") },
            text = { Text("Also ticks $n sub-items?") },
            confirmButton = { TextButton({ confirm = null; doTick(item) }) { Text("Tick all") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatusLine(status: Status, pending: Int, onSettings: () -> Unit) {
    val (text, error) = when {
        status == Status.SignInAgain -> "Sign in again" to true
        status is Status.ProjectsMissing -> "Project \"${status.names.first()}\" not found" to true
        pending > 0 && status != Status.Syncing -> "Not synced yet ($pending changes)" to true
        status == Status.Syncing -> "Syncing…" to false
        status == Status.Offline -> "Offline" to true
        else -> "Synced" to false
    }
    val mod = if (status == Status.SignInAgain || status is Status.ProjectsMissing)
        Modifier.combinedClickableCompat(onSettings) else Modifier
    Text(text, mod, style = MaterialTheme.typography.labelMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = this.combinedClickable(onClick = onClick)

/** A drag in progress (Tasks): which top-level item, its group, the group's live order of top-level ids, and how far
 *  the finger is from where the item is laid out now. */
private data class Drag(val id: String, val group: String?, val order: List<String>, val offset: Float, val swapped: Boolean = false)

/** The rows of a group in top-level units: an item with its sub-items right after it. */
private fun units(g: Group): List<List<lt.nook.app.core.Row>> {
    val out = mutableListOf<MutableList<lt.nook.app.core.Row>>()
    g.rows.forEach { r -> if (r.depth == 0 || out.isEmpty()) out.add(mutableListOf(r)) else out.last().add(r) }
    return out
}

@Composable
private fun ListContent(engine: SyncEngine, kind: Kind, filters: Filters, onTick: (ItemV) -> Unit, onLongPress: (ItemV) -> Unit,
                        onReorder: (ItemV, String?) -> Unit = { _, _ -> }) {
    val items by remember(kind) { engine.items(kind) }.collectAsState(initial = null)
    val sections by remember(kind) { engine.sections(kind) }.collectAsState(initial = emptyList())
    val who = rememberWho(engine, kind, filters)
    val list = items ?: return
    val filtered = if (kind == Kind.TASKS) forPerson(list, who.name) else list
    val groups: List<Group> = remember(filtered, sections) { group(filtered, sections) }
    val listState = rememberLazyListState()
    var drag by remember { mutableStateOf<Drag?>(null) }
    val haptics = LocalHapticFeedback.current
    val fallback = with(LocalDensity.current) { 56.dp.toPx() }
    val canDrag = kind == Kind.TASKS                 // hold and drag: Tasks only for now (owner, 2026-12-03)

    // How tall a unit is on screen now (its rows that are laid out; a row out of view counts as one normal row).
    fun height(unit: List<lt.nook.app.core.Row>): Float = unit.sumOf { r ->
        (listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == r.item.id }?.size?.toFloat() ?: fallback).toDouble()
    }.toFloat()

    // Follows the finger by dy: past half of the neighbour above/below, the dragged item swaps places with it.
    fun moveBy(cur: Drag, dy: Float, base: List<List<lt.nook.app.core.Row>>) {
        var off = cur.offset + dy
        var order = cur.order
        var swapped = cur.swapped
        val byId = base.associateBy { x -> x.first().item.id }
        while (true) {
            val at = order.indexOf(cur.id)
            val next = order.getOrNull(at + 1)?.let(byId::get)
            val prev = order.getOrNull(at - 1)?.let(byId::get)
            if (off > 0 && next != null && off > height(next) / 2) {
                off -= height(next); order = order.toMutableList().apply { removeAt(at); add(at + 1, cur.id) }; swapped = true
            } else if (off < 0 && prev != null && -off > height(prev) / 2) {
                off += height(prev); order = order.toMutableList().apply { removeAt(at); add(at - 1, cur.id) }; swapped = true
            } else break
        }
        drag = cur.copy(order = order, offset = off, swapped = swapped)
    }

    Column(Modifier.fillMaxSize()) {
        if (kind == Kind.TASKS) PersonChips(who)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
            if (groups.isEmpty()) item(key = "none") {
                Text("Nothing here — tap + to add", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            groups.forEach { g ->
                if (g.title.isNotEmpty()) item(key = "h_" + (g.sectionId ?: "other")) {
                    SectionTitle(g.title)
                }
                val base = units(g)
                val baseIds = base.map { u -> u.first().item.id }
                val d = drag?.takeIf { it.group == g.sectionId }
                val shown = if (d == null) base else d.order.mapNotNull { id -> base.firstOrNull { x -> x.first().item.id == id } }
                shown.forEach { u: List<lt.nook.app.core.Row> ->
                    val dragging = d?.id == u.first().item.id
                    items(u, key = { r: lt.nook.app.core.Row -> r.item.id }) { row: lt.nook.app.core.Row ->
                        val i = row.item
                        // The row's own long-press starts the drag; this watcher (Initial pass: before the row and the list)
                        // then follows the finger and takes the release, so a hold never becomes a tap (= a tick).
                        val handle = if (canDrag && row.depth == 0) Modifier.pointerInput(i.id, g) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var last: Float? = null
                                while (true) {
                                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: break
                                    val cur = drag?.takeIf { it.id == i.id }
                                    if (cur != null) {
                                        last?.let { moveBy(cur, c.position.y - it, base) }
                                        last = c.position.y
                                        c.consume()
                                    }
                                    if (!c.pressed) {
                                        drag?.takeIf { it.id == i.id }?.let { end ->
                                            drag = null
                                            val at = end.order.indexOf(end.id)
                                            if (!end.swapped) onLongPress(i)          // held without moving: the move sheet
                                            else if (end.order != baseIds) onReorder(i, end.order.getOrNull(at - 1))
                                        }
                                        break
                                    }
                                }
                            }
                        } else Modifier
                        val startDrag: (ItemV) -> Unit = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            drag = Drag(i.id, g.sectionId, baseIds, 0f)
                        }
                        val lift = if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = d?.offset ?: 0f; shadowElevation = 12f }
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier
                        Box(lift.then(handle)) {
                            ItemLine(i, row.depth, "Tick ${i.content}",
                                lines = if (kind == Kind.TASKS) listOf(listOfNotNull(i.assignee ?: "Anyone", dueText(i.due)).joinToString(" · ")) else emptyList(),
                                onTick = onTick, onOpen = onTick, onLongPress = if (canDrag && row.depth == 0) startDrag else onLongPress)
                        }
                    }
                }
            }
        }
    }
}

fun dueText(due: String?): String? = due?.let { d -> runCatching { LocalDate.parse(d.take(10)).format(nextFmt) }.getOrDefault(d) }

@Composable
internal fun SectionTitle(title: String) = Text(title.uppercase(), Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

/** A row: its circle ticks, tapping the rest is [onOpen]; [lines] are shown small under the name (blank ones are not). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ItemLine(item: ItemV, depth: Int, tickLabel: String, lines: List<String>,
                      onTick: (ItemV) -> Unit, onOpen: (ItemV) -> Unit, onLongPress: ((ItemV) -> Unit)?, done: Boolean = false) {
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = { onOpen(item) }, onLongClick = onLongPress?.let { f -> { f(item) } })
            .padding(start = (8 + 24 * depth).dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onTick(item) }, Modifier.semantics { contentDescription = tickLabel }) {
            if (done) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            else if (item.recurring) Icon(Icons.Filled.Refresh, null)
            else Box(Modifier.size(22.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
        Column(Modifier.weight(1f)) {
            Text(item.content, style = MaterialTheme.typography.bodyLarge)
            lines.filter { it.isNotBlank() }.forEach {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(0.dp))
}
