import { json } from "./auth";
import { mergeUsage } from "./merge";
import { getCloud, getLaptop } from "./store";
import type { CloudState, Env } from "./types";

export async function handleUsage(env: Env, now: number): Promise<Response> {
  const laptop = await getLaptop(env);
  const clouds: Record<string, CloudState> = {};
  await Promise.all(
    (laptop?.accounts ?? []).map(async ({ alias }) => {
      const state = await getCloud(env, alias);
      if (state) clouds[alias] = state;
    }),
  );
  return json(mergeUsage(laptop, clouds, now));
}
