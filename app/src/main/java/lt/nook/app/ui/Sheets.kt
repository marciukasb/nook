package lt.nook.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import lt.nook.app.core.ItemV
import lt.nook.app.core.Known
import lt.nook.app.core.OTHER
import lt.nook.app.core.nameKey
import lt.nook.app.core.guessSection
import lt.nook.app.data.CategoryMemory
import lt.nook.app.data.Kind
import lt.nook.app.sync.SyncEngine

/**
 * The + sheet. Groceries/Shopping: suggestions with their remembered category; a known item goes straight to its
 * category, a new one asks once. Tasks: suggestions + who it's for. Achievements: who it's for + a description.
 * Stays open after each add.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSheet(engine: SyncEngine, memory: CategoryMemory, kind: Kind, scope: CoroutineScope,
             initialAssignee: String? = null, onUnsaved: (Boolean) -> Unit = {}, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var hint by remember { mutableStateOf<String?>(null) }
    var newCat by remember { mutableStateOf(false) }
    var newCatName by remember { mutableStateOf("") }
    var assignee by rememberSaveable { mutableStateOf(initialAssignee) }
    var suggestions by remember { mutableStateOf(emptyList<Known>()) }
    val sections by remember(kind) { engine.sections(kind) }.collectAsState(initial = emptyList())
    val items by remember(kind) { engine.items(kind) }.collectAsState(initial = emptyList())
    val people by remember { engine.people(kind) }.collectAsState(initial = emptyList())
    val focus = remember { FocusRequester() }
    val lists = kind == Kind.GROCERIES || kind == Kind.SHOPPING
    val achievement = kind == Kind.ACHIEVEMENTS
    var description by rememberSaveable { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    val writing = description.isNotBlank()
    LaunchedEffect(writing) { onUnsaved(writing) }
    suspend fun notLoaded() = if (achievement && engine.hasProject(kind).first() == false) engine.noProjectText(kind) else SyncEngine.NOT_LOADED

    LaunchedEffect(text) { if (!achievement) suggestions = memory.suggestions(kind, text) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(kind) { if (engine.projectId(kind) == null) hint = notLoaded() }

    fun reset() { text = ""; hint = null; newCat = false; newCatName = "" }

    fun duplicate(name: String): ItemV? = if (lists) items.firstOrNull { nameKey(it.content) == nameKey(name) } else null

    fun addTo(name: String, sectionId: String?) {
        val typed = description
        reset(); description = ""            // at once, so a second tap can't add it again
        scope.launch {
            if (engine.add(kind, name, sectionId, if (lists) null else assignee, sync = false, description = typed.trimEnd()) == null) {
                hint = notLoaded()
                if (achievement) { text = name; description = typed }      // nothing typed is lost
            } else engine.flush(force = true)
        }
    }

    fun place(name: String) = scope.launch {
        duplicate(name)?.let { hint = "${it.content} is already on the list"; return@launch }
        if (!lists) { addTo(name, null); return@launch }
        val known = memory.known(kind, name)
        val sec = memory.sectionFor(kind, name, sections)
        when {
            sec != null -> addTo(known?.name ?: name, sec.id)
            known != null && known.sectionName == null -> addTo(known.name, null)
            // Add without a category (owner, 2026-12-06): the one category named like it, else Other. No question asked;
            // the chips below are there to choose one yourself.
            else -> addTo(known?.name ?: name, guessSection(name, sections)?.id)
        }
    }

    fun submit() { val n = text.trim(); if (n.isNotEmpty() && tooLong(description) == null) place(n) }

    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (asking) AlertDialog(
        onDismissRequest = { asking = false; scope.launch { sheet.show() } },
        title = { Text("Discard the description?") },
        text = { Text("This achievement isn't added yet.") },
        confirmButton = { TextButton({ asking = false; scope.launch { sheet.show() } }) { Text("Keep writing") } },
        dismissButton = { TextButton({ asking = false; onDismiss() }) { Text("Discard") } },
    )
    ModalBottomSheet(onDismissRequest = { if (writing) asking = true else onDismiss() }, sheetState = sheet) {
        // Scrolls when it doesn't fit (many categories + keyboard): the button keeps its size instead of being squeezed.
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add to ${kind.title}", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                text, { text = it; hint = null },
                Modifier.fillMaxWidth().focusRequester(focus).testTag("addField"),
                singleLine = true, placeholder = { Text(if (lists) "Item" else if (achievement) "Achievement" else "Task") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            hint?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            suggestions.forEach { k ->
                val label = if (lists && k.section != null) "${k.name} · ${k.section}" else k.name
                Text(label, Modifier.fillMaxWidth().clickable {
                    if (lists) place(k.name) else { text = k.name }
                }.padding(vertical = 10.dp), style = MaterialTheme.typography.bodyLarge)
            }
            if (suggestions.isNotEmpty()) HorizontalDivider()

            if (lists && text.isNotBlank()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sections.forEach { s ->
                        AssistChip({ duplicate(text)?.let { hint = "${it.content} is already on the list" } ?: addTo(text.trim(), s.id) },
                            { Text(s.name) }, Modifier.testTag("chip_${s.name}"))
                    }
                    AssistChip({ duplicate(text)?.let { hint = "${it.content} is already on the list" } ?: addTo(text.trim(), null) },
                        { Text(OTHER) }, Modifier.testTag("chip_Other"))
                    AssistChip({ newCat = true }, { Text("+ New category") })
                }
                if (newCat) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newCatName, { newCatName = it }, Modifier.weight(1f).testTag("newCategory"),
                        singleLine = true, placeholder = { Text(if (kind == Kind.SHOPPING) "Shop, e.g. IKEA" else "Category") })
                    Button(enabled = newCatName.isNotBlank(), onClick = {
                        val name = text.trim(); val cat = newCatName.trim()
                        reset()
                        scope.launch {
                            val existing = sections.firstOrNull { nameKey(it.name) == nameKey(cat) }
                            val sid = existing?.id ?: engine.newSection(kind, cat)
                            if (sid == null || engine.add(kind, name, sid, null, sync = false) == null) hint = SyncEngine.NOT_LOADED
                            else engine.flush(force = true)
                        }
                    }) { Text("Create") }
                }
            }

            if (!lists) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(assignee == null, { assignee = null }, { Text("Anyone") }, Modifier.testTag("assignee_Anyone"))
                people.forEach { p ->
                    FilterChip(assignee == p.id, { assignee = p.id }, { Text(p.name) }, Modifier.testTag("assignee_${p.name}"))
                }
            }

            val long = tooLong(description)
            if (achievement) OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth().testTag("addDescription"),
                minLines = 2, maxLines = 5, label = { Text("Description (optional)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            long?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(onClick = { submit() }, enabled = text.isNotBlank() && long == null,
                modifier = Modifier.fillMaxWidth().testTag("addButton")) { Text("Add") }
        }
    }
}

/** Long-press sheet: who a task or achievement is for, and moving an item to another category/shop (teaches the memory). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveSheet(engine: SyncEngine, kind: Kind, item: ItemV, scope: CoroutineScope, onDismiss: () -> Unit) {
    val sections by remember(kind) { engine.moveTargets(kind) }.collectAsState(initial = emptyList())
    val people by remember(kind) { engine.people(kind) }.collectAsState(initial = emptyList())
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(16.dp).padding(bottom = 16.dp)) {
            if (kind == Kind.TASKS || kind == Kind.ACHIEVEMENTS) {
                Text("Who is it for?", style = MaterialTheme.typography.titleMedium)
                FlowRow(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf<Pair<String?, String>>(null to "Anyone") + people.map { it.id to it.name }).forEach { (uid, name) ->
                        val current = if (uid == null) item.assignee == null else item.assignee == name
                        FilterChip(current, {
                            onDismiss()
                            if (!current) scope.launch { engine.assign(item.id, uid, sync = false); engine.flush(force = true) }
                        }, { Text(name) }, Modifier.testTag("for_$name"))
                    }
                }
            }
            Text("Move ${item.content} to", style = MaterialTheme.typography.titleMedium)
            if (sections.isEmpty()) Text("This list has no categories yet.", Modifier.padding(vertical = 12.dp))
            (sections.map { it.name to it.id } + (OTHER to null)).forEach { (name, id) ->
                val current = item.sectionId == id
                Text(if (current) "$name (now)" else name,
                    Modifier.fillMaxWidth().testTag("move_$name").clickable(enabled = !current) {
                        onDismiss(); scope.launch { engine.move(item.id, id, sync = false); engine.flush(force = true) }
                    }.padding(vertical = 14.dp),
                    style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
