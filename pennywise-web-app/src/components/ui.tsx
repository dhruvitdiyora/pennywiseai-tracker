import Link from "next/link";
import type { ComponentProps } from "react";
import { Icon } from "./icons";

/** Cashiro's card: frosted glass, 28px corners. */
export const Card = ({ className = "", ...p }: ComponentProps<"section">) => (
  <section className={`glass rounded-[28px] p-5 sm:p-6 ${className}`} {...p} />
);

export const Button = ({ className = "", tone = "primary", ...p }: ComponentProps<"button"> & { tone?: "primary" | "plain" | "danger" }) => {
  const tones = {
    primary: "bg-primary text-on-primary",
    plain: "bg-high text-text",
    danger: "bg-high text-error",
  };
  return <button className={`min-h-11 cursor-pointer rounded-full px-5 font-medium disabled:cursor-default disabled:opacity-60 ${tones[tone]} ${className}`} {...p} />;
};

export const Field = ({ label, hint, ...p }: ComponentProps<"input"> & { label: string; hint?: string }) => (
  <label className="block">
    <span className="text-sm text-muted">{label}</span>
    <input className="mt-1 block min-h-12 w-full rounded-2xl border border-line bg-[color-mix(in_srgb,var(--card)_70%,transparent)] px-4 text-text" {...p} />
    {hint && <span className="mt-1 block text-xs text-muted">{hint}</span>}
  </label>
);


/** A page's title, when its data was backed up, and its controls on the right. */
export function PageHeader({ title, sub, children }: { title: string; sub?: React.ReactNode; children?: React.ReactNode }) {
  return (
    <header className="mb-6 flex flex-wrap items-end justify-between gap-x-6 gap-y-3">
      <div className="min-w-0">
        <h1 className="min-h-11 pr-40 text-3xl font-bold tracking-tight sm:text-4xl lg:pr-0">{title}</h1>
        {sub && <p className="mt-1 text-sm text-muted">{sub}</p>}
      </div>
      {children && <div className="flex flex-wrap items-center gap-2">{children}</div>}
    </header>
  );
}

/** A card's heading row: a title and, on the right, a link or controls. */
export function CardHead({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="mb-3 flex min-h-9 items-center justify-between gap-3">
      <h2 className="text-lg font-semibold">{title}</h2>
      {children}
    </div>
  );
}

/** The way back to a list from one of its items. */
export function BackLink({ href, children }: { href: string; children: React.ReactNode }) {
  return (
    <Link href={href} className="mb-3 -ml-2 inline-flex min-h-10 items-center gap-1.5 rounded-full px-2 text-sm font-medium text-primary hover:bg-[color-mix(in_srgb,var(--primary)_12%,transparent)]">
      <span className="rotate-180"><Icon name="arrowRight" className="size-4" /></span>{children}
    </Link>
  );
}

/** A small rounded label on a card (Archived, Not tracked…). */
export const Pill = ({ children }: { children: React.ReactNode }) => (
  <span className="rounded-full bg-[color-mix(in_srgb,var(--text)_8%,transparent)] px-2.5 py-0.5 text-xs text-muted">{children}</span>
);

/** A labelled figure on a tinted tile. */
export function Tile({ label, children, className = "" }: { label: string; children: React.ReactNode; className?: string }) {
  return (
    <div className={`rounded-2xl bg-[color-mix(in_srgb,var(--text)_5%,transparent)] px-4 py-3 ${className}`}>
      <p className="text-xs text-muted">{label}</p>
      <div className="mt-0.5 font-semibold">{children}</div>
    </div>
  );
}
