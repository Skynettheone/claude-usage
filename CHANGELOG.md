# Changelog

Versions follow [semantic versioning](https://semver.org). The app and the laptop helper share one version number, and the Worker is updated with them.

## 1.2.0, 2 January 2027

- Refresh, in the app or on the widget, now also asks the laptop for new numbers. The last ones show at once, and the new ones follow in a minute or two while the laptop is on.
- An account you add, remove, rename or replace in cswap is sent within a minute, instead of with the next 10-minute push. The phone shows it at its next refresh.
- When a name in cswap moves to another login, the Worker forgets the old login's cloud backup token and numbers. Before, they stayed under the new one.

Update the laptop helper, then run `usage-widget setup` again so its scheduled task changes. The Worker and the app need updating too.

## 1.1.1, 23 December 2026

The same app as 1.1.0, published again because the project moved to a new repository.

The laptop helper and the Worker don't need updating.

## 1.1.0, 23 December 2026

- The app checks GitHub for a new version once a day, tells you once, and downloads it when you tap Update in About. You can turn the daily check off there.

The laptop helper and the Worker don't need updating.

## 1.0.0, 23 December 2026

The first release.

- Android app with usage, alerts, an account page with history, and settings.
- Home-screen widget that fits any size, with its own look, layout and accounts.
- Notifications for limits, pace and expiring logins, with quiet hours.
- `usage-widget` laptop helper for Windows, reading from cswap.
- Cloudflare Worker you host yourself, with optional cloud backup.
