import Link from "next/link";
import { accountAvatar } from "@/core/icons";
import type { AccountItem } from "@/server/queries/accounts";
import { typeLabel } from "@/server/queries/accounts";
import { Avatar } from "./Avatar";
import { Money } from "./money";

const Badge = ({ children }: { children: React.ReactNode }) => (
  <span className="rounded-full bg-[color-mix(in_srgb,var(--text)_8%,transparent)] px-2 py-0.5 text-xs text-muted">{children}</span>
);

/** One account: its bank's logo, name, type and badges, its balance in its own currency; a card's limit too. */
export function AccountRow({ a }: { a: AccountItem }) {
  return (
    <li>
      <Link href={`/accounts/${encodeURIComponent(a.key)}`} className="-mx-2 flex min-h-16 items-center gap-3 rounded-2xl px-2 py-2 transition-colors hover:bg-[color-mix(in_srgb,var(--text)_6%,transparent)]">
        <Avatar avatar={accountAvatar(a.bankName)} />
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
          <Money amount={a.balance} currency={a.currency} tone={a.isCard ? "CREDIT" : a.isLoan ? "LOAN" : undefined} className="font-semibold" />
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
