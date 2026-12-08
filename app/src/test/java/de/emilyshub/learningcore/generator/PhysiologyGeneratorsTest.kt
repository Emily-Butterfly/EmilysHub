package de.emilyshub.learningcore.generator

import de.emilyshub.learningcore.LearningRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM reference tests for all Physiology generators (#208):
 * independent textbook reference values, exact tolerances, sign sensitivity, and edge cases.
 */
class PhysiologyGeneratorsTest {

    @Test
    fun `MAP formula matches resting approximation with plus-minus 2 mmHg tolerance`() {
        // Known reference: 120 / 80 mmHg -> MAP = 80 + (120 - 80)/3 = 93.333... mmHg
        assertEquals(93.333, PhysiologyGenerators.mapMmHg(systolic = 120, diastolic = 80), 0.01)
        // Known reference: 150 / 90 mmHg -> MAP = 90 + 60/3 = 110.0 mmHg
        assertEquals(110.0, PhysiologyGenerators.mapMmHg(systolic = 150, diastolic = 90), 0.01)
        // Known reference: 90 / 60 mmHg -> MAP = 60 + 30/3 = 70.0 mmHg
        assertEquals(70.0, PhysiologyGenerators.mapMmHg(systolic = 90, diastolic = 60), 0.01)

        val rule = PhysiologyGenerators.Map
        assertEquals(2, rule.workedExamples.size)

        val task = rule.taskFor(systolic = 120, diastolic = 80)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "93,3")).correct)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "95,3")).correct) // +1.97 <= 2.0
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "91,4")).correct) // -1.93 <= 2.0
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "95,5")).correct) // +2.17 > 2.0
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "91,0")).correct) // -2.33 > 2.0
    }

    @Test
    fun `HZV and Poiseuille generator requires exact factors`() {
        val rule = PhysiologyGenerators.HzvPoiseuille
        assertEquals(2, rule.workedExamples.size)

        // Radius halved -> resistance increases by exact factor 16 (2^4).
        val rHalf = rule.poiseuilleResistanceRadiusHalvedTask()
        assertEquals(16.0, rHalf.expectedNumber!!, 1e-9)
        assertTrue(rule.evaluate(rHalf, GeneratorInput(numberText = "16")).correct)
        assertFalse(rule.evaluate(rHalf, GeneratorInput(numberText = "15")).correct)
        assertFalse(rule.evaluate(rHalf, GeneratorInput(numberText = "16,5")).correct)

        // Deterministic generation produces valid exact-factor tasks across many seeds.
        val random = LearningRandom.seeded(101L)
        repeat(30) {
            val task = rule.generate(random)
            assertEquals(0.0, task.toleranceAbs, 1e-9)
            assertNotNull(task.expectedNumber)
            val exactInput = formatDe(task.expectedNumber!!, if (task.expectedNumber!! % 1.0 == 0.0) 0 else 2)
            assertTrue("Expected exact input $exactInput to pass for: ${task.prompt}", rule.evaluate(task, GeneratorInput(numberText = exactInput)).correct)
            assertFalse(rule.evaluate(task, GeneratorInput(numberText = formatDe(task.expectedNumber!! + 1.0, 1))).correct)
        }
    }

    @Test
    fun `renal clearance matches U times V over P with 2_5 ml per min tolerance`() {
        // Known reference: U = 80 mg/dl, V = 1.5 ml/min, P = 1.0 mg/dl -> C = 120.0 ml/min
        assertEquals(120.0, PhysiologyGenerators.clearanceMlPerMin(u = 80.0, vMlPerMin = 1.5, p = 1.0), 0.01)
        // Known reference: 24h urine 1440 ml (= 1.0 ml/min), U = 90 mg/dl, P = 1.2 mg/dl -> C = 75.0 ml/min
        assertEquals(75.0, PhysiologyGenerators.clearanceMlPerMin(u = 90.0, vMlPerMin = 1440.0 / 1440.0, p = 1.2), 0.01)

        val rule = PhysiologyGenerators.Clearance
        assertEquals(2, rule.workedExamples.size)

        val task = rule.taskFor(u = 80.0, vMlPerMin = 1.5, p = 1.0, as24hUrine = false)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "120")).correct)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "122,5")).correct)
        assertTrue(rule.evaluate(task, GeneratorInput(numberText = "117,5")).correct)
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "123")).correct)
        assertFalse(rule.evaluate(task, GeneratorInput(numberText = "117")).correct)
    }

    @Test
    fun `Henderson-Hasselbalch produces consistent triples with pH tolerance 0_02 and acid-base classification`() {
        // Known reference: HCO3- = 24 mmol/l, pCO2 = 40 mmHg -> pH = 6.1 + log10(24 / 1.2) = 7.401
        val normalPh = PhysiologyGenerators.hendersonHasselbalchPh(hco3MmolL = 24.0, pco2MmHg = 40.0)
        assertEquals(7.401, normalPh, 0.002)

        // Round-trip consistency for all three variables:
        assertEquals(24.0, PhysiologyGenerators.hendersonHasselbalchHco3(ph = normalPh, pco2MmHg = 40.0), 0.01)
        assertEquals(40.0, PhysiologyGenerators.hendersonHasselbalchPco2(ph = normalPh, hco3MmolL = 24.0), 0.01)

        // Metabolic acidosis reference: HCO3- = 14 mmol/l, pCO2 = 36 mmHg -> pH = 6.1 + log10(14 / 1.08) = 7.213
        val metAcidPh = PhysiologyGenerators.hendersonHasselbalchPh(hco3MmolL = 14.0, pco2MmHg = 36.0)
        assertEquals(7.213, metAcidPh, 0.002)

        val rule = PhysiologyGenerators.HendersonHasselbalch
        assertEquals(2, rule.workedExamples.size)

        val task = rule.taskFor(hco3MmolL = 14.0, pco2MmHg = 36.0)
        assertEquals("Metabolische Azidose", task.expectedChoice)
        assertTrue(
            rule.evaluate(task, GeneratorInput(numberText = "7,21", selectedChoice = "Metabolische Azidose")).correct,
        )
        assertTrue(
            rule.evaluate(task, GeneratorInput(numberText = "7,23", selectedChoice = "Metabolische Azidose")).correct,
        )
        // Outside +-0.02 pH tolerance -> wrong
        assertFalse(
            rule.evaluate(task, GeneratorInput(numberText = "7,25", selectedChoice = "Metabolische Azidose")).correct,
        )
        // Right pH, wrong classification -> wrong
        assertFalse(
            rule.evaluate(task, GeneratorInput(numberText = "7,21", selectedChoice = "Respiratorische Azidose")).correct,
        )

        // Generated tasks across 25 seeds are all internally consistent.
        val random = LearningRandom.seeded(202L)
        repeat(25) {
            val generated = rule.generate(random)
            assertEquals(0.02, generated.toleranceAbs, 1e-9)
            assertNotNull(generated.expectedNumber)
            assertNotNull(generated.expectedChoice)
            assertTrue(
                rule.evaluate(
                    generated,
                    GeneratorInput(
                        numberText = formatDe(generated.expectedNumber!!, 2),
                        selectedChoice = generated.expectedChoice,
                    ),
                ).correct,
            )
        }
    }

    @Test
    fun `Nernst equation at 37 C enforces 2_5 mV absolute tolerance and sign`() {
        // Known reference: K+ (z = +1), [K+]out = 4 mmol/l, [K+]in = 140 mmol/l
        // E_K = 61.5 * log10(4 / 140) = -94.96 mV
        val eK = PhysiologyGenerators.nernstMvAt37C(z = 1, outsideMmolL = 4.0, insideMmolL = 140.0)
        assertEquals(-94.96, eK, 0.2)

        // Known reference: Na+ (z = +1), [Na+]out = 145 mmol/l, [Na+]in = 15 mmol/l
        // E_Na = 61.5 * log10(145 / 15) = +60.6 mV
        val eNa = PhysiologyGenerators.nernstMvAt37C(z = 1, outsideMmolL = 145.0, insideMmolL = 15.0)
        assertEquals(60.6, eNa, 0.2)

        // Known reference: Cl- (z = -1), [Cl-]out = 110 mmol/l, [Cl-]in = 10 mmol/l
        // E_Cl = (61.5 / -1) * log10(110 / 10) = -64.0 mV
        val eCl = PhysiologyGenerators.nernstMvAt37C(z = -1, outsideMmolL = 110.0, insideMmolL = 10.0)
        assertEquals(-64.0, eCl, 0.2)

        // Known reference: Ca2+ (z = +2), [Ca2+]out = 1.0 mmol/l, [Ca2+]in = 0.0001 mmol/l
        // E_Ca = (61.5 / 2) * log10(10000) = +123.0 mV
        val eCa = PhysiologyGenerators.nernstMvAt37C(z = 2, outsideMmolL = 1.0, insideMmolL = 0.0001)
        assertEquals(123.0, eCa, 0.2)

        val rule = PhysiologyGenerators.Nernst
        assertEquals(2, rule.workedExamples.size)

        val kTask = rule.taskFor(ionName = "K⁺", z = 1, outsideMmolL = 4.0, insideMmolL = 140.0)
        assertTrue(rule.evaluate(kTask, GeneratorInput(numberText = "-95")).correct)
        assertTrue(rule.evaluate(kTask, GeneratorInput(numberText = "−92,5")).correct) // within 2.5 mV, Unicode minus
        assertFalse(rule.evaluate(kTask, GeneratorInput(numberText = "-98")).correct) // outside 2.5 mV
        // Sign matters! +95 mV must be rejected.
        assertFalse(rule.evaluate(kTask, GeneratorInput(numberText = "95")).correct)
    }
}
