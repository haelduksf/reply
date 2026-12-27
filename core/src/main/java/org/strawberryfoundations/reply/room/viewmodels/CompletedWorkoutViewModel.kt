package org.strawberryfoundations.reply.room.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.strawberryfoundations.reply.room.AppDatabase
import org.strawberryfoundations.reply.room.entities.CompletedWorkout

class CompletedWorkoutViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).completedWorkoutDao()

    val workouts: StateFlow<List<CompletedWorkout>> = dao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun insert(workout: CompletedWorkout, onResult: ((Long) -> Unit)? = null) {
        viewModelScope.launch {
            val id = dao.insert(workout)
            onResult?.invoke(id)
        }
    }

    fun delete(workout: CompletedWorkout) {
        viewModelScope.launch {
            dao.softDelete(workout.id)
        }
    }
}
