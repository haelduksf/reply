package org.strawberryfoundations.reply.core

import kotlinx.serialization.json.Json
import org.strawberryfoundations.reply.room.entities.CompletedWorkout
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.SessionStatus
import org.strawberryfoundations.reply.room.entities.WorkoutSession

/**
 * Unified presentation model for a recently completed workout, backed either by an explicit
 * [CompletedWorkout] record or grouped from legacy/synced [WorkoutSession] rows.
 */
data class RecentWorkoutItem(
    val stableKey: String,
    val summary: WorkoutSummaryData,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val sessions: List<WorkoutSession>,
    val savedWorkout: CompletedWorkout? = null
)

private val recentWorkoutsJson = Json { ignoreUnknownKeys = true }

fun CompletedWorkout.toWorkoutSummaryData(): WorkoutSummaryData {
    return WorkoutSummaryData(
        title = title,
        isCompletedAll = isCompletedAll,
        durationSeconds = durationSeconds,
        exercisesCompleted = exercisesCompleted,
        totalExercises = totalExercises,
        totalSets = totalSets,
        totalReps = totalReps,
        totalTimedSeconds = totalTimedSeconds,
        totalVolume = totalVolume,
        weightUnit = weightUnit,
        avgHeartRate = avgHeartRate,
        maxHeartRate = maxHeartRate
    )
}

fun WorkoutSummaryData.toCompletedWorkoutEntity(
    startedAtMs: Long,
    endedAtMs: Long,
    sessionIds: List<Long>
): CompletedWorkout {
    return CompletedWorkout(
        title = title,
        isCompletedAll = isCompletedAll,
        startedAtMs = startedAtMs,
        endedAtMs = endedAtMs,
        durationSeconds = durationSeconds,
        exercisesCompleted = exercisesCompleted,
        totalExercises = totalExercises,
        totalSets = totalSets,
        totalReps = totalReps,
        totalTimedSeconds = totalTimedSeconds,
        totalVolume = totalVolume,
        weightUnit = weightUnit,
        avgHeartRate = avgHeartRate,
        maxHeartRate = maxHeartRate,
        sessionIdsJson = recentWorkoutsJson.encodeToString(sessionIds)
    )
}

/**
 * Builds the chronological (newest-first) list of recently completed workouts by combining saved
 * [CompletedWorkout] records with any older or synced [WorkoutSession] rows that aren't already
 * covered by a saved workout record. Adjacent uncovered sessions within [gapThresholdMs] are
 * grouped into a single workout entry.
 */
fun buildRecentWorkoutsFeed(
    savedWorkouts: List<CompletedWorkout>,
    allSessions: List<WorkoutSession>,
    exercisesById: Map<Long, Exercise>,
    gapThresholdMs: Long = 45L * 60_000L
): List<RecentWorkoutItem> {
    val sessionsById = allSessions.associateBy { it.id }
    val coveredSessionIds = HashSet<Long>()
    val result = ArrayList<RecentWorkoutItem>(savedWorkouts.size + 8)

    for (saved in savedWorkouts) {
        val ids = try {
            recentWorkoutsJson.decodeFromString<List<Long>>(saved.sessionIdsJson)
        } catch (_: Exception) {
            emptyList()
        }
        coveredSessionIds.addAll(ids)
        val matchedSessions = ids.mapNotNull { sessionsById[it] }.sortedBy { it.startedAt }
        result.add(
            RecentWorkoutItem(
                stableKey = "saved_${saved.id}",
                summary = saved.toWorkoutSummaryData(),
                startedAtMs = saved.startedAtMs,
                endedAtMs = saved.endedAtMs,
                sessions = matchedSessions,
                savedWorkout = saved
            )
        )
    }

    val uncoveredCompleted = allSessions
        .filter { it.status == SessionStatus.COMPLETED && it.setsCompleted > 0 && it.id !in coveredSessionIds }
        .sortedBy { it.startedAt }

    if (uncoveredCompleted.isNotEmpty()) {
        val groups = mutableListOf<MutableList<WorkoutSession>>()
        for (session in uncoveredCompleted) {
            val currentGroup = groups.lastOrNull()
            if (currentGroup == null) {
                groups.add(mutableListOf(session))
            } else {
                val prev = currentGroup.last()
                val prevEndMs = prev.endedAt ?: (prev.startedAt + prev.elapsedSeconds * 1000L)
                if (session.startedAt - prevEndMs <= gapThresholdMs) {
                    currentGroup.add(session)
                } else {
                    groups.add(mutableListOf(session))
                }
            }
        }

        for (group in groups) {
            val first = group.first()
            val distinctExerciseIds = group.map { it.exerciseId }.distinct()
            val firstExercise = exercisesById[first.exerciseId]
            val firstName = firstExercise?.name ?: "#${first.exerciseId}"
            val title = if (distinctExerciseIds.size <= 1) {
                firstName
            } else {
                "$firstName + ${distinctExerciseIds.size - 1}"
            }
            val startedAtMs = group.minOf { it.startedAt }
            val endedAtMs = group.maxOf { it.endedAt ?: (it.startedAt + it.elapsedSeconds * 1000L) }
            val dominantWeightUnit = group
                .filter { it.currentWeight > 0.0 }
                .mapNotNull { exercisesById[it.exerciseId]?.weightUnit?.ifBlank { "kg" } }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
                ?: firstExercise?.weightUnit?.ifBlank { "kg" }
                ?: "kg"
            val summary = buildWorkoutSummary(
                title = title,
                isCompletedAll = true,
                sessions = group,
                totalExercises = distinctExerciseIds.size,
                weightUnit = dominantWeightUnit,
                avgHeartRate = null,
                maxHeartRate = null,
                endedAtMs = endedAtMs,
                fallbackStartedAtMs = startedAtMs,
                overrideDurationSeconds = if (group.size == 1 && first.elapsedSeconds > 0L) {
                    first.elapsedSeconds
                } else {
                    null
                }
            )
            result.add(
                RecentWorkoutItem(
                    stableKey = "legacy_${first.id}",
                    summary = summary,
                    startedAtMs = startedAtMs,
                    endedAtMs = endedAtMs,
                    sessions = group,
                    savedWorkout = null
                )
            )
        }
    }

    return result.sortedByDescending { it.endedAtMs }
}
