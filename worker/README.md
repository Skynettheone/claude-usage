# Claude Usage Worker

The Cloudflare Worker between the laptop helper and the phone.

- [Set up](../README.md#set-up)
- [Routes and settings](../docs/worker.md)

## Develop

```powershell
npm ci
```

```powershell
npm test
```

```powershell
npm run typecheck
```

The tests run inside the Workers runtime and use only made-up accounts and test keys.
