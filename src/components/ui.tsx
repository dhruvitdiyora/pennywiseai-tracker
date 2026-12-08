import type { ComponentProps } from "react";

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
    <input className="mt-1 block min-h-11 w-full rounded-2xl border border-line bg-high px-4 text-text" {...p} />
    {hint && <span className="mt-1 block text-xs text-muted">{hint}</span>}
  </label>
);

export const Title = (p: ComponentProps<"h1">) => <h1 className="mb-5 text-3xl font-bold tracking-tight" {...p} />;

/** A page's title, when its data was backed up, and its controls on the right. */
export function PageHeader({ title, sub, children }: { title: string; sub?: React.ReactNode; children?: React.ReactNode }) {
  return (
    <header className="mb-6 flex flex-wrap items-end justify-between gap-x-6 gap-y-3">
      <div className="min-w-0">
        <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">{title}</h1>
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
