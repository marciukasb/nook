package lt.nook.app.data

import android.content.SharedPreferences

/** Whose items a page shows: a person's Todoist id per page (Tasks, Achievements), or null for everyone's. */
interface Filters {
    fun get(kind: Kind): String?
    fun set(kind: Kind, personId: String?)
}

class MemoryFilters : Filters {
    private val map = HashMap<Kind, String?>()
    override fun get(kind: Kind) = map[kind]
    override fun set(kind: Kind, personId: String?) { map[kind] = personId }
}

/** Remembered after the app closes. */
class PrefsFilters(private val prefs: SharedPreferences) : Filters {
    override fun get(kind: Kind): String? = prefs.getString("filter_${kind.name}", null)
    override fun set(kind: Kind, personId: String?) {
        prefs.edit().apply { if (personId == null) remove("filter_${kind.name}") else putString("filter_${kind.name}", personId) }.apply()
    }
}
