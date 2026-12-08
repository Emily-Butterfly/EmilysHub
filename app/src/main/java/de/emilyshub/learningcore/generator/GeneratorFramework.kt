package de.emilyshub.learningcore.generator

import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.LearningRandom
import de.emilyshub.learningcore.Rating
import java.util.Locale
import kotlin.math.abs

/**
 * High-level grouping for rule-based exercise generators in **Lernen** and **Sprachen** (#208, #209, #210).
 */
enum class GeneratorCategory(val id: String, val label: String) {
    Physiology("physiology", "Physiologie"),
    Emergency("emergency", "Notfallmedizin"),
}

/**
 * A deterministic worked example shown on the very first start of a generator rule level
 * (Worked-Example effect; #194, #208).
 */
data class WorkedExample(
    val title: String,
    val prompt: String,
    val solutionSteps: String,
    val finalAnswer: String,
)

/**
 * Declares what input controls the UI renders for a [GeneratedTask].
 * Designed generically so #208 (Physiology/Emergency), #209 (Pharmacology INN/ATC),
 * and #210 (Arabic verbs/numbers) all share one UI renderer.
 */
sealed interface GeneratorInputSpec {
    data class Number(
        val label: String,
        val unit: String = "",
        val allowNegative: Boolean = false,
        val allowDecimal: Boolean = true,
    ) : GeneratorInputSpec

    data class NumberAndChoice(
        val numberLabel: String,
        val unit: String = "",
        val allowNegative: Boolean = false,
        val allowDecimal: Boolean = true,
        val choiceLabel: String,
        val choices: List<String>,
    ) : GeneratorInputSpec

    data class Choice(
        val label: String,
        val choices: List<String>,
    ) : GeneratorInputSpec

    data class Text(
        val label: String,
        val placeholder: String = "",
    ) : GeneratorInputSpec
}

/** User input submitted for a [GeneratedTask]. */
data class GeneratorInput(
    val numberText: String = "",
    val selectedChoice: String? = null,
    val text: String = "",
)

/**
 * A single transient task produced on the fly by a [GeneratorRule].
 * Never persisted to disk or SQLite (0 bytes of stored task instances).
 */
data class GeneratedTask(
    val prompt: String,
    val inputSpec: GeneratorInputSpec,
    val expectedDisplay: String,
    val solutionSteps: String,
    val caveat: String? = null,
    val expectedNumber: Double? = null,
    val expectedChoice: String? = null,
    val expectedText: String? = null,
    val toleranceAbs: Double = 0.0,
)

/** Result of evaluating a [GeneratorInput] against a [GeneratedTask]. */
data class EvaluationResult(
    val correct: Boolean,
    val numberCorrect: Boolean? = null,
    val choiceCorrect: Boolean? = null,
    val parsedNumber: Double? = null,
    val expectedDisplay: String,
    val solutionSteps: String,
    val caveat: String? = null,
)

/**
 * A single rule level of a generator, scheduled as its own **Teilfrage** in FSRS-6 (#194, #208).
 * All task generation is deterministic given [LearningRandom].
 */
interface GeneratorRule {
    val id: String
    val category: GeneratorCategory
    val title: String
    val subtitle: String
    val demand: Demand
    val source: String
    val edition: String
    val workedExamples: List<WorkedExample>

    fun generate(random: LearningRandom): GeneratedTask

    fun evaluate(task: GeneratedTask, input: GeneratorInput): EvaluationResult =
        GeneratorEvaluator.evaluateDefault(task, input)
}

/**
 * Parses a decimal number written with either German comma `,` or dot `.` and ASCII or Unicode minus (`−`, `–`).
 */
fun parseLocalizedNumber(raw: String): Double? {
    val normalized = raw
        .trim()
        .replace('−', '-')
        .replace('–', '-')
        .replace(',', '.')
        .replace(" ", "")
    if (normalized.isEmpty()) return null
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
}

/** Formats [value] with [decimals] decimal places using German decimal comma for display. */
fun formatDe(value: Double, decimals: Int = 1): String =
    String.format(Locale.GERMAN, "%.${decimals}f", value)

/** Default evaluation helpers shared across [GeneratorRule] implementations. */
object GeneratorEvaluator {
    private const val EXACT_EPSILON = 1e-6

    fun evaluateDefault(task: GeneratedTask, input: GeneratorInput): EvaluationResult {
        val parsed = if (task.expectedNumber != null) parseLocalizedNumber(input.numberText) else null
        val numberOk = task.expectedNumber?.let { expected ->
            if (parsed == null) {
                false
            } else {
                val allowed = if (task.toleranceAbs <= 0.0) EXACT_EPSILON else task.toleranceAbs + EXACT_EPSILON
                abs(parsed - expected) <= allowed
            }
        }
        val choiceOk = task.expectedChoice?.let { expected ->
            input.selectedChoice != null && input.selectedChoice.trim().equals(expected.trim(), ignoreCase = true)
        }
        val textOk = task.expectedText?.let { expected ->
            input.text.trim().equals(expected.trim(), ignoreCase = true)
        }
        val checks = listOfNotNull(numberOk, choiceOk, textOk)
        val overall = checks.isNotEmpty() && checks.all { it }
        return EvaluationResult(
            correct = overall,
            numberCorrect = numberOk,
            choiceCorrect = choiceOk,
            parsedNumber = parsed,
            expectedDisplay = task.expectedDisplay,
            solutionSteps = task.solutionSteps,
            caveat = task.caveat,
        )
    }
}

/** Phase of a [MiniSeriesSession] for one due occurrence of a [GeneratorRule]. */
sealed interface MiniSeriesPhase {
    data object WorkedExamples : MiniSeriesPhase
    data class Task(val index: Int) : MiniSeriesPhase
    data class Summary(
        val correctCount: Int,
        val totalCount: Int,
        val suggestedRating: Rating,
    ) : MiniSeriesPhase
}

/**
 * Pure state machine for one due occurrence of a [GeneratorRule]:
 * - Shows 1–2 [WorkedExample]s on very first start (`isFirstStart == true`).
 * - Asks a mini-series of 3–5 freshly generated random tasks.
 * - Produces a [MiniSeriesPhase.Summary] with a suggested FSRS [Rating] (user still chooses manually).
 */
data class MiniSeriesSession(
    val rule: GeneratorRule,
    val tasks: List<GeneratedTask>,
    val phase: MiniSeriesPhase,
    val results: Map<Int, EvaluationResult> = emptyMap(),
) {
    val currentTask: GeneratedTask?
        get() = (phase as? MiniSeriesPhase.Task)?.let { tasks.getOrNull(it.index) }

    val currentResult: EvaluationResult?
        get() = (phase as? MiniSeriesPhase.Task)?.let { results[it.index] }

    fun acknowledgeExamples(): MiniSeriesSession {
        if (phase != MiniSeriesPhase.WorkedExamples) return this
        return copy(phase = MiniSeriesPhase.Task(0))
    }

    fun submitAnswer(input: GeneratorInput): MiniSeriesSession {
        val taskPhase = phase as? MiniSeriesPhase.Task ?: return this
        val task = tasks.getOrNull(taskPhase.index) ?: return this
        val result = rule.evaluate(task, input)
        return copy(results = results + (taskPhase.index to result))
    }

    fun revealCurrent(): MiniSeriesSession {
        val taskPhase = phase as? MiniSeriesPhase.Task ?: return this
        val task = tasks.getOrNull(taskPhase.index) ?: return this
        val result = EvaluationResult(
            correct = false,
            numberCorrect = if (task.expectedNumber != null) false else null,
            choiceCorrect = if (task.expectedChoice != null) false else null,
            expectedDisplay = task.expectedDisplay,
            solutionSteps = task.solutionSteps,
            caveat = task.caveat,
        )
        return copy(results = results + (taskPhase.index to result))
    }

    fun nextTask(): MiniSeriesSession {
        val taskPhase = phase as? MiniSeriesPhase.Task ?: return this
        val nextIndex = taskPhase.index + 1
        return if (nextIndex < tasks.size) {
            copy(phase = MiniSeriesPhase.Task(nextIndex))
        } else {
            val correctCount = results.values.count { it.correct }
            val totalCount = tasks.size
            copy(
                phase = MiniSeriesPhase.Summary(
                    correctCount = correctCount,
                    totalCount = totalCount,
                    suggestedRating = suggestRating(correctCount, totalCount),
                ),
            )
        }
    }

    companion object {
        const val MIN_SERIES_SIZE = 3
        const val MAX_SERIES_SIZE = 5
        private const val MAX_DEDUP_ATTEMPTS = 8

        fun start(
            rule: GeneratorRule,
            random: LearningRandom,
            isFirstStart: Boolean,
            seriesSize: Int = random.nextInt(MIN_SERIES_SIZE, MAX_SERIES_SIZE + 1),
        ): MiniSeriesSession {
            val count = seriesSize.coerceIn(MIN_SERIES_SIZE, MAX_SERIES_SIZE)
            val generated = mutableListOf<GeneratedTask>()
            val seenPrompts = mutableSetOf<String>()
            repeat(count) {
                var candidate = rule.generate(random)
                var attempts = 1
                while (candidate.prompt in seenPrompts && attempts < MAX_DEDUP_ATTEMPTS) {
                    candidate = rule.generate(random)
                    attempts++
                }
                seenPrompts += candidate.prompt
                generated += candidate
            }
            val initialPhase = if (isFirstStart && rule.workedExamples.isNotEmpty()) {
                MiniSeriesPhase.WorkedExamples
            } else {
                MiniSeriesPhase.Task(0)
            }
            return MiniSeriesSession(
                rule = rule,
                tasks = generated,
                phase = initialPhase,
            )
        }

        internal fun suggestRating(correctCount: Int, totalCount: Int): Rating {
            if (totalCount <= 0) return Rating.Good
            val ratio = correctCount.toDouble() / totalCount.toDouble()
            return when {
                correctCount == totalCount -> Rating.Good
                ratio >= 0.6 -> Rating.Hard
                else -> Rating.Again
            }
        }
    }
}

/**
 * Central registry of built-in [GeneratorRule]s, extensible by future slices (#209, #210).
 */
object GeneratorRegistry {
    val all: List<GeneratorRule> by lazy {
        PhysiologyGenerators.all + EmergencyGenerators.all
    }

    private val byIdMap: Map<String, GeneratorRule> by lazy {
        all.associateBy { it.id }
    }

    fun byId(id: String): GeneratorRule? = byIdMap[id]

    fun byCategory(category: GeneratorCategory): List<GeneratorRule> =
        all.filter { it.category == category }
}
