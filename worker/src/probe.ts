// cswap-style header probe: a 1-output-token request whose rate-limit headers carry usage.
import { computePace } from "./pace";
import { isoSeconds, toMs } from "./time";
import type { AccountRecord, Env, Limit } from "./types";

export const PROBE_URL = "https://api.anthropic.com/v1/messages";
const SYSTEM = "You are Claude Code, Anthropic's official CLI for Claude.";
const PREFIX = "anthropic-ratelimit-unified-";
const FABLE_CLAIM = "seven_day_overage_included";

export interface UnifiedHeaders {
  fiveHour: Limit | null;
  sevenDay: Limit | null;
  fable: Limit | null;
  /** Set when the account refuses inference: `resetsAt` is when it may work again. */
  rejected: { resetsAt: string | null } | null;
  /** A 5h or 7d header is present but its utilization can't be read. */
  unusable: boolean;
}

export type ProbeOutcome =
  | { kind: "ok"; record: AccountRecord }
  | { kind: "invalid" }
  | { kind: "failed"; error: string };

function epochIso(raw: string | null): string | null {
  const s = Number(raw);
  return raw !== null && Number.isFinite(s) && s > 0 ? isoSeconds(s * 1000) : null;
}

function retryAfterMs(raw: string | null, now: number): number | null {
  if (!raw) return null;
  const secs = Number(raw);
  if (Number.isFinite(secs) && secs >= 0) return now + secs * 1000;
  return toMs(raw); // HTTP-date form
}

/** `{pct, resetsAt}` of one window, `undefined` when it isn't sent, `"bad"` when it can't be read. */
function window(h: Headers, key: string): Limit | undefined | "bad" {
  const raw = h.get(`${PREFIX}${key}-utilization`);
  const present = raw !== null || h.has(`${PREFIX}${key}-reset`) || h.has(`${PREFIX}${key}-status`);
  if (raw === null) return present ? "bad" : undefined;
  const f = Number(raw);
  if (raw.trim() === "" || !Number.isFinite(f) || f < 0) return "bad";
  return { pct: Math.min(100, Math.round(f * 10_000) / 100), resetsAt: epochIso(h.get(`${PREFIX}${key}-reset`)) };
}

export function parseUnifiedHeaders(h: Headers, now: number): UnifiedHeaders {
  const five = window(h, "5h");
  const seven = window(h, "7d");
  const fable = window(h, "7d_oi");
  let rejected: UnifiedHeaders["rejected"] = null;
  if (h.get(`${PREFIX}status`) === "rejected") {
    const until = retryAfterMs(h.get("retry-after"), now);
    rejected = { resetsAt: until !== null ? isoSeconds(until) : epochIso(h.get(`${PREFIX}reset`)) };
  }
  const ok = (w: Limit | undefined | "bad") => (w && w !== "bad" ? w : null);
  return {
    fiveHour: ok(five),
    sevenDay: ok(seven),
    fable: ok(fable),
    rejected,
    unusable: five === "bad" || seven === "bad",
  };
}

function request(token: string, model: string, fetchImpl: typeof fetch): Promise<Response> {
  return fetchImpl(PROBE_URL, {
    method: "POST",
    redirect: "manual",
    headers: {
      authorization: `Bearer ${token}`,
      "anthropic-beta": "oauth-2025-04-20",
      "anthropic-version": "2023-06-01",
      "content-type": "application/json",
    },
    body: JSON.stringify({ model, max_tokens: 1, system: SYSTEM, messages: [{ role: "user", content: "hi" }] }),
  });
}

/** Fable's weekly bucket from a Fable-model response, or null when it says nothing about it. */
function fableFrom(res: Response, now: number): Limit | null {
  const h = res.headers;
  const unifiedRejected = h.get(`${PREFIX}status`) === "rejected";
  if (!res.ok && !(res.status === 429 && unifiedRejected)) return null;
  const w = parseUnifiedHeaders(h, now).fable;
  const claim = h.get(`${PREFIX}representative-claim`);
  const pastLimit = unifiedRejected && (claim === null || claim === FABLE_CLAIM);
  const spent = pastLimit || h.get(`${PREFIX}7d_oi-status`) === "rejected" || (w !== null && w.pct >= 100);
  if (!spent) return w;
  return { pct: 100, resetsAt: w?.resetsAt ?? (pastLimit ? epochIso(h.get(`${PREFIX}reset`)) : null) };
}

const stillSpent = (l: Limit | null | undefined, now: number) => !!l && l.pct >= 100 && (toMs(l.resetsAt) ?? 0) > now;

function withPace(l: Limit | null, now: number): Limit | null {
  if (!l) return null;
  const { expectedPct: _e, projectedExhaustionAt: _p, willLastToReset: _w, ...base } = l;
  const p = computePace(base.pct, base.resetsAt, now);
  if (!p) return base;
  const out: Limit = { ...base, expectedPct: p.expectedPct, projectedExhaustionAt: p.projectedExhaustionAt };
  if (p.willLastToReset !== null) out.willLastToReset = p.willLastToReset;
  return out;
}

/** When a full 5h or 7d window frees up: the later of their resets. */
function usableAtFromFull(...ls: (Limit | null)[]): string | null {
  const resets = ls.filter((l): l is Limit => !!l && l.pct >= 100).map((l) => toMs(l.resetsAt) ?? 0);
  return resets.length ? isoSeconds(Math.max(...resets)) : null;
}

/**
 * Reads one account's usage with its setup-token. `prev` is the newest earlier record for
 * the alias: its Fable reading is kept whenever a fresh one can't be had.
 */
export async function probeAccount(
  token: string,
  env: Pick<Env, "PROBE_MODEL" | "FABLE_PROBE_MODEL">,
  now: number,
  prev: AccountRecord | null,
  fetchImpl: typeof fetch = fetch,
): Promise<ProbeOutcome> {
  let res: Response;
  try {
    res = await request(token, env.PROBE_MODEL, fetchImpl);
  } catch {
    return { kind: "failed", error: "network" };
  }
  if (res.status === 401) return { kind: "invalid" };
  const h = parseUnifiedHeaders(res.headers, now);
  if (!res.ok && !(res.status === 429 && h.rejected)) {
    return { kind: "failed", error: res.status === 404 ? "http-404 (probe model retired?)" : `http-${res.status}` };
  }
  if (h.unusable) return { kind: "failed", error: "unreadable usage headers" };
  if (!h.fiveHour && !h.sevenDay) return { kind: "failed", error: "no usage headers" };

  // A fresh Fable reading gets pace at `now`; a kept one keeps the pace it was read with.
  let fable = h.fable ? withPace(h.fable, now) : (prev?.limits.fable ?? null);
  if (!h.fable && !h.rejected && !stillSpent(prev?.limits.fable, now)) {
    try {
      const read = fableFrom(await request(token, env.FABLE_PROBE_MODEL, fetchImpl), now);
      if (read) fable = withPace(read, now);
    } catch {
      // network error: keep the previous Fable reading
    }
  }

  const fiveHour = h.fiveHour;
  const sevenDay = withPace(h.sevenDay, now);
  return {
    kind: "ok",
    record: {
      alias: prev?.alias ?? "",
      email: prev?.email ?? "",
      plan: prev?.plan ?? null,
      loginExpiresAt: prev?.loginExpiresAt ?? null,
      fetchedAt: isoSeconds(now),
      usableAt: h.rejected ? h.rejected.resetsAt : usableAtFromFull(fiveHour, sevenDay),
      limits: { fiveHour, sevenDay, fable },
    },
  };
}
