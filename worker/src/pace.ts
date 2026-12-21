// Port of cswap's pace.py: weekly windows only, never the 5-hour one.
import { isoSeconds, toMs } from "./time";

export const WEEKLY_PERIOD_MS = 7 * 86_400_000;
export const SUPPRESS_AFTER_RESET_MS = 24 * 3_600_000;

export interface Pace {
  expectedPct: number;
  projectedExhaustionAt: string | null;
  willLastToReset: boolean | null;
}

/**
 * Pace at the moment the reading was taken (`fetchedMs`), or null when it can't be
 * computed or the window reset less than 24 h ago. `resetsAt` is the next reset; the
 * window's start is found by rolling it by whole weeks, however stale it is.
 */
export function computePace(pct: number | null | undefined, resetsAt: string | null | undefined, fetchedMs: number, periodMs = WEEKLY_PERIOD_MS): Pace | null {
  if (typeof pct !== "number" || !Number.isFinite(pct)) return null;
  const next = toMs(resetsAt);
  if (next === null) return null;

  const remaining = (((next - fetchedMs) % periodMs) + periodMs) % periodMs;
  const elapsed = remaining === 0 ? 0 : periodMs - remaining;
  if (elapsed < SUPPRESS_AFTER_RESET_MS) return null;

  const expected = Math.min(100, (elapsed / periodMs) * 100);
  const rate = pct / elapsed; // pct per ms

  let projectedExhaustionAt: string | null = null;
  if (pct > 0 && rate > 0) projectedExhaustionAt = isoSeconds(pct >= 100 ? fetchedMs : fetchedMs + (100 - pct) / rate);

  let willLastToReset: boolean | null;
  if (pct <= 0) willLastToReset = true;
  else willLastToReset = rate > 0 ? pct + rate * (periodMs - elapsed) <= 100 : null;

  return { expectedPct: Math.round(expected * 10) / 10, projectedExhaustionAt, willLastToReset };
}
