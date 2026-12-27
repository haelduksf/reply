package org.strawberryfoundations.wear.reply.ui.views

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.VibrationEffect
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.AmbientTickEffect
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.foundation.ScrollInfoProvider
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ButtonGroup
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.HorizontalPageIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.LocalContentColor
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProvideTextStyle
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.onehandedgesture.LocalOneHandedGestureEnabled
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureAction
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureClickIndicator
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureClickIndicatorState
import androidx.wear.compose.material3.onehandedgesture.oneHandedGesture
import androidx.wear.compose.material3.onehandedgesture.rememberOneHandedGestureConfiguration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.strawberryfoundations.material.symbols.MaterialSymbols
import org.strawberryfoundations.material.symbols.default.Check
import org.strawberryfoundations.reply.core.AppSettings
import org.strawberryfoundations.reply.core.QueuedExercise
import org.strawberryfoundations.reply.core.QueuedExerciseStatus
import org.strawberryfoundations.reply.core.WorkoutQueueDataStore
import org.strawberryfoundations.reply.core.WorkoutQueueTransitions
import org.strawberryfoundations.reply.core.stats.ProgressionAdvisor
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.SessionStatus
import org.strawberryfoundations.reply.room.entities.SetType
import org.strawberryfoundations.reply.room.entities.WorkoutSession
import org.strawberryfoundations.reply.room.entities.WorkoutSet
import org.strawberryfoundations.reply.room.entities.WorkoutSetJson
import org.strawberryfoundations.reply.room.entities.formatWeight
import org.strawberryfoundations.reply.room.entities.formatWeightValue
import org.strawberryfoundations.reply.room.viewmodels.ExerciseViewModel
import org.strawberryfoundations.reply.room.viewmodels.WorkoutSessionViewModel
import org.strawberryfoundations.reply.sync.AutoSyncManager
import org.strawberryfoundations.wear.reply.R
import org.strawberryfoundations.wear.reply.services.HealthServicesExerciseController
import org.strawberryfoundations.wear.reply.services.RestTimerAlarmHelper
import org.strawberryfoundations.wear.reply.services.WearHeartRateMonitor
import org.strawberryfoundations.wear.reply.services.WorkoutService
import org.strawberryfoundations.wear.reply.ui.composable.RepsInputDialog
import org.strawberryfoundations.wear.reply.ui.composable.StopActiveExercise
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Compact 3-page active workout screen restored from reply-wearos:
 * - Page 0 (swipe right): weight adjustment chip grid + compact EdgeButton
 * - Page 1 (default): non-scrolling active/rest view with live HR side badge
 * - Page 2 (swipe left): routine queue overview with defer/skip/jump
 */
@Composable
fun ActiveExerciseScreen(
    exerciseId: Long,
    sessionViewModel: WorkoutSessionViewModel = viewModel(),
    exerciseViewModel: ExerciseViewModel = viewModel(),
    settings: AppSettings,
    @Suppress("UNUSED_PARAMETER") routineProgress: Pair<Int, Int>? = null,
    nextRoutineExerciseName: String? = null,
    restDurationOverrideSeconds: Int? = null,
    setDurationOverrideSeconds: Int? = null,
    targetSets: Int? = null,
    targetReps: Int? = null,
    onDeferExercise: ((WorkoutSession?) -> Unit)? = null,
    onDropExercise: ((WorkoutSession?) -> Unit)? = null,
    onJumpToQueueIndex: ((Int, WorkoutSession?) -> Unit)? = null,
    onAdvanceRoutine: (() -> Unit)? = null,
    onHeartRateSample: ((bpm: Int) -> Unit)? = null,
    onSessionFinished: ((session: WorkoutSession, advanceToNext: Boolean) -> Unit)? = null,
    autoCreateSession: Boolean = true,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val queueStore = remember(context) { WorkoutQueueDataStore(context) }

    val exercises by exerciseViewModel.trainings.collectAsState()
    val persistedQueue by queueStore.activeQueueFlow.collectAsState(initial = null)
    val activeQueueItem = persistedQueue?.activeItem?.takeIf { it.exerciseId == exerciseId }
    val queueSessionId = activeQueueItem?.sessionId
    val queueSession by remember(queueSessionId) {
        if (queueSessionId != null) {
            sessionViewModel.getSessionById(queueSessionId)
        } else {
            flowOf(null)
        }
    }.collectAsState(initial = null)
    val fallbackActiveSession by sessionViewModel.activeSession.collectAsState()
    // Strictly bind to the active queue item's sessionId when available; only fall back when
    // the latest active session actually belongs to this exercise.
    val activeSession = when {
        queueSessionId != null -> queueSession
        fallbackActiveSession?.exerciseId == exerciseId -> fallbackActiveSession
        else -> null
    }
    val exercise = exercises.firstOrNull { it.id == exerciseId }

    val page2ListState = rememberScalingLazyListState()
    val page2FocusRequester = remember { FocusRequester() }

    var currentWeight by remember(exerciseId) { mutableDoubleStateOf(exercise?.weight ?: 0.0) }
    var restEndsAtMs by remember(activeSession?.id) { mutableLongStateOf(0L) }
    var restRemainingSeconds by remember(activeSession?.id) { mutableIntStateOf(0) }
    var pendingAdvanceAfterRest by remember(activeSession?.id) { mutableStateOf(false) }

    var setEndsAtMs by remember(activeSession?.id) { mutableLongStateOf(0L) }
    var setRemainingSeconds by remember(activeSession?.id) { mutableIntStateOf(0) }
    var setPausedRemainingSeconds by remember(activeSession?.id) { mutableStateOf<Int?>(null) }

    var showRepsDialog by remember { mutableStateOf(false) }
    var showStopDialog by remember { mutableStateOf(false) }
    var showDropDialog by remember { mutableStateOf(false) }
    var isFinishingSession by remember(activeSession?.id) { mutableStateOf(false) }

    // Keep screen awake when enabled in settings
    DisposableEffect(view, settings.keepScreenOnDuringWorkout) {
        val previous = view.keepScreenOn
        if (settings.keepScreenOnDuringWorkout) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previous
        }
    }
    val exerciseSessions by remember(exerciseId) {
        sessionViewModel.getSessionsByExercise(exerciseId)
    }.collectAsState(initial = emptyList())
    val previousCompletedSessions = remember(exerciseSessions, activeSession?.id) {
        exerciseSessions.filter {
            it.status == SessionStatus.COMPLETED && it.deletedAt == null && it.id != activeSession?.id
        }
    }

    // Request health permissions (ACTIVITY_RECOGNITION + API-appropriate HR permission)
    val hrPermission = remember { HealthServicesExerciseController.heartRatePermission() }
    var hasHrPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, hrPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    val healthPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[hrPermission] == true) {
            hasHrPermission = true
        }
        if (results.values.any { it }) {
            WorkoutService.notifyHealthPermissionsGranted(context)
        }
    }
    LaunchedEffect(activeSession?.id) {
        if (activeSession != null) {
            val missing = listOf(Manifest.permission.ACTIVITY_RECOGNITION, hrPermission).filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                healthPermissionsLauncher.launch(missing.toTypedArray())
            } else {
                hasHrPermission = true
                WorkoutService.notifyHealthPermissionsGranted(context)
            }
        }
    }

    // Prefer live HR from ExerciseClient in WorkoutService; fall back to MeasureClient monitor
    val heartRateMonitor = remember(context) { WearHeartRateMonitor(context) }
    val serviceBpm by WorkoutService.liveHeartRateBpm.collectAsState()
    val monitorBpm by heartRateMonitor.currentBpm.collectAsState()
    val currentBpm = serviceBpm ?: monitorBpm

    LaunchedEffect(currentBpm) {
        val bpm = currentBpm ?: return@LaunchedEffect
        onHeartRateSample?.invoke(bpm)
    }

    LaunchedEffect(activeSession?.id) {
        if (activeSession != null) {
            try {
                heartRateMonitor.start()
                kotlinx.coroutines.awaitCancellation()
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    heartRateMonitor.stop()
                }
            }
        }
    }

    // Create a session if launched standalone without a host owning session creation
    var sessionInitialized by remember(exerciseId) { mutableStateOf(false) }
    LaunchedEffect(exercise, activeSession?.id, autoCreateSession) {
        if (autoCreateSession && exercise != null && activeSession == null && !sessionInitialized) {
            sessionInitialized = true
            val initialWeight = exercise.weight ?: 0.0
            currentWeight = initialWeight
            val newSession = WorkoutSession(
                exerciseId = exercise.id,
                currentWeight = initialWeight,
                totalSets = targetSets,
                status = SessionStatus.ACTIVE
            )
            sessionViewModel.startSessionReplacingActive(newSession) { newId ->
                WorkoutService.startService(context, newSession.copy(id = newId))
            }
        } else if (activeSession != null) {
            sessionInitialized = true
            currentWeight = activeSession.currentWeight
        } else if (exercise != null && !sessionInitialized) {
            currentWeight = exercise.weight ?: 0.0
        }
    }

    val effectiveRestSeconds = (restDurationOverrideSeconds ?: settings.defaultRestSeconds).coerceAtLeast(5)
    val effectiveSetDurationSeconds = (setDurationOverrideSeconds ?: exercise?.setDurationSeconds)?.takeIf { it > 0 }
    val isTimedExercise = effectiveSetDurationSeconds != null
    val isSetTimerRunning = setEndsAtMs > 0L
    val isSetTimerPaused = setEndsAtMs <= 0L && setPausedRemainingSeconds != null
    val displayedSetRemaining = when {
        isSetTimerRunning -> setRemainingSeconds
        setPausedRemainingSeconds != null -> setPausedRemainingSeconds ?: 0
        else -> effectiveSetDurationSeconds ?: 0
    }

    val currentSets = remember(activeSession?.setsHistory) {
        WorkoutSetJson.decode(activeSession?.setsHistory)
    }
    val completedSetsCount = activeSession?.setsCompleted ?: 0
    val effectiveTargetSets = targetSets?.takeIf { it > 0 }
    val effectiveTargetReps = (targetReps ?: 10).coerceAtLeast(1)
    val weightSuggestion = remember(exercise, previousCompletedSessions, settings.weightSteps, effectiveTargetReps) {
        exercise?.let {
            ProgressionAdvisor.suggestNextWeight(
                exercise = it,
                sessions = previousCompletedSessions,
                weightSteps = settings.weightSteps,
                targetReps = effectiveTargetReps
            )
        }
    }

    val latestSession by rememberUpdatedState(activeSession)
    val latestWeight by rememberUpdatedState(currentWeight)
    val latestPendingAdvance by rememberUpdatedState(pendingAdvanceAfterRest)
    val latestSetDuration by rememberUpdatedState(effectiveSetDurationSeconds)

    val nextQueueItem = persistedQueue?.takeIf { it.items.size > 1 }?.nextUpcomingItem()
    val nextExercise = nextQueueItem?.let { item ->
        exercises.firstOrNull { it.id == item.exerciseId }
    }
    val noOtherExercisesMsg = stringResource(R.string.no_other_exercises_to_defer)

    fun persistWeight(newWeight: Double) {
        val safeWeight = newWeight.coerceAtLeast(0.0)
        currentWeight = safeWeight
        activeSession?.let { session ->
            val updated = session.copy(
                currentWeight = safeWeight,
                updatedAt = System.currentTimeMillis()
            )
            sessionViewModel.update(updated)
            WorkoutService.updateSession(context, updated)
        }
    }

    fun closeCurrentSessionForSwitch(): WorkoutSession? {
        val session = activeSession ?: return null
        val now = System.currentTimeMillis()
        val elapsed = when (session.status) {
            SessionStatus.PAUSED -> session.elapsedSeconds
            else -> ((now - session.startedAt) / 1000).coerceAtLeast(0)
        }
        val finalStatus = if (session.setsCompleted <= 0) SessionStatus.CANCELLED else SessionStatus.COMPLETED
        val avgHr = WorkoutService.averageHeartRate() ?: heartRateMonitor.averageBpm()
        val maxHr = listOfNotNull(WorkoutService.maxHeartRate(), heartRateMonitor.maxBpm()).maxOrNull()
        val closed = session.copy(
            status = finalStatus,
            currentWeight = currentWeight,
            endedAt = now,
            elapsedSeconds = elapsed,
            restTimerSeconds = 0,
            isResting = false,
            avgHeartRate = avgHr,
            maxHeartRate = maxHr,
            updatedAt = now
        )
        sessionViewModel.update(closed)
        RestTimerAlarmHelper.cancelRestEndAlarm(context)
        return closed
    }

    fun finishCurrentSession(advanceToNext: Boolean) {
        if (isFinishingSession) return
        isFinishingSession = true
        val snapshotSession = latestSession
        val sessionId = snapshotSession?.id
        val snapshotWeight = latestWeight
        val now = System.currentTimeMillis()
        restEndsAtMs = 0L
        restRemainingSeconds = 0
        pendingAdvanceAfterRest = false
        setEndsAtMs = 0L
        setPausedRemainingSeconds = null
        RestTimerAlarmHelper.cancelRestEndAlarm(context)

        if (sessionId != null) {
            scope.launch {
                // Always read the committed row from Room so a timer timeout cannot persist stale state.
                val session = sessionViewModel.getSessionByIdOnce(sessionId) ?: snapshotSession
                val elapsed = when (session.status) {
                    SessionStatus.PAUSED -> session.elapsedSeconds
                    else -> ((now - session.startedAt) / 1000).coerceAtLeast(0)
                }
                val finalStatus = if (session.setsCompleted <= 0) SessionStatus.CANCELLED else SessionStatus.COMPLETED
                val avgHr = WorkoutService.averageHeartRate() ?: heartRateMonitor.averageBpm()
                val maxHr = listOfNotNull(WorkoutService.maxHeartRate(), heartRateMonitor.maxBpm()).maxOrNull()
                val finalSession = session.copy(
                    status = finalStatus,
                    currentWeight = snapshotWeight,
                    endedAt = now,
                    elapsedSeconds = elapsed,
                    restTimerSeconds = 0,
                    isResting = false,
                    avgHeartRate = avgHr,
                    maxHeartRate = maxHr,
                    updatedAt = now
                )
                sessionViewModel.update(finalSession)
                if (onSessionFinished != null) {
                    if (!advanceToNext) {
                        WorkoutService.stopService(context)
                    }
                    onSessionFinished(finalSession, advanceToNext)
                } else if (advanceToNext && onAdvanceRoutine != null) {
                    onAdvanceRoutine()
                } else {
                    WorkoutService.stopService(context)
                    onComplete()
                }
            }
            return
        }

        if (advanceToNext && onAdvanceRoutine != null) {
            onAdvanceRoutine()
        } else {
            WorkoutService.stopService(context)
            onComplete()
        }
    }

    fun finishRest(triggerVibration: Boolean) {
        if (triggerVibration) {
            vibrateCountdownComplete(context)
        }
        val shouldAdvance = latestPendingAdvance
        val sessionId = latestSession?.id
        val durationSeconds = latestSetDuration
        restEndsAtMs = 0L
        restRemainingSeconds = 0
        pendingAdvanceAfterRest = false
        RestTimerAlarmHelper.cancelRestEndAlarm(context)

        if (shouldAdvance) {
            finishCurrentSession(advanceToNext = true)
            return
        }

        if (durationSeconds != null) {
            setRemainingSeconds = durationSeconds
            setPausedRemainingSeconds = null
            setEndsAtMs = System.currentTimeMillis() + durationSeconds * 1000L
        }

        if (sessionId != null) {
            scope.launch {
                // Re-read the latest row from Room instead of using the Compose closure's snapshot
                // so completing a set right before rest starts is never overwritten with setsCompleted = 0.
                val session = sessionViewModel.getSessionByIdOnce(sessionId) ?: latestSession ?: return@launch
                val updated = session.copy(
                    isResting = false,
                    restTimerSeconds = 0,
                    updatedAt = System.currentTimeMillis()
                )
                sessionViewModel.update(updated)
                WorkoutService.updateSession(context, updated)
            }
        }
    }

    fun completeSet(reps: Int, setType: SetType = SetType.WORKING, durationSeconds: Int? = null) {
        val session = activeSession ?: return
        val now = System.currentTimeMillis()
        setEndsAtMs = 0L
        setPausedRemainingSeconds = null

        val newSet = WorkoutSet(
            setNumber = currentSets.size + 1,
            weight = currentWeight,
            reps = reps,
            durationSeconds = durationSeconds,
            setType = setType,
            timestamp = now
        )
        val updatedSets = currentSets + newSet
        val newSetsCompleted = updatedSets.size
        val reachedTarget = effectiveTargetSets != null && newSetsCompleted >= effectiveTargetSets
        val hasNextInRoutine = nextRoutineExerciseName != null && (onAdvanceRoutine != null || onSessionFinished != null)

        if (settings.autoUpdateExerciseWeight &&
            exercise != null &&
            (currentWeight > 0.0 || exercise.weight != null) &&
            exercise.weight != currentWeight
        ) {
            exerciseViewModel.update(exercise.copy(weight = currentWeight, updatedAt = now))
            AutoSyncManager.scheduleSync(context)
        }

        if (reachedTarget && !hasNextInRoutine) {
            val elapsed = when (session.status) {
                SessionStatus.PAUSED -> session.elapsedSeconds
                else -> ((now - session.startedAt) / 1000).coerceAtLeast(0)
            }
            val avgHr = WorkoutService.averageHeartRate() ?: heartRateMonitor.averageBpm()
            val maxHr = listOfNotNull(WorkoutService.maxHeartRate(), heartRateMonitor.maxBpm()).maxOrNull()
            val finishedSession = session.copy(
                setsCompleted = newSetsCompleted,
                setsHistory = WorkoutSetJson.encode(updatedSets),
                currentWeight = currentWeight,
                status = SessionStatus.COMPLETED,
                endedAt = now,
                elapsedSeconds = elapsed,
                restTimerSeconds = 0,
                isResting = false,
                avgHeartRate = avgHr,
                maxHeartRate = maxHr,
                updatedAt = now
            )
            sessionViewModel.update(finishedSession)
            RestTimerAlarmHelper.cancelRestEndAlarm(context)
            WorkoutService.stopService(context)
            if (onSessionFinished != null) {
                onSessionFinished(finishedSession, false)
            } else {
                onComplete()
            }
            return
        }

        val shouldAdvanceAfterRest = reachedTarget
        val shouldRest = settings.autoStartRestTimer || shouldAdvanceAfterRest
        val restSecs = if (shouldRest) effectiveRestSeconds else 0

        if (shouldRest && restSecs > 0) {
            pendingAdvanceAfterRest = shouldAdvanceAfterRest
            restEndsAtMs = now + (restSecs * 1000L)
            restRemainingSeconds = restSecs
            RestTimerAlarmHelper.scheduleRestEndAlarm(context, restSecs)
        } else {
            pendingAdvanceAfterRest = false
            restEndsAtMs = 0L
            restRemainingSeconds = 0
            RestTimerAlarmHelper.cancelRestEndAlarm(context)
        }

        val updatedSession = session.copy(
            setsCompleted = newSetsCompleted,
            setsHistory = WorkoutSetJson.encode(updatedSets),
            currentWeight = currentWeight,
            isResting = shouldRest && restSecs > 0,
            restTimerSeconds = restSecs,
            updatedAt = now
        )
        sessionViewModel.update(updatedSession)
        WorkoutService.updateSession(context, updatedSession)

        // Update persisted queue set progress atomically so HR stats are never overwritten
        scope.launch {
            queueStore.updateQueue { q ->
                if (q.activeIndex in q.items.indices && q.items[q.activeIndex].exerciseId == exerciseId) {
                    val mutable = q.items.toMutableList()
                    mutable[q.activeIndex] = mutable[q.activeIndex].copy(setsCompleted = newSetsCompleted)
                    q.copy(items = mutable)
                } else {
                    q
                }
            }
        }

        if (shouldAdvanceAfterRest && restSecs <= 0) {
            finishCurrentSession(advanceToNext = true)
        }
    }

    val latestFinishRest by rememberUpdatedState<(Boolean) -> Unit> { triggerVibration ->
        finishRest(triggerVibration)
    }
    val latestCompleteSet by rememberUpdatedState<(Int, SetType, Int?) -> Unit> { reps, setType, duration ->
        completeSet(reps = reps, setType = setType, durationSeconds = duration)
    }

    // Wall-clock rest countdown with 4..1s + 0s haptic ticks
    LaunchedEffect(restEndsAtMs) {
        if (restEndsAtMs <= 0L) {
            restRemainingSeconds = 0
            return@LaunchedEffect
        }
        var lastBuzzedSecond = Int.MAX_VALUE
        while (restEndsAtMs > 0L) {
            val remaining = ((restEndsAtMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
            restRemainingSeconds = remaining
            if (remaining <= 0) {
                latestFinishRest(true)
                break
            }
            if (remaining in 1..4 && remaining < lastBuzzedSecond) {
                lastBuzzedSecond = remaining
                vibrateCountdownTick(context)
            }
            delay(if (remaining <= 6) 150L else 500L)
        }
    }

    // Wall-clock timed-set countdown with auto-completion and 4..1s + 0s haptic ticks
    LaunchedEffect(setEndsAtMs, effectiveSetDurationSeconds) {
        if (setEndsAtMs <= 0L || effectiveSetDurationSeconds == null) return@LaunchedEffect
        var lastBuzzedSecond = Int.MAX_VALUE
        while (setEndsAtMs > 0L) {
            val remaining = ((setEndsAtMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
            setRemainingSeconds = remaining
            if (remaining <= 0) {
                vibrateCountdownComplete(context)
                latestCompleteSet(0, SetType.WORKING, latestSetDuration)
                break
            }
            if (remaining in 1..4 && remaining < lastBuzzedSecond) {
                lastBuzzedSecond = remaining
                vibrateCountdownTick(context)
            }
            delay(if (remaining <= 6) 150L else 500L)
        }
    }

    val isResting = restEndsAtMs > 0L && restRemainingSeconds > 0
    val pagerState = rememberPagerState(initialPage = 1) { 3 }
    val anyDialogOpen = showStopDialog || showDropDialog || showRepsDialog

    fun triggerCompleteSetAction(withHaptic: Boolean = true) {
        if (anyDialogOpen) return
        if (withHaptic && settings.useHapticFeedback) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        when {
            isResting -> latestFinishRest(false)
            latestSetDuration != null -> {
                val duration = latestSetDuration!!
                val loggedDuration = if (isSetTimerRunning || isSetTimerPaused) {
                    (duration - displayedSetRemaining).coerceAtLeast(1)
                } else {
                    duration
                }
                latestCompleteSet(0, SetType.WORKING, loggedDuration)
            }
            else -> showRepsDialog = true
        }
    }

    val latestPrimaryAction by rememberUpdatedState<(Boolean) -> Unit> { withHaptic ->
        triggerCompleteSetAction(withHaptic = withHaptic)
    }

    val ambientModeManager = LocalAmbientModeManager.current
    val ambientMode = ambientModeManager?.currentAmbientMode
    var ambientTick by remember { mutableIntStateOf(0) }
    ambientModeManager?.AmbientTickEffect { ambientTick++ }

    if (exercise == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.no_active_session))
        }
        return
    }

    if (ambientMode is AmbientMode.Ambient) {
        AmbientWorkoutView(
            exercise = exercise,
            currentWeight = currentWeight,
            setsCompleted = completedSetsCount,
            targetSets = effectiveTargetSets,
            isPaused = activeSession?.status == SessionStatus.PAUSED,
            restEndsAtMs = restEndsAtMs.takeIf { it > 0L },
            setEndsAtMs = setEndsAtMs.takeIf { it > 0L },
            nextUpcomingExercise = nextExercise,
            ambientTick = ambientTick,
            gesturesEnabled = !anyDialogOpen,
            onPrimaryGesture = { latestPrimaryAction(false) }
        )
        return
    }

    val scrollInfoProvider = if (pagerState.currentPage == 2) {
        ScrollInfoProvider(page2ListState)
    } else {
        null
    }

    ScreenScaffold(scrollInfoProvider = scrollInfoProvider) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                key = { it },
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> {
                        val steps = remember(settings.weightSteps) { settings.weightSteps.sorted() }
                        val suggestedWeight = weightSuggestion?.suggestedWeight
                            ?.takeIf { currentWeight + 0.01 < it }
                        WeightAdjustPageContent(
                            currentWeight = currentWeight,
                            weightUnit = exercise.weightUnit,
                            steps = steps,
                            isTimedSet = isTimedExercise,
                            isResting = isResting,
                            gesturesEnabled = pagerState.currentPage == 0 && !anyDialogOpen,
                            suggestedWeight = suggestedWeight,
                            onApplySuggestedWeight = { suggested ->
                                persistWeight(suggested)
                                if (settings.useHapticFeedback) {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                }
                            },
                            onAdjustWeight = { delta ->
                                persistWeight(currentWeight + delta)
                                if (settings.useHapticFeedback) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onPrimaryAction = { withHaptic ->
                                latestPrimaryAction(withHaptic)
                                if (isResting || isTimedExercise) {
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                }
                            }
                        )
                    }

                    1 -> {
                        val activePageGesturesEnabled = pagerState.currentPage == 1 && !anyDialogOpen
                        CompositionLocalProvider(LocalOneHandedGestureEnabled provides activePageGesturesEnabled) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = 24.dp,
                                    bottom = 18.dp,
                                    start = 10.dp,
                                    end = 6.dp
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 24.dp, end = 34.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceEvenly
                            ) {
                                if (isResting) {
                                    val nextExerciseToShow = if (pendingAdvanceAfterRest) nextExercise else exercise
                                    val nextSetNum = if (pendingAdvanceAfterRest) {
                                        (nextQueueItem?.setsCompleted ?: 0) + 1
                                    } else {
                                        completedSetsCount + 1
                                    }
                                    val nextTargetSets = if (pendingAdvanceAfterRest) nextQueueItem?.targetSets else effectiveTargetSets

                                    Text(
                                        text = stringResource(R.string.rest_timer),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center
                                    )

                                    Text(
                                        text = formatTime(restRemainingSeconds.toLong()),
                                        style = MaterialTheme.typography.displayLarge,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (nextExerciseToShow != null) {
                                            val setLabel = nextTargetSets?.let {
                                                "${stringResource(R.string.set)} $nextSetNum/$it"
                                            } ?: "${stringResource(R.string.set)} $nextSetNum"
                                            val displayWeight = if (pendingAdvanceAfterRest) {
                                                nextExerciseToShow.weight ?: 0.0
                                            } else {
                                                currentWeight
                                            }
                                            Text(
                                                text = nextExerciseToShow.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .basicMarquee(iterations = Int.MAX_VALUE)
                                            )
                                            Text(
                                                text = "$setLabel • ${formatWeight(displayWeight, nextExerciseToShow.weightUnit)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Text(
                                                text = stringResource(R.string.workout_end),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TightPillButton(
                                            onClick = {
                                                val updated = (restEndsAtMs - 15_000L)
                                                    .coerceAtLeast(System.currentTimeMillis() + 1_000L)
                                                restEndsAtMs = updated
                                                val rem = ((updated - System.currentTimeMillis() + 999L) / 1000L)
                                                    .toInt().coerceAtLeast(1)
                                                restRemainingSeconds = rem
                                                RestTimerAlarmHelper.scheduleRestEndAlarm(context, rem)
                                            }
                                        ) {
                                            Text("-15s", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        TightPillButton(
                                            onClick = {
                                                val updated = restEndsAtMs + 15_000L
                                                restEndsAtMs = updated
                                                val rem = ((updated - System.currentTimeMillis() + 999L) / 1000L)
                                                    .toInt().coerceAtLeast(1)
                                                restRemainingSeconds = rem
                                                RestTimerAlarmHelper.scheduleRestEndAlarm(context, rem)
                                            }
                                        ) {
                                            Text("+15s", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        val skipInteractionSource = remember { MutableInteractionSource() }
                                        val skipGestureConfig = rememberOneHandedGestureConfiguration(
                                            action = OneHandedGestureAction.Primary,
                                            gestureId = "rest_skip"
                                        )
                                        val skipIndicatorState = remember { OneHandedGestureClickIndicatorState() }
                                        var showSkipHint by remember { mutableStateOf(true) }
                                        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                                            showSkipHint = true
                                        }
                                        val skipLabel = stringResource(R.string.rest_skip)
                                        TightPillButton(
                                            onClick = {
                                                if (settings.useHapticFeedback) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                                }
                                                latestFinishRest(false)
                                            },
                                            interactionSource = skipInteractionSource,
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.oneHandedGesture(
                                                gestureConfiguration = skipGestureConfig,
                                                onGestureLabel = skipLabel,
                                                interactionSource = skipInteractionSource,
                                                onGestureAvailable = {
                                                    if (showSkipHint) {
                                                        scope.launch { skipIndicatorState.showIndicator() }
                                                        showSkipHint = false
                                                    }
                                                },
                                                onGesture = { latestPrimaryAction(false) }
                                            )
                                        ) {
                                            OneHandedGestureClickIndicator(skipGestureConfig, skipIndicatorState) {
                                                Text(
                                                    skipLabel,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    val currentSetNum = effectiveTargetSets?.let { target ->
                                        (completedSetsCount + 1).coerceAtMost(target)
                                    } ?: (completedSetsCount + 1)
                                    val setText = effectiveTargetSets?.let { target ->
                                        "${stringResource(R.string.set)} $currentSetNum / $target"
                                    } ?: "${stringResource(R.string.set)} $currentSetNum"
                                    val weightText = formatWeight(currentWeight, exercise.weightUnit)

                                    Text(
                                        text = exercise.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .basicMarquee(iterations = Int.MAX_VALUE)
                                    )

                                    if (effectiveSetDurationSeconds != null) {
                                        Text(
                                            text = "$setText • $weightText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatTime(displayedSetRemaining.toLong()),
                                            style = MaterialTheme.typography.displayLarge,
                                            fontSize = 34.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            when {
                                                isSetTimerRunning -> {
                                                    TightPillButton(
                                                        onClick = {
                                                            val rem = ((setEndsAtMs - System.currentTimeMillis() + 999L) / 1000L)
                                                                .toInt().coerceAtLeast(1)
                                                            setEndsAtMs = 0L
                                                            setPausedRemainingSeconds = rem
                                                        }
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Pause,
                                                            contentDescription = stringResource(R.string.pause),
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                isSetTimerPaused -> {
                                                    TightPillButton(
                                                        onClick = {
                                                            val paused = setPausedRemainingSeconds ?: effectiveSetDurationSeconds
                                                            setPausedRemainingSeconds = null
                                                            setRemainingSeconds = paused
                                                            setEndsAtMs = System.currentTimeMillis() + paused * 1000L
                                                        }
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PlayArrow,
                                                            contentDescription = stringResource(R.string.s_continue),
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                    TightPillButton(
                                                        onClick = {
                                                            setEndsAtMs = 0L
                                                            setPausedRemainingSeconds = null
                                                            setRemainingSeconds = effectiveSetDurationSeconds
                                                        }
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Refresh,
                                                            contentDescription = stringResource(R.string.reset),
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    TightPillButton(
                                                        onClick = {
                                                            if (settings.useHapticFeedback) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                                            }
                                                            setRemainingSeconds = effectiveSetDurationSeconds
                                                            setPausedRemainingSeconds = null
                                                            setEndsAtMs = System.currentTimeMillis() + effectiveSetDurationSeconds * 1000L
                                                        },
                                                        containerColor = MaterialTheme.colorScheme.primary,
                                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                                    ) {
                                                        Text(
                                                            stringResource(R.string.start_timer),
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = setText,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = weightText,
                                                style = MaterialTheme.typography.displayMedium,
                                                fontSize = 25.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val isPaused = activeSession?.status == SessionStatus.PAUSED
                                        TightPillButton(
                                            onClick = {
                                                val session = activeSession ?: return@TightPillButton
                                                if (settings.useHapticFeedback) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                val now = System.currentTimeMillis()
                                                val currentElapsed = when (session.status) {
                                                    SessionStatus.ACTIVE -> ((now - session.startedAt) / 1000).coerceAtLeast(0)
                                                    SessionStatus.PAUSED -> session.elapsedSeconds
                                                    else -> session.elapsedSeconds
                                                }
                                                val newStatus = if (isPaused) SessionStatus.ACTIVE else SessionStatus.PAUSED
                                                val updatedSession = if (isPaused) {
                                                    session.copy(
                                                        status = newStatus,
                                                        startedAt = now - (currentElapsed * 1000L),
                                                        updatedAt = now
                                                    )
                                                } else {
                                                    session.copy(
                                                        status = newStatus,
                                                        elapsedSeconds = currentElapsed,
                                                        updatedAt = now
                                                    )
                                                }
                                                sessionViewModel.update(updatedSession)
                                                WorkoutService.updateSession(context, updatedSession)
                                                if (!isPaused && setEndsAtMs > 0L) {
                                                    val rem = ((setEndsAtMs - now + 999L) / 1000L).toInt().coerceAtLeast(1)
                                                    setEndsAtMs = 0L
                                                    setPausedRemainingSeconds = rem
                                                } else if (isPaused && setPausedRemainingSeconds != null) {
                                                    setEndsAtMs = now + setPausedRemainingSeconds!! * 1000L
                                                    setPausedRemainingSeconds = null
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                                contentDescription = stringResource(if (isPaused) R.string.s_continue else R.string.pause),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }

                                        val doneInteractionSource = remember { MutableInteractionSource() }
                                        val doneGestureConfig = rememberOneHandedGestureConfiguration(
                                            action = OneHandedGestureAction.Primary,
                                            gestureId = if (isTimedExercise) "timed_set_done" else "rep_set_done"
                                        )
                                        val doneIndicatorState = remember { OneHandedGestureClickIndicatorState() }
                                        var showDoneHint by remember { mutableStateOf(true) }
                                        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                                            showDoneHint = true
                                        }
                                        val doneLabel = stringResource(R.string.complete_set)
                                        TightPillButton(
                                            onClick = { latestPrimaryAction(true) },
                                            interactionSource = doneInteractionSource,
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.oneHandedGesture(
                                                gestureConfiguration = doneGestureConfig,
                                                onGestureLabel = doneLabel,
                                                interactionSource = doneInteractionSource,
                                                onGestureAvailable = {
                                                    if (showDoneHint) {
                                                        scope.launch { doneIndicatorState.showIndicator() }
                                                        showDoneHint = false
                                                    }
                                                },
                                                onGesture = { latestPrimaryAction(false) }
                                            )
                                        ) {
                                            OneHandedGestureClickIndicator(doneGestureConfig, doneIndicatorState) {
                                                Icon(
                                                    imageVector = MaterialSymbols.Default.Check,
                                                    contentDescription = doneLabel,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }

                                        TightPillButton(
                                            onClick = {
                                                if (settings.useHapticFeedback) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.Reject)
                                                }
                                                showStopDialog = true
                                            },
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Stop,
                                                contentDescription = stringResource(R.string.stop),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            HeartRateSideBadge(
                                bpm = currentBpm,
                                hasPermission = hasHrPermission,
                                onRequestPermission = {
                                    healthPermissionsLauncher.launch(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION, hrPermission))
                                },
                                modifier = Modifier.align(Alignment.CenterEnd)
                            )
                        }
                        }
                    }

                    2 -> {
                        val queueItems = persistedQueue?.items.orEmpty()
                        val activeQueueIdx = persistedQueue?.activeIndex
                        LaunchedEffect(pagerState.currentPage, activeQueueIdx, queueItems.size) {
                            if (pagerState.currentPage == 2 && activeQueueIdx != null && activeQueueIdx in queueItems.indices) {
                                page2ListState.scrollToItem(index = activeQueueIdx)
                            }
                        }

                        QueuePageContent(
                            queueItems = queueItems,
                            activeIndex = activeQueueIdx,
                            exercises = exercises,
                            listState = page2ListState,
                            focusRequester = page2FocusRequester,
                            onDefer = {
                                if (onDeferExercise != null) {
                                    if (settings.useHapticFeedback) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onDeferExercise(closeCurrentSessionForSwitch())
                                } else {
                                    Toast.makeText(context, noOtherExercisesMsg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDrop = { showDropDialog = true },
                            onJumpToIndex = { index ->
                                if (onJumpToQueueIndex != null) {
                                    onJumpToQueueIndex(index, closeCurrentSessionForSwitch())
                                } else {
                                    scope.launch {
                                        queueStore.updateQueue { current ->
                                            WorkoutQueueTransitions.jumpToIndex(current, index)
                                        }
                                        pagerState.animateScrollToPage(1)
                                    }
                                }
                            }
                        )
                    }
                }
            }

            HorizontalPageIndicator(
                pagerState = pagerState,
                modifier = Modifier.align(Alignment.BottomCenter),
                selectedColor = MaterialTheme.colorScheme.onSurface
            )
        }

        if (showRepsDialog && !isTimedExercise) {
            RepsInputDialog(
                initialReps = effectiveTargetReps,
                onDismiss = { showRepsDialog = false },
                onConfirm = { reps, setType ->
                    showRepsDialog = false
                    completeSet(reps = reps, setType = setType, durationSeconds = null)
                    scope.launch { pagerState.animateScrollToPage(1) }
                },
                useHapticFeedback = settings.useHapticFeedback
            )
        }

        if (showDropDialog) {
            DropExerciseDialog(
                onDismiss = { showDropDialog = false },
                onConfirm = {
                    showDropDialog = false
                    if (onDropExercise != null) {
                        onDropExercise(closeCurrentSessionForSwitch())
                    } else {
                        finishCurrentSession(advanceToNext = false)
                    }
                }
            )
        }

        if (showStopDialog) {
            StopActiveExercise(
                setsCompleted = completedSetsCount,
                useHapticFeedback = settings.useHapticFeedback,
                onDismiss = { showStopDialog = false },
                onConfirm = {
                    showStopDialog = false
                    finishCurrentSession(advanceToNext = false)
                }
            )
        }
    }
}

private fun vibrateCountdownTick(context: Context) {
    runCatching {
        val manager = context.getSystemService(VibratorManager::class.java)
        manager?.defaultVibrator?.vibrate(
            VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE)
        )
    }
}

private fun vibrateCountdownComplete(context: Context) {
    runCatching {
        val manager = context.getSystemService(VibratorManager::class.java)
        manager?.defaultVibrator?.vibrate(
            VibrationEffect.createOneShot(500L, VibrationEffect.DEFAULT_AMPLITUDE)
        )
    }
}

@Composable
private fun AmbientWorkoutView(
    exercise: Exercise,
    currentWeight: Double,
    setsCompleted: Int,
    targetSets: Int?,
    isPaused: Boolean,
    restEndsAtMs: Long?,
    setEndsAtMs: Long?,
    nextUpcomingExercise: Exercise?,
    ambientTick: Int,
    gesturesEnabled: Boolean,
    onPrimaryGesture: () -> Unit
) {
    val setsText = targetSets?.let { "$setsCompleted / $it" } ?: "$setsCompleted"
    val nowMs = remember(ambientTick) { System.currentTimeMillis() }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val isCurrentlyResting = restEndsAtMs != null && restEndsAtMs > nowMs
    val isTimedSetActive = setEndsAtMs != null && setEndsAtMs > nowMs
    val ambientGestureLabel = stringResource(
        if (isCurrentlyResting) R.string.rest_skip else R.string.complete_set
    )

    CompositionLocalProvider(LocalOneHandedGestureEnabled provides gesturesEnabled) {
        val ambientGestureConfig = rememberOneHandedGestureConfiguration(
            action = OneHandedGestureAction.Primary,
            gestureId = "ambient_workout_primary"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .oneHandedGesture(
                    gestureConfiguration = ambientGestureConfig,
                    onGestureLabel = ambientGestureLabel,
                    enabledInAmbient = true,
                    onGesture = { onPrimaryGesture() }
                )
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFE0E0E0),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${stringResource(R.string.sets)}: $setsText • ${formatWeight(currentWeight, exercise.weightUnit)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB0B0B0),
                textAlign = TextAlign.Center
            )
            when {
                isCurrentlyResting -> {
                    val endTimeStr = timeFormat.format(Date(restEndsAtMs))
                    Text(
                        text = stringResource(R.string.rest_until, endTimeStr),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFFBDBDBD),
                        textAlign = TextAlign.Center
                    )
                    if (nextUpcomingExercise != null) {
                        Text(
                            text = "${stringResource(R.string.next_up)}: ${nextUpcomingExercise.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9E9E9E),
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
                isTimedSetActive -> {
                    val endTimeStr = timeFormat.format(Date(setEndsAtMs))
                    Text(
                        text = stringResource(R.string.timer_until, endTimeStr),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFFBDBDBD),
                        textAlign = TextAlign.Center
                    )
                }
                isPaused -> {
                    Text(
                        text = stringResource(R.string.pause),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF9E9E9E)
                    )
                }
                else -> {
                    Text(
                        text = stringResource(R.string.workout_in_progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9E9E9E)
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun TightPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        ProvideTextStyle(
            value = MaterialTheme.typography.labelSmall.copy(color = contentColor)
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                content()
            }
        }
    }
}

@Composable
private fun HeartRateSideBadge(
    bpm: Int?,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
            .clickable(enabled = !hasPermission) { onRequestPermission() }
            .padding(horizontal = 5.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = stringResource(R.string.heart_rate),
                tint = Color(0xFFFF5252),
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (hasPermission && bpm != null) bpm.toString() else "--",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun WeightAdjustPageContent(
    currentWeight: Double,
    weightUnit: String,
    steps: List<Double>,
    isTimedSet: Boolean,
    isResting: Boolean,
    gesturesEnabled: Boolean,
    suggestedWeight: Double? = null,
    onApplySuggestedWeight: (Double) -> Unit = {},
    onAdjustWeight: (Double) -> Unit,
    onPrimaryAction: (withHaptic: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = 14.dp,
                    bottom = 70.dp,
                    start = 10.dp,
                    end = 10.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = formatWeight(currentWeight, weightUnit),
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.weight),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (suggestedWeight != null && !isTimedSet) {
                TightPillButton(
                    onClick = { onApplySuggestedWeight(suggestedWeight) },
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = stringResource(
                            R.string.progression_suggest_pill,
                            formatWeightValue(suggestedWeight),
                            weightUnit
                        ),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                steps.chunked(2).forEach { rowSteps ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(
                            4.dp,
                            Alignment.CenterHorizontally
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowSteps.forEach { step ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = { onAdjustWeight(-step) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Remove,
                                        contentDescription = "-$step",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = formatWeightValue(step),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(24.dp),
                                    textAlign = TextAlign.Center
                                )
                                FilledTonalIconButton(
                                    onClick = { onAdjustWeight(step) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "+$step",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalOneHandedGestureEnabled provides gesturesEnabled) {
            val weightPageInteractionSource = remember { MutableInteractionSource() }
            val weightPageGestureConfig = rememberOneHandedGestureConfiguration(
                action = OneHandedGestureAction.Primary,
                gestureId = "weight_page_complete_set"
            )
            val weightPageIndicatorState = remember { OneHandedGestureClickIndicatorState() }
            var showWeightPageHint by remember { mutableStateOf(true) }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                showWeightPageHint = true
            }
            val weightPageGestureLabel = stringResource(
                if (isTimedSet || isResting) R.string.complete_set else R.string.enter_reps_short
            )
            EdgeButton(
                onClick = { onPrimaryAction(true) },
                interactionSource = weightPageInteractionSource,
                buttonSize = EdgeButtonSize.Small,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .oneHandedGesture(
                        gestureConfiguration = weightPageGestureConfig,
                        onGestureLabel = weightPageGestureLabel,
                        interactionSource = weightPageInteractionSource,
                        onGestureAvailable = {
                            if (showWeightPageHint) {
                                scope.launch { weightPageIndicatorState.showIndicator() }
                                showWeightPageHint = false
                            }
                        },
                        onGesture = { onPrimaryAction(false) }
                    )
            ) {
                OneHandedGestureClickIndicator(weightPageGestureConfig, weightPageIndicatorState) {
                    Icon(
                        imageVector = if (isTimedSet || isResting) {
                            MaterialSymbols.Default.Check
                        } else {
                            Icons.AutoMirrored.Rounded.ArrowForward
                        },
                        contentDescription = weightPageGestureLabel
                    )
                }
            }
        }
    }
}

@Composable
private fun QueuePageContent(
    queueItems: List<QueuedExercise>,
    activeIndex: Int?,
    exercises: List<Exercise>,
    listState: ScalingLazyListState,
    focusRequester: FocusRequester,
    onDefer: () -> Unit,
    onDrop: () -> Unit,
    onJumpToIndex: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val interactionSource1 = remember { MutableInteractionSource() }
        val interactionSource2 = remember { MutableInteractionSource() }
        ButtonGroup(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            Button(
                onClick = onDefer,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .animateWidth(interactionSource1),
                colors = ButtonDefaults.filledTonalButtonColors(),
                contentPadding = PaddingValues(horizontal = 4.dp),
                interactionSource = interactionSource1
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.defer),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onDrop,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .animateWidth(interactionSource2),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                contentPadding = PaddingValues(horizontal = 4.dp),
                interactionSource = interactionSource2
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.drop),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 32.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .focusRequester(focusRequester)
                .requestFocusOnHierarchyActive()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(listState),
                    focusRequester = focusRequester
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            autoCentering = null
        ) {
            items(
                count = queueItems.size,
                key = { queueItems[it].queueItemId }
            ) { index ->
                val item = queueItems[index]
                val itemExercise = exercises.firstOrNull { it.id == item.exerciseId }
                val canJump = index != activeIndex &&
                    (item.status == QueuedExerciseStatus.PENDING ||
                        item.status == QueuedExerciseStatus.DEFERRED)
                val statusLabel = when (item.status) {
                    QueuedExerciseStatus.ACTIVE -> stringResource(R.string.active)
                    QueuedExerciseStatus.PENDING -> stringResource(R.string.pending)
                    QueuedExerciseStatus.DEFERRED -> stringResource(R.string.queue_deferred)
                    QueuedExerciseStatus.DROPPED -> stringResource(R.string.queue_dropped)
                    QueuedExerciseStatus.COMPLETED -> stringResource(R.string.completed)
                }
                val setsLabel = item.targetSets?.let { "${item.setsCompleted}/$it" }
                    ?: item.setsCompleted.toString()

                FilledTonalButton(
                    onClick = { if (canJump) onJumpToIndex(index) },
                    enabled = canJump || item.status == QueuedExerciseStatus.ACTIVE,
                    colors = if (item.status == QueuedExerciseStatus.ACTIVE) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = itemExercise?.name ?: "#${item.exerciseId}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2
                        )
                        Text(
                            text = "$statusLabel • $setsLabel",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DropExerciseDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var isVisible by remember { mutableStateOf(true) }
    val haptic = LocalHapticFeedback.current

    Dialog(
        visible = isVisible,
        onDismissRequest = {
            isVisible = false
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = stringResource(R.string.drop_exercise_question),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.drop_exercise_confirm),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                FilledTonalButton(
                    onClick = {
                        isVisible = false
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.cancel), fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        isVisible = false
                        onConfirm()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.drop), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun formatTime(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, secs)
    } else {
        "%d:%02d".format(minutes, secs)
    }
}
