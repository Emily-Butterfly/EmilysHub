package de.emilyshub.learningcore.generator

import de.emilyshub.learningcore.LearningRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM reference tests for all Emergency score generators (#208):
 * GCS (exact sum & classification), Wallace Rule of Nines (exact KOF %),
 * Shock Index (±0.05 + betablocker caveat), Wells-Score TVT (exact),
 * and visible source (`quelle`) & edition (`stand`) metadata.
 */
class EmergencyGeneratorsTest {

    @Test
    fun `every emergency generator carries non-blank source and edition metadata and worked examples`() {
        assertEquals(4, EmergencyGenerators.all.size)
        for (rule in EmergencyGenerators.all) {
            assertEquals(GeneratorCategory.Emergency, rule.category)
            assertTrue("Missing source on ${rule.id}", rule.source.isNotBlank())
            assertTrue("Missing edition on ${rule.id}", rule.edition.isNotBlank())
            assertTrue("Expected 1-2 worked examples on ${rule.id}", rule.workedExamples.size in 1..2)
        }
    }

    @Test
    fun `Glasgow Coma Scale verifies exact sum and SHT classification`() {
        val rule = EmergencyGenerators.Gcs

        // Reference: E2 (Schmerzreiz) + V2 (Unverständliche Laute) + M4 (Ungezielte Schmerzabwehr) = 8 -> Schweres SHT
        val severe = rule.taskFor(eyePoints = 2, verbalPoints = 2, motorPoints = 4)
        assertEquals(8.0, severe.expectedNumber!!, 1e-9)
        assertEquals("Schweres SHT (3–8)", severe.expectedChoice)
        assertTrue(rule.evaluate(severe, GeneratorInput(numberText = "8", selectedChoice = "Schweres SHT (3–8)")).correct)
        // Off by 1 -> wrong (must be exact!)
        assertFalse(rule.evaluate(severe, GeneratorInput(numberText = "9", selectedChoice = "Schweres SHT (3–8)")).correct)
        // Wrong classification -> wrong
        assertFalse(rule.evaluate(severe, GeneratorInput(numberText = "8", selectedChoice = "Mittelschweres SHT (9–12)")).correct)

        // Reference: E3 + V4 + M5 = 12 -> Mittelschweres SHT
        val moderate = rule.taskFor(eyePoints = 3, verbalPoints = 4, motorPoints = 5)
        assertEquals(12.0, moderate.expectedNumber!!, 1e-9)
        assertEquals("Mittelschweres SHT (9–12)", moderate.expectedChoice)

        // Reference: E4 + V5 + M6 = 15 -> Leichtes SHT
        val mild = rule.taskFor(eyePoints = 4, verbalPoints = 5, motorPoints = 6)
        assertEquals(15.0, mild.expectedNumber!!, 1e-9)
        assertEquals("Leichtes SHT (13–15)", mild.expectedChoice)

        // Boundary: E1 + V1 + M1 = 3 -> Schweres SHT
        val min = rule.taskFor(eyePoints = 1, verbalPoints = 1, motorPoints = 1)
        assertEquals(3.0, min.expectedNumber!!, 1e-9)
        assertEquals("Schweres SHT (3–8)", min.expectedChoice)
    }

    @Test
    fun `Wallace Rule of Nines computes exact KOF percent without overlapping regions`() {
        val rule = EmergencyGenerators.Wallace

        // Reference: Kopf und Hals (9%) + Rumpf Vorderseite (18%) + Genitalregion (1%) = 28%
        val task = rule.taskFor(
            listOf(
                EmergencyGenerators.WallaceRegion("Kopf und Hals gesamt", 9.0, "head"),
                EmergencyGenerators.WallaceRegion("Rumpf Vorderseite (Brust und Bauch)", 18.0, "trunk_front"),
                EmergencyGenerators.WallaceRegion("Genital-/Perinealregion", 1.0, "perineum"),
            ),
        )
        assertEquals(28.0, task.expectedNumber!!, 1e-9)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "28")).correct)
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "29")).correct)

        // Half-region reference: Gesicht (4.5%) + Rechter Arm Vorderseite (4.5%) = 9.0%
        val half = rule.taskFor(
            listOf(
                EmergencyGenerators.WallaceRegion("Gesicht / vorderer Kopf", 4.5, "head"),
                EmergencyGenerators.WallaceRegion("Rechter Arm Vorderseite", 4.5, "arm_r"),
            ),
        )
        assertEquals(9.0, half.expectedNumber!!, 1e-9)
        assertTrue(rule.evaluate(half, GeneratorInput(numberText = "9")).correct)

        // Total adult KOF across all full groups must sum to exactly 100%.
        val fullBodySum = EmergencyGenerators.wallaceFullRegions.sumOf { it.kofPercent }
        assertEquals(100.0, fullBodySum, 1e-9)

        // Across 40 generated tasks, KOF is always in (0, 100] and tolerance is 0.
        val random = LearningRandom.seeded(303L)
        repeat(40) {
            val generated = rule.generate(random)
            assertEquals(0.0, generated.toleranceAbs, 1e-9)
            assertTrue(generated.expectedNumber!! > 0.0 && generated.expectedNumber!! <= 100.0)
        }
    }

    @Test
    fun `Shock Index enforces plus-minus 0_05 tolerance and always includes betablocker caveat`() {
        // Reference: HF 120/min, RR_syst 80 mmHg -> SI = 1.50
        assertEquals(1.50, EmergencyGenerators.shockIndex(heartRate = 120, systolicBp = 80), 1e-6)
        // Reference: HF 65/min, RR_syst 130 mmHg -> SI = 0.50
        assertEquals(0.50, EmergencyGenerators.shockIndex(heartRate = 65, systolicBp = 130), 1e-6)

        val rule = EmergencyGenerators.ShockIndex
        val task = rule.taskFor(heartRate = 120, systolicBp = 80)

        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "1,50")).correct)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "1,55")).correct)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "1,45")).correct)
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "1,56")).correct)
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "1,44")).correct)

        // Mandatory betablocker caveat must be present on task and evaluation result.
        assertNotNull(task.caveat)
        assertTrue(task.caveat!!.contains("Betablocker", ignoreCase = true))
        val eval = rule.evaluate(task, GeneratorInput(numberText = "1,50"))
        assertTrue(eval.caveat!!.contains("Betablocker", ignoreCase = true))
    }

    @Test
    fun `Wells-Score TVT calculates exact score including minus 2 for alternative diagnosis`() {
        val rule = EmergencyGenerators.WellsTvt

        // Reference: 3 positive criteria (+3) and alternative diagnosis (-2) = +1
        val items = listOf(
            EmergencyGenerators.wellsCriteria[0], // +1 Aktive Tumorerkrankung
            EmergencyGenerators.wellsCriteria[3], // +1 Druckschmerzhaftigkeit
            EmergencyGenerators.wellsCriteria[5], // +1 Unterschenkelumfangsdifferenz > 3 cm
            EmergencyGenerators.wellsCriteria.last(), // -2 Alternative Diagnose
        )
        val task = rule.taskFor(items)
        assertEquals(1.0, task.expectedNumber!!, 1e-9)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "1")).correct)
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "2")).correct)

        // Reference: Only alternative diagnosis -> -2 (negative exact score!)
        val negTask = rule.taskFor(listOf(EmergencyGenerators.wellsCriteria.last()))
        assertEquals(-2.0, negTask.expectedNumber!!, 1e-9)
        assertTrue(rule.evaluate(negTask, GeneratorInput(numberText = "-2")).correct)
        assertTrue(rule.evaluate(negTask, GeneratorInput(numberText = "−2")).correct)
        assertFalse(rule.evaluate(negTask, GeneratorInput(numberText = "2")).correct)

        // Deterministic generation across 30 seeds.
        val random = LearningRandom.seeded(404L)
        repeat(30) {
            val generated = rule.generate(random)
            assertEquals(0.0, generated.toleranceAbs, 1e-9)
            val exact = generated.expectedNumber!!.toInt().toString()
            assertTrue(rule.evaluate(generated, GeneratorInput(numberText = exact)).correct)
        }
    }
}
