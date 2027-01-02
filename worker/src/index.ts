import { checkAuth, status } from "./auth";
import { handleUsage } from "./usage";
import { handlePush } from "./push";
import { handleTokenDelete, handleTokenPut } from "./tokens";
import { handleRefresh, handleWanted } from "./wanted";
import { runCron } from "./cron";
import type { Env } from "./types";

type Handler = (req: Request, env: Env, now: number, alias: string) => Promise<Response>;

interface Route {
  method: string;
  match: (path: string) => string | null; // alias or "" when matched, null when not
  role: "laptop" | "phone";
  handle: Handler;
}

const exact = (p: string) => (path: string) => (path === p ? "" : null);
const tokenPath = (path: string) => {
  const m = /^\/tokens\/([^/]+)$/.exec(path);
  if (!m) return null;
  try {
    return decodeURIComponent(m[1]!);
  } catch {
    return null; // e.g. /tokens/%
  }
};

const routes: Route[] = [
  { method: "POST", match: exact("/push"), role: "laptop", handle: (r, e, n) => handlePush(r, e, n) },
  { method: "PUT", match: tokenPath, role: "laptop", handle: (r, e, _n, a) => handleTokenPut(r, e, a) },
  { method: "DELETE", match: tokenPath, role: "laptop", handle: (_r, e, _n, a) => handleTokenDelete(e, a) },
  { method: "GET", match: exact("/usage"), role: "phone", handle: (_r, e, n) => handleUsage(e, n) },
  { method: "POST", match: exact("/refresh"), role: "phone", handle: (_r, e, n) => handleRefresh(e, n) },
  { method: "GET", match: exact("/wanted"), role: "laptop", handle: (_r, e, n) => handleWanted(e, n) },
];

export default {
  async fetch(req: Request, env: Env, _ctx: ExecutionContext): Promise<Response> {
    const path = new URL(req.url).pathname;
    for (const route of routes) {
      if (route.method !== req.method) continue;
      const alias = route.match(path);
      if (alias === null) continue;
      const denied = checkAuth(req, env, route.role);
      if (denied) return denied;
      try {
        return await route.handle(req, env, Date.now(), alias);
      } catch {
        return status(500, "internal error");
      }
    }
    return status(404, "not found");
  },

  async scheduled(_controller: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    ctx.waitUntil(runCron(env, Date.now()));
  },
} satisfies ExportedHandler<Env>;
