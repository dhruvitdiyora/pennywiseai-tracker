package com.pennywiseai.tracker.golden

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.parser.core.bank.BankParserFactory
import com.pennywiseai.shared.domain.money.MinorUnits
import com.pennywiseai.tracker.data.backup.AppPreferences
import com.pennywiseai.tracker.data.backup.BackupMetadata
import com.pennywiseai.tracker.data.backup.DatabaseSnapshot
import com.pennywiseai.tracker.data.backup.PennyWiseBackup
import com.pennywiseai.tracker.data.backup.PreferencesSnapshot
import com.pennywiseai.tracker.data.backup.SettingsSnapshot
import com.pennywiseai.tracker.data.backup.backupJson
import com.pennywiseai.tracker.data.currency.CurrencyConversionService
import com.pennywiseai.tracker.data.currency.ExchangeRateProvider
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.SCHEMA_VERSION
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.BorrowedBillEntity
import com.pennywiseai.tracker.data.database.entity.BudgetImpactType
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardType
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.ExchangeRateEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanShareEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.PeopleGroupBillEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupMemberEntity
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.data.database.entity.RefundLinkEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionSplitEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.entity.TransactionWithSplits
import com.pennywiseai.tracker.data.database.entity.expandWithChildren
import com.pennywiseai.tracker.data.database.entity.parentNameOf
import com.pennywiseai.tracker.data.ledger.breakdownByCurrency
import com.pennywiseai.tracker.data.ledger.convertedEstimate
import com.pennywiseai.tracker.data.ledger.convertedSpent
import com.pennywiseai.tracker.data.ledger.countedAmount
import com.pennywiseai.tracker.data.ledger.countingTransferPairsOnce
import com.pennywiseai.tracker.data.ledger.forTotals
import com.pennywiseai.tracker.data.ledger.ledgerType
import com.pennywiseai.tracker.data.preferences.IgnoredAccountsStore
import com.pennywiseai.tracker.data.preferences.UserPreferencesRepository
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.domain.model.BudgetCycle
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.domain.model.buildProfileAccountKeys
import com.pennywiseai.tracker.domain.model.filterTransactionsByProfile
import com.pennywiseai.tracker.domain.spending.NetWorth
import com.pennywiseai.tracker.domain.spending.NetWorthLoader
import com.pennywiseai.tracker.domain.spending.NetWorthRange
import com.pennywiseai.tracker.domain.spending.analyticsRowsFor
import com.pennywiseai.tracker.domain.spending.defaultTypeFilter
import com.pennywiseai.tracker.domain.spending.netOf
import com.pennywiseai.tracker.domain.spending.refundNetting
import com.pennywiseai.tracker.presentation.home.combinedBreakdown
import com.pennywiseai.tracker.presentation.home.moneyInMotion
import com.pennywiseai.tracker.presentation.home.samePointCutoff
import com.pennywiseai.tracker.presentation.home.trackedRowsFilter
import com.pennywiseai.tracker.presentation.split.MemberBalance
import com.pennywiseai.tracker.presentation.split.groupNet
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale

/**
 * Golden figures for the PennyWise web app (a TypeScript port of the money rules).
 *
 * Builds one synthetic backup in an in-memory Room database, runs the app's own
 * queries and money functions over it, and writes `backup.json` (backup v1.3, through
 * [backupJson]) and `expected.json` (figures as plain decimal strings, keyed by case).
 * The web app's tests load the backup and must reproduce every figure exactly.
 *
 * Output goes to the `pennywise.golden.dir` system property or the
 * `PENNYWISE_GOLDEN_DIR` environment variable; with neither set, to a temp folder.
 *
 * Where a figure is put together inside a ViewModel (Home's cycle query, Analytics'
 * scoping), the test makes the same calls in the same order; every rule is the app's.
 * All data is made up: no real people, banks or account numbers.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WebGoldenExportTest {
    private lateinit var database: PennyWiseDatabase
    private val savedLocale = Locale.getDefault()

    private val today = LocalDate.of(2026, 11, 20)
    private val cycleStartDay = 15
    private val stamp = LocalDateTime.of(2026, 11, 20, 8, 0)
    private val far = LocalDateTime.of(2099, 1, 1, 0, 0)

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
        Locale.setDefault(savedLocale)
    }

    // ── Synthetic data ───────────────────────────────────────────────────────

    private val profiles = listOf(
        ProfileEntity(id = 1, name = "Personal", colorHex = "#4F8EF7", sortOrder = 0),
        ProfileEntity(id = 2, name = "Work", colorHex = "#F7A14F", sortOrder = 1),
    )

    private val categories = listOf(
        category(1, "Food"),
        category(2, "Groceries", parentId = 1),
        category(3, "Shopping"),
        category(4, "Salary", isIncome = true),
        category(5, "Others"),
        category(6, "Transport"),
    )

    private fun category(id: Long, name: String, parentId: Long? = null, isIncome: Boolean = false) = CategoryEntity(
        id = id, name = name, color = "#888888", parentId = parentId, isIncome = isIncome,
        displayOrder = id.toInt(), createdAt = stamp, updatedAt = stamp,
    )

    private fun balance(
        id: Long,
        bank: String,
        last4: String,
        amount: String,
        at: LocalDateTime,
        type: String = "SAVINGS",
        currency: String = "INR",
        profileId: Long = 1,
        sourceType: String? = "TRANSACTION",
        creditCard: Boolean = false,
        includeInNetWorth: Boolean = true,
        hidden: Boolean = false,
        archived: Boolean = false,
    ) = AccountBalanceEntity(
        id = id, bankName = bank, accountLast4 = last4, balance = BigDecimal(amount), timestamp = at,
        isCreditCard = creditCard, sourceType = sourceType, accountType = type, createdAt = stamp,
        currency = currency, profileId = profileId, includeInNetWorth = includeInNetWorth,
        isHidden = hidden, isArchived = archived,
        creditLimit = if (creditCard) BigDecimal("50000") else null,
    )

    private fun at(y: Int, m: Int, d: Int, h: Int = 10, min: Int = 0) = LocalDateTime.of(y, m, d, h, min)

    private val balances = listOf(
        // Alpha savings: a long history, for the trend.
        balance(1, ALPHA, "1111", "40000", at(2026, 4, 10)),
        balance(2, ALPHA, "1111", "50000", at(2026, 8, 31)),
        balance(3, ALPHA, "1111", "60000", at(2026, 9, 30)),
        balance(4, ALPHA, "1111", "55000", at(2026, 10, 31, 23, 59)),
        balance(5, ALPHA, "1111", "70000.25", at(2026, 11, 18)),
        // Alpha credit card: what's owed.
        balance(6, ALPHA, "2222", "8000", at(2026, 10, 10), type = "CREDIT", creditCard = true),
        balance(7, ALPHA, "2222", "12000.50", at(2026, 11, 17), type = "CREDIT", creditCard = true),
        // A dollar account the user typed in.
        balance(8, BETA, "3333", "1000", at(2026, 9, 5), currency = "USD", sourceType = "MANUAL"),
        balance(9, BETA, "3333", "1500.75", at(2026, 11, 17), currency = "USD", sourceType = "MANUAL"),
        // A bank loan account.
        balance(10, GAMMA, "4444", "210000", at(2026, 7, 1), type = "LOAN"),
        balance(11, GAMMA, "4444", "200000", at(2026, 11, 1), type = "LOAN"),
        // Archived, hidden, ignored and not-counted accounts.
        balance(12, DELTA, "5555", "9999", at(2026, 11, 2), archived = true),
        balance(13, DELTA, "6666", "3000", at(2026, 11, 3), hidden = true),
        balance(14, EPSILON, "7777", "8000", at(2026, 11, 4)),
        balance(15, ZETA, "8888", "4000", at(2026, 11, 5), includeInNetWorth = false),
        // The Work profile's account.
        balance(16, OMEGA, "9999", "20000", at(2026, 10, 15), type = "CURRENT", profileId = 2),
        balance(17, OMEGA, "9999", "25000", at(2026, 11, 6), type = "CURRENT", profileId = 2),
        // Yen (no decimals) and euros (no exchange rate).
        balance(18, YEN, "1234", "150000", at(2026, 11, 7), currency = "JPY", sourceType = "MANUAL"),
        balance(19, KAPPA, "4321", "200.40", at(2026, 11, 8), currency = "EUR", sourceType = "MANUAL"),
    )

    private val cards = listOf(
        // A debit card drawing on the ignored account: its purchases are ignored too.
        CardEntity(id = 1, cardLast4 = "7700", cardType = CardType.DEBIT, bankName = EPSILON, accountLast4 = "7777", createdAt = stamp, updatedAt = stamp),
        CardEntity(id = 2, cardLast4 = "2222", cardType = CardType.CREDIT, bankName = ALPHA, createdAt = stamp, updatedAt = stamp),
    )

    private val ignoredAccounts = listOf(IgnoredAccountsStore.keyFor(EPSILON, "7777"))

    private fun rate(id: Long, from: String, to: String, value: String) = ExchangeRateEntity(
        id = id, fromCurrency = from, toCurrency = to, rate = BigDecimal(value), provider = "golden",
        updatedAt = stamp, expiresAt = far,
    )

    // No EUR rate at all: euros are always left out of a converted figure.
    private val rates = listOf(
        rate(1, "USD", "INR", "83.25"),
        rate(2, "INR", "USD", "0.012012"),
        rate(3, "JPY", "INR", "0.5575"),
        rate(4, "INR", "JPY", "1.7937"),
        rate(5, "USD", "JPY", "149.33"),
        rate(6, "JPY", "USD", "0.0067"),
    )

    private fun loan(
        id: Long,
        direction: LoanDirection,
        original: String,
        remaining: String,
        currency: String = "INR",
        settledAt: LocalDateTime? = null,
        personId: Long? = null,
    ) = LoanEntity(
        id = id, personName = people.find { it.id == personId }?.name ?: "Person $id", personId = personId, direction = direction, originalAmount = BigDecimal(original),
        remainingAmount = BigDecimal(remaining), currency = currency,
        status = if (settledAt == null) LoanStatus.ACTIVE else LoanStatus.SETTLED,
        createdAt = stamp, updatedAt = stamp, settledAt = settledAt,
    )

    // People with loans, and a split group (stage 3: the site's People and Groups pages).
    private val people = listOf(
        PersonEntity(id = 1, name = "Person A", normalizedName = "person a", createdAt = stamp, updatedAt = stamp),
        PersonEntity(id = 2, name = "Person B", normalizedName = "person b", createdAt = stamp, updatedAt = stamp),
        PersonEntity(id = 3, name = "Person C", normalizedName = "person c", createdAt = stamp, updatedAt = stamp),
    )

    private val loans = listOf(
        loan(1, LoanDirection.LENT, "1000", "600", personId = 1), // partly repaid
        loan(2, LoanDirection.LENT, "400", "400", personId = 1), // a share of a split bill
        loan(3, LoanDirection.LENT, "1234.56", "1234.56"), // the lent part of a split-category row
        loan(4, LoanDirection.LENT, "2000", "0", settledAt = at(2026, 11, 19)), // settled, 1500 forgiven
        loan(5, LoanDirection.BORROWED, "3000", "3000", personId = 2),
        loan(6, LoanDirection.LENT, "25", "25", currency = "USD", personId = 1),
        loan(7, LoanDirection.LENT, "40", "0", currency = "USD", settledAt = at(2026, 11, 16, 8)), // 40 forgiven
        loan(8, LoanDirection.LENT, "700", "0", settledAt = at(2026, 11, 17)), // Work's, 700 forgiven
        loan(9, LoanDirection.LENT, "500", "0", settledAt = at(2026, 11, 18)), // repaid in full
        loan(10, LoanDirection.LENT, "300", "0", settledAt = at(2026, 10, 20)), // last cycle, 300 forgiven
        loan(11, LoanDirection.LENT, "333", "333", currency = "JPY"),
        loan(12, LoanDirection.BORROWED, "250", "250", personId = 3), // a bill Person C paid for you
    )

    private val loanShares = listOf(LoanShareEntity(id = 1, transactionId = 11, loanId = 2, amount = BigDecimal("400"), createdAt = stamp))

    private fun tx(
        id: Long,
        type: TransactionType,
        amount: String,
        dateTime: LocalDateTime,
        bank: String? = ALPHA,
        account: String? = "1111",
        currency: String = "INR",
        category: String = "Others",
        merchant: String = "Merchant $id",
        loanId: Long? = null,
        loanContribution: String? = null,
        lentSharesTotal: String? = null,
        excluded: Boolean = false,
        deleted: Boolean = false,
        impact: BudgetImpactType? = null,
        budgetCategory: String? = null,
        profileId: Long? = null,
        from: String? = null,
        to: String? = null,
        fromBank: String? = null,
        toBank: String? = null,
        pairId: String? = null,
        recurring: Boolean = false,
    ) = TransactionEntity(
        id = id, amount = BigDecimal(amount), merchantName = merchant, category = category,
        transactionType = type, dateTime = dateTime, bankName = bank, accountNumber = account,
        transactionHash = "golden-$id", isRecurring = recurring, isDeleted = deleted,
        excludedFromAnalytics = excluded, createdAt = stamp, updatedAt = stamp, currency = currency,
        fromAccount = from, toAccount = to, fromBankName = fromBank, toBankName = toBank,
        loanId = loanId, loanContribution = loanContribution?.let(::BigDecimal),
        lentSharesTotal = lentSharesTotal?.let(::BigDecimal), budgetCategory = budgetCategory,
        budgetImpactType = impact, profileId = profileId, transferPairId = pairId,
    )

    private val E = TransactionType.EXPENSE
    private val I = TransactionType.INCOME

    private val transactions = listOf(
        tx(1, I, "50000", at(2026, 11, 15, 9), category = "Salary", merchant = "Employer"),
        tx(2, E, "1200.50", at(2026, 11, 16, 12, 30), category = "Groceries", merchant = "FreshMart"),
        tx(3, E, "45.99", at(2026, 11, 17, 18), bank = BETA, account = "3333", currency = "USD", category = "Shopping", merchant = "Web Store"),
        // A refund of groceries, and extra budget (real income).
        tx(4, I, "300", at(2026, 11, 18), category = "Refund", merchant = "FreshMart", impact = BudgetImpactType.DEDUCT_SPENT, budgetCategory = "Groceries"),
        tx(5, I, "500", at(2026, 11, 18, 11), merchant = "Bonus", impact = BudgetImpactType.ADD_TO_LIMIT),
        // Card spend: counted as spend only with the setting on.
        tx(6, TransactionType.CREDIT, "2500", at(2026, 11, 17, 20), account = "2222", category = "Shopping", merchant = "Gadget Shop"),
        // A transfer pair with a 10 fee: the source leg is the one counted.
        tx(7, TransactionType.TRANSFER, "10010", at(2026, 11, 19, 9), from = "1111", to = "8888", fromBank = ALPHA, toBank = ZETA, pairId = "pair-1", merchant = "To savings"),
        tx(8, TransactionType.TRANSFER, "10000", at(2026, 11, 19, 9, 5), bank = ZETA, account = "8888", from = "1111", to = "8888", fromBank = ALPHA, toBank = ZETA, pairId = "pair-1", merchant = "From current"),
        // A loan partly repaid.
        tx(9, E, "1000", at(2026, 11, 16, 13), loanId = 1, merchant = "Lent"),
        tx(10, I, "400", at(2026, 11, 19, 15), loanId = 1, merchant = "Repaid"),
        // A split bill: 400 of it is a friend's share.
        tx(11, E, "1000", at(2026, 11, 17, 21), category = "Food", merchant = "Bistro", lentSharesTotal = "400"),
        // Category splits on a row partly lent: the splits shrink in proportion.
        tx(12, E, "3000", at(2026, 11, 18, 19), merchant = "Mega Mart", loanId = 3, loanContribution = "1234.56"),
        tx(13, E, "777", at(2026, 11, 16, 14), category = "Food", excluded = true),
        tx(14, E, "999", at(2026, 11, 16, 15), category = "Food", deleted = true),
        tx(15, E, "5000", at(2026, 11, 17, 9), bank = DELTA, account = "5555", category = "Shopping"), // archived account
        tx(16, E, "650", at(2026, 11, 17, 10), bank = DELTA, account = "6666", category = "Food"), // hidden account
        tx(17, E, "8000", at(2026, 11, 17, 11), bank = EPSILON, account = "7777", category = "Shopping"), // ignored account
        tx(18, E, "1500", at(2026, 11, 17, 12), bank = EPSILON, account = "7700", category = "Shopping"), // its card
        tx(19, E, "2200", at(2026, 11, 18, 9), bank = ZETA, account = "8888", category = "Food"), // not counted in net worth
        tx(20, E, "4000", at(2026, 11, 18, 10), bank = OMEGA, account = "9999", category = "Transport"), // Work, by account
        tx(21, E, "350", at(2026, 11, 18, 11), category = "Transport", profileId = 2), // Work, by its own profile
        tx(22, E, "1500", at(2026, 11, 18, 12), bank = YEN, account = "1234", currency = "JPY", category = "Food", merchant = "Noodle Bar"),
        tx(23, E, "1001", at(2026, 11, 19, 12), bank = YEN, account = "1234", currency = "JPY", merchant = "Station Kiosk", loanId = 11, loanContribution = "333"),
        tx(24, E, "50", at(2026, 11, 19, 13), bank = KAPPA, account = "4321", currency = "EUR", category = "Shopping", merchant = "Cafe Euro"),
        tx(25, E, "120", at(2026, 11, 19, 14), bank = null, account = null, category = "Transport", merchant = "Taxi"), // cash
        // Loans settled with a loss, or repaid.
        tx(26, E, "2000", at(2026, 10, 5), loanId = 4, merchant = "Lent"),
        tx(27, I, "500", at(2026, 10, 20), loanId = 4, merchant = "Repaid"),
        tx(28, I, "3000", at(2026, 11, 16, 16), loanId = 5, merchant = "Borrowed"),
        tx(29, E, "25", at(2026, 11, 17, 19), bank = BETA, account = "3333", currency = "USD", loanId = 6, merchant = "Lent"),
        tx(30, E, "40", at(2026, 10, 1), bank = BETA, account = "3333", currency = "USD", loanId = 7, merchant = "Lent"),
        tx(31, E, "700", at(2026, 10, 2), bank = OMEGA, account = "9999", loanId = 8, merchant = "Lent"),
        tx(32, E, "500", at(2026, 10, 3), loanId = 9, merchant = "Lent"),
        tx(33, I, "500", at(2026, 10, 25), loanId = 9, merchant = "Repaid"),
        tx(34, E, "300", at(2026, 9, 20), loanId = 10, merchant = "Lent"),
        // The previous cycle (Oct 15 – Nov 14).
        tx(35, I, "48000", at(2026, 10, 15, 9), category = "Salary", merchant = "Employer"),
        tx(36, E, "2300", at(2026, 10, 16), category = "Food", merchant = "FreshMart"),
        tx(37, TransactionType.CREDIT, "1800", at(2026, 10, 22), account = "2222", category = "Shopping", merchant = "Gadget Shop"),
        tx(38, E, "900", at(2026, 11, 10), category = "Transport", merchant = "Rail"),
        tx(39, I, "150", at(2026, 10, 18), merchant = "FreshMart", impact = BudgetImpactType.DEDUCT_SPENT, budgetCategory = "Food"),
        // Money in motion, an over-refund in dollars, and the edges of the window.
        tx(40, TransactionType.INVESTMENT, "5000", at(2026, 11, 19, 16), merchant = "Index Fund"),
        tx(41, I, "60", at(2026, 11, 19, 17), bank = BETA, account = "3333", currency = "USD", merchant = "Web Store", impact = BudgetImpactType.DEDUCT_SPENT, budgetCategory = "Shopping"),
        tx(42, E, "10", LocalDateTime.of(2026, 11, 20, 23, 59, 59, 500_000_000), category = "Food", merchant = "Late Snack"),
        tx(43, E, "100", at(2026, 11, 25), category = "Food", merchant = "Later This Cycle"),
        tx(44, TransactionType.TRANSFER, "2000", at(2026, 11, 19, 18), from = "1111", to = "0000", merchant = "Standalone transfer"),
        tx(45, E, "80", LocalDateTime.of(2026, 11, 20, 23, 59, 59), category = "Food", merchant = "Last Second", recurring = true),
        // Money back (#1525): a purchase paid back by two incoming rows, one only in part.
        tx(46, E, "800", at(2026, 11, 17, 15), category = "Shopping", merchant = "Return Shop"),
        tx(47, I, "300", at(2026, 11, 19, 10), category = "Refund", merchant = "Return Shop"),
        tx(48, I, "100", at(2026, 11, 19, 11), merchant = "Friend transfer"),
        // Bought last cycle, paid back this cycle: it counts net in its own (last) cycle.
        tx(49, E, "1000", at(2026, 11, 10, 12), category = "Shopping", merchant = "Old Order"),
        tx(50, I, "400", at(2026, 11, 18, 12), category = "Refund", merchant = "Old Order"),
        // In dollars, fully paid back: nothing of either counts.
        tx(51, E, "30", at(2026, 11, 17, 16), bank = BETA, account = "3333", currency = "USD", category = "Shopping", merchant = "Web Store"),
        tx(52, I, "30", at(2026, 11, 19, 16), bank = BETA, account = "3333", currency = "USD", merchant = "Web Store"),
        // A bill Person C paid: the expense is your part only, and counts whole.
        tx(53, E, "250", at(2026, 11, 19, 20), category = "Food", merchant = "Pizza Place"),
    )

    private val refundLinks = listOf(
        RefundLinkEntity(id = 1, purchaseId = 46, refundId = 47, amount = BigDecimal("300"), createdAt = stamp),
        RefundLinkEntity(id = 2, purchaseId = 46, refundId = 48, amount = BigDecimal("60"), createdAt = stamp),
        RefundLinkEntity(id = 3, purchaseId = 49, refundId = 50, amount = BigDecimal("400"), createdAt = stamp),
        RefundLinkEntity(id = 4, purchaseId = 51, refundId = 52, amount = BigDecimal("30"), createdAt = stamp),
    )

    private val peopleGroups = listOf(PeopleGroupEntity(id = 1, uid = "golden-group", name = "Group One", createdAt = stamp, updatedAt = stamp))
    private val peopleGroupMembers = listOf(1L, 2L, 3L).map { PeopleGroupMemberEntity(groupId = 1, personId = it) }
    private val peopleGroupBills = listOf(PeopleGroupBillEntity(transactionId = 11, groupId = 1), PeopleGroupBillEntity(transactionId = 53, groupId = 1))
    private val borrowedBills = listOf(BorrowedBillEntity(transactionId = 53, loanId = 12, amount = BigDecimal("250"), billTotal = BigDecimal("750")))

    private val splits = listOf(
        TransactionSplitEntity(id = 1, transactionId = 12, category = "Groceries", amount = BigDecimal("1000.01"), createdAt = stamp),
        TransactionSplitEntity(id = 2, transactionId = 12, category = "Shopping", amount = BigDecimal("1999.99"), createdAt = stamp),
        TransactionSplitEntity(id = 3, transactionId = 23, category = "Food", amount = BigDecimal("500"), createdAt = stamp),
        TransactionSplitEntity(id = 4, transactionId = 23, category = "Transport", amount = BigDecimal("501"), createdAt = stamp),
    )

    private val settings = SettingsSnapshot(
        booleans = mapOf(
            "count_credit_as_expense" to false,
            "count_lent_borrowed_in_net_worth" to true,
            "unified_currency_mode" to false,
        ),
        ints = mapOf("budget_cycle_start_day" to cycleStartDay),
        longs = mapOf("selected_profile_id" to 1L),
        strings = mapOf("base_currency" to "INR", "display_currency" to "INR"),
    )

    private suspend fun seed() {
        people.forEach { database.personDao().insertPerson(it) }
        database.profileDao().insertAll(profiles)
        database.categoryDao().insertCategories(categories)
        loans.forEach { database.loanDao().insertLoan(it) }
        database.transactionDao().insertTransactions(transactions)
        database.transactionSplitDao().insertSplits(splits)
        loanShares.forEach { database.loanDao().insertShare(it) }
        balances.forEach { database.accountBalanceDao().insertBalance(it) }
        cards.forEach { database.cardDao().insertCard(it) }
        database.exchangeRateDao().insertExchangeRates(rates)
        // Money back's totals come from the phone's own code (RefundLinkDao.syncRefundTotals).
        database.refundLinkDao().insertLinks(refundLinks)
        refundLinks.flatMap { listOf(it.purchaseId, it.refundId) }.distinct().forEach { database.refundLinkDao().syncRefundTotals(it) }
        peopleGroups.forEach { database.peopleGroupDao().insertGroup(it) }
        peopleGroupMembers.forEach { database.peopleGroupDao().insertMember(it) }
        peopleGroupBills.forEach { database.peopleGroupDao().insertBillIfAbsent(it) }
        borrowedBills.forEach { database.peopleGroupDao().insertBorrowed(it) }
    }

    // ── Output ───────────────────────────────────────────────────────────────

    private val cases = linkedMapOf<String, Pair<Map<String, String>, LinkedHashMap<String, String>>>()

    private inline fun case(name: String, params: Map<String, String> = emptyMap(), block: LinkedHashMap<String, String>.() -> Unit) {
        check(name !in cases) { name }
        cases[name] = params to linkedMapOf<String, String>().apply(block)
    }

    private fun BigDecimal.plain(): String = toPlainString()

    private fun LinkedHashMap<String, String>.money(prefix: String, byCurrency: Map<String, BigDecimal>) {
        byCurrency.forEach { (currency, amount) -> put("$prefix.$currency", amount.plain()) }
    }

    @Test
    fun `export golden figures for the web app`() = runBlocking {
        seed()
        val conversion = CurrencyConversionService(
            database.exchangeRateDao(),
            mockk<ExchangeRateProvider>(relaxed = true) { coEvery { fetchAllExchangeRatesWithMetadata(any()) } returns null }, // offline
            mockk<UserPreferencesRepository>(relaxed = true),
        )
        val convert: suspend (BigDecimal, String, String) -> BigDecimal? = { amount, from, to ->
            conversion.convertAmountOrNull(amount, from, to)
        }
        val loanRepository = LoanRepository(database.loanDao(), database.personDao(), database.transactionDao(), database)
        val balanceRepository = AccountBalanceRepository(
            database.accountBalanceDao(), database.transactionDao(), database, mockk(relaxed = true), CoroutineScope(Dispatchers.Unconfined),
        )
        val latest = balanceRepository.getAllLatestBalances().first()
        val allCards = database.cardDao().getAllCards().first()

        // Synthetic banks must not be real parser names, or their currency would come from a parser.
        (balances.map { it.bankName }.toSet()).forEach { assertNull(it, BankParserFactory.getParserByName(it)) }

        exportCycles()
        exportMinorUnits()
        exportFormatting()
        exportConversion(convert)
        exportCounted()
        exportTransfers()

        // Home: this cycle's income, spend and net per scenario.
        data class Home(val name: String, val profile: Long?, val creditAsExpense: Boolean, val startDay: Int, val day: LocalDate)
        val homes = listOf(
            Home("home.personal.cardOff", 1, false, cycleStartDay, today),
            Home("home.personal.cardOn", 1, true, cycleStartDay, today),
            Home("home.all.cardOff", null, false, cycleStartDay, today),
            Home("home.all.cardOn", null, true, cycleStartDay, today),
            Home("home.work.cardOn", 2, true, cycleStartDay, today),
            Home("home.personal.calendar", 1, false, 1, today),
            Home("home.personal.previousCycle", 1, true, cycleStartDay, LocalDate.of(2026, 11, 10)),
        )
        for (home in homes) {
            val keep = trackedRowsFilter(flowOf(home.profile), flowOf(latest), flowOf(ignoredAccounts.toSet()), flowOf(allCards)).first()
            val (cycleStart, cycleEnd) = BudgetCycle.currentCycle(home.day, home.startDay)
            val window = database.transactionDao().getTransactionsBetweenDates(cycleStart.atStartOfDay(), home.day.atTime(23, 59, 59)).first()
            val tracked = window.filter(keep)
            val counted = tracked.forTotals()
            val breakdown = breakdownByCurrency(counted, home.creditAsExpense)
            val settled = loanRepository.getLentLoansSettledInPeriod(cycleStart.atStartOfDay(), cycleEnd.atTime(java.time.LocalTime.MAX)).first()
            val forgiven = loanRepository.settlementLossByCurrency(settled, keep)
            val params = mapOf(
                "profileId" to (home.profile?.toString() ?: "all"),
                "countCreditAsExpense" to home.creditAsExpense.toString(),
                "cycleStartDay" to home.startDay.toString(),
                "today" to home.day.toString(),
            )
            case(home.name, params) {
                put("window.start", cycleStart.toString())
                put("window.end", cycleEnd.toString())
                put("rows.tracked", tracked.map { it.id }.sorted().joinToString(","))
                put("rows.counted", counted.map { it.id }.sorted().joinToString(","))
                breakdown.forEach { (currency, b) ->
                    put("income.$currency", b.income.plain())
                    put("expenses.$currency", b.expenses.plain())
                    put("net.$currency", b.total.plain())
                }
                money("forgiven", forgiven)
                for (target in listOf("INR", "USD", "JPY")) {
                    val spent = convertedSpent(breakdown.mapValues { it.value.expenses }, forgiven, target, convert)
                    put("spent.$target.total", spent.total.plain())
                    money("spent.$target.leftOut", spent.leftOut)
                    val combined = combinedBreakdown(breakdown, target, convert)
                    put("combined.$target.income", combined.income.plain())
                    put("combined.$target.expenses", combined.expenses.plain())
                    put("combined.$target.net", combined.total.plain())
                    val motion = moneyInMotion(tracked) { tx ->
                        if (tx.currency == target) tx.amount else conversion.convertAmountOrNull(tx.amount, tx.currency, target)
                    }
                    put("motion.$target.credit", motion.credit.plain())
                    put("motion.$target.transfer", motion.transfer.plain())
                    put("motion.$target.investment", motion.investment.plain())
                }
            }
        }

        // The previous cycle in full and up to the same point, as Home compares them.
        run {
            val keep = trackedRowsFilter(flowOf(1L), flowOf(latest), flowOf(ignoredAccounts.toSet()), flowOf(allCards)).first()
            val current = BudgetCycle.currentCycle(today, cycleStartDay)
            val previous = BudgetCycle.previousCycle(current, cycleStartDay)
            val rows = database.transactionDao().getTransactionsBetweenDates(previous.first.atStartOfDay(), previous.second.atTime(23, 59, 59)).first()
                .filter(keep).forTotals()
            val full = breakdownByCurrency(rows.filter { it.dateTime.toLocalDate() in previous.first..previous.second }, true)
            val cutoff = samePointCutoff(previous, current.first, today)
            val samePoint = breakdownByCurrency(rows.filter { it.dateTime.toLocalDate() in previous.first..cutoff }, true)
            val settled = loanRepository.getLentLoansSettledInPeriod(previous.first.atStartOfDay(), previous.second.atTime(java.time.LocalTime.MAX)).first()
            case("home.personal.lastCycle", mapOf("profileId" to "1", "countCreditAsExpense" to "true", "cycleStartDay" to "$cycleStartDay", "today" to "$today")) {
                put("window.start", previous.first.toString())
                put("window.end", previous.second.toString())
                put("samePoint.cutoff", cutoff.toString())
                full.forEach { (c, b) -> put("income.$c", b.income.plain()); put("expenses.$c", b.expenses.plain()); put("net.$c", b.total.plain()) }
                samePoint.forEach { (c, b) -> put("samePoint.expenses.$c", b.expenses.plain()) }
                money("forgiven", loanRepository.settlementLossByCurrency(settled, keep))
            }
        }

        // Forgiven loans one by one, and lent/borrowed.
        case("loans") {
            for (loan in loans) put("settlementLoss.${loan.id}", loanRepository.getSettlementLoss(loan).plain())
            val lb = NetWorth.lentBorrowed(loanRepository.getActiveLoans().first())
            money("lent", lb.lent)
            money("borrowed", lb.borrowed)
        }

        // Net worth and its trend, per profile and with lent/borrowed on and off.
        for (profile in listOf<Long?>(null, 1, 2)) {
            for (countLoans in listOf(false, true)) {
                val loader = netWorthLoader(balanceRepository, loanRepository, profile, countLoans)
                val snapshot = loader.observe().first()
                val name = "networth.${profile ?: "all"}.${if (countLoans) "withLoans" else "noLoans"}"
                case(name, mapOf("profileId" to (profile?.toString() ?: "all"), "countLentBorrowed" to countLoans.toString())) {
                    put("accounts", snapshot.accounts.joinToString(",") { "${it.bankName}_${it.accountLast4}" })
                    put("notCounted", snapshot.notCounted.joinToString(",") { "${it.bankName}_${it.accountLast4}" })
                    put("currencies", snapshot.totals.joinToString(",") { it.currency })
                    snapshot.totals.forEach { t ->
                        put("${t.currency}.assets", t.assets.plain())
                        put("${t.currency}.cards", t.cards.plain())
                        put("${t.currency}.loans", t.loans.plain())
                        put("${t.currency}.receivables", t.receivables.plain())
                        put("${t.currency}.payables", t.payables.plain())
                        put("${t.currency}.net", t.net.plain())
                    }
                }
            }
        }
        for (profile in listOf<Long?>(null, 1)) {
            for (range in NetWorthRange.entries) {
                val loader = netWorthLoader(balanceRepository, loanRepository, profile, false)
                val series = loader.observeHistory(range, today).first()
                case("networthTrend.${profile ?: "all"}.$range", mapOf("profileId" to (profile?.toString() ?: "all"), "range" to range.name, "today" to "$today")) {
                    put("currencies", series.joinToString(",") { it.currency })
                    series.forEach { s ->
                        put("${s.currency}.dates", s.points.joinToString(",") { it.date.toString() })
                        s.points.forEach { p ->
                            put("${s.currency}.${p.date}.assets", p.assets.plain())
                            put("${s.currency}.${p.date}.cards", p.cards.plain())
                            put("${s.currency}.${p.date}.loans", p.loans.plain())
                            put("${s.currency}.${p.date}.net", p.net.plain())
                        }
                    }
                }
            }
        }
        // A trend with little history: one point a day.
        case("networthTrend.points.short", mapOf("today" to "2026-11-20", "earliest" to "2026-11-17", "range" to "SIX_MONTHS")) {
            put("dates", com.pennywiseai.tracker.domain.spending.NetWorthHistory.points(NetWorthRange.SIX_MONTHS, today, LocalDate.of(2026, 11, 17)).joinToString(","))
        }
        case("networthTrend.points.all", mapOf("today" to "2026-11-20", "earliest" to "2026-04-10", "range" to "ALL")) {
            put("dates", com.pennywiseai.tracker.domain.spending.NetWorthHistory.points(NetWorthRange.ALL, today, LocalDate.of(2026, 4, 10)).joinToString(","))
        }

        exportAnalytics(latest, convert)

        // People and the split group: open balances per person and the group's net, per currency.
        case("people") {
            val summaries = people.map { loanRepository.getPersonSummary(it.id, it.name) }
            for (sum in summaries) {
                money("person.${sum.personId}.lent", sum.lentByCurrency)
                money("person.${sum.personId}.borrowed", sum.borrowedByCurrency)
                money("person.${sum.personId}.net", sum.netByCurrency)
                put("person.${sum.personId}.open", sum.activeLoanCount.toString())
            }
            val members = summaries.map { MemberBalance(it.personId, it.personName, it.lentByCurrency, it.borrowedByCurrency) }
            money("group.1.net", groupNet(members))
        }

        write(latest)
    }

    private fun netWorthLoader(
        balanceRepository: AccountBalanceRepository,
        loanRepository: LoanRepository,
        profile: Long?,
        countLoans: Boolean,
    ): NetWorthLoader {
        val ignored = mockk<IgnoredAccountsStore>()
        every { ignored.keysFlow } returns flowOf(ignoredAccounts.toSet())
        val preferences = mockk<UserPreferencesRepository>()
        every { preferences.selectedProfileId } returns flowOf(profile)
        every { preferences.countLentBorrowedInNetWorth } returns flowOf(countLoans)
        return NetWorthLoader(balanceRepository, ignored, preferences, loanRepository)
    }

    private fun exportCycles() {
        data class C(val name: String, val day: LocalDate, val startDay: Int, val country: String = "US")
        val list = listOf(
            C("midMonth.after", today, 15),
            C("midMonth.before", LocalDate.of(2026, 11, 10), 15),
            C("midMonth.onStart", LocalDate.of(2026, 11, 15), 15),
            C("first", today, 1),
            C("day31.febMid", LocalDate.of(2027, 2, 15), 31),
            C("day31.feb28", LocalDate.of(2027, 2, 28), 31),
            C("day31.mar1", LocalDate.of(2027, 3, 1), 31),
            C("day31.leapFeb29", LocalDate.of(2028, 2, 29), 31),
            C("day31.jan30", LocalDate.of(2027, 1, 30), 31),
            C("day30.feb", LocalDate.of(2027, 2, 27), 30),
            C("day29.mar", LocalDate.of(2027, 3, 28), 29),
            C("clampLow", today, 0),
            C("clampHigh", today, 40),
            C("lastWorking.us.nov", LocalDate.of(2026, 11, 30), BudgetCycle.LAST_WORKING_DAY),
            C("lastWorking.us.dec1", LocalDate.of(2026, 12, 1), BudgetCycle.LAST_WORKING_DAY),
            C("lastWorking.us.jan", LocalDate.of(2027, 1, 29), BudgetCycle.LAST_WORKING_DAY),
            C("lastWorking.sa.jan", LocalDate.of(2027, 1, 29), BudgetCycle.LAST_WORKING_DAY, "SA"),
            C("lastWorking.ir.jul", LocalDate.of(2027, 7, 30), BudgetCycle.LAST_WORKING_DAY, "IR"),
            C("lastWorking.us.may", LocalDate.of(2027, 5, 20), BudgetCycle.LAST_WORKING_DAY),
        )
        for (c in list) {
            val locale = Locale("", c.country)
            val current = BudgetCycle.currentCycle(c.day, c.startDay, locale)
            val previous = BudgetCycle.previousCycle(current, c.startDay, locale)
            case("cycle.${c.name}", mapOf("today" to "${c.day}", "startDay" to "${c.startDay}", "country" to c.country)) {
                put("current", "${current.first}..${current.second}")
                put("previous", "${previous.first}..${previous.second}")
                // nextCycle and currentCycleStartYearMonth left the app (#1437); the cadence primitive stays.
                put("nextStart", BudgetCycle.nextCycleStart(current.first, c.startDay, locale).toString())
                put("samePointCutoff", samePointCutoff(previous, current.first, c.day).toString())
            }
        }
        case("cycle.lastWorkingDayOfMonth") {
            for (ym in listOf(YearMonth.of(2026, 11), YearMonth.of(2027, 1), YearMonth.of(2027, 7), YearMonth.of(2027, 10))) {
                for (country in listOf("US", "SA", "IR", "IN")) {
                    put("$ym.$country", BudgetCycle.lastWorkingDayOfMonth(ym, Locale("", country)).toString())
                }
            }
        }
    }

    private fun exportMinorUnits() {
        case("minorUnits") {
            for (c in listOf("INR", "USD", "JPY", "KRW", "JOD", "kwd", "IQD", "EUR")) {
                put("digits.$c", MinorUnits.digits(c).toString())
            }
            for ((plain, c) in listOf("450.00" to "INR", "1.235" to "JOD", "1.2" to "JOD", "-12.345" to "USD", "0.5" to "JPY", "1500" to "JPY", ".5" to "INR", "12" to "USD")) {
                put("fromPlain.$c.$plain", MinorUnits.fromPlain(plain, c)?.toString() ?: "null")
            }
            for ((minor, c) in listOf(45000L to "INR", 1235L to "JOD", -5L to "USD", 150000L to "JPY", 0L to "KWD")) {
                put("toPlain.$c.$minor", MinorUnits.toPlain(minor, c))
            }
        }
    }

    private fun exportFormatting() {
        case("format") {
            val amounts = listOf("0", "5", "10000", "1234567.891", "398.6", "0.004", "0.005", "0.015", "-2500.5", "-0.004", "99999999.995", "12.3456")
            // Every currency the app has a symbol for, plus codes it has no symbol or locale for.
            val others = listOf("CHF", "XYZ", "IQD", "LYD", "TND", "HKD", "NZD", "TWD", "ILS", "VND", "PHP", "XAF", "XOF", "XCD", "XPF")
            for (c in CurrencyFormatter.getSupportedCurrencies() + others) {
                for (a in amounts) {
                    // From a lakh up, the phone's ICU groups en-IN in lakhs (12,34,567) and a
                    // desktop JVM can't, so this test can't speak for the phone there.
                    if (c in setOf("INR", "NPR", "PKR") && BigDecimal(a).abs() >= BigDecimal(100_000)) continue
                    put("$c.$a", CurrencyFormatter.formatCurrency(BigDecimal(a), c, maskIfHidden = false))
                }
            }
            put(
                "byCurrency.mixed",
                CurrencyFormatter.formatByCurrency(
                    mapOf("INR" to Money(BigDecimal("500"), "INR"), "USD" to Money(BigDecimal("-600"), "USD"), "EUR" to Money(BigDecimal.ZERO, "EUR")),
                    maskIfHidden = false,
                ),
            )
            put("byCurrency.zero", CurrencyFormatter.formatByCurrency(mapOf("USD" to Money(BigDecimal("0.00"), "USD")), signPrefix = "-", maskIfHidden = false))
            put("byCurrency.empty", CurrencyFormatter.formatByCurrency(emptyMap(), maskIfHidden = false))
            put("byCurrency.signed", CurrencyFormatter.formatByCurrency(mapOf("EUR" to Money(BigDecimal("-200"), "EUR")), signPrefix = "-", maskIfHidden = false))
        }
    }

    private suspend fun exportConversion(convert: suspend (BigDecimal, String, String) -> BigDecimal?) {
        case("convert") {
            val samples = listOf(
                Triple("100", "USD", "INR"), Triple("45.99", "USD", "INR"), Triple("0.06", "USD", "INR"),
                Triple("1000", "INR", "USD"), Triple("41.6250", "INR", "USD"), Triple("1500", "JPY", "INR"),
                Triple("1001", "JPY", "USD"), Triple("45.99", "USD", "JPY"), Triple("1200.50", "INR", "JPY"),
                Triple("50", "EUR", "INR"), Triple("50", "INR", "EUR"), Triple("12.345", "INR", "inr"),
                Triple("-45.99", "USD", "INR"),
            )
            for ((amount, from, to) in samples) {
                put("$from.$to.$amount", convert(BigDecimal(amount), from, to)?.plain() ?: "null")
            }
            val byCurrency = linkedMapOf("INR" to BigDecimal("1000.50"), "USD" to BigDecimal("45.99"), "EUR" to BigDecimal("50"), "JPY" to BigDecimal("1500"))
            for (target in listOf("INR", "USD", "JPY")) {
                val estimate = convertedEstimate(byCurrency, target, convert)
                put("estimate.$target.total", estimate.total.plain())
                money("estimate.$target.leftOut", estimate.leftOut)
            }
        }
    }

    private suspend fun exportCounted() {
        val withSplits = database.transactionSplitDao().getTransactionsWithSplitsAllCurrencies(
            LocalDateTime.of(2000, 1, 1, 0, 0), LocalDateTime.of(2100, 1, 1, 0, 0),
        ).first().sortedBy { it.transaction.id }
        case("counted") {
            for (tw in withSplits) {
                val id = tw.transaction.id
                put("$id.counted", tw.transaction.countedAmount().plain())
                val cut = tw.forTotals()
                put("$id.forTotals", cut?.transaction?.amount?.plain() ?: "null")
                cut?.splits?.forEach { put("$id.split.${it.id}", it.amount.plain()) }
            }
        }
        // A split row cut directly, with awkward proportions.
        case("countedSplits") {
            val base = tx(900, E, "100.00", at(2026, 11, 1), loanId = 1, loanContribution = "33.33")
            val parts = listOf("33.33", "33.33", "33.34").mapIndexed { i, a ->
                TransactionSplitEntity(id = 900L + i, transactionId = 900, category = "C$i", amount = BigDecimal(a), createdAt = stamp)
            }
            TransactionWithSplits(base, parts).forTotals()!!.splits.forEach { put("inr.${it.id}", it.amount.plain()) }
            val jod = tx(901, E, "10.000", at(2026, 11, 1), currency = "JOD", lentSharesTotal = "3.333")
            val jodParts = listOf("1.111", "2.222", "6.667").mapIndexed { i, a ->
                TransactionSplitEntity(id = 910L + i, transactionId = 901, category = "C$i", amount = BigDecimal(a), createdAt = stamp)
            }
            TransactionWithSplits(jod, jodParts).forTotals()!!.splits.forEach { put("jod.${it.id}", it.amount.plain()) }
            val over = tx(902, E, "50", at(2026, 11, 1), loanId = 1, loanContribution = "80")
            put("overLent.counted", over.countedAmount().plain())
            put("overLent.forTotals", over.forTotals()?.amount?.plain() ?: "null")
        }
    }

    private suspend fun exportTransfers() {
        val all = database.transactionDao().getTransactionsBetweenDates(LocalDateTime.of(2000, 1, 1, 0, 0), LocalDateTime.of(2100, 1, 1, 0, 0)).first()
        case("transfers") {
            put("countedOnce", all.countingTransferPairsOnce { it }.map { it.id }.sorted().joinToString(","))
            all.filter { it.transactionType == TransactionType.TRANSFER }.sortedBy { it.id }
                .forEach { put("ledgerType.${it.id}", it.ledgerType().name) }
        }
    }

    private suspend fun exportAnalytics(latest: List<AccountBalanceEntity>, convert: suspend (BigDecimal, String, String) -> BigDecimal?) {
        val parentOf = categories.parentNameOf()
        case("categories") {
            parentOf.forEach { (child, parent) -> put("parentOf.$child", parent) }
            put("expand.Food", categories.expandWithChildren(listOf("Food")).sorted().joinToString(","))
            put("expand.Groceries", categories.expandWithChildren(listOf("Groceries")).sorted().joinToString(","))
            put("defaultType.cardOn", defaultTypeFilter(true).name)
            put("defaultType.cardOff", defaultTypeFilter(false).name)
            put("netOf.over", netOf(BigDecimal("10.00"), BigDecimal("12.5")).plain())
            put("netOf.null", netOf(BigDecimal("10.00"), null).plain())
        }
        val range = BudgetCycle.currentCycle(today, cycleStartDay)
        val hidden = ignoredAccounts.toSet()
        for (profile in listOf<Long?>(1, null)) {
            for (unified in listOf(false, true)) {
                val loaded = if (unified) {
                    database.transactionSplitDao().getTransactionsWithSplitsAllCurrencies(range.first.atStartOfDay(), range.second.atTime(23, 59, 59)).first()
                } else {
                    database.transactionSplitDao().getTransactionsWithSplitsFiltered(range.first.atStartOfDay(), range.second.atTime(23, 59, 59), "INR").first()
                }
                // AnalyticsViewModel.scopeTransactions: the profile, then the account_prefs
                // "hidden_accounts" set (the ignored accounts, without their linked cards).
                val keptIds = filterTransactionsByProfile(loaded.map { it.transaction }, profile, buildProfileAccountKeys(latest)).map { it.id }.toSet()
                val scoped = loaded.filter { tw -> tw.transaction.id in keptIds && "${tw.transaction.bankName}_${tw.transaction.accountNumber}" !in hidden }
                val amountOf: suspend (TransactionEntity) -> BigDecimal? = { tx -> if (unified) convert(tx.amount, tx.currency, "INR") else tx.amount }
                for (filter in TransactionTypeFilter.entries) {
                    val rows = analyticsRowsFor(scoped, filter)
                    val name = "analytics.${profile ?: "all"}.${if (unified) "unifiedINR" else "INR"}.$filter"
                    val params = mapOf(
                        "profileId" to (profile?.toString() ?: "all"), "currency" to "INR", "unified" to unified.toString(),
                        "filter" to filter.name, "cycleStartDay" to "$cycleStartDay", "today" to "$today",
                    )
                    case(name, params) {
                        put("window", "${range.first}..${range.second}")
                        put("scoped", scoped.map { it.transaction.id }.sorted().joinToString(","))
                        put("rows", rows.map { it.transaction.id }.joinToString(","))
                        rows.forEach { tw ->
                            put("row.${tw.transaction.id}.amount", tw.transaction.amount.plain())
                            tw.getAmountByCategory().forEach { (cat, amount) -> put("row.${tw.transaction.id}.category.$cat", amount.plain()) }
                        }
                        for (categoryFilter in listOf<String?>(null, "Food")) {
                            val set = categoryFilter?.let { categories.expandWithChildren(listOf(it)) }
                            val refunds = refundNetting(scoped, filter, set, parentOf - listOfNotNull(categoryFilter), amountOf)
                            val p = "refunds.${categoryFilter ?: "any"}"
                            put("$p.total", refunds.total.plain())
                            refunds.byCategory.forEach { (k, v) -> put("$p.category.$k", v.plain()) }
                            refunds.byAccount.forEach { (k, v) -> put("$p.account.$k", v.plain()) }
                            refunds.byMerchant.forEach { (k, v) -> put("$p.merchant.$k", v.plain()) }
                            refunds.byDay.forEach { (k, v) -> put("$p.day.$k", v.plain()) }
                        }
                    }
                }
            }
        }
    }

    private suspend fun write(latest: List<AccountBalanceEntity>) {
        // As stored, so money back's totals are the ones the phone derived.
        val stored = transactions.map { database.transactionDao().getTransactionById(it.id) ?: it }
        val backup = PennyWiseBackup(
            created = "2026-11-20T08:00:00",
            metadata = BackupMetadata(exportId = "golden", appVersion = "golden", databaseVersion = SCHEMA_VERSION, device = "golden"),
            database = DatabaseSnapshot(
                transactions = stored,
                categories = categories,
                cards = cards,
                accountBalances = balances,
                exchangeRates = rates,
                transactionSplits = splits,
                loans = loans,
                profiles = profiles,
                loanShares = loanShares,
                people = people,
                refundLinks = refundLinks,
                peopleGroups = peopleGroups,
                peopleGroupMembers = peopleGroupMembers,
                peopleGroupBills = peopleGroupBills,
                borrowedBills = borrowedBills,
            ),
            preferences = PreferencesSnapshot(app = AppPreferences(ignoredAccounts = ignoredAccounts), settings = settings),
        )
        // Every parser's bank name and currency, first registered wins (getParserByName):
        // an account that isn't MANUAL takes its bank's currency (resolveAccountCurrency).
        val bankCurrencies = linkedMapOf<String, String>()
        BankParserFactory.getAllParsers().forEach { bankCurrencies.putIfAbsent(it.getBankName(), it.getCurrency()) }
        val expected = buildJsonObject {
            put("_note", "Generated by WebGoldenExportTest in the PennyWise app. Synthetic data only; do not edit by hand.")
            put("today", today.toString())
            put("bankCurrencies", JsonObject(bankCurrencies.mapValues { JsonPrimitive(it.value) }))
            put(
                "cases",
                JsonObject(
                    cases.mapValues { (_, c) ->
                        buildJsonObject {
                            put("params", JsonObject(c.first.mapValues { JsonPrimitive(it.value) }))
                            put("figures", JsonObject(c.second.mapValues { JsonPrimitive(it.value) }))
                        }
                    },
                ),
            )
        }
        val pretty = kotlinx.serialization.json.Json { prettyPrint = true }
        val dir = (System.getProperty("pennywise.golden.dir") ?: System.getenv("PENNYWISE_GOLDEN_DIR"))
            ?.takeIf { it.isNotBlank() }?.let(::File)
            ?: kotlin.io.path.createTempDirectory("pennywise-golden").toFile()
        dir.mkdirs()
        File(dir, "backup.json").writeText(backupJson.encodeToString(PennyWiseBackup.serializer(), backup) + "\n")
        File(dir, "expected.json").writeText(pretty.encodeToString(JsonObject.serializer(), expected) + "\n")
        assertTrue(latest.isNotEmpty() && cases.size > 50)
    }

    private companion object {
        const val ALPHA = "Alpha Bank"
        const val BETA = "Beta Bank"
        const val GAMMA = "Gamma Bank"
        const val DELTA = "Delta Bank"
        const val EPSILON = "Epsilon Bank"
        const val ZETA = "Zeta Bank"
        const val OMEGA = "Omega Bank"
        const val YEN = "Yen Bank"
        const val KAPPA = "Kappa Bank"
    }
}
