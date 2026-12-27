package org.strawberryfoundations.reply.ui.composable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.strawberryfoundations.reply.R
import org.strawberryfoundations.reply.core.ParsedRoutineExercise
import org.strawberryfoundations.reply.core.RoutineTextParser
import org.strawberryfoundations.reply.room.AppDatabase
import org.strawberryfoundations.reply.room.entities.Exercise
import org.strawberryfoundations.reply.room.entities.WorkoutPlan
import org.strawberryfoundations.reply.room.entities.WorkoutPlanItem
import org.strawberryfoundations.reply.room.entities.WorkoutPlanJson
import org.strawberryfoundations.reply.room.entities.formatWeight
import org.strawberryfoundations.reply.room.entities.getExerciseGroupEmoji
import org.strawberryfoundations.reply.sync.AutoSyncManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteRoutineDialog(
    availableExercises: List<Exercise>,
    defaultColorHex: String,
    onImported: (WorkoutPlan) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fallbackTitle = stringResource(R.string.new_routine)

    var rawText by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }

    val parsed = remember(rawText, fallbackTitle) {
        RoutineTextParser.parse(rawText, fallbackTitle = fallbackTitle)
    }

    var customTitle by remember { mutableStateOf("") }
    val effectiveTitle = customTitle.trim().ifBlank { parsed.title }
    val canImport = parsed.exercises.isNotEmpty() && !isImporting

    Dialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.paste_routine),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(enabled = !isImporting, onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cancel)
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            enabled = canImport,
                            onClick = {
                                isImporting = true
                                scope.launch {
                                    val savedPlan = withContext(Dispatchers.IO) {
                                        importParsedRoutine(
                                            context = context,
                                            title = effectiveTitle,
                                            items = parsed.exercises,
                                            defaultColorHex = defaultColorHex
                                        )
                                    }
                                    isImporting = false
                                    onImported(savedPlan)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.paste_routine_import),
                                tint = if (canImport) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                }
                            )
                        }
                    }
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = rawText,
                            onValueChange = { rawText = it },
                            label = { Text(stringResource(R.string.paste_routine)) },
                            placeholder = { Text(stringResource(R.string.paste_routine_hint)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            shape = RoundedCornerShape(14.dp),
                            maxLines = 10
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it },
                            label = { Text(stringResource(R.string.routine_name)) },
                            placeholder = { Text(parsed.title) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.paste_routine_preview,
                                    effectiveTitle,
                                    parsed.exercises.size
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (parsed.exercises.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.paste_routine_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = parsed.exercises,
                            key = { index, item -> "${index}_${item.name}" }
                        ) { _, item ->
                            val alreadyExists = remember(item.name, availableExercises) {
                                val key = item.name.trim().lowercase()
                                availableExercises.any { it.name.trim().lowercase() == key }
                            }
                            ParsedRoutineExerciseRow(
                                item = item,
                                alreadyExists = alreadyExists
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            enabled = canImport,
                            onClick = {
                                isImporting = true
                                scope.launch {
                                    val savedPlan = withContext(Dispatchers.IO) {
                                        importParsedRoutine(
                                            context = context,
                                            title = effectiveTitle,
                                            items = parsed.exercises,
                                            defaultColorHex = defaultColorHex
                                        )
                                    }
                                    isImporting = false
                                    onImported(savedPlan)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(stringResource(R.string.paste_routine_import))
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

private suspend fun importParsedRoutine(
    context: android.content.Context,
    title: String,
    items: List<ParsedRoutineExercise>,
    defaultColorHex: String
): WorkoutPlan {
    val db = AppDatabase.getInstance(context)
    val exerciseDao = db.trainingDao()
    val planDao = db.workoutPlanDao()
    val existingByName = exerciseDao.getAllIncludingArchivedOnce()
        .associateBy { it.name.trim().lowercase() }
        .toMutableMap()
    val now = System.currentTimeMillis()
    val planItems = mutableListOf<WorkoutPlanItem>()

    for (item in items) {
        val key = item.name.trim().lowercase()
        val matched = existingByName[key]
        val exercise = if (matched != null) {
            if (matched.archived) {
                exerciseDao.setArchived(matched.id, false, now)
            }
            matched
        } else {
            val created = Exercise(
                name = item.name.trim(),
                weight = item.weight,
                weightUnit = item.weightUnit,
                setDurationSeconds = item.setDurationSeconds,
                group = item.group,
                exerciseType = item.exerciseType,
                color = defaultColorHex,
                createdAt = now,
                updatedAt = now
            )
            val insertedId = exerciseDao.insert(created)
            val withId = created.copy(id = insertedId)
            existingByName[key] = withId
            withId
        }

        planItems += WorkoutPlanItem(
            exerciseSyncId = exercise.syncId,
            exerciseId = exercise.id,
            targetSets = item.targetSets,
            targetReps = item.targetReps,
            restSeconds = item.restSeconds,
            setDurationSeconds = item.setDurationSeconds
        )
    }

    val plan = WorkoutPlan(
        name = title,
        color = defaultColorHex,
        itemsJson = WorkoutPlanJson.encode(planItems),
        createdAt = now,
        updatedAt = now
    )
    val planId = planDao.insert(plan)
    AutoSyncManager.scheduleSync(context.applicationContext)
    return plan.copy(id = planId)
}

@Composable
private fun ParsedRoutineExerciseRow(
    item: ParsedRoutineExercise,
    alreadyExists: Boolean
) {
    val targetText = item.setTargetLabel ?: "${item.targetReps} reps"
    val details = buildList {
        add("${item.targetSets} × $targetText")
        item.weight?.let { add(formatWeight(it, item.weightUnit)) }
        add("Rest ${item.restSeconds}s")
    }.joinToString(" · ")

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = getExerciseGroupEmoji(item.group))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!alreadyExists) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
