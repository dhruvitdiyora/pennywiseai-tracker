import { sql } from "drizzle-orm";
import { bigint, boolean, index, integer, jsonb, numeric, pgTable, primaryKey, text, timestamp, uniqueIndex } from "drizzle-orm/pg-core";

// ── Sign-in (better-auth's tables) ───────────────────────────────────────────

export const user = pgTable(
  "user",
  {
    id: text().primaryKey(),
    name: text().notNull(),
    email: text().notNull().unique(),
    emailVerified: boolean("email_verified").notNull().default(false),
    image: text(),
    createdAt: timestamp("created_at").notNull().defaultNow(),
    updatedAt: timestamp("updated_at").notNull().defaultNow(),
  },
  // This server has one owner. The database enforces it, so two racing sign-ups can't both win.
  () => [uniqueIndex("user_single_owner").on(sql`(true)`)],
);

export const session = pgTable("session", {
  id: text().primaryKey(),
  expiresAt: timestamp("expires_at").notNull(),
  token: text().notNull().unique(),
  createdAt: timestamp("created_at").notNull().defaultNow(),
  updatedAt: timestamp("updated_at").notNull().defaultNow(),
  ipAddress: text("ip_address"),
  userAgent: text("user_agent"),
  userId: text("user_id").notNull().references(() => user.id, { onDelete: "cascade" }),
});

export const account = pgTable("account", {
  id: text().primaryKey(),
  accountId: text("account_id").notNull(),
  providerId: text("provider_id").notNull(),
  userId: text("user_id").notNull().references(() => user.id, { onDelete: "cascade" }),
  accessToken: text("access_token"),
  refreshToken: text("refresh_token"),
  idToken: text("id_token"),
  accessTokenExpiresAt: timestamp("access_token_expires_at"),
  refreshTokenExpiresAt: timestamp("refresh_token_expires_at"),
  scope: text(),
  password: text(),
  createdAt: timestamp("created_at").notNull().defaultNow(),
  updatedAt: timestamp("updated_at").notNull().defaultNow(),
});

export const verification = pgTable("verification", {
  id: text().primaryKey(),
  identifier: text().notNull(),
  value: text().notNull(),
  expiresAt: timestamp("expires_at").notNull(),
  createdAt: timestamp("created_at").notNull().defaultNow(),
  updatedAt: timestamp("updated_at").notNull().defaultNow(),
});

// ── The imported snapshot ────────────────────────────────────────────────────
// Only what the screens need (docs/import.md). `sourceId` is the phone's row id.
// Amounts are unbounded numeric, read as strings. Date-times are the phone's local
// time with no zone, read as strings.

const sourceId = () => bigint("source_id", { mode: "number" });
const ref = (name: string) => bigint(name, { mode: "number" });
const local = (name: string) => timestamp(name, { mode: "string", precision: 6 });

export const importInfo = pgTable("import_info", {
  id: integer().primaryKey().default(1),
  importedAt: timestamp("imported_at", { withTimezone: true }).notNull(),
  backupCreated: text("backup_created"),
  format: text().notNull(),
  appVersion: text("app_version").notNull(),
  databaseVersion: integer("database_version").notNull(),
  counts: jsonb().$type<Record<string, { stored: number; skipped: number }>>().notNull(),
  settings: jsonb().$type<Record<string, unknown>>().notNull(),
});

export const transactions = pgTable(
  "transactions",
  {
    sourceId: sourceId().primaryKey(),
    transactionHash: text("transaction_hash").notNull(),
    amount: numeric().notNull(),
    currency: text().notNull(),
    merchantName: text("merchant_name").notNull(),
    category: text().notNull(),
    transactionType: text("transaction_type").notNull(),
    dateTime: local("date_time").notNull(),
    description: text(),
    bankName: text("bank_name"),
    accountNumber: text("account_number"),
    balanceAfter: numeric("balance_after"),
    isRecurring: boolean("is_recurring").notNull(),
    isDeleted: boolean("is_deleted").notNull(),
    excludedFromAnalytics: boolean("excluded_from_analytics").notNull(),
    updatedAt: local("updated_at"),
    fromAccount: text("from_account"),
    toAccount: text("to_account"),
    fromBankName: text("from_bank_name"),
    toBankName: text("to_bank_name"),
    reference: text(),
    loanId: ref("loan_id"),
    loanContribution: numeric("loan_contribution"),
    lentSharesTotal: numeric("lent_shares_total"),
    budgetCategory: text("budget_category"),
    budgetImpactType: text("budget_impact_type"),
    groupId: ref("group_id"),
    profileId: ref("profile_id"),
    transferPairId: text("transfer_pair_id"),
  },
  (t) => [index("transactions_date").on(t.dateTime)],
);

export const transactionSplits = pgTable(
  "transaction_splits",
  {
    sourceId: sourceId().primaryKey(),
    transactionId: ref("transaction_id").notNull(),
    category: text().notNull(),
    amount: numeric().notNull(),
  },
  (t) => [index("transaction_splits_transaction").on(t.transactionId)],
);

export const transactionGroups = pgTable("transaction_groups", {
  sourceId: sourceId().primaryKey(),
  name: text().notNull(),
  note: text(),
});

export const categories = pgTable("categories", {
  sourceId: sourceId().primaryKey(),
  name: text().notNull(),
  color: text().notNull(),
  icon: text(),
  parentId: ref("parent_id"),
  isSystem: boolean("is_system").notNull(),
  systemName: text("system_name"),
  isIncome: boolean("is_income").notNull(),
  isHidden: boolean("is_hidden").notNull(),
  displayOrder: integer("display_order").notNull(),
});

export const tags = pgTable("tags", { sourceId: sourceId().primaryKey(), name: text().notNull() });

export const transactionTags = pgTable(
  "transaction_tags",
  { transactionId: ref("transaction_id").notNull(), tagId: ref("tag_id").notNull() },
  (t) => [primaryKey({ columns: [t.transactionId, t.tagId] })],
);

export const accountBalances = pgTable(
  "account_balances",
  {
    sourceId: sourceId().primaryKey(),
    bankName: text("bank_name").notNull(),
    accountLast4: text("account_last4").notNull(),
    balance: numeric().notNull(),
    timestamp: local("timestamp").notNull(),
    transactionId: ref("transaction_id"),
    creditLimit: numeric("credit_limit"),
    isCreditCard: boolean("is_credit_card").notNull(),
    sourceType: text("source_type"),
    accountType: text("account_type"),
    currency: text().notNull(),
    statementDay: integer("statement_day"),
    profileId: ref("profile_id").notNull(),
    alias: text(),
    lowBalanceThreshold: numeric("low_balance_threshold"),
    cardDueDay: integer("card_due_day"),
    cardBillAmount: numeric("card_bill_amount"),
    cardBillAsOf: local("card_bill_as_of"),
    includeInNetWorth: boolean("include_in_net_worth").notNull(),
    isHidden: boolean("is_hidden").notNull(),
    isArchived: boolean("is_archived").notNull(),
    accountGroup: text("account_group"),
    accountIcon: text("account_icon"),
    accountNote: text("account_note"),
  },
  (t) => [index("account_balances_account").on(t.bankName, t.accountLast4, t.timestamp)],
);

export const cards = pgTable("cards", {
  sourceId: sourceId().primaryKey(),
  cardLast4: text("card_last4").notNull(),
  cardType: text("card_type").notNull(),
  bankName: text("bank_name").notNull(),
  accountLast4: text("account_last4"),
  nickname: text(),
  isActive: boolean("is_active").notNull(),
  currency: text().notNull(),
});

export const profiles = pgTable("profiles", {
  sourceId: sourceId().primaryKey(),
  name: text().notNull(),
  colorHex: text("color_hex").notNull(),
  sortOrder: integer("sort_order").notNull(),
});

export const merchantAliases = pgTable("merchant_aliases", {
  merchantName: text("merchant_name").primaryKey(),
  alias: text().notNull(),
});

export const exchangeRates = pgTable("exchange_rates", {
  sourceId: sourceId().primaryKey(),
  fromCurrency: text("from_currency").notNull(),
  toCurrency: text("to_currency").notNull(),
  rate: numeric().notNull(),
  updatedAt: local("updated_at").notNull(),
  isCustomRate: boolean("is_custom_rate").notNull(),
});

// For net worth and forgiven loans only: no person, no note.
export const loans = pgTable("loans", {
  sourceId: sourceId().primaryKey(),
  direction: text().notNull(),
  originalAmount: numeric("original_amount").notNull(),
  remainingAmount: numeric("remaining_amount").notNull(),
  currency: text().notNull(),
  status: text().notNull(),
  settledAt: local("settled_at"),
});

// A split bill's share lent to someone: finds a loan's first row when it has no linked one.
export const loanShares = pgTable("loan_shares", {
  sourceId: sourceId().primaryKey(),
  transactionId: ref("transaction_id").notNull(),
  loanId: ref("loan_id").notNull(),
  amount: numeric().notNull(),
});
