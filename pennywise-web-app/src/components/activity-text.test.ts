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

  it("a loan's settle, a repayment that paid it off, and a reopen read as such, in the loan's currency", () => {
    const loan = { ...base, tbl: "loans", label: "Person A" };
    const settle = { status: ["ACTIVE", "SETTLED"], remainingAmount: ["25", "0"], settledAt: [null, "2026-11-30T09:00:00"] };
    expect(entryText(false, { ...loan, info: { currency: "USD", fields: settle } })).toMatchObject({ title: "Settled up", note: "$25 was still owed", subject: "Loan · Person A" });
    expect(entryText(true, { ...loan, info: { currency: "USD", fields: settle } }).note).toBe(`${MASK} was still owed`);
    expect(entryText(false, { ...loan, info: { currency: "INR", fields: settle, byRepayment: true } })).toMatchObject({ title: "Paid off", note: null });
    expect(entryText(false, { ...loan, info: { currency: "INR", fields: { status: ["SETTLED", "ACTIVE"], remainingAmount: ["0", "500"] } } })).toMatchObject({ title: "Opened again", note: "₹500 owed" });
    // An amount whose currency the entry doesn't know is never shown as rupees.
    expect(entryText(false, { ...loan, info: { fields: { remainingAmount: ["600", "500"] } } }).title).toBe("Amount left: a different amount → a different amount");
    expect(undoText({ ...loan, info: { fields: settle } }, false)).toMatch(/^The loan with Person A opens again\. What is still owed is worked out from its repayments/);
    expect(undoText({ ...loan, info: { fields: settle } }, true)).toMatch(/^The loan with Person A is settled again/);
  });

  it("a transaction's links read as one line each, in its currency, masked while hidden", () => {
    const links = { splits: 3, tagsAdded: ["Trip"], tagsRemoved: ["Work"], people: 2, moneyBack: [{ amount: "200", linked: true }], goals: [{ name: "New laptop", amount: "12", currency: "USD", removed: false }] };
    expect(entryText(false, { ...base, info: { amount: "450", currency: "INR", links } }).title)
      .toBe("Split into 3 categories; Tags: +Trip −Work; Split with 2 people; Money back linked: ₹200; Counted toward “New laptop”: $12");
    expect(entryText(true, { ...base, info: { amount: "450", currency: "INR", links: { moneyBack: [{ amount: "200", linked: false }] } } }).title).toBe(`Money back unlinked: ${MASK}`);
    expect(entryText(false, { ...base, info: { currency: "INR", links: { splits: 0, people: 1 } } }).title).toBe("Category split removed; Split with 1 person");
    expect(entryText(false, { ...base, info: { currency: "INR", links: { trip: { name: "Goa", left: true }, group: { name: "Flatmates", removed: false }, paidBy: { amount: "100", removed: false } } } }).title)
      .toBe("Split with group “Flatmates”; Paid by someone else: ₹100; Left out of trip “Goa”");
  });

  it("what followed is said in words, not as a count of rows", () => {
    const t = entryText(false, { ...base, kind: "add", action: "added", info: { amount: "500", currency: "INR", also: ["balance", "moneyBack"], followers: 3 } });
    expect(t.note).toBe("Account balance updated too · Money back updated too");
    expect(entryText(false, { ...base, kind: "add", action: "added", info: { amount: "500", currency: "INR", followers: 3 } }).note).toBeNull();
  });

  it("accounts, plain lines and other tables", () => {
    const acct = { ...base, tbl: "account_balances", label: "Beta Bank 3333" };
    expect(entryText(false, { ...acct, info: { currency: "USD", fields: { balance: ["1500.75", "1800"] } } })).toMatchObject({ title: "Balance: $1,500.75 → $1,800", subject: "Account · Beta Bank 3333" });
    expect(entryText(true, { ...acct, info: { currency: "USD", fields: { lowBalanceThreshold: [null, "500"] } } }).title).toBe(`Low-balance alert: none → ${MASK}`);
    expect(entryText(false, { ...acct, info: { currency: "INR", fields: { isHidden: [false, true], accountIcon: ["bank", "card"] } } }).title).toBe("Hidden: off → on; Icon changed");
    expect(entryText(false, { ...base, tbl: "preferences", label: "", info: { plain: true, rows: 1 } })).toMatchObject({ title: "Settings changed", subject: "" });
    expect(entryText(false, { ...base, tbl: "loan_shares", label: "", info: { plain: true, rows: 2 } }).title).toBe("Transaction details changed");
    expect(entryText(false, { ...base, tbl: "merchant_mappings", label: "Swiggy", info: { fields: { category: ["Food", "Eating out"] } } }).subject).toBe("Merchant category · Swiggy");
  });

  it("the dialog says what will happen", () => {
    expect(undoText({ ...base, kind: "add", action: "added" }, false)).toMatch(/moves to the trash/);
    expect(undoText({ ...base, kind: "delete", action: "trashed" }, false)).toMatch(/comes back from the trash/);
    expect(undoText({ ...base, info: { fields: { category: ["Food", "Travel"] } } }, false)).toMatch(/^The category of “Example Cafe” goes back.*Nothing else changes\. Your phone gets it/);
    expect(undoText({ ...base, kind: "add", action: "added" }, false)).toMatch(/account balance/);
    expect(undoText(base, true)).toMatch(/makes the change again/);
  });
});
