package org.strawberryfoundations.wear.reply.ui.composable

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureAction
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureClickIndicator
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureClickIndicatorState
import androidx.wear.compose.material3.onehandedgesture.oneHandedGesture
import androidx.wear.compose.material3.onehandedgesture.rememberOneHandedGestureConfiguration
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import kotlinx.coroutines.launch
import org.strawberryfoundations.material.symbols.MaterialSymbols
import org.strawberryfoundations.material.symbols.default.Check
import org.strawberryfoundations.reply.room.entities.SetType
import org.strawberryfoundations.reply.room.entities.getSetTypeStringResource
import org.strawberryfoundations.wear.reply.R
import org.strawberryfoundations.wear.reply.ui.theme.AppColors
import org.strawberryfoundations.wear.reply.ui.theme.AppTheme

@Composable
fun RepsInputDialog(
    initialReps: Int = 10,
    initialSetType: SetType = SetType.WORKING,
    title: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Int, SetType) -> Unit,
    useHapticFeedback: Boolean = true
) {
    var isVisible by remember { mutableStateOf(true) }

    Dialog(
        visible = isVisible,
        onDismissRequest = {
            isVisible = false
            onDismiss()
        }
    ) {
        RepsInputDialogContent(
            initialReps = initialReps,
            initialSetType = initialSetType,
            title = title,
            useHapticFeedback = useHapticFeedback,
            onConfirm = { reps, setType ->
                isVisible = false
                onConfirm(reps, setType)
            }
        )
    }
}

@Composable
private fun RepsInputDialogContent(
    initialReps: Int = 10,
    initialSetType: SetType = SetType.WORKING,
    title: String? = null,
    useHapticFeedback: Boolean = true,
    onConfirm: (Int, SetType) -> Unit
) {
    var reps by remember(initialReps) { mutableIntStateOf(initialReps.coerceAtLeast(1)) }
    var setType by remember(initialSetType) { mutableStateOf(initialSetType) }
    var rotaryAccumulator by remember { mutableFloatStateOf(0f) }
    val focusRequester = remember { FocusRequester() }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: IllegalStateException) {
            // Ignore focus request failure before hierarchy attachment
        }
    }

    ScreenScaffold(
        modifier = Modifier
            .onRotaryScrollEvent { event ->
                rotaryAccumulator += event.verticalScrollPixels
                val threshold = 48f
                var changed = false
                while (rotaryAccumulator >= threshold) {
                    rotaryAccumulator -= threshold
                    reps = (reps + 1).coerceAtMost(999)
                    changed = true
                }
                while (rotaryAccumulator <= -threshold) {
                    rotaryAccumulator += threshold
                    if (reps > 1) {
                        reps -= 1
                        changed = true
                    }
                }
                if (changed && useHapticFeedback) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                true
            }
            .focusRequester(focusRequester)
            .focusable()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = 18.dp,
                        bottom = 58.dp,
                        start = 12.dp,
                        end = 12.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                Text(
                    text = title ?: stringResource(R.string.enter_reps),
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                // Reps picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            if (reps > 1) {
                                reps--
                                if (useHapticFeedback) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        enabled = reps > 1,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "-",
                            tint = if (reps > 1) {
                                AppColors.Negative
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Text(
                        text = reps.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.widthIn(min = 52.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FilledTonalIconButton(
                        onClick = {
                            reps = (reps + 1).coerceAtMost(999)
                            if (useHapticFeedback) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "+",
                            tint = AppColors.Positive,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Compact single row: -5 | Set type | +5 so everything fits on small round watches
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RepsStepPill(
                        label = "-5",
                        enabled = reps > 1,
                        onClick = {
                            val next = (reps - 5).coerceAtLeast(1)
                            if (next != reps) {
                                reps = next
                                if (useHapticFeedback) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    )
                    Box(
                        modifier = Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = LocalIndication.current,
                                onClick = {
                                    if (useHapticFeedback) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    val types = SetType.entries
                                    setType = types[(types.indexOf(setType) + 1) % types.size]
                                }
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = getSetTypeStringResource(setType),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    RepsStepPill(
                        label = "+5",
                        onClick = {
                            reps = (reps + 5).coerceAtMost(999)
                            if (useHapticFeedback) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                }
            }

            val confirmScope = rememberCoroutineScope()
            val confirmInteractionSource = remember { MutableInteractionSource() }
            val confirmGestureConfig = rememberOneHandedGestureConfiguration(
                action = OneHandedGestureAction.Primary,
                gestureId = "reps_dialog_confirm"
            )
            val confirmIndicatorState = remember { OneHandedGestureClickIndicatorState() }
            var showConfirmHint by remember { mutableStateOf(true) }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                showConfirmHint = true
            }
            val confirmLabel = stringResource(R.string.confirm)
            EdgeButton(
                onClick = {
                    if (useHapticFeedback) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    }
                    onConfirm(reps, setType)
                },
                interactionSource = confirmInteractionSource,
                buttonSize = EdgeButtonSize.Small,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .oneHandedGesture(
                        gestureConfiguration = confirmGestureConfig,
                        onGestureLabel = confirmLabel,
                        interactionSource = confirmInteractionSource,
                        onGestureAvailable = {
                            if (showConfirmHint) {
                                confirmScope.launch { confirmIndicatorState.showIndicator() }
                                showConfirmHint = false
                            }
                        },
                        onGesture = {
                            onConfirm(reps, setType)
                        }
                    )
            ) {
                OneHandedGestureClickIndicator(confirmGestureConfig, confirmIndicatorState) {
                    Icon(
                        imageVector = MaterialSymbols.Default.Check,
                        contentDescription = confirmLabel
                    )
                }
            }
        }
    }
}

@Composable
private fun RepsStepPill(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bgColor = if (enabled) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
    }
    val textColor = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }

    Box(
        modifier = Modifier
            .height(26.dp)
            .widthIn(min = 44.dp)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

@WearPreviewDevices
@Composable
private fun RepsInputDialogPreview() {
    AppTheme {
        RepsInputDialogContent(
            initialReps = 10,
            onConfirm = { _, _ -> }
        )
    }
}
