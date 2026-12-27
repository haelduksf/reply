package org.strawberryfoundations.reply

import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.strawberryfoundations.reply.health.HealthConnectManager
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.ExerciseGroup
import org.strawberryfoundations.reply.room.entities.SessionStatus
import org.strawberryfoundations.reply.room.entities.SetType
import org.strawberryfoundations.reply.room.entities.WorkoutSession
import org.strawberryfoundations.reply.room.entities.WorkoutSet
import org.strawberryfoundations.reply.room.entities.WorkoutSetJson
import java.time.ZoneOffset

class HealthConnectManagerTest {

    @Test
    fun mapsWeightliftingAndCardioExercisesToCompatibleSegments() {
        val bench = Exercise(id = 1L, name = "Incline Bench Press", group = ExerciseGroup.UPPER_BODY)
        val benchMap = HealthConnectManager.resolveExerciseTypeMapping(bench)
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING, benchMap.sessionType)
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS, benchMap.segmentType)

        val treadmill = Exercise(id = 2L, name = "Treadmill Run", group = ExerciseGroup.CARDIO)
        val treadmillMap = HealthConnectManager.resolveExerciseTypeMapping(treadmill)
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL, treadmillMap.sessionType)
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING_TREADMILL, treadmillMap.segmentType)

        val plank = Exercise(id = 3L, name = "Plank", group = ExerciseGroup.OTHER)
        val plankMap = HealthConnectManager.resolveExerciseTypeMapping(plank)
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, plankMap.sessionType)
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_PLANK, plankMap.segmentType)
    }

    @Test
    fun buildsRecordWithSegmentsFormattedNotesAndSyncId() {
        val exercise = Exercise(id = 5L, name = "Barbell Squat", group = ExerciseGroup.LEGS, weightUnit = "kg")
        val sets = listOf(
            WorkoutSet(setNumber = 1, weight = 80.0, reps = 8, setType = SetType.WARMUP),
            WorkoutSet(setNumber = 2, weight = 100.0, reps = 5, setType = SetType.WORKING, rpe = 8),
            WorkoutSet(setNumber = 3, weight = 0.0, reps = 0, durationSeconds = 45)
        )
        val session = WorkoutSession(
            id = 11L,
            exerciseId = 5L,
            startedAt = 1_700_000_000_000L,
            endedAt = 1_700_000_180_000L,
            status = SessionStatus.COMPLETED,
            currentWeight = 100.0,
            setsCompleted = 3,
            setsHistory = WorkoutSetJson.encode(sets),
            notes = "Felt strong",
            avgHeartRate = 132,
            maxHeartRate = 158,
            syncId = "sync-uuid-123"
        )

        val record = HealthConnectManager.buildExerciseSessionRecord(
            session = session,
            exercise = exercise,
            zone = ZoneOffset.UTC
        )

        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING, record.exerciseType)
        assertEquals(3, record.segments.size)
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT, record.segments.first().segmentType)
        assertEquals("sync-uuid-123", record.metadata.clientRecordId)
        assertNotNull(record.notes)
        assertTrue(record.notes!!.contains("Felt strong"))
        assertTrue(record.notes!!.contains("Set 1: 80 kg × 8 (warmup)"))
        assertTrue(record.notes!!.contains("Set 2: 100 kg × 5 @ RPE 8"))
        assertTrue(record.notes!!.contains("Set 3: 45s"))
        assertTrue(record.notes!!.contains("Avg HR: 132 bpm"))
        assertTrue(record.notes!!.contains("Max HR: 158 bpm"))
    }

    @Test
    fun omitsOverlappingSegmentsForVeryShortSessionsAndUsesWordBoundaryForRow() {
        val narrowPushup = Exercise(id = 10L, name = "Narrow Grip Push-up", group = ExerciseGroup.UPPER_BODY)
        val narrowMap = HealthConnectManager.resolveExerciseTypeMapping(narrowPushup)
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING, narrowMap.segmentType)

        val row = Exercise(id = 11L, name = "Dumbbell Row", group = ExerciseGroup.UPPER_BODY)
        val rowMap = HealthConnectManager.resolveExerciseTypeMapping(row)
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_ROW, rowMap.segmentType)

        val fastSession = WorkoutSession(
            id = 12L,
            exerciseId = 11L,
            startedAt = 1_700_000_000_000L,
            endedAt = 1_700_000_002_000L,
            status = SessionStatus.COMPLETED,
            currentWeight = 20.0,
            setsCompleted = 3,
            setsHistory = WorkoutSetJson.encode(
                listOf(
                    WorkoutSet(1, 20.0, 10),
                    WorkoutSet(2, 20.0, 10),
                    WorkoutSet(3, 20.0, 10)
                )
            ),
            syncId = "fast-sync-id"
        )
        val fastRecord = HealthConnectManager.buildExerciseSessionRecord(
            session = fastSession,
            exercise = row,
            zone = ZoneOffset.UTC
        )
        assertTrue(fastRecord.segments.isEmpty())
    }
}
