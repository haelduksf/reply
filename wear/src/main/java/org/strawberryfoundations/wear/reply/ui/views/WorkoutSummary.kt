package org.strawberryfoundations.wear.reply.ui.views

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import org.strawberryfoundations.reply.core.WorkoutSummaryData
import org.strawberryfoundations.reply.core.formatSummaryDuration
import org.strawberryfoundations.reply.core.formatSummaryVolume
import org.strawberryfoundations.wear.reply.R

/**
 * Compact 2x2 stat grid summary screen matching reply-wearos so all key stats and the
 * Done button fit on a single watch screen without scrolling.
 */
@Composable
fun WorkoutSummaryScreen(
    summary: WorkoutSummaryData,
    useHapticFeedback: Boolean = true,
    onDone: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val hasCompletedSets = summary.totalSets > 0
    val headerText = if (summary.isCompletedAll || hasCompletedSets) {
        stringResource(R.string.workout_complete)
    } else {
        stringResource(R.string.workout_ended)
    }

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
            stringResource(R.string.summary_avg_hr) to "${summary.avgHeartRate} bpm"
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

    ScreenScaffold {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 52.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (hasCompletedSets) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = if (hasCompletedSets) Color(0xFF66BB6A) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = headerText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hasCompletedSets) Color(0xFF66BB6A) else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = summary.title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE)
                        .padding(top = 1.dp, bottom = 6.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SummaryStatTile(
                        label = stringResource(R.string.summary_duration),
                        value = formatSummaryDuration(summary.durationSeconds),
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        label = stringResource(R.string.summary_sets),
                        value = setsValue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SummaryStatTile(
                        label = bottomLeftStat.first,
                        value = bottomLeftStat.second,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        label = bottomRightStat.first,
                        value = bottomRightStat.second,
                        isHeartRate = bottomRightIsHr,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            EdgeButton(
                onClick = {
                    if (useHapticFeedback) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    }
                    onDone()
                },
                buttonSize = EdgeButtonSize.Small,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Text(
                    text = stringResource(R.string.done),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SummaryStatTile(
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
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
