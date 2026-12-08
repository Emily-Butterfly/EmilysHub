package de.emilyshub.learningcore.generator

import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.LearningRandom
import kotlin.math.log10
import kotlin.math.pow

/**
 * Pure JVM Physiology calculation generators (#208):
 * 1. MAP (resting approximation, ±2 mmHg)
 * 2. HZV & Hagen-Poiseuille / resistance (exact factors)
 * 3. Renal clearance (±2.5 ml/min)
 * 4. Henderson-Hasselbalch (consistent triples, pH ±0.02 abs + resp./metab. classification)
 * 5. Nernst equation at 37 °C (±2.5 mV abs, sign matters)
 */
object PhysiologyGenerators {
    private const val SOURCE_SILBERNAGL = "Pape / Kurtz / Silbernagl, Physiologie"
    private const val EDITION_2024 = "2024"

    /** Resting approximation: MAP = P_diast + 1/3 * (P_syst - P_diast). */
    fun mapMmHg(systolic: Int, diastolic: Int): Double =
        diastolic + (systolic - diastolic) / 3.0

    /** Renal clearance: C = (U * V_dot) / P. */
    fun clearanceMlPerMin(u: Double, vMlPerMin: Double, p: Double): Double =
        (u * vMlPerMin) / p

    /** Henderson-Hasselbalch at 37 °C: pH = 6.1 + log10([HCO3-] / (0.03 * pCO2)). */
    fun hendersonHasselbalchPh(hco3MmolL: Double, pco2MmHg: Double): Double =
        6.1 + log10(hco3MmolL / (0.03 * pco2MmHg))

    /** Inverse Henderson-Hasselbalch: [HCO3-] = 0.03 * pCO2 * 10^(pH - 6.1). */
    fun hendersonHasselbalchHco3(ph: Double, pco2MmHg: Double): Double =
        0.03 * pco2MmHg * 10.0.pow(ph - 6.1)

    /** Inverse Henderson-Hasselbalch: pCO2 = [HCO3-] / (0.03 * 10^(pH - 6.1)). */
    fun hendersonHasselbalchPco2(ph: Double, hco3MmolL: Double): Double =
        hco3MmolL / (0.03 * 10.0.pow(ph - 6.1))

    /** Nernst potential at 37 °C (310.15 K): E = (61.5 mV / z) * log10([Ion]_out / [Ion]_in). */
    fun nernstMvAt37C(z: Int, outsideMmolL: Double, insideMmolL: Double): Double =
        (61.5 / z.toDouble()) * log10(outsideMmolL / insideMmolL)

    // --- 1. MAP ---

    object Map : GeneratorRule {
        override val id = "physio.map"
        override val category = GeneratorCategory.Physiology
        override val title = "MAP (Mittlerer arterieller Druck)"
        override val subtitle = "Ruhe-Faustformel, Toleranz ±2 mmHg"
        override val demand = Demand.Easy
        override val source = SOURCE_SILBERNAGL
        override val edition = EDITION_2024
        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Normotoner Blutdruck (120/80 mmHg)",
                prompt = "Berechne den MAP bei RR 120/80 mmHg nach der Ruhe-Faustformel.",
                solutionSteps = "MAP = P_diast + 1/3 × (P_syst − P_diast)\n= 80 + 1/3 × (120 − 80)\n= 80 + 13,3 = 93,3 mmHg",
                finalAnswer = "93,3 mmHg",
            ),
            WorkedExample(
                title = "Beispiel 2: Hypertoner Blutdruck (150/90 mmHg)",
                prompt = "Berechne den MAP bei RR 150/90 mmHg nach der Ruhe-Faustformel.",
                solutionSteps = "MAP = 90 + 1/3 × (150 − 90)\n= 90 + 20 = 110,0 mmHg",
                finalAnswer = "110,0 mmHg",
            ),
        )

        fun taskFor(systolic: Int, diastolic: Int): GeneratedTask {
            val expected = mapMmHg(systolic, diastolic)
            val pulse = systolic - diastolic
            return GeneratedTask(
                prompt = "Blutdruck in Ruhe: $systolic/$diastolic mmHg.\nBerechne den mittleren arteriellen Druck (MAP) in mmHg.",
                inputSpec = GeneratorInputSpec.Number(label = "MAP", unit = "mmHg", allowNegative = false, allowDecimal = true),
                expectedDisplay = "${formatDe(expected, 1)} mmHg (±2 mmHg)",
                solutionSteps = "MAP = P_diast + 1/3 × (P_syst − P_diast)\n= $diastolic + 1/3 × $pulse\n= ${formatDe(expected, 1)} mmHg",
                expectedNumber = expected,
                toleranceAbs = 2.0,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            val diastolic = 50 + random.nextInt(14) * 5 // 50..115 mmHg
            val pulsePressure = 25 + random.nextInt(13) * 5 // 25..85 mmHg
            val systolic = diastolic + pulsePressure
            return taskFor(systolic = systolic, diastolic = diastolic)
        }
    }

    // --- 2. HZV & Poiseuille / Widerstand ---

    object HzvPoiseuille : GeneratorRule {
        override val id = "physio.hzv_poiseuille"
        override val category = GeneratorCategory.Physiology
        override val title = "HZV & Hagen-Poiseuille / Widerstand"
        override val subtitle = "Exakte Faktoren (r⁴, l, η, HF × SV)"
        override val demand = Demand.Medium
        override val source = SOURCE_SILBERNAGL
        override val edition = EDITION_2024
        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Gefäßradius halbiert (Hagen-Poiseuille)",
                prompt = "Der Gefäßradius halbiert sich (r → r/2). Um welchen Faktor steigt der Strömungswiderstand R?",
                solutionSteps = "Nach Hagen-Poiseuille gilt R ∝ 1 / r⁴.\nBei r/2 gilt: 1 / (1/2)⁴ = 2⁴ = 16.",
                finalAnswer = "Faktor 16",
            ),
            WorkedExample(
                title = "Beispiel 2: Herzzeitvolumen (HZV = HF × SV)",
                prompt = "Herzfrequenz 70/min, Schlagvolumen 80 ml. Berechne das HZV in l/min.",
                solutionSteps = "HZV = HF × SV = 70/min × 0,08 l = 5,6 l/min",
                finalAnswer = "5,6 l/min",
            ),
        )

        private data class PoiseuilleScenario(
            val prompt: String,
            val factor: Double,
            val steps: String,
            val unit: String = "Faktor",
        )

        private val scenarios = listOf(
            PoiseuilleScenario(
                prompt = "Der Gefäßradius halbiert sich (r → r/2), Länge und Viskosität bleiben konstant.\nUm welchen Faktor steigt der Strömungswiderstand R?",
                factor = 16.0,
                steps = "R ∝ 1/r⁴ → (1 / (1/2)⁴) = 2⁴ = 16.",
            ),
            PoiseuilleScenario(
                prompt = "Der Gefäßradius verdoppelt sich (r → 2r) bei konstantem Druckgradienten ΔP.\nUm welchen Faktor steigt die Stromstärke V̇?",
                factor = 16.0,
                steps = "V̇ ∝ r⁴ → 2⁴ = 16.",
            ),
            PoiseuilleScenario(
                prompt = "Der Gefäßradius steigt auf das Dreifache (r → 3r) bei konstantem ΔP.\nUm welchen Faktor steigt die Stromstärke V̇?",
                factor = 81.0,
                steps = "V̇ ∝ r⁴ → 3⁴ = 81.",
            ),
            PoiseuilleScenario(
                prompt = "Der Gefäßradius sinkt auf ein Drittel (r → r/3).\nUm welchen Faktor steigt der Strömungswiderstand R?",
                factor = 81.0,
                steps = "R ∝ 1/r⁴ → 3⁴ = 81.",
            ),
            PoiseuilleScenario(
                prompt = "Die Gefäßlänge verdoppelt sich (l → 2l) UND der Radius halbiert sich (r → r/2).\nUm welchen Faktor steigt der Widerstand R?",
                factor = 32.0,
                steps = "R ∝ l/r⁴ → 2 × 2⁴ = 2 × 16 = 32.",
            ),
            PoiseuilleScenario(
                prompt = "Die Blutviskosität verdoppelt sich (η → 2η) bei unveränderter Gefäßgeometrie.\nUm welchen Faktor steigt der Widerstand R?",
                factor = 2.0,
                steps = "R ∝ η → Verdopplung von η verdoppelt R (Faktor 2).",
            ),
            PoiseuilleScenario(
                prompt = "Der Gefäßradius verdoppelt sich (r → 2r), zugleich halbiert sich der Druckgradient (ΔP → ΔP/2).\nUm welchen Faktor steigt die Stromstärke V̇?",
                factor = 8.0,
                steps = "V̇ ∝ ΔP × r⁴ → (1/2) × 2⁴ = 16 / 2 = 8.",
            ),
            PoiseuilleScenario(
                prompt = "Die Herzfrequenz verdoppelt sich (HF → 2·HF) und das Schlagvolumen steigt um Faktor 1,5 (SV → 1,5·SV).\nUm welchen Faktor steigt das HZV?",
                factor = 3.0,
                steps = "HZV = HF × SV → 2 × 1,5 = 3.",
            ),
        )

        fun poiseuilleResistanceRadiusHalvedTask(): GeneratedTask = toTask(scenarios.first())

        private fun toTask(s: PoiseuilleScenario): GeneratedTask {
            val formatted = if (s.factor % 1.0 == 0.0) s.factor.toInt().toString() else formatDe(s.factor, 2)
            return GeneratedTask(
                prompt = s.prompt,
                inputSpec = GeneratorInputSpec.Number(label = s.unit, unit = "", allowNegative = false, allowDecimal = true),
                expectedDisplay = if (s.unit == "Faktor") "Faktor $formatted (exakt)" else "$formatted ${s.unit} (exakt)",
                solutionSteps = s.steps,
                expectedNumber = s.factor,
                toleranceAbs = 0.0,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            // Mix Poiseuille/factor scenarios with exact HZV = HF * SV calculations.
            return if (random.nextInt(3) < 2) {
                toTask(random.pick(scenarios))
            } else {
                val hf = random.pick(listOf(60, 70, 80, 90, 100, 110, 120))
                val svMl = random.pick(listOf(50, 60, 70, 80, 90, 100))
                val hzv = (hf * svMl) / 1000.0
                GeneratedTask(
                    prompt = "Herzfrequenz HF = $hf/min, Schlagvolumen SV = $svMl ml.\nBerechne das Herzzeitvolumen (HZV) in l/min (exakt).",
                    inputSpec = GeneratorInputSpec.Number(label = "HZV", unit = "l/min", allowNegative = false, allowDecimal = true),
                    expectedDisplay = "${formatDe(hzv, 2)} l/min (exakt)",
                    solutionSteps = "HZV = HF × SV = $hf/min × ${formatDe(svMl / 1000.0, 2)} l = ${formatDe(hzv, 2)} l/min",
                    expectedNumber = hzv,
                    toleranceAbs = 0.0,
                )
            }
        }
    }

    // --- 3. Nieren-Clearance ---

    object Clearance : GeneratorRule {
        override val id = "physio.clearance"
        override val category = GeneratorCategory.Physiology
        override val title = "Nieren-Clearance"
        override val subtitle = "C = (U × V̇) / P, Toleranz ±2,5 ml/min"
        override val demand = Demand.Medium
        override val source = SOURCE_SILBERNAGL
        override val edition = EDITION_2024
        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Direktes Harnzeitvolumen",
                prompt = "Urinkonzentration U = 80 mg/dl, Plasmakonzentration P = 1,0 mg/dl, Harnzeitvolumen V̇ = 1,5 ml/min. Berechne die Clearance.",
                solutionSteps = "C = (U × V̇) / P\n= (80 × 1,5) / 1,0 = 120,0 ml/min",
                finalAnswer = "120,0 ml/min",
            ),
            WorkedExample(
                title = "Beispiel 2: 24-Stunden-Sammelurin",
                prompt = "24-h-Urinmenge = 1440 ml, U = 90 mg/dl, P = 1,2 mg/dl. Berechne die Clearance.",
                solutionSteps = "1. V̇ = 1440 ml / 1440 min = 1,0 ml/min\n2. C = (90 × 1,0) / 1,2 = 75,0 ml/min",
                finalAnswer = "75,0 ml/min",
            ),
        )

        fun taskFor(u: Double, vMlPerMin: Double, p: Double, as24hUrine: Boolean): GeneratedTask {
            val expected = clearanceMlPerMin(u = u, vMlPerMin = vMlPerMin, p = p)
            val volumeLine = if (as24hUrine) {
                val ml24h = (vMlPerMin * 1440.0).toInt()
                "24-h-Sammelurin = $ml24h ml (1440 min)"
            } else {
                "Harnzeitvolumen V̇ = ${formatDe(vMlPerMin, 1)} ml/min"
            }
            val steps = buildString {
                if (as24hUrine) {
                    val ml24h = (vMlPerMin * 1440.0).toInt()
                    appendLine("1. V̇ = $ml24h ml / 1440 min = ${formatDe(vMlPerMin, 2)} ml/min")
                }
                append("C = (U × V̇) / P = (${formatDe(u, 0)} × ${formatDe(vMlPerMin, 2)}) / ${formatDe(p, 1)} = ${formatDe(expected, 1)} ml/min")
            }
            return GeneratedTask(
                prompt = "Urinkonzentration U = ${formatDe(u, 0)} mg/dl, Plasmakonzentration P = ${formatDe(p, 1)} mg/dl, $volumeLine.\nBerechne die Nieren-Clearance in ml/min.",
                inputSpec = GeneratorInputSpec.Number(label = "Clearance", unit = "ml/min", allowNegative = false, allowDecimal = true),
                expectedDisplay = "${formatDe(expected, 1)} ml/min (±2,5 ml/min)",
                solutionSteps = steps,
                expectedNumber = expected,
                toleranceAbs = 2.5,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            val p = random.pick(listOf(0.8, 1.0, 1.2, 1.5, 2.0))
            val v = random.pick(listOf(0.5, 1.0, 1.5, 2.0, 2.5))
            val uCandidates = (30..140 step 10).map { it.toDouble() }.filter { u ->
                val c = clearanceMlPerMin(u, v, p)
                c in 20.0..150.0
            }
            val u = random.pick(uCandidates.ifEmpty { listOf(60.0) })
            val as24h = random.nextInt(2) == 0
            return taskFor(u = u, vMlPerMin = v, p = p, as24hUrine = as24h)
        }
    }

    // --- 4. Henderson-Hasselbalch ---

    object HendersonHasselbalch : GeneratorRule {
        override val id = "physio.henderson_hasselbalch"
        override val category = GeneratorCategory.Physiology
        override val title = "Henderson-Hasselbalch (Säure-Basen)"
        override val subtitle = "pH ±0,02 absolut + Einordnung resp./metab."
        override val demand = Demand.Hard
        override val source = SOURCE_SILBERNAGL
        override val edition = EDITION_2024

        val classifications = listOf(
            "Respiratorische Azidose",
            "Respiratorische Alkalose",
            "Metabolische Azidose",
            "Metabolische Alkalose",
            "Normalbereich",
        )

        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Normalbereich (pCO₂ 40 mmHg, HCO₃⁻ 24 mmol/l)",
                prompt = "Gegeben: pCO₂ = 40 mmHg, [HCO₃⁻] = 24 mmol/l. Berechne den pH und ordne den Befund ein.",
                solutionSteps = "pH = 6,1 + log₁₀(24 / (0,03 × 40))\n= 6,1 + log₁₀(24 / 1,2) = 6,1 + log₁₀(20)\n= 6,1 + 1,30 = 7,40 → Normalbereich",
                finalAnswer = "pH 7,40 · Normalbereich",
            ),
            WorkedExample(
                title = "Beispiel 2: Metabolische Azidose (pCO₂ 36 mmHg, HCO₃⁻ 14 mmol/l)",
                prompt = "Gegeben: pCO₂ = 36 mmHg, [HCO₃⁻] = 14 mmol/l. Berechne den pH und ordne den Befund ein.",
                solutionSteps = "pH = 6,1 + log₁₀(14 / (0,03 × 36))\n= 6,1 + log₁₀(14 / 1,08) = 6,1 + 1,11 = 7,21\npH < 7,35 bei erniedrigtem HCO₃⁻ → Metabolische Azidose",
                finalAnswer = "pH 7,21 · Metabolische Azidose",
            ),
        )

        fun classify(ph: Double, hco3MmolL: Double, pco2MmHg: Double): String = when {
            ph in 7.35..7.45 -> "Normalbereich"
            ph < 7.35 && pco2MmHg > 45.0 -> "Respiratorische Azidose"
            ph < 7.35 -> "Metabolische Azidose"
            ph > 7.45 && pco2MmHg < 35.0 -> "Respiratorische Alkalose"
            else -> "Metabolische Alkalose"
        }

        fun taskFor(hco3MmolL: Double, pco2MmHg: Double): GeneratedTask {
            val ph = hendersonHasselbalchPh(hco3MmolL = hco3MmolL, pco2MmHg = pco2MmHg)
            val classification = classify(ph, hco3MmolL, pco2MmHg)
            val dissolvedCo2 = 0.03 * pco2MmHg
            val ratio = hco3MmolL / dissolvedCo2
            return GeneratedTask(
                prompt = "BGA bei 37 °C: pCO₂ = ${formatDe(pco2MmHg, 0)} mmHg, [HCO₃⁻] = ${formatDe(hco3MmolL, 0)} mmol/l.\n" +
                    "Berechne den pH (pKₐ = 6,1; α = 0,03) und wähle die primäre Einordnung.",
                inputSpec = GeneratorInputSpec.NumberAndChoice(
                    numberLabel = "pH",
                    unit = "",
                    allowNegative = false,
                    allowDecimal = true,
                    choiceLabel = "Einordnung",
                    choices = classifications,
                ),
                expectedDisplay = "pH ${formatDe(ph, 2)} (±0,02) · $classification",
                solutionSteps = "pH = 6,1 + log₁₀(${formatDe(hco3MmolL, 0)} / (0,03 × ${formatDe(pco2MmHg, 0)}))\n" +
                    "= 6,1 + log₁₀(${formatDe(hco3MmolL, 0)} / ${formatDe(dissolvedCo2, 2)}) = 6,1 + log₁₀(${formatDe(ratio, 2)})\n" +
                    "= ${formatDe(ph, 2)} → $classification",
                expectedNumber = ph,
                expectedChoice = classification,
                toleranceAbs = 0.02,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            // Pick one of 5 clinically unambiguous scenarios so classification is never ambiguous.
            return when (random.nextInt(5)) {
                0 -> { // Respiratorische Azidose: high pCO2, normal/slightly elevated HCO3
                    val pco2 = random.pick(listOf(55.0, 60.0, 65.0, 70.0, 75.0))
                    val hco3 = random.pick(listOf(24.0, 25.0, 26.0))
                    taskFor(hco3MmolL = hco3, pco2MmHg = pco2)
                }
                1 -> { // Respiratorische Alkalose: low pCO2, normal/slightly lowered HCO3
                    val pco2 = random.pick(listOf(20.0, 22.0, 25.0, 28.0, 30.0))
                    val hco3 = random.pick(listOf(22.0, 23.0, 24.0))
                    taskFor(hco3MmolL = hco3, pco2MmHg = pco2)
                }
                2 -> { // Metabolische Azidose: low HCO3, normal/compensatory lower pCO2
                    val hco3 = random.pick(listOf(10.0, 12.0, 14.0, 16.0, 18.0))
                    val pco2 = random.pick(listOf(32.0, 35.0, 38.0, 40.0))
                    taskFor(hco3MmolL = hco3, pco2MmHg = pco2)
                }
                3 -> { // Metabolische Alkalose: high HCO3, normal/compensatory higher pCO2
                    val hco3 = random.pick(listOf(32.0, 34.0, 36.0, 38.0, 40.0))
                    val pco2 = random.pick(listOf(40.0, 42.0, 44.0, 45.0))
                    taskFor(hco3MmolL = hco3, pco2MmHg = pco2)
                }
                else -> { // Normalbereich
                    taskFor(hco3MmolL = 24.0, pco2MmHg = 40.0)
                }
            }
        }
    }

    // --- 5. Nernst-Gleichung bei 37 °C ---

    object Nernst : GeneratorRule {
        override val id = "physio.nernst"
        override val category = GeneratorCategory.Physiology
        override val title = "Nernst-Gleichung (37 °C)"
        override val subtitle = "Gleichgewichtspotenzial, ±2,5 mV (Vorzeichen zählt)"
        override val demand = Demand.Hard
        override val source = SOURCE_SILBERNAGL
        override val edition = EDITION_2024
        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Kalium (K⁺, z = +1)",
                prompt = "[K⁺]außen = 4 mmol/l, [K⁺]innen = 140 mmol/l bei 37 °C. Berechne das Gleichgewichtspotenzial E_K.",
                solutionSteps = "E_K = (61,5 mV / +1) × log₁₀(4 / 140)\n= 61,5 × log₁₀(0,0286) = 61,5 × (−1,544) = −95,0 mV",
                finalAnswer = "−95,0 mV",
            ),
            WorkedExample(
                title = "Beispiel 2: Chlorid (Cl⁻, z = −1 — Vorzeichen!)",
                prompt = "[Cl⁻]außen = 110 mmol/l, [Cl⁻]innen = 10 mmol/l bei 37 °C. Berechne E_Cl.",
                solutionSteps = "E_Cl = (61,5 mV / −1) × log₁₀(110 / 10)\n= −61,5 × log₁₀(11) = −61,5 × 1,041 = −64,0 mV",
                finalAnswer = "−64,0 mV",
            ),
        )

        fun taskFor(ionName: String, z: Int, outsideMmolL: Double, insideMmolL: Double): GeneratedTask {
            val expected = nernstMvAt37C(z = z, outsideMmolL = outsideMmolL, insideMmolL = insideMmolL)
            val zDisplay = if (z > 0) "+$z" else "$z"
            val outText = if (outsideMmolL < 0.01) "$outsideMmolL" else formatDe(outsideMmolL, if (outsideMmolL % 1.0 == 0.0) 0 else 1)
            val inText = if (insideMmolL < 0.01) "$insideMmolL" else formatDe(insideMmolL, if (insideMmolL % 1.0 == 0.0) 0 else 1)
            return GeneratedTask(
                prompt = "Ion: $ionName (Wertigkeit z = $zDisplay) bei 37 °C.\n" +
                    "[$ionName]außen = $outText mmol/l, [$ionName]innen = $inText mmol/l.\n" +
                    "Berechne das Gleichgewichtspotenzial E in mV (inkl. Vorzeichen!).",
                inputSpec = GeneratorInputSpec.Number(label = "E (inkl. Vorzeichen)", unit = "mV", allowNegative = true, allowDecimal = true),
                expectedDisplay = "${formatDe(expected, 1)} mV (±2,5 mV)",
                solutionSteps = "E = (61,5 mV / $zDisplay) × log₁₀($outText / $inText)\n= ${formatDe(expected, 1)} mV",
                expectedNumber = expected,
                toleranceAbs = 2.5,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask = when (random.nextInt(4)) {
            0 -> taskFor(
                ionName = "K⁺",
                z = 1,
                outsideMmolL = random.pick(listOf(3.5, 4.0, 4.5, 5.0, 6.0)),
                insideMmolL = random.pick(listOf(130.0, 140.0, 150.0, 160.0)),
            )
            1 -> taskFor(
                ionName = "Na⁺",
                z = 1,
                outsideMmolL = random.pick(listOf(135.0, 140.0, 145.0, 150.0)),
                insideMmolL = random.pick(listOf(10.0, 12.0, 15.0, 18.0, 20.0)),
            )
            2 -> taskFor(
                ionName = "Cl⁻",
                z = -1,
                outsideMmolL = random.pick(listOf(100.0, 105.0, 110.0, 115.0, 120.0)),
                insideMmolL = random.pick(listOf(4.0, 6.0, 8.0, 10.0, 12.0)),
            )
            else -> taskFor(
                ionName = "Ca²⁺",
                z = 2,
                outsideMmolL = random.pick(listOf(1.0, 1.2, 1.5, 2.0)),
                insideMmolL = 0.0001,
            )
        }
    }

    val all: List<GeneratorRule> = listOf(
        Map,
        HzvPoiseuille,
        Clearance,
        HendersonHasselbalch,
        Nernst,
    )
}
