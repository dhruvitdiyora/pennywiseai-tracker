/**
 * Which picture a transaction, account or category shows: the app's rules, ported from
 * `ui/icons/BrandIcons.kt`, `CategoryIcons.kt`, `CategoryMapping.kt` (IconProvider,
 * colorFor), `CategoryPalette.kt` and `components/BrandIcon.kt`, `IdentityAvatar.kt`.
 * The tables come from the app's Kotlin through scripts/icons.mjs (icon-data.ts).
 *
 * One difference: a transaction with no category gets "Others", where the app guesses
 * one from the merchant's name (SharedCategoryMapping). The backup always carries the
 * category, so only blank or "Uncategorized" rows are affected.
 */
import { BRANDS, BRAND_COLORS, BUILTIN_COLORS, BUILTIN_KEYS, ICON_EMOJI, KEYWORDS, NEUTRAL_KEYS, SEED_COLORS } from "./icon-data";

/** A colour in each theme; the same hex twice when the user picked it. */
export interface Tone { light: string; dark: string }

/** What an avatar draws. */
export type Avatar =
  | { kind: "brand"; file: string; color: string | null }
  | { kind: "icon"; file: string; tone: Tone }
  | { kind: "emoji"; emoji: string; tone: Tone }
  | { kind: "initials"; text: string; tone: Tone };

/** A category row as the app mirrors it (CategoryMapping.UserStyle). */
export interface CategoryRow { name: string; color: string; icon: string | null; isSystem: boolean; systemName: string | null }

const HUES: readonly Tone[] = [
  ["#C62828", "#E57373"], ["#AD1457", "#F06292"], ["#6A1B9A", "#BA68C8"], ["#4527A0", "#9575CD"],
  ["#283593", "#7986CB"], ["#1565C0", "#64B5F6"], ["#00838F", "#4DD0E1"], ["#00695C", "#4DB6AC"],
  ["#2E7D32", "#81C784"], ["#827717", "#D4E157"], ["#B26A00", "#FFCA28"], ["#D84315", "#FFB74D"],
  ["#6D4C41", "#BCAAA4"], ["#455A64", "#90A4AE"],
].map(([light, dark]) => ({ light: light!, dark: dark! }));

const brandMap = new Map(BRANDS);
const emojiOfKey = new Map(ICON_EMOJI);
const keyOfEmoji = new Map(ICON_EMOJI.map(([k, e]) => [normaliseEmoji(e), k]));
const builtinKeys = new Map(BUILTIN_KEYS);
const builtinColors = new Map(BUILTIN_COLORS);
const seedColors = new Map(SEED_COLORS);
const keywordWords = KEYWORDS.map(([key, kws]) => [key, kws.map((k) => k.split(" "))] as const);
const OTHERS_KEY = builtinKeys.get("Others");
const LEGACY_DEFAULT = "#4CAF50";

const isWordChar = (c: string | undefined) => c != null && /[\p{L}\p{N}]/u.test(c);
const mod = (a: number, n: number) => ((a % n) + n) % n;

/** FNV-1a over UTF-16 units, as CategoryPalette.stableHash (32-bit signed). */
export function stableHash(s: string): number {
  let h = 0x811c9dc5 | 0;
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return h;
}
const normalise = (name: string) => name.trim().toLowerCase();

/** [key] in [s] between word boundaries (letters and digits are word characters). */
function containsWord(s: string, key: string): boolean {
  for (let i = s.indexOf(key); i >= 0; i = s.indexOf(key, i + 1)) {
    if (!isWordChar(s[i - 1]) && !isWordChar(s[i + key.length])) return true;
  }
  return false;
}

/** BrandIcons.getIconResource: "cred" as a whole word, else the longest whole-word key. */
export function brandFile(name: string): string | null {
  const n = name.toLowerCase();
  if (containsWord(n, "cred")) return brandMap.get("cred") ?? null;
  let best: string | null = null;
  for (const key of brandMap.keys()) if (key !== "cred" && containsWord(n, key) && (best == null || key.length > best.length)) best = key;
  return best == null ? null : brandMap.get(best)!;
}

/** BrandIcons.getBrandColor. */
export function brandColor(name: string): string | null {
  const n = name.toLowerCase();
  return BRAND_COLORS.find(([needle]) => n.includes(needle))?.[1] ?? null;
}

/** accountBrandName: an account named without "Bank" also tries "<name> Bank". */
export function accountBrandName(bankName: string): string {
  if (bankName.trim() === "" || brandFile(bankName) != null || /bank/i.test(bankName)) return bankName;
  return brandFile(`${bankName} Bank`) != null ? `${bankName} Bank` : bankName;
}

function normaliseEmoji(e: string): string {
  let out = "";
  for (const ch of e) {
    const cp = ch.codePointAt(0)!;
    if (cp !== 0xfe0f && !(cp >= 0x1f3fb && cp <= 0x1f3ff)) out += ch;
  }
  return out;
}
/** CategoryIcons.keyOf: the illustration a stored icon value (an emoji) stands for. */
const iconKeyOf = (value: string | null | undefined) => (value && value.trim() ? keyOfEmoji.get(normaliseEmoji(value.trim())) ?? null : null);
/** CategoryIcons.emojiOf: a stored emoji no illustration draws. */
const emojiOf = (value: string | null | undefined) => (value && value.trim() && iconKeyOf(value) == null ? value : null);

/** CategoryIcons.words. */
function words(text: string): string[] {
  return text.toLowerCase().normalize("NFD").replace(/\p{M}+/gu, "").split(/[^\p{L}\p{N}]+/u).filter(Boolean);
}
function matchesWord(word: string, keyword: string): boolean {
  const exact = keyword.endsWith("!");
  const kw = exact ? keyword.slice(0, -1) : keyword;
  return word === kw || word === `${kw}s` || word === `${kw}es` || (!exact && kw.length >= 4 && word.startsWith(kw));
}
function matchesPhrase(ws: string[], phrase: readonly string[]): boolean {
  if (phrase.length === 1) return ws.some((w) => matchesWord(w, phrase[0]!));
  for (let s = 0; s + phrase.length <= ws.length; s++) if (phrase.every((p, i) => matchesWord(ws[s + i]!, p))) return true;
  return false;
}
/** CategoryIcons.autoKeyFor: built-in, then keywords, then a neutral icon from the name's hash. */
export function autoIconKey(name: string, builtinKey: string | null = null): string {
  const b = builtinKeys.get(builtinKey ?? name);
  if (b) return b;
  const ws = words(name);
  if (ws.length > 0) {
    const hit = keywordWords.find(([, kws]) => kws.some((kw) => matchesPhrase(ws, kw)));
    if (hit) return hit[0];
  }
  return NEUTRAL_KEYS[mod(stableHash(normalise(name)), NEUTRAL_KEYS.length)]!;
}

const parseHex = (hex: string | null | undefined) => {
  const h = (hex ?? "").trim().replace(/^#/, "");
  return /^[0-9a-f]{6}$/i.test(h) ? `#${h.toUpperCase()}` : /^[0-9a-f]{8}$/i.test(h) ? `#${h.slice(2).toUpperCase()}` : null;
};
const unchosen = (hex: string | null | undefined) => {
  const h = (hex ?? "").trim();
  return h === "" || h.toUpperCase() === LEGACY_DEFAULT || parseHex(h) == null;
};
const fixed = (hex: string): Tone => ({ light: hex, dark: hex });

interface Style { color: string; icon: string | null; builtinKey: string | null; customColor: boolean; isBuiltin: boolean }

/** The categories as the app mirrors them, and the automatic hues they get. */
export class CategoryStyles {
  private readonly styles = new Map<string, Style>();
  private readonly autoHues: Map<string, number>;

  constructor(rows: readonly CategoryRow[]) {
    for (const r of rows) {
      const key = r.systemName ?? (r.isSystem ? r.name : null);
      this.styles.set(r.name, {
        color: r.color, icon: r.icon,
        builtinKey: key != null && key !== r.name ? key : null,
        customColor: key == null || r.color.toUpperCase() !== (seedColors.get(key) ?? "").toUpperCase(),
        isBuiltin: key === r.name,
      });
    }
    // CategoryPalette.assign over the user's own categories on no colour.
    const auto = [...this.styles].filter(([, s]) => !s.isBuiltin && s.builtinKey == null && unchosen(s.color)).map(([n]) => n);
    this.autoHues = new Map();
    const used = new Array<boolean>(HUES.length).fill(false);
    let count = 0;
    for (const n of [...new Set(auto)].sort((a, b) => (normalise(a) < normalise(b) ? -1 : normalise(a) > normalise(b) ? 1 : 0))) {
      if (count === HUES.length) { used.fill(false); count = 0; }
      let i = mod(stableHash(normalise(n)), HUES.length);
      while (used[i]) i = (i + 1) % HUES.length;
      used[i] = true;
      count++;
      this.autoHues.set(n, i);
    }
  }

  /** CategoryMapping.colorFor(name) with no override. */
  tone(name: string): Tone {
    const s = this.styles.get(name);
    if (s && s.customColor && !unchosen(s.color)) return fixed(parseHex(s.color)!);
    const b = builtinColors.get(s?.builtinKey ?? name);
    if (b) return fixed(b);
    return HUES[this.autoHues.get(name) ?? mod(stableHash(normalise(name)), HUES.length)]!;
  }

  private pickedKey = (name: string) => iconKeyOf(this.styles.get(name)?.icon);
  private emoji = (name: string) => emojiOf(this.styles.get(name)?.icon);
  /** CategoryMapping.iconKeyFor. */
  iconKey(name: string): string {
    return this.pickedKey(name) ?? autoIconKey(name, this.styles.get(name)?.builtinKey ?? null);
  }

  /** A category's own avatar (CategoryAvatar): its emoji, else its illustration, on its tone. */
  category(name: string): Avatar {
    const e = this.emoji(name);
    const tone = this.tone(name);
    return e ? { kind: "emoji", emoji: e, tone } : { kind: "icon", file: this.iconKey(name), tone };
  }

  /** BrandIcon(merchant, category): the user's picked icon, a brand logo, the category's icon, or initials. */
  transaction(merchant: string, category: string | null): Avatar {
    const valid = category != null && category.trim() !== "" && category.toLowerCase() !== "uncategorized";
    const cat = valid ? category : "Others";
    if (valid && (this.emoji(cat) != null || this.pickedKey(cat) != null)) return this.category(cat);
    const logo = brandFile(merchant);
    if (logo) return { kind: "brand", file: logo, color: brandColor(merchant) };
    const own = this.category(cat);
    if (own.kind === "icon" && own.file === OTHERS_KEY && merchant.trim() !== "") return initials(merchant);
    return own;
  }

  /** An account: its bank's logo, else initials. */
  account(bankName: string): Avatar {
    return accountAvatar(bankName);
  }
}

/** An account's avatar: its bank's logo, else initials. */
export function accountAvatar(bankName: string): Avatar {
  const name = accountBrandName(bankName);
  const logo = brandFile(name);
  return logo ? { kind: "brand", file: logo, color: brandColor(name) } : initials(bankName);
}

/** IdentityAvatar: up to two initials on the name's identity hue. */
export function initials(name: string): Avatar {
  const ws = name.trim().split(/\s+/).map((w) => [...w].filter((c) => /[\p{L}\p{N}]/u.test(c)).join("")).filter(Boolean);
  const first = (w: string) => [...w][0]!;
  const text = ws.length === 0 ? "?" : ws.length === 1 ? [...ws[0]!].slice(0, 2).join("").toUpperCase() : (first(ws[0]!) + first(ws[ws.length - 1]!)).toUpperCase();
  const h = stableHash(normalise(name)) & 0x7fffffff;
  return { kind: "initials", text, tone: HUES[h % HUES.length]! };
}

/** The emoji an icon key draws, for its accessible name. */
export const iconEmoji = (key: string) => emojiOfKey.get(key) ?? null;
