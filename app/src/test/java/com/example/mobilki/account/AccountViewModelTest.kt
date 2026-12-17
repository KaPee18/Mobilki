package com.example.mobilki.account

import androidx.lifecycle.ViewModelStore
import com.example.mobilki.domain.UnconfiguredAccounts
import com.example.mobilki.feature.account.AccountViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }
    private fun model(accounts: com.example.mobilki.domain.Accounts) = AccountViewModel(accounts).also { store.put("account", it) }

    @Test fun `invalid email and short registration password never call authentication`() = runTest(dispatcher) {
        val accounts = FakeAccounts()
        val model = model(accounts)
        model.register("invalid", "123456")
        assertNotNull(model.state.value.message)
        model.register("a@example.com", "123")
        assertNull(accounts.lastAction)
        assertFalse(model.state.value.busy)
    }
    @Test fun `sign in trims email preserves session and logout clears it`() = runTest(dispatcher) {
        val accounts = FakeAccounts()
        val model = model(accounts)
        model.signIn("  user@example.com  ", "a-valid-password")
        advanceUntilIdle()
        assertEquals("user@example.com", accounts.lastEmail)
        assertEquals("signIn", accounts.lastAction)
        assertNotNull(model.state.value.account.user)
        assertFalse(model.state.value.busy)
        model.signOut(); runCurrent()
        assertNull(model.state.value.account.user)
    }
    @Test fun `reset does not disclose whether email is registered`() = runTest(dispatcher) {
        val accounts = FakeAccounts()
        val model = model(accounts)
        model.resetPassword("a@example.com"); advanceUntilIdle()
        assertEquals("reset", accounts.lastAction)
        assertTrue(model.state.value.message!!.startsWith("Jeśli konto istnieje"))
    }
    @Test fun `registration sends verification and prevents repeated sends during cooldown`() = runTest(dispatcher) {
        val accounts = FakeAccounts()
        val model = model(accounts)
        model.register("new@example.com", "a-valid-password"); runCurrent()
        assertEquals(1, accounts.verificationSends)
        assertFalse(model.state.value.account.user!!.emailVerified)
        assertEquals(60, model.state.value.resendSeconds)
        model.sendVerification(); runCurrent()
        assertEquals(1, accounts.verificationSends)
        advanceTimeBy(60_001); runCurrent()
        model.sendVerification(); runCurrent()
        assertEquals(2, accounts.verificationSends)
    }
    @Test fun `failed verification send retains account and permits retry`() = runTest(dispatcher) {
        val accounts = FakeAccounts().apply { verificationSendFails = true }
        val model = model(accounts)
        model.register("new@example.com", "a-valid-password"); runCurrent()
        assertNotNull(model.state.value.account.user)
        assertNull(model.state.value.account.verifiedUser)
        assertEquals(0, model.state.value.resendSeconds)
        assertTrue(model.state.value.message!!.startsWith("Konto zostało utworzone"))
        assertFalse(model.state.value.message!!.contains("private error"))
        accounts.verificationSendFails = false
        model.sendVerification(); runCurrent()
        assertEquals(2, accounts.verificationSends)
        assertEquals(60, model.state.value.resendSeconds)
    }
    @Test fun `verification check unlocks import only after confirmation`() = runTest(dispatcher) {
        val accounts = FakeAccounts().apply { login("a", verified = false) }
        var imports = 0
        val model = AccountViewModel(accounts) { imports++ }.also { store.put("account", it) }
        model.importLocal(); runCurrent()
        assertEquals(0, imports)
        model.refreshVerification(); runCurrent()
        assertNull(model.state.value.account.verifiedUser)
        accounts.markVerifiedOnRefresh = true
        model.refreshVerification(); runCurrent()
        assertNotNull(model.state.value.account.verifiedUser)
        model.importLocal(); runCurrent()
        assertEquals(1, imports)
    }
    @Test fun `automatic checks skip signed out and already verified sessions`() = runTest(dispatcher) {
        val accounts = FakeAccounts()
        val model = model(accounts)
        model.refreshVerification(automatic = true); runCurrent()
        accounts.login("a"); runCurrent()
        model.refreshVerification(automatic = true); runCurrent()
        assertEquals(0, accounts.verificationRefreshes)
        accounts.login("a", verified = false); runCurrent()
        model.refreshVerification(automatic = true); runCurrent()
        assertEquals(1, accounts.verificationRefreshes)
    }
    @Test fun `missing Firebase configuration fails gracefully without calling cloud`() = runTest(dispatcher) {
        val model = model(UnconfiguredAccounts())
        model.signIn("a@example.com", "password")
        assertFalse(model.state.value.account.configured)
        assertFalse(model.state.value.busy)
        assertEquals("Najpierw skonfiguruj Firebase.", model.state.value.message)
    }
}
