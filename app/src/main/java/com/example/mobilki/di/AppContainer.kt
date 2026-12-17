package com.example.mobilki.di

import android.content.Context
import androidx.room.Room
import com.example.mobilki.BuildConfig
import com.example.mobilki.data.DefaultFootballRepository
import com.example.mobilki.data.local.FootballDatabase
import com.example.mobilki.data.remote.FootballDataSource
import com.example.mobilki.data.remote.createFootballDataApi
import com.example.mobilki.domain.FootballRepository
import com.example.mobilki.domain.Accounts
import com.example.mobilki.domain.UnconfiguredAccounts
import com.example.mobilki.data.account.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/** Constructor injection with one application-owned graph; no dependencies are created in composables. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val hasApiKey = BuildConfig.DEBUG && BuildConfig.FOOTBALL_DATA_TOKEN.isNotBlank()
    private val database by lazy {
        Room.databaseBuilder(appContext, FootballDatabase::class.java, "football-data-v4.db")
            .addMigrations(FootballDatabase.MIGRATION_1_2, FootballDatabase.MIGRATION_2_3)
            .build()
    }
    private val firebaseApp: FirebaseApp? by lazy { FirebaseApp.initializeApp(appContext) }
    val accounts: Accounts by lazy {
        firebaseApp?.let { FirebaseAccounts(FirebaseAuth.getInstance(it)) } ?: UnconfiguredAccounts()
    }
    private val localRepository: FootballRepository by lazy {
        DefaultFootballRepository(
            source = FootballDataSource(createFootballDataApi({ BuildConfig.FOOTBALL_DATA_TOKEN }), { hasApiKey }),
            store = database.footballDao(),
        )
    }

    private val accountRepository: AccountFootballRepository? by lazy {
        val app = firebaseApp
        val auth = accounts as? FirebaseAccounts
        if (app == null || auth == null) null else AccountFootballRepository(localRepository, auth,
            FirestoreFavorites(FirebaseFirestore.getInstance(app), auth))
    }
    val repository: FootballRepository get() = accountRepository ?: localRepository
    suspend fun importLocalFavorites() { checkNotNull(accountRepository).importLocalFavorites() }
}
