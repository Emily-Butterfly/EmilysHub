package de.emilyshub.learningcore

import kotlin.random.Random

/**
 * Injectable source of randomness at the boundary of the learning core (ADR 0005; #194; #196),
 * so shuffling, exercise generators, and control-case selection can be tested deterministically.
 */
interface LearningRandom {
    /** A uniform integer in `0 until bound` (requires `bound > 0`). */
    fun nextInt(bound: Int): Int

    /** A uniform integer in `from until until` (requires `from < until`). */
    fun nextInt(from: Int, until: Int): Int {
        require(from < until) { "Invalid range [$from, $until)" }
        return from + nextInt(until - from)
    }

    /** A uniform double in `[0.0, 1.0)`. */
    fun nextDouble(): Double

    /** Returns a new list with the elements of [items] shuffled using Fisher-Yates. */
    fun <T> shuffled(items: List<T>): List<T> {
        if (items.size <= 1) return items.toList()
        val result = items.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = nextInt(i + 1)
            val tmp = result[i]
            result[i] = result[j]
            result[j] = tmp
        }
        return result
    }

    /** Picks one element uniformly from non-empty [items]. */
    fun <T> pick(items: List<T>): T {
        require(items.isNotEmpty()) { "Cannot pick from an empty list" }
        return items[nextInt(items.size)]
    }

    companion object {
        /** Production randomness backed by [Random.Default]. */
        val System: LearningRandom = KotlinLearningRandom(Random.Default)

        /** Deterministic randomness for tests and reproducible sequences, seeded with [seed]. */
        fun seeded(seed: Long): LearningRandom = KotlinLearningRandom(Random(seed))
    }
}

private class KotlinLearningRandom(private val delegate: Random) : LearningRandom {
    override fun nextInt(bound: Int): Int = delegate.nextInt(bound)
    override fun nextDouble(): Double = delegate.nextDouble()
}
