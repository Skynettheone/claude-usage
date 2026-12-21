# Claude Gauge Worker

The Cloudflare Worker that sits between the laptop agent and the phone. It runs on the free plan.

| Route | Who calls it | What it does |
|---|---|---|
| `POST /push` | Laptop agent, every 10 min | Saves the latest `cswap list --json` reading. Aliases missing from the push lose their token and cloud state. |
| `PUT /tokens/<alias>` | `usage-widget token add` | Stores that alias's setup-token, encrypted with AES-GCM. |
| `DELETE /tokens/<alias>` | `usage-widget token remove` | Deletes the token and the cloud state for that alias. |
| `GET /usage` | Phone | Returns the merged usage for every account. Tokens, errors and paths are never included. |
| Cron, every 5 min | Cloudflare | Exits after one KV read while the laptop is pushing. Once the laptop has been quiet for 25 min, probes each alias with a working token, at most once every 30 min. |

The laptop key protects `/push` and `/tokens`, and the phone key protects `/usage`. After 10 failed keys from one IP, that IP is blocked for 15 minutes.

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

## Deploy (owner only)

Run these yourself in this folder (`worker/`). Claude never runs them and never sees your Cloudflare login or the key values.

**1. Log in to Cloudflare.** This opens your browser.

```powershell
npx wrangler login
```

**2. Create the KV namespace.**

```powershell
npx wrangler kv namespace create USAGE
```

It prints an `id`. Paste it into `wrangler.jsonc` in place of `REPLACE_WITH_KV_NAMESPACE_ID`.

**3. Deploy.**

```powershell
npx wrangler deploy
```

Note the `https://claude-gauge.<your-subdomain>.workers.dev` URL it prints. `usage-widget setup` asks for it.

**4. Set the three secrets.** `usage-widget setup` on the cswap laptop creates the keys and prints these three commands. Run them in this folder on that laptop. Each one pipes a key from Windows Credential Manager straight into Cloudflare, so the key never shows on screen or in your shell history.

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

## Probe models

`PROBE_MODEL` and `FABLE_PROBE_MODEL` in `wrangler.jsonc` name the models the cloud probe asks for one output token. If a model is retired, the Cloud backup screen shows `http-404 (probe model retired?)`. To fix it, change the name in `wrangler.jsonc` and run `npx wrangler deploy` again.
