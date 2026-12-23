# Releasing

The app and the laptop helper share one version number. A release publishes itself once its version
reaches `main`.

## Make a release

Every change people would notice goes under `## Unreleased` in [CHANGELOG.md](../CHANGELOG.md), in the
same commit as the change. End them with a line that says whether the laptop helper or the Worker needs
updating too, because the app sends people there. When it's time to release, run this in the repo's folder with the new number:

```powershell
python scripts/release.py 1.1.0
```

It moves the unreleased changes under the new version with today's date, and sets the version in the
app and the laptop helper. Look at the result, commit it as `chore(release): 1.1.0` and push.

GitHub then runs every test. If they pass and that version has no release yet, it builds the app, signs
it, checks the signature and publishes `v1.1.0` with the APK and its part of the changelog.

Phones with the app learn about it within a day. They download `claude-usage-<version>.apk` from the
release, so the file has to keep that name.

**Which number?** Fixes only: `1.0.1`. Something new: `1.1.0`. People have to set something up again:
`2.0.0`.

## The signing key

Android accepts an update only if it's signed with the same key as the installed app, so the key can
never be replaced. Keep a backup of the key file and its password somewhere safe.

GitHub signs with two repository secrets, which only the owner sets:

| Secret | What |
|---|---|
| `RELEASE_KEY` | The key file, as base64 |
| `RELEASE_KEY_PASSWORD` | Its password |

Without them the tests still run, and the release step says it was skipped. Pull requests from forks
never get them. To try again without a new commit, run the **Checks** workflow from the Actions tab.
