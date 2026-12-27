@file:OptIn(ExperimentalFoundationApi::class)

package org.strawberryfoundations.wear.reply

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.PagerDefaults
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.rememberAmbientModeManager
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import kotlinx.coroutines.launch
import org.strawberryfoundations.reply.core.AppSettings
import org.strawberryfoundations.reply.core.QueuedExerciseStatus
import org.strawberryfoundations.reply.core.SettingsDataStore
import org.strawberryfoundations.reply.core.WorkoutQueueDataStore
import org.strawberryfoundations.reply.core.WorkoutQueueTransitions
import org.strawberryfoundations.reply.core.WorkoutSummaryData
import org.strawberryfoundations.reply.core.buildWorkoutSummary
import org.strawberryfoundations.reply.core.toCompletedWorkoutEntity
import org.strawberryfoundations.reply.core.util.Cookie4Shape
import org.strawberryfoundations.reply.room.entities.SessionStatus
import org.strawberryfoundations.reply.room.entities.WorkoutSession
import org.strawberryfoundations.reply.room.viewmodels.CompletedWorkoutViewModel
import org.strawberryfoundations.reply.room.viewmodels.ExerciseViewModel
import org.strawberryfoundations.reply.room.viewmodels.WorkoutSessionViewModel
import org.strawberryfoundations.reply.sync.AutoSyncManager
import org.strawberryfoundations.wear.reply.services.HealthServicesExerciseController
import org.strawberryfoundations.wear.reply.services.WorkoutService
import org.strawberryfoundations.wear.reply.ui.theme.AppTheme
import org.strawberryfoundations.wear.reply.ui.views.ActiveExerciseScreen
import org.strawberryfoundations.wear.reply.ui.views.ChangelogView
import org.strawberryfoundations.wear.reply.ui.views.DeviceView
import org.strawberryfoundations.wear.reply.ui.views.ExerciseDetail
import org.strawberryfoundations.wear.reply.ui.views.ExerciseHistory
import org.strawberryfoundations.wear.reply.ui.views.ExerciseStatistics
import org.strawberryfoundations.wear.reply.ui.views.RecentWorkoutsScreen
import org.strawberryfoundations.wear.reply.ui.views.SettingsView
import org.strawberryfoundations.wear.reply.ui.views.TrainingView
import org.strawberryfoundations.wear.reply.ui.views.WorkoutSummaryScreen

data class DeepLinkTarget(
    val sessionId: Long = -1L,
    val exerciseId: Long = -1L,
    val quickStart: Boolean = false,
    val token: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {
    private lateinit var appSettings: SettingsDataStore
    private var deepLinkTarget by mutableStateOf<DeepLinkTarget?>(null)

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            WorkoutService.notifyHealthPermissionsGranted(applicationContext)
        }
    }

    companion object {
        const val EXTRA_SESSION_ID = "SESSION_ID"
        const val EXTRA_EXERCISE_ID = "EXERCISE_ID"
        const val EXTRA_QUICK_START = "QUICK_START"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        appSettings = SettingsDataStore(applicationContext)
        requestRuntimePermissionsIfNeeded()
        handleIntent(intent)

        setContent {
            val ambientModeManager = rememberAmbientModeManager()
            CompositionLocalProvider(LocalAmbientModeManager provides ambientModeManager) {
                MainViewWithPersistence(
                    appSettings = appSettings,
                    deepLinkTarget = deepLinkTarget,
                    onDeepLinkConsumed = { deepLinkTarget = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AutoSyncManager.flushPendingSyncIfNeeded(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1L)
        val exerciseId = intent.getLongExtra(EXTRA_EXERCISE_ID, -1L)
        val quickStart = intent.getBooleanExtra(EXTRA_QUICK_START, false)
        if (sessionId > 0L || exerciseId > 0L) {
            deepLinkTarget = DeepLinkTarget(
                sessionId = sessionId,
                exerciseId = exerciseId,
                quickStart = quickStart
            )
            intent.removeExtra(EXTRA_SESSION_ID)
            intent.removeExtra(EXTRA_EXERCISE_ID)
            intent.removeExtra(EXTRA_QUICK_START)
        }
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val hrPerm = HealthServicesExerciseController.heartRatePermission()
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            if (ContextCompat.checkSelfPermission(this@MainActivity, hrPerm)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(hrPerm)
            }
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }
}

@Composable
fun MainViewWithPersistence(
    appSettings: SettingsDataStore,
    deepLinkTarget: DeepLinkTarget? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val settingsState = appSettings.settingsFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    if (settingsState.value == null) {
        AppTheme(dynamicColor = true) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
        }
        return
    }

    AppTheme(dynamicColor = settingsState.value!!.useDynamicColors) {
        MainView(
            settingsState = settingsState,
            onSettingsChange = { update ->
                scope.launch {
                    appSettings.updateSettings(update)
                }
            },
            deepLinkTarget = deepLinkTarget,
            onDeepLinkConsumed = onDeepLinkConsumed
        )
    }
}

@Composable
fun MainView(
    settingsState: androidx.compose.runtime.State<AppSettings?>,
    onSettingsChange: (AppSettings.() -> AppSettings) -> Unit,
    deepLinkTarget: DeepLinkTarget? = null,
    onDeepLinkConsumed: () -> Unit = {},
    viewModel: ExerciseViewModel = viewModel(),
    sessionViewModel: WorkoutSessionViewModel = viewModel(),
    completedWorkoutViewModel: CompletedWorkoutViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val queueStore = remember(context) { WorkoutQueueDataStore(context) }
    val persistedQueue by queueStore.activeQueueFlow.collectAsState(initial = null)
    val pagerState = rememberPagerState(initialPage = 1) { 3 }
    val navController = rememberSwipeDismissableNavController()
    val trainings by viewModel.trainings.collectAsState()

    var pendingSummary by remember { mutableStateOf<WorkoutSummaryData?>(null) }

    // Accumulate finished sessions for the current workout run so WorkoutSummary aggregates them
    var finishedSessionsForRun by remember { mutableStateOf<List<WorkoutSession>>(emptyList()) }

    fun launchExerciseSession(
        exerciseId: Long,
        planId: Long? = null,
        targetSets: Int? = null,
        previousSession: WorkoutSession? = null,
        onInserted: (Long) -> Unit = {}
    ) {
        val exercise = trainings.firstOrNull { it.id == exerciseId } ?: return
        val newSession = WorkoutSession(
            exerciseId = exercise.id,
            currentWeight = exercise.weight ?: 0.0,
            totalSets = targetSets,
            status = SessionStatus.ACTIVE,
            planId = planId
        )
        sessionViewModel.startSessionReplacingActive(
            newSession = newSession,
            previousSession = previousSession
        ) { sessionId ->
            WorkoutService.startService(context, newSession.copy(id = sessionId))
            onInserted(sessionId)
        }
        navController.navigate("activeExercise/${exercise.id}") {
            popUpTo("main") { inclusive = false }
            launchSingleTop = true
        }
    }

    fun finishRunAndShowSummary(
        sessions: List<WorkoutSession>,
        isCompletedAll: Boolean,
        fallbackTitle: String
    ) {
        val queue = persistedQueue
        val nonEmpty = sessions.filter { it.setsCompleted > 0 }
        val endedAt = System.currentTimeMillis()
        val avgHr = queue?.takeIf { it.hrCount > 0 }?.let { (it.hrSum.toDouble() / it.hrCount).toInt() }
        val maxHr = queue?.hrMax?.takeIf { it > 0 }
        val sessionExercises = nonEmpty.mapNotNull { s ->
            trainings.firstOrNull { it.id == s.exerciseId }?.let { ex -> s to ex }
        }
        // Prefer the dominant unit among weighted sessions so a 0 kg stretch at the start of a
        // routine doesn't mislabel a lb workout summary as kg.
        val summaryWeightUnit = sessionExercises
            .filter { (s, _) -> s.currentWeight > 0.0 }
            .groupingBy { (_, ex) -> ex.weightUnit.ifBlank { "kg" } }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: sessionExercises.firstOrNull()?.second?.weightUnit?.ifBlank { "kg" }
            ?: "kg"
        val summary = buildWorkoutSummary(
            title = queue?.planName ?: fallbackTitle,
            isCompletedAll = isCompletedAll,
            sessions = nonEmpty.ifEmpty { sessions },
            totalExercises = queue?.items?.size ?: sessions.map { it.exerciseId }.distinct().size.coerceAtLeast(1),
            weightUnit = summaryWeightUnit,
            avgHeartRate = avgHr,
            maxHeartRate = maxHr,
            endedAtMs = endedAt,
            fallbackStartedAtMs = queue?.startedAtMs ?: endedAt,
            queueItems = queue?.items.orEmpty()
        )
        if (nonEmpty.isNotEmpty()) {
            val startedAt = minOf(
                queue?.startedAtMs ?: endedAt,
                nonEmpty.minOf { it.startedAt }
            )
            completedWorkoutViewModel.insert(
                summary.toCompletedWorkoutEntity(
                    startedAtMs = startedAt,
                    endedAtMs = endedAt,
                    sessionIds = nonEmpty.map { it.id }
                )
            )
        }
        finishedSessionsForRun = emptyList()
        scope.launch { queueStore.saveQueue(null) }
        if (nonEmpty.isNotEmpty()) {
            pendingSummary = summary
            navController.navigate("workoutSummary") {
                popUpTo("main") { inclusive = false }
                launchSingleTop = true
            }
        } else {
            navController.popBackStack("main", inclusive = false)
        }
    }

    LaunchedEffect(deepLinkTarget?.token, trainings.size) {
        val target = deepLinkTarget ?: return@LaunchedEffect
        val activeSession = sessionViewModel.getActiveSessionOnce()
        val targetSession = if (target.sessionId > 0L) {
            sessionViewModel.getSessionByIdOnce(target.sessionId)
        } else {
            null
        }
        val activeExerciseId = when {
            target.exerciseId > 0L && activeSession?.exerciseId == target.exerciseId -> target.exerciseId
            targetSession != null && (targetSession.status == SessionStatus.ACTIVE || targetSession.status == SessionStatus.PAUSED) -> targetSession.exerciseId
            else -> null
        }

        if (activeExerciseId != null && activeExerciseId > 0L) {
            val currentRoute = navController.currentBackStackEntry?.destination?.route
            val currentArg = navController.currentBackStackEntry?.arguments?.getLong("exerciseId")
            if (currentRoute != "activeExercise/{exerciseId}" || currentArg != activeExerciseId) {
                navController.navigate("activeExercise/$activeExerciseId") {
                    popUpTo("main") { inclusive = false }
                    launchSingleTop = true
                }
            }
            onDeepLinkConsumed()
        } else if (target.exerciseId > 0L && target.quickStart) {
            val exercise = trainings.firstOrNull { it.id == target.exerciseId }
            if (exercise != null) {
                if (activeSession == null) {
                    launchExerciseSession(exercise.id)
                } else {
                    navController.navigate("activeExercise/${activeSession.exerciseId}") {
                        popUpTo("main") { inclusive = false }
                        launchSingleTop = true
                    }
                }
                onDeepLinkConsumed()
            }
        } else if (target.exerciseId > 0L) {
            navController.navigate("exerciseDetail/${target.exerciseId}") {
                popUpTo("main") { inclusive = false }
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        } else {
            onDeepLinkConsumed()
        }
    }

    AppScaffold(
        timeText = { TimeText() }
    ) {
        SwipeDismissableNavHost(
            navController = navController,
            startDestination = "main"
        ) {
            // Navigation Route: main
            composable(route = "main") {
                HorizontalPagerScaffold(pagerState = pagerState) {
                    HorizontalPager(
                        state = pagerState,
                        key = { it },
                        beyondViewportPageCount = 1,
                        flingBehavior = PagerDefaults.snapFlingBehavior(
                            state = pagerState,
                            maxFlingPages = 1,
                            snapPositionalThreshold = PagerScaffoldDefaults.HighSnapPositionalThreshold,
                            snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        ),
                        rotaryScrollableBehavior = null,
                    ) { page ->
                        AnimatedPage(pageIndex = page, pagerState = pagerState) {
                            val settings = settingsState.value!!
                            when (page) {
                                0 -> DeviceView(
                                    settings = settings,
                                    onSettingsChange = onSettingsChange
                                )
                                1 -> TrainingView(
                                    settings = settings,
                                    onExerciseClick = { exerciseId ->
                                        navController.navigate("exerciseDetail/$exerciseId")
                                    },
                                    onActiveWorkoutClick = { exerciseId ->
                                        navController.navigate("activeExercise/$exerciseId")
                                    },
                                    queuedRoutineLabel = persistedQueue
                                        ?.takeIf { it.hasRemainingWork && it.planName != null }
                                        ?.planName,
                                    onResumeQueuedWorkout = persistedQueue
                                        ?.takeIf { it.hasRemainingWork }
                                        ?.let { q ->
                                            q.activeItem?.let { item ->
                                                {
                                                    launchExerciseSession(
                                                        exerciseId = item.exerciseId,
                                                        planId = q.planId,
                                                        targetSets = item.targetSets
                                                    ) { sessionId ->
                                                        scope.launch {
                                                            queueStore.updateQueue { current ->
                                                                WorkoutQueueTransitions.attachSessionId(current, sessionId)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    onNavigateToRecentWorkouts = {
                                        navController.navigate("recentWorkouts")
                                    },
                                    onStartRoutine = { plan ->
                                        val queue = WorkoutQueueTransitions.fromPlan(
                                            plan = plan,
                                            exercises = trainings,
                                            defaultRestSeconds = settings.defaultRestSeconds
                                        )
                                        val first = queue.activeItem
                                        if (first != null) {
                                            finishedSessionsForRun = emptyList()
                                            scope.launch { queueStore.saveQueue(queue) }
                                            launchExerciseSession(
                                                exerciseId = first.exerciseId,
                                                planId = plan.id,
                                                targetSets = first.targetSets
                                            ) { sessionId ->
                                                scope.launch {
                                                    queueStore.updateQueue { current ->
                                                        WorkoutQueueTransitions.attachSessionId(current, sessionId)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                )
                                2 -> SettingsView(
                                    settings = settings,
                                    onSettingsChange = onSettingsChange,
                                    onNavigateToChangelog = {
                                        navController.navigate("changelog")
                                    },
                                    onNavigateToUrlQrCode = { assetId ->
                                        navController.navigate("qrcode/${assetId}")
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Navigation Route: exerciseDetail/{exerciseId}
            composable(
                route = "exerciseDetail/{exerciseId}",
                arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
            ) { it ->
                val exerciseId = it.arguments?.getLong("exerciseId")
                val exercise = trainings.firstOrNull { it.id == exerciseId }

                if (exercise == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(36.dp))
                    }
                    return@composable
                }

                val settings = settingsState.value!!

                ExerciseDetail(
                    exercise = exercise,
                    onStartTraining = { exerciseToStart ->
                        finishedSessionsForRun = emptyList()
                        val singleQueue = WorkoutQueueTransitions.fromSingleExercise(
                            exerciseId = exerciseToStart.id,
                            restSeconds = settings.defaultRestSeconds,
                            setDurationSeconds = exerciseToStart.setDurationSeconds
                        )
                        scope.launch { queueStore.saveQueue(singleQueue) }
                        launchExerciseSession(exerciseToStart.id) { sessionId ->
                            scope.launch {
                                queueStore.updateQueue { current ->
                                    WorkoutQueueTransitions.attachSessionId(current, sessionId)
                                }
                            }
                        }
                    },
                    onTrainingDelete = {
                        navController.popBackStack("main", inclusive = false)
                    },
                    onNavigateToStatistics = { id ->
                        navController.navigate("exerciseStatistics/$id")
                    },
                    onNavigateToHistory = { id ->
                        navController.navigate("exerciseHistory/$id")
                    },
                    settings = settings,
                )
            }

            // Navigation Route: exerciseStatistics/{exerciseId}
            composable(
                route = "exerciseStatistics/{exerciseId}",
                arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
            ) { backStackEntry ->
                val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: return@composable

                ExerciseStatistics(
                    exerciseId = exerciseId
                )
            }

            // Navigation Route: exerciseHistory/{exerciseId}
            composable(
                route = "exerciseHistory/{exerciseId}",
                arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
            ) { backStackEntry ->
                val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: return@composable

                ExerciseHistory(
                    exerciseId = exerciseId
                )
            }

            // Navigation Route: activeExercise/{exerciseId}
            composable(
                route = "activeExercise/{exerciseId}",
                arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
            ) { backStackEntry ->
                val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: return@composable
                val settings = settingsState.value!!

                val queue = persistedQueue
                val activeQueueItem = queue?.activeItem?.takeIf { it.exerciseId == exerciseId }
                val nextQueueItem = queue?.takeIf { it.items.size > 1 }?.nextUpcomingItem()
                val nextRoutineExerciseName = nextQueueItem?.let { next ->
                    trainings.firstOrNull { it.id == next.exerciseId }?.name
                }
                val canDefer = queue != null && queue.items.indices.any { idx ->
                    idx != queue.activeIndex &&
                        (queue.items[idx].status == QueuedExerciseStatus.PENDING ||
                            queue.items[idx].status == QueuedExerciseStatus.DEFERRED)
                }

                ActiveExerciseScreen(
                    exerciseId = exerciseId,
                    settings = settings,
                    routineProgress = if (queue != null && queue.items.size > 1) {
                        val done = queue.items.count {
                            it.status == QueuedExerciseStatus.COMPLETED || it.status == QueuedExerciseStatus.DROPPED
                        }
                        (done + 1).coerceAtMost(queue.items.size) to queue.items.size
                    } else {
                        null
                    },
                    nextRoutineExerciseName = nextRoutineExerciseName,
                    restDurationOverrideSeconds = activeQueueItem?.restSeconds,
                    setDurationOverrideSeconds = activeQueueItem?.setDurationSeconds,
                    targetSets = activeQueueItem?.targetSets,
                    targetReps = activeQueueItem?.targetReps,
                    onHeartRateSample = { bpm ->
                        scope.launch {
                            queueStore.recordHeartRateSample(bpm)
                        }
                    },
                    onDeferExercise = if (canDefer && queue != null) {
                        { closedSession ->
                            if (closedSession != null && closedSession.setsCompleted > 0) {
                                finishedSessionsForRun = finishedSessionsForRun + closedSession
                            }
                            val updated = WorkoutQueueTransitions.deferCurrent(queue)
                            val nextItem = updated?.activeItem
                            if (updated != null && nextItem != null) {
                                scope.launch {
                                    queueStore.updateQueue { current ->
                                        WorkoutQueueTransitions.deferCurrent(current) ?: updated
                                    }
                                }
                                launchExerciseSession(
                                    exerciseId = nextItem.exerciseId,
                                    planId = updated.planId,
                                    targetSets = nextItem.targetSets,
                                    previousSession = closedSession
                                ) { sessionId ->
                                    scope.launch {
                                        queueStore.updateQueue { current ->
                                            WorkoutQueueTransitions.attachSessionId(current, sessionId)
                                        }
                                    }
                                }
                            }
                        }
                    } else null,
                    onDropExercise = if (queue != null && queue.items.size > 1) {
                        { closedSession ->
                            val updatedRun = if (closedSession != null && closedSession.setsCompleted > 0) {
                                finishedSessionsForRun + closedSession
                            } else {
                                finishedSessionsForRun
                            }
                            finishedSessionsForRun = updatedRun
                            val updated = WorkoutQueueTransitions.dropCurrent(queue)
                            scope.launch {
                                queueStore.updateQueue { current ->
                                    WorkoutQueueTransitions.dropCurrent(current)
                                }
                            }
                            val nextItem = updated.activeItem?.takeIf { updated.hasRemainingWork }
                            if (nextItem != null) {
                                launchExerciseSession(
                                    exerciseId = nextItem.exerciseId,
                                    planId = updated.planId,
                                    targetSets = nextItem.targetSets,
                                    previousSession = closedSession
                                ) { sessionId ->
                                    scope.launch {
                                        queueStore.updateQueue { current ->
                                            WorkoutQueueTransitions.attachSessionId(current, sessionId)
                                        }
                                    }
                                }
                            } else {
                                val fallbackName = trainings.firstOrNull { it.id == exerciseId }?.name ?: "Workout"
                                WorkoutService.stopService(context)
                                finishRunAndShowSummary(
                                    sessions = updatedRun,
                                    isCompletedAll = false,
                                    fallbackTitle = fallbackName
                                )
                            }
                        }
                    } else null,
                    onJumpToQueueIndex = if (queue != null && queue.items.size > 1) {
                        { targetIndex, closedSession ->
                            if (closedSession != null && closedSession.setsCompleted > 0) {
                                finishedSessionsForRun = finishedSessionsForRun + closedSession
                            }
                            val jumped = WorkoutQueueTransitions.jumpToIndex(queue, targetIndex)
                            val targetItem = jumped.activeItem
                            if (targetItem != null && jumped.activeIndex != queue.activeIndex) {
                                scope.launch {
                                    queueStore.updateQueue { current ->
                                        WorkoutQueueTransitions.jumpToIndex(current, targetIndex)
                                    }
                                }
                                launchExerciseSession(
                                    exerciseId = targetItem.exerciseId,
                                    planId = jumped.planId,
                                    targetSets = targetItem.targetSets,
                                    previousSession = closedSession
                                ) { sessionId ->
                                    scope.launch {
                                        queueStore.updateQueue { current ->
                                            WorkoutQueueTransitions.attachSessionId(current, sessionId)
                                        }
                                    }
                                }
                            }
                        }
                    } else null,
                    onSessionFinished = { completedSession, advanceToNext ->
                        val updatedRun = finishedSessionsForRun + completedSession
                        finishedSessionsForRun = updatedRun
                        val fallbackName = trainings.firstOrNull { it.id == exerciseId }?.name ?: "Workout"
                        if (advanceToNext && nextQueueItem != null && queue != null) {
                            val targetQueueItemId = nextQueueItem.queueItemId
                            scope.launch {
                                queueStore.updateQueue { current ->
                                    val nextIdx = current.items.indexOfFirst { it.queueItemId == targetQueueItemId }
                                    if (nextIdx >= 0 && current.activeIndex in current.items.indices) {
                                        val mutable = current.items.toMutableList()
                                        mutable[current.activeIndex] = mutable[current.activeIndex].copy(
                                            status = if (completedSession.setsCompleted > 0) QueuedExerciseStatus.COMPLETED else QueuedExerciseStatus.DROPPED,
                                            setsCompleted = completedSession.setsCompleted
                                        )
                                        mutable[nextIdx] = mutable[nextIdx].copy(status = QueuedExerciseStatus.ACTIVE)
                                        current.copy(items = mutable, activeIndex = nextIdx)
                                    } else current
                                }
                            }
                            launchExerciseSession(
                                exerciseId = nextQueueItem.exerciseId,
                                planId = queue.planId,
                                targetSets = nextQueueItem.targetSets,
                                previousSession = completedSession
                            ) { sessionId ->
                                scope.launch {
                                    queueStore.updateQueue { current ->
                                        WorkoutQueueTransitions.attachSessionId(current, sessionId)
                                    }
                                }
                            }
                        } else {
                            val allDone = queue?.let { q ->
                                q.items.withIndex().all { (idx, item) ->
                                    idx == q.activeIndex || item.status == QueuedExerciseStatus.COMPLETED
                                }
                            } ?: true
                            finishRunAndShowSummary(
                                sessions = updatedRun,
                                isCompletedAll = allDone && completedSession.setsCompleted > 0,
                                fallbackTitle = fallbackName
                            )
                        }
                    },
                    autoCreateSession = false,
                    onComplete = {
                        scope.launch { queueStore.saveQueue(null) }
                        navController.popBackStack("main", inclusive = false)
                    }
                )
            }

            // Navigation Route: recentWorkouts
            composable(route = "recentWorkouts") {
                RecentWorkoutsScreen()
            }

            // Navigation Route: workoutSummary
            composable(route = "workoutSummary") {
                val summary = pendingSummary
                if (summary != null) {
                    WorkoutSummaryScreen(
                        summary = summary,
                        useHapticFeedback = settingsState.value?.useHapticFeedback ?: true,
                        onDone = {
                            pendingSummary = null
                            navController.popBackStack("main", inclusive = false)
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack("main", inclusive = false)
                    }
                }
            }

            // Navigation Route: changelog
            composable(route = "changelog") {
                ChangelogView()
            }

            composable(
                route = "qrcode/{assetId}",
                arguments = listOf(navArgument("assetId") { type = NavType.IntType })
            ) { backStackEntry ->
                val assetId = backStackEntry.arguments?.getInt("assetId") ?: 0

                ScreenScaffold { contentPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = assetId),
                            contentDescription = "QR Code for $assetId",
                            modifier = Modifier
                                .size(180.dp)
                                .clip(Cookie4Shape)
                                .background(Color.White)
                                .padding(20.dp)
                        )
                    }
                }
            }
        }
    }
}

// Previews
val previewSettings = AppSettings(
    useDynamicColors = true,
    useHapticFeedback = true
)


@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun TrainingViewPreview() {
    AppTheme {
        TrainingView(
            settings = previewSettings,
            onExerciseClick = {}
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun DeviceViewPreview() {
    AppTheme {
        DeviceView(
            settings = previewSettings
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun SettingsViewPreview() {
    AppTheme {
        SettingsView(
            settings = previewSettings,
            onSettingsChange = {},
            onNavigateToChangelog = {},
            onNavigateToUrlQrCode = {}
        )
    }
}
