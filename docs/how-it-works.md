# How it works

```
Laptop                         Your Cloudflare Worker               Android phone
cswap list --json ──push──▶   keeps the last snapshot   ◀──pull──  app, widget and
every 10 min                                                       notifications,
                                                                   every 15 min
```

## The three parts

| Folder | What | More |
|---|---|---|
| `agent/` | `usage-widget`, the laptop helper (Python) | [Laptop helper](laptop-helper.md) |
| `worker/` | The Cloudflare Worker (TypeScript) | [Worker](worker.md) |
| `android/shared/` | The app's screens, rules and data (Kotlin and Compose Multiplatform) | |
| `android/androidApp/` | What needs Android itself: the widget (Jetpack Glance), notifications, camera and background refresh | |

## When things happen

| What | When |
|---|---|
| The laptop pushes | Every 10 minutes, and within a minute of an account being added, removed or changed in cswap, or of a tap on refresh on the phone |
| The phone refreshes | Every 15 minutes, when you open the app, and when you tap refresh |
| The app looks for a new version | Once a day, and when you tap **Check for updates** |
| Cloud backup checks an account | Every 30 minutes, once the laptop has been quiet for 25, and only for accounts with a token |

Refreshing by hand, in the app or on the widget, shows the laptop's last push at once and asks the laptop
for a new one. The laptop looks for that request every minute, so its numbers follow in a minute or two.
Other refreshes show the last push, which can be up to 10 minutes old. The app and
widget say how old they are.

## Who can do what

There are three keys, all made on the laptop. The **laptop key** can push numbers and manage cloud
backup. The **phone key** can read the numbers and ask the laptop for new ones. The **encryption key** protects cloud backup tokens on the
Worker. What each part keeps is in the [privacy policy](../PRIVACY.md).
