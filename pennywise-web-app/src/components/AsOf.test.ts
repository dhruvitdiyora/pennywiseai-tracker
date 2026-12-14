import { describe, expect, it } from "vitest";
import { asOfText, subline } from "./AsOf";

describe("asOfText", () => {
  it("says when data from a phone or a file is from", () => {
    expect(asOfText({ backupCreated: "2026-11-20T08:00:00", fromElsewhere: true })).toMatch(/^As of 20 Nov 2026,? (at )?08:00$/);
    expect(asOfText({ backupCreated: null, fromElsewhere: true })).toBe("As of an unknown time");
  });
  it("says nothing for data kept on the site alone", () => {
    expect(asOfText({ backupCreated: "2026-11-20T08:00:00", fromElsewhere: false })).toBeNull();
    expect(subline(null, "3 accounts")).toBe("3 accounts");
    expect(subline(null, undefined)).toBeUndefined();
  });
});
