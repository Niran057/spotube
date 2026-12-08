
package org.spotube.spotube.modules.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import org.koin.compose.viewmodel.koinViewModel
import org.spotube.millennium.composables.MillenniumCard
import org.spotube.millennium.composables.MillenniumIconButton
import org.spotube.millennium.composables.MillenniumIconButtonStyle
import org.spotube.spotube.core.ui.component.ApplicationMainBar
import org.spotube.spotube.core.ui.theming.AppTheme
import org.spotube.spotube.core.ui.theming.appBackground
import org.spotube.spotube.core.ui.theming.AppIcon
import org.spotube.spotube.resources.iconsax.Iconsax
import org.spotube.spotube.resources.iconsax.IconsaxRefreshRight
import org.spotube.spotube.modules.shell.LocalAppShellBottomInset
import kotlin.math.max

private val AnalyticsContentMaxWidth = 1100.dp

@Composable
fun ListeningAnalyticsScreen(
    viewModel: ListeningAnalyticsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val shellBottomInset = LocalAppShellBottomInset.current
    val summary = state.summary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground()
    ) {
        ApplicationMainBar(
            backButton = true,
            title = {
                Text("Listening Analytics")
            },
            actions = {
                MillenniumIconButton(
                    onClick = viewModel::refresh,
                    style = MillenniumIconButtonStyle.Quiet
                ) {
                    AppIcon(
                        imageVector = Iconsax.IconsaxRefreshRight,
                        contentDescription = "Refresh analytics"
                    )
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                state.isLoading -> {
                    AnalyticsMessage(
                        title = "Loading your listening history",
                        subtitle = "Preparing your listening statistics."
                    )
                }

                state.error != null -> {
                    AnalyticsMessage(
                        title = "Unable to load analytics",
                        subtitle = state.error ?: "An unexpected error occurred."
                    )
                }

                summary == null || summary.totalSessions == 0 -> {
                    AnalyticsMessage(
                        title = "No listening history yet",
                        subtitle = "Play some music and your listening statistics will appear here."
                    )
                }

                else -> {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val compactLayout = maxWidth < 620.dp
                        LazyColumn(
                        modifier = Modifier
                            .widthIn(max = AnalyticsContentMaxWidth)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 12.dp,
                            bottom = shellBottomInset + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            AnalyticsSectionTitle(
                                title = "Your listening overview",
                                subtitle = "A summary of your music activity"
                            )
                        }

                        item {
                            AnalyticsStatPair(
                                compact = compactLayout,
                                first = { cardModifier ->
                                    AnalyticsStatCard(
                                        title = "Listening time",
                                        value = formatDuration(summary.totalListeningTimeMs),
                                        subtitle = "Total time played",
                                        modifier = cardModifier
                                    )
                                },
                                second = { cardModifier ->
                                    AnalyticsStatCard(
                                        title = "Total plays",
                                        value = summary.totalSessions.toString(),
                                        subtitle = "Listening sessions",
                                        modifier = cardModifier
                                    )
                                }
                            )
                        }

                        item {
                            AnalyticsStatPair(
                                compact = compactLayout,
                                first = { cardModifier ->
                                    AnalyticsStatCard(
                                        title = "Unique tracks",
                                        value = summary.uniqueTracks.toString(),
                                        subtitle = "Different songs",
                                        modifier = cardModifier
                                    )
                                },
                                second = { cardModifier ->
                                    AnalyticsStatCard(
                                        title = "Unique artists",
                                        value = summary.uniqueArtists.toString(),
                                        subtitle = "Different artists",
                                        modifier = cardModifier
                                    )
                                }
                            )
                        }

                        item {
                            CompletionRateCard(
                                completionRate = summary.completionRate,
                                completed = summary.completedSessions,
                                skipped = summary.skippedSessions
                            )
                        }

                        item {
                            AnalyticsSectionTitle(
                                title = "Listening activity",
                                subtitle = "Daily listening time"
                            )
                            ListeningActivityChart(
                                dailyListening = summary.dailyListening
                            )
                        }

                        item {
                            AnalyticsSectionTitle(
                                title = "Top tracks",
                                subtitle = "Your most-listened-to songs"
                            )
                            AnalyticsListCard {
                                summary.topTracks.forEachIndexed { index, track ->
                                    AnalyticsRankedRow(
                                        rank = index + 1,
                                        title = track.trackTitle,
                                        subtitle = track.artists.joinToString(", "),
                                        value = formatDuration(track.totalListeningTimeMs),
                                        detail = formatCount(track.playCount, "play")
                                    )
                                }
                            }
                        }

                        item {
                            AnalyticsSectionTitle(
                                title = "Top artists",
                                subtitle = "Artists you listen to most"
                            )
                            AnalyticsListCard {
                                summary.topArtists.forEachIndexed { index, artist ->
                                    AnalyticsRankedRow(
                                        rank = index + 1,
                                        title = artist.artistName,
                                        subtitle = formatCount(artist.playCount, "listening session"),
                                        value = formatDuration(artist.totalListeningTimeMs),
                                        detail = null
                                    )
                                }
                            }
                        }

                        item {
                            AnalyticsSectionTitle(
                                title = "Music providers",
                                subtitle = "Listening activity by source"
                            )
                            AnalyticsListCard {
                                summary.providerBreakdown.forEach { provider ->
                                    ProviderStatRow(
                                        provider = provider.provider,
                                        listeningTime = formatDuration(provider.totalListeningTimeMs),
                                        playCount = provider.playCount,
                                        totalTime = summary.totalListeningTimeMs,
                                        providerTimeMs = provider.totalListeningTimeMs
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStatPair(
    compact: Boolean,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

@Composable
private fun CompletionRateCard(
    completionRate: Number,
    completed: Int,
    skipped: Int
) {
    val progress = (completionRate.toFloat() / 100f).coerceIn(0f, 1f)
    MillenniumCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        contentSpacing = 10.dp,
        shadowElevation = 2.dp
    ) {
        Text(
            text = "Completion rate",
            style = AppTheme.typography.bodyMedium,
            color = AppTheme.colors.onSurfaceVariant
        )
        Text(
            text = "${completionRate.toInt()}%",
            style = AppTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = AppTheme.colors.onSurface
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .background(
                    AppTheme.colors.onSurface.copy(alpha = 0.09f),
                    RoundedCornerShape(20.dp)
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(9.dp)
                    .background(AppTheme.colors.primary, RoundedCornerShape(20.dp))
            )
        }
        Text(
            text = "$completed completed · $skipped skipped",
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colors.onSurfaceVariant
        )
    }
}

@Composable
private fun AnalyticsSectionTitle(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            style = AppTheme.typography.titleLarge,
            color = AppTheme.colors.onSurface
        )
        Text(
            text = subtitle,
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colors.onSurfaceVariant
        )
    }
}

@Composable
private fun AnalyticsStatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    MillenniumCard(
        modifier = modifier,
        contentPadding = PaddingValues(18.dp),
        contentSpacing = 9.dp,
        shadowElevation = 2.dp
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = title,
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.onSurfaceVariant
            )

            Text(
                text = value,
                style = AppTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = subtitle,
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AnalyticsListCard(
    content: @Composable () -> Unit
) {
    MillenniumCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
        contentSpacing = 10.dp,
        shadowElevation = 2.dp
    ) {
        content()
    }
}

@Composable
private fun AnalyticsRankedRow(
    rank: Int,
    title: String,
    subtitle: String,
    value: String,
    detail: String?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(
                    color = AppTheme.colors.primary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rank.toString(),
                style = AppTheme.typography.labelLarge,
                color = AppTheme.colors.primary,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = AppTheme.typography.labelLarge,
                color = AppTheme.colors.onSurface
            )
            detail?.let {
                Text(
                    text = it,
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ProviderStatRow(
    provider: String,
    listeningTime: String,
    playCount: Int,
    totalTime: Long,
    providerTimeMs: Long
) {
    val percentage = if (totalTime > 0L) {
        (providerTimeMs.toFloat() / totalTime.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = provider,
                modifier = Modifier.weight(1f),
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.onSurface
            )
            Text(
                text = listeningTime,
                style = AppTheme.typography.labelLarge,
                color = AppTheme.colors.onSurface
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .background(
                    AppTheme.colors.onSurface.copy(alpha = 0.08f),
                    RoundedCornerShape(10.dp)
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(percentage)
                    .height(7.dp)
                    .background(
                        AppTheme.colors.primary,
                        RoundedCornerShape(10.dp)
                    )
            )
        }

        Text(
            text = formatCount(playCount, "play"),
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colors.onSurfaceVariant
        )
    }
}

@Composable
private fun ListeningActivityChart(
    dailyListening: List<org.spotube.spotube.core.analytics.DailyListeningStats>
) {
    MillenniumCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        contentSpacing = 12.dp,
        shadowElevation = 2.dp
    ) {
        if (dailyListening.isEmpty()) {
            Text(
                text = "No daily listening activity available.",
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.onSurfaceVariant
            )
        } else {
            // Build seven consecutive calendar-day slots so one active day
            // never expands into a single full-width bar.
            val dayMillis = 86_400_000L
            val sessionsByDay = dailyListening.associateBy {
                it.dayStartEpochMs / dayMillis
            }
            val latestEpochDay = sessionsByDay.keys.maxOrNull() ?: 0L
            val chartValues = (6L downTo 0L).map { offset ->
                val epochDay = latestEpochDay - offset
                epochDay to (sessionsByDay[epochDay]?.listeningTimeMs ?: 0L)
            }
            val maxValue = max(1L, chartValues.maxOf { it.second })
            val chartColor = AppTheme.colors.primary
            val mutedColor = AppTheme.colors.onSurfaceVariant

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
            ) {
                val slotWidth = size.width / 7f
                val barWidth = minOf(slotWidth * 0.42f, 28.dp.toPx())
                val chartHeight = size.height - 8.dp.toPx()

                chartValues.forEachIndexed { index, (_, listeningTimeMs) ->
                    if (listeningTimeMs > 0L) {
                        val barHeight =
                            (listeningTimeMs.toFloat() / maxValue.toFloat()) * chartHeight
                        val centerX = slotWidth * (index + 0.5f)

                        drawLine(
                            color = chartColor,
                            start = Offset(centerX, chartHeight),
                            end = Offset(centerX, chartHeight - barHeight),
                            strokeWidth = barWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                chartValues.forEach { (epochDay, listeningTimeMs) ->
                    val dayOfWeek = ((epochDay + 3L) % 7L).toInt()
                    val dayLabel = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[dayOfWeek]
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = dayLabel,
                            style = AppTheme.typography.labelSmall,
                            color = mutedColor
                        )
                        Text(
                            text = if (listeningTimeMs > 0L) formatCompactDuration(listeningTimeMs) else "–",
                            style = AppTheme.typography.labelSmall,
                            color = AppTheme.colors.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = "Daily listening time over the last 7 calendar days",
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.onSurfaceVariant
            )
        }
    }
}

private fun formatCompactDuration(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0L) / 1_000L
    val totalMinutes = totalSeconds / 60L
    return when {
        totalMinutes >= 60L -> "${totalMinutes / 60L}h${totalMinutes % 60L}m"
        totalMinutes > 0L -> "${totalMinutes}m"
        else -> "${totalSeconds}s"
    }
}

@Composable
private fun AnalyticsMessage(
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = AppTheme.typography.titleLarge,
                color = AppTheme.colors.onSurface
            )
            Text(
                text = subtitle,
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.onSurfaceVariant
            )
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L

    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        minutes > 0L && seconds > 0L -> "${minutes}m ${seconds}s"
        minutes > 0L -> "${minutes}m"
        else -> "${seconds}s"
    }
}

private fun formatCount(count: Int, singular: String): String {
    val safeCount = count.coerceAtLeast(0)
    val noun = if (safeCount == 1) singular else "${singular}s"
    return "$safeCount $noun"
}
