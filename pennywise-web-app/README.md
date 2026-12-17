# Kharcha Paani web

A web view of Kharcha Paani data, on a server you run: from a backup file or kept up to date by a paired phone. Several people can use one site, each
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

The admin opens **Users and invites** (in Settings, or **Admin** in the wide screen's rail) to:

- make an invite link (optionally with a note; it works for 1, 7 or 30 days, once). The link is
  shown once; only a hash of it is stored. Send it privately: whoever holds it can sign up.
- revoke an unused link;
- see each user's role, join date, last import and how many rows they have;
- delete a user, with everything they imported. The admin can't delete themself or the last admin.

Someone with a link signs up with email and password, or with Google. Without a valid link, sign-up
answers only "Sign-up needs an invite." Each user's uploads and "Delete all data" touch only their
own data. On **Settings** everyone sees their sign-in methods, and a member can delete their own account.

## Google sign-in setup

Optional: with `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` set, the sign-in and invite pages
show a Google button, and the Kharcha Paani app can **Sign in with Google** to sync (standard build;
the F-Droid build signs in with email and password or a pairing code). Without them it's hidden.

What to create in the [Google Cloud console](https://console.cloud.google.com/), in one project:

| What | Settings | Where its id goes |
|---|---|---|
| OAuth consent screen | External; scopes `openid`, `email`, `profile`; test users or published | — |
| **Web** OAuth client | Origin `https://<site>`; redirect URI `https://<site>/api/auth/callback/google` | `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in the site's `.env` |
| **Android** OAuth client | Package `com.kharchapaani.app`; SHA-1 of the key the app is signed with | Nowhere: it only has to exist |

Step by step:

1. In the Google Cloud console, pick or create a project, then set up the OAuth consent screen
   (Google Auth Platform → Branding/Audience): an "External" app with your site's name; add the
   scopes `openid`, `email` and `profile`. While it's in "Testing", add each person's Google
   address as a test user (or publish it).
2. Clients → Create client → "Web application". Authorised JavaScript origin: your
   `BETTER_AUTH_URL` (e.g. `https://money.example.org`). Authorised redirect URI:
   `<BETTER_AUTH_URL>/api/auth/callback/google`, exactly.
3. Put the client ID and secret in `.env` and restart the app.
4. For the phone: Clients → Create client → "Android". Package name `com.kharchapaani.app`;
   SHA-1 certificate fingerprint of the key that signs the APK you install. For a build signed with
   the default debug keystore, print it with (default password `android`):

   ```sh
   keytool -list -v -alias androiddebugkey -keystore ~/.android/debug.keystore
   # on Windows: keytool -list -v -alias androiddebugkey -keystore %USERPROFILE%\.android\debug.keystore
   ```

   Copy the `SHA1:` line. A build signed with another key needs that key's SHA-1 (one Android
   client per key). Nothing from this client goes in the app or the site: the app asks Android's
   Credential Manager for an ID token addressed to the **web** client (its id comes from the site's
   `/api/sync/config`), and Google lets it do that only for a package and key it has an Android
   client for. Without it the app says "Google sign-in isn't set up for this app yet".

The site checks every phone's Google ID token itself (Google's signature, issuer, audience = the web
client id, expiry, confirmed email). See [`docs/sync-protocol.md`](docs/sync-protocol.md), "Sign in".

A new Google user still needs an invite: they open the invite link and choose Google there. Someone
who already has an email-and-password account can choose Google on the sign-in page; it's added to
their account when Google has confirmed that same address. Google addresses Google hasn't confirmed
are refused.

Licence: AGPL-3.0, like PennyWise.

## People and split groups

**People** lists everyone you have loans with: what each owes you or you owe them, one line per
currency (amounts in different currencies are never added). A person's page shows their loans, their
shares of bills you split, and bills they paid for you; **Settle up** closes every open loan with them,
as the phone's Settle up does, and the phone gets it on its next sync. **Settle** on one loan, split
share or bill closes just that loan (a loan can hold several bills with the same person; the confirm
names them). **Split groups** shows each people group, who owes whom in it and its bills, with what is
still open of each bill, then "Settled". A transaction marked to be paid back shows "Reimbursable" or
"Reimbursed", as on the phone (view only); on a narrow list row the label stays and the category chip
is left out when it has no room for about 5 letters. Creating or editing splits stays on the phone. A
transaction's page links to its split and shows money back.

Totals count money back as the phone does: a purchase that was paid back counts net in its own month,
and the part of the incoming payment that paid it back isn't income. A split bill counts only your part.

## Phones (two-way sync)

In Kharcha Paani on the phone (Settings → Backup & import → Sync with web app), type the site's address
and **sign in** with the same email and password or Google account as on the site. Signing in never
makes an account: someone without one signs up on the site with an invite first. Or, on **Settings →
Phones**, make an 8-character pairing code (10 minutes, once; also shown as a QR with the site's
address) and type it on the phone. Either way the phone gets its own token (only a hash is kept) and
from then on syncs by itself: it pushes its changes and pulls the ones made elsewhere; the pages
follow. Settings → Phones lists each phone with how it signed in; Unpair (or Sign out on the phone)
stops it at once. At most 10 phones per account.
While a phone is paired, backup files can't be imported. The protocol is in
[`docs/sync-protocol.md`](docs/sync-protocol.md).

Synced rows are stored whole, as the phone's backup writes them (SMS text included), because a phone
restores from them. Not synced: the AI chat, the bank notification log, webhooks, receipt files and
device-local settings. An imported backup is stored the same way, so a phone paired later starts from it.

## Start without a phone

A new account with nothing in it can start on the site itself: Home asks for a currency and stores the
app's built-in categories, as a fresh install of the app does. Accounts kept by hand are added on the
Accounts page. Such data is "as of" now, on the clock of the time zone the browser gave. A phone that
signs in to the account later finds these rows like any other synced ones.

## Install as an app

The site is installable (a PWA): Chrome on Android shows "Install app" / "Add to Home screen", desktop
Chrome and Edge an install button in the address bar, and on iPhone use Share → Add to Home Screen.
Home (on a new account) and Settings show these steps, or an Install button where the browser offers one.
It opens in its own window and signs in the same way as the site. The service worker
(`public/sw.js`) keeps only the app shell (an offline page, icons, the typeface and Next's static files); pages and
API answers are never cached, so your data stays on the server and offline you get a "You're
offline" page. Installing needs HTTPS (or `localhost`). Installed on an iPhone the page runs under the status bar
and keeps clear of the notch and home bar with the safe-area insets (`--safe-*` in `globals.css`).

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

## The app's look

The site is drawn as the Android app is. `src/app/globals.css` holds its default scheme (neutral tones, light and
dark) and the shared shapes; each component names the Kotlin one it follows. [`docs/screens.md`](docs/screens.md) has the rules.

- `public/pwa/google-sans-flex.woff2` is the app's typeface (`core/designsystem/.../font/google_sans_flex.ttf`) compressed
  as WOFF2, under the SIL Open Font License (`public/licenses/google-sans-flex-OFL.txt`). It has Latin letters and the
  common currency signs; anything else falls back to the system's font.
- `src/components/icon-paths.ts` is the app's Iconax icons as SVG paths: `node scripts/iconax.mjs <path to the checkout>`.
- `public/pwa/cover-*.webp` is Home's cover picture (`app/.../drawable-nodpi/banner_bg_image.webp`) in two smaller sizes.

After changing a file in `public/pwa` or `offline.html`, bump the cache name in `public/sw.js`.

## Icons

`public/icons` and `src/core/icon-data.ts` come from the Android app, so the site shows
the same logo or picture the phone does. Refresh them after the app's icons change:

    node scripts/icons.mjs <path to the pennywiseai-tracker checkout>

The category pictures are Microsoft Fluent Emoji 3D renders (MIT, © Microsoft
Corporation), as selected and converted by the Cashiro project (AGPL-3.0). The bank and
merchant logos are their owners' trademarks, shown only to identify them.
