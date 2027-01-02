# Privacy policy

For the Claude Usage app, its laptop helper and its Cloudflare Worker. In effect from 23 December 2026.

Claude Usage has no server of its own, no accounts, no ads, no analytics and no tracking. You run every part of it. The people who make it receive nothing from it.

## What is kept, and where

**On your phone**

- Your Worker's address and a key that can read your usage and ask the laptop for new numbers, encrypted with a key in the Android Keystore.
- The latest usage numbers, with each account's name, email, plan and login expiry.
- Alerts, 8 days of usage history and your settings. Alerts older than 14 days are dropped when a new one arrives.
- The newest version of the app that GitHub named, and when it was checked.
- An activity log of the last 300 things the app did. It holds account names, never your address or key.

None of it is included in Android backups or moved to a new phone.

**In your own Cloudflare account**

- The last snapshot the laptop sent: each account's name in cswap, email, plan, limits, reset times and login expiry.
- If you turn on cloud backup, each account's Claude setup-token, encrypted with AES-GCM, and the last readings made with it.
- Request logs for your Worker, which its settings turn on. The address of a request to add or remove a cloud backup token includes the account's name in cswap. They fall under [Cloudflare's privacy policy](https://www.cloudflare.com/privacypolicy/).

**On your laptop**

- The Worker's address, the time and result of the last push, and a small log with keys, tokens and file paths removed.
- Three keys, in Windows Credential Manager.

Your Claude logins, conversations, code and files are never read or sent.

## Who it talks to

- **The app** gets your usage from your Worker, over HTTPS. Nothing about you or your accounts goes anywhere else.
- **The app also asks GitHub** once a day, and when you tap Check for updates, which version of the app is the newest. Like any website, GitHub sees your phone's internet address. The request holds nothing else about you, your accounts or your Worker. To stop the daily check, turn off **Check every day** in About. Updates and links open in your browser when you tap them. [GitHub's privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) applies to all of this.
- **The laptop helper** talks only to your Worker. Every 10 minutes it also runs `cswap list --json`, and cswap gets your usage from Anthropic with the logins it already has. Every minute it checks cswap's account list on the laptop for changes, which holds names, emails and organizations but no logins, and asks your Worker whether you tapped refresh on the phone.
- **Your Worker** talks to Anthropic only if you turn on cloud backup. While the laptop is off, it then sends one or two one-token requests per account every 30 minutes, with that account's token, to read its limits. The requests introduce themselves as Claude Code, and [Anthropic's privacy policy](https://www.anthropic.com/legal/privacy) applies.

## Permissions on the phone

| Permission | Why |
|---|---|
| Internet and network state | To get the numbers from your Worker, to check GitHub for a new version, and to know when there is no connection |
| Camera | To scan the pairing code. No picture is saved or sent, and you can type the code instead |
| Notifications | To tell you about your limits and new versions of the app |
| Ignore battery optimisations | To keep the widget current while the app is closed, only if you allow it |
| Start at boot, stay awake and foreground service | Added by Android's own WorkManager, which runs the refresh every 15 minutes |

## Deleting it

- **Phone:** choose Disconnect this phone in Settings, which leaves only your notification, update and widget look settings and the newest app version it knows of, or uninstall the app to delete everything.
- **A cloud backup token:** `usage-widget token remove <alias>` deletes it and its last cloud reading from your Worker. The token itself works until you revoke it in that account's settings on claude.ai.
- **An account:** remove it from cswap. The next push deletes everything your Worker holds for it. Renaming it in cswap also deletes its token. Once cswap has no accounts, nothing is pushed, so delete the Worker instead.
- **Everything in the cloud:** delete the Worker and its KV namespace in the Cloudflare dashboard.
- **Laptop:** follow [Remove](README.md#remove) in the README.

## Changes and questions

Changes to this policy are listed here with their date, and in the [changelog](CHANGELOG.md). For questions, [open an issue](https://github.com/Skynettheone/claude-usage/issues). Issues are public, so leave out anything private.

- 23 December 2026, app version 1.1.0: the app can check GitHub for a new version.
- 23 December 2026: first version.
