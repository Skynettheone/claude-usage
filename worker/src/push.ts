import { status } from "./auth";
import { forgetAlias, getLaptop } from "./store";
import { cleanAccount, isIso } from "./validate";
import { KV, type AccountRecord, type Env, type LaptopSnapshot, type PushBody } from "./types";

export const MAX_PUSH_BYTES = 256 * 1024;
export const MAX_ACCOUNTS = 50;

/** The clean push, or a string saying why it was refused. Never accepts an empty account list. */
export function validatePush(body: unknown): PushBody | string {
  if (typeof body !== "object" || body === null || Array.isArray(body)) return "body must be an object";
  const b = body as Record<string, unknown>;
  if (b.schemaVersion !== 1) return "schemaVersion must be 1";
  if (!isIso(b.fetchedAt)) return "fetchedAt must be ISO";
  if (!Array.isArray(b.accounts) || b.accounts.length === 0) return "accounts must be a non-empty list";
  if (b.accounts.length > MAX_ACCOUNTS) return "too many accounts";
  const accounts: AccountRecord[] = [];
  const seen = new Set<string>();
  for (const [i, raw] of b.accounts.entries()) {
    const acc = cleanAccount(raw, i);
    if (typeof acc === "string") return acc;
    if (seen.has(acc.alias)) return `duplicate alias ${acc.alias}`;
    seen.add(acc.alias);
    accounts.push(acc);
  }
  return { schemaVersion: 1, fetchedAt: b.fetchedAt, accounts };
}

export async function handlePush(req: Request, env: Env, now: number): Promise<Response> {
  const text = await req.text();
  if (text.length > MAX_PUSH_BYTES) return status(413, "push too large");
  let parsed: unknown;
  try {
    parsed = JSON.parse(text);
  } catch {
    return status(400, "body must be JSON");
  }
  const push = validatePush(parsed);
  if (typeof push === "string") return status(400, push);

  const previous = await getLaptop(env);
  const keep = new Set(push.accounts.map((a) => a.alias));
  const dropped = (previous?.accounts ?? []).map((a) => a.alias).filter((a) => !keep.has(a));
  await Promise.all(dropped.map((alias) => forgetAlias(env, alias)));

  const snap: LaptopSnapshot = { fetchedAt: push.fetchedAt, receivedAt: new Date(now).toISOString(), accounts: push.accounts };
  await env.USAGE.put(KV.laptop, JSON.stringify(snap));
  return status(204);
}
