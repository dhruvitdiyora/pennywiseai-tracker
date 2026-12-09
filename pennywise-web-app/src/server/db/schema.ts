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
    /** "admin" or "member". The account made with SETUP_TOKEN is the admin. */
    role: text().notNull().default("member"),
    /** The account made with SETUP_TOKEN. At most one, so two racing setups can't both win. */
    firstUser: boolean("first_user").notNull().default(false),
  },
  (t) => [uniqueIndex("user_first").on(t.firstUser).where(sql`${t.firstUser}`)],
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

// ── Invites ──────────────────────────────────────────────────────────────────
// Sign-up needs one (or SETUP_TOKEN while there are no users). Only the token's hash is kept.

export const invite = pgTable("invite", {
  id: text().primaryKey(),
  tokenHash: text("token_hash").notNull().unique(),
  note: text(),
  createdBy: text("created_by").references(() => user.id, { onDelete: "set null" }),
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  usedAt: timestamp("used_at", { withTimezone: true }),
  usedBy: text("used_by").references(() => user.id, { onDelete: "set null" }),
  revokedAt: timestamp("revoked_at", { withTimezone: true }),
});

// ── The imported snapshots ───────────────────────────────────────────────────
// Only what the screens need (docs/import.md), one copy per user. Every key starts with
// `user_id`, which also indexes it, and deleting a user deletes their rows. `sourceId` is
// the phone's row id: two users' phones can share ids, so it is unique per user only.
// Amounts are unbounded numeric, read as strings. Date-times are the phone's local
// time with no zone, read as strings.

const owner = () => text("user_id").notNull().references(() => user.id, { onDelete: "cascade" });
const sourceId = () => bigint("source_id", { mode: "number" }).notNull();
const ref = (name: string) => bigint(name, { mode: "number" });
const local = (name: string) => timestamp(name, { mode: "string", precision: 6 });

export const importInfo = pgTable("import_info", {
  userId: owner().primaryKey(),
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
    userId: owner(),
    sourceId: sourceId(),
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
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] }), index("transactions_date").on(t.userId, t.dateTime)],
);

export const transactionSplits = pgTable(
  "transaction_splits",
  {
    userId: owner(),
    sourceId: sourceId(),
    transactionId: ref("transaction_id").notNull(),
    category: text().notNull(),
    amount: numeric().notNull(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] }), index("transaction_splits_transaction").on(t.userId, t.transactionId)],
);

export const transactionGroups = pgTable(
  "transaction_groups",
  {
    userId: owner(),
    sourceId: sourceId(),
    name: text().notNull(),
    note: text(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);

export const categories = pgTable(
  "categories",
  {
    userId: owner(),
    sourceId: sourceId(),
    name: text().notNull(),
    color: text().notNull(),
    icon: text(),
    parentId: ref("parent_id"),
    isSystem: boolean("is_system").notNull(),
    systemName: text("system_name"),
    isIncome: boolean("is_income").notNull(),
    isHidden: boolean("is_hidden").notNull(),
    displayOrder: integer("display_order").notNull(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);

export const tags = pgTable(
  "tags",
  { userId: owner(), sourceId: sourceId(), name: text().notNull() },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);

export const transactionTags = pgTable(
  "transaction_tags",
  { userId: owner(), transactionId: ref("transaction_id").notNull(), tagId: ref("tag_id").notNull() },
  (t) => [primaryKey({ columns: [t.userId, t.transactionId, t.tagId] })],
);

export const accountBalances = pgTable(
  "account_balances",
  {
    userId: owner(),
    sourceId: sourceId(),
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
  (t) => [
    primaryKey({ columns: [t.userId, t.sourceId] }),
    index("account_balances_account").on(t.userId, t.bankName, t.accountLast4, t.timestamp),
  ],
);

export const cards = pgTable(
  "cards",
  {
    userId: owner(),
    sourceId: sourceId(),
    cardLast4: text("card_last4").notNull(),
    cardType: text("card_type").notNull(),
    bankName: text("bank_name").notNull(),
    accountLast4: text("account_last4"),
    nickname: text(),
    isActive: boolean("is_active").notNull(),
    currency: text().notNull(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);

export const profiles = pgTable(
  "profiles",
  {
    userId: owner(),
    sourceId: sourceId(),
    name: text().notNull(),
    colorHex: text("color_hex").notNull(),
    sortOrder: integer("sort_order").notNull(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);

export const merchantAliases = pgTable(
  "merchant_aliases",
  {
    userId: owner(),
    merchantName: text("merchant_name").notNull(),
    alias: text().notNull(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.merchantName] })],
);

export const exchangeRates = pgTable(
  "exchange_rates",
  {
    userId: owner(),
    sourceId: sourceId(),
    fromCurrency: text("from_currency").notNull(),
    toCurrency: text("to_currency").notNull(),
    rate: numeric().notNull(),
    updatedAt: local("updated_at").notNull(),
    isCustomRate: boolean("is_custom_rate").notNull(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);

// For net worth and forgiven loans only: no person, no note.
export const loans = pgTable(
  "loans",
  {
    userId: owner(),
    sourceId: sourceId(),
    direction: text().notNull(),
    originalAmount: numeric("original_amount").notNull(),
    remainingAmount: numeric("remaining_amount").notNull(),
    currency: text().notNull(),
    status: text().notNull(),
    settledAt: local("settled_at"),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);

// A split bill's share lent to someone: finds a loan's first row when it has no linked one.
export const loanShares = pgTable(
  "loan_shares",
  {
    userId: owner(),
    sourceId: sourceId(),
    transactionId: ref("transaction_id").notNull(),
    loanId: ref("loan_id").notNull(),
    amount: numeric().notNull(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.sourceId] })],
);
