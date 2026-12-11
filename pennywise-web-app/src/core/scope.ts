/**
 * Which rows a figure counts: the profile shown, ignored accounts, and the date window.
 *
 * Ports:
 * - `domain/model/ProfileFilters.kt`: `effectiveProfileId`, `buildProfileAccountKeys`,
 *   `filterTransactionsByProfile`, `isTracked`, `filterTrackedByProfile`.
 * - `data/preferences/IgnoredAccountsStore.kt` (companion): `keyFor`, `isIgnored`, `withLinkedCards`.
 * - `presentation/home/HomeFigures.kt`: `trackedRowsFilter`, as a plain function of the
 *   values its flows carry (profile, latest balances, ignored keys, cards).
 * - `AnalyticsViewModel.scopeTransactions` (private, pure logic only): Analytics scopes by
 *   profile and drops the "hidden_accounts" keys, which are the ignored accounts' keys
 *   WITHOUT their linked cards (unlike Home), then the account filter.
 * - The app's date-range queries (`TransactionDao.getTransactionsBetweenDates`,
 *   `TransactionSplitDao.getTransactionsWithSplitsFiltered`): not deleted, and
 *   start-of-day ≤ dateTime ≤ end date at 23:59:59 (a row at 23:59:59.5 is out).
 *
 * An account's per-row "hidden" flag doesn't scope anything: a hidden account's rows stay
 * in history and totals (AccountBalanceEntity.isHidden). Archived accounts only leave net worth.
 */
import { type LocalDate, endOfDaySeconds, localDateTime, startOfDay } from "./dates";
import type { BalanceRow, CardRow, TransactionRow, WithSplits } from "./rows";

export const PERSONAL_PROFILE_ID = 1;
/** AccountBalanceEntity.WALLET_ACCOUNT_MARKER: a mobile-money wallet, keyed on its name alone. */
export const WALLET_ACCOUNT_MARKER = "WALLET";

/** IgnoredAccountsStore.keyFor: "bankName_accountLast4". */
export const keyFor = (bankName: string, accountLast4: string) => `${bankName}_${accountLast4}`;

const isBlank = (s: string | null | undefined): s is null | undefined | "" => s == null || s.trim() === "";

/**
 * IgnoredAccountsStore.isIgnored: a row from an unknown bank is never ignored; one with no
 * account digits only when its bank's wallet is ignored.
 */
export function isIgnored(ignored: ReadonlySet<string>, bankName: string | null, ...accountLast4: (string | null)[]): boolean {
  if (isBlank(bankName) || ignored.size === 0) return false;
  const identified = accountLast4.filter((a): a is string => !isBlank(a));
  if (identified.length === 0) return ignored.has(keyFor(bankName, WALLET_ACCOUNT_MARKER));
  return identified.some((a) => ignored.has(keyFor(bankName, a)));
}

/**
 * IgnoredAccountsStore.withLinkedCards: [ignored] plus each card drawing on an ignored
 * account, unless the card's key is also a real account's that isn't ignored.
 */
export function withLinkedCards(ignored: ReadonlySet<string>, cards: readonly CardRow[], balances: readonly BalanceRow[]): Set<string> {
  if (ignored.size === 0) return new Set(ignored);
  const accountKeys = new Set(balances.map((b) => keyFor(b.bankName, b.accountLast4)));
  const out = new Set(ignored);
  for (const card of cards) {
    if (card.accountLast4 == null || !ignored.has(keyFor(card.bankName, card.accountLast4))) continue;
    const cardKey = keyFor(card.bankName, card.cardLast4);
    if (accountKeys.has(cardKey) && !ignored.has(cardKey)) continue;
    out.add(cardKey);
  }
  return out;
}

/** buildProfileAccountKeys: profile id → its accounts' keys, in first-seen order. */
export function buildProfileAccountKeys(accounts: readonly BalanceRow[]): Map<number, Set<string>> {
  const out = new Map<number, Set<string>>();
  for (const a of accounts) {
    const keys = out.get(a.profileId) ?? new Set<string>();
    keys.add(keyFor(a.bankName, a.accountLast4));
    out.set(a.profileId, keys);
  }
  return out;
}

/** effectiveProfileId: its own profile, else its account's (first profile listing it), else Personal. */
export function effectiveProfileId(tx: TransactionRow, profileAccountKeys: Map<number, Set<string>>): number {
  if (tx.profileId != null) return tx.profileId;
  if (tx.bankName != null && tx.accountNumber != null) {
    const key = keyFor(tx.bankName, tx.accountNumber);
    for (const [profile, keys] of profileAccountKeys) if (keys.has(key)) return profile;
  }
  return PERSONAL_PROFILE_ID;
}

/** filterTransactionsByProfile: null = all profiles. */
export function filterTransactionsByProfile<T extends TransactionRow>(transactions: readonly T[], selectedProfileId: number | null, profileAccountKeys: Map<number, Set<string>>): T[] {
  if (selectedProfileId == null) return [...transactions];
  return transactions.filter((tx) => effectiveProfileId(tx, profileAccountKeys) === selectedProfileId);
}

/** isTracked: [profileId]'s (null for all), and not from an ignored account. */
export const isTracked = (tx: TransactionRow, profileId: number | null, ignoredAccountKeys: ReadonlySet<string>, profileAccountKeys: Map<number, Set<string>>): boolean =>
  !isIgnored(ignoredAccountKeys, tx.bankName, tx.accountNumber) &&
  (profileId == null || effectiveProfileId(tx, profileAccountKeys) === profileId);

export const filterTrackedByProfile = <T extends TransactionRow>(transactions: readonly T[], profileId: number | null, ignoredAccountKeys: ReadonlySet<string>, profileAccountKeys: Map<number, Set<string>>): T[] =>
  transactions.filter((tx) => isTracked(tx, profileId, ignoredAccountKeys, profileAccountKeys));

/**
 * trackedRowsFilter: the rows Home (and the Transactions list, and the chat) count.
 * [latestBalances] is every account's latest row ([latestBalances] in networth.ts), unfiltered.
 */
export function trackedRowsFilter(profileId: number | null, latestBalances: readonly BalanceRow[], ignored: Iterable<string>, cards: readonly CardRow[]): (tx: TransactionRow) => boolean {
  const ignoredKeys = withLinkedCards(new Set(ignored), cards, latestBalances);
  const accountKeys = buildProfileAccountKeys(latestBalances);
  return (tx) => isTracked(tx, profileId, ignoredKeys, accountKeys);
}

/**
 * AnalyticsViewModel.scopeTransactions: [profileId]'s rows (null = all), none whose
 * "bankName_accountNumber" is in [hiddenAccounts] (the ignored keys as stored, cards not
 * added), and only [accountKey]'s when one is picked.
 */
export function analyticsScope<T extends TransactionRow>(
  rows: readonly WithSplits<T>[],
  profileId: number | null,
  latestBalances: readonly BalanceRow[],
  hiddenAccounts: Iterable<string>,
  accountKey: string | null = null,
): WithSplits<T>[] {
  const hidden = new Set(hiddenAccounts);
  const kept = new Set(filterTransactionsByProfile(rows.map((r) => r.transaction), profileId, buildProfileAccountKeys(latestBalances)));
  return rows.filter((tw) => {
    const key = `${tw.transaction.bankName}_${tw.transaction.accountNumber}`;
    return kept.has(tw.transaction) && !hidden.has(key) && (isBlank(accountKey) || key === accountKey);
  });
}

/**
 * The app's date-range read: rows not deleted, from [start] (00:00) to [end] at 23:59:59,
 * newest first (ties newest id first). [currency] narrows it as Analytics' native mode does.
 */
export function between<T extends TransactionRow>(rows: readonly T[], start: LocalDate, end: LocalDate, currency?: string): T[] {
  const from = startOfDay(start);
  const to = endOfDaySeconds(end);
  return rows
    .map((tx) => [tx, localDateTime(tx.dateTime)] as const)
    .filter(([tx, at]) => !tx.isDeleted && at >= from && at <= to && (currency == null || tx.currency === currency))
    // Rows at the same time come newest id first: the app reads them through the date_time
    // index (upstream 74→75), which returns ties in descending row id.
    .sort((a, b) => (a[1] < b[1] ? 1 : a[1] > b[1] ? -1 : b[0].sourceId - a[0].sourceId))
    .map(([tx]) => tx);
}

/** [rows] with their splits attached (Room's @Relation), in [rows] order. */
export function withSplits<T extends TransactionRow>(rows: readonly T[], splits: readonly { sourceId: number; transactionId: number; category: string; amount: string }[]): WithSplits<T>[] {
  const byTx = new Map<number, typeof splits[number][]>();
  for (const s of [...splits].sort((a, b) => a.sourceId - b.sourceId)) {
    const list = byTx.get(s.transactionId);
    if (list) list.push(s);
    else byTx.set(s.transactionId, [s]);
  }
  return rows.map((transaction) => ({ transaction, splits: byTx.get(transaction.sourceId) ?? [] }));
}
