import type { Avatar as AvatarData } from "@/core/icons";
import { toneVars } from "./tone";

/**
 * The app's avatar (BrandIcon / CategoryTile / IdentityAvatar): a brand's logo on a cookie in its
 * colour, a category's illustration on a 20% wash of its colour, or initials on a cookie (or, in
 * a stack, a [round] disc) in a solid identity hue. [label] names it for screen readers; leave it
 * empty beside text that does.
 */
export function Avatar({ avatar, size = 48, label = "", round = false }: { avatar: AvatarData; size?: number; label?: string; round?: boolean }) {
  const box = { width: size, height: size };
  const a11y = label ? { role: "img", "aria-label": label } : { "aria-hidden": true };
  switch (avatar.kind) {
    case "brand":
      return (
        <span {...a11y} className="cookie grid shrink-0 place-items-center" style={{ ...box, background: avatar.color ?? "var(--high)" }}>
          {/* eslint-disable-next-line @next/next/no-img-element -- local static logos, sized by the box */}
          <img src={`/icons/brand/${avatar.file}.png`} alt="" className="rounded-[18%] object-contain" style={{ width: size * 0.62, height: size * 0.62 }} loading="lazy" decoding="async" />
        </span>
      );
    case "icon":
      return (
        <span {...a11y} className="tone grid shrink-0 place-items-center rounded-full bg-[color-mix(in_srgb,var(--t)_20%,transparent)]" style={{ ...box, ...toneVars(avatar.tone) }}>
          {/* eslint-disable-next-line @next/next/no-img-element -- local static illustrations */}
          <img src={`/icons/cat/${avatar.file}.webp`} alt="" width={Math.round(size * 0.58)} height={Math.round(size * 0.58)} loading="lazy" decoding="async" />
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
        <span {...a11y} className={`tone grid shrink-0 place-items-center bg-(--t) font-bold text-(--i) ${round ? "rounded-full" : "cookie"}`} style={{ ...box, ...toneVars(avatar.tone), fontSize: size * 0.34 }}>
          {avatar.text}
        </span>
      );
  }
}
