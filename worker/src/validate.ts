import type { AccountRecord, Limit, Limits } from "./types";

// Builds contract-shaped values from untrusted JSON, keeping only known fields.
// Each function returns the clean value, or a string describing what is wrong.

type Obj = Record<string, unknown>;
const isObj = (v: unknown): v is Obj => typeof v === "object" && v !== null && !Array.isArray(v);

export const isIso = (v: unknown): v is string => typeof v === "string" && v.length <= 40 && !Number.isNaN(Date.parse(v));

const isoOrNull = (v: unknown): string | null | undefined => (v == null ? null : isIso(v) ? v : undefined);

const str = (v: unknown, max: number): string | undefined => (typeof v === "string" && v.length <= max ? v : undefined);

export function cleanLimit(v: unknown, name: string): Limit | null | string {
  if (v == null) return null;
  if (!isObj(v)) return `${name} must be an object or null`;
  const pct = v.pct;
  if (typeof pct !== "number" || !Number.isFinite(pct) || pct < 0 || pct > 100) return `${name}.pct must be 0–100`;
  const resetsAt = isoOrNull(v.resetsAt);
  if (resetsAt === undefined) return `${name}.resetsAt must be ISO or null`;
  const out: Limit = { pct, resetsAt };
  if (typeof v.expectedPct === "number" && Number.isFinite(v.expectedPct)) out.expectedPct = v.expectedPct;
  if ("projectedExhaustionAt" in v) {
    const p = isoOrNull(v.projectedExhaustionAt);
    if (p !== undefined) out.projectedExhaustionAt = p;
  }
  if (typeof v.willLastToReset === "boolean") out.willLastToReset = v.willLastToReset;
  return out;
}

export function cleanAccount(v: unknown, i: number): AccountRecord | string {
  const at = `accounts[${i}]`;
  if (!isObj(v)) return `${at} must be an object`;
  const alias = str(v.alias, 64);
  if (!alias || !alias.trim() || /[\u0000-\u001f\u007f]/.test(alias)) return `${at}.alias is missing or has control characters`;
  const email = str(v.email, 254);
  if (email === undefined) return `${at}.email must be a string`;
  const plan = v.plan == null ? null : str(v.plan, 64);
  if (plan === undefined) return `${at}.plan must be a string or null`;
  const fetchedAt = isoOrNull(v.fetchedAt);
  const loginExpiresAt = isoOrNull(v.loginExpiresAt);
  const usableAt = isoOrNull(v.usableAt);
  if (fetchedAt === undefined || loginExpiresAt === undefined || usableAt === undefined) return `${at} has a bad timestamp`;
  if (!isObj(v.limits)) return `${at}.limits must be an object`;
  const limits: Partial<Limits> = {};
  for (const k of ["fiveHour", "sevenDay", "fable"] as const) {
    const l = cleanLimit(v.limits[k], `${at}.limits.${k}`);
    if (typeof l === "string") return l;
    limits[k] = l;
  }
  return { alias, email, plan, fetchedAt, loginExpiresAt, usableAt, limits: limits as Limits };
}
