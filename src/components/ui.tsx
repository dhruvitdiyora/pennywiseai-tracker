import type { ComponentProps } from "react";

export const Card = ({ className = "", ...p }: ComponentProps<"section">) => (
  <section className={`rounded-3xl bg-card p-5 sm:p-6 ${className}`} {...p} />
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
