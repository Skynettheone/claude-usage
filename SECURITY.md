# Security

Please report a security problem privately, through [Report a vulnerability](https://github.com/Skynettheone/claude-usage/security/advisories/new) on GitHub, and not in a public issue. Say what you found, how to repeat it and which version you used. Never include a real key, setup-token or Worker address.

Only the latest release gets fixes.

## If a key or phone is lost

- **Phone key:** `usage-widget pair --rotate`, then, in the `worker` folder, the command it prints. The old phone works until you run that command.
- **All keys:** `usage-widget setup --new-keys`, then, in the `worker` folder, the three commands it prints. Pair the phone again, and add any cloud backup tokens again.
- **A Claude setup-token:** revoke it in that account's settings on claude.ai, because it works for up to a year. `usage-widget token remove <alias>` only deletes your Worker's copy.
