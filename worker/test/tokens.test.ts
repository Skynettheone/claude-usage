import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { decryptToken, encryptToken } from "../src/crypto";
import { KV, type CloudState, type LaptopSnapshot } from "../src/types";
import { record } from "./fixtures";
import { call, LAPTOP, PHONE } from "./helpers";

const KEY = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";
const TOKEN = "sk-ant-oat01-made-up-test-token";

async function seedLaptop(...aliases: string[]) {
  const snap: LaptopSnapshot = {
    fetchedAt: "2026-12-21T05:00:00Z",
    receivedAt: "2026-12-21T05:00:05Z",
    accounts: aliases.map((a) => record(a)),
  };
  await env.USAGE.put(KV.laptop, JSON.stringify(snap));
}

describe("token crypto", () => {
  it("round-trips", async () => {
    const blob = await encryptToken(TOKEN, KEY);
    expect(await decryptToken(blob, KEY)).toBe(TOKEN);
  });

  it("uses a fresh IV and never contains the plaintext", async () => {
    const a = await encryptToken(TOKEN, KEY);
    const b = await encryptToken(TOKEN, KEY);
    expect(a).not.toBe(b);
    expect(a).not.toContain(TOKEN);
    expect(a).not.toContain("made-up");
  });

  it("fails to decrypt with another key", async () => {
    const blob = await encryptToken(TOKEN, KEY);
    const other = btoa(String.fromCharCode(...new Uint8Array(32).fill(7)));
    await expect(decryptToken(blob, other)).rejects.toThrow();
  });
});

describe("PUT and DELETE /tokens/<alias>", () => {
  it("stores an encrypted token for a known alias", async () => {
    await seedLaptop("tok-alpha");
    const res = await call("/tokens/tok-alpha", { method: "PUT", key: LAPTOP, body: { token: TOKEN } });
    expect(res.status).toBe(204);
    expect(await res.text()).toBe("");
    const stored = await env.USAGE.get(KV.token("tok-alpha"));
    expect(stored).toBeTruthy();
    expect(stored).not.toContain(TOKEN);
    expect(await decryptToken(stored!, KEY)).toBe(TOKEN);
    const cloud = await env.USAGE.get<CloudState>(KV.cloud("tok-alpha"), "json");
    expect(cloud).toMatchObject({ hasToken: true, tokenStatus: "ok", lastError: null });
  });

  it("keeps an existing cloud reading when a token is replaced", async () => {
    await seedLaptop("tok-keep");
    const old: CloudState = { hasToken: true, reading: record("tok-keep"), lastProbeAt: "2026-12-21T04:00:00Z", tokenStatus: "invalid", lastError: "401" };
    await env.USAGE.put(KV.cloud("tok-keep"), JSON.stringify(old));
    await call("/tokens/tok-keep", { method: "PUT", key: LAPTOP, body: { token: TOKEN } });
    const cloud = await env.USAGE.get<CloudState>(KV.cloud("tok-keep"), "json");
    expect(cloud).toMatchObject({ hasToken: true, tokenStatus: "ok", lastError: null, lastProbeAt: null });
    expect(cloud!.reading?.alias).toBe("tok-keep");
  });

  it("refuses an alias the laptop never reported", async () => {
    await seedLaptop("tok-alpha");
    const res = await call("/tokens/stranger", { method: "PUT", key: LAPTOP, body: { token: TOKEN } });
    expect(res.status).toBe(404);
    expect(await env.USAGE.get(KV.token("stranger"))).toBeNull();
  });

  it("refuses when no laptop snapshot exists", async () => {
    await env.USAGE.delete(KV.laptop);
    const res = await call("/tokens/tok-alpha", { method: "PUT", key: LAPTOP, body: { token: TOKEN } });
    expect(res.status).toBe(404);
  });

  it("refuses an empty or malformed token", async () => {
    await seedLaptop("tok-alpha");
    for (const body of [{ token: "" }, { token: "   " }, {}, { token: 5 }, "not json"]) {
      const res = await call("/tokens/tok-alpha", { method: "PUT", key: LAPTOP, body });
      expect(res.status).toBe(400);
    }
  });

  it("needs the laptop key", async () => {
    await seedLaptop("tok-alpha");
    const res = await call("/tokens/tok-alpha", { method: "PUT", key: PHONE, body: { token: TOKEN } });
    expect(res.status).toBe(401);
  });

  it("deletes the token and the cloud state", async () => {
    await seedLaptop("tok-del");
    await call("/tokens/tok-del", { method: "PUT", key: LAPTOP, body: { token: TOKEN } });
    const res = await call("/tokens/tok-del", { method: "DELETE", key: LAPTOP });
    expect(res.status).toBe(204);
    expect(await env.USAGE.get(KV.token("tok-del"))).toBeNull();
    expect(await env.USAGE.get(KV.cloud("tok-del"))).toBeNull();
  });

  it("never echoes the token in any response", async () => {
    await seedLaptop("tok-echo");
    for (const res of [
      await call("/tokens/tok-echo", { method: "PUT", key: LAPTOP, body: { token: TOKEN } }),
      await call("/tokens/nobody", { method: "PUT", key: LAPTOP, body: { token: TOKEN } }),
      await call("/tokens/tok-echo", { method: "PUT", key: "wrong", body: { token: TOKEN } }),
    ]) {
      expect(await res.text()).not.toContain(TOKEN);
    }
  });
});
