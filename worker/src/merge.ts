import type { AccountRecord, CloudBackup, CloudState, LaptopSnapshot, UsageAccount, UsageResponse } from "./types";

export const LAPTOP_FRESH_MS = 25 * 60_000;

const ms = (iso: string | null | undefined) => (iso ? Date.parse(iso) : Number.NEGATIVE_INFINITY);

export function laptopIsFresh(laptop: LaptopSnapshot | null, now: number): boolean {
  return !!laptop && now - ms(laptop.receivedAt) <= LAPTOP_FRESH_MS;
}

function backup(state: CloudState | undefined): CloudBackup {
  if (!state?.hasToken) return "none";
  return state.tokenStatus === "invalid" ? "token invalid" : "ready";
}

/** Picks exactly the agreed fields, so nothing else can leak to the phone. */
function shape(r: AccountRecord, source: UsageAccount["source"], cloudBackup: CloudBackup): UsageAccount {
  return {
    alias: r.alias,
    email: r.email,
    plan: r.plan,
    source,
    fetchedAt: r.fetchedAt,
    cloudBackup,
    loginExpiresAt: r.loginExpiresAt,
    usableAt: r.usableAt,
    limits: { fiveHour: r.limits.fiveHour, sevenDay: r.limits.sevenDay, fable: r.limits.fable },
  };
}

export function mergeUsage(laptop: LaptopSnapshot | null, clouds: Record<string, CloudState>, now: number): UsageResponse {
  const fresh = laptopIsFresh(laptop, now);
  const accounts = (laptop?.accounts ?? []).map((rec) => {
    const state = clouds[rec.alias];
    const reading = state?.reading;
    const cloudNewer = !!reading && ms(reading.fetchedAt) > ms(rec.fetchedAt ?? laptop!.fetchedAt);
    if (!fresh && reading && cloudNewer) {
      // Cloud supplies usage; laptop-only fields (email, plan, login expiry) carry over.
      const merged: AccountRecord = { ...rec, fetchedAt: reading.fetchedAt, usableAt: reading.usableAt, limits: reading.limits };
      return shape(merged, "cloud", backup(state));
    }
    return shape(rec, "laptop", backup(state));
  });
  return {
    schemaVersion: 1,
    generatedAt: new Date(now).toISOString(),
    // By the Worker's clock, because the laptop's can be wrong.
    laptopLastSeen: laptop?.receivedAt ?? null,
    accounts,
  };
}
