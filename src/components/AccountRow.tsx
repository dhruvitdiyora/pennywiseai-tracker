import Link from "next/link";
import type { AccountItem } from "@/server/queries/accounts";
import { typeLabel } from "@/server/queries/accounts";
import { Money } from "./money";

const Badge = ({ children }: { children: React.ReactNode }) => (
  <span className="rounded-full bg-high px-2 py-0.5 text-xs text-muted">{children}</span>
);

/** One account: name, type and badges, its balance in its own currency; a card's limit too. */
export function AccountRow({ a }: { a: AccountItem }) {
  return (
    <li>
      <Link href={`/accounts/${encodeURIComponent(a.key)}`} className="flex min-h-14 items-center gap-3 rounded-2xl py-2 hover:bg-high">
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{a.label}</span>
          <span className="flex flex-wrap items-center gap-1 text-sm text-muted">
            <span>{typeLabel(a.type)}</span>
            {a.profile && <Badge>{a.profile}</Badge>}
            {a.hidden && <Badge>Hidden</Badge>}
            {a.notCounted && <Badge>Not counted</Badge>}
          </span>
        </span>
        <span className="shrink-0 text-right">
          <Money amount={a.balance} currency={a.currency} tone={a.isCard ? "CREDIT" : a.isLoan ? "LOAN" : undefined} className="font-medium" />
          {a.isCard && (
            <span className="block text-xs text-muted">
              outstanding{a.creditLimit && <> · limit <Money amount={a.creditLimit} currency={a.currency} /></>}
            </span>
          )}
          {a.isLoan && <span className="block text-xs text-muted">owed</span>}
        </span>
      </Link>
    </li>
  );
}
