import { status } from "./auth";
import type { Env } from "./types";
export async function handleTokenPut(_req: Request, _env: Env, _alias: string): Promise<Response> {
  return status(501);
}
export async function handleTokenDelete(_env: Env, _alias: string): Promise<Response> {
  return status(501);
}
