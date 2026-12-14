// Draws Kharcha Paani's icon (a glass of cutting chai) in every size the phone app, the
// website and the iPhone app use. Needs the website's packages installed:
//
//   node scripts/app-icon.mjs
//
// The notification icon is a vector by hand: app/src/main/res/drawable/ic_notification.xml.
// The website's own mark is pennywise-web-app/src/components/AppMark.tsx.
import { readdirSync } from "node:fs";
import { createRequire } from "node:module";

const web = new URL("../pennywise-web-app/node_modules/.pnpm/", import.meta.url);
const dir = readdirSync(web).find((d) => /^sharp@/.test(d));
const sharp = createRequire(new URL(`${dir}/node_modules/sharp/package.json`, web))("sharp");
const root = new URL("../", import.meta.url);

// 512 x 512 art; the launcher shows this square and cuts it to its own shape.
const rupee = (cx, cy, h, color, w) => {
  const k = h / 118;
  return `<g transform="translate(${cx - 50 * k} ${cy - 65 * k}) scale(${k})" fill="none" stroke="${color}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round"><path d="M16 12H84M16 40H84M16 12H38C78 12 78 68 38 68H18L66 118"/></g>`;
};
const STEAM = "M200 130c-22-26 20-38 0-68M256 130c-22-26 20-38 0-68M312 130c-22-26 20-38 0-68";
const GLASS = "M142 158H370L342 424a30 30 0 0 1-30 27H200a30 30 0 0 1-30-27Z";
const colour = `<path d="${STEAM}" fill="none" stroke="#C98A4B" stroke-width="14" stroke-linecap="round"/>
  <path d="${GLASS}" fill="#fff" stroke="#E7BD86" stroke-width="7" stroke-linejoin="round"/>
  <path d="M155 206H357L335 412a18 18 0 0 1-18 16H195a18 18 0 0 1-18-16Z" fill="#C8691C"/>
  <path d="M155 206H357L354 234H158Z" fill="#E39A4B"/>${rupee(258, 326, 136, "#FFF1D6", 15)}`;
// One colour, the sign cut out: themed icons tint it.
const single = `<mask id="m"><rect width="512" height="512" fill="#fff"/>${rupee(258, 306, 170, "#000", 17)}</mask>
  <path d="M200 124c-22-26 20-38 0-68M256 124c-22-26 20-38 0-68M312 124c-22-26 20-38 0-68" fill="none" stroke="#fff" stroke-width="20" stroke-linecap="round"/>
  <path mask="url(#m)" d="M138 156H374L346 428a32 32 0 0 1-32 28H198a32 32 0 0 1-32-28Z" fill="#fff"/>`;

const at = (art, scale) => `<g transform="translate(256 256) scale(${scale}) translate(-256 -256)">${art}</g>`;
const ground = (r) => `<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#FFF1D6"/><stop offset="1" stop-color="#FFD9A0"/></linearGradient></defs><rect width="512" height="512" rx="${r}" fill="url(#g)"/>`;
const svg = (body, box = "0 0 512 512") => Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="${box}">${body}</svg>`);

const square = svg(ground(0) + at(colour, 0.9));
const rounded = svg(ground(112) + at(colour, 0.9));
const round = svg(ground(256) + at(colour, 0.84));
const maskable = svg(ground(0) + at(colour, 0.76));
// Adaptive layers are 108dp with 72dp showing, so the art sits in a canvas half as big again.
const layer = "-128 -128 768 768";
const foreground = svg(at(colour, 0.84), layer);
const monochrome = svg(at(single, 0.84), layer);

const write = async (art, size, path, flat = false) => {
  let image = sharp(art).resize(size, size);
  if (flat) image = image.flatten({ background: "#FFE4B8" });
  await (path.endsWith(".webp") ? image.webp({ lossless: true }) : image.png()).toFile(new URL(path, root).pathname.replace(/^\/(\w:)/, "$1"));
};

const res = "app/src/main/res/";
for (const [density, k] of [["mdpi", 1], ["hdpi", 1.5], ["xhdpi", 2], ["xxhdpi", 3], ["xxxhdpi", 4]]) {
  await write(foreground, 108 * k, `${res}mipmap-${density}/ic_launcher_foreground.webp`);
  await write(monochrome, 108 * k, `${res}mipmap-${density}/ic_launcher_monochrome.webp`);
  await write(rounded, 48 * k, `${res}mipmap-${density}/ic_launcher.webp`);
  await write(round, 48 * k, `${res}mipmap-${density}/ic_launcher_round.webp`);
}
await write(square, 192, `${res}drawable-nodpi/share_card_logo.webp`, true);
await write(square, 512, "app/src/main/ic_launcher-playstore.png");
await write(square, 512, "fastlane/metadata/android/en-US/images/icon.png");

const pwa = "pennywise-web-app/public/pwa/";
await write(rounded, 192, `${pwa}icon-192.png`);
await write(rounded, 512, `${pwa}icon-512.png`);
await write(svg(ground(112) + at(colour, 1.1)), 32, `${pwa}favicon-32.png`);
await write(maskable, 192, `${pwa}maskable-192.png`);
await write(maskable, 512, `${pwa}maskable-512.png`);
await write(square, 180, `${pwa}apple-touch-icon.png`, true);

const ios = "iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/";
for (const file of readdirSync(new URL(ios, root))) {
  const size = /^icon_(\d+)x\1\.png$/.exec(file)?.[1];
  if (size) await write(square, Number(size), ios + file, true);
}
console.log("ok");
