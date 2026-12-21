import type { AccountRecord, Limits } from "../src/types";

/** Made-up accounts only. */
export function record(alias: string, over: Partial<AccountRecord> = {}): AccountRecord {
  const limits: Limits = {
    fiveHour: { pct: 12, resetsAt: "2026-12-21T08:00:00Z" },
    sevenDay: { pct: 40, resetsAt: "2026-12-25T00:00:00Z", expectedPct: 50, projectedExhaustionAt: null, willLastToReset: true },
    fable: { pct: 5, resetsAt: "2026-12-25T00:00:00Z", expectedPct: 50, projectedExhaustionAt: null, willLastToReset: true },
  };
  return {
    alias,
    email: `${alias}@example.com`,
    plan: "Max",
    fetchedAt: "2026-12-21T05:00:00Z",
    loginExpiresAt: "2027-01-10T00:00:00Z",
    usableAt: null,
    limits,
    ...over,
  };
}
