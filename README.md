<a name="top"></a>
# Kharcha Paani — the expense tracker you never type into

[![License](https://img.shields.io/badge/license-AGPL%20v3-blue)](LICENSE)

Your bank already texts you every transaction. Kharcha Paani reads those SMS on your phone and turns them into a private expense tracker with budgets, insights and an on-device AI you can ask. No ads, free and open source.

> **Kharcha Paani is a modified fork of [PennyWise AI](https://github.com/sarim2000/pennywiseai-tracker)** by Sarim Ahmed and contributors, changed since August 2026 and shared under the same licence, AGPL-3.0. It adds card rewards, bill splitting, EMIs, a new look and an optional website you run yourself ([pennywise-web-app](pennywise-web-app/README.md)). It isn't made or endorsed by the original PennyWise project. Some code names and file formats keep the old name, so existing backups still restore.

### How it works

1. **Grant SMS permission** (read-only) — no account creation, no inbox changes, no messages sent.
2. **Kharcha Paani parses your transactions instantly** — extracts amount, merchant, category, and date. New SMS are detected in real-time.
3. **See where you stand** — what's left to spend, where the money went, which bills are coming, and an on-device AI assistant you can ask anything.

## Why Kharcha Paani

- **🔒 Private by Design** — AI and transaction storage run on your phone; no accounts, no analytics, and your data leaves the phone only through opt-in features you start ([see Privacy](#privacy-first))
- **⚡ Zero Setup** — Just grant SMS permission, no accounts to create, works instantly
- **🆓 Free & Open Source** — AGPL v3 licensed, no ads, no trackers, and every feature is free for everyone
- **🌐 Your Language** — Translated via Crowdin, with full Arabic (RTL) support; pick your language and currency on first launch

## Features

**Tracking**

- **🤖 Smart SMS Parsing** — <!-- BANKS_SUMMARY -->185 banks across 27 countries<!-- /BANKS_SUMMARY --> with real-time detection of incoming SMS; SMS from banks we don't support yet, and notifications from apps you pick, become suggested transactions
- **🌍 Multi-Currency** — Per-account currency, live exchange rates, and totals that never mix currencies
- **🏦 Accounts, Cards & Loans** — Live balances from SMS, balance history, discrepancy fixes, low-balance alerts, account merge, a per-currency Net Worth screen, loans by person, and bill splits with UPI QR requests
- **📥 Statement Import** — PDF (including password-protected), Excel and CSV statements with column mapping, preview and balance check
- **🧾 Receipts** — Attach photos or PDF receipts to a transaction
- **🏷️ Categories, Tags & Smart Rules** — Sub-categories, emoji icons, renamable built-ins, learned merchant categories, and rules with multiple conditions and actions ([rules reference](docs/rules.md))

**Planning**

- **💰 Budgets & Savings Goals** — Category or type budgets with custom cycles (including last working day), bounded rollover, per-day allowance, safe-to-spend that sets card bills aside, and a month-end forecast; goals you add to straight from transactions
- **🔄 Subscriptions & Bills** — Spots repeat charges, suggests untracked bills, flags price changes, reminds you before a bill is due, and shows what's coming on a calendar
- **📊 Insights** — Group by category, merchant, account, tag or weekday; spending patterns, trends, heatmaps, top merchants, custom date ranges, and an emergency runway calculator
- **📄 PDF Reports** — Monthly and yearly spending reports you can save or share

**Asking and sharing**

- **💬 On-Device AI Assistant** — Ask "What did I spend on food?", compare with last month, add or review transactions in plain words, or dictate with the mic; answers link to the transactions behind them — powered by Qwen 2.5, runs entirely on your phone
- **🖼️ Share Studio & Achievements** — Share cards with charts where you pick what's shown, and achievements to unlock
- **🤝 AI Access & Webhooks** — Let Claude or ChatGPT read your on-phone data during a session you start, open a dashboard on your computer, or push summaries to your own webhook

**Everything else**

- **🔐 Privacy Controls** — Biometric app lock, and hide amounts on every screen (shake the phone to toggle, or show them again from any screen)
- **🔔 Smart Notifications** — Clear transaction alerts with a one-tap "Not an expense", and bill reminders
- **📱 Widgets & Quick Add** — Budget, recent transactions, spending pie, goal and next-bills widgets; a Quick Settings tile, voice quick-add and a calculator keypad on the amount field, and a pre-filled Add form for Tasker or MacroDroid ([automation](docs/automation.md))
- **📤 Backup & Export** — Full backup/restore (.pennywisebackup) including settings and receipts, scheduled folder backups, CSV export, rule import/export
- **🎭 Material 3 Expressive** — Dynamic color, extra colour themes, Google Sans Flex, light/dark/system, and a Home screen you can reorder
- **🍎 iPhone** — Use the website from the Home Screen ([pennywise-web-app](pennywise-web-app/README.md))

## Supported Banks & Countries

<details>
<summary><b>Show every supported bank, by country</b></summary>

<!-- SUPPORTED_BANKS:START (generated by scripts/update-supported-banks.sh — do not edit by hand) -->
Supporting **185 banks & services** across **27 countries** with **multi-currency** capabilities:

### 🇮🇳 India — INR ₹ (60)
**AU Small Finance Bank**, **Airtel Payments Bank**, **Amazon Pay**, **American Express**, **Axis Bank**, **Bandhan Bank**, **Bank of Baroda**, **Bank of India**, **CRED**, **Canara Bank**, **Cashfree**, **Central Bank of India**, **City Union Bank**, **DBS Bank**, **Department of Post**, **Dhanlaxmi Bank**, **Equitas Small Finance Bank**, **Federal Bank**, **Greater Bank**, **HDFC Bank**, **HDFC Mutual Fund**, **HSBC Bank**, **ICICI Bank**, **IDBI Bank**, **IDFC First Bank**, **India Post Payments Bank**, **Indian Bank**, **Indian Overseas Bank**, **IndusInd Bank**, **JK Bank**, **Jana Small Finance Bank**, **Jio Payments Bank**, **JioPay**, **Jupiter**, **Karnataka Bank**, **Kerala Bank**, **Kerala Gramin Bank**, **Kotak Bank**, **LazyPay**, **NSDL Payments Bank**, **Navi Mutual Fund**, **OneCard**, **PayZapp Wallet**, **PhonePe Wallet**, **Pluxee**, **Punjab & Sind Bank**, **Punjab National Bank**, **SVC Co-operative Bank**, **Saraswat Co-operative Bank**, **Slice**, **South Indian Bank**, **Standard Chartered Bank**, **State Bank of India**, **Suryoday Small Finance Bank**, **Tamilnad Mercantile Bank**, **UCO Bank**, **Union Bank of India**, **Utkarsh Bank**, **West Bengal State Co-operative Bank**, **Yes Bank**

### 🇳🇵 Nepal — NPR ₨ (13)
**Citizens Bank**, **Everest Bank**, **Laxmi Sunrise Bank**, **Lumbini Bikash Bank**, **Machchhapuchchhre Bank**, **Manjushree Finance**, **NMB Bank**, **Nabil Bank**, **Nepal Bank Limited**, **Nepal SBI Bank**, **Prime Commercial Bank**, **Siddhartha Bank**, **Standard Chartered Bank Nepal**

### 🇹🇭 Thailand — THB ฿ (11)
**BAAC**, **Bangkok Bank**, **CIMB Thai**, **Government Savings Bank**, **KTC**, **Kasikorn Bank**, **Krungsri**, **Krungthai Bank**, **Siam Commercial Bank**, **TTB**, **UOB Thailand**

### 🇺🇸 United States — USD $ (10)
**ALECU**, **AdelFi**, **Altana Federal Credit Union**, **Charles Schwab**, **Chase**, **Citi Bank**, **Discover Card**, **Huntington Bank**, **Navy Federal Credit Union**, **Old Hickory Credit Union**

### 🇪🇹 Ethiopia — ETB ብር (9)
**Apollo**, **Awash Bank**, **Bank of Abyssinia**, **Commercial Bank of Ethiopia**, **Dashen Bank**, **Siket Bank**, **Telebirr**, **ZamZam Bank**, **Zemen Bank**

### 🇳🇬 Nigeria — NGN ₦ (9)
**Access Bank**, **GTBank**, **Jaiz Bank**, **Keystone Bank**, **Moniepoint**, **Opay**, **Standard Chartered Bank Nigeria**, **VFD Microfinance Bank**, **Zenith Bank**

### 🇸🇦 Saudi Arabia — SAR ﷼ (9)
**Al Rajhi Bank**, **Alinma Bank**, **Banque Saudi Fransi**, **Barq**, **D360 Bank**, **Mobily Pay**, **SABB**, **STC Bank**, **Saudi National Bank**

### 🇹🇿 Tanzania — TZS TSh (7)
**CRDB Bank**, **Diamond Trust Bank**, **M-Pesa Tanzania**, **Mixx by Yas**, **NMB Bank Tanzania**, **Selcom Pesa**, **Tigo Pesa**

### 🇦🇪 UAE — AED د.إ (7)
**Abu Dhabi Commercial Bank**, **Dubai First**, **Emirates Islamic**, **Emirates NBD**, **First Abu Dhabi Bank**, **Liv Bank**, **Mashreq Bank**

### 🇮🇷 Iran — IRR ﷼ (6)
**Bankino**, **Mellat Bank**, **Melli Bank**, **Parsian Bank**, **Pasargad Bank**, **blu Bank**

### 🇱🇰 Sri Lanka — LKR Rs (6)
**Commercial Bank of Ceylon**, **Hatton National Bank**, **National Development Bank**, **National Savings Bank**, **Nations Trust Bank**, **Sampath Bank**

### 🇧🇩 Bangladesh — BDT ৳ (5)
**BRAC Bank**, **City Bank (Bangladesh)**, **IFIC Bank (Bangladesh)**, **Standard Chartered Bank (Bangladesh)**, **bKash**

### 🇪🇬 Egypt — EGP E£ (5)
**Arab Bank**, **Banque Misr**, **CIB Egypt**, **Mashreq Egypt**, **National Bank of Egypt**

### 🇯🇴 Jordan — JOD JD (5)
**Bank al Etihad**, **Islamic International Arab Bank**, **Jordan Islamic Bank**, **Orange Money**, **Safwa Islamic Bank**

### 🇲🇿 Mozambique — MZN MT (4)
**M-Pesa Mozambique**, **Millennium BIM**, **Standard Bank Mozambique**, **eMola**

### 🇸🇻 El Salvador — USD $ (3)
**Banco Agricola**, **Banco Cuscatlan**, **Banco Promerica**

### 🇧🇾 Belarus — BYN Br (2)
**Belarusbank**, **Priorbank**

### 🇪🇺 Eurozone — EUR € (2)
**BPCE**, **Sparkasse Rhein-Maas**

### 🇰🇪 Kenya — KES Ksh (2)
**Equity Bank**, **M-PESA**

### 🇶🇦 Qatar — QAR ر.ق (2)
**Doha Bank**, **QNB Qatar**

### 🇬🇧 United Kingdom — GBP £ (2)
**Chase UK**, **Trading 212**

### 🇨🇴 Colombia — COP $ (1)
**Bancolombia**

### 🇨🇿 Czech Republic — CZK Kč (1)
**mBank CZ**

### 🇴🇲 Oman — OMR ر.ع. (1)
**Bank Muscat**

### 🇵🇰 Pakistan — PKR ₨ (1)
**Faysal Bank**

### 🇷🇺 Russia — RUB ₽ (1)
**T-Bank**

### 🇹🇷 Turkey — TRY ₺ (1)
**Enpara**
<!-- SUPPORTED_BANKS:END -->

</details>

Bank not listed? In the app, open Settings → Backup & import → Unrecognized SMS and tap Teach on one of its messages.

## Privacy First

All AI processing happens on your device, powered by Google AI Edge LiteRT-LM running Qwen 2.5. Your SMS and transactions are parsed, stored, and analyzed **locally** — there are no accounts, **no analytics, crash-reporting, or telemetry SDKs** (no Firebase / Crashlytics / Sentry / Google Analytics — verify in `app/build.gradle.kts`), and no Kharcha Paani server receives your financial data unless you start one of the opt-in features below (AI access, cloud backup, or syncing with your own website). The whole codebase is open source (AGPL v3) so every claim below is checkable.

### Network access — every outbound call the app can make

1. **Google Play services** *(Play Store build only)* — In-App Updates, In-App Review, and the sign-in for optional Google Drive backup. These are Google's SDKs (declared `standardImplementation`), and they do their own background connectivity to Google — this is the most likely source of any "background data" you notice, especially on a single-currency setup. **The [F-Droid](https://f-droid.org/) build strips all of these (and Google Drive backup) and is fully Google-free.**
2. **Exchange rates** — fetched from `open.er-api.com`. Automatic currency conversion runs **only when you hold more than one currency** (same-currency conversions make no call), but opening the currency picker also fetches the current rate list. Either way the request carries just a 3-letter currency code and a static `User-Agent` — no SMS, transactions, or device identifier — and results are cached locally. (`ExchangeRateProvider.kt`)
3. **On-device AI model** — a one-time ~1.5 GB download from Cloudflare R2, **only if you open the AI chat and choose to download it**. The bytes are SHA-256 pinned; after that the AI runs 100% offline. (`Constants.MODEL_URL`)
4. **Sync with web app** *(off until you sign in)* — your transactions, accounts and settings go to the website address you enter, over https. Use one you trust: whoever runs it can read them. ([pennywise-web-app](pennywise-web-app/README.md))
5. **Cloud Backup** *(optional, off by default)* — only after you connect Google Drive (Play Store build, `drive.appdata` app folder via Play services) or your own WebDAV server (https only) and set a passphrase. Every upload is encrypted on the phone first (AES-256-GCM, PBKDF2-HMAC-SHA256); the provider only stores the encrypted file. The F-Droid build offers WebDAV only. ([docs/cloud-backup.md](docs/cloud-backup.md))
6. **Online voice in chat** *(optional, off until you agree)* — dictation runs on your phone's speech service, on-device by default. A language your phone can't recognize offline (e.g. Arabic) can be used online after a one-time prompt that names the service; your speech then goes to that service, not to Kharcha Paani. No audio is recorded or kept. (`VoiceInput.kt`)
7. **AI access** *(off until you connect an app)* — while an AI session you started is on, questions from Claude, ChatGPT or the dashboard reach your phone through a relay (by default the original project's, `ai.pennywise.zynth.dev`, or your own self-hosted one); your phone answers from its database. The relay terminates TLS, so it could read those answers; it is built never to store or log them, and you can run your own instead, and SMS text, full account numbers and notes never leave. See [docs/ai-access.md](docs/ai-access.md).
8. **Webhook sync** *(off unless you add one)* — sends the data you choose (summary, transactions, budgets, accounts, subscriptions) to a URL you enter. (`WebhookDeliveryService.kt`)
9. **Links** (the source code on GitHub) open your browser — no background data.

Everything else stays on your phone.

## Quick Start

```bash
# Clone repository
git clone https://github.com/dhruvitdiyora/pennywiseai-tracker.git
cd pennywiseai-tracker

# Environment check + fast test gate (same compile/test tasks CI runs)
./init.sh

# Build APK
./gradlew assembleDebug

# Install
adb install app/build/outputs/apk/standard/debug/app-standard-universal-debug.apk
```

On a fresh Debug install, run `./scripts/seed-debug.sh` to load [the demo ledger](docs/debug-demo-data.md) and try Chat with known answers.

### Requirements

- Android 8.0+ (API 26)
- A current Android Studio (the project uses Android Gradle Plugin 9.5)
- JDK 21

## Tech Stack

<p align="center">
  <img src="https://skillicons.dev/icons?i=kotlin,androidstudio,materialui" />
</p>

**Architecture**: MVVM • Jetpack Compose • Room • Coroutines • Hilt • WorkManager • Google AI Edge LiteRT-LM (on-device LLM) • Material 3 Expressive

**Modules**: `app` (Android) • `parser-core` (pure-Kotlin bank SMS parsers) • `shared` (Kotlin Multiplatform) • `iosApp` • `pennywise-web` (site & user guide) • `relay` (AI access relay)

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for guidelines.

Please read our [Code of Conduct](CODE_OF_CONDUCT.md) before participating.

```bash
./init.sh                          # Format check, compile and test (CI also assembles the APK and runs lint)
./init.sh parser                   # Just parser-core, when you only touched a bank parser
./gradlew :app:lintStandardDebug   # Android Lint, as CI runs it
```

## Security

Please review our [Security Policy](SECURITY.md) for how to report vulnerabilities.

## Contributors ✨

Thanks goes to these wonderful people ([emoji key](https://allcontributors.org/docs/en/emoji-key)):

<!-- ALL-CONTRIBUTORS-LIST:START - Do not remove or modify this section -->
<!-- prettier-ignore-start -->
<!-- markdownlint-disable -->
<table>
  <tbody>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Lucifer1590"><img src="https://avatars.githubusercontent.com/Lucifer1590?v=4&s=100" width="100px;" alt="Lucifer1590"/><br /><sub><b>Lucifer1590</b></sub></a><br /><a href="#community-Lucifer1590" title="Community Management">👥</a> <a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3ALucifer1590" title="Bug reports">🐛</a> <a href="#userTesting-Lucifer1590" title="User Testing">📓</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/akshaynexus"><img src="https://avatars.githubusercontent.com/akshaynexus?v=4&s=100" width="100px;" alt="akshaynexus"/><br /><sub><b>akshaynexus</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=akshaynexus" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/WINDY-WINDWARD"><img src="https://avatars.githubusercontent.com/WINDY-WINDWARD?v=4&s=100" width="100px;" alt="WINDY-WINDWARD"/><br /><sub><b>WINDY-WINDWARD</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=WINDY-WINDWARD" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/brukberhane"><img src="https://avatars.githubusercontent.com/brukberhane?v=4&s=100" width="100px;" alt="brukberhane"/><br /><sub><b>brukberhane</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=brukberhane" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/KaushalJyanni"><img src="https://avatars.githubusercontent.com/KaushalJyanni?v=4&s=100" width="100px;" alt="KaushalJyanni"/><br /><sub><b>KaushalJyanni</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=KaushalJyanni" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/cmazwar"><img src="https://avatars.githubusercontent.com/cmazwar?v=4&s=100" width="100px;" alt="cmazwar"/><br /><sub><b>cmazwar</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=cmazwar" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/AyonPal"><img src="https://avatars.githubusercontent.com/AyonPal?v=4&s=100" width="100px;" alt="AyonPal"/><br /><sub><b>AyonPal</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=AyonPal" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/rafi-ghanbari"><img src="https://avatars.githubusercontent.com/rafi-ghanbari?v=4&s=100" width="100px;" alt="rafi-ghanbari"/><br /><sub><b>rafi-ghanbari</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=rafi-ghanbari" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Chevindu"><img src="https://avatars.githubusercontent.com/Chevindu?v=4&s=100" width="100px;" alt="Chevindu"/><br /><sub><b>Chevindu</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=Chevindu" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/arunpdl"><img src="https://avatars.githubusercontent.com/arunpdl?v=4&s=100" width="100px;" alt="arunpdl"/><br /><sub><b>arunpdl</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=arunpdl" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/hegdenischay"><img src="https://avatars.githubusercontent.com/hegdenischay?v=4&s=100" width="100px;" alt="hegdenischay"/><br /><sub><b>hegdenischay</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=hegdenischay" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/shreyes-shalgar"><img src="https://avatars.githubusercontent.com/shreyes-shalgar?v=4&s=100" width="100px;" alt="shreyes-shalgar"/><br /><sub><b>shreyes-shalgar</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3Ashreyes-shalgar" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/test2a"><img src="https://avatars.githubusercontent.com/test2a?v=4&s=100" width="100px;" alt="test2a"/><br /><sub><b>test2a</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3Atest2a" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/AlphaXyph"><img src="https://avatars.githubusercontent.com/AlphaXyph?v=4&s=100" width="100px;" alt="AlphaXyph"/><br /><sub><b>AlphaXyph</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3AAlphaXyph" title="Bug reports">🐛</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/kamranbahrami261-beep"><img src="https://avatars.githubusercontent.com/kamranbahrami261-beep?v=4&s=100" width="100px;" alt="kamranbahrami261-beep"/><br /><sub><b>kamranbahrami261-beep</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3Akamranbahrami261-beep" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/jerryn70"><img src="https://avatars.githubusercontent.com/jerryn70?v=4&s=100" width="100px;" alt="jerryn70"/><br /><sub><b>jerryn70</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3Ajerryn70" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/albert-godinho"><img src="https://avatars.githubusercontent.com/albert-godinho?v=4&s=100" width="100px;" alt="albert-godinho"/><br /><sub><b>albert-godinho</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3Aalbert-godinho" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Mikcharls311"><img src="https://avatars.githubusercontent.com/Mikcharls311?v=4&s=100" width="100px;" alt="Mikcharls311"/><br /><sub><b>Mikcharls311</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3AMikcharls311" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/rhsjudb"><img src="https://avatars.githubusercontent.com/rhsjudb?v=4&s=100" width="100px;" alt="rhsjudb"/><br /><sub><b>rhsjudb</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3Arhsjudb" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/xRahul"><img src="https://avatars.githubusercontent.com/xRahul?v=4&s=100" width="100px;" alt="xRahul"/><br /><sub><b>xRahul</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=xRahul" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/haithamassoli44"><img src="https://avatars.githubusercontent.com/haithamassoli44?v=4&s=100" width="100px;" alt="haithamassoli44"/><br /><sub><b>haithamassoli44</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=haithamassoli44" title="Code">💻</a> <a href="#translation-haithamassoli44" title="Translation">🌍</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/khushalmajoka"><img src="https://avatars.githubusercontent.com/khushalmajoka?v=4&s=100" width="100px;" alt="khushalmajoka"/><br /><sub><b>khushalmajoka</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=khushalmajoka" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/paul-tharun"><img src="https://avatars.githubusercontent.com/paul-tharun?v=4&s=100" width="100px;" alt="paul-tharun"/><br /><sub><b>paul-tharun</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=paul-tharun" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/chikaezeani"><img src="https://avatars.githubusercontent.com/chikaezeani?v=4&s=100" width="100px;" alt="chikaezeani"/><br /><sub><b>chikaezeani</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=chikaezeani" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/8valet"><img src="https://avatars.githubusercontent.com/8valet?v=4&s=100" width="100px;" alt="8valet"/><br /><sub><b>8valet</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=8valet" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/tashifkhan"><img src="https://avatars.githubusercontent.com/tashifkhan?v=4&s=100" width="100px;" alt="tashifkhan"/><br /><sub><b>tashifkhan</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=tashifkhan" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/gingerjoos"><img src="https://avatars.githubusercontent.com/gingerjoos?v=4&s=100" width="100px;" alt="gingerjoos"/><br /><sub><b>gingerjoos</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=gingerjoos" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/dhruvitdiyora"><img src="https://avatars.githubusercontent.com/dhruvitdiyora?v=4&s=100" width="100px;" alt="dhruvitdiyora"/><br /><sub><b>dhruvitdiyora</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=dhruvitdiyora" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Vijayabaskar56"><img src="https://avatars.githubusercontent.com/Vijayabaskar56?v=4&s=100" width="100px;" alt="Vijayabaskar56"/><br /><sub><b>Vijayabaskar56</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=Vijayabaskar56" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Reputable2772"><img src="https://avatars.githubusercontent.com/Reputable2772?v=4&s=100" width="100px;" alt="Reputable2772"/><br /><sub><b>Reputable2772</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=Reputable2772" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/IndrajeetGhatge"><img src="https://avatars.githubusercontent.com/IndrajeetGhatge?v=4&s=100" width="100px;" alt="IndrajeetGhatge"/><br /><sub><b>IndrajeetGhatge</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=IndrajeetGhatge" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/FaintFlower"><img src="https://avatars.githubusercontent.com/FaintFlower?v=4&s=100" width="100px;" alt="FaintFlower"/><br /><sub><b>FaintFlower</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/commits?author=FaintFlower" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Ash-jib-home"><img src="https://avatars.githubusercontent.com/Ash-jib-home?v=4&s=100" width="100px;" alt="Ash-jib-home"/><br /><sub><b>Ash-jib-home</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3AAsh-jib-home" title="Bug reports">🐛</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/EzraTD12"><img src="https://avatars.githubusercontent.com/EzraTD12?v=4&s=100" width="100px;" alt="EzraTD12"/><br /><sub><b>EzraTD12</b></sub></a><br /><a href="https://github.com/sarim2000/pennywiseai-tracker/issues?q=author%3AEzraTD12" title="Bug reports">🐛</a></td>
    </tr>
  </tbody>
</table>

<!-- markdownlint-restore -->
<!-- prettier-ignore-end -->

<!-- ALL-CONTRIBUTORS-LIST:END -->

This project follows the [all-contributors](https://github.com/all-contributors/all-contributors) specification. Contributions of any kind welcome!

## Credits

- **[Cashiro](https://github.com/ritesh-kanwar/Cashiro)** (AGPL-3.0): the ported interface design, the default Home banner image, and the selection and WebP conversion of the category illustrations.
- **[Fluent Emoji](https://github.com/microsoft/fluentui-emoji)** © Microsoft Corporation, MIT License: the illustrated category icons (`app/src/main/res/drawable-nodpi/cat_*.webp`). Licence text: [`app/src/main/assets/licenses/fluent-emoji-MIT.txt`](app/src/main/assets/licenses/fluent-emoji-MIT.txt).
- **[Iconsax](https://iconsax.io)**: the line icons in `ui/icons/iconax` (some path data via [iconsax-react](https://github.com/rendinjast/iconsax-react), MIT).

## License

GNU Affero General Public License v3.0 - see [LICENSE](LICENSE)

This project is licensed under AGPL v3, which means:
- ✅ You can use, modify, and distribute this software
- ✅ You must share your modifications under the same license
- ✅ If you run a modified version on a server, you must make the source code available to users
- ✅ Patent rights are explicitly granted and protected
