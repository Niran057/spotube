
package org.spotube.spotube.core.analytics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ListeningAnalyticsCalculatorTest {

    private fun createSession(
        id: String = "session-1",
        trackId: String = "track-1",
        title: String = "Test Track",
        artists: List<String> = listOf("Test Artist"),
        provider: String = "Spotify",
        listenedMs: Long = 60_000L,
        startedAt: Long = 1_735_689_600_000L,
        completed: Boolean = false,
        skipped: Boolean = false
    ) = ListeningSession(
        id = id,
        trackId = trackId,
        trackTitle = title,
        artists = artists,
        provider = provider,
        trackDurationMs = 180_000L,
        listenedDurationMs = listenedMs,
        startedAtEpochMs = startedAt,
        completed = completed,
        skipped = skipped
    )

    @Test
    fun `empty history returns zero statistics`() {
        val result = ListeningAnalyticsCalculator.calculate(emptyList())

        assertEquals(0L, result.totalListeningTimeMs)
        assertEquals(0, result.totalSessions)
        assertEquals(0, result.uniqueTracks)
        assertEquals(0, result.uniqueArtists)
        assertEquals(0, result.completedSessions)
        assertEquals(0, result.skippedSessions)
        assertEquals(0.0, result.completionRate)
        assertTrue(result.dailyListening.isEmpty())
        assertTrue(result.topTracks.isEmpty())
        assertTrue(result.topArtists.isEmpty())
        assertTrue(result.providerBreakdown.isEmpty())
    }

    @Test
    fun `calculates total listening time and session count`() {
        val sessions = listOf(
            createSession(id = "1", listenedMs = 60_000L),
            createSession(id = "2", listenedMs = 90_000L)
        )

        val result = ListeningAnalyticsCalculator.calculate(sessions)

        assertEquals(150_000L, result.totalListeningTimeMs)
        assertEquals(2, result.totalSessions)
    }

    @Test
    fun `counts unique tracks and artists`() {
        val sessions = listOf(
            createSession(
                id = "1",
                trackId = "track-1",
                artists = listOf("Artist A", "Artist B")
            ),
            createSession(
                id = "2",
                trackId = "track-1",
                artists = listOf("artist a", "Artist C")
            ),
            createSession(
                id = "3",
                trackId = "track-2",
                artists = listOf("Artist C")
            )
        )

        val result = ListeningAnalyticsCalculator.calculate(sessions)

        assertEquals(2, result.uniqueTracks)
        assertEquals(3, result.uniqueArtists)
    }

    @Test
    fun `calculates completion rate from completed and skipped sessions`() {
        val sessions = listOf(
            createSession(id = "1", completed = true),
            createSession(id = "2", completed = true),
            createSession(id = "3", skipped = true),
            createSession(id = "4")
        )

        val result = ListeningAnalyticsCalculator.calculate(sessions)

        assertEquals(2, result.completedSessions)
        assertEquals(1, result.skippedSessions)
        assertEquals(66.66666666666666, result.completionRate, 0.000001)
    }

    @Test
    fun `groups sessions by UTC calendar day`() {
        val dayOne = 1_735_689_600_000L
        val dayTwo = dayOne + 86_400_000L

        val sessions = listOf(
            createSession(id = "1", listenedMs = 60_000L, startedAt = dayOne),
            createSession(id = "2", listenedMs = 30_000L, startedAt = dayOne + 1_000L),
            createSession(id = "3", listenedMs = 90_000L, startedAt = dayTwo)
        )

        val result = ListeningAnalyticsCalculator.calculate(sessions)

        assertEquals(2, result.dailyListening.size)
        assertEquals(90_000L, result.dailyListening[0].listeningTimeMs)
        assertEquals(2, result.dailyListening[0].sessions)
        assertEquals(90_000L, result.dailyListening[1].listeningTimeMs)
        assertEquals(1, result.dailyListening[1].sessions)
    }

    @Test
    fun `ranks tracks by total listening time`() {
        val sessions = listOf(
            createSession(id = "1", trackId = "track-1", title = "Track A", listenedMs = 60_000L),
            createSession(id = "2", trackId = "track-2", title = "Track B", listenedMs = 120_000L),
            createSession(id = "3", trackId = "track-1", title = "Track A", listenedMs = 90_000L)
        )

        val result = ListeningAnalyticsCalculator.calculate(sessions)

        assertEquals("track-1", result.topTracks[0].trackId)
        assertEquals(150_000L, result.topTracks[0].totalListeningTimeMs)
        assertEquals("track-2", result.topTracks[1].trackId)
    }

    @Test
    fun `groups listening sessions by provider`() {
        val sessions = listOf(
            createSession(id = "1", provider = "Spotify", listenedMs = 60_000L),
            createSession(id = "2", provider = "Spotify", listenedMs = 30_000L),
            createSession(id = "3", provider = "YouTube", listenedMs = 90_000L)
        )

        val result = ListeningAnalyticsCalculator.calculate(sessions)

        assertEquals(2, result.providerBreakdown.size)

        assertEquals("Spotify", result.providerBreakdown[0].provider)
        assertEquals(90_000L, result.providerBreakdown[0].totalListeningTimeMs)
        assertEquals(2, result.providerBreakdown[0].playCount)

        assertEquals("YouTube", result.providerBreakdown[1].provider)
        assertEquals(90_000L, result.providerBreakdown[1].totalListeningTimeMs)
        assertEquals(1, result.providerBreakdown[1].playCount)
    }

    @Test
    fun `excludes sessions with zero or negative listening duration`() {
        val sessions = listOf(
            createSession(id = "1", listenedMs = 60_000L),
            createSession(id = "2", listenedMs = 0L),
            createSession(id = "3", listenedMs = -10L)
        )

        val result = ListeningAnalyticsCalculator.calculate(sessions)

        assertEquals(1, result.totalSessions)
        assertEquals(60_000L, result.totalListeningTimeMs)
    }

    @Test
    fun `zero top limit returns no top tracks or artists`() {
        val sessions = listOf(createSession())

        val result = ListeningAnalyticsCalculator.calculate(
            sessions = sessions,
            topLimit = 0
        )

        assertTrue(result.topTracks.isEmpty())
        assertTrue(result.topArtists.isEmpty())
    }
}
