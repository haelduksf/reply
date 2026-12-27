package org.strawberryfoundations.wear.reply.services

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.HealthPermissions
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.health.services.client.ExerciseClient
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseState
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.strawberryfoundations.reply.room.entities.ExerciseGroup
import java.util.concurrent.Executor
import kotlin.math.roundToInt

internal object ExerciseTypeResolver {
    fun preferredTypes(group: ExerciseGroup?): List<ExerciseType> = when (group) {
        ExerciseGroup.CARDIO -> listOf(
            ExerciseType.RUNNING,
            ExerciseType.WORKOUT
        )
        ExerciseGroup.UPPER_BODY, ExerciseGroup.LEGS -> listOf(
            ExerciseType.WEIGHTLIFTING,
            ExerciseType.STRENGTH_TRAINING,
            ExerciseType.WORKOUT
        )
        ExerciseGroup.OTHER, null -> listOf(
            ExerciseType.STRENGTH_TRAINING,
            ExerciseType.WEIGHTLIFTING,
            ExerciseType.WORKOUT
        )
    }

    fun selectSupportedType(
        group: ExerciseGroup?,
        supportedTypes: Set<ExerciseType>
    ): ExerciseType? = preferredTypes(group).firstOrNull { it in supportedTypes }
}

/**
 * Registers the active Reply workout with Wear OS Health Services ([ExerciseClient])
 * so the watch and other workout apps know a session is in progress, while streaming
 * live heart-rate samples (avg + max) and tracking calories.
 */
class HealthServicesExerciseController(context: Context) {
    private val appContext = context.applicationContext
    private val exerciseClient: ExerciseClient by lazy {
        HealthServices.getClient(appContext).exerciseClient
    }
    private val mutex = Mutex()

    private val _currentBpm = MutableStateFlow<Int?>(null)
    val currentBpm: StateFlow<Int?> = _currentBpm.asStateFlow()

    private val _isOwnedActive = MutableStateFlow(false)
    val isOwnedActive: StateFlow<Boolean> = _isOwnedActive.asStateFlow()

    private val hrSamplesLock = Any()
    private var hrSum: Double = 0.0
    private var hrCount: Int = 0
    private var hrMax: Int = 0

    @Volatile
    private var isCallbackRegistered = false

    @Volatile
    private var hasOwnedExercise = false

    @Volatile
    private var isExercisePaused = false

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val stateInfo = update.exerciseStateInfo
            val state = stateInfo.state
            when {
                state.isEnded -> {
                    Log.i(TAG, "Health Services exercise ended: reason=${stateInfo.endReason}")
                    hasOwnedExercise = false
                    isExercisePaused = false
                    _isOwnedActive.value = false
                }
                state == ExerciseState.USER_PAUSED || state == ExerciseState.AUTO_PAUSED -> {
                    hasOwnedExercise = true
                    isExercisePaused = true
                    _isOwnedActive.value = true
                }
                state == ExerciseState.ACTIVE -> {
                    hasOwnedExercise = true
                    isExercisePaused = false
                    _isOwnedActive.value = true
                }
                else -> {
                    Log.d(TAG, "Health Services exercise state: $state")
                }
            }

            val hrPoints = update.latestMetrics.getData(DataType.HEART_RATE_BPM)
            val latest = hrPoints.lastOrNull()?.value
            if (latest != null && latest > 25.0 && latest < 240.0) {
                val bpm = latest.roundToInt()
                synchronized(hrSamplesLock) {
                    hrSum += latest
                    hrCount += 1
                    if (bpm > hrMax) hrMax = bpm
                }
                _currentBpm.value = bpm
            }
        }

        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit

        override fun onRegistered() {
            Log.d(TAG, "ExerciseUpdateCallback registered")
        }

        override fun onRegistrationFailed(throwable: Throwable) {
            Log.w(TAG, "ExerciseUpdateCallback registration failed", throwable)
            isCallbackRegistered = false
        }

        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {
            Log.d(TAG, "DataType availability changed: $dataType -> $availability")
        }
    }

    fun hasHealthForegroundPermission(): Boolean =
        hasHeartRatePermission() || hasActivityRecognitionPermission()

    fun hasHeartRatePermission(): Boolean {
        val permission = heartRatePermission()
        return ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun hasActivityRecognitionPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED

    fun averageBpm(): Int? = synchronized(hrSamplesLock) {
        if (hrCount == 0) null else (hrSum / hrCount).roundToInt()
    }

    fun maxBpm(): Int? = synchronized(hrSamplesLock) {
        hrMax.takeIf { it > 0 }
    }

    @SuppressLint("RestrictedApi")
    suspend fun ensureStarted(group: ExerciseGroup?) {
        if (!hasActivityRecognitionPermission()) {
            Log.i(TAG, "ACTIVITY_RECOGNITION not granted yet; deferring ExerciseClient start")
            return
        }
        mutex.withLock {
            try {
                registerCallbackIfNeeded()

                val info = exerciseClient.getCurrentExerciseInfoAsync().await()
                when (info.exerciseTrackedStatus) {
                    ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS -> {
                        hasOwnedExercise = true
                        _isOwnedActive.value = true
                        if (isExercisePaused) {
                            exerciseClient.resumeExerciseAsync().await()
                            isExercisePaused = false
                            Log.i(TAG, "Resumed existing Health Services exercise")
                        }
                        return
                    }
                    ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS -> {
                        Log.w(TAG, "Another app is already tracking a workout; skipping ExerciseClient start")
                        return
                    }
                    ExerciseTrackedStatus.NO_EXERCISE_IN_PROGRESS -> Unit
                }

                val capabilities = exerciseClient.getCapabilitiesAsync().await()
                val exerciseType = ExerciseTypeResolver.selectSupportedType(
                    group = group,
                    supportedTypes = capabilities.supportedExerciseTypes
                )
                if (exerciseType == null) {
                    Log.w(TAG, "No supported ExerciseType found for group=$group")
                    return
                }

                val typeCapabilities = capabilities.getExerciseTypeCapabilities(exerciseType)
                val supportedDataTypes = typeCapabilities.supportedDataTypes
                val requestedDataTypes = buildSet {
                    if (hasHeartRatePermission() && DataType.HEART_RATE_BPM in supportedDataTypes) {
                        add(DataType.HEART_RATE_BPM)
                    }
                    if (DataType.CALORIES_TOTAL in supportedDataTypes) {
                        add(DataType.CALORIES_TOTAL)
                    }
                }

                val config = ExerciseConfig(
                    exerciseType = exerciseType,
                    dataTypes = requestedDataTypes,
                    isAutoPauseAndResumeEnabled = false,
                    isGpsEnabled = false
                )

                exerciseClient.startExerciseAsync(config).await()
                hasOwnedExercise = true
                isExercisePaused = false
                _isOwnedActive.value = true
                Log.i(TAG, "Started Health Services exercise: type=$exerciseType, dataTypes=$requestedDataTypes")
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start Health Services exercise", e)
            }
        }
    }

    suspend fun syncPausedState(paused: Boolean, group: ExerciseGroup?) {
        if (!paused && !hasOwnedExercise) {
            ensureStarted(group)
            return
        }

        mutex.withLock {
            if (!hasOwnedExercise) return
            try {
                if (paused && !isExercisePaused) {
                    exerciseClient.pauseExerciseAsync().await()
                    isExercisePaused = true
                    Log.i(TAG, "Paused Health Services exercise")
                } else if (!paused && isExercisePaused) {
                    exerciseClient.resumeExerciseAsync().await()
                    isExercisePaused = false
                    Log.i(TAG, "Resumed Health Services exercise")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed updating Health Services paused=$paused", e)
            }
        }
    }

    fun endIfOwned() {
        val shouldEnd = hasOwnedExercise
        val shouldClearCallback = isCallbackRegistered
        hasOwnedExercise = false
        isExercisePaused = false
        isCallbackRegistered = false
        _isOwnedActive.value = false

        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        if (shouldEnd) {
            runCatching {
                val endFuture = exerciseClient.endExerciseAsync()
                endFuture.addListener(
                    {
                        try {
                            endFuture.get()
                            Log.i(TAG, "Ended Health Services exercise")
                        } catch (e: Exception) {
                            Log.w(TAG, "Error ending Health Services exercise", e)
                        }
                        if (shouldClearCallback) {
                            clearCallbackSafe(mainExecutor)
                        }
                    },
                    mainExecutor
                )
            }.onFailure { e ->
                Log.w(TAG, "Failed invoking endExerciseAsync", e)
                if (shouldClearCallback) {
                    clearCallbackSafe(mainExecutor)
                }
            }
        } else if (shouldClearCallback) {
            clearCallbackSafe(mainExecutor)
        }
    }

    private fun registerCallbackIfNeeded() {
        if (isCallbackRegistered) return
        exerciseClient.setUpdateCallback(callback)
        isCallbackRegistered = true
    }

    private fun clearCallbackSafe(executor: Executor) {
        runCatching {
            val clearFuture = exerciseClient.clearUpdateCallbackAsync(callback)
            clearFuture.addListener(
                { runCatching { clearFuture.get() } },
                executor
            )
        }
    }

    companion object {
        private const val TAG = "HealthServicesExCtrl"

        fun heartRatePermission(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                HealthPermissions.READ_HEART_RATE
            } else {
                Manifest.permission.BODY_SENSORS
            }
    }
}
