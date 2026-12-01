# Person filter Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** All · Name · Name chips on Tasks and Achievements that show one person's items plus unassigned ones.

**Architecture:** A pure `forPerson` filter applied before grouping; the choice (person id per page) stored via a
small `Filters` interface (SharedPreferences in the app, in-memory in tests).

**Tech Stack:** Kotlin, Jetpack Compose (Material 3 FilterChip), Robolectric tests (`.superpowers/t.sh`).

**Spec:** docs/superpowers/specs/2026-12-01-person-filter-design.md

## Global Constraints
- Labels exactly "All" and the short names from `engine.people(kind)`; tags `filter_All`, `filter_<name>`.
- Only Tasks and Achievements; no Todoist/widget changes.
- UI tests use `createComposeRule(StandardTestDispatcher())`.

## Review Focus
- Remembered person who left the project → page shows All (test in Task 2).
- Unassigned sub-item under the other person's parent → parent shown for context (Task 1 test).
- Achievements Done count follows the filter (Task 2 test).
- Switching tabs keeps each page's own choice (Task 2 test).
- Sub-item whose parent isn't loaded (unknown parentId) → treated as a root, no crash (Task 1 test).

---

### Task 1: `forPerson`

**Files:** Modify `app/src/main/java/lt/nook/app/core/Grouping.kt`; Test `app/src/test/java/lt/nook/app/core/GroupingTest.kt`

**Produces:** `fun forPerson(items: List<ItemV>, who: String?): List<ItemV>` — who = display name, null = all; keeps
items with assignee == who or null, plus all their ancestors; original order.

- [ ] Tests: null returns input; "Ann" keeps Ann's + unassigned, drops Ben's; Ben's parent of an Ann sub-item kept;
      unknown parentId doesn't crash. Run `.superpowers/t.sh --tests '*GroupingTest*'` → FAIL, implement, → PASS.

### Task 2: chips on the pages + remembered choice

**Files:** Create `app/src/main/java/lt/nook/app/data/Filters.kt`; modify `ui/NookApp.kt`, `ui/AchievementsTab.kt`,
`NookApplication.kt`/`MainActivity.kt`; Test `app/src/test/java/lt/nook/app/ui/FilterUiTest.kt`

**Produces:** `interface Filters { fun get(kind: Kind): String?; fun set(kind: Kind, personId: String?) }`,
`class MemoryFilters : Filters`, `class PrefsFilters(prefs: SharedPreferences) : Filters` (key `filter_<KIND>`).
`NookApp(..., filters: Filters = MemoryFilters())`. A `PersonFilter(engine, kind, filters)` composable row.

- [ ] UI tests: no chips on Groceries; Tasks chips, pick a name hides the other's task, keeps unassigned; All shows
      again; Achievements Done count filtered; choice per page survives switching tabs; stored id of a non-member → All.
- [ ] Implement, run all tests (`.superpowers/t.sh`) → exit 0; commit.
