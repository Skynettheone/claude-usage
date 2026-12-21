import { describe, expect, it } from "vitest";
import { parseUnifiedHeaders, probeAccount } from "../src/probe";
import type { Env } from "../src/types";
import { record } from "./fixtures";
import ok from "./fixtures/headers-ok.json";
import fable from "./fixtures/headers-fable.json";
import rejected from "./fixtures/headers-rejected.json";
import no5h from "./fixtures/headers-no5h.json";

const NOW = Date.parse("2026-12-21T05:00:00Z");
const ENV = { PROBE_MODEL: "probe-main-model", FABLE_PROBE_MODEL: "probe-fable-model" } as Env;
const TOKEN = "sk-ant-oat01-made-up";

type Call = { url: string; init: RequestInit; body: Record<string, unknown> };

function stub(...responses: (Response | Error)[]) {
  const calls: Call[] = [];
  const fetchImpl = (async (url: string, init: RequestInit) => {
    calls.push({ url, init, body: JSON.parse(String(init.body)) });
    const next = responses.shift();
    if (!next) throw new Error("unexpected call");
    if (next instanceof Error) throw next;
    return next;
  }) as unknown as typeof fetch;
  return { calls, fetchImpl };
}
const resp = (status: number, headers: Record<string, string>) => new Response("{}", { status, headers });

describe("parseUnifiedHeaders", () => {
  it("reads fractions and epoch resets", () => {
    const h = parseUnifiedHeaders(new Headers(fable), NOW);
    expect(h.fiveHour).toEqual({ pct: 12, resetsAt: "2025-12-21T08:00:00Z" });
    expect(h.sevenDay!.pct).toBe(72);
    expect(h.fable).toEqual({ pct: 11, resetsAt: "2025-12-26T00:00:00Z" });
    expect(h.rejected).toBeNull();
    expect(h.unusable).toBe(false);
  });

  it("reads a rejection with Retry-After", () => {
    const h = parseUnifiedHeaders(new Headers(rejected), NOW);
    expect(h.rejected).toEqual({ resetsAt: new Date(NOW + 600_000).toISOString().replace(/\.\d{3}Z$/, "Z") });
  });

  it("falls back to the unified reset without Retry-After", () => {
    const { ["retry-after"]: _drop, ...noRetry } = rejected;
    const h = parseUnifiedHeaders(new Headers(noRetry), NOW);
    expect(h.rejected).toEqual({ resetsAt: "2025-12-21T08:00:00Z" });
  });

  it("leaves a missing window null", () => {
    const h = parseUnifiedHeaders(new Headers(no5h), NOW);
    expect(h.fiveHour).toBeNull();
    expect(h.sevenDay!.pct).toBe(30);
  });

  it("marks a present but unusable window", () => {
    const h = parseUnifiedHeaders(new Headers({ ...ok, "anthropic-ratelimit-unified-5h-utilization": "abc" }), NOW);
    expect(h.unusable).toBe(true);
  });

  it("caps over-limit utilization at 100", () => {
    const h = parseUnifiedHeaders(new Headers({ ...ok, "anthropic-ratelimit-unified-7d-utilization": "1.07" }), NOW);
    expect(h.sevenDay!.pct).toBe(100);
  });
});

describe("probeAccount", () => {
  it("sends cswap's exact request to both models", async () => {
    const { calls, fetchImpl } = stub(resp(200, ok), resp(200, fable));
    await probeAccount(TOKEN, ENV, NOW, null, fetchImpl);
    expect(calls.map((c) => c.body.model)).toEqual(["probe-main-model", "probe-fable-model"]);
    for (const c of calls) {
      expect(c.url).toBe("https://api.anthropic.com/v1/messages");
      expect(c.init.method).toBe("POST");
      const h = new Headers(c.init.headers);
      expect(h.get("authorization")).toBe(`Bearer ${TOKEN}`);
      expect(h.get("anthropic-beta")).toBe("oauth-2025-04-20");
      expect(h.get("anthropic-version")).toBe("2023-06-01");
      expect(h.get("content-type")).toBe("application/json");
      expect(c.body).toEqual({
        model: c.body.model,
        max_tokens: 1,
        system: "You are Claude Code, Anthropic's official CLI for Claude.",
        messages: [{ role: "user", content: "hi" }],
      });
    }
  });

  it("returns a reading with pace on 7d and Fable only", async () => {
    const { fetchImpl } = stub(resp(200, ok), resp(200, fable));
    const out = await probeAccount(TOKEN, ENV, Date.parse("2025-12-21T05:00:00Z"), null, fetchImpl);
    expect(out.kind).toBe("ok");
    if (out.kind !== "ok") return;
    expect(out.record.limits.fiveHour).toEqual({ pct: 12, resetsAt: "2025-12-21T08:00:00Z" });
    expect(out.record.limits.sevenDay!.expectedPct).toBeTypeOf("number");
    expect(out.record.limits.fable!.pct).toBe(11);
    expect(out.record.limits.fable!.expectedPct).toBeTypeOf("number");
    expect(out.record.fetchedAt).toBe("2025-12-21T05:00:00Z");
    expect(out.record.usableAt).toBeNull();
  });

  it("marks a 401 as an invalid token", async () => {
    const { calls, fetchImpl } = stub(resp(401, {}));
    expect((await probeAccount(TOKEN, ENV, NOW, null, fetchImpl)).kind).toBe("invalid");
    expect(calls).toHaveLength(1);
  });

  it("treats a bare 429 as a failed reading", async () => {
    const { fetchImpl } = stub(resp(429, { "retry-after": "30" }));
    const out = await probeAccount(TOKEN, ENV, NOW, null, fetchImpl);
    expect(out).toEqual({ kind: "failed", error: "http-429" });
  });

  it("reads a rejected 429 as usable-at, and skips the Fable probe", async () => {
    const { calls, fetchImpl } = stub(resp(429, rejected));
    const prev = record("a");
    const out = await probeAccount(TOKEN, ENV, NOW, prev, fetchImpl);
    expect(calls).toHaveLength(1);
    expect(out.kind).toBe("ok");
    if (out.kind !== "ok") return;
    expect(out.record.usableAt).toBe(new Date(NOW + 600_000).toISOString().replace(/\.\d{3}Z$/, "Z"));
    expect(out.record.limits.fiveHour!.pct).toBe(100);
    expect(out.record.limits.fable).toEqual(prev.limits.fable);
  });

  it("keeps the previous Fable reading when the Fable probe fails", async () => {
    const prev = record("a");
    for (const failure of [resp(500, {}), new Error("network down"), resp(429, {})]) {
      const { fetchImpl } = stub(resp(200, ok), failure);
      const out = await probeAccount(TOKEN, ENV, NOW, prev, fetchImpl);
      expect(out.kind).toBe("ok");
      if (out.kind === "ok") expect(out.record.limits.fable).toEqual(prev.limits.fable);
    }
  });

  it("reads a spent Fable bucket as 100 %", async () => {
    const spent = { ...fable, "anthropic-ratelimit-unified-7d_oi-status": "rejected", "anthropic-ratelimit-unified-7d_oi-utilization": "0.97" };
    const { fetchImpl } = stub(resp(200, ok), resp(429, { ...spent, "anthropic-ratelimit-unified-status": "rejected" }));
    const out = await probeAccount(TOKEN, ENV, NOW, null, fetchImpl);
    if (out.kind !== "ok") throw new Error(out.kind);
    expect(out.record.limits.fable!.pct).toBe(100);
  });

  it("skips the Fable probe while the stored Fable bucket is spent", async () => {
    const prev = record("a", {
      limits: { ...record("a").limits, fable: { pct: 100, resetsAt: new Date(NOW + 86_400_000).toISOString() } },
    });
    const { calls, fetchImpl } = stub(resp(200, ok));
    const out = await probeAccount(TOKEN, ENV, NOW, prev, fetchImpl);
    expect(calls).toHaveLength(1);
    if (out.kind === "ok") expect(out.record.limits.fable!.pct).toBe(100);
  });

  it("sets usableAt from a full window when not rejected", async () => {
    const full = { ...ok, "anthropic-ratelimit-unified-7d-utilization": "1.0" };
    const { fetchImpl } = stub(resp(200, full), resp(200, fable));
    const out = await probeAccount(TOKEN, ENV, NOW, null, fetchImpl);
    if (out.kind !== "ok") throw new Error(out.kind);
    expect(out.record.usableAt).toBe("2025-12-26T00:00:00Z");
  });

  it("fails a reading with an unusable window, and on network errors", async () => {
    const bad = { ...ok, "anthropic-ratelimit-unified-7d-utilization": "NaN" };
    expect((await probeAccount(TOKEN, ENV, NOW, null, stub(resp(200, bad)).fetchImpl)).kind).toBe("failed");
    expect(await probeAccount(TOKEN, ENV, NOW, null, stub(new Error("boom")).fetchImpl)).toEqual({ kind: "failed", error: "network" });
    expect(await probeAccount(TOKEN, ENV, NOW, null, stub(resp(404, {})).fetchImpl)).toEqual({ kind: "failed", error: "http-404 (probe model retired?)" });
  });
});
