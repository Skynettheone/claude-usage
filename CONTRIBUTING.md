# Contributing

Bug reports, ideas and pull requests are welcome. For anything large, open an issue first so we can agree on it before you build it.

## Rules

- cswap is read-only. The only cswap command the helper runs is `cswap list --json`.
- No tokens, keys, Worker addresses or file paths in logs, tests or anything sent to the phone.
- Tests and screenshots use made-up accounts, such as `alpha@example.com`.
- `PRIVACY.md` and the app's Privacy screen say the same things. Change them together.

## What you need

- **Laptop helper:** [uv](https://docs.astral.sh/uv/), which gets Python 3.12 by itself.
- **Worker:** Node.js 22.19 or newer. The tests need no Cloudflare account.
- **App:** JDK 21 and the Android SDK. Set `ANDROID_HOME`, or put `sdk.dir` in `android/local.properties`.

## Tests

| Part | In | Run |
|---|---|---|
| Laptop helper | `agent/` | `uv run pytest` |
| Worker | `worker/` | `npm ci`, `npm test`, `npm run typecheck` |
| App | `android/` | `.\gradlew :shared:jvmTest :androidApp:testDebugUnitTest` |

The app's tests also draw every screen to `android/shared/build/screens`, so you can look at a change without a phone.

To try a change on your phone, run `.\gradlew :androidApp:installRelease -PdebugSigned`. It can't replace an app from the releases page, because that one is signed with another key, so uninstall that first.
