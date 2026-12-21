<h1 align="center">Claude Gauge</h1>
<p align="center"><b>Claude usage limits on your Android home screen.</b><br>5-hour, 7-day and Fable usage with reset times, for every Claude account you run with cswap, from any network, even with your laptop off.</p>
<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT license"></a>
  <img src="https://img.shields.io/badge/status-in_development-f2b01e" alt="Status: in development">
  <img src="https://img.shields.io/badge/Android-12%2B-238636" alt="Android 12 or later">
  <a href="https://github.com/realiti4/claude-swap"><img src="https://img.shields.io/badge/requires-cswap-d97757" alt="Requires cswap"></a>
</p>
<p align="center"><a href="#features">Features</a> · <a href="#requirements">Requirements</a> · <a href="#how-it-works">How it works</a> · <a href="#privacy-and-safety">Privacy</a> · <a href="#faq">FAQ</a> · <a href="#credits">Credits</a></p>

## About

**Claude Gauge** is an **Android home-screen widget and app** that shows how much of each
**Claude account's usage limits** you have used: the **5-hour limit**, the **7-day limit**
and the **Fable weekly limit**, each with the time it resets. It reads every account you
manage with **[cswap (claude-swap)](https://github.com/realiti4/claude-swap)**, the
multi-account switcher for **Claude Code**, so one glance tells you which account to use next.

A small helper on your laptop sends cswap's numbers to a free **Cloudflare Worker**, and the
phone reads them from there. It works on mobile data, any Wi-Fi or abroad, and when the laptop
is off the Worker checks each account itself.

> **Status:** in development. The design is final ([docs/design.md](docs/design.md)) and the
> build follows [docs/plan.md](docs/plan.md). Install steps land here with the first release.

## Features

- **Home-screen widget in three sizes.** Compact names the best account right now; medium gives
  each account a tile with its key number; large shows every limit of every account.
- **Every limit with its reset.** 5-hour, 7-day and Fable bars in green, amber and red, with
  when each one resets and how old the numbers are.
- **Works from any network.** No VPN, port forwarding or home network: the phone talks to your
  own Worker over HTTPS.
- **Keeps going with the laptop off.** After 25 quiet minutes, the Worker checks each account
  every 30 minutes with a 1-token request, Fable included.
- **Notifications that matter.** An account is usable again, a limit passes 90%, the 7-day
  limit is running out early, or a login expires within 3 days. Each can be switched off, with
  quiet hours.
- **Pace in the app.** Account pages mark where even usage would be on the 7-day and Fable bars,
  so you can see when you're ahead of pace.
- **Follows cswap.** Accounts you add to or remove from cswap appear on or leave the phone on
  their own.

## Requirements

| You need | Why |
|---|---|
| **[cswap (claude-swap)](https://github.com/realiti4/claude-swap)** on your laptop, with your Claude accounts added | Claude Gauge reads usage from `cswap list --json`. It only reads: it never changes cswap, its accounts or your Claude logins. |
| A free **Cloudflare** account | Hosts your own Worker, which relays the numbers and checks usage while the laptop is off. The free plan is enough. |
| **Python** with **[uv](https://docs.astral.sh/uv/)** | Installs the `usage-widget` laptop helper, the same way cswap is installed. |
| An **Android 12+** phone | Runs the app and widget, installed as an APK. Tuned for One UI on the Samsung Galaxy A72. |

## How it works

```
Laptop                         Your Cloudflare Worker               Android phone
cswap list --json ──push──▶   keeps the last snapshot   ◀──pull──  app, widget and
every 10 min                  probes accounts itself               notifications,
                              when the laptop is quiet             every 15 min
```

| Folder | What |
|---|---|
| `worker/` | Cloudflare Worker (TypeScript): stores laptop snapshots, probes accounts while the laptop is off, serves the phone |
| `agent/` | `usage-widget` laptop helper (Python): pushes cswap's usage, pairs the phone, manages cloud-backup tokens |
| `android/` | The app and widget (Kotlin Multiplatform, Compose Multiplatform, Jetpack Glance) |
| `docs/` | Design, design boards and the build plan |

## Privacy and safety

Your Claude logins never leave the laptop. The phone receives usage numbers only: never a
token, key or file path. The Worker's cloud checks use a separate `claude setup-token` per
account, which can only run inference; it's stored encrypted (AES-GCM) and removed when the
account leaves cswap. The phone holds a read-only key, and `usage-widget pair --rotate`
replaces it if the phone is lost. Nothing is sent anywhere except your own Worker.

## FAQ

<details>
<summary><b>How do I see my Claude usage limits on Android?</b></summary>

<br>

Add the Claude Gauge widget to your home screen. It shows each account's 5-hour, 7-day and
Fable usage and when each resets. The numbers come from cswap on your laptop, through your own
Cloudflare Worker.

</details>

<details>
<summary><b>Does it work when my laptop is off or asleep?</b></summary>

<br>

Yes. When the laptop hasn't sent anything for 25 minutes, the Worker checks each account
itself every 30 minutes, and the widget says "From cloud backup". Accounts without a cloud
token show their last laptop numbers with their age.

</details>

<details>
<summary><b>Do I need cswap?</b></summary>

<br>

Yes. Claude Gauge reads every account's usage from `cswap list --json`, so the accounts you
manage in cswap are the ones you see. It never changes cswap or your logins.

</details>

<details>
<summary><b>Does checking usage from the cloud use up my limits?</b></summary>

<br>

Barely. Each check is a 1-token request, like cswap's own, about 48 a day per account and only
while the laptop is off. On an account whose 5-hour window is idle, a check starts that window.

</details>

<details>
<summary><b>Is there an iPhone version or a Play Store release?</b></summary>

<br>

Not yet. Claude Gauge is an Android app installed from its APK.

</details>

## Credits

Claude Gauge is built on **[cswap (claude-swap)](https://github.com/realiti4/claude-swap)** by
**Onur Cetinkol** ([@realiti4](https://github.com/realiti4)), the multi-account switcher for
Claude Code. cswap tracks every account's usage; Claude Gauge puts it on your phone. The Worker's
1-token usage check and the weekly pace maths are ported from cswap's source under its MIT
License. If Claude Gauge is useful to you, give cswap a star too.

## Licence

MIT. See `LICENSE`. Code ported from cswap keeps its MIT notice in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Claude Gauge is a community project, not
affiliated with or endorsed by Anthropic. Claude is a trademark of Anthropic.
