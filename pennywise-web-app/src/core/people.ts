/**
 * People, their loans and split groups: who owes whom, per currency.
 *
 * Ports, from the app (`app/src/main/java/com/pennywiseai/tracker/`):
 * - `data/repository/LoanRepository.kt`: `summarizePersonLoans` (open loans' remainders, lent and
 *   borrowed per currency, and their net, zeros dropped).
 * - `presentation/loans/LoanPeople.kt`: `groupLoansByPerson`'s order (people with open loans
 *   first, most recently touched first; open loans before settled ones).
 * - `presentation/split/PeopleGroupsViewModel.kt`: a group's members' balances and its bills
 *   (shares lent per bill, and bills somebody else paid).
 * - `presentation/split/HomeSplitGroups.kt`: `groupNet`.
 *
 * Every figure is per currency: amounts in different currencies are never added.
 */
import { type Dec, ZERO, atLeastZero, dec } from "./decimal";
import { addTo } from "./money";

/** A `loans` row as the phone's backup writes it (only what these pages read). */
export interface LoanData {
  id: number;
  personName: string;
  personId: number | null;
  direction: "LENT" | "BORROWED";
  originalAmount: string;
  remainingAmount: string;
  currency: string;
  status: "ACTIVE" | "SETTLED";
  note: string | null;
  createdAt: string | null;
  updatedAt: string | null;
  settledAt: string | null;
}
export interface PersonData { id: number; name: string; isArchived: boolean }
export interface ShareData { id: number; transactionId: number; loanId: number; amount: string }
export interface BorrowedData { transactionId: number; loanId: number; amount: string; billTotal: string }
export interface GroupData { id: number; name: string }
export interface MemberData { groupId: number; personId: number }
export interface GroupBillData { transactionId: number; groupId: number }
/** The bill a share or a borrowed bill belongs to (a live transaction). */
export interface BillTx { sourceId: number; merchantName: string; amount: string; currency: string; dateTime: string }

export interface PeopleData {
  people: PersonData[];
  loans: LoanData[];
  shares: ShareData[];
  borrowed: BorrowedData[];
  groups: GroupData[];
  members: MemberData[];
  groupBills: GroupBillData[];
  /** Live transactions by phone id (the pages' snapshot). */
  transactions: Map<number, BillTx>;
}

/** Per currency, upper case, zeros dropped, in code order. */
export type ByCurrency = Map<string, Dec>;

const upper = (c: string) => c.trim().toUpperCase();
const nonZero = (m: Map<string, Dec>): ByCurrency =>
  new Map([...m].filter(([, v]) => !v.isZero()).sort(([a], [b]) => (a < b ? -1 : a > b ? 1 : 0)));

/** A person's key in the site's address: their phone id, or their name when the loans have no person. */
export const personKey = (personId: number | null, name: string) => (personId != null ? String(personId) : `~${name}`);

/** summarizePersonLoans: open loans only, lent and borrowed per currency, and lent − borrowed. */
export function summarize(loans: readonly LoanData[]) {
  const lent = new Map<string, Dec>();
  const borrowed = new Map<string, Dec>();
  for (const l of loans) {
    if (l.status !== "ACTIVE") continue;
    addTo(l.direction === "LENT" ? lent : borrowed, upper(l.currency), dec(l.remainingAmount));
  }
  const net = new Map<string, Dec>();
  for (const c of new Set([...lent.keys(), ...borrowed.keys()])) net.set(c, (lent.get(c) ?? ZERO).minus(borrowed.get(c) ?? ZERO));
  return { owesYou: nonZero(lent), youOwe: nonZero(borrowed), net: nonZero(net), open: loans.filter((l) => l.status === "ACTIVE").length };
}

/** groupNet: members' open balances per currency, what they owe you less what you owe them. */
export function groupNet(balances: readonly { owesYou: ByCurrency; youOwe: ByCurrency }[]): ByCurrency {
  const net = new Map<string, Dec>();
  for (const b of balances) {
    for (const [c, a] of b.owesYou) addTo(net, c, a);
    for (const [c, a] of b.youOwe) addTo(net, c, a.negated());
  }
  return nonZero(net);
}

/** The net split in two for display: what is owed to you, and what you owe, each per currency. */
export function sides(net: ByCurrency): { owesYou: ByCurrency; youOwe: ByCurrency } {
  return {
    owesYou: new Map([...net].filter(([, v]) => v.isPositive())),
    youOwe: new Map([...net].filter(([, v]) => v.isNegative()).map(([c, v]) => [c, v.negated()])),
  };
}

const touched = (l: LoanData) => l.settledAt ?? l.updatedAt ?? l.createdAt ?? "";
const byLoanOrder = (a: LoanData, b: LoanData) =>
  Number(a.status !== "ACTIVE") - Number(b.status !== "ACTIVE") || (touched(a) < touched(b) ? 1 : touched(a) > touched(b) ? -1 : b.id - a.id);

export interface PersonSummary {
  key: string;
  name: string;
  personId: number | null;
  loans: LoanData[];
  owesYou: ByCurrency;
  youOwe: ByCurrency;
  net: ByCurrency;
  open: number;
  hasSettled: boolean;
}

/**
 * Everyone you have loans with, grouped by person (their phone id, else their name), people
 * with open loans first and the most recently touched first, as the phone's Loans list.
 * Members of a group with no loans are listed after them, so a group's people can all be opened.
 */
export function peopleList(d: Pick<PeopleData, "people" | "loans" | "members">): PersonSummary[] {
  const names = new Map(d.people.map((p) => [p.id, p.name]));
  const groups = new Map<string, LoanData[]>();
  for (const l of d.loans) {
    const key = personKey(l.personId, l.personName);
    groups.set(key, [...(groups.get(key) ?? []), l]);
  }
  const out: PersonSummary[] = [...groups].map(([key, loans]) => {
    const sorted = [...loans].sort(byLoanOrder);
    const personId = sorted.find((l) => l.personId != null)?.personId ?? null;
    return {
      key, name: (personId != null ? names.get(personId) : null) ?? sorted[0]!.personName, personId, loans: sorted,
      ...summarize(sorted), hasSettled: sorted.some((l) => l.status === "SETTLED"),
    };
  });
  const latest = (p: PersonSummary) => p.loans.reduce((m, l) => (l.updatedAt ?? "") > m ? (l.updatedAt ?? "") : m, "");
  out.sort((a, b) => Number(a.open === 0) - Number(b.open === 0) || (latest(a) < latest(b) ? 1 : latest(a) > latest(b) ? -1 : a.name.localeCompare(b.name)));
  const listed = new Set(out.map((p) => p.personId).filter((x) => x != null));
  const inGroups = new Set(d.members.map((m) => m.personId));
  const others = d.people.filter((p) => !listed.has(p.id) && inGroups.has(p.id) && !p.isArchived)
    .sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: "base" }))
    .map((p): PersonSummary => ({ key: personKey(p.id, p.name), name: p.name, personId: p.id, loans: [], owesYou: new Map(), youOwe: new Map(), net: new Map(), open: 0, hasSettled: false }));
  return [...out, ...others];
}

export interface BillShare { bill: BillTx; amount: string; loan: LoanData; groupId: number | null }
export interface BorrowedBill { bill: BillTx; amount: string; billTotal: string; loan: LoanData; groupId: number | null }

export interface PersonDetail extends PersonSummary {
  /** Their shares of bills you paid (split bills): what they owe you for each, newest first. */
  shares: BillShare[];
  /** Bills they paid for you: your part, newest first. */
  paidForYou: BorrowedBill[];
  groups: GroupData[];
}

const newestBill = <T extends { bill: BillTx }>(a: T, b: T) => (a.bill.dateTime < b.bill.dateTime ? 1 : a.bill.dateTime > b.bill.dateTime ? -1 : b.bill.sourceId - a.bill.sourceId);

/** One person's page, or null when nobody has [key]. Shares and bills count only while their transaction is live. */
export function personDetail(d: PeopleData, key: string): PersonDetail | null {
  const person = peopleList(d).find((p) => p.key === key);
  if (!person) return null;
  const loanById = new Map(person.loans.map((l) => [l.id, l]));
  const groupOf = new Map(d.groupBills.map((b) => [b.transactionId, b.groupId]));
  const shares: BillShare[] = [];
  for (const s of d.shares) {
    const loan = loanById.get(s.loanId);
    const bill = d.transactions.get(s.transactionId);
    if (loan && bill) shares.push({ bill, amount: s.amount, loan, groupId: groupOf.get(s.transactionId) ?? null });
  }
  const paidForYou: BorrowedBill[] = [];
  for (const b of d.borrowed) {
    const loan = loanById.get(b.loanId);
    const bill = d.transactions.get(b.transactionId);
    if (loan && bill) paidForYou.push({ bill, amount: b.amount, billTotal: b.billTotal, loan, groupId: groupOf.get(b.transactionId) ?? null });
  }
  const groupIds = new Set(d.members.filter((m) => m.personId === person.personId).map((m) => m.groupId));
  return {
    ...person, shares: shares.sort(newestBill), paidForYou: paidForYou.sort(newestBill),
    groups: d.groups.filter((g) => groupIds.has(g.id)).sort(byName),
  };
}

const byName = (a: { name: string }, b: { name: string }) => a.name.localeCompare(b.name, undefined, { sensitivity: "base" });

export interface MemberBalance { personId: number; key: string; name: string; owesYou: ByCurrency; youOwe: ByCurrency }
/**
 * A group's bill: what was shared ([amount]: others' shares you lent, or your part someone else
 * paid), and what of it is still open ([left]; zero once every loan on it is settled).
 */
export interface GroupBill { bill: BillTx; amount: Dec; left: Dec; lent: boolean }
export interface GroupSummary { id: number; name: string; members: MemberBalance[]; net: ByCurrency }
export interface GroupDetail extends GroupSummary { bills: GroupBill[] }

/** Each group (by name, case ignored), its members (not archived) and what is open with them. */
export function groupsList(d: Pick<PeopleData, "people" | "loans" | "groups" | "members">): GroupSummary[] {
  const people = new Map(d.people.map((p) => [p.id, p]));
  const loansOf = new Map<number, LoanData[]>();
  for (const l of d.loans) if (l.personId != null) loansOf.set(l.personId, [...(loansOf.get(l.personId) ?? []), l]);
  return [...d.groups].sort(byName).map((g) => {
    const members = d.members.filter((m) => m.groupId === g.id).map((m) => people.get(m.personId))
      .filter((p): p is PersonData => p != null && !p.isArchived).sort(byName)
      .map((p): MemberBalance => {
        const s = summarize(loansOf.get(p.id) ?? []);
        return { personId: p.id, key: personKey(p.id, p.name), name: p.name, owesYou: s.owesYou, youOwe: s.youOwe };
      });
    return { id: g.id, name: g.name, members, net: groupNet(members) };
  });
}

/**
 * What is still open of one share or borrowed bill: nothing once its loan is settled (or gone);
 * otherwise the share, but never more than is left on its loan. Repayments are kept per loan, not
 * per bill, and one loan holds every share with that person in that currency, so a part repaid on
 * a loan that holds several bills can't be told per bill: each of them then counts in full, up to
 * the loan's remaining amount. A loan holding only this bill gives exactly what is left.
 */
export function openOfShare(amount: string, loan: LoanData | undefined): Dec {
  if (!loan || loan.status === "SETTLED") return ZERO;
  const share = dec(amount);
  const remaining = atLeastZero(dec(loan.remainingAmount));
  return share.comparedTo(remaining) > 0 ? remaining : share;
}

/**
 * One group's page: its members' balances and its bills (shares lent, summed per bill, as the
 * phone's group page sums them; bills others paid), each with what is still open of it.
 */
export function groupDetail(d: PeopleData, id: number): GroupDetail | null {
  const group = groupsList(d).find((g) => g.id === id);
  if (!group) return null;
  const loans = new Map(d.loans.map((l) => [l.id, l]));
  const billIds = new Set(d.groupBills.filter((b) => b.groupId === id).map((b) => b.transactionId));
  const lent = new Map<number, Dec>();
  const lentLeft = new Map<number, Dec>();
  for (const s of d.shares) {
    if (!billIds.has(s.transactionId) || !d.transactions.has(s.transactionId)) continue;
    addTo(lent, s.transactionId, dec(s.amount));
    addTo(lentLeft, s.transactionId, openOfShare(s.amount, loans.get(s.loanId)));
  }
  const bills: GroupBill[] = [
    // One bill has one currency, so its shares can be added.
    ...[...lent].map(([t, amount]) => ({ bill: d.transactions.get(t)!, amount, left: lentLeft.get(t) ?? ZERO, lent: true })),
    ...d.borrowed.filter((b) => billIds.has(b.transactionId) && d.transactions.has(b.transactionId))
      .map((b) => ({ bill: d.transactions.get(b.transactionId)!, amount: dec(b.amount), left: openOfShare(b.amount, loans.get(b.loanId)), lent: false })),
  ];
  return { ...group, bills: bills.sort(newestBill) };
}

/** What a transaction's split looks like from its page: the people sharing it, or who paid it, and its group. */
export function splitOf(d: PeopleData, transactionId: number) {
  const loans = new Map(d.loans.map((l) => [l.id, l]));
  const names = new Map(d.people.map((p) => [p.id, p.name]));
  const who = (l: LoanData) => ({ key: personKey(l.personId, l.personName), name: (l.personId != null ? names.get(l.personId) : null) ?? l.personName });
  const shares = d.shares.filter((s) => s.transactionId === transactionId).flatMap((s) => {
    const loan = loans.get(s.loanId);
    return loan ? [{ ...who(loan), amount: s.amount, settled: loan.status === "SETTLED" }] : [];
  });
  const b = d.borrowed.find((x) => x.transactionId === transactionId);
  const payerLoan = b ? loans.get(b.loanId) : undefined;
  const paidBy = b && payerLoan ? { ...who(payerLoan), amount: b.amount, billTotal: b.billTotal, settled: payerLoan.status === "SETTLED" } : null;
  const groupId = d.groupBills.find((x) => x.transactionId === transactionId)?.groupId;
  const group = groupId != null ? d.groups.find((g) => g.id === groupId) ?? null : null;
  return shares.length || paidBy || group ? { shares, paidBy, group } : null;
}
