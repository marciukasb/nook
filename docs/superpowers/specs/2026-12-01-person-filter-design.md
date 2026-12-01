# Whose tasks: a person filter on Tasks and Achievements (design)

Date: 2026-12-01 · Status: approved by the owner 2026-12-01 (option B)

## Why
Both pages always show everything. Each person wants to see quickly what's on their own plate.

## What
- A row of buttons at the top of **Tasks** and **Achievements**, looking like the add sheet's assignee chips:
  **All · Name · Name** (the members of that page's project, short names as elsewhere).
- **All** (default) shows everything. A **name** shows that person's items **and the unassigned ("Anyone") ones**,
  since either person could pick those up (owner's choice B).
- Each page remembers its own choice, also after the app is closed (my call). If the remembered person is no longer
  a member of the project, the page shows All.
- A matching sub-item keeps its parent (and the parent's parents) visible, so it has context (my call).
- Achievements: the folded "Done" list is filtered the same way, and its count follows (my call).
- Groceries/Shopping: no filter (nothing there is assigned).
- Only the app's screens change: nothing in Todoist, the widget or the kiosk.

## Approaches
1. **Filter the items before grouping (chosen):** one pure function `forPerson(items, name)` keeps matching items plus
   their ancestors; the pages run it before `group()` / `achievementLists()`. Small, testable without UI, and
   Done-section detection still works because ancestors are kept.
2. Hide rows after grouping: section headers and parents get messy (empty sections, orphaned sub-items).
3. Filter in the database query: needs assignee ids in the query and new flows; more code for no gain.

## How
- `core/Grouping.kt`: `forPerson(items: List<ItemV>, who: String?): List<ItemV>` (who = display name; null = all).
- The choice is stored as the person's Todoist id per page, in SharedPreferences (`Settings`), behind a small
  `Filters` interface so UI tests use an in-memory one. `NookApp` gets a `filters` parameter.
- Chips use `FilterChip` with test tags `filter_All`, `filter_<name>`.

## Not included
Filtering the widget or the add sheet's preselection; filtering Groceries/Shopping.

## Testing
Unit: `forPerson` (all, person + unassigned, other person hidden, ancestors kept, unknown parent). UI: chips shown on
Tasks and Achievements only; picking a name hides the other person's rows and keeps unassigned; Done list filtered;
choice remembered per page.
