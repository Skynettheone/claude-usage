# Worker

The Cloudflare Worker sits between the laptop and the phone. It runs on Cloudflare's free plan, in your own account. To deploy it, follow [Set up](../README.md#set-up).

## Routes

| Route | Who calls it | What it does |
|---|---|---|
| `POST /push` | Laptop agent, every 10 min and when accounts change | Saves the latest `cswap list --json` reading. Aliases that are missing from the push, or now have another email, lose their token and cloud state. |
| `PUT /tokens/<alias>` | `usage-widget token add` | Stores that alias's setup-token, encrypted with AES-GCM. |
| `DELETE /tokens/<alias>` | `usage-widget token remove` | Deletes the token and the cloud state for that alias. |
| `GET /usage` | Phone | Returns the merged usage for every account. Tokens, errors and paths are never included. |
| `POST /refresh` | Phone, on a tap on refresh | Notes that the phone wants new numbers, for 5 minutes or until the next push. |
| `GET /wanted` | Laptop agent, every minute | Says whether the phone is waiting for new numbers. |
| Cron, every 5 min | Cloudflare | Exits after one KV read while the laptop is pushing. With [cloud backup](../README.md#cloud-backup) on and the laptop quiet for 25 min, probes each alias that has a token, at most once every 30 min. Without tokens it never contacts Anthropic. |

The laptop key protects `/push`, `/tokens` and `/wanted`, and the phone key protects `/usage` and `/refresh`. Each is 256 random bits. Wrong keys get `401` and nothing about them is stored.

Until `LAPTOP_KEY` and `PHONE_KEY` are set, every request gets `401`. Token uploads also need `TOKEN_ENC_KEY`.

## Your own settings

The first `npx wrangler deploy` makes the KV namespace and adds its `id` to `wrangler.jsonc`.

To keep your own name and `id` out of `wrangler.jsonc`, copy it to `wrangler.local.jsonc`, which git ignores, and add `-c wrangler.local.jsonc` to every `wrangler deploy` and `wrangler secret put` command, including the ones `usage-widget` prints.

## Probe models

`PROBE_MODEL` and `FABLE_PROBE_MODEL` in `wrangler.jsonc` name the models the cloud probe asks for one output token. If `PROBE_MODEL` is retired, cloud readings stop while the app still says Ready, and that alias's cloud entry in KV has `http-404 (probe model retired?)` as its `lastError`. If `FABLE_PROBE_MODEL` is retired, only the Fable reading stops changing. To fix it, change the name in `wrangler.jsonc` and run `npx wrangler deploy` again.
