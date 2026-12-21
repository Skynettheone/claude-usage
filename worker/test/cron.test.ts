import { env } from "cloudflare:workers";
import { beforeEach, describe, expect, it } from "vitest";
import { runCron } from "../src/cron";
import { encryptToken } from "../src/crypto";
import { KV, type CloudState, type LaptopSnapshot } from "../src/types";
import { record } from "./fixtures";
import ok from "./fixtures/headers-ok.json";
import fable from "./fixtures/headers-fable.json";

const NOW = Date.parse("2026-12-21T06:00:00Z");
const ago = (min: number) => new Date(NOW - min * 60_000).toISOString();

async function seed(laptopMin: number, aliases: Record<string, Partial<CloudState> | null>) {
  const snap: LaptopSnapshot = { fetchedAt: ago(laptopMin), receivedAt: ago(laptopMin), accounts: Object.keys(aliases).map((a) => record(a)) };
  await env.USAGE.put(KV.laptop, JSON.stringify(snap));
  for (const [alias, over] of Object.entries(aliases)) {
    await env.USAGE.delete(KV.cloud(alias));
    await env.USAGE.delete(KV.token(alias));
    if (!over) continue;
    const state: CloudState = { hasToken: true, reading: null, lastProbeAt: null, tokenStatus: "ok", lastError: null, ...over };
    await env.USAGE.put(KV.cloud(alias), JSON.stringify(state));
    await env.USAGE.put(KV.token(alias), await encryptToken("made-up-token", env.TOKEN_ENC_KEY));
  }
}

function fakeFetch(...responses: Response[]) {
  const calls: string[] = [];
  const impl = (async (_u: string, init: RequestInit) => {
    calls.push(JSON.parse(String(init.body)).model);
    const r = responses.shift();
    if (!r) throw new Error("unexpected fetch");
    return r;
  }) as unknown as typeof fetch;
  return { calls, impl };
}
const okPair = () => [new Response("{}", { headers: ok }), new Response("{}", { headers: fable })];
const cloudOf = (a: string) => env.USAGE.get<CloudState>(KV.cloud(a), "json");

describe("runCron", () => {
  beforeEach(async () => {
    await env.USAGE.delete(KV.laptop);
  });

  it("does nothing without a laptop snapshot", async () => {
    const f = fakeFetch();
    await runCron(env, NOW, f.impl);
    expect(f.calls).toHaveLength(0);
  });

  it("does nothing while the laptop is fresh", async () => {
    await seed(20, { c1: { lastProbeAt: ago(60) } });
    const f = fakeFetch();
    await runCron(env, NOW, f.impl);
    expect(f.calls).toHaveLength(0);
  });

  it("probes an alias last probed 31 min ago once the laptop is quiet", async () => {
    await seed(26, { c2: { lastProbeAt: ago(31) } });
    const f = fakeFetch(...okPair());
    await runCron(env, NOW, f.impl);
    expect(f.calls).toHaveLength(2);
    const state = (await cloudOf("c2"))!;
    expect(state.lastProbeAt).toBe(new Date(NOW).toISOString());
    expect(state.reading!.alias).toBe("c2");
    expect(state.reading!.limits.sevenDay!.pct).toBe(72);
    expect(state.lastError).toBeNull();
  });

  it("probes a never-probed alias", async () => {
    await seed(40, { c3: {} });
    const f = fakeFetch(...okPair());
    await runCron(env, NOW, f.impl);
    expect(f.calls).toHaveLength(2);
  });

  it("waits 30 minutes between probes", async () => {
    await seed(40, { c4: { lastProbeAt: ago(29) } });
    const f = fakeFetch();
    await runCron(env, NOW, f.impl);
    expect(f.calls).toHaveLength(0);
  });

  it("never probes an invalid token or an alias without one", async () => {
    await seed(40, { c5: { tokenStatus: "invalid" }, c6: null, c7: { hasToken: false } });
    const f = fakeFetch();
    await runCron(env, NOW, f.impl);
    expect(f.calls).toHaveLength(0);
  });

  it("marks a 401 invalid and keeps the old reading", async () => {
    const old = record("c8");
    await seed(40, { c8: { reading: old } });
    await runCron(env, NOW, fakeFetch(new Response("{}", { status: 401 })).impl);
    const state = (await cloudOf("c8"))!;
    expect(state.tokenStatus).toBe("invalid");
    expect(state.reading).toEqual(old);
  });

  it("records a failed probe without losing the reading", async () => {
    const old = record("c9");
    await seed(40, { c9: { reading: old } });
    await runCron(env, NOW, fakeFetch(new Response("{}", { status: 429 })).impl);
    const state = (await cloudOf("c9"))!;
    expect(state.reading).toEqual(old);
    expect(state.lastProbeAt).toBe(new Date(NOW).toISOString());
    expect(state.lastError).toBe("http-429");
    expect(state.tokenStatus).toBe("ok");
  });

  it("keeps going when one alias's token can't be decrypted", async () => {
    await seed(40, { c10: {}, c11: {} });
    await env.USAGE.put(KV.token("c10"), "{\"iv\":\"AAAA\",\"ct\":\"AAAA\"}");
    const f = fakeFetch(...okPair());
    await runCron(env, NOW, f.impl);
    expect((await cloudOf("c10"))!.lastError).toBe("token unreadable");
    expect((await cloudOf("c11"))!.reading).not.toBeNull();
  });
});
