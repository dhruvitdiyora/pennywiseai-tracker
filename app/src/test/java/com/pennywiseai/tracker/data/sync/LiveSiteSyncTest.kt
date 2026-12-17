package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.BudgetCategoryEntity
import com.pennywiseai.tracker.data.database.entity.BudgetEntity
import com.pennywiseai.tracker.data.database.entity.BudgetPeriodType
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardType
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.TagEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionSplitEntity
import com.pennywiseai.tracker.data.database.entity.TransactionTagCrossRef
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.entity.parentNameOf
import com.pennywiseai.tracker.data.ledger.breakdownByCurrency
import com.pennywiseai.tracker.data.ledger.forTotals
import com.pennywiseai.tracker.data.repository.GoalRepository
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.PeopleGroupRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.di.DatabaseCallback
import com.pennywiseai.tracker.domain.loan.SplitShare
import com.pennywiseai.tracker.domain.model.BudgetCycle
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.domain.spending.analyticsRowsFor
import com.pennywiseai.tracker.domain.spending.netOf
import com.pennywiseai.tracker.domain.spending.refundNetting
import com.pennywiseai.tracker.domain.usecase.DeleteTransactionUseCase
import com.pennywiseai.tracker.domain.usecase.RestoreTransactionUseCase
import com.pennywiseai.tracker.presentation.analytics.calculateCategoryBreakdown
import com.pennywiseai.tracker.presentation.home.trackedRowsFilter
import com.pennywiseai.tracker.utils.CurrencyFormatter
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * The phone's own sync code (real HTTP, real Room databases) against a really running site.
 * Skipped unless `PENNYWISE_LIVE_SITE`, `PENNYWISE_LIVE_EMAIL` and `PENNYWISE_LIVE_PASSWORD` are
 * set; pennywise-web-app/scripts/live-site.mjs starts an empty site, sets them and runs this:
 *
 *     node scripts/live-site.mjs --build "<gradle> :app:testStandardDebugUnitTest --tests *LiveSiteSyncTest --rerun"
 *
 * Each test has its own account, invited by the site's first one. Edits on the site go through its
 * own routes in a signed-in session, and figures are read from its pages. Made-up data only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LiveSiteSyncTest {
    private val siteUrl = System.getenv("PENNYWISE_LIVE_SITE")
    private val ownerEmail = System.getenv("PENNYWISE_LIVE_EMAIL")
    private val ownerPassword = System.getenv("PENNYWISE_LIVE_PASSWORD")

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val savedLocale = Locale.getDefault()
    private val phones = mutableListOf<Phone>()
    private lateinit var site: Site

    private val today: LocalDate = LocalDate.now()
    private val currencies = listOf("INR", "JOD", "AED")

    @Before
    fun setUp() {
        assumeTrue("No live site given", siteUrl != null && ownerEmail != null && ownerPassword != null)
        Locale.setDefault(Locale.US)
        site = runBlocking { newMember() }
    }

    @After
    fun tearDown() {
        Locale.setDefault(savedLocale)
        phones.forEach { it.db.close() }
    }

    // ── The site, through its own routes and pages ──

    private data class Answer(val status: Int, val text: String, val cookies: String) {
        val json: JsonObject get() = Json.parseToJsonElement(text).jsonObject
    }

    private suspend fun http(method: String, path: String, body: JsonObject? = null, vararg headers: Pair<String, String>): Answer {
        val response = client.request(siteUrl!! + path) {
            this.method = HttpMethod(method)
            header("Origin", siteUrl)
            // The site counts sign-ins per address; its proxy would set this one.
            header("X-Forwarded-For", address())
            headers.forEach { (k, v) -> header(k, v) }
            if (body != null) {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        }
        val cookies = response.headers.getAll("Set-Cookie").orEmpty().joinToString("; ") { it.substringBefore(';') }
        return Answer(response.status.value, response.bodyAsText(), cookies)
    }

    /** A member's signed-in browser. */
    private inner class Site(val email: String, val password: String, private val cookies: String) {
        suspend fun call(method: String, path: String, body: JsonObject? = null): Answer =
            http(method, path, body, "Cookie" to cookies, "x-pennywise" to "1")

        private val localNow get() = JsonPrimitive(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")))

        suspend fun edit(method: String, path: String, vararg fields: Pair<String, JsonElement>): JsonObject {
            val answer = call(method, "/api/edits/$path", JsonObject(fields.toMap() + ("localNow" to localNow)))
            assertEquals("$method $path: ${answer.text}", 200, answer.status)
            return answer.json
        }

        suspend fun page(path: String): String {
            val answer = call("GET", path)
            assertEquals(path, 200, answer.status)
            return whole(answer.text)
        }

        /** What a page says, tags as `|`. */
        suspend fun text(path: String): String = plain(page(path))

        suspend fun pairCode(): String = call("POST", "/api/sync/codes", JsonObject(emptyMap())).json.getValue("code").jsonPrimitive.content
    }

    /** The page with the parts React streams after it put where its script would put them. */
    private fun whole(html: String): String {
        val closing = mapOf("div" to "</div>", "table" to "</table>", "tbody" to "</tbody></table>", "tr" to "</tr></table>")
        val parts = Regex("<(\\w+)[^>]* id=\"S:(\\w+)\"[^>]*>").findAll(html).associate { m ->
            val (tag, id) = m.destructured
            id to html.substring(m.range.last + 1).substringBefore("<script").removeSuffix(closing[tag] ?: "</$tag>")
        }
        var page = html
        repeat(20) {
            page = Regex("<template id=\"P:(\\w+)\"></template>").replace(page) { m -> parts[m.groupValues[1]] ?: m.value }
        }
        assertFalse("part of the page is missing", "<template id=\"P:" in page.replace(Regex("<script[\\s\\S]*?</script>"), ""))
        return page
    }

    private fun plain(html: String): String = html
        .replace(Regex("<script[\\s\\S]*?</script>|<style[\\s\\S]*?</style>|<!--[\\s\\S]*?-->"), "")
        .replace(Regex("<[^>]+>"), "|").replace(Regex("\\|+"), "|")
        .replace("&#x27;", "'").replace("&quot;", "\"").replace("&amp;", "&").replace(' ', ' ')

    private fun credentials(email: String, password: String) = buildJsonObject {
        put("email", email)
        put("password", password)
    }

    private suspend fun newMember(): Site {
        val owner = ownerCookies ?: http("POST", "/api/auth/sign-in/email", credentials(ownerEmail!!, ownerPassword!!)).also {
            assertEquals(200, it.status)
        }.cookies.also { ownerCookies = it }
        val invite = http("POST", "/api/admin/invites", JsonObject(emptyMap()), "Cookie" to owner, "x-pennywise" to "1")
        assertEquals(invite.text, 200, invite.status)
        val token = invite.json.getValue("link").jsonPrimitive.content.substringAfterLast('/')
        val email = "member-${UUID.randomUUID().toString().take(8)}@example.test"
        val password = UUID.randomUUID().toString()
        val made = http(
            "POST", "/api/auth/sign-up/email",
            JsonObject(credentials(email, password) + ("name" to JsonPrimitive("Test Member"))), "x-invite-token" to token,
        )
        assertEquals("sign-up", 200, made.status)
        val session = http("POST", "/api/auth/sign-in/email", credentials(email, password))
        assertEquals("sign-in", 200, session.status)
        return Site(email, password, session.cookies)
    }

    private fun address() = List(3) { (1..254).random() }.joinToString(".", prefix = "10.")

    private fun proxied() = address().let { from ->
        OkHttp.create { addInterceptor { it.proceed(it.request().newBuilder().header("X-Forwarded-For", from).build()) } }
    }

    // ── A phone: a Room database, the app's repositories over it, and the sync code ──

    /** [asProxied]: from an address of its own, as the site's proxy names it (sign-ins and pairings are limited per address). */
    private inner class Phone(val name: String, asProxied: Boolean = true) {
        val db: PennyWiseDatabase = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        private val key = newPhoneKey()
        val api = if (asProxied) SyncApi(proxied()) { key } else SyncApi(PhoneKeyStore { key })
        val tokens = FakeTokens()
        val prefs = FakePreferences()
        var backups = 0
        val sync = WebSyncRepository(
            db, api, tokens, mockk(relaxed = true), mockk(relaxed = true),
            phoneKeys = { key },
            backups = { backups++; SavedBackup("Download/Kharcha Paani/live-test-$backups.pennywisebackup") },
        )
        val loans = LoanRepository(db.loanDao(), db.personDao(), db.transactionDao(), db)
        val groups = PeopleGroupRepository(db.peopleGroupDao(), db)
        val transactions = TransactionRepository(
            db.transactionDao(), db.transactionSplitDao(), mockk(relaxed = true), mockk(relaxed = true),
            GoalRepository(db.goalDao(), db.transactionDao(), db), db.refundLinkDao(),
        )
        val balances = balancesOf(db)
        val delete = DeleteTransactionUseCase(db, transactions, balances)
        val engine = SyncEngine(db, api, tokens, prefs, SyncClock.System, "live test", balances)

        init { phones += this }

        suspend fun signIn() = assertEquals(PairResult.Paired, sync.signIn(siteUrl!!, site.email, site.password, name))
        suspend fun pair() = assertEquals(PairResult.Paired, sync.pair(siteUrl!!, site.pairCode(), name))

        suspend fun sync(): SyncEngine.Outcome.Synced {
            val outcome = engine.run(SyncEngine.Reason.MANUAL)
            assertTrue("$name: $outcome", outcome is SyncEngine.Outcome.Synced)
            assertNull("$name: the site refused something", db.syncDao().state(SyncState.LAST_ERROR))
            return outcome as SyncEngine.Outcome.Synced
        }

        suspend fun tx(id: Long) = db.transactionDao().getTransactionById(id)!!
        suspend fun named(merchant: String) = db.transactionDao().getAllTransactions().first().single { it.merchantName == merchant }
        suspend fun balance(account: Pair<String, String>): BigDecimal =
            balances.getAllLatestBalances().first().single { it.bankName == account.first && it.accountLast4 == account.second }.balance
        suspend fun trashed(): Int = db.useWriterConnection { c ->
            c.usePrepared("SELECT COUNT(*) FROM transactions WHERE is_deleted = 1") { it.step(); it.getLong(0).toInt() }
        }
        suspend fun personId(name: String) = loans.ensurePerson(name).id
        suspend fun openLoans(person: String) = db.loanDao().getAllLoans().first().filter { it.personName == person && it.status == LoanStatus.ACTIVE }

        suspend fun edit(id: Long, change: (TransactionEntity) -> TransactionEntity) {
            val before = tx(id)
            val after = change(before).copy(updatedAt = LocalDateTime.now())
            transactions.updateTransaction(after)
            balances.reflectTransactionEdit(before, after)
        }

        suspend fun add(
            merchant: String, amount: String, currency: String, type: TransactionType, category: String,
            account: Pair<String, String>? = null, day: Int = 1,
        ): Long = balances.insertTransactionWithBalance(
            TransactionEntity(
                amount = BigDecimal(amount), merchantName = merchant, category = category, transactionType = type,
                dateTime = minOf(today.withDayOfMonth(1).plusDays(day - 1L), today).atTime(0, 1),
                bankName = account?.first, accountNumber = account?.second,
                transactionHash = "live-$merchant-$currency-$amount", currency = currency,
            ),
            account?.first, account?.second,
        ).also { assertTrue(merchant, it > 0) }

        /** Everything the site holds for this account, as stored. */
        suspend fun siteRows(): List<PulledChange> = buildList {
            var since = 0L
            do {
                val page = api.pull(siteUrl!!, tokens.token!!, since, 500, includeOwn = true)
                addAll(page.changes)
                since = page.nextSince
            } while (page.hasMore)
        }

        suspend fun rev(): Long = siteRows().maxOf { it.rev }

        /** Every live row of every synced table here, by table and sync id, as it would go up. */
        suspend fun rows(): Map<Pair<String, String>, JsonObject> = buildMap {
            for (type in SyncRowTypes.ALL) {
                val keys = db.useWriterConnection { c ->
                    c.usePrepared("SELECT ${type.spec.keySql("r")} FROM `${type.spec.sqlTable}` AS r") { st ->
                        buildList { while (st.step()) add(st.getText(0)) }
                    }
                }
                for ((key, row) in type.load(db.syncDao(), keys)) {
                    if (!type.isLiveAny(row)) continue
                    val syncId = db.syncDao().syncIdOf(type.name, key)
                    assertNotNull("$name: ${type.name} $key never went up", syncId)
                    put(type.name to syncId!!, type.encodeAny(row))
                }
            }
        }
    }

    private val inr = "Example Bank" to "1111"
    private val jod = "Amman Example" to "2222"
    private val aed = "Gulf Example" to "3333"
    private val card = "Example Bank" to "4444"

    // Ids of the rows [seed] makes, by what they are.
    private val ids = mutableMapOf<String, Long>()
    private fun id(name: String) = ids.getValue(name)

    /** A month of made-up use in three currencies, through the app's own repositories. */
    private suspend fun seed(p: Phone) = with(p) {
        suspend fun account(a: Pair<String, String>, currency: String, opening: String, type: String = "SAVINGS") = balances.seedManualAccount(
            AccountBalanceEntity(
                bankName = a.first, accountLast4 = a.second, balance = BigDecimal.ZERO, timestamp = LocalDateTime.now(), currency = currency,
                accountType = type, isCreditCard = type == "CREDIT", creditLimit = if (type == "CREDIT") BigDecimal("60000") else null,
            ),
            BigDecimal(opening),
        )
        account(inr, "INR", "20000.00")
        account(jod, "JOD", "1000.125")
        account(aed, "AED", "5000.50")
        account(card, "INR", "0", "CREDIT")
        db.cardDao().insertCard(CardEntity(cardLast4 = card.second, cardType = CardType.CREDIT, bankName = card.first, nickname = "Example card", annualFee = BigDecimal("499")))
        db.categoryDao().insertCategory(CategoryEntity(name = "Made-up category", color = "#4caf50"))

        val expense = TransactionType.EXPENSE
        val income = TransactionType.INCOME
        ids["salary"] = add("Example Employer", "40000.00", "INR", income, "Salary", inr)
        ids["groceries"] = add("Example Grocer", "1250.50", "INR", expense, "Groceries", inr, 2)
        ids["split"] = add("Example Pizza", "900.00", "INR", expense, "Food & Dining", inr, 3)
        loans.saveSplit(id("split"), listOf(SplitShare("Alex Example", BigDecimal("300.00")), SplitShare("Sam Example", BigDecimal("250.00"))))
        ids["theirs"] = add("Example Cinema", "250.00", "INR", expense, "Entertainment", null, 3)
        loans.saveBorrowedBill(id("theirs"), "Casey Example", BigDecimal("750.00"))
        ids["reimbursable"] = add("Example Rail", "2000.00", "INR", expense, "Travel", inr, 4)
        transactions.setReimbursement(id("reimbursable"), ReimbursementStatus.PENDING)
        ids["purchase"] = add("Example Shop", "800.00", "INR", expense, "Shopping", inr, 4)
        ids["refund"] = add("Example Shop refund", "300.00", "INR", income, "Refunds", inr, 5)
        ids["refundPart"] = add("Friend transfer", "100.00", "INR", income, "Others", inr, 5)
        assertEquals(2, db.refundLinkDao().link(id("purchase"), listOf(id("refund") to null, id("refundPart") to BigDecimal("60.00"))).size)
        ids["plain"] = add("Example Kiosk", "75.25", "INR", expense, "Food & Dining", inr, 5)
        ids["cardSpend"] = add("Example Gadgets", "1500.00", "INR", TransactionType.CREDIT, "Shopping", card, 5)

        ids["cafe"] = add("Example Cafe", "12.345", "JOD", expense, "Food & Dining", jod, 2)
        ids["mixed"] = add("Example Market", "30.500", "JOD", expense, "Shopping", jod, 3)
        db.transactionSplitDao().insertSplits(
            listOf("Groceries" to "10.250", "Shopping" to "20.250").map { (c, a) ->
                TransactionSplitEntity(transactionId = id("mixed"), category = c, amount = BigDecimal(a))
            },
        )
        ids["jodPurchase"] = add("Example Books", "45.125", "JOD", expense, "Shopping", jod, 4)
        ids["jodRefund"] = add("Example Books refund", "5.125", "JOD", income, "Refunds", jod, 5)
        assertEquals(1, db.refundLinkDao().link(id("jodPurchase"), listOf(id("jodRefund") to null)).size)
        ids["taxi"] = add("Example Taxi", "99.99", "AED", expense, "Transportation", aed, 2)
        ids["aedSplit"] = add("Example Brunch", "120.00", "AED", expense, "Food & Dining", aed, 4)
        loans.saveSplit(id("aedSplit"), listOf(SplitShare("Alex Example", BigDecimal("60.00"))))

        ids["lent"] = loans.createManualLoan("Drew Example", LoanDirection.LENT, BigDecimal("5000.00"), "INR", "Made-up note")
        loans.recordManualRepayment(id("lent"), BigDecimal("1500.00"), "Drew Example", "INR")
        ids["borrowed"] = loans.createManualLoan("Drew Example", LoanDirection.BORROWED, BigDecimal("100.750"), "JOD", null)

        val people = listOf("Alex Example", "Sam Example", "Casey Example").associateWith { personId(it) }
        ids["flat"] = groups.save(null, "Example flat", listOf(people.getValue("Alex Example"), people.getValue("Sam Example")))
        ids["trip"] = groups.save(null, "Example trip", listOf(people.getValue("Alex Example"), people.getValue("Casey Example")))
        groups.setBillGroup(id("split"), id("flat"))
        groups.setBillGroup(id("theirs"), id("trip"))

        val month = BudgetCycle.currentCycle(today, 1)
        ids["budget"] = db.budgetDao().insertBudget(
            BudgetEntity(name = "Example food", limitAmount = BigDecimal("6000.00"), periodType = BudgetPeriodType.MONTHLY, startDate = month.first, endDate = month.second, monthStartDay = 1),
        )
        db.budgetDao().insertBudgetCategory(BudgetCategoryEntity(budgetId = id("budget"), categoryName = "Groceries", budgetAmount = BigDecimal("2500.00")))
        db.subscriptionDao().insertSubscription(SubscriptionEntity(merchantName = "Example Stream", amount = BigDecimal("4.990"), nextPaymentDate = today.plusDays(9), currency = "JOD"))
        val tag = db.tagDao().insertTag(TagEntity(name = "example-tag"))
        db.tagDao().insertCrossRef(TransactionTagCrossRef(id("cafe"), tag))
    }

    // ── What "the same" means ──

    private val moneyField = Regex("amount|balance|limit|total|contribution|principal|fee|rate$", RegexOption.IGNORE_CASE)

    private fun same(field: String, a: JsonElement?, b: JsonElement?): Boolean {
        val x = a.takeUnless { it is JsonNull }
        val y = b.takeUnless { it is JsonNull }
        if (x == y) return true
        if (x !is JsonPrimitive || y !is JsonPrimitive) return false
        // A time the site wrote has its milliseconds spelled out; the phone's leaves zeros off.
        val (tx, ty) = listOf(x, y).map { runCatching { LocalDateTime.parse(it.content) }.getOrNull() }
        if (tx != null && tx == ty) return true
        if (!moneyField.containsMatchIn(field)) return false
        val (dx, dy) = x.content.toBigDecimalOrNull() to y.content.toBigDecimalOrNull()
        return dx != null && dy != null && dx.compareTo(dy) == 0
    }

    /** Every live row here is live on the site with the same values, and the site has no others. */
    private suspend fun assertSameRows(phone: Phone) {
        val here = phone.rows()
        val there = phone.siteRows().filter { it.op == "upsert" && it.tbl != SyncTables.PREFERENCES }.associate { (it.tbl to it.syncId) to it.data!! }
        fun counts(keys: Set<Pair<String, String>>) = keys.groupingBy { it.first }.eachCount().toSortedMap()
        assertEquals("${phone.name}: rows per table", counts(there.keys), counts(here.keys))
        assertEquals(there.keys, here.keys)
        val differences = here.flatMap { (key, row) ->
            val other = there.getValue(key)
            (row.keys + other.keys).filterNot { same(it, row[it], other[it]) }.map { "${key.first}.$it: ${phone.name} ${row[it]}, site ${other[it]}" }
        }
        assertEquals("", differences.joinToString("\n"))
    }

    /** Syncs each phone until nothing moves (bounded), then shows one more round moves nothing at all. */
    private suspend fun settle(vararg of: Phone) {
        repeat(3) { of.forEach { it.sync() } }
        val rev = of[0].rev()
        for (p in of) {
            assertEquals("${p.name} still moves rows", SyncEngine.Outcome.Synced(0, 0), p.sync())
            assertSameRows(p)
        }
        assertEquals("the site's rev still moves", rev, of[0].rev())
    }

    private suspend fun conflicts(p: Phone): Int =
        http("GET", "/api/sync/status", null, "Authorization" to "Bearer ${p.tokens.token}").json.getValue("conflicts").jsonPrimitive.int

    private fun money(amount: BigDecimal, currency: String) =
        CurrencyFormatter.formatCurrency(amount, currency, maskIfHidden = false).replace(' ', ' ')

    private fun assertAmount(expected: String, actual: BigDecimal?) {
        assertNotNull(actual)
        assertEquals("expected $expected, was $actual", 0, BigDecimal(expected).compareTo(actual))
    }

    /** The accounts page shows each account's balance as this phone has it. */
    private suspend fun assertSameBalances(p: Phone) {
        val page = site.text("/accounts")
        for (b in p.balances.getAllLatestBalances().first()) {
            val row = page.substringAfter("${b.bankName} ", "").ifEmpty { page }
            assertTrue("${b.bankName} ${b.accountLast4} ${money(b.balance, b.currency)} in $row", money(b.balance, b.currency) in page)
        }
    }

    /** Home's income, spending and net for the month, and Analytics' total and every category, equal the phone's own figures. */
    private suspend fun assertSameFigures(p: Phone) {
        val db = p.db
        val (start, end) = BudgetCycle.currentCycle(today, 1)
        val latest = p.balances.getAllLatestBalances().first()
        val keep = trackedRowsFilter(flowOf(null), flowOf(latest), flowOf(emptySet()), flowOf(db.cardDao().getAllCards().first())).first()
        val month = db.transactionDao().getTransactionsBetweenDates(start.atStartOfDay(), today.atTime(23, 59, 59)).first()
        val breakdown = breakdownByCurrency(month.filter(keep).forTotals(), false)
        val forgiven = p.loans.settlementLossByCurrency(
            p.loans.getLentLoansSettledInPeriod(start.atStartOfDay(), end.atTime(LocalTime.MAX)).first(), keep,
        )
        val parentOf = db.categoryDao().getAllCategories().first().parentNameOf()
        for (currency in currencies) {
            val income = breakdown.getValue(currency).income
            val spent = breakdown.getValue(currency).expenses + (forgiven[currency] ?: BigDecimal.ZERO)
            val home = site.text("/?cur=$currency&unified=0")
            // Home writes a net above zero with its sign.
            val net = (if ((income - spent).signum() > 0) "+" else "") + money(income - spent, currency)
            val expected = "|Income|${money(income, currency)}|Spent|${money(spent, currency)}|Net|$net|"
            assertTrue("Home $currency: $expected\n${home.substringAfter("This cycle").take(200)}", expected in home)

            val loaded = db.transactionSplitDao().getTransactionsWithSplitsFiltered(start.atStartOfDay(), end.atTime(23, 59, 59), currency).first()
            for (filter in listOf(TransactionTypeFilter.EXPENSE, TransactionTypeFilter.SPENDING, TransactionTypeFilter.INCOME)) {
                val rows = analyticsRowsFor(loaded, filter)
                val refunds = refundNetting(loaded, filter, null, parentOf) { it.amount }
                val total = netOf(rows.sumOf { it.transaction.amount }, refunds.total)
                val categories = calculateCategoryBreakdown(rows, null, parentOf, emptyMap(), refunds.byCategory, total) { amount, _ -> amount }
                    .associate { it.name to money(it.amount, currency) }
                val html = site.page("/analytics?cur=$currency&unified=0&period=cycle&type=${filter.name}")
                val table = html.substringAfter(" by category</caption>", "").substringBefore("</table>")
                val shown = Regex("<th scope=\"row\">(.*?)</th><td>(.*?)</td>").findAll(table).associate { plain(it.groupValues[1]) to plain(it.groupValues[2]) }
                assertEquals("Analytics $currency $filter by category", categories.toSortedMap(), shown.toSortedMap())
                // The headline: the total, then the average per transaction (the site rounds that one its own way).
                val text = plain(html)
                val headline = Regex("\\|" + Regex.escape(money(total, currency)) + "\\|Average\\|[^|]+\\|per transaction\\|")
                if (rows.isNotEmpty()) assertTrue("Analytics $currency $filter: ${money(total, currency)} in ${text.substringBefore("|per transaction").takeLast(80)}", headline.containsMatchIn(text))
            }
        }
    }

    // ── 1. Sign in ──

    @Test
    fun `1 - the site answers, refuses a wrong password, takes the right one and lists the phone`() = runBlocking {
        val phone = Phone("Phone one", asProxied = false)
        val check = phone.sync.checkSite("$siteUrl/")
        assertTrue(check.toString(), check is SiteCheck.Ready && check.password && check.googleClientId == null && check.url == siteUrl)

        assertEquals(PairResult.WrongPassword, phone.sync.signIn(siteUrl!!, site.email, "not-the-password", phone.name))
        assertNull(phone.tokens.token)
        assertEquals(SyncEngine.Outcome.NotPaired, phone.engine.run(SyncEngine.Reason.MANUAL))

        phone.signIn()
        assertNotNull(phone.tokens.token)
        assertEquals(site.email, phone.api.status(siteUrl, phone.tokens.token!!).account?.email)
        assertEquals(site.email, phone.sync.status.first().accountEmail)
        assertTrue("|Phone one|" in site.text("/settings"))
        settle(phone)
    }

    // ── 2. First full sync ──

    @Test
    fun `2 - the first sync puts every row and amount on the site`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        phone.signIn()
        val first = phone.sync()
        assertEquals(phone.rows().size + 1, first.pushed) // and the settings row

        assertSameRows(phone)
        val tables = phone.rows().keys.map { it.first }.toSet()
        val wanted = setOf(
            "account_balances", "transactions", "categories", "people", "people_groups", "people_group_members", "people_group_bills",
            "loan_shares", "borrowed_bills", "refund_links", "loans", "cards", "budgets", "budget_categories", "subscriptions",
            "transaction_splits", "tags", "transaction_tag_cross_refs", "profiles",
        )
        assertEquals(emptySet<String>(), wanted - tables)
        val stored = phone.siteRows().filter { it.tbl == "transactions" }.map { it.data!! }
        for (currency in currencies) {
            val here = phone.db.transactionDao().getAllTransactions().first().filter { it.currency == currency }.sumOf { it.amount }
            val there = stored.filter { it["currency"]!!.jsonPrimitive.content == currency }.sumOf { BigDecimal(it["amount"]!!.jsonPrimitive.content) }
            assertEquals(currency, 0, here.compareTo(there))
            assertTrue(there.signum() > 0)
        }
        assertSameBalances(phone)
        settle(phone)
    }

    // ── 3. The site's edits reach the phone ──

    @Test
    fun `3a - category, note, exclude and a new transaction made on the site`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        phone.signIn()
        phone.sync()
        val inrBefore = phone.balance(inr)
        val jodBefore = phone.balance(jod)

        site.edit("PATCH", "transactions/${id("groceries")}", "category" to JsonPrimitive("Made-up category"), "description" to JsonPrimitive("Note from the site"))
        site.edit("PATCH", "transactions/${id("taxi")}", "excludedFromAnalytics" to JsonPrimitive(true))
        val day = today.atTime(0, 5).toString() + ":00"
        fun manual(merchant: String, amount: String, currency: String, type: String, account: Pair<String, String>) = arrayOf(
            "amount" to JsonPrimitive(amount), "currency" to JsonPrimitive(currency), "type" to JsonPrimitive(type), "merchant" to JsonPrimitive(merchant),
            "category" to JsonPrimitive("Shopping"), "dateTime" to JsonPrimitive(day), "account" to JsonPrimitive("${account.first}_${account.second}"),
            "note" to JsonPrimitive("Typed on the site"),
        )
        val added = site.edit("POST", "transactions", *manual("Example Florist", "7.125", "JOD", "EXPENSE", jod)).getValue("id").jsonPrimitive.long
        site.edit("POST", "transactions", *manual("Example Prize", "210.40", "INR", "INCOME", inr))
        assertTrue("a page id of its own until a phone numbers it", added < 0)
        phone.sync()

        assertEquals("Made-up category", phone.tx(id("groceries")).category)
        assertEquals("Note from the site", phone.tx(id("groceries")).description)
        assertTrue(phone.tx(id("taxi")).excludedFromAnalytics)
        val florist = phone.named("Example Florist")
        assertTrue(florist.id > 0)
        phone.sync()
        assertEquals("giving the site's rows their ids is no conflict", 0, conflicts(phone))
        assertAmount("7.125", florist.amount)
        assertEquals("JOD", florist.currency)
        assertEquals("Typed on the site", florist.description)
        assertAmount((jodBefore - BigDecimal("7.125")).toPlainString(), phone.balance(jod))
        assertAmount((inrBefore + BigDecimal("210.40")).toPlainString(), phone.balance(inr))
        settle(phone)
        assertSameBalances(phone)
        assertSameFigures(phone)
    }

    @Test
    fun `3b - trash and restore on the site, plain and with money back linked`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        phone.pair()
        phone.sync()
        val before = phone.balance(inr)
        suspend fun trash(name: String) = site.edit("POST", "transactions/${id(name)}/trash")
        suspend fun restore(name: String) = site.edit("POST", "transactions/${id(name)}/restore")
        assertAmount("360.00", phone.tx(id("purchase")).refundedTotal)

        trash("plain")
        trash("refund")
        phone.sync()
        assertTrue(phone.tx(id("plain")).isDeleted && phone.tx(id("refund")).isDeleted)
        assertAmount("60.00", phone.tx(id("purchase")).refundedTotal)
        assertAmount((before + BigDecimal("75.25") - BigDecimal("300.00")).toPlainString(), phone.balance(inr))
        assertSameBalances(phone)
        assertSameFigures(phone)
        settle(phone)

        restore("plain")
        restore("refund")
        trash("purchase")
        phone.sync()
        assertFalse(phone.tx(id("plain")).isDeleted || phone.tx(id("refund")).isDeleted)
        assertNull(phone.tx(id("refund")).refundLinkedTotal)
        assertAmount((before + BigDecimal("800.00")).toPlainString(), phone.balance(inr))
        assertSameFigures(phone)

        restore("purchase")
        phone.sync()
        assertAmount("360.00", phone.tx(id("purchase")).refundedTotal)
        assertAmount("300.00", phone.tx(id("refund")).refundLinkedTotal)
        assertAmount("60.00", phone.tx(id("refundPart")).refundLinkedTotal)
        assertAmount(before.toPlainString(), phone.balance(inr))
        settle(phone)
        assertSameBalances(phone)
        assertSameFigures(phone)
    }

    @Test
    fun `3c - settle up with a person on the site`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        phone.pair()
        phone.sync()
        val alex = phone.personId("Alex Example")
        assertEquals(setOf("INR", "AED"), phone.openLoans("Alex Example").map { it.currency }.toSet())
        val before = currencies.zip(listOf(inr, jod, aed)).associate { (c, a) -> c to phone.balance(a) }
        assertTrue("owes you ${money(BigDecimal("300.00"), "INR")}" in site.page("/people/$alex").replace(' ', ' '))

        site.edit("POST", "people/settle", "key" to JsonPrimitive("$alex"))
        phone.sync()
        assertEquals(emptyList<Any>(), phone.openLoans("Alex Example"))
        val settled = phone.db.loanDao().getAllLoans().first().filter { it.personName == "Alex Example" }
        assertTrue(settled.size == 2 && settled.all { it.remainingAmount.signum() == 0 && it.settledAt != null })
        assertAmount("250.00", phone.openLoans("Sam Example").single().remainingAmount)
        currencies.zip(listOf(inr, jod, aed)).forEach { (c, a) -> assertAmount(before.getValue(c).toPlainString(), phone.balance(a)) }
        assertTrue("|Nothing open|" in site.text("/people/$alex"))
        settle(phone)
        assertSameFigures(phone)
    }

    // ── 4. The phone's later edits reach the site ──

    @Test
    fun `4 - edit, delete, splits, settling and groups changed on the phone`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        phone.pair()
        phone.sync()

        phone.edit(id("groceries")) { it.copy(amount = BigDecimal("1300.75"), category = "Shopping", description = "Edited on the phone") }
        phone.delete(phone.tx(id("plain")))
        phone.loans.saveSplit(id("cafe"), listOf(SplitShare("Sam Example", BigDecimal("4.115"))))
        phone.loans.saveSplit(id("split"), listOf(SplitShare("Alex Example", BigDecimal("450.00"))))
        phone.loans.settleLoans(phone.openLoans("Casey Example").map { it.id })
        val members = listOf("Alex Example", "Sam Example", "Casey Example").map { phone.personId(it) }
        phone.groups.save(id("flat"), "Example house", members)
        phone.sync()

        assertSameRows(phone)
        val sam = phone.siteRows().single { it.tbl == "loans" && it.op == "upsert" && it.data!!["personName"]!!.jsonPrimitive.content == "Sam Example" }
        assertEquals("JOD", sam.data!!["currency"]!!.jsonPrimitive.content)
        assertTrue("|Example house|" in site.text("/people/groups"))
        val group = site.text("/people/groups/${id("flat")}")
        for (name in listOf("Alex Example", "Sam Example", "Casey Example")) assertTrue(name, "|$name|" in group)
        assertTrue("|Nothing open|" in site.text("/people/${phone.personId("Casey Example")}"))
        assertTrue(money(BigDecimal("450.00"), "INR") in site.text("/people/${phone.personId("Alex Example")}"))
        val sites = phone.siteRows().single { it.tbl == "transactions" && it.op == "delete" }
        assertEquals(phone.db.syncDao().syncIdOf("transactions", "${id("plain")}"), sites.syncId)
        settle(phone)
        assertSameBalances(phone)
        assertSameFigures(phone)
    }

    @Test
    fun `4b - only an edit that crosses the site's is a conflict`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        phone.signIn()
        phone.sync()
        suspend fun siteNotes(text: String) = site.edit("PATCH", "transactions/${id("taxi")}", "description" to JsonPrimitive(text))

        siteNotes("Seen by the phone")
        phone.sync()
        assertEquals("Seen by the phone", phone.tx(id("taxi")).description)
        phone.edit(id("taxi")) { it.copy(description = "After seeing it") }
        settle(phone)
        assertEquals("After seeing it", phone.tx(id("taxi")).description)
        assertEquals(0, conflicts(phone))

        siteNotes("Not seen by the phone")
        later()
        phone.edit(id("taxi")) { it.copy(description = "Without seeing it") }
        settle(phone)
        assertEquals("Without seeing it", phone.tx(id("taxi")).description)
        assertEquals(1, conflicts(phone))
        assertTrue("Not seen by the phone" in site.text("/settings/conflicts"))
    }

    // ── 5. Another phone takes over ──

    /** [two] signs in while another phone holds the account: it asks first, then brings the account's data down. */
    private suspend fun takeOver(two: Phone, other: String, replacesData: Boolean) {
        val asked = two.sync.signIn(siteUrl!!, site.email, site.password, two.name)
        assertTrue("${two.name}: $asked", asked is PairResult.Confirm)
        val info = (asked as PairResult.Confirm).info
        assertEquals(other, info.otherPhone)
        assertEquals(replacesData, info.replacesPhoneData)
        assertEquals(PairResult.Paired, two.sync.confirmTakeover())
        val outcome = two.engine.run(SyncEngine.Reason.MANUAL)
        assertTrue("${two.name}: $outcome", outcome is SyncEngine.Outcome.Replaced)
        assertNull("${two.name}: the site refused something", two.db.syncDao().state(SyncState.LAST_ERROR))
    }

    @Test
    fun `5 - a second phone takes over with an empty database and ends with the account's data`() = runBlocking {
        val one = Phone("Phone one")
        seed(one)
        // Defaults the first phone's user changed: the second phone's own must not undo them.
        val renamed = one.db.categoryDao().getAllCategories().first().first { it.name == "Travel" }
        one.db.categoryDao().updateCategory(renamed.copy(color = "#123456"))
        one.prefs.baseCurrency = "JOD"
        one.pair()
        one.sync()
        site.edit("PATCH", "transactions/${id("taxi")}", "description" to JsonPrimitive("Between the two phones"))
        site.edit(
            "POST", "transactions", "amount" to JsonPrimitive("7.50"), "currency" to JsonPrimitive("INR"), "type" to JsonPrimitive("EXPENSE"),
            "merchant" to JsonPrimitive("Example Florist"), "category" to JsonPrimitive("Shopping"),
            "dateTime" to JsonPrimitive(today.atTime(0, 5).toString() + ":00"),
        )
        fun live(rows: List<PulledChange>) = rows.filter { it.op == "upsert" }.map { it.tbl to it.syncId }.toSet()
        val before = live(one.siteRows())

        val two = Phone("Phone two")
        takeOver(two, other = "Phone one", replacesData = false)
        settle(two)
        assertEquals("the takeover deleted or added nothing on the site", before, live(two.siteRows()))
        assertEquals("#123456", two.db.categoryDao().getAllCategories().first().single { it.id == renamed.id }.color)
        assertEquals("JOD", two.prefs.baseCurrency)
        assertEquals("Between the two phones", two.tx(id("taxi")).description)
        assertEquals("Example Florist", two.named("Example Florist").merchantName)
        assertAmount("360.00", two.tx(id("purchase")).refundedTotal)
        for (a in listOf(inr, jod, aed, card)) assertAmount(one.balance(a).toPlainString(), two.balance(a))
        assertSameFigures(two)
        assertEquals("nothing was set aside", 0, conflicts(two))

        // The first phone is signed out and told by whom; it keeps its data.
        val kept = one.rows()
        assertEquals(SyncEngine.Outcome.Revoked, one.engine.run(SyncEngine.Reason.MANUAL))
        assertEquals("Phone two", one.db.syncDao().state(SyncState.REPLACED_BY))
        assertEquals(kept, one.rows())
        val settings = site.text("/settings")
        assertTrue("|Phone two|" in settings)
        assertFalse("|Phone one|" in settings)
        assertTrue("Phone two took over from Phone one" in site.text("/settings/activity"))
    }

    @Test
    fun `5b - a phone with its own data takes over after a backup, and A then B then A`() = runBlocking {
        val one = Phone("Phone one")
        seed(one)
        one.pair()
        one.sync()
        val two = Phone("Phone two")
        two.add("Own phone purchase", "42.00", "INR", TransactionType.EXPENSE, "Shopping")
        takeOver(two, other = "Phone one", replacesData = true)
        assertEquals(1, two.backups)
        settle(two)
        assertTrue(two.db.transactionDao().getAllTransactions().first().none { it.merchantName == "Own phone purchase" })
        assertTrue(two.siteRows().none { it.data?.toString()?.contains("Own phone purchase") == true })
        two.add("Made on phone two", "5.00", "INR", TransactionType.EXPENSE, "Shopping", inr)
        settle(two)

        // Back to the first phone: what it made while signed out is backed up, and it takes the account's data.
        one.add("Made on phone one while signed out", "9.00", "INR", TransactionType.EXPENSE, "Shopping", inr)
        assertEquals(SyncEngine.Outcome.Revoked, one.engine.run(SyncEngine.Reason.MANUAL))
        takeOver(one, other = "Phone two", replacesData = true)
        settle(one)
        assertAmount("5.00", one.named("Made on phone two").amount)
        assertTrue(one.db.transactionDao().getAllTransactions().first().none { it.merchantName == "Made on phone one while signed out" })
        assertSameBalances(one)
        assertSameFigures(one)
    }

    // ── 6. The same row edited on the phone and on the site ──

    private fun later() = Thread.sleep(20)

    /** A phone in step with the site, about to go offline. */
    private suspend fun synced(): Phone {
        val one = Phone("Phone one")
        seed(one)
        one.pair()
        one.sync()
        return one
    }

    @Test
    fun `6a - edited on the phone and later on the site - the site's stays, the phone's is kept as a conflict`() = runBlocking {
        val one = synced()
        one.edit(id("groceries")) { it.copy(category = "Travel", description = "From phone one") }
        later()
        site.edit("PATCH", "transactions/${id("groceries")}", "description" to JsonPrimitive("From the site"))
        settle(one)
        assertEquals("From the site", one.tx(id("groceries")).description)
        assertEquals(1, conflicts(one))
        val page = site.text("/settings/conflicts")
        assertTrue("From phone one" in page)

        // A version that lost can still be used, and reaches the phone.
        val use = Regex("\\\\\"id\\\\\":(\\d+)\\}").findAll(site.page("/settings/conflicts")).map { it.groupValues[1] }.toSet()
        assertEquals("the conflict's id", 1, use.size)
        site.edit("POST", "conflicts/${use.single()}")
        settle(one)
        assertEquals("From phone one", one.tx(id("groceries")).description)
        assertEquals("Travel", one.tx(id("groceries")).category)
    }

    @Test
    fun `6b - edited on the site and later on the phone - the phone's stays, the site's is kept as a conflict`() = runBlocking {
        val one = synced()
        site.edit("PATCH", "transactions/${id("taxi")}", "description" to JsonPrimitive("From the site"))
        later()
        one.edit(id("taxi")) { it.copy(description = "From phone one") }
        settle(one)
        assertEquals("From phone one", one.tx(id("taxi")).description)
        assertEquals(1, conflicts(one))
        assertTrue("From the site" in site.text("/settings/conflicts"))
        assertSameBalances(one)
        assertSameFigures(one)
    }

    @Test
    fun `6c - the site and the phone add to one account before seeing each other`() = runBlocking {
        val one = synced()
        val before = one.balance(inr)
        site.edit(
            "POST", "transactions", "amount" to JsonPrimitive("7.50"), "currency" to JsonPrimitive("INR"), "type" to JsonPrimitive("EXPENSE"),
            "merchant" to JsonPrimitive("Example Florist"), "category" to JsonPrimitive("Shopping"),
            "dateTime" to JsonPrimitive(today.atTime(0, 5).toString() + ":00"), "account" to JsonPrimitive("${inr.first}_${inr.second}"),
        )
        later()
        one.add("Example Snack", "10.00", "INR", TransactionType.EXPENSE, "Shopping", inr)
        settle(one)
        assertAmount("7.50", one.named("Example Florist").amount)
        assertAmount("10.00", one.named("Example Snack").amount)
        assertAmount((before - BigDecimal("17.50")).toPlainString(), one.balance(inr))
        assertEquals("nothing strays into the trash", 0, one.trashed())
        assertSameBalances(one)
        assertSameFigures(one)
    }

    // ── 7. Sign out ──

    @Test
    fun `7 - signing out ends the token and leaves the data on both sides`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        phone.signIn()
        phone.sync()
        val token = phone.tokens.token!!
        val rows = phone.rows().size
        val transactions = phone.db.transactionDao().getAllTransactions().first()

        phone.sync.unpair()
        assertNull(phone.tokens.token)
        assertEquals(401, http("GET", "/api/sync/status", null, "Authorization" to "Bearer $token").status)
        assertEquals(401, http("GET", "/api/sync/pull?since=0", null, "Authorization" to "Bearer $token").status)
        assertEquals(SyncEngine.Outcome.NotPaired, phone.engine.run(SyncEngine.Reason.MANUAL))
        assertEquals(transactions, phone.db.transactionDao().getAllTransactions().first())
        assertSameFigures(phone)

        // Signing in again matches what's there: no copies on either side.
        phone.signIn()
        settle(phone)
        assertEquals(rows, phone.rows().size)
    }

    // ── 8. Figures ──

    @Test
    fun `8 - the month's income, spending and categories are the phone's own`() = runBlocking {
        val phone = Phone("Phone one")
        seed(phone)
        // A loan forgiven this month counts as spent; an excluded row doesn't.
        phone.loans.settleLoan(id("lent"))
        phone.edit(id("cardSpend")) { it.copy(excludedFromAnalytics = true) }
        phone.add("Example Gift card", "640.35", "INR", TransactionType.CREDIT, "Shopping", card, 2)
        phone.signIn()
        phone.sync()
        assertSameFigures(phone)
        assertSameBalances(phone)

        // Known figures, worked out by hand: 900 less the 550 others owe; 800 less the 360 that came back.
        val food = site.page("/analytics?cur=INR&unified=0&type=EXPENSE")
        assertTrue("<th scope=\"row\">Food &amp; Dining</th><td>${money(BigDecimal("425.25"), "INR")}</td>" in food.replace(' ', ' '))
        assertTrue("<th scope=\"row\">Shopping</th><td>${money(BigDecimal("440.00"), "INR")}</td>" in food.replace(' ', ' '))
    }

    private companion object {
        val client by lazy { HttpClient(OkHttp) { followRedirects = false } }

        /** The first account's session, kept for the class: the site allows five sign-ins a minute. */
        var ownerCookies: String? = null
    }
}
