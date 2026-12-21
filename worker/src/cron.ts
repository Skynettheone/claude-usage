import { decryptToken } from "./crypto";
import { laptopIsFresh } from "./merge";
import { probeAccount } from "./probe";
import { getCloud, getLaptop, putCloud } from "./store";
import { KV, type AccountRecord, type CloudState, type Env } from "./types";

export const PROBE_EVERY_MS = 30 * 60_000;

const ms = (iso: string | null | undefined) => (iso ? Date.parse(iso) : Number.NEGATIVE_INFINITY);

/**
 * Every 5 minutes. While the laptop pushes, it reads one KV key and stops. Once the
 * laptop has been quiet for 25 minutes, each alias with a working token is probed at
 * most every 30 minutes.
 */
export async function runCron(env: Env, now: number, fetchImpl: typeof fetch = fetch): Promise<void> {
  const laptop = await getLaptop(env);
  if (!laptop || laptopIsFresh(laptop, now)) return;

  for (const rec of laptop.accounts) {
    try {
      await probeAlias(env, rec, now, fetchImpl);
    } catch {
      // One alias failing must not stop the rest.
    }
  }
}

async function probeAlias(env: Env, rec: AccountRecord, now: number, fetchImpl: typeof fetch): Promise<void> {
  const state = await getCloud(env, rec.alias);
  if (!state?.hasToken || state.tokenStatus === "invalid") return;
  if (now - ms(state.lastProbeAt) < PROBE_EVERY_MS) return;

  const stamp = new Date(now).toISOString();
  const save = (patch: Partial<CloudState>) => putCloud(env, rec.alias, { ...state, lastProbeAt: stamp, ...patch });

  const blob = await env.USAGE.get(KV.token(rec.alias));
  if (!blob) return save({ hasToken: false, lastError: "token missing" });
  let token: string;
  try {
    token = await decryptToken(blob, env.TOKEN_ENC_KEY);
  } catch {
    return save({ lastError: "token unreadable" });
  }

  const reading = state.reading;
  const prev = reading && ms(reading.fetchedAt) > ms(rec.fetchedAt) ? reading : rec;
  const outcome = await probeAccount(token, env, now, prev, fetchImpl);

  if (outcome.kind === "invalid") return save({ tokenStatus: "invalid", lastError: "http-401" });
  if (outcome.kind === "failed") return save({ lastError: outcome.error });
  // Laptop-only fields always come from the laptop's record.
  const fresh: AccountRecord = {
    ...outcome.record,
    alias: rec.alias,
    email: rec.email,
    plan: rec.plan,
    loginExpiresAt: rec.loginExpiresAt,
  };
  return save({ reading: fresh, lastError: null, tokenStatus: "ok" });
}
