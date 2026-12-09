
package org.spotube.spotube.core.analytics

/**
 * Aggregated listening statistics for the analytics dashboard.
 */
data class ListeningAnalyticsSummary(
    val totalListeningTimeMs: Long,
    val totalSessions: Int,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val completedSessions: Int,
    val skippedSessions: Int,
    val completionRate: Double,
    val dailyListening: List<DailyListeningStats>,
    val topTracks: List<TrackListeningStats>,
    val topArtists: List<ArtistListeningStats>,
    val providerBreakdown: List<ProviderListeningStats>
)

/**
 * Listening time grouped by UTC calendar day.
 */
data class DailyListeningStats(
    val dayStartEpochMs: Long,
    val listeningTimeMs: Long,
    val sessions: Int
)

/**
 * Aggregated statistics for an individual track.
 */
data class TrackListeningStats(
    val trackId: String,
    val trackTitle: String,
    val artists: List<String>,
    val totalListeningTimeMs: Long,
    val playCount: Int,
    val completedCount: Int,
    val skippedCount: Int
)

/**
 * Aggregated statistics for an individual artist.
 */
data class ArtistListeningStats(
    val artistName: String,
    val totalListeningTimeMs: Long,
    val playCount: Int
)

/**
 * Aggregated statistics for a playback provider.
 */
data class ProviderListeningStats(
    val provider: String,
    val totalListeningTimeMs: Long,
    val playCount: Int
)

/**
 * Calculates analytics from the locally saved listening sessions.
 *
 * This class does not access the player, database, or network.
 */
object ListeningAnalyticsCalculator {

    private const val MILLISECONDS_PER_DAY = 86_400_000L

    fun calculate(
        sessions: List<ListeningSession>,
        topLimit: Int = 10
    ): ListeningAnalyticsSummary {

        val validSessions = sessions.filter {
            it.listenedDurationMs > 0
        }

        val totalListeningTime = validSessions.sumOf {
            it.listenedDurationMs
        }

        val completedCount = validSessions.count {
            it.completed
        }

        val skippedCount = validSessions.count {
            it.skipped
        }

        val finishedSessions = completedCount + skippedCount

        val completionRate = if (finishedSessions > 0) {
            completedCount.toDouble() / finishedSessions.toDouble() * 100.0
        } else {
            0.0
        }

        val uniqueTracks = validSessions
            .map { it.trackId }
            .distinct()
            .size

        val uniqueArtists = validSessions
            .flatMap { it.artists }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .size

        val dailyListening = validSessions
            .groupBy {
                (it.startedAtEpochMs / MILLISECONDS_PER_DAY) *
                    MILLISECONDS_PER_DAY
            }
            .map { (day, daySessions) ->
                DailyListeningStats(
                    dayStartEpochMs = day,
                    listeningTimeMs = daySessions.sumOf {
                        it.listenedDurationMs
                    },
                    sessions = daySessions.size
                )
            }
            .sortedBy { it.dayStartEpochMs }

        val topTracks = validSessions
            .groupBy { it.trackId }
            .map { (trackId, trackSessions) ->

                val latestSession = trackSessions.maxByOrNull {
                    it.startedAtEpochMs
                }!!

                TrackListeningStats(
                    trackId = trackId,
                    trackTitle = latestSession.trackTitle,
                    artists = latestSession.artists,
                    totalListeningTimeMs = trackSessions.sumOf {
                        it.listenedDurationMs
                    },
                    playCount = trackSessions.size,
                    completedCount = trackSessions.count {
                        it.completed
                    },
                    skippedCount = trackSessions.count {
                        it.skipped
                    }
                )
            }
            .sortedWith(
                compareByDescending<TrackListeningStats> {
                    it.totalListeningTimeMs
                }.thenByDescending {
                    it.playCount
                }
            )
            .take(topLimit.coerceAtLeast(0))

        val artistSessions = mutableMapOf<String, ArtistListeningStats>()

        validSessions.forEach { session ->
            val uniqueSessionArtists = session.artists
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }

            uniqueSessionArtists.forEach { artist ->
                val key = artist.lowercase()
                val existing = artistSessions[key]

                artistSessions[key] = ArtistListeningStats(
                    artistName = existing?.artistName ?: artist,
                    totalListeningTimeMs =
                        (existing?.totalListeningTimeMs ?: 0L) +
                            session.listenedDurationMs,
                    playCount = (existing?.playCount ?: 0) + 1
                )
            }
        }

        val topArtists = artistSessions.values
            .sortedWith(
                compareByDescending<ArtistListeningStats> {
                    it.totalListeningTimeMs
                }.thenByDescending {
                    it.playCount
                }
            )
            .take(topLimit.coerceAtLeast(0))

        val providerBreakdown = validSessions
            .groupBy {
                it.provider.trim().ifEmpty { "Unknown" }
            }
            .map { (provider, providerSessions) ->
                ProviderListeningStats(
                    provider = provider,
                    totalListeningTimeMs = providerSessions.sumOf {
                        it.listenedDurationMs
                    },
                    playCount = providerSessions.size
                )
            }
            .sortedWith(
                compareByDescending<ProviderListeningStats> {
                    it.totalListeningTimeMs
                }.thenByDescending {
                    it.playCount
                }
            )

        return ListeningAnalyticsSummary(
            totalListeningTimeMs = totalListeningTime,
            totalSessions = validSessions.size,
            uniqueTracks = uniqueTracks,
            uniqueArtists = uniqueArtists,
            completedSessions = completedCount,
            skippedSessions = skippedCount,
            completionRate = completionRate,
            dailyListening = dailyListening,
            topTracks = topTracks,
            topArtists = topArtists,
            providerBreakdown = providerBreakdown
        )
    }
}
