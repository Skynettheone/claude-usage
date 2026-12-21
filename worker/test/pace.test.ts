import { describe, expect, it } from "vitest";
import { computePace } from "../src/pace";

const DAY = 86_400_000;
const RESET = Date.parse("2026-12-25T00:00:00Z");

describe("computePace (cswap pace.py port)", () => {
  it("is suppressed for 24 h after a reset", () => {
    const fetched = RESET - 7 * DAY + 20 * 3_600_000; // 20 h into the week
    expect(computePace(50, "2026-12-25T00:00:00Z", fetched)).toBeNull();
  });

  it("flags heavy use early in the week", () => {
    const fetched = RESET - 7 * DAY + 1.25 * DAY;
    const p = computePace(72, "2026-12-25T00:00:00Z", fetched)!;
    expect(p.expectedPct).toBe(17.9);
    expect(p.willLastToReset).toBe(false);
    const eta = Date.parse(p.projectedExhaustionAt!);
    expect(eta).toBeLessThan(RESET);
    expect(Math.abs(eta - (fetched + (28 / 72) * 1.25 * DAY))).toBeLessThan(1000);
  });

  it("lasts to reset at 0 % with no exhaustion time", () => {
    const p = computePace(0, "2026-12-25T00:00:00Z", RESET - 3 * DAY)!;
    expect(p.willLastToReset).toBe(true);
    expect(p.projectedExhaustionAt).toBeNull();
    expect(p.expectedPct).toBe(57.1);
  });

  it("rolls a weeks-old resetsAt forward", () => {
    const fetched = RESET - 3 * DAY;
    const stale = new Date(RESET - 3 * 7 * DAY).toISOString();
    expect(computePace(30, stale, fetched)).toEqual(computePace(30, "2026-12-25T00:00:00Z", fetched));
  });

  it("needs a usable resetsAt", () => {
    expect(computePace(30, null, RESET)).toBeNull();
    expect(computePace(30, "garbage", RESET)).toBeNull();
    expect(computePace(null, "2026-12-25T00:00:00Z", RESET)).toBeNull();
  });

  it("formats times like cswap, to the second with Z", () => {
    const p = computePace(72, "2026-12-25T00:00:00Z", RESET - 5.75 * DAY)!;
    expect(p.projectedExhaustionAt).toMatch(/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$/);
  });
});
