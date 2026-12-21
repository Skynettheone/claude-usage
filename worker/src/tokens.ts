import { status } from "./auth";
import { encryptToken } from "./crypto";
import { emptyCloud, forgetAlias, getCloud, getLaptop, putCloud } from "./store";
import { KV, type Env } from "./types";

export async function handleTokenPut(req: Request, env: Env, alias: string): Promise<Response> {
  let token: unknown;
  try {
    token = ((await req.json()) as { token?: unknown } | null)?.token;
  } catch {
    return status(400, "body must be JSON {token}");
  }
  if (typeof token !== "string" || token.trim() === "") return status(400, "token is required");

  const laptop = await getLaptop(env);
  if (!laptop?.accounts.some((a) => a.alias === alias)) return status(404, "unknown alias");

  await env.USAGE.put(KV.token(alias), await encryptToken(token.trim(), env.TOKEN_ENC_KEY));
  const prev = (await getCloud(env, alias)) ?? emptyCloud();
  // A new token clears the invalid mark and makes the next cron probe at once.
  await putCloud(env, alias, { ...prev, hasToken: true, tokenStatus: "ok", lastError: null, lastProbeAt: null });
  return status(204);
}

export async function handleTokenDelete(env: Env, alias: string): Promise<Response> {
  await forgetAlias(env, alias);
  return status(204);
}
