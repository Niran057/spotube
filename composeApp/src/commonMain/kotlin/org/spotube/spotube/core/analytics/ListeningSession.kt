
package org.spotube.spotube.core.analytics

import kotlinx.serialization.Serializable

/**
 * Represents one listening session recorded by Spotube.
 *
 * A session stores track information and the amount of time
 * the user actually listened to the track.
 */
@Serializable
data class ListeningSession(
    val id: String,
    val trackId: String,
    val trackTitle: String,
    val artists: List<String>,
    val album: String? = null,
    val provider: String,
    val trackDurationMs: Long,
    val listenedDurationMs: Long,
    val startedAtEpochMs: Long,
    val completed: Boolean = false,
    val skipped: Boolean = false
)
