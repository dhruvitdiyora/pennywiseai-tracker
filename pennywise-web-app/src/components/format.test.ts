import { expect, it } from "vitest";
import { formatInstant } from "./format";

it("shows a moment on the viewer's clock, and says so while it is UTC", () => {
  const late = "2026-12-12T20:06:00.000Z";
  expect(formatInstant(late, false, "Asia/Kolkata")).toBe("13 Dec 2026, 01:36");
  expect(formatInstant(late, true, "Asia/Kolkata")).toBe("13 Dec 2026");
  expect(formatInstant(late, false, "UTC")).toBe("12 Dec 2026, 20:06 UTC");
  expect(formatInstant(late, true, "UTC")).toBe("12 Dec 2026");
});
