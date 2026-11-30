package de.emilyshub.speech

/**
 * The phone's speech output as a test sets it up: the [voices] without network it has, and what was [spoken], with which
 * voice, each at its rate of [rates] (#175).
 */
class FakeSpeech : Speech {
    val voices = mutableListOf<OfflineVoice>()
    val spoken = mutableListOf<Pair<String, String>>()
    val rates = mutableListOf<Float>()

    override suspend fun voices(): List<OfflineVoice> = voices.toList()

    override suspend fun speak(voice: String, text: String, rate: Float) {
        if (voices.any { it.name == voice }) {
            spoken += voice to text
            rates += rate
        }
    }

    /** How often what was read was stopped. */
    var stopped = 0

    override fun stop() {
        stopped++
    }
}
