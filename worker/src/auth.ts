import type { Env } from "./types";

const enc = new TextEncoder();

/** Constant-time string compare: the time depends only on the longer length, never on content. */
export function timingSafeEqual(a: string, b: string): boolean {
  const x = enc.encode(a);
  const y = enc.encode(b);
  const n = Math.max(x.length, y.length, 1);
  const px = new Uint8Array(n);
  const py = new Uint8Array(n);
  px.set(x);
  py.set(y);
  const same = crypto.subtle.timingSafeEqual(px, py);
  return same && x.length === y.length;
}

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

export function status(code: number, error?: string): Response {
  return error ? json({ error }, code) : new Response(null, { status: code });
}

/**
 * Returns null when the request carries `role`'s key, else the response to send.
 * Wrong keys aren't counted: a 256-bit random key can't be guessed, and a count would let
 * strangers lock the owner out or use up the day's KV writes.
 */
export function checkAuth(req: Request, env: Env, role: "laptop" | "phone"): Response | null {
  const header = req.headers.get("Authorization") ?? "";
  const given = header.startsWith("Bearer ") ? header.slice(7) : "";
  const expected = role === "laptop" ? env.LAPTOP_KEY : env.PHONE_KEY;
  if (given !== "" && expected && timingSafeEqual(given, expected)) return null;

  return status(401, "unauthorized");
}
