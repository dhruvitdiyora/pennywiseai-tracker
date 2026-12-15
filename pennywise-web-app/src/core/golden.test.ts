/**
 * The app's own figures, reproduced exactly.
 *
 * fixtures/golden/ is written by WebGoldenExportTest in the PennyWise app
 * (app/src/test/java/com/pennywiseai/tracker/golden/; run it with PENNYWISE_GOLDEN_DIR set to
 * this folder): a synthetic backup, and every figure the app's Kotlin computes from it,
 * keyed by case. Here the backup goes through the importer's parser, the TS core computes
 * each case, and every figure must match: decimals as strings at the app's scale, the rest
 * as text. Regenerate both files after any change to the app's money rules.
 */
import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { parseBackup } from "@/server/import/parse";
import { analyticsRowsFor, amountByCategory, defaultTypeFilter, expandWithChildren, netOf, parentNameOf, refundNetting, type TypeFilter } from "./analytics";
import { currentCycle, lastWorkingDayOfMonth, nextCycleStart, previousCycle } from "./cycle";
import { type Dec, dec, plainAtScale } from "./decimal";
import { BANK_CURRENCIES, formatByCurrency, formatCurrency, supportedCurrencies } from "./format";
import { homeCycle, homePreviousCycle } from "./home";
import { allForTotals, combinedBreakdown, convertedSpent, countedAmount, countingTransferPairsOnce, forTotals, ledgerType, moneyInMotion, samePointCutoff, withSplitsForTotals } from "./ledger";
import { settlementLoss } from "./loans";
import { digits, fromPlain, toPlain } from "./minor-units";
import { type LoanData, groupsList, summarize } from "./people";
import { latestBalances, lentBorrowed, netWorth, netWorthHistory, type NetWorthRange, trendPoints } from "./networth";
import { convertedEstimate, rateConverter } from "./rates";
import type { TransactionRow, WithSplits } from "./rows";
import { analyticsScope, between, withSplits } from "./scope";

type Case = { params: Record<string, string>; figures: Record<string, string> };
const expected = JSON.parse(readFileSync("fixtures/golden/expected.json", "utf8")) as {
  _note: string; today: string; bankCurrencies: Record<string, string>; cases: Record<string, Case>;
};

// The backup, read as the importer reads it, then shaped as stored rows (`id` → `sourceId`).
const b = parseBackup(readFileSync("fixtures/golden/backup.json", "utf8"));
const stored = <T extends { id: number }>(rows: T[]) => rows.map(({ id, ...row }) => ({ sourceId: id, ...row }));
const db = {
  transactions: stored(b.transactions),
  splits: stored(b.splits),
  balances: stored(b.balances),
  cards: stored(b.cards),
  loans: stored(b.loans),
  loanShares: stored(b.loanShares),
  rates: stored(b.rates),
  categories: stored(b.categories),
};
const ignored = b.settings.ignored_accounts as string[];
const latest = latestBalances(db.balances);
const convert = rateConverter(db.rates);
const all = (rows: readonly { sourceId: number }[]) => rows.map((r) => r.sourceId).sort((x, y) => x - y).join(",");
const profileOf = (p: string | undefined) => (p == null || p === "all" ? null : Number(p));

type Figures = Record<string, Dec | string>;
const put = (out: Figures, prefix: string, map: Map<string, Dec>) => { for (const [k, v] of map) out[`${prefix}.${k}`] = v; };

// ── Each case, computed by the TS core ───────────────────────────────────────

async function homeCase(name: string, p: Record<string, string>): Promise<Figures> {
  const input = {
    transactions: db.transactions, latestBalances: latest, cards: db.cards, loans: db.loans, loanShares: db.loanShares, ignored,
    profileId: profileOf(p.profileId), countCreditAsExpense: p.countCreditAsExpense === "true",
    cycleStartDay: Number(p.cycleStartDay), today: p.today!,
  };
  const out: Figures = {};
  if (name === "home.personal.lastCycle") {
    const prev = homePreviousCycle(input);
    out["window.start"] = prev.cycle[0];
    out["window.end"] = prev.cycle[1];
    out["samePoint.cutoff"] = prev.cutoff;
    for (const [c, v] of prev.breakdown) { out[`income.${c}`] = v.income; out[`expenses.${c}`] = v.expenses; out[`net.${c}`] = v.total; }
    for (const [c, v] of prev.samePoint) out[`samePoint.expenses.${c}`] = v.expenses;
    put(out, "forgiven", prev.forgiven);
    return out;
  }
  const home = homeCycle(input);
  out["window.start"] = home.cycle[0];
  out["window.end"] = home.cycle[1];
  out["rows.tracked"] = all(home.tracked);
  out["rows.counted"] = all(allForTotals(home.tracked));
  for (const [c, v] of home.breakdown) { out[`income.${c}`] = v.income; out[`expenses.${c}`] = v.expenses; out[`net.${c}`] = v.total; }
  put(out, "forgiven", home.forgiven);
  for (const target of ["INR", "USD", "JPY"]) {
    const spent = await convertedSpent(new Map([...home.breakdown].map(([c, v]) => [c, v.expenses])), home.forgiven, target, convert);
    out[`spent.${target}.total`] = spent.total;
    put(out, `spent.${target}.leftOut`, spent.leftOut);
    const combined = await combinedBreakdown(home.breakdown, target, convert);
    out[`combined.${target}.income`] = combined.income;
    out[`combined.${target}.expenses`] = combined.expenses;
    out[`combined.${target}.net`] = combined.total;
    const motion = await moneyInMotion(home.tracked, (tx) => (tx.currency === target ? dec(tx.amount) : convert(dec(tx.amount), tx.currency, target)));
    out[`motion.${target}.credit`] = motion.credit;
    out[`motion.${target}.transfer`] = motion.transfer;
    out[`motion.${target}.investment`] = motion.investment;
  }
  return out;
}

function cycleCase(name: string, p: Record<string, string>): Figures {
  const out: Figures = {};
  if (name === "cycle.lastWorkingDayOfMonth") {
    for (const key of Object.keys(expected.cases[name]!.figures)) {
      const [ym, country] = key.split(".") as [string, string];
      out[key] = lastWorkingDayOfMonth(ym, country);
    }
    return out;
  }
  const start = Number(p.startDay), today = p.today!, country = p.country!;
  const current = currentCycle(today, start, country);
  const previous = previousCycle(current, start, country);
  out.current = `${current[0]}..${current[1]}`;
  out.previous = `${previous[0]}..${previous[1]}`;
  out.nextStart = nextCycleStart(current[0], start, country);
  out.samePointCutoff = samePointCutoff(previous, current[0], today);
  return out;
}

function minorUnitsCase(): Figures {
  const out: Figures = {};
  for (const key of Object.keys(expected.cases.minorUnits!.figures)) {
    const [kind, currency, ...rest] = key.split(".");
    const arg = rest.join(".");
    if (kind === "digits") out[key] = String(digits(currency!));
    else if (kind === "fromPlain") out[key] = String(fromPlain(arg, currency!) ?? "null");
    else if (kind === "toPlain") out[key] = toPlain(BigInt(arg), currency!);
  }
  return out;
}

function formatCase(): Figures {
  const out: Figures = {};
  const others = ["CHF", "XYZ", "IQD", "LYD", "TND", "HKD", "NZD", "TWD", "ILS", "VND", "PHP", "XAF", "XOF", "XCD", "XPF"];
  for (const c of [...supportedCurrencies(), ...others]) {
    for (const a of ["0", "5", "10000", "1234567.891", "398.6", "0.004", "0.005", "0.015", "-2500.5", "-0.004", "99999999.995", "12.3456"]) {
      // The JVM can't group in lakhs as the phone does; core.test.ts checks those.
      if (["INR", "NPR", "PKR"].includes(c) && dec(a).abs().gte(100000)) continue;
      out[`${c}.${a}`] = formatCurrency(dec(a), c);
    }
  }
  out["byCurrency.mixed"] = formatByCurrency(new Map([["INR", dec("500")], ["USD", dec("-600")], ["EUR", dec("0")]]));
  out["byCurrency.zero"] = formatByCurrency(new Map([["USD", dec("0.00")]]), "-");
  out["byCurrency.empty"] = formatByCurrency(new Map());
  out["byCurrency.signed"] = formatByCurrency(new Map([["EUR", dec("-200")]]), "-");
  return out;
}

async function convertCase(): Promise<Figures> {
  const out: Figures = {};
  for (const key of Object.keys(expected.cases.convert!.figures)) {
    if (key.startsWith("estimate.")) continue;
    const [from, to, ...rest] = key.split(".");
    out[key] = (await convert(dec(rest.join(".")), from!, to!)) ?? "null";
  }
  const byCurrency = new Map([["INR", dec("1000.50")], ["USD", dec("45.99")], ["EUR", dec("50")], ["JPY", dec("1500")]]);
  for (const target of ["INR", "USD", "JPY"]) {
    const e = await convertedEstimate(byCurrency, target, convert);
    out[`estimate.${target}.total`] = e.total;
    put(out, `estimate.${target}.leftOut`, e.leftOut);
  }
  return out;
}

const everyRow = () => withSplits(between(db.transactions, "2000-01-01", "2099-12-31"), db.splits);

function countedCase(): Figures {
  const out: Figures = {};
  for (const tw of [...everyRow()].sort((x, y) => x.transaction.sourceId - y.transaction.sourceId)) {
    const id = tw.transaction.sourceId;
    out[`${id}.counted`] = countedAmount(tw.transaction);
    const cut = withSplitsForTotals(tw);
    out[`${id}.forTotals`] = cut ? dec(cut.transaction.amount) : "null";
    for (const s of cut?.splits ?? []) out[`${id}.split.${s.sourceId}`] = dec(s.amount);
  }
  return out;
}

const synthetic = (over: Partial<TransactionRow>): TransactionRow => ({
  sourceId: 900, amount: "0", currency: "INR", merchantName: "M", category: "Others", transactionType: "EXPENSE",
  dateTime: "2026-11-01T10:00:00", bankName: null, accountNumber: null, isRecurring: false, isDeleted: false,
  excludedFromAnalytics: false, fromAccount: null, toAccount: null, fromBankName: null, toBankName: null, loanId: null,
  loanContribution: null, lentSharesTotal: null, budgetCategory: null, budgetImpactType: null, profileId: null, transferPairId: null, ...over,
});

function countedSplitsCase(): Figures {
  const out: Figures = {};
  const split = (id: number, txId: number, amount: string, i: number) => ({ sourceId: id, transactionId: txId, category: `C${i}`, amount });
  const inr: WithSplits = {
    transaction: synthetic({ amount: "100.00", loanId: 1, loanContribution: "33.33" }),
    splits: ["33.33", "33.33", "33.34"].map((a, i) => split(900 + i, 900, a, i)),
  };
  for (const s of withSplitsForTotals(inr)!.splits) out[`inr.${s.sourceId}`] = dec(s.amount);
  const jod: WithSplits = {
    transaction: synthetic({ sourceId: 901, amount: "10.000", currency: "JOD", lentSharesTotal: "3.333" }),
    splits: ["1.111", "2.222", "6.667"].map((a, i) => split(910 + i, 901, a, i)),
  };
  for (const s of withSplitsForTotals(jod)!.splits) out[`jod.${s.sourceId}`] = dec(s.amount);
  const over = synthetic({ sourceId: 902, amount: "50", loanId: 1, loanContribution: "80" });
  out["overLent.counted"] = countedAmount(over);
  out["overLent.forTotals"] = forTotals(over) ? dec(forTotals(over)!.amount) : "null";
  return out;
}

function transfersCase(): Figures {
  const rows = between(db.transactions, "2000-01-01", "2099-12-31");
  const out: Figures = { countedOnce: all(countingTransferPairsOnce(rows, (t) => t)) };
  for (const t of rows.filter((r) => r.transactionType === "TRANSFER").sort((x, y) => x.sourceId - y.sourceId)) out[`ledgerType.${t.sourceId}`] = ledgerType(t);
  return out;
}

function loansCase(): Figures {
  const out: Figures = {};
  for (const loan of [...db.loans].sort((x, y) => x.sourceId - y.sourceId)) out[`settlementLoss.${loan.sourceId}`] = settlementLoss(loan, db.transactions);
  const lb = lentBorrowed(db.loans.filter((l) => l.status === "ACTIVE"));
  put(out, "lent", lb.lent);
  put(out, "borrowed", lb.borrowed);
  return out;
}

function netWorthCase(p: Record<string, string>): Figures {
  const s = netWorth({ balances: db.balances, ignored, profileId: profileOf(p.profileId), countLentBorrowed: p.countLentBorrowed === "true", loans: db.loans });
  const out: Figures = {
    accounts: s.accounts.map((a) => `${a.bankName}_${a.accountLast4}`).join(","),
    notCounted: s.notCounted.map((a) => `${a.bankName}_${a.accountLast4}`).join(","),
    currencies: s.totals.map((t) => t.currency).join(","),
  };
  for (const t of s.totals) {
    out[`${t.currency}.assets`] = t.assets;
    out[`${t.currency}.cards`] = t.cards;
    out[`${t.currency}.loans`] = t.loans;
    out[`${t.currency}.receivables`] = t.receivables;
    out[`${t.currency}.payables`] = t.payables;
    out[`${t.currency}.net`] = t.net;
  }
  return out;
}

function trendCase(name: string, p: Record<string, string>): Figures {
  if (name.startsWith("networthTrend.points.")) {
    return { dates: trendPoints(p.range as NetWorthRange, p.today!, p.earliest!).join(",") };
  }
  const series = netWorthHistory({ balances: db.balances, ignored, profileId: profileOf(p.profileId), countLentBorrowed: false, loans: db.loans, transactions: db.transactions }, p.range as NetWorthRange, p.today!);
  const out: Figures = { currencies: series.map((s) => s.currency).join(",") };
  for (const s of series) {
    out[`${s.currency}.dates`] = s.points.map((pt) => pt.date).join(",");
    for (const pt of s.points) {
      out[`${s.currency}.${pt.date}.assets`] = pt.assets;
      out[`${s.currency}.${pt.date}.cards`] = pt.cards;
      out[`${s.currency}.${pt.date}.loans`] = pt.loans;
      out[`${s.currency}.${pt.date}.net`] = pt.net;
    }
  }
  return out;
}

function categoriesCase(): Figures {
  const out: Figures = {};
  for (const [child, parent] of parentNameOf(db.categories)) out[`parentOf.${child}`] = parent;
  out["expand.Food"] = [...expandWithChildren(db.categories, ["Food"])].sort().join(",");
  out["expand.Groceries"] = [...expandWithChildren(db.categories, ["Groceries"])].sort().join(",");
  out["defaultType.cardOn"] = defaultTypeFilter(true);
  out["defaultType.cardOff"] = defaultTypeFilter(false);
  out["netOf.over"] = netOf(dec("10.00"), dec("12.5"));
  out["netOf.null"] = netOf(dec("10.00"), null);
  return out;
}

// People and split groups, from the backup's own rows (the importer keeps no names or groups).
function peopleCase(): Figures {
  const raw = (JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as { database: Record<string, Record<string, unknown>[]> }).database;
  const loans: LoanData[] = raw.loans!.map((l) => ({
    id: l.id as number, personName: l.personName as string, personId: (l.personId as number | undefined) ?? null,
    direction: l.direction as LoanData["direction"], originalAmount: l.originalAmount as string, remainingAmount: l.remainingAmount as string,
    currency: (l.currency as string) ?? "INR", status: l.status === "SETTLED" ? "SETTLED" : "ACTIVE", note: null, createdAt: null, updatedAt: null, settledAt: null,
  }));
  const people = raw.people!.map((x) => ({ id: x.id as number, name: x.name as string, isArchived: x.isArchived === true }));
  const out: Figures = {};
  for (const person of people) {
    const sum = summarize(loans.filter((l) => l.personId === person.id));
    put(out, `person.${person.id}.lent`, sum.owesYou);
    put(out, `person.${person.id}.borrowed`, sum.youOwe);
    put(out, `person.${person.id}.net`, sum.net);
    out[`person.${person.id}.open`] = String(sum.open);
  }
  const members = raw.people_group_members!.map((m) => ({ groupId: m.groupId as number, personId: m.personId as number }));
  const groups = groupsList({ people, loans, groups: raw.people_groups!.map((g) => ({ id: g.id as number, name: g.name as string })), members });
  put(out, "group.1.net", groups.find((g) => g.id === 1)!.net);
  return out;
}

async function analyticsCase(p: Record<string, string>): Promise<Figures> {
  const unified = p.unified === "true";
  const [start, end] = currentCycle(p.today!, Number(p.cycleStartDay));
  const loaded = withSplits(between(db.transactions, start, end, unified ? undefined : p.currency), db.splits);
  const scoped = analyticsScope(loaded, profileOf(p.profileId), latest, ignored);
  const filter = p.filter as TypeFilter;
  const rows = analyticsRowsFor(scoped, filter);
  const out: Figures = {
    window: `${start}..${end}`,
    scoped: all(scoped.map((s) => s.transaction)),
    rows: rows.map((r) => r.transaction.sourceId).join(","),
  };
  for (const tw of rows) {
    out[`row.${tw.transaction.sourceId}.amount`] = dec(tw.transaction.amount);
    for (const [cat, amount] of amountByCategory(tw)) out[`row.${tw.transaction.sourceId}.category.${cat}`] = amount;
  }
  const parentOf = parentNameOf(db.categories);
  for (const categoryFilter of [null, "Food"]) {
    const set = categoryFilter == null ? null : expandWithChildren(db.categories, [categoryFilter]);
    const parents = new Map(parentOf);
    if (categoryFilter) parents.delete(categoryFilter);
    const refunds = await refundNetting(scoped, filter, set, parents, (tx) => (unified ? convert(dec(tx.amount), tx.currency, "INR") : dec(tx.amount)));
    const q = `refunds.${categoryFilter ?? "any"}`;
    out[`${q}.total`] = refunds.total;
    put(out, `${q}.category`, refunds.byCategory);
    put(out, `${q}.account`, refunds.byAccount);
    put(out, `${q}.merchant`, refunds.byMerchant);
    put(out, `${q}.day`, refunds.byDay);
  }
  return out;
}

/** The case kinds this test knows, by name. A case in expected.json that none matches fails. */
const KINDS: [RegExp, (name: string, p: Record<string, string>) => Figures | Promise<Figures>][] = [
  [/^cycle\./, cycleCase],
  [/^minorUnits$/, minorUnitsCase],
  [/^format$/, formatCase],
  [/^convert$/, convertCase],
  [/^counted$/, countedCase],
  [/^countedSplits$/, countedSplitsCase],
  [/^transfers$/, transfersCase],
  [/^home\./, homeCase],
  [/^loans$/, loansCase],
  [/^networth\./, (_, p) => netWorthCase(p)],
  [/^networthTrend\./, trendCase],
  [/^categories$/, categoriesCase],
  [/^analytics\./, (_, p) => analyticsCase(p)],
  [/^people$/, () => peopleCase()],
];

// ── Comparison ───────────────────────────────────────────────────────────────

const DECIMAL = /^-?\d+(\.\d+)?$/;
const scaleOf = (s: string) => (s.includes(".") ? s.length - s.indexOf(".") - 1 : 0);

/** A figure as the app wrote it: a Decimal at the expected string's scale, else text. */
function asApp(actual: Dec | string, want: string): string {
  if (typeof actual === "string") return actual;
  if (!DECIMAL.test(want)) return actual.toFixed();
  try {
    return plainAtScale(actual, scaleOf(want));
  } catch {
    return actual.toFixed(); // more digits than the app's: shown as is, so it fails
  }
}

describe("golden figures from the Kharcha Paani app", () => {
  it("knows every top-level key and case in expected.json", () => {
    expect(Object.keys(expected).sort()).toEqual(["_note", "bankCurrencies", "cases", "today"]);
    const unknown = Object.keys(expected.cases).filter((name) => !KINDS.some(([re]) => re.test(name)));
    expect(unknown).toEqual([]);
    expect(Object.keys(expected.cases).length).toBeGreaterThan(50);
  });

  it("has the app's bank currencies", () => {
    expect(BANK_CURRENCIES).toEqual(expected.bankCurrencies);
  });

  for (const [name, c] of Object.entries(expected.cases)) {
    it(name, async () => {
      const kind = KINDS.find(([re]) => re.test(name));
      expect(kind, `no handler for ${name}`).toBeDefined();
      const figures = await kind![1](name, c.params);
      // Every figure, and no other: a key on one side only fails too.
      const got = Object.fromEntries(Object.entries(figures).map(([k, v]) => [k, asApp(v, c.figures[k] ?? "")]));
      expect(got).toEqual(c.figures);
    });
  }
});
