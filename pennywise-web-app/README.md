# PennyWise web

A web view of PennyWise data, on a server you run: from a backup file or kept up to date by a paired phone. Several people can use one site, each
seeing only their own data; sign-up is by invite only. No third-party requests, except Google's sign-in
when you turn it on.

```sh
pnpm install
cp .env.example .env    # fill in BETTER_AUTH_SECRET and SETUP_TOKEN
pnpm dev                # http://localhost:3400, data in .pgdata/
pnpm check              # types, lint, tests
```

Without pnpm installed, use `npx pnpm@11.17.0 <command>`. Open the site once to create the
first account with `SETUP_TOKEN`: it is the admin. After that, sign-up needs an invite.
Production needs `DATABASE_URL` (Postgres) and an `https://` `BETTER_AUTH_URL`.

Whoever runs the server can read everything people upload or sync to it: amounts, merchants,
accounts, and the synced tables' whole rows, SMS text included (see Phones below). Only invite
people who are fine with that.

## Users and invites

The admin opens **Admin** (in the menu, or Settings → Users and invites) to:

- make an invite link (optionally with a note; it works for 1, 7 or 30 days, once). The link is
  shown once; only a hash of it is stored. Send it privately: whoever holds it can sign up.
- revoke an unused link;
- see each user's role, join date, last import and how many rows they have;
- delete a user, with everything they imported. The admin can't delete themself or the last admin.

Someone with a link signs up with email and password, or with Google. Without a valid link, sign-up
answers only "Sign-up needs an invite." Each user's uploads and "Delete all data" touch only their
own data. On **Settings** a member sees their sign-in methods and can delete their own account.

## Google sign-in

Optional: with `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` set, the sign-in and invite pages
show a Google button; without them it's hidden. To get them:

1. In the Google Cloud console, pick or create a project, then set up the OAuth consent screen
   (Google Auth Platform → Branding/Audience): an "External" app with your site's name; add the
   scopes `openid`, `email` and `profile`. While it's in "Testing", add each person's Google
   address as a test user (or publish it).
2. Clients → Create client → "Web application". Authorised JavaScript origin: your
   `BETTER_AUTH_URL` (e.g. `https://money.example.org`). Authorised redirect URI:
   `<BETTER_AUTH_URL>/api/auth/callback/google`, exactly.
3. Put the client ID and secret in `.env` and restart the app.

A new Google user still needs an invite: they open the invite link and choose Google there. Someone
who already has an email-and-password account can choose Google on the sign-in page; it's added to
their account when Google has confirmed that same address. Google addresses Google hasn't confirmed
are refused.

Licence: AGPL-3.0, like PennyWise.

## People and split groups

**People** lists everyone you have loans with: what each owes you or you owe them, one line per
currency (amounts in different currencies are never added). A person's page shows their loans, their
shares of bills you split, and bills they paid for you; **Settle up** closes every open loan with them,
as the phone's Settle up does, and the phone gets it on its next sync. **Split groups** shows each
people group, who owes whom in it and its bills. Creating or editing splits stays on the phone. A
transaction's page links to its split and shows money back.

Totals count money back as the phone does: a purchase that was paid back counts net in its own month,
and the part of the incoming payment that paid it back isn't income. A split bill counts only your part.

## Phones (two-way sync)

On **Settings → Phones** a user pairs a phone: the page shows an 8-character code (10 minutes, once)
and a QR of it with the site's address. The phone gets its own token (only a hash is kept) and from then
on pushes its changes and pulls the ones made elsewhere; the pages follow. Unpair stops it at once.
While a phone is paired, backup files can't be imported. The protocol is in
[`docs/sync-protocol.md`](docs/sync-protocol.md).

Synced rows are stored whole, as the phone's backup writes them (SMS text included), because a phone
restores from them. Not synced: the AI chat, the bank notification log, webhooks, receipt files and
device-local settings. An imported backup is stored the same way, so a phone paired later starts from it.

## Running it on a server

Docker Compose runs the app and its Postgres (`compose.yaml`). In `.env` set `POSTGRES_PASSWORD`,
`BETTER_AUTH_SECRET`, `SETUP_TOKEN` and `BETTER_AUTH_URL` (the `https://` address people open), plus
the two Google settings if you want Google sign-in; compose sets `DATABASE_URL` itself. Then:

```sh
docker compose up -d --build
```

Nothing is published by default. Put it behind an HTTPS proxy that sets `X-Forwarded-For` (the sign-in
and phone-pairing limits count per address): a proxy in Docker reaches `http://pennywise-web:3400`; for one on the host,
publish `127.0.0.1:3400:3400` in a `compose.override.yaml`. `/api/healthz` answers 200 once the database
does. `.env` stays out of the image (`.dockerignore`), since `next build` would copy it into the output.

## Icons

`public/icons` and `src/core/icon-data.ts` come from the Android app, so the site shows
the same logo or picture the phone does. Refresh them after the app's icons change:

    node scripts/icons.mjs <path to the pennywiseai-tracker checkout>

The category pictures are Microsoft Fluent Emoji 3D renders (MIT, © Microsoft
Corporation), as selected and converted by the Cashiro project (AGPL-3.0). The bank and
merchant logos are their owners' trademarks, shown only to identify them.
