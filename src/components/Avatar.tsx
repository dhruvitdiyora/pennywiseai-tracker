import type { CSSProperties } from "react";
import type { Avatar as AvatarData, Tone } from "@/core/icons";

/** Relative luminance of "#RRGGBB". */
function luminance(hex: string): number {
  const c = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255).map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4));
  return 0.2126 * c[0]! + 0.7152 * c[1]! + 0.0722 * c[2]!;
}
/** IdentityAvatar's ink: white where it clears 3:1 on the fill, else black. */
const ink = (fill: string) => ((1.05) / (luminance(fill) + 0.05) >= 3 ? "#FFFFFF" : "#000000");

const toneVars = (t: Tone, withInk = false) => ({
  "--tl": t.light, "--td": t.dark,
  ...(withInk ? { "--il": ink(t.light), "--id": ink(t.dark) } : {}),
}) as CSSProperties;

/**
 * The app's avatar (BrandIcon / CategoryTile / IdentityAvatar): a brand's logo on its
 * colour, a category's illustration on a 20% wash of its colour, or initials on a solid
 * identity hue. [label] names it for screen readers; leave it empty beside text that does.
 */
export function Avatar({ avatar, size = 40, label = "" }: { avatar: AvatarData; size?: number; label?: string }) {
  const box = { width: size, height: size };
  const a11y = label ? { role: "img", "aria-label": label } : { "aria-hidden": true };
  switch (avatar.kind) {
    case "brand":
      return (
        <span {...a11y} className="grid shrink-0 place-items-center overflow-hidden rounded-[36%]" style={{ ...box, background: avatar.color ?? "var(--high)", padding: size * 0.2 }}>
          {/* eslint-disable-next-line @next/next/no-img-element -- local static logos, sized by the box */}
          <img src={`/icons/brand/${avatar.file}.png`} alt="" className="size-full object-contain" loading="lazy" decoding="async" />
        </span>
      );
    case "icon":
      return (
        <span {...a11y} className="tone grid shrink-0 place-items-center rounded-full bg-[color-mix(in_srgb,var(--t)_20%,transparent)]" style={{ ...box, ...toneVars(avatar.tone) }}>
          {/* eslint-disable-next-line @next/next/no-img-element -- local static illustrations */}
          <img src={`/icons/cat/${avatar.file}.webp`} alt="" width={Math.round(size * 0.62)} height={Math.round(size * 0.62)} loading="lazy" decoding="async" />
        </span>
      );
    case "emoji":
      return (
        <span {...a11y} className="tone grid shrink-0 place-items-center rounded-full bg-[color-mix(in_srgb,var(--t)_20%,transparent)] leading-none" style={{ ...box, ...toneVars(avatar.tone), fontSize: size * 0.5 }}>
          {avatar.emoji}
        </span>
      );
    case "initials":
      return (
        <span {...a11y} className="tone grid shrink-0 place-items-center rounded-[36%] bg-(--t) font-bold text-(--i)" style={{ ...box, ...toneVars(avatar.tone, true), fontSize: size * 0.36 }}>
          {avatar.text}
        </span>
      );
  }
}
