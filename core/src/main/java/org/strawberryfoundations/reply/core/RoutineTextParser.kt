package org.strawberryfoundations.reply.core

import org.strawberryfoundations.reply.room.entities.ExerciseGroup
import org.strawberryfoundations.reply.room.entities.ExerciseType

data class ParsedRoutineExercise(
    val name: String,
    val group: ExerciseGroup,
    val exerciseType: ExerciseType = ExerciseType.WEIGHT_REPS,
    val targetSets: Int = 3,
    val targetReps: Int = 10,
    val weight: Double? = null,
    val weightUnit: String = "kg",
    val restSeconds: Int = 90,
    val setTargetLabel: String? = null,
    val setDurationSeconds: Int? = null
)

data class ParsedRoutine(
    val title: String,
    val exercises: List<ParsedRoutineExercise>
)

/**
 * Parses pasted workout routine text into a [ParsedRoutine] title and ordered exercises.
 *
 * Supports inline rep sets (`3x8 60kg`), unweighted rep sets (`crunch 3x25`), time-based sets
 * (`plank 3x60s`, `4 sets 1:30`), explicit rest cues (`rest 120s`, `2m rest`), and multi-line
 * Hevy-style `Set N:` logs while inferring each exercise's [ExerciseGroup] and [ExerciseType].
 */
object RoutineTextParser {

    private val bulletPrefixRegex = Regex("""^([-•*]|\d+[.)])\s+""")
    private val restPrefixRegex = Regex(
        """\brest\b\s*[:=]?\s*(\d+)\s*(seconds|secs|sec|s|minutes|mins|min|m)?""",
        RegexOption.IGNORE_CASE
    )
    private val restSuffixRegex = Regex(
        """\b(\d+)\s*(seconds|secs|sec|s|minutes|mins|min|m)\s*rest\b""",
        RegexOption.IGNORE_CASE
    )
    private val weightWithUnitRegex = Regex(
        """(?:@\s*)?(\d+(?:\.\d+)?)\s*(kgs|kg|lbs|lb)\b""",
        RegexOption.IGNORE_CASE
    )
    private val atWeightRegex = Regex("""@\s*(\d+(?:\.\d+)?)\b""")
    private val setsTimeRegex = Regex(
        """\b(\d+)\s*[x×]\s*(\d+:\d+|\d+\s*(?:seconds|secs|sec|s|minutes|mins|min|m))\b""",
        RegexOption.IGNORE_CASE
    )
    private val setsRepsRegex = Regex("""\b(\d+)\s*[x×]\s*(\d+)\b""", RegexOption.IGNORE_CASE)
    private val setsCountRegex = Regex("""\b(\d+)\s*sets?\b""", RegexOption.IGNORE_CASE)
    private val standaloneDurationRegex = Regex(
        """\b(\d+:\d+|\d+\s*(?:seconds|secs|sec|s|minutes|mins|min|m))\b""",
        RegexOption.IGNORE_CASE
    )
    private val setLineRegex = Regex("""^(set\s*\d+|warm\s*up\s*\d*|#\d+)\s*[:\-]\s*(.*)""", RegexOption.IGNORE_CASE)
    private val numericSetLineRegex = Regex("""^\d+(\.\d+)?\s*(kg|kgs|lb|lbs)?\s*[x×]\s*\d+.*""", RegexOption.IGNORE_CASE)
    private val setLineRepsRegex = Regex("""[x×]\s*(\d+)\b""")
    private val emptyParensRegex = Regex("""\(\s*\)|\[\s*]""")
    private val multiSpaceRegex = Regex("""\s{2,}""")
    private val titleKeywordRegex = Regex(
        """^(day\s+\w+|push|pull|legs|upper|lower|full\s*body|workout|routine|week\s+\d+)\b.*""",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawText: String, fallbackTitle: String = "New Routine"): ParsedRoutine {
        val nonBlankLines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (nonBlankLines.isEmpty()) {
            return ParsedRoutine(title = fallbackTitle, exercises = emptyList())
        }

        val firstLine = nonBlankLines.first()
        val firstIsExplicitHeader = firstLine.startsWith("#") ||
            firstLine.endsWith(":") ||
            firstLine.startsWith("workout:", ignoreCase = true) ||
            firstLine.startsWith("routine:", ignoreCase = true)

        val firstHasMetrics = hasInlineMetrics(firstLine)
        val firstIsBulleted = bulletPrefixRegex.containsMatchIn(firstLine)
        val restHaveMetrics = nonBlankLines.drop(1).any {
            hasInlineMetrics(it) || setLineRegex.matches(it) || numericSetLineRegex.matches(it)
        }
        val firstLooksLikeTitle = !firstIsBulleted && !firstHasMetrics && (
            firstIsExplicitHeader ||
                (nonBlankLines.size > 1 && (titleKeywordRegex.matches(firstLine) || restHaveMetrics))
            )

        val detectedTitle = if (firstLooksLikeTitle) {
            firstLine
                .removePrefix("#").trim()
                .replace(Regex("""^(workout|routine)\s*:\s*""", RegexOption.IGNORE_CASE), "")
                .trimEnd(':')
                .trim()
                .ifBlank { fallbackTitle }
        } else {
            fallbackTitle
        }

        val exerciseLines = if (firstLooksLikeTitle) nonBlankLines.drop(1) else nonBlankLines
        val result = mutableListOf<ParsedRoutineExercise>()
        var currentSetCountForLast = 0

        for (line in exerciseLines) {
            val setMatch = setLineRegex.matchEntire(line)
            if (setMatch != null || numericSetLineRegex.matches(line)) {
                if (result.isNotEmpty()) {
                    val last = result.last()
                    currentSetCountForLast++
                    val weightMatch = weightWithUnitRegex.find(line)
                    val parsedWeight = weightMatch?.groupValues?.get(1)?.toDoubleOrNull()
                    val parsedUnit = weightMatch?.groupValues?.get(2)?.lowercase()?.let {
                        if (it.startsWith("lb")) "lb" else "kg"
                    }
                    val durationMatch = standaloneDurationRegex.find(line)
                    val durationToken = durationMatch?.groupValues?.get(1)?.replace(" ", "")
                    val durationSecs = durationToken?.let { parseDurationToSeconds(it) } ?: last.setDurationSeconds
                    val repsMatch = setLineRepsRegex.find(line)
                    val parsedReps = if (durationToken == null) {
                        repsMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 500)
                    } else null
                    val finalWeight = parsedWeight ?: last.weight
                    val finalType = inferExerciseType(last.group, finalWeight, durationSecs)
                    result[result.lastIndex] = last.copy(
                        targetSets = currentSetCountForLast.coerceAtLeast(1),
                        targetReps = parsedReps ?: last.targetReps,
                        weight = finalWeight,
                        weightUnit = parsedUnit ?: last.weightUnit,
                        setTargetLabel = durationToken ?: last.setTargetLabel,
                        setDurationSeconds = durationSecs,
                        exerciseType = finalType
                    )
                }
                continue
            }

            val parsed = parseExerciseLine(line) ?: continue
            result += parsed
            currentSetCountForLast = 0
        }

        return ParsedRoutine(title = detectedTitle, exercises = result)
    }

    private fun hasInlineMetrics(line: String): Boolean {
        return restPrefixRegex.containsMatchIn(line) ||
            restSuffixRegex.containsMatchIn(line) ||
            weightWithUnitRegex.containsMatchIn(line) ||
            setsTimeRegex.containsMatchIn(line) ||
            setsRepsRegex.containsMatchIn(line) ||
            setsCountRegex.containsMatchIn(line) ||
            standaloneDurationRegex.containsMatchIn(line) ||
            atWeightRegex.containsMatchIn(line)
    }

    private fun parseExerciseLine(rawLine: String): ParsedRoutineExercise? {
        var working = bulletPrefixRegex.replace(rawLine.trim(), "").trim()
        if (working.isBlank()) return null

        var restSeconds = 90
        val restMatch = restPrefixRegex.find(working) ?: restSuffixRegex.find(working)
        restMatch?.let { match ->
            val num = match.groupValues[1].toIntOrNull()
            val unitStr = match.groupValues[2].lowercase()
            if (num != null) {
                restSeconds = if (unitStr.startsWith("m")) (num * 60) else num
            }
            working = working.removeRange(match.range)
        }

        var weight: Double? = null
        var weightUnit = "kg"
        weightWithUnitRegex.find(working)?.let { match ->
            weight = match.groupValues[1].toDoubleOrNull()
            weightUnit = if (match.groupValues[2].lowercase().startsWith("lb")) "lb" else "kg"
            working = working.removeRange(match.range)
        }

        var targetSets = 3
        var targetReps = 10
        var setTargetLabel: String? = null
        var setDurationSeconds: Int? = null

        val setsTimeMatch = setsTimeRegex.find(working)
        if (setsTimeMatch != null) {
            targetSets = setsTimeMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 20) ?: 3
            val token = setsTimeMatch.groupValues[2].replace(" ", "")
            setTargetLabel = token
            setDurationSeconds = parseDurationToSeconds(token)
            working = working.removeRange(setsTimeMatch.range)
        } else {
            val setsRepsMatch = setsRepsRegex.find(working)
            if (setsRepsMatch != null) {
                targetSets = setsRepsMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 20) ?: 3
                targetReps = setsRepsMatch.groupValues[2].toIntOrNull()?.coerceIn(1, 500) ?: 10
                setTargetLabel = "$targetReps reps"
                working = working.removeRange(setsRepsMatch.range)
            } else {
                setsCountRegex.find(working)?.let { match ->
                    targetSets = match.groupValues[1].toIntOrNull()?.coerceIn(1, 20) ?: 3
                    working = working.removeRange(match.range)
                }
            }
        }

        if (setTargetLabel == null) {
            standaloneDurationRegex.find(working)?.let { match ->
                val token = match.groupValues[1].replace(" ", "")
                setTargetLabel = token
                setDurationSeconds = parseDurationToSeconds(token)
                working = working.removeRange(match.range)
            }
        }

        if (weight == null) {
            atWeightRegex.find(working)?.let { match ->
                weight = match.groupValues[1].toDoubleOrNull()
                working = working.removeRange(match.range)
            }
        }

        var cleanedName = working
        do {
            val before = cleanedName
            cleanedName = emptyParensRegex.replace(cleanedName, "")
            cleanedName = cleanedName.trim(' ', '-', '–', '—', ':', ',', '@', '/')
            cleanedName = multiSpaceRegex.replace(cleanedName, " ")
        } while (cleanedName != before)

        if (cleanedName.length < 2) return null

        val group = guessGroupFromName(cleanedName)
        return ParsedRoutineExercise(
            name = cleanedName,
            group = group,
            exerciseType = inferExerciseType(group, weight, setDurationSeconds),
            targetSets = targetSets,
            targetReps = targetReps,
            weight = weight,
            weightUnit = weightUnit,
            restSeconds = restSeconds.coerceIn(0, 600),
            setTargetLabel = setTargetLabel,
            setDurationSeconds = setDurationSeconds
        )
    }

    fun inferExerciseType(
        group: ExerciseGroup,
        weight: Double?,
        setDurationSeconds: Int?
    ): ExerciseType = when {
        group == ExerciseGroup.CARDIO -> ExerciseType.CARDIO
        setDurationSeconds != null && setDurationSeconds > 0 -> ExerciseType.TIME_BASED
        weight != null && weight > 0.0 -> ExerciseType.WEIGHT_REPS
        else -> ExerciseType.BODYWEIGHT_REPS
    }

    fun parseDurationToSeconds(token: String): Int? {
        val cleaned = token.trim().lowercase().replace(" ", "")
        if (":" in cleaned) {
            val parts = cleaned.split(":")
            if (parts.size == 2) {
                val mins = parts[0].toIntOrNull()
                val secs = parts[1].toIntOrNull()
                if (mins != null && secs != null) {
                    return (mins * 60 + secs).takeIf { it > 0 }
                }
            }
            return null
        }
        val match = Regex("""^(\d+)(seconds|secs|sec|s|minutes|mins|min|m)$""").matchEntire(cleaned) ?: return null
        val value = match.groupValues[1].toIntOrNull() ?: return null
        val unit = match.groupValues[2]
        val seconds = if (unit.startsWith("m")) value * 60 else value
        return seconds.takeIf { it > 0 }
    }

    fun guessGroupFromName(name: String): ExerciseGroup {
        val lower = name.lowercase()
        val legsRegex = Regex("""\b(squats?|legs?|lunges?|calf|calves|hamstrings?|quads?|glutes?|rdl|hip thrust|deadlifts?)\b""")
        val cardioRegex = Regex("""\b(run|running|cardio|bike|biking|cycling|rowing|rower|row\s*machine|treadmill|elliptical|swim|swimming|walk|walking|stair\s*climber|jump\s*rope)\b""")
        val coreRegex = Regex("""\b(planks?|crunch|crunches|sit-?ups?|core|abs?|ab\s*wheel|russian\s*twist|hollow\s*hold)\b""")
        return when {
            legsRegex.containsMatchIn(lower) -> ExerciseGroup.LEGS
            cardioRegex.containsMatchIn(lower) -> ExerciseGroup.CARDIO
            coreRegex.containsMatchIn(lower) -> ExerciseGroup.OTHER
            else -> ExerciseGroup.UPPER_BODY
        }
    }
}
