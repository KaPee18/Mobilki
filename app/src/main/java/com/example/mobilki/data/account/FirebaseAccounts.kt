package com.example.mobilki.data.account

import com.example.mobilki.domain.*
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

class FirebaseAccounts(private val auth: FirebaseAuth) : Accounts {
    private val mutableState = MutableStateFlow(AccountState(configured = true, user = auth.currentUser?.toAccount()))
    override val state = mutableState.asStateFlow()
    private val syncReports = mutableMapOf<String, Pair<Int, String>>()
    // Application-owned service: the listener intentionally lives for the entire process.
    private val listener = FirebaseAuth.AuthStateListener { publishUser() }
    init { auth.addAuthStateListener(listener) }

    private fun publishUser(refresh: Boolean = false) {
        val user = auth.currentUser?.toAccount()
        val previous = state.value.user
        if (previous != user || refresh) syncReports.clear()
        mutableState.update { it.copy(user = user,
            syncMessage = syncReports.values.maxByOrNull { report -> report.first }?.second,
            sessionRevision = it.sessionRevision + if (refresh) 1 else 0) }
    }
    override suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
        publishUser()
    }
    override suspend fun register(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).await()
        publishUser()
    }
    override suspend fun sendVerificationEmail() {
        val user = checkNotNull(auth.currentUser) { "Zaloguj się, aby potwierdzić adres." }
        if (user.isEmailVerified) return
        auth.setLanguageCode("pl")
        user.sendEmailVerification().await()
    }
    override suspend fun refreshVerification() {
        val user = auth.currentUser ?: return
        val uid = user.uid
        user.reload().await()
        if (auth.currentUser?.uid != uid) return
        // Firestore reads email_verified from the ID token, not the local FirebaseUser flag.
        auth.currentUser!!.getIdToken(true).await()
        if (auth.currentUser?.uid == uid) publishUser(refresh = true)
    }
    override suspend fun resetPassword(email: String) { auth.sendPasswordResetEmail(email).await() }
    override fun signOut() { auth.signOut(); publishUser() }
    fun reportSync(uid: String, channel: String, message: String?, priority: Int = 0) {
        if (state.value.verifiedUser?.uid != uid) return
        if (message == null) syncReports.remove(channel) else syncReports[channel] = priority to message
        val notice = syncReports.values.maxByOrNull { it.first }?.second
        mutableState.update { if (it.verifiedUser?.uid == uid) it.copy(syncMessage = notice) else it }
    }
}

private fun FirebaseUser.toAccount() = AccountUser(uid, email, isEmailVerified)

fun accountError(failure: Exception): String {
    if (failure is com.google.firebase.FirebaseException && failure.message?.contains("CONFIGURATION_NOT_FOUND") == true) {
        return "Firebase Authentication nie jest skonfigurowane. W konsoli Firebase otwórz Authentication i włącz E-mail/hasło."
    }
    return when (failure) {
        is FirebaseNetworkException -> "Brak połączenia. Sprawdź internet i spróbuj ponownie."
        is FirebaseTooManyRequestsException -> "Zbyt wiele prób. Poczekaj chwilę i spróbuj ponownie."
        is FirebaseAuthWeakPasswordException -> "Hasło jest zbyt słabe. Użyj co najmniej 6 znaków i spełnij wymagania projektu."
        is FirebaseAuthUserCollisionException -> "Nie można utworzyć konta z tym adresem. Spróbuj logowania lub resetu hasła."
        is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException -> "Nieprawidłowy e-mail lub hasło."
        is FirebaseAuthException -> when (failure.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" -> "Logowanie e-mail/hasło nie jest włączone w projekcie Firebase."
            "ERROR_INVALID_API_KEY", "ERROR_APP_NOT_AUTHORIZED" -> "Konfiguracja Firebase jest nieprawidłowa. Sprawdź google-services.json."
            else -> "Nie udało się uwierzytelnić. Spróbuj ponownie."
        }
        else -> "Nie udało się wykonać operacji. Spróbuj ponownie."
    }
}
