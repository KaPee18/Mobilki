package com.example.mobilki.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mobilki.data.account.accountError
import com.example.mobilki.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class AccountUiState(
    val account: AccountState = AccountState(configured = false),
    val busy: Boolean = false,
    val message: String? = null,
    val resendSeconds: Int = 0,
)

class AccountViewModel(private val accounts: Accounts, private val importFavorites: suspend () -> Unit = {}) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountUiState(account = accounts.state.value))
    val state = mutableState.asStateFlow()
    private var cooldownJob: Job? = null
    private var cooldownUid: String? = null
    init {
        viewModelScope.launch { accounts.state.collect { account ->
            if (cooldownUid != account.user?.uid || account.user?.emailVerified == true) {
                cooldownJob?.cancel()
                mutableState.update { it.copy(resendSeconds = 0) }
            }
            mutableState.update { old -> old.copy(account = account,
                message = old.message.takeIf { old.account.user?.uid == account.user?.uid }) }
        } }
    }

    fun signIn(email: String, password: String) = authenticate(email, password, false)
    fun register(email: String, password: String) = authenticate(email, password, true)
    private fun authenticate(email: String, password: String, register: Boolean) {
        val address = email.trim()
        if (!validEmail(address) || password.isEmpty() || (register && password.length < 6)) {
            mutableState.update { it.copy(message = if (register) "Podaj poprawny e-mail i hasło o długości co najmniej 6 znaków."
                else "Podaj poprawny e-mail i hasło.") }
            return
        }
        perform {
            if (!register) { accounts.signIn(address, password); null }
            else {
                accounts.register(address, password)
                try {
                    accounts.sendVerificationEmail()
                    startCooldown()
                    "Wysłaliśmy link potwierdzający adres. Sprawdź skrzynkę i folder Spam."
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) {
                    "Konto zostało utworzone, ale nie udało się wysłać linku. ${accountError(failure)}"
                }
            }
        }
    }
    fun sendVerification() {
        val user = accounts.state.value.user ?: return
        if (user.emailVerified || state.value.resendSeconds > 0) return
        perform {
            accounts.sendVerificationEmail()
            startCooldown()
            "Wysłaliśmy link potwierdzający adres. Sprawdź także folder Spam."
        }
    }
    fun refreshVerification(automatic: Boolean = false) {
        val user = accounts.state.value.user ?: return
        if (automatic && user.emailVerified) return
        perform {
            accounts.refreshVerification()
            if (accounts.state.value.verifiedUser != null) "Adres e-mail został potwierdzony. Ulubione konta są dostępne."
            else if (automatic) null else "Adres nie jest jeszcze potwierdzony. Kliknij link w wiadomości i sprawdź ponownie."
        }
    }
    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownUid = accounts.state.value.user?.uid
        mutableState.update { it.copy(resendSeconds = 60) }
        cooldownJob = viewModelScope.launch {
            repeat(60) { delay(1_000); mutableState.update { it.copy(resendSeconds = (it.resendSeconds - 1).coerceAtLeast(0)) } }
        }
    }
    fun resetPassword(email: String) {
        val address = email.trim()
        if (!validEmail(address)) { mutableState.update { it.copy(message = "Podaj e-mail konta, aby zresetować hasło.") }; return }
        perform { accounts.resetPassword(address); "Jeśli konto istnieje, otrzymasz e-mail z instrukcją resetu hasła." }
    }
    fun signOut() { if (!state.value.busy) { accounts.signOut(); mutableState.update { it.copy(message = null) } } }
    fun importLocal() {
        if (accounts.state.value.verifiedUser == null) {
            mutableState.update { it.copy(message = "Najpierw potwierdź adres e-mail.") }; return
        }
        perform { importFavorites(); "Skopiowano ulubione na konto. Stan zapisu w chmurze zobaczysz powyżej." }
    }

    private fun perform(operation: suspend () -> String?) {
        if (state.value.busy) return
        if (!accounts.state.value.configured) { mutableState.update { it.copy(message = "Najpierw skonfiguruj Firebase.") }; return }
        mutableState.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try { val message = withTimeout(30_000) { operation() }; mutableState.update { it.copy(account = accounts.state.value, message = message) } }
            catch (_: TimeoutCancellationException) { mutableState.update { it.copy(account = accounts.state.value, message = "Serwer nie odpowiedział na czas. Spróbuj ponownie.") } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { mutableState.update { it.copy(account = accounts.state.value, message = accountError(failure)) } }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }
}

internal fun validEmail(value: String): Boolean = value.length in 3..254 &&
    Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(value)
