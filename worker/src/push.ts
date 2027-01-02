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

/** An alias can be given to another login. An email that is missing says nothing. */
const sameLogin = (a: AccountRecord, b: AccountRecord) =>
  !a.email || !b.email || a.email.toLowerCase() === b.email.toLowerCase();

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
  const current = new Map(push.accounts.map((a) => [a.alias, a]));
  const gone = (previous?.accounts ?? []).filter((old) => {
    const next = current.get(old.alias);
    return !next || !sameLogin(old, next);
  });
  await Promise.all(gone.map((a) => forgetAlias(env, a.alias)));

  const snap: LaptopSnapshot = { fetchedAt: push.fetchedAt, receivedAt: new Date(now).toISOString(), accounts: push.accounts };
  await env.USAGE.put(KV.laptop, JSON.stringify(snap));
  return status(204);
}
