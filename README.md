# Claude usage widget

Android home-screen widget and app showing Claude usage (5h, 7d, Fable) for every cswap account, from any network, even with the laptop off.

| Folder | What | Built in |
|---|---|---|
| `worker/` | Cloudflare Worker: stores laptop snapshots, probes when the laptop is quiet, serves the phone | Phase 1 (TypeScript, Wrangler, Vitest) |
| `agent/` | `usage-widget` laptop helper: pushes `cswap list --json`, pairing, tokens | Phase 2 (Python, uv) |
| `android/` | Kotlin, Compose and Glance app + widget for the Galaxy A72 | Phases 4–7 |
| `docs/` | Locked design (`design.md`), handover page, design boards (`design/*.dc.html`) | — |

Start with [docs/design.md](docs/design.md). Visual design: https://claude.ai/artifact/Pgm3jL3dEZrs3J7ExhkFy8 · Handover: https://claude.ai/artifact/2MVkvcHCe8AirDrxW8y88n
