# Laptop helper

`usage-widget` runs `cswap list --json` every 10 minutes, keeps only the fields the phone needs, and pushes them to your Worker. It runs nothing else from cswap, and never changes cswap's accounts or your Claude logins. The scheduled task looks every minute whether cswap's own account list (`.claude-swap-backup\sequence.json` in your user folder, which holds no logins) has changed, and asks your Worker whether someone tapped refresh on the phone. It pushes at once if so. To install it, follow [Set up](../README.md#set-up).

## What it sends

For each account: alias, email, plan name, the 5-hour, 7-day and Fable limits with their reset times and weekly pace, when the login expires and when a full account can be used again. It never sends organization IDs, tokens, file paths or cswap's error text.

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

The keys are in Windows Credential Manager. Everything else lives in `%LOCALAPPDATA%\usage-widget\`: `config.json` (the Worker URL only), `status.json` (the last push, and a fingerprint of the account list) and `logs\agent.log` (1 MB, three old copies kept). Logs replace keys, tokens and file paths with `[redacted]` and `[path]`.
