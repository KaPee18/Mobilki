package com.example.mobilki

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mobilki.data.account.FirebaseAccounts
import com.example.mobilki.data.account.FirestoreFavorites
import com.example.mobilki.domain.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

/** Opt-in cloud test. Never sends email; uses an isolated, temporary, unverified account. */
class FirebaseLiveIntegrationTest {
    private fun stage(message: String) {
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
            putString("stream", "\nFirebase live: $message\n")
        })
    }
    private suspend fun denied(operation: suspend () -> Unit) {
        try {
            withTimeout(20_000) { operation() }
            fail("Firestore zezwala na dostęp bez potwierdzonego adresu. Opublikuj aktualne firestore.rules.")
        } catch (failure: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, failure.code)
        }
    }

    @Test fun unverifiedEmailCannotAccessCloudFavorites() = runBlocking {
        assumeTrue("Enable explicitly with -e firebaseLive true",
            InstrumentationRegistry.getArguments().getString("firebaseLive") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val default = FirebaseApp.initializeApp(context) ?: error("Brak konfiguracji Firebase")
        val originalUid = FirebaseAuth.getInstance(default).currentUser?.uid
        val app = FirebaseApp.initializeApp(context, default.options, "verification-test-${UUID.randomUUID()}")
        val auth = FirebaseAuth.getInstance(app)
        val accounts = FirebaseAccounts(auth)
        val db = FirebaseFirestore.getInstance(app)
        db.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        val favorites = FirestoreFavorites(db, accounts)
        val email = "android-test-${UUID.randomUUID()}@example.com"
        val password = "T3st!${UUID.randomUUID()}aA"
        val createdDocuments = mutableListOf<DocumentReference>()
        var uid: String? = null
        try {
            withTimeout(120_000) {
                stage("tymczasowe konto bez potwierdzonego e-maila; bez wysyłania wiadomości")
                // Email dispatch belongs to the registration UI, not this authentication-only call.
                withTimeout(30_000) { accounts.register(email, password) }
                val owner = checkNotNull(auth.currentUser).uid.also { uid = it }
                accounts.state.first { it.user?.uid == owner }
                withTimeout(15_000) { accounts.refreshVerification() }
                assertNull(accounts.state.value.verifiedUser)
                assertFalse(accounts.state.value.user!!.emailVerified)
                stage("blokada zapisu przez adapter aplikacji")
                try {
                    favorites.setTeam(owner, Team(providerId(86), "Real Madrid CF", "Spain", null), true)
                    fail("Adapter musi wymagać potwierdzonego e-maila")
                } catch (_: IllegalStateException) { }

                stage("serwer odrzuca odczyt dokumentu i całej listy")
                val root = db.collection("users").document(owner)
                val team = root.collection("favoriteTeams").document(providerId(86))
                denied { team.get(Source.SERVER).await() }
                denied { root.collection("favoriteTeams").get(Source.SERVER).await() }
                denied { root.collection("favoriteCompetitions").get(Source.SERVER).await() }

                stage("serwer odrzuca zapis nawet po pominięciu adaptera aplikacji")
                val league = root.collection("favoriteCompetitions").document(providerId(2014))
                denied {
                    team.set(mapOf("name" to "Real Madrid CF", "country" to "Spain", "logo" to null)).await()
                    createdDocuments += team
                }
                denied {
                    league.set(mapOf("name" to "Primera Division", "country" to "Spain")).await()
                    createdDocuments += league
                }
                assertEquals(originalUid, FirebaseAuth.getInstance(default).currentUser?.uid)
                stage("blokada niepotwierdzonego konta sprawdzona")
            }
        } finally {
            withContext(NonCancellable) {
                stage("sprzątanie danych i tymczasowego konta")
                try {
                    for (ref in createdDocuments) withTimeout(10_000) { ref.delete().await() }
                } finally {
                    (uid ?: auth.currentUser?.uid)?.let { owner ->
                        withTimeout(20_000) {
                            if (auth.currentUser?.uid != owner) auth.signInWithEmailAndPassword(email, password).await()
                            val user = checkNotNull(auth.currentUser)
                            check(user.uid == owner)
                            user.delete().await()
                        }
                        stage("tymczasowe konto usunięte")
                    }
                    auth.signOut()
                    runCatching { withTimeout(5_000) { db.terminate().await() } }
                    app.delete()
                }
            }
        }
    }
}
