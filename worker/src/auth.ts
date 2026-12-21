import { KV, type Env } from "./types";

export const MAX_FAILED_AUTH = 10;
export const FAIL_WINDOW_S = 900;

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

function clientIp(req: Request): string {
  return req.headers.get("CF-Connecting-IP") ?? "unknown";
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

/** Returns null when the request carries `role`'s key, else the response to send. */
export async function checkAuth(req: Request, env: Env, role: "laptop" | "phone"): Promise<Response | null> {
  const failKey = KV.fail(clientIp(req));
  const failures = Number((await env.USAGE.get(failKey)) ?? 0);
  if (failures >= MAX_FAILED_AUTH) return status(429, "too many failed attempts");

  const header = req.headers.get("Authorization") ?? "";
  const given = header.startsWith("Bearer ") ? header.slice(7) : "";
  const expected = role === "laptop" ? env.LAPTOP_KEY : env.PHONE_KEY;
  if (given !== "" && expected && timingSafeEqual(given, expected)) return null;

  await env.USAGE.put(failKey, String(failures + 1), { expirationTtl: FAIL_WINDOW_S });
  return status(401, "unauthorized");
}
