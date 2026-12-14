# Card Rewards Tracking — Design Exploration (draft)

Status: exploration, nothing built. Goal: for every credit-card spend, show
**is it eligible, how much did it earn, and how much cap is left this cycle**.

## 1. What real cards look like

Worked example: **Axis Bank SuperMoney RuPay** (public sources disagree, which is
itself a design input; verify against the bank's MITC before shipping data):

| Rule | Value |
|---|---|
| 3% tier | UPI *Scan & Pay* made through the super.money app, min txn ₹100 |
| 1% tier | other eligible spends |
| Cap | ₹500 per **statement cycle** (one source says removed from 2026-01-01) |
| Odd rule | 3% earnings reportedly limited by cashback earned on other spends in the same statement |
| Excluded | fuel, jewellery, cash, wallet loads, rent, insurance, education, government, EMI |

The same shapes recur across Indian cards (SBI Cashback: 5% online with a monthly
sub-cap, 1% else; HDFC Millennia: 5% on partner brands, capped in points; HDFC
points earned per ₹150 block). Singapore (KiasuMiles) adds calendar-month vs
statement-month caps, earn blocks (S$1 / S$5), minimum monthly spend and channel
rules (online / contactless).

So the model needs: **tiers → matchers → rate → rounding → shared cap buckets →
period → validity dates → exclusions**, plus an escape hatch for rules that don't
fit (like SuperMoney's "3% capped by the other earnings").

## 2. What existing open-source data gives us

| Source | Useful for | Limits |
|---|---|---|
| CardPin (MIT) | Schema ideas; US/DE/NL/BE card data | Flat `cap` with no period or shared buckets; **0 of 345 US rules set a cap**; no India |
| KiasuMiles (MIT) | Best real-world rule model (cap period, earn blocks, min spend, channel, MCC lists) | Singapore only; many rules are per-card Python special cases |
| mcc-codes (Unlicense) | MCC → description list | We rarely get an MCC from SMS |
| Bachat, CardMax | Indian card facts | No licence → ideas only, can't copy data |

Conclusion: no reusable Indian dataset. We author a small curated set ourselves,
and **user-defined rules are the core feature**, since published terms change often.

### Card catalog (decided 2026-11-13)

Card terms come from a separate open dataset, **pennywise-card-data**
(local at `F:\projects\pennywise-card-data`, not yet published). It imports
DrftingWood/credit_cards_india (MIT, 320 Indian cards, 25 issuers) at a
pinned commit, converts it to the model in section 4, and adds what the
tracker needs that upstream only has as text: shared cap buckets, channel
(ONLINE / OFFLINE / UPI / UPI app), `overflow: NONE`, and spend goals with a
period. Overrides live in `data/in/overrides/`; cards upstream lacks (Axis
SuperMoney) in `data/in/cards/`. Output: `dist/in.min.json` (~520 KB), which
the app bundles as an asset and refreshes on app updates.

App flow: when adding or editing a credit card, the user searches the
catalog ("axis supermoney"), picks the card, and tiers, caps, fee waiver and
milestones apply immediately. They only add the anniversary date and adjust
anything that differs. Any card can still use custom rules.

## 3. What Kharcha Paani already knows per transaction

Have: `amount`, `currency`, `merchantName`, `category` (user-editable),
`dateTime`, `bankName`, `accountNumber` (last 4), `smsBody`, `transactionType`;
`CardEntity` (bank + last 4, CREDIT/DEBIT); `AccountBalanceEntity.statementDay`
and `creditLimit`, so **statement-cycle windows are already computable**.

Missing: **MCC** (almost never in SMS), **channel** (UPI vs swipe vs online; many
bank SMS do say "UPI", and 49 parsers already mention it, but `ParsedTransaction`
has no field for it), **which app** was used (super.money vs another UPI app:
not knowable from SMS), EMI conversions, and refunds linked to their original spend.

So every estimate carries a **confidence**: *Eligible* · *Likely* (inferred
from category/merchant) · *Needs your input* (e.g. "Was this paid via the
super.money app?"). The user's answer is stored as a per-transaction override.

## 4. Proposed model

Bundled, versioned JSON per country (`assets/rewards/IN.json`), the same
shape the user edits for their own cards:

```json
{
  "id": "axis-supermoney",
  "country": "IN", "currency": "INR", "unit": "cashback",
  "validFrom": "2025-05-23",
  "source": { "url": "https://…", "verifiedAt": "2026-11-11" },
  "capBuckets": [
    { "id": "total", "limit": 500, "period": "STATEMENT_CYCLE" }
  ],
  "exclusions": { "categories": ["fuel", "rent", "insurance", "education", "government"],
                  "keywords": ["wallet", "emi", "jewel"] },
  "tiers": [
    { "id": "upi-scan-pay", "rate": 0.03, "minTxn": 100,
      "match": { "channel": "UPI", "requiresConfirmation": "Paid via super.money app?" },
      "capBuckets": ["total"] },
    { "id": "base", "rate": 0.01, "match": {}, "capBuckets": ["total"] }
  ],
  "rounding": { "mode": "FLOOR", "blockSize": 1 }
}
```

Any number of rate tiers on one card works the same way. An SBI-style
points card with 10X on partner merchants, 5X on other online spend and 1X
elsewhere (illustrative figures, verify against the card's terms):

```json
"unit": "points", "pointValue": 0.25,
"rounding": { "mode": "FLOOR", "blockSize": 100 },
"tiers": [
  { "id": "partners-10x", "pointsPerBlock": 10,
    "match": { "merchants": ["amazon", "cleartrip", "bookmyshow"] },
    "capBuckets": ["accelerated"] },
  { "id": "online-5x", "pointsPerBlock": 5, "match": { "channel": "ONLINE" },
    "capBuckets": ["accelerated"] },
  { "id": "base", "pointsPerBlock": 1, "match": {} }
]
```

The transaction list can then show the tier each spend hit (1% / 5% / 10%),
and the card screen breaks the cycle down per tier: "₹8,200 at 10% ·
₹3,100 at 5% · ₹14,600 at 1%".

- **Tiers** are checked in order; first match wins; `base` is the fallback.
- **Matchers**: category, merchant pattern, channel, MCC list (when known),
  min/max txn amount, day-of-week/date window for promos.
- **Cap buckets** are shared between tiers (sub-cap + overall cap = two buckets on
  one tier). Periods: `STATEMENT_CYCLE` (uses `statementDay`), `CALENDAR_MONTH`,
  `QUARTER`, `YEAR`.
- **Units**: cashback in card currency, or points with `pointValue` + `blockSize`
  (HDFC-style "N points per ₹150").
- **Conditions**: min monthly spend, annual milestones (later phase).
- **`validFrom` / `validTo`** per rule, so a terms change (e.g. a cap removed)
  doesn't rewrite last year's numbers.
- **Escape hatch**: `"calculator": "axis-supermoney"` maps to a Kotlin
  `RewardCalculator`, for the ~10% of rules JSON can't express.

### Computation

Earnings are **derived, not stored**: for a card's cycle, replay its spends in
date order, match tiers, fill buckets, and emit per transaction
`(tier, gross, earned, cappedBy, confidence)` plus per-bucket `used / limit`.
Refunds reverse earn in the same bucket. This is pure Kotlin with no Android
dependencies, so it is easy to unit-test with fixtures, and can live in `shared`.

### Spend goals (fee waiver, milestones, monthly/quarterly targets)

Separate from earning rules: a **spend goal** sums *eligible* spend on one
card over a period and compares it with a target. This covers:

| Goal | Period | Example |
|---|---|---|
| Annual fee waiver | `CARD_YEAR` (from the card's anniversary date) | ₹1,00,000 by the renewal date |
| Annual milestone | `CARD_YEAR` | Voucher at ₹1L and again at ₹2L |
| Quarterly milestone | `CARD_QUARTER` or `CALENDAR_QUARTER` | Bonus points at ₹50,000 per quarter |
| Monthly / cycle minimum | `STATEMENT_CYCLE` or `CALENDAR_MONTH` | Minimum spend to unlock the bonus rate |
| Personal target | any | "Keep this card under ₹20k a month" |

```json
"spendGoals": [
  { "id": "fee-waiver", "kind": "FEE_WAIVER", "target": 100000,
    "period": "CARD_YEAR", "reward": "Annual fee reversed" },
  { "id": "q-milestone", "kind": "MILESTONE", "target": 50000,
    "period": "CARD_QUARTER", "reward": "1,000 bonus points" }
]
```

- **Eligible spend** reuses the program's `exclusions` (issuers commonly
  leave out rent, wallet loads, fuel, EMI and cash for waiver counting), with
  refunds subtracted, so the number matches what the bank counts as closely
  as SMS data allows.
- `CARD_YEAR` and `CARD_QUARTER` need the card's **anniversary date**, which
  the user enters once (or we infer from the first annual-fee SMS). Calendar
  periods need nothing extra.
- Card screen shows each goal as a progress bar with pace: "₹62,400 of
  ₹1,00,000 · 94 days left · need ₹12,000/month". An optional alert fires
  when the user is behind pace near the renewal date.
- Spend is summed in the card's currency only; foreign spend counts only when
  the billed amount is known (same rule as earnings).
- Users can add goals to any card even with no reward program attached, so
  this works for cards we have no template for.

### Manual vs automatic

Principle: **the user sets the card's terms once; the app works out each
transaction, and every correction teaches it.** The user is asked a
question only when the app can't decide and hasn't learned an answer.

**Set manually (once per card, all optional):**

| Setting | Notes |
|---|---|
| Reward program | Pick a template, or build one: tiers, rates, caps, exclusions |
| Anniversary date | Prefilled when an annual-fee SMS is seen; user confirms |
| Spend goals | Fee-waiver target, milestones, monthly/quarterly targets |
| Point value | e.g. 1 point = ₹0.25; template default, user can override |
| Alerts | Cap nearly used, behind pace on fee waiver |

**Automatic per transaction:**

| What | How |
|---|---|
| Card | Already linked by bank + last 4 |
| Cycle window | From `statementDay` (already stored) |
| Tier (1% / 5% / 10%) | Matchers on category, merchant, channel |
| Channel | From SMS wording where the bank states it (P1) |
| Excluded? | Exclusion categories/keywords (fuel, rent, wallet, EMI) |
| Earned, cap left, goal progress | Computed by replaying the cycle |

**Learned from previous answers** (same pattern as `LearnCategoryUseCase`,
which already turns category edits into `MerchantMappingEntity` rows):

- When the user corrects a transaction's tier, channel or exclusion, save a
  **reward hint** for that merchant on that card: "Swiggy on SBI card → 10%
  tier", "Zepto UPI on SuperMoney → via super.money app = yes".
- Later transactions from the same merchant on the same card use the hint
  automatically, shown as *Learned* (one tap to undo), not *Eligible*.
- Hints are per card, since the same merchant can be 10% on one card and
  1% on another. Optionally, a confirmed answer can be offered for the user's
  other cards ("Apply to all cards?").
- Answering the same question a few times for a merchant stops the prompt; a
  setting also lets the user turn prompts off and accept best-guess estimates.
- A category change the user makes (existing flow) re-runs tier matching, so
  rewards follow the category without a separate edit.
- Hints never override an explicit per-transaction override.

Precedence when deciding a transaction:
**per-transaction override → learned hint for merchant+card → rule matchers →
ask (or best guess if prompts are off).**

### Storage (backup-safe)

Only user-owned facts are persisted, all with Kotlin defaults (Hard Constraint 3)
and a migration checked on the API 26 AVD (Hard Constraint 8):

- `CardEntity.rewardProgramId: String? = null` (link to a template or custom program)
- `CardEntity.anniversaryDate: LocalDate? = null` (`@Contextual`; drives `CARD_YEAR` / `CARD_QUARTER`)
- `card_spend_goals` table for user-added goals (card id, kind, target, currency, period)
- `reward_hints` table: (card id, normalized merchant, tierId?, channel?, excluded?, timesConfirmed), learned from corrections
- `reward_programs` table for user-defined/edited programs (JSON blob + version)
- per-transaction override: `rewardChannel: String? = null`, `rewardExcluded: Boolean? = null`

### Money rules

Caps and earnings are in the **card's billing currency**. A USD spend on an INR
card uses the billed INR amount when known; otherwise it is *Needs your input*,
never a guessed conversion. All display goes through
`CurrencyFormatter.formatCurrency(amount, currency)`; per-card totals
are never summed across currencies.

## 5. UI touch points

- **Transaction detail**: "Est. ₹12 cashback · 3% UPI tier · ₹488 cap left", or
  a one-tap question when confidence is low.
- **Card detail**: one progress bar per cap bucket for the current cycle, plus
  "cap resets in 9 days"; per-tier spend/earn breakdown; spend-goal bars
  (fee waiver, milestones) with the pace needed to hit them.
- **Alert** (optional): "80% of SuperMoney cap used". Notification text passes
  `maskIfHidden = false`.
- Later: "best card for this category" across the user's cards.

## 6. Phasing

0. **P0a — spend goals**: anniversary date + fee-waiver / milestone / monthly /
   quarterly goals per card with progress and pace. Smallest useful slice: it
   only sums eligible spend, so it needs no tier matching or templates.
1. **P0b — custom rules + tracker**: user builds a program (base rate, any
   number of tiers such as 1% / 5% / 10% by category/merchant, cap per cycle);
   per-txn tier + estimate, per-tier breakdown and cap bars. No new parsing needed.
2. **P1 — better signals + templates**: add `channel` (UPI/ONLINE/POS) to
   `ParsedTransaction` where SMS states it; ship ~10 curated Indian templates
   with source and verification dates; reconcile with "cashback credited" SMS
   where banks send them.
3. **P2 — breadth**: milestones, points valuation, best-card suggestion,
   import CardPin data for US/DE/NL/BE.

## 6b. App build plan (catalog + accounts redesign)

1. **Engine + catalog** (pure Kotlin, no Android deps, unit-tested): load
   `in.min.json`; match tiers; fill cap buckets per period; slabs; overflow;
   exclusions; spend-goal progress and pace. Fixture tests per card shape
   (SBI Cashback, Axis Cashback slabs, SuperMoney UPI app, points with ₹150 blocks).
2. **Storage** (DB v69, backup-safe defaults, API 26 migration check):
   `CardEntity.catalogCardId`, `anniversaryDate`, `capPeriodOverride`;
   `card_spend_goals`; `reward_hints`; per-transaction reward overrides.
3. **Card picker**: searchable catalog sheet (issuer filter, network chips),
   opened from Add account / card edit; "Custom rules" fallback.
4. **Credit card tiles** (Cashiro glass): issuer brand colour, network, last
   4; utilisation ring; statement and due dates; "₹420 earned · ₹1,580 cap
   left"; fee-waiver bar with pace.
5. **Card detail rewards section**: per-tier breakdown, cap bars with reset
   date, goals, per-transaction tier chips with *Learned* / *Needs input*.
6. **Accounts screen polish**: grouping (Banks / Credit cards / Cash /
   Loans), hierarchy, spacing and motion, checked in light and dark on device.

## 7. Open questions

- Is P0 (manual rules only) enough to be worth shipping, or are templates
  required on day one?
- How much "Needs your input" prompting is acceptable before it becomes noise?
- Who keeps template data current? It goes stale; every template needs a
  `verifiedAt` and a visible "terms may have changed" note.
