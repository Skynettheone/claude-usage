# Claude Usage Worker

The Cloudflare Worker that sits between the laptop agent and the phone. It runs on the free plan.

| Route | Who calls it | What it does |
|---|---|---|
| `POST /push` | Laptop agent, every 10 min | Saves the latest `cswap list --json` reading. Aliases missing from the push lose their token and cloud state. |
| `PUT /tokens/<alias>` | `usage-widget token add` | Stores that alias's setup-token, encrypted with AES-GCM. |
| `DELETE /tokens/<alias>` | `usage-widget token remove` | Deletes the token and the cloud state for that alias. |
| `GET /usage` | Phone | Returns the merged usage for every account. Tokens, errors and paths are never included. |
| Cron, every 5 min | Cloudflare | Exits after one KV read while the laptop is pushing. With [cloud backup](../README.md#cloud-backup) on and the laptop quiet for 25 min, probes each alias that has a token, at most once every 30 min. Without tokens it never contacts Anthropic. |

The laptop key protects `/push` and `/tokens`, and the phone key protects `/usage`. Each is 256 random bits. Wrong keys get `401` and nothing about them is stored.

## Develop

```powershell
npm ci
```

```powershell
npm test
```

```powershell
npm run typecheck
```

The tests run inside the Workers runtime and use only made-up accounts and test keys.

## Deploy

Needs Node.js 22.19 or newer. Run these in this folder (`worker/`), after `npm ci`.

**1. Log in to Cloudflare.** This opens your browser.

```powershell
npx wrangler login
```

**2. Deploy.** The first time, this also creates the KV namespace and adds its `id` to `wrangler.jsonc`.

```powershell
npx wrangler deploy
```

Note the `https://claude-usage.<your-subdomain>.workers.dev` URL it prints. `usage-widget setup` asks for it.

**3. Set the three secrets.** `usage-widget setup` on the cswap laptop creates the keys and prints these three commands. Run them in this folder on that laptop. Each one pipes a key from Windows Credential Manager straight into Cloudflare, so the key never shows on screen or in your shell history.

```powershell
usage-widget secret laptop | npx wrangler secret put LAPTOP_KEY
```

```powershell
usage-widget secret phone | npx wrangler secret put PHONE_KEY
```

```powershell
usage-widget secret enc | npx wrangler secret put TOKEN_ENC_KEY
```

Until `LAPTOP_KEY` and `PHONE_KEY` are set, every request gets `401`. Token uploads also need `TOKEN_ENC_KEY`.

To keep your own name and `id` out of `wrangler.jsonc`, copy it to `wrangler.local.jsonc`, which git ignores, and add `-c wrangler.local.jsonc` to every `wrangler deploy` and `wrangler secret put` command, including the ones `usage-widget` prints.

## Probe models

`PROBE_MODEL` and `FABLE_PROBE_MODEL` in `wrangler.jsonc` name the models the cloud probe asks for one output token. If `PROBE_MODEL` is retired, cloud readings stop while the app still says Ready, and that alias's cloud entry in KV has `http-404 (probe model retired?)` as its `lastError`. If `FABLE_PROBE_MODEL` is retired, only the Fable reading stops changing. To fix it, change the name in `wrangler.jsonc` and run `npx wrangler deploy` again.
