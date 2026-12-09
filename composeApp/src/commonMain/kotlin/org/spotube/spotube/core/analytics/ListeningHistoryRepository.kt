
package org.spotube.spotube.core.analytics

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import org.spotube.spotube.core.db.Database
import org.spotube.spotube.core.db.DatabaseKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Provides local persistence for listening history.
 *
 * The repository stores a bounded list of listening sessions
 * using Spotube's existing Preferences DataStore.
 *
 * A separate DataStore can be supplied for isolated testing.
 */
class ListeningHistoryRepository(
    database: Database,
    private val testDataStore: DataStore<Preferences>? = null
) {
    private val dataStore: DataStore<Preferences> =
        testDataStore ?: database.listeningHistoryDataStore

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Returns all saved listening sessions.
     */
    suspend fun getSessions(): List<ListeningSession> {
        return dataStore.data
            .map { preferences ->
                val storedValue =
                    preferences[DatabaseKeys.LISTENING_HISTORY_STATE_KEY]

                storedValue?.let {
                    runCatching {
                        json.decodeFromString(
                            ListSerializer(ListeningSession.serializer()),
                            it
                        )
                    }.getOrDefault(emptyList())
                } ?: emptyList()
            }
            .first()
    }

    /**
     * Saves a new listening session.
     *
     * Existing sessions with the same ID are replaced.
     */
    suspend fun saveSession(session: ListeningSession) {
        dataStore.edit { preferences ->
            val currentSessions = preferences[
                DatabaseKeys.LISTENING_HISTORY_STATE_KEY
            ]?.let {
                runCatching {
                    json.decodeFromString(
                        ListSerializer(ListeningSession.serializer()),
                        it
                    )
                }.getOrDefault(emptyList())
            } ?: emptyList()

            val updatedSessions = (
                currentSessions.filterNot { existing ->
                    existing.id == session.id
                } + session
            ).takeLast(MAX_SESSIONS)

            preferences[DatabaseKeys.LISTENING_HISTORY_STATE_KEY] =
                json.encodeToString(
                    ListSerializer(ListeningSession.serializer()),
                    updatedSessions
                )
        }
    }

    /**
     * Deletes a listening session by its ID.
     */
    suspend fun deleteSession(sessionId: String) {
        dataStore.edit { preferences ->
            val currentSessions = preferences[
                DatabaseKeys.LISTENING_HISTORY_STATE_KEY
            ]?.let {
                runCatching {
                    json.decodeFromString(
                        ListSerializer(ListeningSession.serializer()),
                        it
                    )
                }.getOrDefault(emptyList())
            } ?: emptyList()

            val updatedSessions = currentSessions.filterNot {
                it.id == sessionId
            }

            preferences[DatabaseKeys.LISTENING_HISTORY_STATE_KEY] =
                json.encodeToString(
                    ListSerializer(ListeningSession.serializer()),
                    updatedSessions
                )
        }
    }

    /**
     * Removes all listening history.
     */
    suspend fun clearHistory() {
        dataStore.edit { preferences ->
            preferences.remove(DatabaseKeys.LISTENING_HISTORY_STATE_KEY)
        }
    }

    private companion object {
        const val MAX_SESSIONS = 500
    }
}
