package com.example.mobilki.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class AccountUser(val uid: String, val email: String?, val emailVerified: Boolean = false)
data class AccountState(
    val configured: Boolean,
    val user: AccountUser? = null,
    val syncMessage: String? = null,
    val sessionRevision: Long = 0,
) {
    val verifiedUser: AccountUser? get() = user?.takeIf { it.emailVerified }
}

interface Accounts {
    val state: StateFlow<AccountState>
    suspend fun signIn(email: String, password: String)
    suspend fun register(email: String, password: String)
    suspend fun sendVerificationEmail()
    suspend fun refreshVerification()
    suspend fun resetPassword(email: String)
    fun signOut()
}

class UnconfiguredAccounts : Accounts {
    override val state = MutableStateFlow(AccountState(configured = false))
    private fun unavailable(): Nothing = error("Firebase nie jest skonfigurowany.")
    override suspend fun signIn(email: String, password: String) = unavailable()
    override suspend fun register(email: String, password: String) = unavailable()
    override suspend fun resetPassword(email: String) = unavailable()
    override suspend fun sendVerificationEmail() = unavailable()
    override suspend fun refreshVerification() = unavailable()
    override fun signOut() = Unit
}

/** Each operation receives an explicit owner; favorite records are never shared between accounts. */
interface AccountFavorites {
    fun observeTeams(uid: String): Flow<List<Team>>
    fun observeCompetitions(uid: String): Flow<List<SearchCompetition>>
    suspend fun setTeam(uid: String, team: Team, favorite: Boolean)
    suspend fun setCompetition(uid: String, competition: SearchCompetition, favorite: Boolean)
}
