// Calls the app "Kharcha Paani" wherever people read its name. Run it after merging upstream,
// which still says PennyWise:
//
//   node scripts/rename-app.mjs          rewrites the files
//   node scripts/rename-app.mjs --check  lists what's left and fails if there is any
//
// Upstream's links (Discord, user guide, issue tracker, Play Store rating, SMS reports to its
// website) were removed here on purpose: don't take them back in a merge.
//
// It leaves alone what isn't the app's name: code identifiers and packages, the backup
// format marker, the sync handshake, and every mention of the original PennyWise project, its
// services and its author (TRADEMARKS.md).
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";

const NAME = "Kharcha Paani";
// The bare word: not part of an identifier, key, path or address.
const WORD = /(?<![\w.\-/$])Penny ?[Ww]ise(?![\w/]|\.[A-Za-z]|-[A-Za-z\\])/g;

// Texts about the original project or its servers, by string name (in every language).
const ORIGINAL_STRINGS = new Set([
  "about_credits_pennywise",
  "support_payee_name", "support_dialog_body", "support_nudge_body", // the F-Droid build's tip jar
]);
// Formats other programs read, and mentions of the original project.
const ORIGINAL_TEXT = [
  /PennyWise Backup/, /PennyWise Sync/, /server"?\\?"?: ?\\?"PennyWise/, /WebhookAppInfo\(/,
  /PennyWise support"/, /"app": \.object/, /\\"name\\":\\"PennyWise/,
  /original PennyWise/i, /PennyWise['’]s (relay|server|GitHub)/, /PennyWise cloud,/, /PennyWise project/,
  /fork of PennyWise/, /PennyWise relay/, /PennyWise web parser/i, /like PennyWise\./, /based on PennyWise/i, /built on PennyWise/i, /fork of .*PennyWise/i, /bundleIdentifier/,
  /PennyWise iOS bank parser report/, // goes to the original project
];

const files = execFileSync("git", ["ls-files", "-z", "--cached", "--others", "--exclude-standard"], { encoding: "utf8", maxBuffer: 1 << 26 })
  .split("\0").filter(Boolean);

const kindOf = (f) => {
  if (f === "scripts/rename-app.mjs" || f === "TRADEMARKS.md" || /changelogs\/|^crowdin\/|\/fixtures\/|WebGoldenExportTest|\/build\//.test(f)) return null;
  if (/^(app|core|feature)\/.*\/res\/values[^/]*\/.*\.xml$/.test(f)) return "res";
  if (/^(app|core|feature|shared)\/.*\.kt$/.test(f) || /^scripts\/chat-eval\/.*\.kt$/.test(f)) return "code";
  if (/^iosApp\/.*\.swift$/.test(f)) return "code";
  if (/^iosApp\/.*\.(xcstrings|plist|strings)$/.test(f)) return "text";
  if (/^pennywise-web-app\/(src|public)\/.*\.(tsx?|html|js)$/.test(f)) return "web";
  if (/^fastlane\/metadata\/android\/[^/]+\/[^/]+\.txt$/.test(f) || /^iosApp\/fastlane\/metadata\/.*\.txt$/.test(f)) return "text";
  if (/^(README|AGENTS|GLOSSARY|SECURITY|CONTRIBUTING|PRIVACY)\.md$/.test(f) || /^pennywise-web-app\/(README\.md|docs\/)/.test(f)) return "text";
  if (/^docs\/(automation|cloud-backup|webhooks|ai-access|design|architecture|state-management|backup-format|planned-features|card-rewards-design|database-migrations)\.md$/.test(f)) return "text";
  if (/^\.github\/ISSUE_TEMPLATE\/(bug_report|feature_request)\.yml$/.test(f)) return "text";
  return null;
};

const comment = /^\s*(\/\/|\/\*|\*|<!--)/;
const insideString = (line, at) => (line.slice(0, at).replace(/\\\\|\\"/g, "").match(/"/g)?.length ?? 0) % 2 === 1;

let left = 0, changed = 0;
for (const file of files) {
  const kind = kindOf(file);
  if (!kind || !existsSync(file)) continue;
  const before = readFileSync(file, "utf8");
  if (!/Penny ?[Ww]ise/.test(before)) continue;
  let key = "", raw = false;
  const after = before.split("\n").map((line, i) => {
    if (kind === "res") key = /<(?:string|plurals|string-array)[^>]*name="([^"]+)"/.exec(line)?.[1] ?? key;
    const wasRaw = raw;
    if (kind === "code" && ((line.match(/"""/g)?.length ?? 0) % 2)) raw = !raw;
    if (kind !== "text" && comment.test(line) && !wasRaw) return line;
    if (kind === "res" && ORIGINAL_STRINGS.has(key)) return line;
    if (ORIGINAL_TEXT.some((r) => r.test(line))) return line;
    return line.replace(WORD, (hit, at) => {
      if (kind === "code" && !wasRaw && !insideString(line, at)) return hit;
      left++;
      if (process.argv.includes("--check")) console.log(`${file}:${i + 1}: ${line.trim().slice(0, 140)}`);
      return NAME;
    });
  }).join("\n");
  if (after !== before && !process.argv.includes("--check")) { writeFileSync(file, after); changed++; }
}
if (process.argv.includes("--check")) {
  console.log(left ? `${left} places still say PennyWise` : "ok");
  process.exit(left ? 1 : 0);
}
console.log(`${left} places in ${changed} files`);
