<h1 align="center">Claude Usage</h1>
<p align="center"><b>Claude usage limits on your Android home screen.</b><br>5-hour, 7-day and Fable usage with reset times, for every Claude account you keep in cswap, from any network.</p>
<p align="center">
  <a href="https://github.com/Skynettheone/claude-usage/releases"><img src="https://img.shields.io/github/v/release/Skynettheone/claude-usage?color=2fb457" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT licence"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-238636" alt="Android 12 or later">
  <a href="https://github.com/realiti4/claude-swap"><img src="https://img.shields.io/badge/requires-cswap-d97757" alt="Requires cswap"></a>
</p>
<p align="center"><a href="#features">Features</a> · <a href="#requirements">Requirements</a> · <a href="#set-up">Set up</a> · <a href="#cloud-backup">Cloud backup</a> · <a href="#privacy-and-safety">Privacy</a> · <a href="#faq">FAQ</a> · <a href="docs/README.md">Docs</a> · <a href="#credits">Credits</a></p>

<p align="center"><img src=".github/preview.png" alt="The Usage, account and widget screens, with made-up accounts" width="860"></p>

## About

**Claude Usage** is an **Android home-screen widget and app** that shows how much of each
**Claude account's usage limits** you have used: the **5-hour limit**, the **7-day limit** and
the **Fable weekly limit**, each with the time it resets. It reads every account you manage with
**[cswap (claude-swap)](https://github.com/realiti4/claude-swap)**, the multi-account switcher
for **Claude Code**, so one glance tells you which account to use next.

A small helper on your laptop sends cswap's numbers to your own free **Cloudflare Worker**, and
the phone reads them from there. Nothing passes through anyone else's server.

## Features

- **A widget for any space.** One row names the best account right now. Bigger sizes add every
  account, then every limit. You choose its layout, opacity and accounts.
- **Every limit with its reset.** 5-hour, 7-day and Fable bars in green, amber and red, with how
  old the numbers are.
- **Works from any network.** Mobile data, any Wi-Fi or abroad, with no VPN or port forwarding.
- **Notifications that matter.** An account is usable again, a limit passes 90%, the 7-day limit
  is running out early, or a login expires within 3 days. Each can be turned off, and there are
  quiet hours.
- **Pace.** The app marks where even usage would be on weekly bars, so you can see when you're
  ahead of it.
- **Follows cswap.** Accounts you add to or remove from cswap appear on or leave the phone on
  their own.
- **Tells you about updates.** The app checks GitHub once a day and downloads the new version when you
  tap **Update**.
- **Optional cloud backup.** Your Worker can check accounts while the laptop is off. It's off by
  default, and [comes with a risk](#cloud-backup).

## Requirements

| You need | Why |
|---|---|
| A **Windows** laptop with **[cswap (claude-swap)](https://github.com/realiti4/claude-swap)** and your Claude accounts in it | The numbers come from `cswap list --json`. The helper only reads: it never changes cswap, its accounts or your Claude logins. |
| **[Git](https://git-scm.com/downloads/win)** | Gets the code and its updates. |
| **Python 3.12+** with **[uv](https://docs.astral.sh/uv/)** | Installs the `usage-widget` laptop helper. |
| **[Node.js](https://nodejs.org) 22.19+** | Puts the Worker in your Cloudflare account. |
| A free **[Cloudflare](https://dash.cloudflare.com/sign-up)** account | Hosts your own Worker. The free plan is enough. |
| An **Android 12+** phone | Runs the app and widget. Tested on a Samsung Galaxy A72 with One UI 6.1. |

## Set up

It takes about 15 minutes, once. Run everything in PowerShell on the laptop that has cswap. Do it
yourself: don't hand your keys or setup-tokens to an AI assistant or paste them into a chat.

**1. Get the code.**

```powershell
git clone https://github.com/Skynettheone/claude-usage.git
```

```powershell
cd claude-usage\worker
```

**2. Put the Worker in your Cloudflare account.** The second command opens your browser to sign in.

```powershell
npm ci
```

```powershell
npx wrangler login
```

```powershell
npx wrangler deploy
```

If PowerShell says that running scripts is disabled, type `npm.cmd` and `npx.cmd` instead of `npm` and
`npx`.

Copy the `https://claude-usage.<your-subdomain>.workers.dev` address it prints.

**3. Install the laptop helper**, then set it up with that address.

```powershell
uv tool install ..\agent
```

```powershell
usage-widget setup https://claude-usage.<your-subdomain>.workers.dev
```

If PowerShell can't find `usage-widget`, run `uv tool update-shell` and open a new window.

It makes your keys, stores them in Windows Credential Manager and schedules a push every 10 minutes.

**4. Give the Worker its keys.** Stay in the `worker` folder. The keys go straight from one program
to the other and are never shown.

```powershell
usage-widget secret laptop | npx wrangler secret put LAPTOP_KEY
```

```powershell
usage-widget secret phone | npx wrangler secret put PHONE_KEY
```

```powershell
usage-widget secret enc | npx wrangler secret put TOKEN_ENC_KEY
```

**5. Check it.** `push` prints nothing. `status` shows how it went and should list your accounts.

```powershell
usage-widget push
```

```powershell
usage-widget status
```

**6. Install the app.** On the phone, download the APK from the
[latest release](https://github.com/Skynettheone/claude-usage/releases/latest) and open it. Android
asks once to allow installs from your browser. On Samsung phones, Auto Blocker must be off while you
install.

**7. Pair the phone.** Show the code, then tap **Scan code** in the app:

```powershell
usage-widget pair
```

Then long-press the home screen and add the **Claude Usage** widget.

### Update

**The app** tells you when there's a new version. In **Settings**, open **About this app**, tap
**Update** and open the downloaded file. It stays paired.

**The laptop and the Worker** need updating when the release notes say so. Run these in the
`claude-usage` folder, one at a time, and stop if one fails:

```powershell
git pull --autostash
```

```powershell
uv tool install --reinstall .\agent
```

```powershell
cd worker
```

```powershell
npm ci
```

```powershell
npx wrangler deploy
```

### Remove

Uninstall the app, delete the Worker in the Cloudflare dashboard along with its KV namespace, then on
the laptop:

```powershell
schtasks /Delete /TN "usage-widget push" /F
```

```powershell
uv tool uninstall usage-widget
```

```powershell
Remove-Item -Recurse "$env:LOCALAPPDATA\usage-widget"
```

That last one deletes the settings and logs. For the three keys, open Credential Manager, then Windows
Credentials, and remove the entries that name `usage-widget`. If you used cloud backup, also revoke
each token in that account's settings on claude.ai.

## Cloud backup

Without it, the phone shows the laptop's last numbers and how old they are while the laptop is off.
With it, your Worker checks each account you gave a token every 30 minutes, once the laptop has been
quiet for 25.

> [!WARNING]
> **Use it at your own risk.** It uses your account's own Claude token from your Worker, outside
> Claude Code. [Anthropic says](https://code.claude.com/docs/en/legal-and-compliance) those tokens
> are for Claude Code and its own apps, and that it can enforce this without notice, which could mean
> a restricted account. Leave cloud backup off to avoid that.

To turn it on for an account, sign in to that account with `claude setup-token` and copy the token.
Then run this, answer `y`, and paste the token when it asks. `<alias>` is the account's name in the
app: its cswap alias, or its email if it has none. Put quotes around a name with a space or `#`.

```powershell
usage-widget token add <alias>
```

To turn it off, which deletes your Worker's copy of the token:

```powershell
usage-widget token remove <alias>
```

The token itself works for up to a year. When one stops working, the app's Cloud backup screen says so.
To cancel one sooner, revoke it in that account's settings on claude.ai.

Each check is one or two requests for one token each, so 48 to 96 a day per account if the laptop is
off all day. They introduce themselves as Claude Code, as cswap's own checks do.
On an account whose 5-hour window is idle, a check starts that window.

## How it works

```
Laptop                         Your Cloudflare Worker               Android phone
cswap list --json ──push──▶   keeps the last snapshot   ◀──pull──  app, widget and
every 10 min                                                       notifications,
                                                                   every 15 min
```

| Folder | What |
|---|---|
| [`agent/`](docs/laptop-helper.md) | `usage-widget` laptop helper (Python): sends cswap's usage, pairs the phone, manages cloud backup |
| [`worker/`](docs/worker.md) | Cloudflare Worker (TypeScript): keeps the last snapshot, serves the phone, runs cloud backup |
| `android/` | The app and widget (Kotlin Multiplatform, Compose Multiplatform, Jetpack Glance) |
| [`docs/`](docs/README.md) | More detail: every helper command, the Worker's routes and settings, timing and keys, releases |

## Privacy and safety

- **No server of ours.** No ads, analytics or tracking. The app gets your usage from your own Worker,
  and asks GitHub once a day for a new version, which you can turn off.
- **Your Claude logins never leave the laptop.** The phone gets usage numbers, account names, emails
  and plans, and never a token or a file path.
- **Keys stay put.** The laptop keeps them in Windows Credential Manager, and the phone encrypts its
  key, which can't change anything, with the Android Keystore.
- **Lost your phone?** Run `usage-widget pair --rotate`, then the command it prints, in the
  `worker` folder. The old phone works until you run that command.

The full [privacy policy](PRIVACY.md) says what is kept, where, and how to delete it. To report a
security problem, see [SECURITY.md](SECURITY.md).

## FAQ

<details>
<summary><b>How do I see my Claude usage limits on Android?</b></summary>

<br>

Add the Claude Usage widget to your home screen. It shows each account's 5-hour, 7-day and Fable
usage and when each resets. The numbers come from cswap on your laptop, through your own Cloudflare
Worker.

</details>

<details>
<summary><b>Does it work when my laptop is off or asleep?</b></summary>

<br>

It shows the last numbers and how old they are. Limits that should have reset since then say so.
[Cloud backup](#cloud-backup) can keep the numbers fresh, at your own risk.

</details>

<details>
<summary><b>Do I need cswap if I have only one Claude account?</b></summary>

<br>

Yes. The helper reads usage from `cswap list --json`, so cswap needs to have the account.

</details>

<details>
<summary><b>Does it work with a Mac or Linux laptop?</b></summary>

<br>

Not yet. The helper uses Windows Task Scheduler and Credential Manager. A port is a welcome
contribution.

</details>

<details>
<summary><b>Is there an iPhone version or a Play Store release?</b></summary>

<br>

Not yet. It's an Android app installed from its APK.

</details>

<details>
<summary><b>Why doesn't the icon match my One UI theme?</b></summary>

<br>

The icon supports Android's themed icons. Icon packs made in Samsung's Theme Park only include the
apps you had when you made them, so apply your pack again after installing.

</details>

<details>
<summary><b>How do I know the APK is genuine?</b></summary>

<br>

Every release is signed with the same key, and Android refuses an update signed with another. Its
certificate's SHA-256 fingerprint is:

```
53b5b2c16bfb3c5545267005defaf16f56a58b758593e0b70a1e77058570ba83
```

</details>

## Build it yourself

The app needs JDK 21 and the Android SDK. `-PdebugSigned` signs the build with
your debug key, so you can install it.

```powershell
cd android; .\gradlew :shared:jvmTest :androidApp:assembleRelease -PdebugSigned
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for the tests of each part, [CHANGELOG.md](CHANGELOG.md) for
what changed, and [Releasing](docs/releasing.md) for how a version gets published.

## Credits

Claude Usage is built on **[cswap (claude-swap)](https://github.com/realiti4/claude-swap)** by
**Onur Cetinkol** ([@realiti4](https://github.com/realiti4)), the multi-account switcher for Claude
Code. cswap tracks every account's usage; this app puts it on your phone. The Worker's one-token
check and the weekly pace maths are ported from cswap's source under its MIT licence. If this is
useful to you, give cswap a star too.

## Licence

MIT. See [LICENSE](LICENSE). Code ported from cswap and the bundled fonts keep their own licences, in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Claude Usage is an independent project, not
affiliated with or endorsed by Anthropic. Claude is a trademark of Anthropic.
