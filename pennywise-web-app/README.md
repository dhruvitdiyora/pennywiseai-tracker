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

## Running it on a server

Docker Compose runs the app and its Postgres (`compose.yaml`). In `.env` set `POSTGRES_PASSWORD`,
`BETTER_AUTH_SECRET`, `SETUP_TOKEN` and `BETTER_AUTH_URL` (the `https://` address people open); compose
sets `DATABASE_URL` itself. Then:

```sh
docker compose up -d --build
```

Nothing is published by default. Put it behind an HTTPS proxy that sets `X-Forwarded-For` (the sign-in
limit counts per address): a proxy in Docker reaches `http://pennywise-web:3400`; for one on the host,
publish `127.0.0.1:3400:3400` in a `compose.override.yaml`. `/api/healthz` answers 200 once the database
does. `.env` stays out of the image (`.dockerignore`), since `next build` would copy it into the output.

## Icons

`public/icons` and `src/core/icon-data.ts` come from the Android app, so the site shows
the same logo or picture the phone does. Refresh them after the app's icons change:

    node scripts/icons.mjs <path to the pennywiseai-tracker checkout>

The category pictures are Microsoft Fluent Emoji 3D renders (MIT, © Microsoft
Corporation), as selected and converted by the Cashiro project (AGPL-3.0). The bank and
merchant logos are their owners' trademarks, shown only to identify them.
