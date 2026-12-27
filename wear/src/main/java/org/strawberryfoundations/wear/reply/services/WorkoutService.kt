package org.strawberryfoundations.wear.reply.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.strawberryfoundations.reply.core.util.formatDurationCompact
import org.strawberryfoundations.reply.room.AppDatabase
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.ExerciseGroup
import org.strawberryfoundations.reply.room.entities.SessionStatus
import org.strawberryfoundations.reply.room.entities.WorkoutSession
import org.strawberryfoundations.reply.room.entities.getExerciseGroupEmoji
import org.strawberryfoundations.wear.reply.MainActivity
import org.strawberryfoundations.wear.reply.R
import org.strawberryfoundations.wear.reply.tile.MainTileService

class WorkoutService : Service() {
    private val binder = WorkoutBinder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var currentSessionId: Long? = null
    private var currentExerciseGroup: ExerciseGroup? = null
    private var currentIsPaused: Boolean = false
    private val dao by lazy { AppDatabase.getInstance(applicationContext).workoutSessionDao() }
    private val exerciseDao by lazy { AppDatabase.getInstance(applicationContext).trainingDao() }
    private val healthServicesController by lazy { HealthServicesExerciseController(applicationContext) }

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "workout_service_channel"
        private const val ACTION_HEALTH_PERMISSIONS_GRANTED = "HEALTH_PERMISSIONS_GRANTED"

        private val _liveHeartRateBpm = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
        val liveHeartRateBpm: kotlinx.coroutines.flow.StateFlow<Int?> = _liveHeartRateBpm

        @Volatile
        private var lastAvgHeartRate: Int? = null

        @Volatile
        private var lastMaxHeartRate: Int? = null

        fun averageHeartRate(): Int? = lastAvgHeartRate
        fun maxHeartRate(): Int? = lastMaxHeartRate

        fun startService(context: Context, session: WorkoutSession) {
            lastAvgHeartRate = null
            lastMaxHeartRate = null
            _liveHeartRateBpm.value = null
            val intent = Intent(context, WorkoutService::class.java).apply {
                putExtra("SESSION_ID", session.id)
                putExtra("EXERCISE_NAME", "Workout")
            }
            context.startForegroundService(intent)
            requestTileUpdate(context)
        }

        fun stopService(context: Context) {
            RestTimerAlarmHelper.cancelRestEndAlarm(context)
            context.stopService(Intent(context, WorkoutService::class.java))
            requestTileUpdate(context)
        }

        fun notifyHealthPermissionsGranted(context: Context) {
            val intent = Intent(context, WorkoutService::class.java).apply {
                action = ACTION_HEALTH_PERMISSIONS_GRANTED
            }
            runCatching { context.startService(intent) }
        }

        fun updateSession(context: Context, session: WorkoutSession) {
            val intent = Intent(context, WorkoutService::class.java).apply {
                action = "UPDATE_SESSION"
                putExtra("SESSION_ID", session.id)
                putExtra("EXERCISE_ID", session.exerciseId)
                putExtra("STATUS", session.status.name)
                putExtra("STARTED_AT", session.startedAt)
                putExtra("ELAPSED_SECONDS", session.elapsedSeconds)
                putExtra("SETS_COMPLETED", session.setsCompleted)
                putExtra("TOTAL_SETS", session.totalSets ?: -1)
                putExtra("CURRENT_WEIGHT", session.currentWeight)
                putExtra("REST_TIMER_SECONDS", session.restTimerSeconds)
                putExtra("IS_RESTING", session.isResting)
            }
            runCatching { context.startService(intent) }
            requestTileUpdate(context)
        }

        fun requestTileUpdate(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                TileService.getUpdater(appContext)
                    .requestUpdate(MainTileService::class.java)
            }
            runCatching {
                ComplicationDataSourceUpdateRequester.create(
                    appContext,
                    ComponentName(
                        appContext,
                        org.strawberryfoundations.wear.reply.complication.ReplyComplicationService::class.java
                    )
                ).requestUpdateAll()
            }
        }
    }

    inner class WorkoutBinder : Binder() {
        fun getService(): WorkoutService = this@WorkoutService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        scope.launch {
            healthServicesController.currentBpm.collect { bpm ->
                _liveHeartRateBpm.value = bpm
                lastAvgHeartRate = healthServicesController.averageBpm()
                lastMaxHeartRate = healthServicesController.maxBpm()
            }
        }
    }

    private fun startWorkoutForeground(notification: Notification) {
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (healthServicesController.hasHealthForegroundPermission()) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HEALTH_PERMISSIONS_GRANTED -> {
                val sid = currentSessionId
                if (sid != null) {
                    scope.launch {
                        val session = dao.getSessionByIdOnce(sid)
                        val exercise = session?.let { s -> exerciseDao.getById(s.exerciseId) }
                        if (exercise != null) {
                            currentExerciseGroup = exercise.group
                        }
                        if (session != null) {
                            currentIsPaused = session.status == SessionStatus.PAUSED
                        }
                        startWorkoutForeground(createNotification(sid, session, exercise))
                        healthServicesController.syncPausedState(
                            paused = currentIsPaused,
                            group = currentExerciseGroup
                        )
                    }
                }
            }
            "UPDATE_SESSION" -> {
                val session = intent.toWorkoutSession()
                if (session != null) {
                    currentSessionId = session.id
                    currentIsPaused = session.status == SessionStatus.PAUSED
                    updateOngoingActivity(session)
                }
            }
            else -> {
                val sessionId = intent?.getLongExtra("SESSION_ID", -1L) ?: -1L
                if (sessionId != -1L) {
                    currentSessionId = sessionId
                    startWorkoutForeground(createNotification(sessionId))
                    scope.launch {
                        val session = dao.getSessionByIdOnce(sessionId)
                        val exercise = session?.let { s -> exerciseDao.getById(s.exerciseId) }
                        currentExerciseGroup = exercise?.group
                        currentIsPaused = session?.status == SessionStatus.PAUSED
                        if (currentIsPaused) {
                            healthServicesController.syncPausedState(paused = true, group = currentExerciseGroup)
                        } else {
                            healthServicesController.ensureStarted(currentExerciseGroup)
                        }
                        val notificationManager = getSystemService(NotificationManager::class.java)
                        notificationManager.notify(
                            NOTIFICATION_ID,
                            createNotification(sessionId, session, exercise)
                        )
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun updateOngoingActivity(session: WorkoutSession) {
        scope.launch {
            val exercise = exerciseDao.getById(session.exerciseId)
            currentExerciseGroup = exercise?.group
            healthServicesController.syncPausedState(
                paused = session.status == SessionStatus.PAUSED,
                group = currentExerciseGroup
            )
            val notification = createNotification(session.id, session, exercise)
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun Intent.toWorkoutSession(): WorkoutSession? {
        val sessionId = getLongExtra("SESSION_ID", -1L)
        val exerciseId = getLongExtra("EXERCISE_ID", -1L)
        val statusName = getStringExtra("STATUS") ?: return null
        val startedAt = getLongExtra("STARTED_AT", -1L)
        val elapsedSeconds = getLongExtra("ELAPSED_SECONDS", 0L)
        val setsCompleted = getIntExtra("SETS_COMPLETED", 0)
        val totalSetsRaw = getIntExtra("TOTAL_SETS", -1)
        val currentWeight = getDoubleExtra("CURRENT_WEIGHT", 0.0)
        val restTimerSeconds = getIntExtra("REST_TIMER_SECONDS", 0)
        val isResting = getBooleanExtra("IS_RESTING", false)

        if (sessionId == -1L || exerciseId == -1L || startedAt == -1L) return null

        val status = runCatching { SessionStatus.valueOf(statusName) }.getOrNull() ?: return null

        return WorkoutSession(
            id = sessionId,
            exerciseId = exerciseId,
            startedAt = startedAt,
            status = status,
            currentWeight = currentWeight,
            setsCompleted = setsCompleted,
            totalSets = totalSetsRaw.takeIf { it > 0 },
            elapsedSeconds = elapsedSeconds,
            restTimerSeconds = restTimerSeconds,
            isResting = isResting,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun createNotification(
        sessionId: Long,
        session: WorkoutSession? = null,
        exercise: Exercise? = null
    ): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("SESSION_ID", sessionId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val startTime = session?.startedAt ?: System.currentTimeMillis()
        val groupEmoji = exercise?.let { getExerciseGroupEmoji(it.group) } ?: ""
        val isPaused = session?.status == SessionStatus.PAUSED
        val elapsedSeconds = when {
            session == null -> 0L
            isPaused -> session.elapsedSeconds
            else -> ((System.currentTimeMillis() - session.startedAt) / 1000).coerceAtLeast(0)
        }

        val drawable = when (exercise?.group) {
            ExerciseGroup.UPPER_BODY -> R.drawable.muscles
            ExerciseGroup.LEGS -> R.drawable.leg
            ExerciseGroup.CARDIO -> R.drawable.cardio
            else -> R.drawable.other
        }

        val baseSetsText = buildString {
            if (groupEmoji.isNotBlank()) {
                append(groupEmoji)
                append(' ')
            }
            append(session?.setsCompleted ?: 0)
            append(' ')
            append(getString(R.string.sets))
            if (session?.isResting == true && session.restTimerSeconds > 0) {
                append(" • ")
                append(
                    getString(
                        R.string.rest_timer_short,
                        formatDurationCompact(session.restTimerSeconds.toLong())
                    )
                )
            }
            if (isPaused) {
                append(" • ")
                append(formatDurationCompact(elapsedSeconds))
            }
        }

        val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(
                getString(if (isPaused) R.string.training_paused else R.string.workout_in_progress)
            )
            .setContentText(baseSetsText)
            .setSmallIcon(drawable)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(startTime)

        if (!isPaused) {
            notificationBuilder.setUsesChronometer(true)
        }

        val elapsedRealtimeAtStart =
            startTime - (System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime())

        if (!isPaused) {
            val ongoingActivityStatus = Status.Builder()
                .addTemplate("#time#")
                .addPart("time", Status.StopwatchPart(elapsedRealtimeAtStart))
                .build()

            val ongoingActivity = OngoingActivity.Builder(
                this,
                NOTIFICATION_ID,
                notificationBuilder
            )
                .setAnimatedIcon(drawable)
                .setStaticIcon(drawable)
                .setStatus(ongoingActivityStatus)
                .setTouchIntent(pendingIntent)
                .build()

            ongoingActivity.apply(this)
        }

        return notificationBuilder.build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.workout_notifications),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.workout_service_desc)
            setShowBadge(false)
        }
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        lastAvgHeartRate = healthServicesController.averageBpm() ?: lastAvgHeartRate
        lastMaxHeartRate = healthServicesController.maxBpm() ?: lastMaxHeartRate
        healthServicesController.endIfOwned()
        _liveHeartRateBpm.value = null
        scope.cancel()
        super.onDestroy()
    }
}
