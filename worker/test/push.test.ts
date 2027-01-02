import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { validatePush } from "../src/push";
import { KV, type LaptopSnapshot } from "../src/types";
import { record } from "./fixtures";
import { call, LAPTOP } from "./helpers";

const body = (...aliases: string[]) => ({
  schemaVersion: 1,
  fetchedAt: "2026-12-21T05:00:00Z",
  accounts: aliases.map((a) => record(a)),
});

describe("validatePush", () => {
  it("accepts a good body", () => {
    expect(typeof validatePush(body("a"))).toBe("object");
  });
  it.each([
    ["empty accounts", { ...body(), accounts: [] }],
    ["missing schemaVersion", { fetchedAt: "2026-12-21T05:00:00Z", accounts: [record("a")] }],
    ["schemaVersion 2", { ...body("a"), schemaVersion: 2 }],
    ["bad fetchedAt", { ...body("a"), fetchedAt: "yesterday" }],
    ["account without alias", { ...body("a"), accounts: [{ ...record("a"), alias: "" }] }],
    ["duplicate alias", body("a", "a")],
    ["pct out of range", { ...body("a"), accounts: [record("a", { limits: { fiveHour: { pct: 140, resetsAt: null }, sevenDay: null, fable: null } })] }],
    ["not an object", null],
  ])("rejects %s", (_name, value) => {
    expect(typeof validatePush(value)).toBe("string");
  });
  it("drops fields outside the contract", () => {
    const sneaky = { ...record("a"), token: "sk-ant-x", configDir: "C:\\Users\\someone\\.claude", limits: { ...record("a").limits, extra: 1 } };
    const out = validatePush({ ...body(), accounts: [sneaky] });
    expect(typeof out).toBe("object");
    const text = JSON.stringify(out);
    expect(text).not.toContain("sk-ant-x");
    expect(text).not.toContain("configDir");
    expect(text).not.toContain("extra");
  });
});

describe("POST /push", () => {
  it("never saves an empty push", async () => {
    await env.USAGE.put(KV.laptop, JSON.stringify({ fetchedAt: "x", receivedAt: "x", accounts: [record("keep")] }));
    const res = await call("/push", { method: "POST", key: LAPTOP, body: { ...body(), accounts: [] } });
    expect(res.status).toBe(400);
    const snap = await env.USAGE.get<LaptopSnapshot>(KV.laptop, "json");
    expect(snap!.accounts[0]!.alias).toBe("keep");
  });

  it("rejects non-JSON", async () => {
    expect((await call("/push", { method: "POST", key: LAPTOP, body: "{nope" })).status).toBe(400);
  });

  it("saves a good push with receivedAt", async () => {
    const before = Date.now();
    const res = await call("/push", { method: "POST", key: LAPTOP, body: body("p-alpha", "p-beta") });
    expect(res.status).toBe(204);
    const snap = await env.USAGE.get<LaptopSnapshot>(KV.laptop, "json");
    expect(snap!.accounts.map((a) => a.alias)).toEqual(["p-alpha", "p-beta"]);
    expect(Date.parse(snap!.receivedAt)).toBeGreaterThanOrEqual(before - 1000);
    expect(snap!.fetchedAt).toBe("2026-12-21T05:00:00Z");
  });

  it("removes token and cloud state of an alias the push dropped", async () => {
    await call("/push", { method: "POST", key: LAPTOP, body: body("d-alpha", "d-beta") });
    await call("/tokens/d-beta", { method: "PUT", key: LAPTOP, body: { token: "made-up" } });
    expect(await env.USAGE.get(KV.token("d-beta"))).not.toBeNull();
    await call("/push", { method: "POST", key: LAPTOP, body: body("d-alpha", "d-gamma") });
    expect(await env.USAGE.get(KV.token("d-beta"))).toBeNull();
    expect(await env.USAGE.get(KV.cloud("d-beta"))).toBeNull();
  });

  it("removes token and cloud state when an alias now names another login", async () => {
    await call("/push", { method: "POST", key: LAPTOP, body: body("s-alpha", "s-beta") });
    await call("/tokens/s-alpha", { method: "PUT", key: LAPTOP, body: { token: "made-up" } });
    await call("/tokens/s-beta", { method: "PUT", key: LAPTOP, body: { token: "made-up" } });
    const moved = [record("s-alpha", { email: "someone-else@example.com" }), record("s-beta", { email: "S-Beta@example.com" })];
    await call("/push", { method: "POST", key: LAPTOP, body: { ...body(), accounts: moved } });
    expect(await env.USAGE.get(KV.token("s-alpha"))).toBeNull();
    expect(await env.USAGE.get(KV.cloud("s-alpha"))).toBeNull();
    // The same login in other capitals.
    expect(await env.USAGE.get(KV.token("s-beta"))).not.toBeNull();
  });

  it("keeps the token when an email is missing", async () => {
    await call("/push", { method: "POST", key: LAPTOP, body: body("m-alpha") });
    await call("/tokens/m-alpha", { method: "PUT", key: LAPTOP, body: { token: "made-up" } });
    await call("/push", { method: "POST", key: LAPTOP, body: { ...body(), accounts: [record("m-alpha", { email: "" })] } });
    expect(await env.USAGE.get(KV.token("m-alpha"))).not.toBeNull();
  });

  it("shows a new alias with no cloud backup", async () => {
    await call("/push", { method: "POST", key: LAPTOP, body: body("n-alpha", "n-new") });
    const usage = (await (await call("/usage", { key: "test-phone-key" })).json()) as { accounts: { alias: string; cloudBackup: string }[] };
    expect(usage.accounts.find((a) => a.alias === "n-new")?.cloudBackup).toBe("none");
  });

  it("rejects an oversized body", async () => {
    const huge = { ...body("a"), pad: "x".repeat(300_000) };
    expect((await call("/push", { method: "POST", key: LAPTOP, body: huge })).status).toBe(413);
  });
});

describe("aliases with spaces", () => {
  it("accepts any printable alias and serves its token route", async () => {
    await call("/push", { method: "POST", key: LAPTOP, body: { ...body(), accounts: [record("my work")] } });
    const res = await call(`/tokens/${encodeURIComponent("my work")}`, { method: "PUT", key: LAPTOP, body: { token: "made-up" } });
    expect(res.status).toBe(204);
  });
});
