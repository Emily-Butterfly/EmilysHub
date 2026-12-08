package de.emilyshub.learningcore.generator

import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.LearningRandom

/**
 * Pure JVM Emergency score generators (#208), each carrying visible primary-source (`quelle`) and edition (`stand`) metadata:
 * 1. Glasgow Coma Scale (Augen / Verbal / Motorik → exact sum & SHT classification)
 * 2. Neuner-Regel nach Wallace (exact KOF %)
 * 3. Schockindex (±0,05 + mandatory betablocker caveat)
 * 4. Wells-Score TVT (exact score including −2 alternative diagnosis)
 */
object EmergencyGenerators {

    /** Shock index: SI = heartRate (/min) / systolicBp (mmHg). */
    fun shockIndex(heartRate: Int, systolicBp: Int): Double =
        heartRate.toDouble() / systolicBp.toDouble()

    // --- 1. Glasgow Coma Scale (GCS) ---

    object Gcs : GeneratorRule {
        override val id = "emergency.gcs"
        override val category = GeneratorCategory.Emergency
        override val title = "Glasgow Coma Scale (GCS)"
        override val subtitle = "Augen / Verbal / Motorik → exakte Summe & Einordnung"
        override val demand = Demand.Medium
        override val source = "AWMF S3-Leitlinie Polytrauma / Schwerverletzten-Behandlung (Reg.-Nr. 187-023)"
        override val edition = "2022-12"

        val classifications = listOf(
            "Leichtes SHT (13–15)",
            "Mittelschweres SHT (9–12)",
            "Schweres SHT (3–8)",
        )

        private val eyeMap = mapOf(
            4 to "Spontan",
            3 to "Auf Ansprache",
            2 to "Auf Schmerzreiz",
            1 to "Keine Reaktion",
        )
        private val verbalMap = mapOf(
            5 to "Orientiert, konversationsfähig",
            4 to "Verwirrt / desorientiert",
            3 to "Einzelne, unangemessene Wörter",
            2 to "Unverständliche Laute",
            1 to "Keine verbale Reaktion",
        )
        private val motorMap = mapOf(
            6 to "Befolgt Aufforderungen",
            5 to "Gezielte Schmerzabwehr",
            4 to "Ungezielte Schmerzabwehr (Zurückziehen)",
            3 to "Beugesynergismen (Dekortikationshaltung)",
            2 to "Strecksynergismen (Dezerebrationshaltung)",
            1 to "Keine motorische Reaktion",
        )

        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Schweres SHT (GCS 8)",
                prompt = "Augen: auf Schmerzreiz · Verbal: unverständliche Laute · Motorik: ungezielte Schmerzabwehr.",
                solutionSteps = "Augen (E) = 2 · Verbal (V) = 2 · Motorik (M) = 4\nSumme = 2 + 2 + 4 = 8 → Schweres SHT (3–8, Atemwegssicherung prüfen)",
                finalAnswer = "GCS 8 · Schweres SHT (3–8)",
            ),
            WorkedExample(
                title = "Beispiel 2: Mittelschweres SHT (GCS 12)",
                prompt = "Augen: auf Ansprache · Verbal: verwirrt/desorientiert · Motorik: gezielte Schmerzabwehr.",
                solutionSteps = "Augen (E) = 3 · Verbal (V) = 4 · Motorik (M) = 5\nSumme = 3 + 4 + 5 = 12 → Mittelschweres SHT (9–12)",
                finalAnswer = "GCS 12 · Mittelschweres SHT (9–12)",
            ),
        )

        fun classify(total: Int): String = when {
            total >= 13 -> "Leichtes SHT (13–15)"
            total >= 9 -> "Mittelschweres SHT (9–12)"
            else -> "Schweres SHT (3–8)"
        }

        fun taskFor(eyePoints: Int, verbalPoints: Int, motorPoints: Int): GeneratedTask {
            val eText = requireNotNull(eyeMap[eyePoints]) { "Invalid GCS eye points: $eyePoints" }
            val vText = requireNotNull(verbalMap[verbalPoints]) { "Invalid GCS verbal points: $verbalPoints" }
            val mText = requireNotNull(motorMap[motorPoints]) { "Invalid GCS motor points: $motorPoints" }
            val total = eyePoints + verbalPoints + motorPoints
            val classification = classify(total)
            val caveat = if (total <= 8) {
                "Merke: Bei GCS ≤ 8 besteht in der Regel eine Indikation zur Atemwegssicherung (Intubation prüfen)."
            } else {
                null
            }
            return GeneratedTask(
                prompt = "Neurologischer Befund (Erwachsener):\n" +
                    "• Augenöffnen: $eText\n" +
                    "• Verbale Antwort: $vText\n" +
                    "• Motorische Antwort: $mText\n\n" +
                    "Bestimme den exakten GCS-Gesamtwert und die SHT-Einordnung.",
                inputSpec = GeneratorInputSpec.NumberAndChoice(
                    numberLabel = "GCS-Summe",
                    unit = "Punkte",
                    allowNegative = false,
                    allowDecimal = false,
                    choiceLabel = "Einordnung",
                    choices = classifications,
                ),
                expectedDisplay = "GCS $total (exakt) · $classification",
                solutionSteps = "E = $eyePoints ($eText) + V = $verbalPoints ($vText) + M = $motorPoints ($mText)\n" +
                    "Gesamt = $total Punkte → $classification",
                caveat = caveat,
                expectedNumber = total.toDouble(),
                expectedChoice = classification,
                toleranceAbs = 0.0,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            val e = random.nextInt(1, 5)
            val v = random.nextInt(1, 6)
            val m = random.nextInt(1, 7)
            return taskFor(eyePoints = e, verbalPoints = v, motorPoints = m)
        }
    }

    // --- 2. Neuner-Regel nach Wallace ---

    data class WallaceRegion(
        val label: String,
        val kofPercent: Double,
        val groupKey: String,
    )

    /** Full non-overlapping adult body regions summing to exactly 100 % KOF. */
    val wallaceFullRegions: List<WallaceRegion> = listOf(
        WallaceRegion("Kopf und Hals gesamt", 9.0, "head"),
        WallaceRegion("Rechter Arm gesamt", 9.0, "arm_r"),
        WallaceRegion("Linker Arm gesamt", 9.0, "arm_l"),
        WallaceRegion("Rumpf Vorderseite (Brust und Bauch)", 18.0, "trunk_front"),
        WallaceRegion("Rumpf Rückseite (Rücken gesamt)", 18.0, "trunk_back"),
        WallaceRegion("Rechtes Bein gesamt", 18.0, "leg_r"),
        WallaceRegion("Linkes Bein gesamt", 18.0, "leg_l"),
        WallaceRegion("Genital-/Perinealregion", 1.0, "perineum"),
    )

    /** Half-region variants (mutually exclusive with their corresponding full region via [WallaceRegion.groupKey]). */
    private val wallaceHalfRegions: List<WallaceRegion> = listOf(
        WallaceRegion("Gesicht / vorderer Kopf", 4.5, "head"),
        WallaceRegion("Rechter Arm Vorderseite", 4.5, "arm_r"),
        WallaceRegion("Linker Arm Rückseite", 4.5, "arm_l"),
        WallaceRegion("Brust (oberer Rumpf vorne)", 9.0, "trunk_front"),
        WallaceRegion("Bauch (unterer Rumpf vorne)", 9.0, "trunk_front"),
        WallaceRegion("Rechtes Bein Vorderseite", 9.0, "leg_r"),
        WallaceRegion("Linkes Bein Rückseite", 9.0, "leg_l"),
    )

    object Wallace : GeneratorRule {
        override val id = "emergency.wallace"
        override val category = GeneratorCategory.Emergency
        override val title = "Neuner-Regel nach Wallace (KOF)"
        override val subtitle = "Verbrannte Körperoberfläche (Erwachsene), exakt in %"
        override val demand = Demand.Medium
        override val source = "AWMF S2k-Leitlinie Behandlung thermischer Verletzungen des Erwachsenen (Reg.-Nr. 044-001)"
        override val edition = "2021-02"
        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Ganze Regionen",
                prompt = "Verbrennung (Erwachsener): Kopf und Hals gesamt, Rumpf Vorderseite, Genitalregion. Berechne die KOF in %.",
                solutionSteps = "Kopf/Hals (9 %) + Rumpf vorne (18 %) + Genitalregion (1 %) = 28 %",
                finalAnswer = "28 %",
            ),
            WorkedExample(
                title = "Beispiel 2: Teilregionen (halbe Flächen)",
                prompt = "Verbrennung (Erwachsener): Gesicht/vorderer Kopf, rechter Arm Vorderseite, linkes Bein Vorderseite. Berechne die KOF in %.",
                solutionSteps = "Gesicht (4,5 %) + rechter Arm vorne (4,5 %) + linkes Bein vorne (9 %) = 18 %",
                finalAnswer = "18 %",
            ),
        )

        fun taskFor(regions: List<WallaceRegion>): GeneratedTask {
            require(regions.isNotEmpty()) { "At least one Wallace region required" }
            val total = regions.sumOf { it.kofPercent }
            val totalDisplay = if (total % 1.0 == 0.0) "${total.toInt()} %" else "${formatDe(total, 1)} %"
            val bulletList = regions.joinToString("\n") { "• ${it.label}" }
            val breakdown = regions.joinToString(" + ") { r ->
                val pct = if (r.kofPercent % 1.0 == 0.0) "${r.kofPercent.toInt()} %" else "${formatDe(r.kofPercent, 1)} %"
                "${r.label} ($pct)"
            }
            return GeneratedTask(
                prompt = "Thermische Verletzung beim Erwachsenen (Neuner-Regel nach Wallace).\n" +
                    "Betroffene Areale (Grad ≥ II):\n$bulletList\n\n" +
                    "Berechne die exakte verbrannte Körperoberfläche (KOF) in %.",
                inputSpec = GeneratorInputSpec.Number(label = "KOF", unit = "%", allowNegative = false, allowDecimal = true),
                expectedDisplay = "$totalDisplay (exakt)",
                solutionSteps = "$breakdown\nGesamt = $totalDisplay",
                expectedNumber = total,
                toleranceAbs = 0.0,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            val allByGroup = (wallaceFullRegions + wallaceHalfRegions).groupBy { it.groupKey }
            val selectedGroups = random.shuffled(allByGroup.keys.toList()).take(random.nextInt(2, 5))
            val picked = selectedGroups.map { group -> random.pick(allByGroup.getValue(group)) }
            return taskFor(picked)
        }
    }

    // --- 3. Schockindex ---

    object ShockIndex : GeneratorRule {
        override val id = "emergency.shock_index"
        override val category = GeneratorCategory.Emergency
        override val title = "Schockindex (Allgöwer)"
        override val subtitle = "HF / RR_syst, Toleranz ±0,05 (inkl. Betablocker-Hinweis)"
        override val demand = Demand.Easy
        override val source = "AWMF S3-Leitlinie Polytrauma (Reg.-Nr. 187-023) / Allgöwer & Burri"
        override val edition = "2022-12"

        const val BETABLOCKER_CAVEAT =
            "Hinweis: Unter Betablockern (sowie bei Herzschrittmachern, älteren Patienten oder trainierten Sportlern) " +
                "kann der Schockindex falsch-niedrig bzw. verfälscht sein, da die kompensatorische Tachykardie ausbleibt."

        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Physiologischer Schockindex",
                prompt = "Herzfrequenz 65/min, systolischer Blutdruck 130 mmHg. Berechne den Schockindex.",
                solutionSteps = "SI = HF / RR_syst = 65 / 130 = 0,50 (physiologisch: ca. 0,4–0,7).\n$BETABLOCKER_CAVEAT",
                finalAnswer = "0,50",
            ),
            WorkedExample(
                title = "Beispiel 2: Erhöhter Schockindex (Schockverdacht)",
                prompt = "Herzfrequenz 120/min, systolischer Blutdruck 80 mmHg. Berechne den Schockindex.",
                solutionSteps = "SI = 120 / 80 = 1,50 (≥ 1,0: deutlicher Hinweis auf hämodynamische Instabilität/Schock).\n$BETABLOCKER_CAVEAT",
                finalAnswer = "1,50",
            ),
        )

        fun taskFor(heartRate: Int, systolicBp: Int): GeneratedTask {
            val expected = shockIndex(heartRate = heartRate, systolicBp = systolicBp)
            val interpretation = when {
                expected >= 1.0 -> "≥ 1,0 (erhöht — Schockverdacht / kritische Instabilität)"
                expected > 0.7 -> "0,7–1,0 (grenzwertig / engmaschig beobachten)"
                else -> "≤ 0,7 (physiologischer Bereich)"
            }
            return GeneratedTask(
                prompt = "Vitalparameter: Herzfrequenz HF = $heartRate/min, systolischer Blutdruck RR_syst = $systolicBp mmHg.\n" +
                    "Berechne den Schockindex (SI).",
                inputSpec = GeneratorInputSpec.Number(label = "Schockindex", unit = "", allowNegative = false, allowDecimal = true),
                expectedDisplay = "${formatDe(expected, 2)} (±0,05)",
                solutionSteps = "SI = HF / RR_syst = $heartRate / $systolicBp = ${formatDe(expected, 2)}\nEinordnung: $interpretation",
                caveat = BETABLOCKER_CAVEAT,
                expectedNumber = expected,
                toleranceAbs = 0.05,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            val hf = 55 + random.nextInt(20) * 5 // 55..150 /min
            val rrSyst = 65 + random.nextInt(18) * 5 // 65..150 mmHg
            return taskFor(heartRate = hf, systolicBp = rrSyst)
        }
    }

    // --- 4. Wells-Score TVT ---

    data class WellsCriterion(
        val description: String,
        val points: Int,
    )

    val wellsCriteria: List<WellsCriterion> = listOf(
        WellsCriterion("Aktive Tumorerkrankung (Therapie laufend, < 6 Monate oder palliativ)", +1),
        WellsCriterion("Lähmung, Parese oder kürzliche Ruhigstellung der unteren Extremität", +1),
        WellsCriterion("Bettruhe > 3 Tage oder größere Operation innerhalb der letzten 12 Wochen", +1),
        WellsCriterion("Druckschmerzhaftigkeit entlang der tiefen Beinvenen", +1),
        WellsCriterion("Schwellung des gesamten Beins", +1),
        WellsCriterion("Unterschenkelumfangsdifferenz > 3 cm (im Seitenvergleich)", +1),
        WellsCriterion("Eindrückbares Ödem (stärker am symptomatischen Bein)", +1),
        WellsCriterion("Kollateralvenen (oberflächlich, nicht varikös)", +1),
        WellsCriterion("Frühere dokumentierte TVT", +1),
        WellsCriterion("Alternative Diagnose mindestens ebenso wahrscheinlich wie eine TVT", -2),
    )

    object WellsTvt : GeneratorRule {
        override val id = "emergency.wells_tvt"
        override val category = GeneratorCategory.Emergency
        override val title = "Wells-Score (TVT)"
        override val subtitle = "Tiefe Beinvenenthrombose, exakte Punktzahl (inkl. −2)"
        override val demand = Demand.Medium
        override val source = "AWMF S2k-Leitlinie Diagnostik und Therapie der Venenthrombose und Lungenembolie (Reg.-Nr. 065-002)"
        override val edition = "2023-02"
        override val workedExamples = listOf(
            WorkedExample(
                title = "Beispiel 1: Hohe TVT-Wahrscheinlichkeit (Score 3)",
                prompt = "Vorliegend: aktive Tumorerkrankung, Schwellung des gesamten Beins, eindrückbares Ödem. Keine wahrscheinlichere Alternativdiagnose.",
                solutionSteps = "+1 (Tumor) +1 (Schwellung gesamtes Bein) +1 (eindrückbares Ödem) = 3 Punkte\nScore ≥ 2 → TVT wahrscheinlich (Kompressionssonographie).",
                finalAnswer = "3 Punkte",
            ),
            WorkedExample(
                title = "Beispiel 2: Mit Alternativdiagnose (−2 Punkte)",
                prompt = "Vorliegend: Druckschmerzhaftigkeit entlang tiefer Beinvenen, aber eine Alternativdiagnose (z. B. Erysipel) ist ebenso wahrscheinlich.",
                solutionSteps = "+1 (Druckschmerzhaftigkeit) − 2 (Alternativdiagnose) = −1 Punkt\nScore < 2 → TVT unwahrscheinlich (D-Dimere).",
                finalAnswer = "−1 Punkt",
            ),
        )

        fun taskFor(presentCriteria: List<WellsCriterion>): GeneratedTask {
            val total = presentCriteria.sumOf { it.points }
            val bullets = if (presentCriteria.isEmpty()) {
                "• Keine Kriterien erfüllt"
            } else {
                presentCriteria.joinToString("\n") { "• ${it.description}" }
            }
            val breakdown = presentCriteria.joinToString("\n") { c ->
                val sign = if (c.points > 0) "+${c.points}" else "${c.points}"
                "$sign: ${c.description}"
            }
            val riskText = if (total >= 2) {
                "Score ≥ 2 → TVT wahrscheinlich (direkt Kompressionssonographie)"
            } else {
                "Score < 2 → TVT unwahrscheinlich (D-Dimere zur Ausschlussdiagnostik)"
            }
            return GeneratedTask(
                prompt = "Verdacht auf tiefe Beinvenenthrombose (TVT).\n" +
                    "Zutreffende Wells-Kriterien:\n$bullets\n\n" +
                    "Berechne den exakten Wells-Score (inkl. Vorzeichen).",
                inputSpec = GeneratorInputSpec.Number(label = "Wells-Score", unit = "Punkte", allowNegative = true, allowDecimal = false),
                expectedDisplay = "$total Punkte (exakt)",
                solutionSteps = "$breakdown\nGesamt = $total Punkte\n$riskText",
                expectedNumber = total.toDouble(),
                toleranceAbs = 0.0,
            )
        }

        override fun generate(random: LearningRandom): GeneratedTask {
            val positiveCriteria = wellsCriteria.filter { it.points > 0 }
            val altCriterion = wellsCriteria.first { it.points < 0 }
            val positiveCount = random.nextInt(1, 5) // 1..4 positive criteria
            val picked = random.shuffled(positiveCriteria).take(positiveCount).toMutableList()
            if (random.nextInt(10) < 4) { // ~40% include alternative diagnosis (-2)
                picked += altCriterion
            }
            return taskFor(picked)
        }
    }

    val all: List<GeneratorRule> = listOf(
        Gcs,
        Wallace,
        ShockIndex,
        WellsTvt,
    )
}
