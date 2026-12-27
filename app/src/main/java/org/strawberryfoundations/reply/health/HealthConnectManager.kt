package org.strawberryfoundations.reply.health

import android.content.Context
import android.util.Log
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.strawberryfoundations.reply.core.SettingsDataStore
import org.strawberryfoundations.reply.room.AppDatabase
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.ExerciseGroup
import org.strawberryfoundations.reply.room.entities.SessionStatus
import org.strawberryfoundations.reply.room.entities.SetType
import org.strawberryfoundations.reply.room.entities.WorkoutSession
import org.strawberryfoundations.reply.room.entities.WorkoutSet
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal data class ExerciseTypeMapping(
    val sessionType: Int,
    val segmentType: Int
)

/**
 * Integrates Reply workout sessions with Android Health Connect.
 * Uses idempotent `clientRecordId = session.syncId` so re-exporting never creates duplicate records,
 * and enriches sessions with keyword-mapped exercise/segment types and formatted set notes.
 */
object HealthConnectManager {
    private const val TAG = "HealthConnectManager"

    val PERMISSIONS: Set<String> = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    )

    fun isAvailable(context: Context): Boolean {
        return HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }

    fun createPermissionRequestContract(): ActivityResultContract<Set<String>, Set<String>> {
        return PermissionController.createRequestPermissionResultContract()
    }

    suspend fun hasAllPermissions(context: Context): Boolean {
        if (!isAvailable(context)) return false
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(PERMISSIONS)
        } catch (e: Exception) {
            Log.w(TAG, "Failed checking Health Connect permissions", e)
            false
        }
    }

    /**
     * Automatically exports completed workout sessions when enabled in settings and Health Connect
     * write permission has been granted. Safe to invoke after Wearable Data Layer syncs.
     */
    suspend fun exportCompletedSessionsIfEnabled(context: Context): Int = withContext(Dispatchers.IO) {
        val enabled = runCatching {
            SettingsDataStore(context.applicationContext).settingsFlow.first().healthConnectAutoExport
        }.getOrDefault(false)
        if (!enabled) return@withContext 0
        if (!isAvailable(context)) return@withContext 0
        val granted = runCatching {
            HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
        }.getOrDefault(emptySet())
        if (!granted.contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class))) {
            return@withContext 0
        }
        runCatching { exportCompletedSessions(context) }
            .onFailure { e -> Log.w(TAG, "Auto-export to Health Connect failed", e) }
            .getOrDefault(0)
    }

    /**
     * Exports all completed workout sessions to Health Connect.
     * @return Number of sessions successfully inserted/updated.
     */
    suspend fun exportCompletedSessions(context: Context): Int = withContext(Dispatchers.IO) {
        if (!isAvailable(context)) return@withContext 0
        val client = HealthConnectClient.getOrCreate(context)
        val db = AppDatabase.getInstance(context)
        val exercisesById = db.trainingDao().getAllIncludingDeletedOnce().associateBy { it.id }
        val completedSessions = db.workoutSessionDao().getAllOnce().filter { session ->
            val endedAt = session.endedAt
            session.status == SessionStatus.COMPLETED &&
                endedAt != null &&
                endedAt > session.startedAt
        }

        if (completedSessions.isEmpty()) return@withContext 0

        val zone = ZoneId.systemDefault()
        val records = completedSessions.map { session ->
            buildExerciseSessionRecord(
                session = session,
                exercise = exercisesById[session.exerciseId],
                zone = zone
            )
        }

        if (records.isEmpty()) return@withContext 0

        // Insert in chunks to stay well within Binder transaction limits
        var exported = 0
        records.chunked(50).forEach { chunk ->
            client.insertRecords(chunk)
            exported += chunk.size
        }
        exported
    }

    internal fun buildExerciseSessionRecord(
        session: WorkoutSession,
        exercise: Exercise?,
        zone: ZoneId = ZoneId.systemDefault()
    ): ExerciseSessionRecord {
        val startInstant = Instant.ofEpochMilli(session.startedAt)
        val rawEndMillis = session.endedAt
            ?: (session.startedAt + session.elapsedSeconds.coerceAtLeast(60L) * 1000L)
        val endInstant = Instant.ofEpochMilli(rawEndMillis.coerceAtLeast(session.startedAt + 1000L))
        val mapping = resolveExerciseTypeMapping(exercise)
        val sets = session.decodedSets()

        val segments = if (sets.isNotEmpty()) {
            val spanMs = (endInstant.toEpochMilli() - startInstant.toEpochMilli())
                .coerceAtLeast(sets.size * 1000L)
            val stepMs = (spanMs / sets.size).coerceAtLeast(1000L)
            sets.mapIndexed { idx, set ->
                val segStart = Instant.ofEpochMilli(
                    (startInstant.toEpochMilli() + idx * stepMs)
                        .coerceAtMost(endInstant.toEpochMilli() - 1000L)
                )
                val segEnd = Instant.ofEpochMilli(
                    (segStart.toEpochMilli() + stepMs).coerceAtMost(endInstant.toEpochMilli())
                )
                ExerciseSegment(
                    startTime = segStart,
                    endTime = if (segEnd.isAfter(segStart)) segEnd else segStart.plusSeconds(1),
                    segmentType = mapping.segmentType,
                    repetitions = set.reps.coerceAtLeast(0)
                )
            }
        } else {
            emptyList()
        }

        return ExerciseSessionRecord(
            startTime = startInstant,
            startZoneOffset = zone.rules.getOffset(startInstant),
            endTime = endInstant,
            endZoneOffset = zone.rules.getOffset(endInstant),
            exerciseType = mapping.sessionType,
            title = exercise?.name ?: "Reply Workout",
            notes = formatSessionNotes(session, exercise, sets),
            segments = segments,
            metadata = Metadata.manualEntry(
                clientRecordId = session.syncId.ifBlank {
                    "reply-session-${session.exerciseId}-${session.startedAt}"
                },
                clientRecordVersion = session.updatedAt.coerceAtLeast(0L)
            )
        )
    }

    internal fun formatSessionNotes(
        session: WorkoutSession,
        exercise: Exercise?,
        sets: List<WorkoutSet>
    ): String? {
        val parts = mutableListOf<String>()
        val trimmedNote = session.notes.trim()
        if (trimmedNote.isNotEmpty()) {
            parts += trimmedNote
        }

        if (sets.isNotEmpty()) {
            val unit = exercise?.weightUnit?.ifBlank { "kg" } ?: "kg"
            val lines = sets.map { set ->
                val duration = set.durationSeconds
                val formattedWeight = formatWeight(set.weight)
                val typeSuffix = when (set.setType) {
                    SetType.WARMUP -> " (warmup)"
                    SetType.DROP_SET -> " (drop)"
                    SetType.WORKING -> ""
                }
                val rpeSuffix = set.rpe?.let { " @ RPE $it" } ?: ""
                val base = when {
                    duration != null && duration > 0 && set.reps <= 0 && set.weight > 0.0 ->
                        "Set ${set.setNumber}: $formattedWeight $unit for ${duration}s"
                    duration != null && duration > 0 && set.reps <= 0 ->
                        "Set ${set.setNumber}: ${duration}s"
                    set.weight > 0.0 ->
                        "Set ${set.setNumber}: $formattedWeight $unit × ${set.reps}"
                    else ->
                        "Set ${set.setNumber}: ${set.reps} reps"
                }
                "$base$typeSuffix$rpeSuffix"
            }
            parts += lines.joinToString("\n")
        }

        val hrParts = buildList {
            session.avgHeartRate?.let { add("Avg HR: $it bpm") }
            session.maxHeartRate?.let { add("Max HR: $it bpm") }
        }
        if (hrParts.isNotEmpty()) {
            parts += hrParts.joinToString(" • ")
        }

        return parts.joinToString("\n\n").ifBlank { null }
    }

    internal fun resolveExerciseTypeMapping(exercise: Exercise?): ExerciseTypeMapping {
        val name = exercise?.name?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val group = exercise?.group ?: ExerciseGroup.OTHER
        if (group == ExerciseGroup.CARDIO) {
            return resolveCardioMapping(name)
        }

        val sessionType = when (group) {
            ExerciseGroup.UPPER_BODY, ExerciseGroup.LEGS -> ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING
            else -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
        }

        val segmentType = resolveStrengthSegmentType(name, group)
        return ExerciseTypeMapping(sessionType = sessionType, segmentType = segmentType)
    }

    private fun resolveCardioMapping(name: String): ExerciseTypeMapping = when {
        name.containsAny("treadmill") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING_TREADMILL
        )
        name.containsAny("stationary bike", "spin", "ergometer", "exercise bike") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BIKING_STATIONARY
        )
        name.containsAny("bike", "cycling", "bicycle") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BIKING
        )
        name.containsAny("rowing", "rower") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_ROWING_MACHINE
        )
        name.containsAny("elliptical", "crosstrainer", "cross trainer") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_ELLIPTICAL
        )
        name.containsAny("stair", "stepmill") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_STAIR_CLIMBING_MACHINE
        )
        name.containsAny("swim") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_SWIMMING_POOL
        )
        name.containsAny("walk") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_WALKING
        )
        name.containsAny("jump rope", "skipping") -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_JUMP_ROPE
        )
        else -> ExerciseTypeMapping(
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING
        )
    }

    private fun resolveStrengthSegmentType(name: String, group: ExerciseGroup): Int = when {
        name.containsAny("bench press", "chest press", "incline press", "decline press") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS
        name.containsAny("barbell shoulder press", "military press", "overhead press") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BARBELL_SHOULDER_PRESS
        name.containsAny("shoulder press", "ohp") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_SHOULDER_PRESS
        name.containsAny("deadlift", "rdl") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_DEADLIFT
        name.containsAny("squat") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT
        name.containsAny("leg press") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_PRESS
        name.containsAny("leg curl", "hamstring curl") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_CURL
        name.containsAny("leg extension", "quad extension") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_EXTENSION
        name.containsAny("leg raise") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_RAISE
        name.containsAny("lunge") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LUNGE
        name.containsAny("hip thrust", "glute bridge") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_HIP_THRUST
        name.containsAny("lat pulldown", "lat pull-down", "lat pull down", "pulldown") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LAT_PULL_DOWN
        name.containsAny("pull-up", "pullup", "pull up", "chin-up", "chinup", "chin up") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_PULL_UP
        name.containsAny("row") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_ROW
        name.containsAny("lateral raise", "side raise") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LATERAL_RAISE
        name.containsAny("front raise") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_FRONT_RAISE
        name.containsAny("tricep", "skull crusher", "pushdown", "dip") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_DOUBLE_ARM_TRICEPS_EXTENSION
        name.containsAny("curl") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_ARM_CURL
        name.containsAny("back extension", "hyperextension") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BACK_EXTENSION
        name.containsAny("plank") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_PLANK
        name.containsAny("crunch") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_CRUNCH
        name.containsAny("sit-up", "situp", "sit up") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_SIT_UP
        name.containsAny("burpee") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BURPEE
        name.containsAny("kettlebell swing") ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_KETTLEBELL_SWING
        group == ExerciseGroup.UPPER_BODY || group == ExerciseGroup.LEGS ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
        else ->
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { contains(it) }

    private fun formatWeight(weight: Double): String {
        val rounded = weight.toLong()
        return if (weight == rounded.toDouble()) {
            rounded.toString()
        } else {
            String.format(Locale.ROOT, "%.1f", weight).trimEnd('0').trimEnd('.')
        }
    }
}
