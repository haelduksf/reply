package org.strawberryfoundations.wear.reply

import androidx.health.services.client.data.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.strawberryfoundations.reply.room.entities.ExerciseGroup
import org.strawberryfoundations.wear.reply.services.ExerciseTypeResolver

class ExerciseTypeResolverTest {

    @Test
    fun selectsWeightliftingForStrengthGroupsWhenSupported() {
        val supported = setOf(
            ExerciseType.WEIGHTLIFTING,
            ExerciseType.STRENGTH_TRAINING,
            ExerciseType.WORKOUT
        )
        assertEquals(
            ExerciseType.WEIGHTLIFTING,
            ExerciseTypeResolver.selectSupportedType(ExerciseGroup.UPPER_BODY, supported)
        )
        assertEquals(
            ExerciseType.WEIGHTLIFTING,
            ExerciseTypeResolver.selectSupportedType(ExerciseGroup.LEGS, supported)
        )
        assertEquals(
            ExerciseType.STRENGTH_TRAINING,
            ExerciseTypeResolver.selectSupportedType(ExerciseGroup.OTHER, supported)
        )
    }

    @Test
    fun fallsBackToStrengthTrainingOrWorkout() {
        assertEquals(
            ExerciseType.STRENGTH_TRAINING,
            ExerciseTypeResolver.selectSupportedType(
                ExerciseGroup.UPPER_BODY,
                setOf(ExerciseType.STRENGTH_TRAINING, ExerciseType.WORKOUT)
            )
        )
        assertEquals(
            ExerciseType.WORKOUT,
            ExerciseTypeResolver.selectSupportedType(
                ExerciseGroup.CARDIO,
                setOf(ExerciseType.WORKOUT)
            )
        )
        assertNull(
            ExerciseTypeResolver.selectSupportedType(
                ExerciseGroup.UPPER_BODY,
                setOf(ExerciseType.SWIMMING_POOL)
            )
        )
    }

    @Test
    fun selectsRunningForCardio() {
        assertEquals(
            ExerciseType.RUNNING,
            ExerciseTypeResolver.selectSupportedType(
                ExerciseGroup.CARDIO,
                setOf(ExerciseType.RUNNING, ExerciseType.WORKOUT)
            )
        )
    }
}
