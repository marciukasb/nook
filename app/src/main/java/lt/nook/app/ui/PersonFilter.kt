package lt.nook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import lt.nook.app.data.Filters
import lt.nook.app.data.Kind
import lt.nook.app.data.PersonE
import lt.nook.app.sync.SyncEngine

/** A page's person filter: the members of its project, and the one chosen (null = All, also when the remembered
 *  person is no longer a member). [people] is null until loaded. */
class Who(val people: List<PersonE>?, val chosen: PersonE?, val choose: (String?) -> Unit) {
    /** The display name to filter by (see core forPerson), null = everyone's. */
    val name: String? get() = chosen?.name
}

@Composable
fun rememberWho(engine: SyncEngine, kind: Kind, filters: Filters): Who {
    val people by remember(kind) { engine.people(kind) }.collectAsState(initial = null)
    var id by remember(kind) { mutableStateOf(filters.get(kind)) }
    return Who(people, people?.firstOrNull { it.id == id }) { new -> filters.set(kind, new); id = new }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonChips(who: Who) {
    val people = who.people ?: return
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(who.chosen == null, { who.choose(null) }, { Text("All") }, Modifier.testTag("filter_All"))
        people.forEach { p ->
            FilterChip(who.chosen?.id == p.id, { who.choose(p.id) }, { Text(p.name) }, Modifier.testTag("filter_${p.name}"))
        }
    }
}
