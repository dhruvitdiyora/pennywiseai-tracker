import { describe, expect, it } from "vitest";
import { MASK } from "@/core/format";
import { type EntryLike, entryText, undoText } from "./activity-text";

const base: EntryLike = { kind: "change", action: "changed", tbl: "transactions", label: "Example Cafe", fromSms: false, deviceName: "Pixel 9", deviceId: "d1", undoOf: null, info: {} };

describe("activity text", () => {
  it("says what changed, before and after, with the merchant and the amount in its currency", () => {
    const t = entryText(false, { ...base, info: { amount: "450", currency: "INR", fields: { category: ["Food", "Travel"], excludedFromAnalytics: [false, true] } } });
    expect(t.title).toBe("Category: Food → Travel; Exclude from analytics: off → on");
    expect(t.subject).toBe("Example Cafe");
    expect(t.amount).toBe("₹450");
    expect(t.by).toBe("Pixel 9");
    expect(t.dot).toBe("change");
  });

  it("masks every amount while amounts are hidden, in the headline too", () => {
    const t = entryText(true, { ...base, info: { amount: "12.5", currency: "USD", fields: { amount: ["10", "12.5"] } } });
    expect(t.amount).toBe(MASK);
    expect(t.title).toBe(`Amount: ${MASK} → ${MASK}`);
    expect(entryText(false, { ...base, info: { amount: "12.5", currency: "USD", fields: { amount: ["10", "12.5"] } } }).title).toBe("Amount: $10 → $12.50");
  });

  it("names SMS adds, the website, summaries and undos", () => {
    expect(entryText(false, { ...base, kind: "add", action: "added", fromSms: true, info: { amount: "1", currency: "EUR" } }).title).toBe("Added from SMS");
    expect(entryText(false, { ...base, deviceName: null, deviceId: null }).by).toBe("Website");
    expect(entryText(false, { ...base, kind: "bulk", action: "imported", tbl: "backup", label: "", deviceName: null, deviceId: null, info: { transactions: 2340 } }))
      .toMatchObject({ title: "Backup imported: 2,340 transactions", by: "Import", amount: null, dot: "bulk" });
    expect(entryText(false, { ...base, kind: "bulk", action: "synced", tbl: "sync", info: { rows: 1200, first: true } }).title).toBe("First sync: 1,200 changes");
    expect(entryText(false, { ...base, undoOf: 4, info: { fields: { category: ["Travel", "Food"] } } }).title).toBe("Undo · Category: Travel → Food");
    expect(entryText(false, { ...base, tbl: "categories", label: "Meals", info: { fields: { name: ["Food", "Meals"] }, followers: 240 } }))
      .toMatchObject({ subject: "Category · Meals", note: "And 240 rows that named it", amount: null });
  });

  it("the dialog says what will happen", () => {
    expect(undoText({ ...base, kind: "add", action: "added" }, false)).toMatch(/moves to the trash/);
    expect(undoText({ ...base, kind: "delete", action: "trashed" }, false)).toMatch(/comes back from the trash/);
    expect(undoText({ ...base, info: { fields: { category: ["Food", "Travel"] } } }, false)).toMatch(/^The category of “Example Cafe” goes back.*Nothing else changes\. Your phone gets it/);
    expect(undoText({ ...base, kind: "add", action: "added" }, false)).toMatch(/account balance/);
    expect(undoText(base, true)).toMatch(/makes the change again/);
  });
});
