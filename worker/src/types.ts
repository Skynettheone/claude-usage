export interface Env {
  USAGE: KVNamespace;
  LAPTOP_KEY: string;
  PHONE_KEY: string;
  TOKEN_ENC_KEY: string;
  PROBE_MODEL: string;
  FABLE_PROBE_MODEL: string;
}

declare global {
  namespace Cloudflare {
    interface Env {
      USAGE: KVNamespace;
      LAPTOP_KEY: string;
      PHONE_KEY: string;
      TOKEN_ENC_KEY: string;
      PROBE_MODEL: string;
      FABLE_PROBE_MODEL: string;
    }
  }
}

/** One usage window. `pct` is 0–100; times are ISO strings. Pace fields only on 7-day and Fable. */
export interface Limit {
  pct: number;
  resetsAt: string | null;
  expectedPct?: number;
  projectedExhaustionAt?: string | null;
  willLastToReset?: boolean;
}

export interface Limits {
  fiveHour: Limit | null;
  sevenDay: Limit | null;
  fable: Limit | null;
}

export interface AccountRecord {
  alias: string;
  email: string;
  plan: string | null;
  fetchedAt: string | null;
  loginExpiresAt: string | null;
  usableAt: string | null;
  limits: Limits;
}

export interface PushBody {
  schemaVersion: 1;
  fetchedAt: string;
  accounts: AccountRecord[];
}

/** KV `laptop`. */
export interface LaptopSnapshot {
  fetchedAt: string;
  receivedAt: string;
  accounts: AccountRecord[];
}

/** KV `cloud:<alias>`. */
export interface CloudState {
  hasToken: boolean;
  reading: AccountRecord | null;
  lastProbeAt: string | null;
  tokenStatus: "ok" | "invalid";
  lastError: string | null;
}

export type CloudBackup = "ready" | "none" | "token invalid";

export interface UsageAccount extends AccountRecord {
  source: "laptop" | "cloud";
  cloudBackup: CloudBackup;
}

export interface UsageResponse {
  schemaVersion: 1;
  generatedAt: string;
  laptopLastSeen: string | null;
  accounts: UsageAccount[];
}

export const KV = {
  laptop: "laptop",
  cloud: (alias: string) => `cloud:${alias}`,
  token: (alias: string) => `token:${alias}`,
  fail: (ip: string) => `fail:${ip}`,
} as const;
