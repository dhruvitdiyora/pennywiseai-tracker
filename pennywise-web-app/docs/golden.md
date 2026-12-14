# Same figures as the phone

`src/core` ports the app's money rules to TypeScript: pure functions over stored rows, every amount a
`decimal.js` Decimal, money always with its currency. Each file names the Kotlin it ports.

`fixtures/golden/` proves it. The app's `WebGoldenExportTest` (branch `test/web-golden` of the
Kharcha Paani repo) builds a synthetic backup in an in-memory database, runs the app's own functions
over it and writes `backup.json` and `expected.json`. `src/core/golden.test.ts` imports that backup
through the importer and must reproduce every figure exactly; a case or figure it doesn't compute
fails the test.

Regenerate after any change to the app's money rules, or an upstream merge:

```sh
# in the Kharcha Paani repo (Git Bash), on a branch with the test
export PENNYWISE_GOLDEN_DIR=/path/to/pennywise-web-app/fixtures/golden
./gradlew :app:testStandardDebugUnitTest --tests 'com.pennywiseai.tracker.golden.WebGoldenExportTest'
```

Then copy `expected.json`'s `bankCurrencies` into `src/core/bank-currencies.ts` if the banks changed.

Not proven by the golden files: Analytics' headline and category totals (private in the app's
ViewModel; `analyticsSummary` follows it and is checked against the phone's screens), and lakh
grouping of large INR/NPR/PKR amounts, which the phone's ICU does and a desktop JVM can't
(`core.test.ts` checks it).
