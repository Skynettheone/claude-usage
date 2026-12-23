import { describe, expect, it } from "vitest";
import { mergeUsage } from "../src/merge";
import type { CloudState, LaptopSnapshot } from "../src/types";
import { record } from "./fixtures";

const NOW = Date.parse("2026-12-21T06:00:00Z");
const ago = (min: number) => new Date(NOW - min * 60_000).toISOString();

function laptop(minOld: number, ...aliases: string[]): LaptopSnapshot {
  return {
    fetchedAt: ago(minOld),
    receivedAt: ago(minOld),
    accounts: aliases.map((a) => record(a, { fetchedAt: ago(minOld), plan: "Team", loginExpiresAt: "2027-01-02T00:00:00Z" })),
  };
}

function cloud(minOld: number, over: Partial<CloudState> = {}): CloudState {
  return {
    hasToken: true,
    tokenStatus: "ok",
    lastProbeAt: ago(minOld),
    lastError: null,
    reading: record("x", {
      fetchedAt: ago(minOld),
      plan: null,
      email: "",
      loginExpiresAt: null,
      usableAt: "2026-12-21T07:00:00Z",
      limits: { fiveHour: { pct: 99, resetsAt: null }, sevenDay: { pct: 88, resetsAt: null }, fable: null },
    }),
    ...over,
  };
}

describe("mergeUsage", () => {
  it("uses the laptop for every account while it is fresh", () => {
    const out = mergeUsage(laptop(10, "a", "b"), { a: cloud(1) }, NOW);
    expect(out.accounts.map((a) => a.source)).toEqual(["laptop", "laptop"]);
    expect(out.accounts[0]!.limits.fiveHour!.pct).toBe(12);
  });

  it("uses a newer cloud reading once the laptop is stale, keeping laptop-only fields", () => {
    const out = mergeUsage(laptop(40, "a"), { a: cloud(5) }, NOW);
    const a = out.accounts[0]!;
    expect(a.source).toBe("cloud");
    expect(a.fetchedAt).toBe(ago(5));
    expect(a.limits.fiveHour!.pct).toBe(99);
    expect(a.usableAt).toBe("2026-12-21T07:00:00Z");
    expect(a.plan).toBe("Team");
    expect(a.email).toBe("a@example.com");
    expect(a.alias).toBe("a");
    expect(a.loginExpiresAt).toBe("2027-01-02T00:00:00Z");
  });

  it("keeps the laptop record when the cloud reading is older", () => {
    const out = mergeUsage(laptop(40, "a"), { a: cloud(60) }, NOW);
    expect(out.accounts[0]!.source).toBe("laptop");
  });

  it("reports cloudBackup per account", () => {
    const out = mergeUsage(
      laptop(10, "ready", "bad", "none", "nostate"),
      { ready: cloud(5), bad: cloud(5, { tokenStatus: "invalid" }), none: cloud(5, { hasToken: false }) },
      NOW,
    );
    expect(out.accounts.map((a) => a.cloudBackup)).toEqual(["ready", "token invalid", "none", "none"]);
  });

  it("stamps generatedAt and laptopLastSeen", () => {
    const out = mergeUsage({ ...laptop(10, "a"), fetchedAt: ago(40) }, {}, NOW);
    expect(out.schemaVersion).toBe(1);
    expect(out.generatedAt).toBe(new Date(NOW).toISOString());
    expect(out.laptopLastSeen).toBe(ago(10));
  });

  it("returns no accounts without a laptop snapshot", () => {
    const out = mergeUsage(null, {}, NOW);
    expect(out.accounts).toEqual([]);
    expect(out.laptopLastSeen).toBeNull();
  });

  it("never exposes tokens, errors or stray fields", () => {
    const l = laptop(40, "a");
    (l.accounts[0] as unknown as Record<string, unknown>).configDir = "C:\\Users\\someone";
    const out = JSON.stringify(mergeUsage(l, { a: cloud(5, { lastError: "boom at C:\\path" }) }, NOW));
    for (const bad of ["token", "lastError", "boom", "configDir", "hasToken", "lastProbeAt"]) {
      expect(out).not.toContain(bad);
    }
  });
});
