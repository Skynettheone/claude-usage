import { json } from "./auth";
import type { Env } from "./types";
export async function handleUsage(_env: Env, now: number): Promise<Response> {
  return json({ schemaVersion: 1, generatedAt: new Date(now).toISOString(), laptopLastSeen: null, accounts: [] });
}
