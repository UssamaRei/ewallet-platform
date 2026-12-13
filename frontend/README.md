# eWallet web app

Angular 21 front end of the [E-Wallet Platform](../README.md). It logs in with Keycloak and calls
the services through the gateway on http://localhost:8080.

```bash
npm ci          # install the exact versions from package-lock.json
npm start       # dev server on http://localhost:4200 (Keycloak, the gateway and the services must run)
npm test        # unit tests with Vitest
npm run build   # production build in dist/frontend
```

Where things are:

| Folder | Content |
|---|---|
| `src/app/core` | Keycloak login (`auth.service.ts`), token interceptor, route guard, API clients |
| `src/app/pages` | Home, accounts, transfers and notifications pages |
| `src/app/shared` | Status badge, money pipe, form validators |
| `src/environments` | Gateway and Keycloak URLs |
