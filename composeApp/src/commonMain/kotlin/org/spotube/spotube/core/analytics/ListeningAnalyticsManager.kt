package org.spotube.spotube.core.analytics

import org.spotube.spotube.core.audioplayer.AudioPlayerInterface
import org.spotube.spotube.core.audioplayer.AudioPlayerQueue
import org.spotube.spotube.core.audioplayer.PlayerState
import org.spotube.spotube.core.audioplayer.QueueEntry
import org.spotube.spotube.core.server.StreamingUrlRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Monitors playback and records listening sessions independently
 * of Spotube's external scrobbling functionality.
 */
class ListeningAnalyticsManager(
    private val audioPlayer: AudioPlayerInterface,
    private val audioPlayerQueue: AudioPlayerQueue,
    private val repository: ListeningHistoryRepository,
    private val streamingUrlRepository: StreamingUrlRepository,
    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private var activeTrackKey: String? = null
    private var activeSessionId: String? = null
    private var activeEntry: QueueEntry? = null
    private var activeProviderId: String? = null

    private var startedAtEpochMs: Long = 0L
    private var listenedMs: Long = 0L
    private var lastPositionMs: Long? = null
    private var lastPersistedMs: Long = 0L

    private var lastPlayerState: PlayerState = PlayerState.IDLE
    private var sessionFinalized: Boolean = false

    init {
        scope.launch {
            val savedSessions = repository.getSessions()
            println("LISTENING ANALYTICS: Loaded ${savedSessions.size} saved sessions after startup")

            savedSessions.lastOrNull()?.let { latest ->
                println("Latest saved track: ${latest.trackTitle}")
                println("Latest saved listening duration: ${latest.listenedDurationMs / 1000} seconds")
            }

            combine(
                audioPlayerQueue.currentQueueEntryFlow,
                audioPlayer.playerStateFlow,
                audioPlayer.positionFlow,
                audioPlayer.durationFlow
            ) { entry, playerState, position, duration ->
                PlaybackSnapshot(
                    entry = entry,
                    playerState = playerState,
                    positionMs = position.inWholeMilliseconds,
                    durationMs = duration.inWholeMilliseconds
                )
            }.collect { snapshot ->
                onPlaybackSnapshot(snapshot)
            }
        }
    }

    private suspend fun onPlaybackSnapshot(snapshot: PlaybackSnapshot) {
        val entry = snapshot.entry

        if (entry == null) {
            finishSession(completed = false, skipped = false)
            clearActiveSession()
            lastPlayerState = snapshot.playerState
            return
        }

        val trackKey = entry.trackKey()
        if (trackKey != activeTrackKey) {
            finishSession(completed = wasCompleted(), skipped = !wasCompleted())
            beginSession(entry, snapshot.positionMs)
        } else if (
            sessionFinalized &&
            snapshot.playerState == PlayerState.PLAYING &&
            snapshot.positionMs <= RESTART_POSITION_THRESHOLD_MS
        ) {
            beginSession(entry, snapshot.positionMs)
        }

        // Capture the provider as soon as the playback stream cache becomes available.
        // Keep it for the rest of this listening session, even if the cache is later invalidated.
        captureProviderIfAvailable()

        val previousPositionMs = lastPositionMs
        lastPositionMs = snapshot.positionMs

        if (sessionFinalized) {
            lastPlayerState = snapshot.playerState
            return
        }

        if (snapshot.playerState == PlayerState.COMPLETED) {
            finishSession(completed = true)
            lastPlayerState = snapshot.playerState
            return
        }

        if (snapshot.playerState == PlayerState.PLAYING && previousPositionMs != null) {
            val deltaMs = snapshot.positionMs - previousPositionMs
            when {
                deltaMs < 0 && snapshot.positionMs <= RESTART_POSITION_THRESHOLD_MS -> {
                    finishSession(completed = false, skipped = false)
                    beginSession(entry, snapshot.positionMs)
                    captureProviderIfAvailable()
                    lastPlayerState = snapshot.playerState
                    return
                }
                deltaMs in 0..MAX_COUNTED_POSITION_DELTA_MS -> listenedMs += deltaMs
                // Ignore forward seeks and unusually large position jumps.
                else -> Unit
            }
        }

        if (snapshot.playerState != PlayerState.PLAYING) {
            persistSession()
        } else if (listenedMs - lastPersistedMs >= PERSIST_INTERVAL_MS) {
            persistSession()
        }
        lastPlayerState = snapshot.playerState
    }

    private fun beginSession(entry: QueueEntry, positionMs: Long) {
        val now = Clock.System.now().toEpochMilliseconds()
        activeEntry = entry
        activeTrackKey = entry.trackKey()
        activeSessionId = "${now}_${entry.trackKey().hashCode()}"
        activeProviderId = if (entry is QueueEntry.LocalTrack) LOCAL_PROVIDER else null
        startedAtEpochMs = now
        listenedMs = 0L
        lastPositionMs = positionMs
        lastPersistedMs = 0L
        sessionFinalized = false
    }

    private suspend fun captureProviderIfAvailable() {
        if (activeProviderId != null) return

        val entry = activeEntry ?: return
        if (entry is QueueEntry.LocalTrack) {
            activeProviderId = LOCAL_PROVIDER
            return
        }

        if (entry is QueueEntry.StreamingTrack) {
            val providerId = streamingUrlRepository
                .getCachedStreamUrlEntry(entry.track.id)
                ?.pluginId

            if (!providerId.isNullOrBlank()) {
                activeProviderId = providerId
                println("LISTENING ANALYTICS: Captured provider $providerId for ${entry.track.title}")
            }
        }
    }

    private suspend fun persistSession() {
        val entry = activeEntry ?: return
        val sessionId = activeSessionId ?: return
        if (listenedMs <= 0L) return

        captureProviderIfAvailable()
        val provider = activeProviderId ?: UNKNOWN_PROVIDER

        repository.saveSession(
            ListeningSession(
                id = sessionId,
                trackId = entry.trackKey(),
                trackTitle = entry.trackTitle(),
                artists = entry.trackArtists(),
                album = entry.trackAlbum(),
                provider = provider,
                trackDurationMs = entry.trackDurationMs(),
                listenedDurationMs = listenedMs,
                startedAtEpochMs = startedAtEpochMs,
                completed = false,
                skipped = false
            )
        )
        lastPersistedMs = listenedMs
        println("LISTENING ANALYTICS: Session saved successfully")
        println("Track: ${entry.trackTitle()}")
        println("Listening duration: ${listenedMs / 1000} seconds")
        println("Provider: $provider")
    }

    private suspend fun finishSession(completed: Boolean, skipped: Boolean = false) {
        val entry = activeEntry ?: return
        val sessionId = activeSessionId ?: return
        if (sessionFinalized) return

        if (listenedMs > 0L) {
            captureProviderIfAvailable()
            val durationMs = entry.trackDurationMs()
            val actuallyCompleted = completed || (
                durationMs > 0L && lastPositionMs != null &&
                    lastPositionMs!! >= durationMs - COMPLETION_TOLERANCE_MS
            )
            val wasSkipped = !actuallyCompleted && skipped
            val provider = activeProviderId ?: UNKNOWN_PROVIDER

            repository.saveSession(
                ListeningSession(
                    id = sessionId,
                    trackId = entry.trackKey(),
                    trackTitle = entry.trackTitle(),
                    artists = entry.trackArtists(),
                    album = entry.trackAlbum(),
                    provider = provider,
                    trackDurationMs = durationMs,
                    listenedDurationMs = listenedMs,
                    startedAtEpochMs = startedAtEpochMs,
                    completed = actuallyCompleted,
                    skipped = wasSkipped
                )
            )
            println("LISTENING ANALYTICS: Session finalised")
            println("Track: ${entry.trackTitle()}")
            println("Listening duration: ${listenedMs / 1000} seconds")
            println("Provider: $provider")
            println("Completed: $actuallyCompleted")
            println("Skipped: $wasSkipped")
        }
        sessionFinalized = true
    }

    private fun wasCompleted(): Boolean {
        val entry = activeEntry ?: return false
        val durationMs = entry.trackDurationMs()
        return lastPlayerState == PlayerState.COMPLETED || (
            durationMs > 0L && lastPositionMs != null &&
                lastPositionMs!! >= durationMs - COMPLETION_TOLERANCE_MS
        )
    }

    private fun clearActiveSession() {
        activeTrackKey = null
        activeSessionId = null
        activeEntry = null
        activeProviderId = null
        startedAtEpochMs = 0L
        listenedMs = 0L
        lastPositionMs = null
        lastPersistedMs = 0L
        sessionFinalized = false
    }

    private data class PlaybackSnapshot(
        val entry: QueueEntry?,
        val playerState: PlayerState,
        val positionMs: Long,
        val durationMs: Long
    )

    private fun QueueEntry.trackKey(): String = when (this) {
        is QueueEntry.StreamingTrack -> "streaming:${track.id}"
        is QueueEntry.LocalTrack -> "local:$url"
    }

    private fun QueueEntry.trackTitle(): String = when (this) {
        is QueueEntry.StreamingTrack -> track.title
        is QueueEntry.LocalTrack -> name
    }

    private fun QueueEntry.trackArtists(): List<String> = when (this) {
        is QueueEntry.StreamingTrack -> track.artists.map { it.name }
        is QueueEntry.LocalTrack -> artists
    }

    private fun QueueEntry.trackAlbum(): String? = when (this) {
        is QueueEntry.StreamingTrack -> track.album?.title
        is QueueEntry.LocalTrack -> album
    }

    private fun QueueEntry.trackDurationMs(): Long = when (this) {
        is QueueEntry.StreamingTrack -> track.durationMs
        is QueueEntry.LocalTrack -> duration
    }

    private companion object {
        const val MAX_COUNTED_POSITION_DELTA_MS = 2_000L
        const val RESTART_POSITION_THRESHOLD_MS = 5_000L
        const val COMPLETION_TOLERANCE_MS = 2_000L
        const val PERSIST_INTERVAL_MS = 15_000L
        const val UNKNOWN_PROVIDER = "unknown"
        const val LOCAL_PROVIDER = "local"
    }
}
