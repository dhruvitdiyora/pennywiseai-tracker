import type { ActivityItem } from "@/server/sync/activity";
import type { ActivityRow } from "./ActivityList";
import { entryText, undoText } from "./activity-text";

/** Log entries as the list draws them: their text worked out here, amounts masked while hidden. */
export function activityRows(entries: ActivityItem[], hidden: boolean): ActivityRow[] {
  return entries.map((e) => ({
    id: e.id, at: e.at, text: entryText(hidden, e), undo: e.undo, ...(e.reason ? { reason: e.reason } : {}),
    href: e.tbl === "transactions" && e.row ? (e.row.trashed ? "/transactions/trash" : `/transactions/${e.row.pageId}`)
      : e.tbl === "categories" && e.action !== "deleted" ? "/settings/categories" : null,
    undoMessage: undoText(e, false), redoMessage: undoText(e, true), isUndo: e.undoOf !== null,
  }));
}
