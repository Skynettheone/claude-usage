# usage-widget

The laptop helper for [Claude Usage](https://github.com/Skynettheone/claude-usage). Every 10 minutes it runs `cswap list --json`, keeps only the fields the phone needs, and pushes them to your Worker.

- [Set up](https://github.com/Skynettheone/claude-usage/blob/main/README.md#set-up)
- [Commands, what it sends and its files](https://github.com/Skynettheone/claude-usage/blob/main/docs/laptop-helper.md)

## Develop

```powershell
uv run pytest
```

The tests use made-up accounts, an in-memory keyring and fake HTTP. They never run cswap or call a real Worker.
