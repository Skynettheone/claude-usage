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
| The laptop pushes | Every 10 minutes, and within a minute of an account being added, removed or changed in cswap |
| The phone refreshes | Every 15 minutes, when you open the app, and when you tap refresh |
| The app looks for a new version | Once a day, and when you tap **Check for updates** |
| Cloud backup checks an account | Every 30 minutes, once the laptop has been quiet for 25, and only for accounts with a token |

Refreshing by hand gets the numbers at once, and the next 15 minutes count from there. The phone shows
the laptop's last push, so the numbers can be up to 10 minutes older than the refresh. The app and
widget say how old they are.

## Who can do what

There are three keys, all made on the laptop. The **laptop key** can push numbers and manage cloud
backup. The **phone key** can only read. The **encryption key** protects cloud backup tokens on the
Worker. What each part keeps is in the [privacy policy](../PRIVACY.md).
