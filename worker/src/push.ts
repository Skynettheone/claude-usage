import { status } from "./auth";
import type { Env } from "./types";
export async function handlePush(_req: Request, _env: Env, _now: number): Promise<Response> {
  return status(501);
}
