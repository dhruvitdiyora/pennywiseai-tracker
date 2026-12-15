import "server-only";
import { randomUUID } from "node:crypto";
import { and, eq, sql } from "drizzle-orm";
import { CURRENCIES } from "@/core/format";
import type { Db } from "../db";
import * as s from "../db/schema";
import { getImportInfo } from "../import/store";
import { nowIn } from "../queries/common";
import { hasPairedDevice, lockUserSync } from "./devices";
import { importBackupIn } from "./seed";
import { EditError, type WebChange, webWrite } from "./web";
import { BalanceBook, isoLocal, nanosOf } from "./balances";

/** DefaultCategoryData.ALL: the app's built-in categories, in its order (name, colour, income). */
export const DEFAULT_CATEGORIES: readonly (readonly [string, string, boolean])[] = [
  ["Groceries", "#5AC85A", false], ["Food & Dining", "#FC8019", false], ["Transportation", "#37474F", false],
  ["Bills & Utilities", "#4CAF50", false], ["Rent", "#7E57C2", false], ["Shopping", "#FF9900", false],
  ["Healthcare", "#10847E", false], ["Subscriptions", "#5C6BC0", false], ["Entertainment", "#E50914", false],
  ["Gifts", "#F9A825", false], ["Charity", "#E57373", false], ["Travel", "#00BCD4", false], ["Education", "#673AB7", false],
  ["Personal Care", "#6A4C93", false], ["Fitness", "#FF3278", false], ["Mobile", "#2A3890", false], ["Insurance", "#0066CC", false],
  ["Banking", "#004C8F", false], ["Investments", "#00D09C", false], ["Others", "#757575", false],
  ["Salary", "#4CAF50", true], ["Freelance", "#1E88E5", true], ["Income", "#4CAF50", true],
];

/** What the Import page calls data that was never in a file. */
export const STARTED_HERE = "Started on this site";

/**
 * Begins an account with nothing in it, for someone with no phone app and no backup (an iPhone):
 * what a new install of the app holds, its categories and profiles, in the person's currency. It
 * is stored as an import is, so a phone that signs in later finds its own rows here.
 */
export async function startFresh(db: Db, userId: string, input: { currency: unknown; timeZone: unknown }, local: string, now = new Date()) {
  const currency = CURRENCIES.find((c) => c === input.currency);
  if (!currency) throw new EditError("Pick a currency.");
  if (nowIn(input.timeZone, now) === null) throw new EditError("Your browser didn't say its time zone. Reload the page and try again.");
  const root = {
    _format: "PennyWise Backup v1.3",
    database: {
      categories: DEFAULT_CATEGORIES.map(([name, color, isIncome], i) => ({
        id: i + 1, name, color, icon: null, parentId: null, isSystem: true, systemName: name, isIncome, isHidden: false,
        displayOrder: i + 1, createdAt: local, updatedAt: local,
      })),
      profiles: [
        { id: 1, name: "Personal", colorHex: "#4CAF50", sortOrder: 0 },
        { id: 2, name: "Business", colorHex: "#2196F3", sortOrder: 1 },
      ],
    },
    preferences: { settings: { strings: { base_currency: currency } } },
  };
  await db.transaction(async (tx) => {
    await lockUserSync(tx, userId);
    if (await hasPairedDevice(tx, userId)) throw new EditError("Your phone is connected, so its data arrives here by itself. Open the app on it to sync.", 409);
    if (await getImportInfo(tx as unknown as Db, userId)) throw new EditError("This account already has data. Reload the page.", 409);
    const backup = await importBackupIn(tx, userId, root, now);
    await tx.update(s.importInfo).set({
      format: STARTED_HERE, backupCreated: null, settings: { ...backup.settings, web_time_zone: input.timeZone },
    }).where(eq(s.importInfo.userId, userId));
  });
}

export const ACCOUNT_TYPES = ["SAVINGS", "CURRENT", "CREDIT", "CASH", "WALLET"] as const;
export interface NewAccount { type: unknown; bankName: unknown; last4: unknown; balance: unknown; currency: unknown }

/**
 * Adds an account kept by hand, as the phone's Add account does (ManageAccountsViewModel.addAccount):
 * a card is one MANUAL row of what is owed; any other gets an OPENING row and the MANUAL row its
 * transactions then move (AccountBalanceRepository.seedManualAccount). Entries it already has (it
 * was deleted and added again) are in the balance typed, so the opening is that minus them (#1805).
 */
export async function addAccount(db: Db, userId: string, input: NewAccount, local: string, now = new Date()) {
  const type = ACCOUNT_TYPES.find((t) => t === input.type);
  if (!type) throw new EditError("Pick the kind of account.");
  const bankName = typeof input.bankName === "string" ? input.bankName.trim() : "";
  if (!bankName || bankName.length > 60 || bankName.includes("\0")) throw new EditError("Give it a name of up to 60 characters.");
  const typed = typeof input.last4 === "string" ? input.last4.trim() : "";
  if (typed && !/^\d{4}$/.test(typed)) throw new EditError("Enter the last 4 digits only.");
  // accountIdentifier: cash and wallets have no number of their own.
  const last4 = typed || (type === "CASH" ? "CASH" : type === "WALLET" ? "WALLET" : "");
  if (!last4) throw new EditError("Enter the account's last 4 digits.");
  const m = typeof input.balance === "string" ? /^(-?)0*(\d{1,15})(?:\.(\d{1,8}))?$/.exec(input.balance.trim()) : null;
  if (!m) throw new EditError("Enter the balance as a number, such as 2500.");
  const balance = `${m[1] && /[1-9]/.test(m[2]! + (m[3] ?? "")) ? "-" : ""}${m[2]}${m[3] ? `.${m[3]}` : ""}`;
  const currency = CURRENCIES.find((c) => c === input.currency);
  if (!currency) throw new EditError("Pick a currency.");
  return webWrite(db, userId, now, async (tx) => {
    if (!(await getImportInfo(tx as unknown as Db, userId))) throw new EditError("Start your account on Home first.", 409);
    const r = s.syncRows;
    const taken = await tx.select({ n: sql<number>`1` }).from(r).where(and(eq(r.userId, userId), eq(r.tbl, "account_balances"), eq(r.deleted, false),
      sql`${r.data}->>'bankName' = ${bankName}`, sql`${r.data}->>'accountLast4' = ${last4}`)).limit(1);
    if (taken.length) throw new EditError("You already have that account.", 409);
    const at = nanosOf(local) ?? BigInt(now.getTime()) * 1_000_000n;
    const row = (sourceType: string, timestamp: string) => ({
      bankName, accountLast4: last4, balance, timestamp, transactionId: null, creditLimit: null, isCreditCard: type === "CREDIT", smsSource: null,
      sourceType, accountType: type, createdAt: local, currency, statementDay: null, profileId: 1, alias: null, lowBalanceThreshold: null,
      cardDueDay: null, cardBillAmount: null, cardBillAsOf: null, includeInNetWorth: true, isHidden: false, isArchived: false,
      accountGroup: null, accountIcon: null, accountNote: null,
    });
    const opening = type === "CREDIT" ? null
      : { ...row("OPENING", isoLocal(at - 1_000_000_000n)), balance: await (await BalanceBook.load(tx, userId, local)).openingBefore(bankName, last4, currency, balance) };
    const rows = opening ? [opening, row("MANUAL", isoLocal(at))] : [row("MANUAL", isoLocal(at))];
    const changes: WebChange[] = rows.map((data) => ({ tbl: "account_balances", syncId: randomUUID(), op: "upsert", data }));
    return { changes, result: { key: `${bankName}_${last4}` } };
  });
}
