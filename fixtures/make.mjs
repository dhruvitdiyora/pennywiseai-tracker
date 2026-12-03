// Synthetic backups: no real data. Run `node fixtures/make.mjs` to rewrite fixtures/v1.*.json.
import { writeFileSync } from "node:fs";

const t = (id, over = {}) => ({
  id, amount: "250.00", merchantName: `Shop ${id}`, category: "Groceries", transactionType: "EXPENSE",
  dateTime: "2026-03-10T09:30:00", transactionHash: `hash-${id}`, ...over,
});
const base = (v, database, extra = {}) => ({
  _format: `PennyWise Backup v${v}`, _created: "2026-03-31T21:05:07.123456789",
  metadata: { app_version: "2.0.0", database_version: 40 }, database, ...extra,
});

const files = {
  // Oldest shape: few tables, few columns, no settings.
  "v1.0": base("1.0", { transactions: [t(1), t(2, { transactionType: "INCOME", amount: "90000" })], categories: [{ id: 1, name: "Groceries", color: "#4CAF50" }] }),
  "v1.1": base("1.1", {
    transactions: [t(1, { currency: "USD", amount: "12.34" })],
    account_balances: [{ id: 1, bankName: "Example Bank", accountLast4: "1234", balance: "1000.50", timestamp: "2026-03-10T09:30" }],
  }),
  "v1.2": base("1.2", {
    transactions: [t(1), t(2)],
    transaction_splits: [{ id: 1, transactionId: 1, category: "Home", amount: "100.00" }, { id: 2, transactionId: 99, category: "Orphan", amount: "1" }],
    tags: [{ id: 1, name: "Trip" }], transaction_tag_cross_refs: [{ transactionId: 1, tagId: 1 }, { transactionId: 1, tagId: 9 }],
    profiles: [{ id: 1, name: "Personal", colorHex: "#112233" }],
    loans: [{ id: 1, personName: "Sample Person", direction: "LENT", originalAmount: "500", remainingAmount: "200", status: "ACTIVE" }],
  }),
  // Newest, plus things a newer app might add or get wrong.
  "v1.3": base("1.3", {
    transactions: [
      t(1, { amount: "123456789012345678.123456789", dateTime: "2026-03-31T23:59:59.999999999", updatedAt: null, isDeleted: null, budgetImpactType: "SOMETHING_NEW", futureField: { a: 1 } }),
      t(2, { budgetImpactType: "DEDUCT_SPENT", transactionType: "INCOME", transferPairId: "pair-1", lentSharesTotal: "50.00" }),
      t(3, { transactionType: "NEW_TYPE" }), t(4, { amount: "lots" }), t(5, { dateTime: "2026-02-31T00:00:00" }), t(2), "not a row",
    ],
    cards: [{ id: 1, cardLast4: "4321", cardType: "CREDIT", bankName: "Example Bank" }],
    merchant_aliases: [{ merchantName: "SHOP 1", alias: "Shop" }],
    exchange_rates: [{ id: 1, fromCurrency: "USD", toCurrency: "INR", rate: "83.1234567", provider: "x", updatedAt: "2026-03-30T00:00:00", expiresAt: "2026-03-31T00:00:00" }],
    transaction_groups: [{ id: 1, name: "Trip", note: null }],
    future_table: [{ id: 1 }],
  }, {
    preferences: {
      app: { ignored_accounts: ["Example Bank_9999"] },
      settings: { booleans: { count_credit_as_expense: true, dark_theme_enabled: null, other: true }, ints: { budget_cycle_start_day: 25 }, longs: { selected_profile_id: 1 }, strings: { display_currency: "INR", base_currency: 5 } },
    },
  }),
};
for (const [name, data] of Object.entries(files)) writeFileSync(new URL(`${name}.json`, import.meta.url), `${JSON.stringify(data, null, 1)}\n`);
