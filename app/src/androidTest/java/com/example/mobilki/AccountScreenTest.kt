package com.example.mobilki

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.mobilki.domain.AccountState
import com.example.mobilki.domain.AccountUser
import com.example.mobilki.feature.account.AccountScreen
import com.example.mobilki.feature.account.AccountUiState
import com.example.mobilki.ui.theme.MobilkiTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AccountScreenTest {
    @get:Rule val compose = createComposeRule()
    private val state = MutableStateFlow(AccountUiState(AccountState(configured = true)))
    private var lastAction: String? = null
    private var lastEmail: String? = null
    private var lastPassword: String? = null
    private fun content() {
        compose.setContent {
            val ui by state.collectAsState()
            MobilkiTheme {
                AccountScreen(ui,
                    { email, password -> lastAction = "login"; lastEmail = email; lastPassword = password },
                    { email, password -> lastAction = "register"; lastEmail = email; lastPassword = password },
                    { lastAction = "reset"; lastEmail = it },
                    { lastAction = "logout"; state.value = AccountUiState(AccountState(true)) },
                    { lastAction = "import" }, {},
                    { lastAction = "send-verification"; state.value = state.value.copy(resendSeconds = 60) },
                    { lastAction = "check-verification" })
            }
        }
    }
    @Test fun missingAuthenticationConfigurationShowsActionableErrorWithoutRawServerMessage() {
        val error = com.example.mobilki.data.account.accountError(
            com.google.firebase.FirebaseException("An internal error has occurred. [ CONFIGURATION_NOT_FOUND ]"))
        assertTrue(error.contains("Authentication"))
        assertTrue(error.contains("E-mail/hasło"))
        assertFalse(error.contains("An internal error"))
    }
    @Test fun loginFormSubmitsCredentialsAndPasswordIsMasked() {
        content()
        compose.onNodeWithTag("submit-login").assertIsNotEnabled()
        compose.onNodeWithTag("login-email").performTextInput("user@example.com")
        compose.onNodeWithTag("login-password").performTextInput("safe-test-password")
        compose.onNodeWithTag("login-password").assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password))
        compose.onNodeWithTag("submit-login").performScrollTo().performClick()
        assertEquals("login", lastAction)
        assertEquals("user@example.com", lastEmail)
        assertEquals("safe-test-password", lastPassword)
    }
    @Test fun registrationUsesSeparateActionAndResetUsesEnteredEmail() {
        content()
        compose.onNodeWithText("Rejestracja").performClick()
        compose.onNodeWithTag("login-email").performTextInput("new@example.com")
        compose.onNodeWithTag("login-password").performTextInput("safe-test-password")
        compose.onNodeWithTag("submit-login").performScrollTo().performClick()
        assertEquals("register", lastAction)
        compose.onNodeWithText("Nie pamiętam hasła").performScrollTo().performClick()
        assertEquals("reset", lastAction)
        assertEquals("new@example.com", lastEmail)
    }
    @Test fun unverifiedAccountShowsVerificationActionsAndHidesImport() {
        state.value = AccountUiState(AccountState(true, AccountUser("a", "a@example.com")))
        content()
        compose.onNodeWithTag("verification-required").assertIsDisplayed()
        compose.onNodeWithTag("import-favorites").assertDoesNotExist()
        compose.onNodeWithTag("check-verification").performScrollTo().performClick()
        assertEquals("check-verification", lastAction)
        compose.onNodeWithTag("resend-verification").performScrollTo().performClick()
        assertEquals("send-verification", lastAction)
        compose.onNodeWithTag("resend-verification").assertIsNotEnabled()
        compose.runOnIdle { state.value = state.value.copy(account = state.value.account.copy(
            user = state.value.account.user!!.copy(emailVerified = true))) }
        compose.onNodeWithTag("verification-required").assertDoesNotExist()
        compose.onNodeWithTag("import-favorites").performScrollTo().assertIsDisplayed()
    }

    @Test fun signedInUserCanImportFavoritesAndLogOut() {
        state.value = AccountUiState(AccountState(true, AccountUser("a", "a@example.com", emailVerified = true)))
        content()
        compose.onNodeWithTag("account-email").assertTextEquals("a@example.com")
        compose.onNodeWithTag("import-favorites").performClick()
        assertEquals("import", lastAction)
        compose.onNodeWithTag("sign-out").performClick()
        assertEquals("logout", lastAction)
        compose.onNodeWithTag("login-email").assertExists()
        compose.onNodeWithTag("account-email").assertDoesNotExist()
    }
}
