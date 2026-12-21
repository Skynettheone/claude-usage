import { env } from "cloudflare:workers";
import { createExecutionContext, waitOnExecutionContext } from "cloudflare:test";
import worker from "../src/index";

export const LAPTOP = "test-laptop-key";
export const PHONE = "test-phone-key";

export async function call(
  path: string,
  init: { method?: string; key?: string; body?: unknown; ip?: string } = {},
): Promise<Response> {
  const headers = new Headers({ "CF-Connecting-IP": init.ip ?? "203.0.113.7" });
  if (init.key) headers.set("Authorization", `Bearer ${init.key}`);
  let body: string | undefined;
  if (init.body !== undefined) {
    body = typeof init.body === "string" ? init.body : JSON.stringify(init.body);
    headers.set("content-type", "application/json");
  }
  const req = new Request(`https://claude-gauge.example.workers.dev${path}`, {
    method: init.method ?? "GET",
    headers,
    body,
  });
  const ctx = createExecutionContext();
  const res = await worker.fetch(req, env, ctx);
  await waitOnExecutionContext(ctx);
  return res;
}
