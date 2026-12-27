package org.strawberryfoundations.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.strawberryfoundations.reply.core.QueuedExerciseStatus
import org.strawberryfoundations.reply.core.WorkoutQueueTransitions
import org.strawberryfoundations.reply.core.buildRecentWorkoutsFeed
import org.strawberryfoundations.reply.core.buildWorkoutSummary
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.SessionStatus
import org.strawberryfoundations.reply.room.entities.WorkoutPlan
import org.strawberryfoundations.reply.room.entities.WorkoutPlanItem
import org.strawberryfoundations.reply.room.entities.WorkoutPlanJson
import org.strawberryfoundations.reply.room.entities.WorkoutSession
import org.strawberryfoundations.reply.room.entities.WorkoutSet
import org.strawberryfoundations.reply.room.entities.WorkoutSetJson

class WorkoutSummaryAndQueueTest {

    @Test
    fun queueTransitionsCompleteDeferDropAndStartTimedSets() {
        val ex1 = Exercise(id = 1L, name = "Bench Press", syncId = "ex-1")
        val ex2 = Exercise(id = 2L, name = "Plank", syncId = "ex-2", setDurationSeconds = 60)
        val plan = WorkoutPlan(
            id = 10L,
            name = "Upper",
            itemsJson = WorkoutPlanJson.encode(
                listOf(
                    WorkoutPlanItem(exerciseSyncId = "ex-1", exerciseId = 1L, targetSets = 1, restSeconds = 90),
                    WorkoutPlanItem(exerciseSyncId = "ex-2", exerciseId = 2L, targetSets = 2, restSeconds = 45)
                )
            )
        )

        var q = WorkoutQueueTransitions.fromPlan(plan, listOf(ex1, ex2))
        assertEquals(2, q.items.size)
        assertEquals(1L, q.activeItem?.exerciseId)

        // Defer bench -> plank becomes active
        q = WorkoutQueueTransitions.deferCurrent(q)!!
        assertEquals(2L, q.activeItem?.exerciseId)
        assertEquals(QueuedExerciseStatus.DEFERRED, q.items.last().status)

        // Complete set 1 of plank -> rest starts
        q = WorkoutQueueTransitions.onSetCompleted(q, nowMs = 1_000L)
        assertEquals(46_000L, q.restEndsAtMs)
        assertNull(q.pendingAdvanceToIndex)

        // Finish rest -> timed set countdown starts for 60s
        q = WorkoutQueueTransitions.onRestFinished(q, nowMs = 46_000L, resolvedExerciseSetDurationSeconds = 60)
        assertEquals(106_000L, q.setEndsAtMs)

        // Complete set 2 of plank -> advances pending to bench
        q = WorkoutQueueTransitions.onSetCompleted(q, nowMs = 106_000L)
        assertNotNull(q.pendingAdvanceToIndex)

        q = WorkoutQueueTransitions.commitPendingAdvance(q)
        assertEquals(1L, q.activeItem?.exerciseId)

        // Drop bench -> no remaining work
        q = WorkoutQueueTransitions.dropCurrent(q)
        assertFalse(q.hasRemainingWork)
    }

    @Test
    fun summaryAggregatesVolumeRepsTimedSecondsAndHr() {
        val s1 = WorkoutSession(
            id = 1L,
            exerciseId = 1L,
            startedAt = 1_000L,
            endedAt = 61_000L,
            status = SessionStatus.COMPLETED,
            currentWeight = 60.0,
            setsCompleted = 2,
            setsHistory = WorkoutSetJson.encode(
                listOf(
                    WorkoutSet(1, 60.0, 8),
                    WorkoutSet(2, 60.0, 6)
                )
            ),
            avgHeartRate = 130,
            maxHeartRate = 152
        )
        val s2 = WorkoutSession(
            id = 2L,
            exerciseId = 2L,
            startedAt = 62_000L,
            endedAt = 122_000L,
            status = SessionStatus.COMPLETED,
            currentWeight = 0.0,
            setsCompleted = 1,
            setsHistory = WorkoutSetJson.encode(
                listOf(
                    WorkoutSet(1, 0.0, 0, durationSeconds = 45)
                )
            ),
            avgHeartRate = 140,
            maxHeartRate = 160
        )

        val summary = buildWorkoutSummary(
            title = "Upper",
            isCompletedAll = true,
            sessions = listOf(s1, s2),
            totalExercises = 2,
            weightUnit = "kg",
            avgHeartRate = null,
            maxHeartRate = null,
            endedAtMs = 122_000L,
            fallbackStartedAtMs = 1_000L
        )

        assertEquals(3, summary.totalSets)
        assertEquals(14, summary.totalReps)
        assertEquals(45, summary.totalTimedSeconds)
        assertEquals(840.0, summary.totalVolume, 0.01)
        assertEquals(121L, summary.durationSeconds)
        assertEquals(135, summary.avgHeartRate)
        assertEquals(160, summary.maxHeartRate)

        val feed = buildRecentWorkoutsFeed(
            savedWorkouts = emptyList(),
            allSessions = listOf(s1, s2),
            exercisesById = mapOf(
                1L to Exercise(id = 1L, name = "Bench Press"),
                2L to Exercise(id = 2L, name = "Plank")
            )
        )
        assertEquals(1, feed.size)
        assertTrue(feed.first().summary.title.contains("Bench Press"))
        assertEquals(160, feed.first().summary.maxHeartRate)
    }

    @Test
    fun legacyFeedUsesDominantWeightedUnitAndDurationFallback() {
        val stretch = WorkoutSession(
            id = 10L,
            exerciseId = 100L,
            startedAt = 1_000L,
            endedAt = 31_000L,
            elapsedSeconds = 0L,
            status = SessionStatus.COMPLETED,
            currentWeight = 0.0,
            setsCompleted = 1,
            setsHistory = WorkoutSetJson.encode(listOf(WorkoutSet(1, 0.0, 0, durationSeconds = 30)))
        )
        val press1 = WorkoutSession(
            id = 11L,
            exerciseId = 101L,
            startedAt = 60_000L,
            endedAt = 180_000L,
            status = SessionStatus.COMPLETED,
            currentWeight = 50.0,
            setsCompleted = 1,
            setsHistory = WorkoutSetJson.encode(listOf(WorkoutSet(1, 50.0, 10)))
        )
        val exercisesById = mapOf(
            100L to Exercise(id = 100L, name = "Shoulder Stretch", weightUnit = "kg"),
            101L to Exercise(id = 101L, name = "Bench Press", weightUnit = "lb")
        )

        val mixedFeed = buildRecentWorkoutsFeed(
            savedWorkouts = emptyList(),
            allSessions = listOf(stretch, press1),
            exercisesById = exercisesById
        )
        assertEquals(1, mixedFeed.size)
        assertEquals("lb", mixedFeed.first().summary.weightUnit)

        val singleZeroElapsedFeed = buildRecentWorkoutsFeed(
            savedWorkouts = emptyList(),
            allSessions = listOf(stretch),
            exercisesById = exercisesById
        )
        assertEquals(1, singleZeroElapsedFeed.size)
        assertEquals(30L, singleZeroElapsedFeed.first().summary.durationSeconds)
    }
}
