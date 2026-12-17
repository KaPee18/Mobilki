package com.example.mobilki.data.account

import com.example.mobilki.domain.*
import com.google.firebase.firestore.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

class FirestoreFavorites(private val db: FirebaseFirestore, private val accounts: FirebaseAccounts) : AccountFavorites {
    private fun collection(uid: String, name: String) = db.collection("users").document(uid).collection(name)

    override fun observeTeams(uid: String) = observe(uid, "favoriteTeams") { doc ->
        val name = doc.getString("name") ?: return@observe null
        if (!validFavoriteId(doc.id) || name.isBlank()) return@observe null
        Team(doc.id, name, doc.getString("country"), doc.getString("logo"))
    }
    override fun observeCompetitions(uid: String) = observe(uid, "favoriteCompetitions") { doc ->
        val name = doc.getString("name") ?: return@observe null
        if (!validFavoriteId(doc.id) || name.isBlank()) return@observe null
        SearchCompetition(doc.id, name, doc.getString("country"))
    }

    private fun <T> observe(uid: String, name: String, decode: (DocumentSnapshot) -> T?) = callbackFlow {
        val registration = collection(uid, name).orderBy("name").addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, failure ->
            if (failure != null) {
                accounts.reportSync(uid, name, when (failure.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Nie można odczytać ulubionych. Sprawdź reguły Firestore w projekcie Firebase."
                    else -> "Nie udało się zsynchronizować ulubionych. Sprawdź połączenie."
                }, priority = 3)
            } else if (snapshot != null) {
                accounts.reportSync(uid, name, when {
                    snapshot.metadata.hasPendingWrites() -> "Zmiany czekają na zapis w chmurze."
                    snapshot.metadata.isFromCache -> "Ulubione z pamięci urządzenia. Synchronizacja wymaga internetu."
                    else -> null
                }, priority = if (snapshot.metadata.hasPendingWrites()) 2 else 1)
                trySend(snapshot.documents.mapNotNull { doc -> runCatching { decode(doc) }.getOrNull() })
            }
        }
        awaitClose { registration.remove() }
    }

    override suspend fun setTeam(uid: String, team: Team, favorite: Boolean) {
        require(validFavoriteId(team.id) && team.name.isNotBlank())
        write(uid, "favoriteTeams", team.id, if (favorite) mapOf("name" to team.name, "country" to team.country, "logo" to team.logo) else null)
    }
    override suspend fun setCompetition(uid: String, competition: SearchCompetition, favorite: Boolean) {
        require(validFavoriteId(competition.id) && competition.name.isNotBlank())
        write(uid, "favoriteCompetitions", competition.id,
            if (favorite) mapOf("name" to competition.name, "country" to competition.country) else null)
    }
    private fun write(uid: String, collectionName: String, id: String, data: Map<String, Any?>?) {
        check(accounts.state.value.verifiedUser?.uid == uid) { "Konto zostało zmienione lub e-mail nie jest potwierdzony." }
        val reference = collection(uid, collectionName).document(id)
        // Firestore queues offline writes. Awaiting server acknowledgement would block the UI offline.
        val operation = if (data == null) reference.delete() else reference.set(data)
        val channel = "write:$collectionName:$id"
        operation.addOnSuccessListener { accounts.reportSync(uid, channel, null) }
        operation.addOnFailureListener { accounts.reportSync(uid, channel,
            "Nie udało się zapisać ulubionych w chmurze. Sprawdź sieć i reguły Firestore.", priority = 3) }
    }
}

internal fun validFavoriteId(id: String) = Regex("football-data:[1-9][0-9]*").matches(id)
