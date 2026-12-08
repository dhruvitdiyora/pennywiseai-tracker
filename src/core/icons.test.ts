import { describe, expect, it } from "vitest";
import { CategoryStyles, accountBrandName, autoIconKey, brandColor, brandFile, initials, stableHash } from "./icons";

const row = (name: string, color: string, extra: Partial<{ icon: string | null; isSystem: boolean; systemName: string | null }> = {}) =>
  ({ name, color, icon: null, isSystem: false, systemName: null, ...extra });

describe("brand logos (BrandIcons)", () => {
  it("matches whole words and prefers the longest key", () => {
    expect(brandFile("Axis Bank")).toBe("axis_bank");
    expect(brandFile("South Indian Bank")).toBe("south_indian_bank");
    expect(brandFile("Amazon Pay")).toBe("amazon_pay");
    // "lic" inside "slice" doesn't count; Slice has its own logo.
    expect(brandFile("Slice Credit")).toBe("slice");
    expect(brandFile("Corner shop")).toBeNull();
  });
  it("matches CRED only as a word", () => {
    expect(brandFile("CRED Club")).toBe("cred");
    expect(brandFile("Incredible Store")).toBeNull();
    expect(brandFile("Salary credited")).toBeNull();
  });
  it("gives brand colours by name, first match wins", () => {
    expect(brandColor("HDFC Bank")).toBe("#004C8F");
    expect(brandColor("Corner shop")).toBeNull();
  });
  it("tries '<name> Bank' for an account", () => {
    expect(accountBrandName("Axis")).toBe("Axis Bank");
    expect(accountBrandName("Wallet")).toBe("Wallet");
  });
});

describe("category icons (CategoryIcons)", () => {
  it("uses the built-in's icon, then keywords, then a neutral one", () => {
    expect(autoIconKey("Groceries")).toBe("groceries_basket");
    expect(autoIconKey("Snacks")).toBe("snack_french_fries");
    expect(autoIconKey("Bike Maintenance")).toBe("travel_transport_motorcycle");
    expect(autoIconKey("Workout")).toBe("sports_man_lifting_weights");
    expect(autoIconKey("Zzq")).toMatch(/^stationary_/);
  });
  it("keeps the app's hash", () => {
    // FNV-1a of "" is the offset basis as a signed 32-bit int.
    expect(stableHash("")).toBe(0x811c9dc5 | 0);
  });
});

describe("avatars (BrandIcon)", () => {
  const styles = new CategoryStyles([
    row("Others", "#757575", { isSystem: true }),
    row("Snack", "#4CAF50"),
    row("Trips", "#123456", { icon: "🧳" }),
    row("Pets", "#123456", { icon: "🦄" }),
    row("Food & Dining", "#FC8019", { isSystem: true }),
  ]);
  it("shows a brand's logo before the category's icon", () => {
    expect(styles.transaction("Zomato order", "Snack")).toEqual({ kind: "brand", file: "zomato", color: "#E23744" });
  });
  it("shows initials when the icon would only be the generic one", () => {
    expect(styles.transaction("Sp Pan And", "Others")).toMatchObject({ kind: "initials", text: "SA" });
  });
  it("puts the user's picked icon or emoji ahead of a logo", () => {
    expect(styles.transaction("Uber", "Trips")).toMatchObject({ kind: "icon", file: "travel_transport_luggage" });
    expect(styles.transaction("Uber", "Pets")).toMatchObject({ kind: "emoji", emoji: "🦄" });
  });
  it("colours a category the way the app does", () => {
    expect(styles.tone("Trips")).toEqual({ light: "#123456", dark: "#123456" });
    // The old default green isn't a choice: an automatic hue in each theme.
    expect(styles.tone("Snack").light).not.toBe(styles.tone("Snack").dark);
    // A built-in on its seeded colour takes the built-in's fixed colour.
    expect(styles.tone("Food & Dining")).toEqual({ light: "#FC8019", dark: "#FC8019" });
    expect(styles.tone("Others")).toEqual({ light: "#757575", dark: "#757575" });
  });
  it("makes initials like IdentityAvatar", () => {
    expect(initials("Rent Fund")).toMatchObject({ text: "RF" });
    expect(initials("airtel")).toMatchObject({ text: "AI" });
    expect(initials("* ")).toMatchObject({ text: "?" });
  });
});
