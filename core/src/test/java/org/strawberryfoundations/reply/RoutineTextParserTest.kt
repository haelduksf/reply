package org.strawberryfoundations.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.strawberryfoundations.reply.core.RoutineTextParser
import org.strawberryfoundations.reply.room.entities.ExerciseGroup
import org.strawberryfoundations.reply.room.entities.ExerciseType

class RoutineTextParserTest {

    @Test
    fun parsesTitleAndInlineExercisesWithSetsWeightsAndRest() {
        val text = """
            Day One
            1. Bench Press 3x8 60kg
            2. Incline Dumbbell Press - 4x10 @ 22.5 kg (rest 120s)
            3. Lat Pulldown 3 sets 55kg 2m rest
            4. Squat 4x6 100lb
            5. Treadmill Run
        """.trimIndent()

        val parsed = RoutineTextParser.parse(text)

        assertEquals("Day One", parsed.title)
        assertEquals(5, parsed.exercises.size)

        assertEquals("Bench Press", parsed.exercises[0].name)
        assertEquals(3, parsed.exercises[0].targetSets)
        assertEquals(8, parsed.exercises[0].targetReps)
        assertEquals("8 reps", parsed.exercises[0].setTargetLabel)
        assertNull(parsed.exercises[0].setDurationSeconds)
        assertEquals(60.0, parsed.exercises[0].weight!!, 0.01)
        assertEquals("kg", parsed.exercises[0].weightUnit)
        assertEquals(90, parsed.exercises[0].restSeconds)
        assertEquals(ExerciseGroup.UPPER_BODY, parsed.exercises[0].group)
        assertEquals(ExerciseType.WEIGHT_REPS, parsed.exercises[0].exerciseType)

        assertEquals("Incline Dumbbell Press", parsed.exercises[1].name)
        assertEquals(4, parsed.exercises[1].targetSets)
        assertEquals(22.5, parsed.exercises[1].weight!!, 0.01)
        assertEquals(120, parsed.exercises[1].restSeconds)

        assertEquals("Lat Pulldown", parsed.exercises[2].name)
        assertEquals(3, parsed.exercises[2].targetSets)
        assertEquals(55.0, parsed.exercises[2].weight!!, 0.01)
        assertEquals(120, parsed.exercises[2].restSeconds)

        assertEquals("Squat", parsed.exercises[3].name)
        assertEquals(4, parsed.exercises[3].targetSets)
        assertEquals(100.0, parsed.exercises[3].weight!!, 0.01)
        assertEquals("lb", parsed.exercises[3].weightUnit)
        assertEquals(ExerciseGroup.LEGS, parsed.exercises[3].group)

        assertEquals("Treadmill Run", parsed.exercises[4].name)
        assertEquals(3, parsed.exercises[4].targetSets)
        assertNull(parsed.exercises[4].weight)
        assertEquals(ExerciseGroup.CARDIO, parsed.exercises[4].group)
        assertEquals(ExerciseType.CARDIO, parsed.exercises[4].exerciseType)
    }

    @Test
    fun parsesUnweightedAndTimeBasedSets() {
        val text = """
            Core Finisher
            crunch 3x25
            plank 3x60s
            side plank 2 x 45 sec rest 45s
            hollow hold 4 sets 1:30
        """.trimIndent()

        val parsed = RoutineTextParser.parse(text)

        assertEquals("Core Finisher", parsed.title)
        assertEquals(4, parsed.exercises.size)

        assertEquals("crunch", parsed.exercises[0].name)
        assertEquals(3, parsed.exercises[0].targetSets)
        assertEquals(25, parsed.exercises[0].targetReps)
        assertNull(parsed.exercises[0].setDurationSeconds)
        assertEquals(ExerciseType.BODYWEIGHT_REPS, parsed.exercises[0].exerciseType)

        assertEquals("plank", parsed.exercises[1].name)
        assertEquals(60, parsed.exercises[1].setDurationSeconds)
        assertEquals(ExerciseType.TIME_BASED, parsed.exercises[1].exerciseType)

        assertEquals("side plank", parsed.exercises[2].name)
        assertEquals(45, parsed.exercises[2].setDurationSeconds)
        assertEquals(45, parsed.exercises[2].restSeconds)

        assertEquals("hollow hold", parsed.exercises[3].name)
        assertEquals(4, parsed.exercises[3].targetSets)
        assertEquals(90, parsed.exercises[3].setDurationSeconds)
    }

    @Test
    fun parsesHevyStyleMultilineSets() {
        val text = """
            # Push Day
            Bench Press
            Set 1: 60kg x 8
            Set 2: 65kg x 8
            Set 3: 65kg x 6
            Triceps Pushdown
            Set 1: 25kg x 12
            Set 2: 25kg x 12
        """.trimIndent()

        val parsed = RoutineTextParser.parse(text)

        assertEquals("Push Day", parsed.title)
        assertEquals(2, parsed.exercises.size)
        assertEquals("Bench Press", parsed.exercises[0].name)
        assertEquals(3, parsed.exercises[0].targetSets)
        assertEquals(6, parsed.exercises[0].targetReps)
        assertEquals(65.0, parsed.exercises[0].weight!!, 0.01)

        assertEquals("Triceps Pushdown", parsed.exercises[1].name)
        assertEquals(2, parsed.exercises[1].targetSets)
        assertEquals(12, parsed.exercises[1].targetReps)
        assertEquals(25.0, parsed.exercises[1].weight!!, 0.01)
    }

    @Test
    fun parsesMultiLineTimedSets() {
        val text = """
            Workout: Mobility
            Dead Hang
            Set 1: 45s
            Set 2: 60s
        """.trimIndent()

        val parsed = RoutineTextParser.parse(text)
        assertEquals("Mobility", parsed.title)
        assertEquals(1, parsed.exercises.size)
        assertEquals(2, parsed.exercises[0].targetSets)
        assertEquals(60, parsed.exercises[0].setDurationSeconds)
        assertEquals(ExerciseType.TIME_BASED, parsed.exercises[0].exerciseType)
    }

    @Test
    fun classifiesStrengthRowsAsUpperBodyAndRowingAsCardio() {
        val text = """
            Pull Day
            Barbell Row 3x10 135lbs
            Seated Cable Row 3x12 90lb
            Rowing Machine 15m
        """.trimIndent()

        val parsed = RoutineTextParser.parse(text)
        assertEquals(3, parsed.exercises.size)

        assertEquals(ExerciseGroup.UPPER_BODY, parsed.exercises[0].group)
        assertEquals(ExerciseType.WEIGHT_REPS, parsed.exercises[0].exerciseType)
        assertEquals("lb", parsed.exercises[0].weightUnit)

        assertEquals(ExerciseGroup.UPPER_BODY, parsed.exercises[1].group)
        assertEquals(ExerciseType.WEIGHT_REPS, parsed.exercises[1].exerciseType)
        assertEquals("lb", parsed.exercises[1].weightUnit)

        assertEquals(ExerciseGroup.CARDIO, parsed.exercises[2].group)
        assertEquals(ExerciseType.CARDIO, parsed.exercises[2].exerciseType)
    }
}
