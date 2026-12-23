# usage-widget

The laptop helper for [Claude Usage](../README.md). Every 10 minutes it runs `cswap list --json`, keeps only the fields the phone needs, and pushes them to your Worker. It runs `cswap list --json` and nothing else from cswap. It never touches cswap's accounts or your Claude logins.

It must be installed on the **cswap laptop**, the one where cswap keeps your accounts.

## What it sends

For each account: alias, email, plan name, the 5-hour, 7-day and Fable limits with their reset times and weekly pace, when the login expires and when a full account can be used again. It never sends organization IDs, tokens, file paths or cswap's error text.

## Install

Needs Windows, Python 3.12 or newer, [uv](https://docs.astral.sh/uv/) and [cswap](https://github.com/realiti4/claude-swap) on the same laptop. From the repository root:

```powershell
uv tool install .\agent
```

## Set up

Do these yourself. Don't hand your keys or setup-tokens to an AI assistant or paste them into a chat.

**1. Deploy the Worker first** (see [worker/README.md](../worker/README.md)) and copy its `https://…workers.dev` URL.

**2. Run setup with that URL.**

```powershell
usage-widget setup https://claude-usage.<your-subdomain>.workers.dev
```

It makes three random keys, stores them in Windows Credential Manager under `usage-widget`, and adds a hidden scheduled task called `usage-widget push`. The task runs every 10 minutes, at logon and when the laptop wakes. Then it prints three commands.

**3. Give the Worker its keys.** In the `worker` folder, run the three commands setup printed:

```powershell
usage-widget secret laptop | npx wrangler secret put LAPTOP_KEY
```

```powershell
usage-widget secret phone | npx wrangler secret put PHONE_KEY
```

```powershell
usage-widget secret enc | npx wrangler secret put TOKEN_ENC_KEY
```

**4. Check it works.**

```powershell
usage-widget push
```

```powershell
usage-widget status
```

`status` should show a recent last push, `Reachable: yes` and your accounts under `GET /usage`.

**5. Turn on cloud backup (optional, at your own risk).** It keeps the numbers fresh while the laptop is off, but it uses an account's Claude token outside Claude Code, which Anthropic says isn't allowed and could get the account restricted. [Read about the risk](../README.md#cloud-backup) first. For each account, sign in to it and run `claude setup-token`. Then, on the cswap laptop, run this, answer `y`, and paste the token when asked. `<alias>` is the account's name in the app: its cswap alias, or its email if it has none. Put quotes around a name with a space or `#`. The token is hidden as you paste it and is never saved on the laptop.

```powershell
usage-widget token add <alias>
```

Setup-tokens last about a year. When one stops working, the app's Cloud backup screen says so. To stop cloud backup for an account:

```powershell
usage-widget token remove <alias>
```

**6. Pair the phone.** Show the QR code and scan it from the app:

```powershell
usage-widget pair
```

If the phone is lost, make a new phone key, set it on the Worker with the command this prints, run in the `worker` folder, and scan again. The old phone works until then:

```powershell
usage-widget pair --rotate
```

## Commands

| Command | What it does |
|---|---|
| `usage-widget setup [url] [--new-keys]` | Saves the Worker URL (asks for it if left out), makes any missing keys (all three with `--new-keys`) and schedules the push. |
| `usage-widget push` | Pushes once. The scheduled task runs this. |
| `usage-widget status` | Shows the last push, any error, whether the Worker answers, and each account's cloud backup state. |
| `usage-widget secret <laptop\|phone\|enc>` | Prints one key and nothing else, for piping into `wrangler secret put`. |
| `usage-widget token add <alias>` | Explains the risk, asks you to agree, then uploads a setup-token for that alias, encrypted on the Worker. |
| `usage-widget token remove <alias>` | Deletes that alias's token and cloud state from the Worker. |
| `usage-widget pair [--rotate]` | Shows the pairing QR code. `--rotate` replaces the phone key first. |
| `usage-widget --version` | Shows which version is installed. |

To pause pushes, for example to test cloud backup:

```powershell
schtasks /Change /TN "usage-widget push" /DISABLE
```

```powershell
schtasks /Change /TN "usage-widget push" /ENABLE
```

## Files

The keys are in Windows Credential Manager. Everything else lives in `%LOCALAPPDATA%\usage-widget\`: `config.json` (the Worker URL only), `status.json` (the last push) and `logs\agent.log` (1 MB, three old copies kept). Logs replace keys, tokens and file paths with `[redacted]` and `[path]`.

## Develop

```powershell
cd agent
```

```powershell
uv run pytest
```

The tests use made-up accounts, an in-memory keyring and fake HTTP. They never run cswap or call a real Worker.
