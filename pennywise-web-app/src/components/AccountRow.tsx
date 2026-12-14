import Link from "next/link";
import { accountAvatar } from "@/core/icons";
import type { AccountItem } from "@/server/queries/accounts";
import { typeLabel } from "@/server/queries/accounts";
import { Avatar } from "./Avatar";
import { Money } from "./money";
import { rowLink } from "./People";
import { Pill } from "./ui";

/** One account: its bank's logo, name, type and badges, its balance in its own currency; a card's limit too. */
export function AccountRow({ a }: { a: AccountItem }) {
  return (
    <li>
      <Link href={`/accounts/${encodeURIComponent(a.key)}`} className={rowLink}>
        <Avatar avatar={accountAvatar(a.bankName)} />
        <span className="min-w-0 flex-1">
          <span className="block font-medium break-words">{a.label}</span>
          <span className="mt-0.5 flex flex-wrap gap-1">
            <Pill>{typeLabel(a.type)}</Pill>
            {a.profile && <Pill>{a.profile}</Pill>}
            {a.hidden && <Pill>Hidden</Pill>}
            {a.notCounted && <Pill>Not counted</Pill>}
          </span>
        </span>
        <span className="max-w-[48%] shrink-0 text-right">
          <Money amount={a.balance} currency={a.currency} tone={a.isCard ? "CREDIT" : a.isLoan ? "LOAN" : undefined} fit={14} className="font-semibold tracking-[.02em]" />
          {a.isCard && <span className="block text-xs text-muted">Outstanding</span>}
          {a.isCard && a.creditLimit && <span className="block text-xs text-muted">of <Money amount={a.creditLimit} currency={a.currency} /></span>}
          {a.isLoan && <span className="block text-xs text-muted">Owed</span>}
        </span>
      </Link>
    </li>
  );
}
