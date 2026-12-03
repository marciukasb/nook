# Hold and drag to reorder tasks (design)

Date: 2026-12-03 · Status: owner's request ("hold and then drag up or down", Tasks only for now; release when done)

## What
- **Tasks page only.** Hold a top-level task, then drag it up or down: it follows the finger and swaps places with the
  task it passes (past half of that row). Its sub-tasks travel with it. Reordering stays within its section.
- **Hold and let go without moving:** the "Move to section" sheet, as before (it opens on release now).
  A hold never counts as a tap, so it never ticks the task.
- Sub-tasks and the other lists keep the old hold menu.
- With the person filter on, the task lands right after the task it was dropped below; hidden tasks keep their places.
- Saved at once on the phone and sent to Todoist as one `item_reorder` of all the siblings (child_order 1..n), so the
  kiosk, the widget and the other phone follow. Temp ids of tasks added offline are mapped inside that command too.

## How
`core/Reorder.kt placeAfter`, `SyncEngine.reorder(id, afterId)`, `Protocol.reorderItems` (+ nested id mapping),
`NookApp.ListContent`: the row's long-press starts the drag; a pointer watcher on the Initial pass follows the finger,
consumes the events (no scrolling, no tap) and finishes on release.

## Not included
Auto-scroll while dragging near the edge; dragging into another section; reordering sub-tasks; other lists.
