package de.emilyshub.learningcore.generator

import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.LearningRandom
import de.emilyshub.learningcore.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorFrameworkTest {

    private val dummyRule = object : GeneratorRule {
        override val id = "test.addition"
        override val category = GeneratorCategory.Physiology
        override val title = "Addition"
        override val subtitle = "a + b"
        override val demand = Demand.Easy
        override val source = "Testquelle"
        override val edition = "2026"
        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1",
                prompt = "Berechne 2 + 3",
                solutionSteps = "2 + 3 = 5",
                finalAnswer = "5",
            ),
        )

        override fun generate(random: LearningRandom): GeneratedTask {
            val a = random.nextInt(1, 20)
            val b = random.nextInt(1, 20)
            val sum = a + b
            return GeneratedTask(
                prompt = "Berechne $a + $b",
                inputSpec = GeneratorInputSpec.Number(label = "Summe", allowDecimal = false),
                expectedDisplay = "$sum",
                solutionSteps = "$a + $b = $sum",
                expectedNumber = sum.toDouble(),
                toleranceAbs = 0.0,
            )
        }

        override fun evaluate(task: GeneratedTask, input: GeneratorInput): EvaluationResult =
            GeneratorEvaluator.evaluateDefault(task, input)
    }

    @Test
    fun `first start begins with worked examples before the mini-series tasks`() {
        val session = MiniSeriesSession.start(
            rule = dummyRule,
            random = LearningRandom.seeded(42L),
            isFirstStart = true,
        )

        assertEquals(MiniSeriesPhase.WorkedExamples, session.phase)
        assertTrue(session.tasks.size in MiniSeriesSession.MIN_SERIES_SIZE..MiniSeriesSession.MAX_SERIES_SIZE)

        val started = session.acknowledgeExamples()
        assertEquals(MiniSeriesPhase.Task(0), started.phase)
    }

    @Test
    fun `repeat start skips worked examples and starts directly with task 0`() {
        val session = MiniSeriesSession.start(
            rule = dummyRule,
            random = LearningRandom.seeded(42L),
            isFirstStart = false,
        )

        assertEquals(MiniSeriesPhase.Task(0), session.phase)
    }

    @Test
    fun `seeded random produces identical mini-series across runs`() {
        val first = MiniSeriesSession.start(dummyRule, LearningRandom.seeded(123L), isFirstStart = false)
        val second = MiniSeriesSession.start(dummyRule, LearningRandom.seeded(123L), isFirstStart = false)

        assertEquals(first.tasks.map { it.prompt }, second.tasks.map { it.prompt })
        assertEquals(first.tasks.size, second.tasks.size)
    }

    @Test
    fun `completing a mini-series tracks score and suggests an FSRS rating`() {
        var session = MiniSeriesSession.start(
            rule = dummyRule,
            random = LearningRandom.seeded(7L),
            isFirstStart = false,
            seriesSize = 3,
        )
        assertEquals(3, session.tasks.size)

        // Answer all 3 tasks correctly.
        for (i in 0 until 3) {
            val expected = session.currentTask!!.expectedNumber!!.toInt().toString()
            session = session.submitAnswer(GeneratorInput(numberText = expected))
            assertTrue(session.currentResult!!.correct)
            session = session.nextTask()
        }

        val summary = session.phase as MiniSeriesPhase.Summary
        assertEquals(3, summary.correctCount)
        assertEquals(3, summary.totalCount)
        assertEquals(Rating.Good, summary.suggestedRating)
    }

    @Test
    fun `missing most tasks in a mini-series suggests Again`() {
        var session = MiniSeriesSession.start(
            rule = dummyRule,
            random = LearningRandom.seeded(9L),
            isFirstStart = false,
            seriesSize = 3,
        )

        session = session.submitAnswer(GeneratorInput(numberText = "9999")).nextTask()
        session = session.revealCurrent().nextTask()
        val expected = session.currentTask!!.expectedNumber!!.toInt().toString()
        session = session.submitAnswer(GeneratorInput(numberText = expected)).nextTask()

        val summary = session.phase as MiniSeriesPhase.Summary
        assertEquals(1, summary.correctCount)
        assertEquals(3, summary.totalCount)
        assertEquals(Rating.Again, summary.suggestedRating)
    }

    @Test
    fun `localized number parsing accepts German comma and Unicode minus`() {
        assertEquals(7.35, parseLocalizedNumber("7,35")!!, 1e-9)
        assertEquals(-90.5, parseLocalizedNumber("−90,5")!!, 1e-9)
        assertEquals(-61.5, parseLocalizedNumber(" -61.5 ")!!, 1e-9)
        assertNull(parseLocalizedNumber("abc"))
        assertNull(parseLocalizedNumber(""))
    }

    @Test
    fun `default evaluator checks absolute tolerance and sign`() {
        val task = GeneratedTask(
            prompt = "Test",
            inputSpec = GeneratorInputSpec.Number(label = "Wert", allowNegative = true),
            expectedDisplay = "-85,0 mV",
            solutionSteps = "...",
            expectedNumber = -85.0,
            toleranceAbs = 2.5,
        )

        assertTrue(GeneratorEvaluator.evaluateDefault(task, GeneratorInput(numberText = "-87,5")).correct)
        assertTrue(GeneratorEvaluator.evaluateDefault(task, GeneratorInput(numberText = "-82,5")).correct)
        assertFalse(GeneratorEvaluator.evaluateDefault(task, GeneratorInput(numberText = "-88,0")).correct)
        assertFalse(GeneratorEvaluator.evaluateDefault(task, GeneratorInput(numberText = "85,0")).correct)
    }
}
