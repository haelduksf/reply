package org.strawberryfoundations.reply.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.WorkoutPlan

@Serializable
enum class QueuedExerciseStatus {
    PENDING,
    ACTIVE,
    DEFERRED,
    DROPPED,
    COMPLETED
}

@Serializable
data class QueuedExercise(
    val queueItemId: String,
    val exerciseId: Long,
    val targetSets: Int? = null,
    val targetReps: Int? = null,
    val restSeconds: Int = 90,
    val setDurationSeconds: Int? = null,
    val setsCompleted: Int = 0,
    val status: QueuedExerciseStatus = QueuedExerciseStatus.PENDING,
    val sessionId: Long? = null
)

@Serializable
data class ActiveWorkoutQueue(
    val planId: Long? = null,
    val planName: String? = null,
    val items: List<QueuedExercise> = emptyList(),
    val activeIndex: Int = 0,
    val restEndsAtMs: Long? = null,
    val restDurationSeconds: Int = 0,
    val pendingAdvanceToIndex: Int? = null,
    val setEndsAtMs: Long? = null,
    val setRemainingSecondsPaused: Int? = null,
    val startedAtMs: Long = System.currentTimeMillis(),
    val hrSum: Long = 0L,
    val hrCount: Int = 0,
    val hrMax: Int = 0
) {
    val activeItem: QueuedExercise?
        get() = items.getOrNull(activeIndex)

    val hasRemainingWork: Boolean
        get() = items.any {
            it.status == QueuedExerciseStatus.ACTIVE ||
                it.status == QueuedExerciseStatus.PENDING ||
                it.status == QueuedExerciseStatus.DEFERRED
        }

    fun nextUpcomingItem(): QueuedExercise? {
        pendingAdvanceToIndex?.let { idx ->
            return items.getOrNull(idx)
        }
        return items.firstOrNullIndexed(afterIndex = activeIndex) {
            it.status == QueuedExerciseStatus.PENDING
        } ?: items.firstOrNull {
            it.status == QueuedExerciseStatus.PENDING || it.status == QueuedExerciseStatus.DEFERRED
        }
    }

    private fun List<QueuedExercise>.firstOrNullIndexed(
        afterIndex: Int,
        predicate: (QueuedExercise) -> Boolean
    ): QueuedExercise? {
        for (i in (afterIndex + 1) until size) {
            if (predicate(this[i])) return this[i]
        }
        return null
    }
}

object WorkoutQueueTransitions {

    fun fromPlan(
        plan: WorkoutPlan,
        exercises: List<Exercise>,
        defaultRestSeconds: Int = 90
    ): ActiveWorkoutQueue {
        val exercisesById = exercises.associateBy { it.id }
        val items = plan.decodedItems().mapIndexedNotNull { index, step ->
            val resolved = exercises.firstOrNull { ex ->
                (step.exerciseSyncId.isNotBlank() && ex.syncId == step.exerciseSyncId) ||
                    (step.exerciseId > 0L && ex.id == step.exerciseId)
            } ?: return@mapIndexedNotNull null
            val duration = step.setDurationSeconds ?: exercisesById[resolved.id]?.setDurationSeconds
            val rest = step.restSeconds.takeIf { it >= 0 } ?: defaultRestSeconds
            QueuedExercise(
                queueItemId = "${plan.id}_${index}_${resolved.id}",
                exerciseId = resolved.id,
                targetSets = step.targetSets.takeIf { it > 0 },
                targetReps = step.targetReps.takeIf { it > 0 },
                restSeconds = rest.coerceAtLeast(0),
                setDurationSeconds = duration?.takeIf { it > 0 },
                status = QueuedExerciseStatus.PENDING
            )
        }.mapIndexed { idx, item ->
            if (idx == 0) item.copy(status = QueuedExerciseStatus.ACTIVE) else item
        }
        return ActiveWorkoutQueue(
            planId = plan.id,
            planName = plan.name,
            items = items,
            activeIndex = 0
        )
    }

    fun fromSingleExercise(
        exerciseId: Long,
        restSeconds: Int,
        sessionId: Long? = null,
        setDurationSeconds: Int? = null
    ): ActiveWorkoutQueue {
        return ActiveWorkoutQueue(
            items = listOf(
                QueuedExercise(
                    queueItemId = "single_$exerciseId",
                    exerciseId = exerciseId,
                    targetSets = null,
                    restSeconds = restSeconds.coerceAtLeast(0),
                    setDurationSeconds = setDurationSeconds?.takeIf { it > 0 },
                    status = QueuedExerciseStatus.ACTIVE,
                    sessionId = sessionId
                )
            ),
            activeIndex = 0
        )
    }

    fun onSetCompleted(
        queue: ActiveWorkoutQueue,
        nowMs: Long
    ): ActiveWorkoutQueue {
        val current = queue.activeItem ?: return queue
        val updatedCount = current.setsCompleted + 1
        val reachedTarget = current.targetSets != null && updatedCount >= current.targetSets

        if (!reachedTarget) {
            val updatedItems = queue.items.toMutableList()
            updatedItems[queue.activeIndex] = current.copy(setsCompleted = updatedCount)
            val restEnds = if (current.restSeconds > 0) nowMs + current.restSeconds * 1000L else null
            return queue.copy(
                items = updatedItems,
                restEndsAtMs = restEnds,
                restDurationSeconds = if (restEnds != null) current.restSeconds else 0,
                pendingAdvanceToIndex = null,
                setEndsAtMs = null,
                setRemainingSecondsPaused = null
            )
        }

        val updatedItems = queue.items.toMutableList()
        updatedItems[queue.activeIndex] = current.copy(
            setsCompleted = updatedCount,
            status = QueuedExerciseStatus.COMPLETED
        )

        val nextIdx = findNextWorkIndex(updatedItems, preferredAfter = queue.activeIndex)
        if (nextIdx == null) {
            return queue.copy(
                items = updatedItems,
                restEndsAtMs = null,
                restDurationSeconds = 0,
                pendingAdvanceToIndex = null,
                setEndsAtMs = null,
                setRemainingSecondsPaused = null
            )
        }

        val restEnds = if (current.restSeconds > 0) nowMs + current.restSeconds * 1000L else null
        return queue.copy(
            items = updatedItems,
            restEndsAtMs = restEnds,
            restDurationSeconds = if (restEnds != null) current.restSeconds else 0,
            pendingAdvanceToIndex = nextIdx,
            setEndsAtMs = null,
            setRemainingSecondsPaused = null
        )
    }

    fun commitPendingAdvance(queue: ActiveWorkoutQueue): ActiveWorkoutQueue {
        val nextIdx = queue.pendingAdvanceToIndex ?: return queue.copy(
            restEndsAtMs = null,
            restDurationSeconds = 0,
            setEndsAtMs = null,
            setRemainingSecondsPaused = null
        )
        val updatedItems = queue.items.toMutableList()
        val target = updatedItems.getOrNull(nextIdx) ?: return queue.copy(
            restEndsAtMs = null,
            restDurationSeconds = 0,
            pendingAdvanceToIndex = null,
            setEndsAtMs = null,
            setRemainingSecondsPaused = null
        )
        updatedItems[nextIdx] = target.copy(status = QueuedExerciseStatus.ACTIVE)
        return queue.copy(
            items = updatedItems,
            activeIndex = nextIdx,
            restEndsAtMs = null,
            restDurationSeconds = 0,
            pendingAdvanceToIndex = null,
            setEndsAtMs = null,
            setRemainingSecondsPaused = null
        )
    }

    fun onRestFinished(
        queue: ActiveWorkoutQueue,
        nowMs: Long,
        resolvedExerciseSetDurationSeconds: Int? = null
    ): ActiveWorkoutQueue {
        val transitioned = if (queue.pendingAdvanceToIndex != null) {
            commitPendingAdvance(queue)
        } else {
            queue.copy(
                restEndsAtMs = null,
                restDurationSeconds = 0,
                setEndsAtMs = null,
                setRemainingSecondsPaused = null
            )
        }
        val timedDuration = (transitioned.activeItem?.setDurationSeconds ?: resolvedExerciseSetDurationSeconds)
            ?.takeIf { it > 0 }
        return if (timedDuration != null) {
            transitioned.copy(
                setEndsAtMs = nowMs + timedDuration * 1000L,
                setRemainingSecondsPaused = null
            )
        } else {
            transitioned
        }
    }

    fun deferCurrent(queue: ActiveWorkoutQueue): ActiveWorkoutQueue? {
        val current = queue.activeItem ?: return null
        val mutable = queue.items.toMutableList()
        val hasOtherWork = mutable.indices.any { idx ->
            idx != queue.activeIndex &&
                (mutable[idx].status == QueuedExerciseStatus.PENDING ||
                    mutable[idx].status == QueuedExerciseStatus.DEFERRED)
        }
        if (!hasOtherWork) return null

        mutable.removeAt(queue.activeIndex)
        mutable.add(current.copy(status = QueuedExerciseStatus.DEFERRED))

        val nextIdx = findNextWorkIndex(mutable, preferredAfter = queue.activeIndex - 1) ?: 0
        mutable[nextIdx] = mutable[nextIdx].copy(status = QueuedExerciseStatus.ACTIVE)

        return queue.copy(
            items = mutable,
            activeIndex = nextIdx,
            restEndsAtMs = null,
            restDurationSeconds = 0,
            pendingAdvanceToIndex = null,
            setEndsAtMs = null,
            setRemainingSecondsPaused = null
        )
    }

    fun dropCurrent(queue: ActiveWorkoutQueue): ActiveWorkoutQueue {
        val current = queue.activeItem ?: return queue
        val mutable = queue.items.toMutableList()
        mutable[queue.activeIndex] = current.copy(status = QueuedExerciseStatus.DROPPED)

        val nextIdx = findNextWorkIndex(mutable, preferredAfter = queue.activeIndex)
        if (nextIdx != null) {
            mutable[nextIdx] = mutable[nextIdx].copy(status = QueuedExerciseStatus.ACTIVE)
        }
        return queue.copy(
            items = mutable,
            activeIndex = nextIdx ?: queue.activeIndex,
            restEndsAtMs = null,
            restDurationSeconds = 0,
            pendingAdvanceToIndex = null,
            setEndsAtMs = null,
            setRemainingSecondsPaused = null
        )
    }

    fun jumpToIndex(queue: ActiveWorkoutQueue, targetIndex: Int): ActiveWorkoutQueue {
        if (targetIndex == queue.activeIndex || targetIndex !in queue.items.indices) return queue
        val target = queue.items[targetIndex]
        if (target.status != QueuedExerciseStatus.PENDING && target.status != QueuedExerciseStatus.DEFERRED) {
            return queue
        }
        if (target.targetSets != null && target.setsCompleted >= target.targetSets) {
            return queue
        }
        val mutable = queue.items.toMutableList()
        val current = mutable.getOrNull(queue.activeIndex)
        if (current != null && current.status == QueuedExerciseStatus.ACTIVE) {
            mutable[queue.activeIndex] = current.copy(status = QueuedExerciseStatus.DEFERRED)
        }
        mutable[targetIndex] = target.copy(status = QueuedExerciseStatus.ACTIVE)
        return queue.copy(
            items = mutable,
            activeIndex = targetIndex,
            restEndsAtMs = null,
            restDurationSeconds = 0,
            pendingAdvanceToIndex = null,
            setEndsAtMs = null,
            setRemainingSecondsPaused = null
        )
    }

    fun attachSessionId(queue: ActiveWorkoutQueue, sessionId: Long): ActiveWorkoutQueue {
        val current = queue.activeItem ?: return queue
        val updatedItems = queue.items.toMutableList()
        updatedItems[queue.activeIndex] = current.copy(sessionId = sessionId)
        return queue.copy(items = updatedItems)
    }

    private fun findNextWorkIndex(
        items: List<QueuedExercise>,
        preferredAfter: Int
    ): Int? {
        for (i in (preferredAfter + 1).coerceAtLeast(0) until items.size) {
            if (items[i].status == QueuedExerciseStatus.PENDING) return i
        }
        val firstPending = items.indexOfFirst { it.status == QueuedExerciseStatus.PENDING }
        if (firstPending != -1) return firstPending
        val firstDeferred = items.indexOfFirst { it.status == QueuedExerciseStatus.DEFERRED }
        return if (firstDeferred != -1) firstDeferred else null
    }
}

object WorkoutQueueKeys {
    val ACTIVE_QUEUE_JSON = stringPreferencesKey("active_workout_queue_json")
}

class WorkoutQueueDataStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    val activeQueueFlow: Flow<ActiveWorkoutQueue?> = context.dataStore.data.map { prefs ->
        val raw = prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON]
        if (raw.isNullOrBlank()) null
        else runCatching { json.decodeFromString<ActiveWorkoutQueue>(raw) }.getOrNull()
    }

    suspend fun getQueueOnce(): ActiveWorkoutQueue? = activeQueueFlow.firstOrNull()

    suspend fun saveQueue(queue: ActiveWorkoutQueue?) {
        context.dataStore.edit { prefs ->
            if (queue == null) {
                prefs.remove(WorkoutQueueKeys.ACTIVE_QUEUE_JSON)
            } else {
                prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON] = json.encodeToString(queue)
            }
        }
    }

    /**
     * Atomically transforms the persisted queue while preserving live heart-rate accumulators
     * that may have been recorded concurrently by [recordHeartRateSample].
     */
    suspend fun updateQueue(transform: (ActiveWorkoutQueue) -> ActiveWorkoutQueue) {
        context.dataStore.edit { prefs ->
            val raw = prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON] ?: return@edit
            val current = runCatching { json.decodeFromString<ActiveWorkoutQueue>(raw) }.getOrNull()
                ?: return@edit
            val transformed = transform(current)
            val merged = transformed.copy(
                hrSum = maxOf(current.hrSum, transformed.hrSum),
                hrCount = maxOf(current.hrCount, transformed.hrCount),
                hrMax = maxOf(current.hrMax, transformed.hrMax)
            )
            prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON] = json.encodeToString(merged)
        }
    }

    suspend fun persistHeartRateStats(hrSum: Long, hrCount: Int, hrMax: Int) {
        context.dataStore.edit { prefs ->
            val raw = prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON] ?: return@edit
            val current = runCatching { json.decodeFromString<ActiveWorkoutQueue>(raw) }.getOrNull()
                ?: return@edit
            val updated = current.copy(
                hrSum = maxOf(current.hrSum, hrSum),
                hrCount = maxOf(current.hrCount, hrCount),
                hrMax = maxOf(current.hrMax, hrMax)
            )
            prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun recordHeartRateSample(bpm: Int) {
        if (bpm <= 0) return
        context.dataStore.edit { prefs ->
            val raw = prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON] ?: return@edit
            val current = runCatching { json.decodeFromString<ActiveWorkoutQueue>(raw) }.getOrNull()
                ?: return@edit
            val updated = current.copy(
                hrSum = current.hrSum + bpm,
                hrCount = current.hrCount + 1,
                hrMax = maxOf(current.hrMax, bpm)
            )
            prefs[WorkoutQueueKeys.ACTIVE_QUEUE_JSON] = json.encodeToString(updated)
        }
    }
}
