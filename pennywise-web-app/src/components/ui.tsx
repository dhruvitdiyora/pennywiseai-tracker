import Link from "next/link";
import { Children, type ComponentProps } from "react";
import { Icon, type IconName } from "./icons";
import { PageBar } from "./PageBar";

/** The app's card: a solid tone on the page, large corners. */
export const Card = ({ className = "", ...p }: ComponentProps<"section">) => (
  <section className={`rounded-[28px] bg-card p-4 sm:p-5 ${className}`} {...p} />
);

const TONES = {
  primary: "bg-primary text-on-primary",
  plain: "bg-fill text-text",
  text: "text-text hover:bg-[color-mix(in_srgb,var(--text)_8%,transparent)]",
  danger: "bg-[color-mix(in_srgb,var(--error)_16%,transparent)] text-error",
};
export type ButtonTone = keyof typeof TONES;
/** A pill button's look, for links too. */
export const buttonClass = (tone: ButtonTone = "primary") =>
  `press inline-flex min-h-11 shrink-0 items-center justify-center gap-2 rounded-full px-5 text-sm font-semibold whitespace-nowrap disabled:opacity-60 ${TONES[tone]}`;

export const Button = ({ className = "", tone = "primary", ...p }: ComponentProps<"button"> & { tone?: ButtonTone }) => (
  <button className={`${buttonClass(tone)} ${className}`} {...p} />
);

/** A round tonal button in a page's bar; [label] is its accessible name. */
export const roundClass = "press grid size-11 shrink-0 place-items-center rounded-full bg-tone text-text";
export function RoundLink({ href, label, icon, ...p }: { href: string; label: string; icon: IconName } & Omit<ComponentProps<typeof Link>, "href">) {
  return <Link href={href} aria-label={label} title={label} className={roundClass} {...p}><Icon name={icon} /></Link>;
}

/** A filled field with its label inside, on top. */
export const Field = ({ label, hint, ...p }: ComponentProps<"input"> & { label: string; hint?: string }) => (
  <div>
    <label className="field"><span className="label">{label}</span><input {...p} /></label>
    {hint && <p className="mt-1.5 px-4 text-xs text-muted">{hint}</p>}
  </div>
);

/**
 * The top of a page, as the app draws it: a bar that stays, with the way back and the page's round
 * buttons, and the big title under it, which shrinks into the bar's middle as the page scrolls. A
 * page without a way back (a tab) has its title in the bar's own row, so no height is wasted.
 */
export function PageHeader({ title, sub, back, children }: {
  title: string; sub?: React.ReactNode; back?: { href: string; label: string }; children?: React.ReactNode;
}) {
  return (
    <>
      <PageBar title={title} start={back ? 44 : 14}>
        {back && <Link href={back.href} aria-label={`Back to ${back.label}`} title={back.label} className={roundClass}><Icon name="back" /></Link>}
        {children && <div className="ml-auto flex items-center gap-2">{children}</div>}
      </PageBar>
      <header className={`mb-5 px-3 ${back ? "pt-1" : "-mt-14"}`}>
        <h1 className={`flex items-center text-[28px] leading-9 font-bold tracking-[-.01em] break-words ${back ? "" : `min-h-14 ${Children.count(children) > 1 ? "pr-26" : children ? "pr-12" : ""}`}`}>{title}</h1>
        {sub && <p className="text-sm text-muted">{sub}</p>}
      </header>
    </>
  );
}

/** A section's heading above its rows or card, with a link or control on the right. */
export function SectionHead({ title, note, children }: { title: string; note?: React.ReactNode; children?: React.ReactNode }) {
  return (
    <div className="mb-2 px-4">
      <div className="flex min-h-11 items-center justify-between gap-3">
        <h2 className="min-w-0 text-base font-semibold">{title}</h2>
        {children}
      </div>
      {note && <p className="-mt-1.5 pb-1 text-sm text-muted">{note}</p>}
    </div>
  );
}

/** A quiet link at the end of a section's heading ("View all"). */
export const MoreLink = ({ href, children }: { href: string; children: React.ReactNode }) => (
  <Link href={href} className="tap -mr-3 inline-flex min-h-11 shrink-0 items-center gap-0.5 rounded-full pr-1.5 pl-3 text-sm font-semibold">{children}<Icon name="chevronRight" className="size-5" /></Link>
);

/** A card's heading row: a title and, on the right, a link or controls. */
export function CardHead({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="mb-2 flex min-h-9 items-center justify-between gap-3">
      <h2 className="text-base font-semibold">{title}</h2>
      {children}
    </div>
  );
}

/** A small rounded label on a row or card (Archived, Not tracked…). */
export const Pill = ({ children }: { children: React.ReactNode }) => (
  <span className="inline-block max-w-full truncate rounded-full bg-chip px-2 py-0.5 align-middle text-xs leading-4 font-medium text-muted">{children}</span>
);

/** A labelled figure, in a block of them (.totals). */
export function Tile({ label, icon, tone, children }: { label: string; icon?: IconName; tone?: string; children: React.ReactNode }) {
  return (
    <div className="grid min-w-0 place-items-center gap-0.5 px-2 py-3 text-center">
      <dt className="flex items-center gap-1.5 text-xs font-medium text-muted">{icon && <Icon name={icon} className={`size-[18px] ${tone ?? ""}`} />}{label}</dt>
      <dd className="max-w-full text-[clamp(13px,4vw,16px)] font-semibold tracking-[.02em] break-words">{children}</dd>
    </div>
  );
}

/** The app's tinted icon discs (IconTile): a pastel one in light, a wash of the same hue in dark. */
const HUES = {
  grey: ["#e1e1e1", "#4f5559"], blue: ["#cee3fe", "#1a56b8"], green: ["#bbefba", "#1b6e2a"], teal: ["#b2ebe2", "#00695c"], purple: ["#f3d9ff", "#7b2fa0"],
  orange: ["#ffdbc3", "#a3410a"], red: ["#ffdad6", "#b42318"], amber: ["#ffe0a3", "#8a5300"], indigo: ["#dde1ff", "#3442a8"], pink: ["#ffd9e6", "#a8174f"],
} as const;
export type Hue = keyof typeof HUES;
export function IconTile({ icon, hue = "grey", size = 48 }: { icon: IconName; hue?: Hue; size?: number }) {
  const [pastel, deep] = HUES[hue];
  return (
    <span aria-hidden="true" style={{ width: size, height: size, "--a": pastel, "--b": deep } as React.CSSProperties}
      className="grid shrink-0 place-items-center rounded-full bg-(--a) text-(--b) dark:bg-[color-mix(in_srgb,var(--a)_18%,transparent)] dark:text-[color-mix(in_srgb,var(--a),white_35%)]">
      <Icon name={icon} className="size-6" />
    </span>
  );
}

/** What a row in a settings-style list holds: its icon disc, a title, one line about it, and a chevron or a value. */
export function RowBody({ icon, hue, title, sub, end = <Icon name="chevronRight" className="size-5 text-muted" /> }: { icon: IconName; hue?: Hue; title: React.ReactNode; sub?: React.ReactNode; end?: React.ReactNode }) {
  return (
    <>
      <IconTile icon={icon} hue={hue} />
      <span className="min-w-0 flex-1">
        <span className="block font-medium break-words">{title}</span>
        {sub && <span className="block text-sm text-muted">{sub}</span>}
      </span>
      {end}
    </>
  );
}
export const rowClass = "tap flex w-full min-h-18 items-center gap-3 px-3 py-3 text-left";

// Until every page has the new header.
export const BackLink = ({ href, children }: { href: string; children: React.ReactNode }) => <Link href={href} className="mt-3 inline-flex min-h-11 items-center gap-1 text-sm font-medium"><Icon name="back" />{children}</Link>;
