import { env } from "cloudflare:workers";
import { beforeEach, describe, expect, it } from "vitest";
import { KV } from "../src/types";
import { handleRefresh, handleWanted, SHARE_MS, WANTED_FOR_MS } from "../src/wanted";
import { record } from "./fixtures";
import { call, LAPTOP, PHONE } from "./helpers";

const T = Date.parse("2026-12-21T05:00:00Z");
const ask = async (now: number) => ((await (await handleRefresh(env, now)).json()) as { askedAt: string }).askedAt;
const wanted = async (now: number) => ((await (await handleWanted(env, now)).json()) as { wanted: boolean }).wanted;
const pushedAt = (at: number) =>
  env.USAGE.put(KV.laptop, JSON.stringify({ fetchedAt: new Date(at).toISOString(), receivedAt: new Date(at).toISOString(), accounts: [record("a")] }));

beforeEach(async () => {
  await env.USAGE.delete(KV.wanted);
  await pushedAt(T - 60_000);
});

describe("asking the laptop for new numbers", () => {
  it("is wanted from the request until the next push", async () => {
    expect(await wanted(T)).toBe(false);
    expect(await ask(T)).toBe("2026-12-21T05:00:00.000Z");
    expect(await wanted(T + 50_000)).toBe(true);
    await pushedAt(T + 55_000);
    expect(await wanted(T + 110_000)).toBe(false);
  });

  it("is dropped when the laptop never answers", async () => {
    await ask(T);
    expect(await wanted(T + WANTED_FOR_MS)).toBe(true);
    expect(await wanted(T + WANTED_FOR_MS + 1)).toBe(false);
  });

  it("shares one request between quick taps, but not after a push", async () => {
    const first = await ask(T);
    expect(await ask(T + SHARE_MS - 1)).toBe(first);
    expect(await ask(T + SHARE_MS)).not.toBe(first);
    await pushedAt(T + SHARE_MS + 1_000);
    expect(await ask(T + SHARE_MS + 2_000)).toBe(new Date(T + SHARE_MS + 2_000).toISOString());
  });

  it("gives each key only its own side", async () => {
    expect((await call("/refresh", { method: "POST", key: LAPTOP })).status).toBe(401);
    expect((await call("/wanted", { key: PHONE })).status).toBe(401);
    expect((await call("/refresh", { method: "POST" })).status).toBe(401);
    expect((await call("/refresh", { method: "POST", key: PHONE })).status).toBe(200);
    expect(await (await call("/wanted", { key: LAPTOP })).json()).toEqual({ wanted: true });
  });
});
