# PennyWise web

A read-only web view of a PennyWise backup, on a server you run. One owner, no third-party requests.

```sh
pnpm install
cp .env.example .env    # fill in BETTER_AUTH_SECRET and SETUP_TOKEN
pnpm dev                # http://localhost:3400, data in .pgdata/
pnpm check              # types, lint, tests
```

Without pnpm installed, use `npx pnpm@11.17.0 <command>`. Open the site once to create the
owner account with `SETUP_TOKEN`; sign-up closes after that. Production needs `DATABASE_URL`
(Postgres) and an `https://` `BETTER_AUTH_URL`.

Licence: AGPL-3.0, like PennyWise.

Deploying (later slice): `next build` copies `.env` into `.next/standalone`, so build the image
with `.env` in `.dockerignore`. Serve it behind a proxy that sets `X-Forwarded-For`; the sign-in
limit counts per address. Import tests run on PGlite, not yet on a real Postgres server.

## Icons

`public/icons` and `src/core/icon-data.ts` come from the Android app, so the site shows
the same logo or picture the phone does. Refresh them after the app's icons change:

    node scripts/icons.mjs <path to the pennywiseai-tracker checkout>

The category pictures are Microsoft Fluent Emoji 3D renders (MIT, © Microsoft
Corporation), as selected and converted by the Cashiro project (AGPL-3.0). The bank and
merchant logos are their owners' trademarks, shown only to identify them.
