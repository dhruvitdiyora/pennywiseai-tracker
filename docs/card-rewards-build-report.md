# Card rewards — build report

Branch `feature/card-rewards` (worktree `F:\projects\pw-rewards`), cut from
`feature/cashiro-port` at `3a9106d3`. Local commits only: nothing pushed, no PR,
nothing merged into `feature/cashiro-port`. The dataset repo
`F:\projects\pennywise-card-data` was only read (its `in.min.json` copied into
app assets); it was not edited or published.

## What was built, per step

| # | Step | Commit |
|---|---|---|
| 1 | Reward engine + catalog loader (pure Kotlin, 25 unit tests) | `a7621e7b` |
| 2 | Storage: DB v69, backup wiring, migration check on `Api26_Migration` | `306893e7` |
| 3 | Card picker sheet (Add account, credit card menu, edit sheet) | `4c724457` |
| 4 | Credit card tiles: rewards, utilisation ring, dates, goals | `9df43533` |
| 5 | Card detail rewards section with per-spend chips and answers | `e724ac82` |
| 6 | Accounts screen polish: grouping order, header hint, motion | `1be5a1a0` |

### 1. Engine and catalog (`domain/rewards/`)
- `CatalogModels.kt` + `CardCatalogParser`: the catalog JSON model (cards,
  tiers, slabs, cap buckets, exclusions, spend goals). The Indian catalog
  (321 cards) ships as `assets/rewards/in.min.json`.
- `RewardPeriods.kt`: statement cycles, calendar month/quarter/year, card
  year/quarter from the anniversary date; windows are flagged *approximate*
  when the statement day or anniversary date is missing.
- `RewardEngine.kt`: ordered tiers, first match wins; three-valued matching
  (yes / no / unknown) for channel and UPI app; override → learned hint → rules
  precedence; cap buckets keyed by (bucket, window); marginal slabs; overflow to
  the next tier (default) or none; refunds reverse earnings within what the
  bucket used; per-spend confidence *Eligible / Likely / Learned / Needs input*;
  spend goals with monthly pace.
- `RewardEngineTest.kt`: 25 tests.

### 2. Storage
- `cards`: `catalog_card_id`, `anniversary_date`, `cap_period_override`,
  `custom_reward_program` (JSON for Custom rules). `transactions`:
  `reward_tier_id`, `reward_channel`, `reward_excluded` (per-spend answer).
  New tables `card_spend_goals` and `reward_hints`. All new columns nullable
  with defaults; `AutoMigration(68 → 69)`.
- Backup: goals exported in every privacy mode, hints in FULL only; import
  remaps by bank + last 4; `BackupSchemaGuardTest` updated,
  `CardRewardsBackupTest` added; `docs/backup-format.md` documents v69.
- `CardCatalogRepository`, `CardRewardsRepository` (observe one / all cards,
  link, custom program, unlink, anniversary, cap period, goals, answers, hints).

### 3. Card picker
- `CardPickerSheet`: search (name, issuer, co-brand, tier label), bank filter,
  network chips, discontinued / approximate-terms badges, annual fee; a
  confirm stage that shows the earn tiers with caps and the spend goals and asks
  for the anniversary date; a *Custom rules* stage (flat rate %, optional cap
  per statement). "Stop tracking rewards" when a card is already linked.
- Reachable from Add account (credit card type: "Card for rewards" field; the
  choice is applied once the account is saved), from the credit card's overflow
  menu ("Rewards card") and from the credit card edit sheet.

### 4. Credit card tiles (`CreditCardItem`)
- Subtitle: catalog card name · masked number · network.
- Utilisation ring (percentage inside, colour by band) beside Available and
  Credit limit; brand-tinted header is the existing Cashiro shell.
- "Statement 5 Dec · Due about 23 Dec", or "Set statement date".
- "₹420 earned · ₹580 cap left" (or "cap reached") for the current cycle with a
  thin cap bar; "N to confirm" badge; the fee waiver (else nearest goal) with
  "spent of target", a bar and "N days left · need ₹X a month".
- "Track rewards" prompt when no card is linked.

### 5. Card detail (`AccountDetailScreen`)
- Rewards section for credit cards: linked card and "Rewards card" action,
  earned this cycle (points/miles with their money value), cycle dates.
- By tier (spend · earned), caps with used / limit bars, reset date and period,
  spend goals with pace.
- This cycle's spends: tier chip with earned amount (tap to pick the tier by
  hand), Capped / Learned / Likely / Needs input chips, the question for unsure
  spends with one-tap answers (Online / In store / UPI, or Yes / No for a UPI
  app tier). Answers save a reward hint for the merchant; *Learned* spends have
  Undo, which forgets the hint and the spend's own answer.

### 6. Accounts screen polish
- Section order: Banks, Credit cards, Cash & wallets, Unlinked cards, Loans
  (then Hidden).
- Credit cards header shows "N to confirm" across visible cards.
- Rows use `Modifier.animateItem()` so they fade and slide when they move
  between sections, are added, hidden or removed; the rewards block animates
  its size.

### 7. Rewards settings and goal editing (follow-up)
- **Rewards settings sheet**, opened from the card tile's "Rewards card" menu,
  the edit sheet and the detail section's "Settings" button (the card picker
  opens instead while a card isn't set up). It holds: the linked card with
  Change card; the statement date; the anniversary date; **when monthly caps
  reset** (as listed / statement date / 1st of the month, shown only when the
  card has a monthly cap, with a hint when no statement date is set); the
  **spend goals**; **learned merchants** with Forget; and Stop tracking, now
  behind a confirmation.
- **Goal editor**: add your own goal (name, target, period: card year,
  calendar year, quarter, month or statement), edit any goal's target and
  period, delete goals. Catalog goals keep their name; an edited catalog target
  survives picking the same card again (a different card brings its own).
  Amounts accept "1,50,000" style input and are checked to be above zero.
- **Detail section** lists every spend of the current cycle, whatever date
  range the screen shows (the earlier limitation is gone).
- **Goals without a card**: after Stop tracking, goals you kept still show
  progress on the tile and the detail screen next to the "Track rewards"
  prompt.
- Tests: `CardRewardsSettingsTest` (6, Robolectric + in-memory Room against
  the bundled catalog).

## Verification
- `./init.sh app` after every step. Final run, tail:

```
BUILD SUCCESSFUL in 3m 59s
52 actionable tasks: 9 executed, 43 up-to-date
Consider enabling configuration cache to speed up this build: https://docs.gradle.org/9.8.2/userguide/configuration_cache_enabling.html

✅ Verification passed (app).
   Note: runtime/UI changes still need an on-device check (emulator-verify skill).
gate_exit=0
```

- Migration check: **done, passed** on the `Api26_Migration` AVD (Android 8.0,
  SQLite 3.18.2). Raw 68→69 SQL ran in `sqlite3`; a v68 debug database seeded
  with one card and one transaction was upgraded by installing the new debug
  APK over it: `user_version` 69, seeded rows intact, new tables and indexes
  present, no crash. Emulator stopped afterwards.

## On-device check (Pixel 9, 2026-11-17)
Side-by-side `.preview` build, fictional demo data only (SMS permission
skipped), dark and light app themes. Worked: picker search, bank and network
filters, card preview sheet, Track this card, tile earned/cap line and goal bar,
statement + due line, detail section (tiers, three caps, goals, cycle spends with
the *Likely* chip), settings sheet (statement date, cap reset choice, Add goal
with "50,000" parsing), Change card. A ₹1,000 Amazon spend earned ₹50 at the 5%
online tier and moved every cap and goal correctly; setting statement day 10
moved the cycle to Nov 11 – Dec 10.

Fixed after the check: the picker count said "1 cards" (now a plural), the cap
reset segment cut "1st of the mo…" (labels now "Statement" / "The 1st"), and a
goal with under a month left said "need ₹49,000 a month" (now "need ₹49,000
more").

## Cashiro restyle (2026-11-17)
All rewards UI now uses the app's own Cashiro pieces instead of plain M3 cards:
- **Detail:** a budget-card style hero (glass, success rim and wash) with the
  earned figure, cap left, track, tier chips and a cycle footer. Caps, goals and
  spends are grouped icon-tile rows, and needs-input answers sit inside the row.
- **Accounts tile:** an inset panel holding the earned and cap-left figures, the
  track and the goal block. With nothing set up it shows two pills (*Set
  statement date*, *Track rewards*).
- **Settings sheet:** settings-screen grouped rows (linked card, cycle dates,
  goals, learned merchants) and a connected choice row for the cap reset.
- **Picker preview:** the same row style.

Icon tiles use a 14% tint of their accent rather than `*Container` colours,
because those are near-black in the monochrome light theme. Re-checked on the
Pixel in dark and light, including a needs-input answer that became a learned
merchant.

## Not verified
- Undo of a learned answer, Stop tracking confirm, the empty-state two-pill
  tile, the tile on a small screen with long names / many goals.
- Reward figures checked against unit tests only, not real statements.
- The SBI brand icon is upstream's existing `ic_brand_sbi` (an "SBI Holdings"
  logo) used app-wide; not changed here.

## Decisions made (pick-the-sensible-option calls)
- Engine lives in the app module (`domain/rewards`), not `shared`; it has no
  Android deps so it can move later.
- The app's "Others" category maps to no catalog category, so catalog `other`
  never matches or excludes. Catalog category `online` is treated as a channel.
  An unknown MCC is ignored when a tier has other conditions.
- Unknown channel → *Needs input*, earning at the lowest candidate tier until
  answered. A channel inferred from the known-online-merchant list is *Likely*.
- Bill payments (credits without refund wording) are ignored; refunds reverse
  earnings bounded by what the bucket used.
- Custom rules are stored as a JSON program on the card row
  (`custom_reward_program`) instead of a separate `reward_programs` table.
- No foreign keys on goals / hints (`CardDao.insertCard` uses REPLACE, which
  would cascade); cleanup is done in `CardRepository.deleteCard`.
- Reward hints are exported only in FULL backups (they name merchants).
- There is no due-day field for cards, so the tile shows an estimate: statement
  date + 18 days ("Due about"). A real due day would need a new column.
- `validFrom` and the catalog `calculator` field are not used yet.
- `docs/card-rewards-design.md` is committed on the branch for reference.
- The picker in Add account names the bank from the card's issuer only when the
  bank field is still empty.

## What's left
- On-device: Undo, the empty-state tile, small-screen tile.
- A due-day field (and SMS parsing of due dates) to replace the estimate.
- Catalogs for other countries; a refresh path for the bundled catalog.
- Merge into `feature/cashiro-port` / PR when you're happy.
