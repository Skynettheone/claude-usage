import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { timingSafeEqual } from "../src/auth";
import { call, LAPTOP, PHONE } from "./helpers";

describe("auth and routing", () => {
  it("rejects a missing bearer", async () => {
    expect((await call("/usage")).status).toBe(401);
  });

  it("rejects a wrong bearer", async () => {
    expect((await call("/usage", { key: "nope" })).status).toBe(401);
  });

  it("rejects the phone key on /push", async () => {
    const res = await call("/push", { method: "POST", key: PHONE, body: {} });
    expect(res.status).toBe(401);
  });

  it("rejects the laptop key on /usage", async () => {
    expect((await call("/usage", { key: LAPTOP })).status).toBe(401);
  });

  it("serves nothing else", async () => {
    expect((await call("/", { key: PHONE })).status).toBe(404);
    expect((await call("/admin", { key: LAPTOP })).status).toBe(404);
    expect((await call("/usage", { method: "POST", key: PHONE })).status).toBe(404);
    expect((await call("/tokens/a/b", { method: "PUT", key: LAPTOP })).status).toBe(404);
  });

  it("accepts the phone key on /usage", async () => {
    expect((await call("/usage", { key: PHONE })).status).toBe(200);
  });

  it("still accepts the right key after many wrong ones, and stores nothing about them", async () => {
    const ip = "198.51.100.9";
    for (let i = 0; i < 12; i++) {
      expect((await call("/usage", { key: "wrong", ip })).status).toBe(401);
    }
    expect((await call("/usage", { key: PHONE, ip })).status).toBe(200);
    expect((await env.USAGE.list()).keys).toEqual([]);
  });

  it("answers a malformed alias with 404", async () => {
    expect((await call("/tokens/%", { method: "DELETE", key: LAPTOP })).status).toBe(404);
  });

  it("never echoes keys", async () => {
    const text = await (await call("/usage", { key: "secret-guess" })).text();
    expect(text).not.toContain("secret-guess");
  });
});

describe("timingSafeEqual", () => {
  it("compares strings", () => {
    expect(timingSafeEqual("abc", "abc")).toBe(true);
    expect(timingSafeEqual("abc", "abd")).toBe(false);
    expect(timingSafeEqual("abc", "abcd")).toBe(false);
    expect(timingSafeEqual("", "a")).toBe(false);
  });
});
