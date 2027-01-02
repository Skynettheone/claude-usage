import { json } from "./auth";
import { getLaptop } from "./store";
import { KV, type Env } from "./types";

/** A request the laptop hasn't answered by now is dropped, so a push that keeps failing isn't tried every minute for ever. */
export const WANTED_FOR_MS = 5 * 60_000;
/** Taps this close together share one request, which saves KV writes. */
export const SHARE_MS = 30_000;

/** The time of the phone's request while it is still waiting for a push, else null. */
async function waiting(env: Env, now: number): Promise<number | null> {
  const [asked, laptop] = await Promise.all([env.USAGE.get(KV.wanted, { cacheTtl: 30 }), getLaptop(env)]);
  const at = asked ? Date.parse(asked) : Number.NaN;
  if (Number.isNaN(at) || now - at > WANTED_FOR_MS) return null;
  return laptop && Date.parse(laptop.receivedAt) > at ? null : at;
}

/** The phone asks the laptop to push now. Its numbers are in once `laptopLastSeen` is past `askedAt`. */
export async function handleRefresh(env: Env, now: number): Promise<Response> {
  const before = await waiting(env, now);
  if (before !== null && now - before < SHARE_MS) return json({ askedAt: new Date(before).toISOString() });
  const askedAt = new Date(now).toISOString();
  await env.USAGE.put(KV.wanted, askedAt);
  return json({ askedAt });
}

/** The laptop asks every minute whether the phone is waiting. */
export async function handleWanted(env: Env, now: number): Promise<Response> {
  return json({ wanted: (await waiting(env, now)) !== null });
}
