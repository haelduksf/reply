package org.strawberryfoundations.wear.reply.ui.views

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlinx.serialization.json.Json
import org.strawberryfoundations.material.symbols.MaterialSymbols
import org.strawberryfoundations.material.symbols.default.Check
import org.strawberryfoundations.reply.core.RecentWorkoutItem
import org.strawberryfoundations.reply.core.WorkoutSummaryData
import org.strawberryfoundations.reply.core.buildRecentWorkoutsFeed
import org.strawberryfoundations.reply.core.formatSummaryDuration
import org.strawberryfoundations.reply.core.formatSummaryVolume
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.WorkoutSet
import org.strawberryfoundations.reply.room.viewmodels.CompletedWorkoutViewModel
import org.strawberryfoundations.reply.room.viewmodels.ExerciseViewModel
import org.strawberryfoundations.reply.room.viewmodels.WorkoutSessionViewModel
import org.strawberryfoundations.wear.reply.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val recentDetailJson = Json { ignoreUnknownKeys = true }

@Composable
fun RecentWorkoutsScreen(
    completedWorkoutViewModel: CompletedWorkoutViewModel = viewModel(),
    sessionViewModel: WorkoutSessionViewModel = viewModel(),
    exerciseViewModel: ExerciseViewModel = viewModel(),
    @Suppress("UNUSED_PARAMETER") onOpenSummary: (WorkoutSummaryData) -> Unit = {}
) {
    val savedWorkouts by completedWorkoutViewModel.workouts.collectAsState()
    val allSessions by sessionViewModel.allSessions.collectAsState()
    val exercises by exerciseViewModel.trainings.collectAsState()
    val exercisesById = remember(exercises) { exercises.associateBy { it.id } }

    val feed = remember(savedWorkouts, allSessions, exercisesById) {
        buildRecentWorkoutsFeed(
            savedWorkouts = savedWorkouts,
            allSessions = allSessions,
            exercisesById = exercisesById
        )
    }

    var selectedWorkout by remember { mutableStateOf<RecentWorkoutItem?>(null) }

    RecentWorkoutsListContent(
        feed = feed,
        onWorkoutClick = { selectedWorkout = it }
    )

    selectedWorkout?.let { item ->
        CompletedWorkoutDetailDialog(
            item = item,
            exercisesById = exercisesById,
            onDismiss = { selectedWorkout = null }
        )
    }
}

@Composable
private fun RecentWorkoutsListContent(
    feed: List<RecentWorkoutItem>,
    onWorkoutClick: (RecentWorkoutItem) -> Unit
) {
    val listState = rememberScalingLazyListState()
    val rotaryFocusRequester = remember { FocusRequester() }
    val todayLabel = stringResource(R.string.today)
    val yesterdayLabel = stringResource(R.string.yesterday)
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateTimeFormatter = remember { SimpleDateFormat("dd.MM.yy HH:mm", Locale.getDefault()) }

    ScreenScaffold(scrollState = listState) { paddingValues ->
        ScalingLazyColumn(
            state = listState,
            contentPadding = paddingValues,
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(rotaryFocusRequester)
                .requestFocusOnHierarchyActive()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(listState),
                    focusRequester = rotaryFocusRequester
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            autoCentering = null
        ) {
            item(key = "header") {
                ListHeader {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = stringResource(R.string.recent_workouts),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.recent_workouts),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (feed.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.no_recent_workouts),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp)
                    )
                }
            } else {
                items(
                    count = feed.size,
                    key = { feed[it].stableKey }
                ) { idx ->
                    val item = feed[idx]
                    val summary = item.summary
                    val timestampLabel = remember(item.endedAtMs, todayLabel, yesterdayLabel) {
                        formatWorkoutTimestamp(
                            timestampMs = item.endedAtMs,
                            todayLabel = todayLabel,
                            yesterdayLabel = yesterdayLabel,
                            timeFormatter = timeFormatter,
                            dateTimeFormatter = dateTimeFormatter
                        )
                    }
                    val durationText = formatSummaryDuration(summary.durationSeconds)
                    val setsText = if (summary.totalExercises > 1) {
                        "${summary.exercisesCompleted}/${summary.totalExercises} • ${summary.totalSets} ${stringResource(R.string.sets).lowercase()}"
                    } else {
                        "${summary.totalSets} ${stringResource(R.string.sets).lowercase()}"
                    }
                    val secondaryMetric = when {
                        summary.totalVolume > 0.0 -> "${formatSummaryVolume(summary.totalVolume)} ${summary.weightUnit}"
                        summary.totalTimedSeconds > 0 -> formatSummaryDuration(summary.totalTimedSeconds.toLong())
                        summary.totalReps > 0 -> "${summary.totalReps} ${stringResource(R.string.reps_unit)}"
                        else -> null
                    }
                    val metricsLine = listOfNotNull(durationText, setsText, secondaryMetric).joinToString(" • ")

                    FilledTonalButton(
                        onClick = { onWorkoutClick(item) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = summary.title.ifBlank { stringResource(R.string.workout) },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp)
                                )
                                Icon(
                                    imageVector = if (summary.isCompletedAll) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = if (summary.isCompletedAll) Color(0xFF66BB6A) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = timestampLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (summary.avgHeartRate != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = Color(0xFFEF5350),
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Text(
                                            text = "${summary.avgHeartRate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Text(
                                text = metricsLine,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedWorkoutDetailDialog(
    item: RecentWorkoutItem,
    exercisesById: Map<Long, Exercise>,
    onDismiss: () -> Unit
) {
    var isVisible by remember { mutableStateOf(true) }
    Dialog(
        visible = isVisible,
        onDismissRequest = {
            isVisible = false
            onDismiss()
        }
    ) {
        CompletedWorkoutDetailContent(
            item = item,
            exercisesById = exercisesById,
            onClose = {
                isVisible = false
                onDismiss()
            }
        )
    }
}

@Composable
private fun CompletedWorkoutDetailContent(
    item: RecentWorkoutItem,
    exercisesById: Map<Long, Exercise>,
    onClose: () -> Unit
) {
    val listState = rememberScalingLazyListState()
    val rotaryFocusRequester = remember { FocusRequester() }
    val dateTimeFormatter = remember { SimpleDateFormat("dd.MM.yy HH:mm", Locale.getDefault()) }
    val summary = item.summary

    val setsValue = if (summary.totalExercises > 1) {
        "${summary.totalSets} (${summary.exercisesCompleted}/${summary.totalExercises})"
    } else {
        summary.totalSets.toString()
    }
    val bottomLeftStat: Pair<String, String> = when {
        summary.totalVolume > 0.0 -> {
            stringResource(R.string.summary_volume) to "${formatSummaryVolume(summary.totalVolume)} ${summary.weightUnit}"
        }
        summary.totalTimedSeconds > 0 -> {
            stringResource(R.string.active_time) to formatSummaryDuration(summary.totalTimedSeconds.toLong())
        }
        else -> {
            stringResource(R.string.summary_reps) to summary.totalReps.toString()
        }
    }
    val bottomRightIsHr = summary.avgHeartRate != null
    val bottomRightStat: Pair<String, String> = when {
        summary.avgHeartRate != null -> {
            val maxSuffix = summary.maxHeartRate?.let { " / $it" } ?: ""
            stringResource(R.string.summary_avg_hr) to "${summary.avgHeartRate}$maxSuffix"
        }
        summary.totalVolume > 0.0 && summary.totalTimedSeconds > 0 -> {
            stringResource(R.string.active_time) to formatSummaryDuration(summary.totalTimedSeconds.toLong())
        }
        summary.totalVolume > 0.0 && summary.totalReps > 0 -> {
            stringResource(R.string.summary_reps) to summary.totalReps.toString()
        }
        else -> {
            stringResource(R.string.summary_exercises) to "${summary.exercisesCompleted}/${summary.totalExercises}"
        }
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onClose,
                buttonSize = EdgeButtonSize.Small
            ) {
                Icon(
                    imageVector = MaterialSymbols.Default.Check,
                    contentDescription = stringResource(R.string.close)
                )
            }
        }
    ) { paddingValues ->
        ScalingLazyColumn(
            state = listState,
            contentPadding = paddingValues,
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(rotaryFocusRequester)
                .requestFocusOnHierarchyActive()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(listState),
                    focusRequester = rotaryFocusRequester
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            autoCentering = null
        ) {
            item(key = "detail_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = summary.title.ifBlank { stringResource(R.string.workout) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateTimeFormatter.format(Date(item.endedAtMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            item(key = "detail_stats_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailStatTile(
                        label = stringResource(R.string.summary_duration),
                        value = formatSummaryDuration(summary.durationSeconds),
                        modifier = Modifier.weight(1f)
                    )
                    DetailStatTile(
                        label = stringResource(R.string.summary_sets),
                        value = setsValue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "detail_stats_bottom") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailStatTile(
                        label = bottomLeftStat.first,
                        value = bottomLeftStat.second,
                        modifier = Modifier.weight(1f)
                    )
                    DetailStatTile(
                        label = bottomRightStat.first,
                        value = bottomRightStat.second,
                        isHeartRate = bottomRightIsHr,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (item.sessions.isNotEmpty()) {
                item(key = "exercises_label") {
                    Text(
                        text = stringResource(R.string.summary_exercises),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(
                    count = item.sessions.size,
                    key = { "session_${item.sessions[it].id}" }
                ) { idx ->
                    val session = item.sessions[idx]
                    val exercise = exercisesById[session.exerciseId]
                    val exerciseName = exercise?.name ?: "#${session.exerciseId}"
                    val weightUnit = exercise?.weightUnit ?: summary.weightUnit
                    val sets = remember(session.setsHistory) {
                        try {
                            recentDetailJson.decodeFromString<List<WorkoutSet>>(session.setsHistory)
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                    val setsBreakdown = if (sets.isNotEmpty()) {
                        sets.joinToString(", ") { set ->
                            val dur = set.durationSeconds
                            val w = if (set.weight > 0.0) "${formatSummaryVolume(set.weight)}$weightUnit " else ""
                            if (dur != null && dur > 0) {
                                "${w}${dur}s"
                            } else {
                                "${w}×${set.reps}"
                            }
                        }
                    } else {
                        "${session.setsCompleted} ${stringResource(R.string.sets).lowercase()} • ${formatSummaryVolume(session.currentWeight)} $weightUnit"
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = exerciseName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = setsBreakdown,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isHeartRate: Boolean = false
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isHeartRate) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFEF5350),
                    modifier = Modifier
                        .size(11.dp)
                        .padding(end = 2.dp)
                )
            }
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatWorkoutTimestamp(
    timestampMs: Long,
    todayLabel: String,
    yesterdayLabel: String,
    timeFormatter: SimpleDateFormat,
    dateTimeFormatter: SimpleDateFormat
): String {
    val yesterdayMs = timestampMs + DateUtils.DAY_IN_MILLIS
    return when {
        DateUtils.isToday(timestampMs) -> "$todayLabel, ${timeFormatter.format(Date(timestampMs))}"
        DateUtils.isToday(yesterdayMs) -> "$yesterdayLabel, ${timeFormatter.format(Date(timestampMs))}"
        else -> dateTimeFormatter.format(Date(timestampMs))
    }
}
