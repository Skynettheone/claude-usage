import { KV, type CloudState, type Env, type LaptopSnapshot } from "./types";

// Cached for the shortest time KV allows, so the phone sees a push soon.
export const getLaptop = (env: Env) => env.USAGE.get<LaptopSnapshot>(KV.laptop, { type: "json", cacheTtl: 30 });

export const getCloud = (env: Env, alias: string) => env.USAGE.get<CloudState>(KV.cloud(alias), "json");

export const putCloud = (env: Env, alias: string, state: CloudState) =>
  env.USAGE.put(KV.cloud(alias), JSON.stringify(state));

export const emptyCloud = (): CloudState => ({
  hasToken: false,
  reading: null,
  lastProbeAt: null,
  tokenStatus: "ok",
  lastError: null,
});

/** Removes everything the Worker keeps for an alias. */
export async function forgetAlias(env: Env, alias: string): Promise<void> {
  await Promise.all([env.USAGE.delete(KV.token(alias)), env.USAGE.delete(KV.cloud(alias))]);
}
