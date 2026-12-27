package org.strawberryfoundations.reply.core

import org.strawberryfoundations.reply.room.entities.WorkoutSession
import org.strawberryfoundations.reply.room.entities.WorkoutSetJson
import kotlin.math.roundToInt

/**
 * Aggregated metrics displayed on the post-workout summary screen.
 */
data class WorkoutSummaryData(
    val title: String,
    val isCompletedAll: Boolean,
    val durationSeconds: Long,
    val exercisesCompleted: Int,
    val totalExercises: Int,
    val totalSets: Int,
    val totalReps: Int,
    val totalTimedSeconds: Int,
    val totalVolume: Double,
    val weightUnit: String,
    val avgHeartRate: Int?,
    val maxHeartRate: Int?
)

/**
 * Computes a [WorkoutSummaryData] snapshot across all [sessions] belonging to a finished
 * single-exercise or routine workout.
 */
fun buildWorkoutSummary(
    title: String,
    isCompletedAll: Boolean,
    sessions: List<WorkoutSession>,
    totalExercises: Int,
    weightUnit: String,
    avgHeartRate: Int?,
    maxHeartRate: Int?,
    endedAtMs: Long,
    fallbackStartedAtMs: Long = endedAtMs,
    overrideDurationSeconds: Long? = null,
    queueItems: List<QueuedExercise> = emptyList()
): WorkoutSummaryData {
    var totalSets = 0
    var totalReps = 0
    var totalTimedSeconds = 0
    var totalVolume = 0.0
    var sessionExercisesCompleted = 0

    for (session in sessions) {
        val sets = WorkoutSetJson.decode(session.setsHistory)
        val sessionSetsCount = maxOf(sets.size, session.setsCompleted)
        if (sessionSetsCount > 0) {
            sessionExercisesCompleted++
        }
        totalSets += sessionSetsCount
        for (set in sets) {
            val dur = set.durationSeconds
            if (dur != null && dur > 0) {
                totalTimedSeconds += dur
            } else if (set.reps > 0) {
                totalReps += set.reps
                if (set.weight > 0.0) {
                    totalVolume += set.weight * set.reps
                }
            }
        }
    }

    val safeTotalExercises = totalExercises.coerceAtLeast(1)
    val queueExercisesCompleted = queueItems.count {
        it.setsCompleted > 0 || it.status == QueuedExerciseStatus.COMPLETED
    }
    val exercisesCompleted = maxOf(sessionExercisesCompleted, queueExercisesCompleted)
        .coerceAtMost(safeTotalExercises)

    val earliestSessionStartMs = sessions.minOfOrNull { it.startedAt }
    val earliestStartMs = if (earliestSessionStartMs != null) {
        minOf(fallbackStartedAtMs, earliestSessionStartMs)
    } else {
        fallbackStartedAtMs
    }
    val durationSeconds = overrideDurationSeconds
        ?: ((endedAtMs - earliestStartMs) / 1000L).coerceAtLeast(0L)

    val resolvedAvgHr = avgHeartRate ?: sessions.mapNotNull { it.avgHeartRate }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    val resolvedMaxHr = maxHeartRate ?: sessions.mapNotNull { it.maxHeartRate }.maxOrNull()

    return WorkoutSummaryData(
        title = title,
        isCompletedAll = isCompletedAll,
        durationSeconds = durationSeconds,
        exercisesCompleted = exercisesCompleted,
        totalExercises = safeTotalExercises,
        totalSets = totalSets,
        totalReps = totalReps,
        totalTimedSeconds = totalTimedSeconds,
        totalVolume = totalVolume,
        weightUnit = weightUnit,
        avgHeartRate = resolvedAvgHr,
        maxHeartRate = resolvedMaxHr
    )
}

/** Formats elapsed seconds as `M:SS` or `H:MM:SS` for summary tiles. */
fun formatSummaryDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val seconds = safe % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** Formats total lifted volume without trailing `.0` when whole. */
fun formatSummaryVolume(volume: Double): String {
    val rounded = (volume * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) {
        rounded.toInt().toString()
    } else {
        "%.1f".format(rounded)
    }
}
