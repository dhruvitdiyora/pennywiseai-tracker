package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.di.DatabaseCallback
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDateTime

/** Signing in on the phone (email and password, Google) against [FakeSyncServer]; made-up accounts only. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WebSyncSignInTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val trigger = mockk<WebSyncTrigger>(relaxed = true)
    private val google = mockk<GoogleIdTokenSource>()
    private lateinit var engine: SyncEngine
    private lateinit var repository: WebSyncRepository

    private val site = "https://pennywise.example.test/"
    private val webClient = "test-web-client.apps.example.test"

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        every { google.isAvailable } returns true
        engine = SyncEngine(db, api, tokens, FakePreferences(), FakeClock(), "test", balancesOf(db))
        repository = WebSyncRepository(db, api, tokens, trigger, google)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun addTransaction(id: Long) = db.transactionDao().insertTransaction(
        TransactionEntity(
            id = id,
            amount = BigDecimal("12.50"),
            merchantName = "Example Cafe",
            category = "Food",
            transactionType = TransactionType.EXPENSE,
            dateTime = LocalDateTime.of(2026, 12, 8, 13, 10),
            transactionHash = "h$id",
            currency = "EUR",
        ),
    )

    @Test
    fun `the site's options come from its config`() = runBlocking {
        assertEquals(SiteCheck.Ready("https://pennywise.example.test", password = true, googleClientId = null), repository.checkSite(site))
        server.googleClientId = webClient
        assertEquals(SiteCheck.Ready("https://pennywise.example.test", password = true, googleClientId = webClient), repository.checkSite(site))
        server.oldServer = true
        assertEquals(SiteCheck.CodeOnly("https://pennywise.example.test"), repository.checkSite(site))
        assertEquals(SiteCheck.BadUrl, repository.checkSite("http://pennywise.example.test"))
    }

    @Test
    fun `email and password - signed in, token kept, first full sync starts at once`() = runBlocking {
        addTransaction(1)
        assertEquals(PairResult.Paired, repository.signIn(site, " Owner@Example.test ", FakeSyncServer.PASSWORD, "Test phone"))
        verify { trigger.syncNow() }
        val status = repository.status.first()
        assertTrue(status.paired)
        assertTrue(status.firstSyncPending)
        assertEquals("owner@example.test", status.accountEmail)
        assertEquals(SyncSignIn.PASSWORD, status.signInMethod)
        assertEquals("password", server.signInMethods[FakeSyncServer.DEVICE])
        assertTrue(tokens.token!!.startsWith("pws_test_"))
        // It syncs on its own from here: the run the trigger starts sends the phone's rows.
        assertTrue(engine.run(SyncEngine.Reason.MANUAL) is SyncEngine.Outcome.Synced)
        assertEquals(1, server.live("transactions").size)
    }

    @Test
    fun `a wrong password keeps the phone signed out`() = runBlocking {
        assertEquals(PairResult.WrongPassword, repository.signIn(site, FakeSyncServer.EMAIL, "not-the-password", "Test phone"))
        assertEquals(PairResult.BadEmail, repository.signIn(site, "not an email", FakeSyncServer.PASSWORD, "Test phone"))
        assertFalse(repository.status.first().paired)
        assertNull(tokens.token)
        verify(exactly = 0) { trigger.syncNow() }
    }

    @Test
    fun `Google - the site's web client id goes to Credential Manager, the token to the site`() = runBlocking {
        server.googleClientId = webClient
        coEvery { google.idToken(any(), webClient) } returns GoogleIdTokenResult.Token(FakeSyncServer.GOOGLE_TOKEN)
        assertEquals(PairResult.Paired, repository.signInWithGoogle(context, site, webClient, "Test phone"))
        val status = repository.status.first()
        assertTrue(status.paired)
        assertEquals(SyncSignIn.GOOGLE, status.signInMethod)
        assertEquals("owner@example.test", status.accountEmail)
        assertEquals("google", server.signInMethods[FakeSyncServer.DEVICE])
    }

    @Test
    fun `Google - no account here, cancelled, not set up, refused`() = runBlocking {
        server.googleClientId = webClient
        coEvery { google.idToken(any(), any()) } returns GoogleIdTokenResult.Token(FakeSyncServer.STRANGER_TOKEN)
        assertEquals(PairResult.NeedsInvite, repository.signInWithGoogle(context, site, webClient, "Test phone"))
        coEvery { google.idToken(any(), any()) } returns GoogleIdTokenResult.Token("forged")
        assertEquals(PairResult.GoogleRefused, repository.signInWithGoogle(context, site, webClient, "Test phone"))
        coEvery { google.idToken(any(), any()) } returns GoogleIdTokenResult.Cancelled
        assertEquals(PairResult.GoogleCancelled, repository.signInWithGoogle(context, site, webClient, "Test phone"))
        coEvery { google.idToken(any(), any()) } returns GoogleIdTokenResult.NotConfigured
        assertEquals(PairResult.GoogleNotConfigured, repository.signInWithGoogle(context, site, webClient, "Test phone"))
        every { google.isAvailable } returns false
        assertEquals(PairResult.GoogleRefused, repository.signInWithGoogle(context, site, webClient, "Test phone"))
        assertFalse(repository.status.first().paired)
        assertNull(tokens.token)
    }

    @Test
    fun `a code still pairs, and an older site's account is read from status`() = runBlocking {
        server.oldServer = true
        assertEquals(PairResult.Paired, repository.pair(site, "k7qm-4xrt", "Test phone"))
        val status = repository.status.first()
        assertEquals(SyncSignIn.CODE, status.signInMethod)
        assertEquals("owner@example.test", status.accountEmail)
    }

    @Test
    fun `signing out forgets the token and the account, and the server drops the device`() = runBlocking {
        repository.signIn(site, FakeSyncServer.EMAIL, FakeSyncServer.PASSWORD, "Test phone")
        val token = tokens.token
        repository.unpair()
        val status = repository.status.first()
        assertFalse(status.paired)
        assertNull(status.accountEmail)
        assertNull(tokens.token)
        assertEquals(SyncEngine.Outcome.NotPaired, engine.run(SyncEngine.Reason.MANUAL))
        // The old token is refused now.
        assertTrue(runCatching { api.status("https://pennywise.example.test", token!!) }.isFailure)
    }
}
