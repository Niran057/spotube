
package org.spotube.spotube.core.analytics

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import org.spotube.spotube.core.db.Database
import org.spotube.spotube.core.paths.Paths
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ListeningHistoryRepositoryTest {

    private lateinit var repository: ListeningHistoryRepository
    private lateinit var scope: CoroutineScope
    private lateinit var tempDirectory: java.nio.file.Path
    private lateinit var tempFile: java.nio.file.Path

    @BeforeTest
    fun setUp() {
        tempDirectory = Files.createTempDirectory("spotube-listening-test")
        tempFile = tempDirectory.resolve("listening-history.preferences_pb")

        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        val testDataStore = PreferenceDataStoreFactory.createWithPath(
            scope = scope,
            produceFile = { tempFile.toString().toPath() }
        )

        repository = ListeningHistoryRepository(
            database = Database(Paths()),
            testDataStore = testDataStore
        )
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        Files.deleteIfExists(tempFile)
        Files.deleteIfExists(tempDirectory)
    }

    @Test
    fun saveAndLoadSession() = runTest {
        val session = createSession("session-1")

        repository.saveSession(session)

        val sessions = repository.getSessions()

        assertEquals(1, sessions.size)
        assertEquals(session, sessions.first())
    }

    @Test
    fun duplicateSessionIdReplacesExistingSession() = runTest {
        val original = createSession(
            id = "session-1",
            title = "Original Track",
            listenedDurationMs = 30000L
        )

        val replacement = createSession(
            id = "session-1",
            title = "Updated Track",
            listenedDurationMs = 60000L
        )

        repository.saveSession(original)
        repository.saveSession(replacement)

        val sessions = repository.getSessions()

        assertEquals(1, sessions.size)
        assertEquals(replacement, sessions.first())
        assertEquals("Updated Track", sessions.first().trackTitle)
    }

    @Test
    fun deleteSessionRemovesOnlySelectedSession() = runTest {
        repository.saveSession(createSession("session-1"))
        repository.saveSession(createSession("session-2"))
        repository.saveSession(createSession("session-3"))

        repository.deleteSession("session-2")

        val sessions = repository.getSessions()

        assertEquals(2, sessions.size)
        assertTrue(sessions.none { it.id == "session-2" })
        assertTrue(sessions.any { it.id == "session-1" })
        assertTrue(sessions.any { it.id == "session-3" })
    }

    @Test
    fun clearHistoryRemovesAllSessions() = runTest {
        repository.saveSession(createSession("session-1"))
        repository.saveSession(createSession("session-2"))

        repository.clearHistory()

        assertTrue(repository.getSessions().isEmpty())
    }

    @Test
    fun historyDoesNotExceed500Sessions() = runTest {
        repeat(501) { index ->
            repository.saveSession(
                createSession("session-$index")
            )
        }

        val sessions = repository.getSessions()

        assertEquals(500, sessions.size)
        assertFalse(sessions.any { it.id == "session-0" })
        assertEquals("session-500", sessions.last().id)
    }

    private fun createSession(
        id: String,
        title: String = "Test Track",
        listenedDurationMs: Long = 60000L
    ) = ListeningSession(
        id = id,
        trackId = "track-$id",
        trackTitle = title,
        artists = listOf("Test Artist"),
        album = "Test Album",
        provider = "Spotify",
        trackDurationMs = 180000L,
        listenedDurationMs = listenedDurationMs,
        startedAtEpochMs = 1735689600000L,
        completed = true,
        skipped = false
    )
}
