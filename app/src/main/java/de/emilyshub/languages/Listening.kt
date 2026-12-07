package de.emilyshub.languages

import de.emilyshub.speech.OfflineVoice
import kotlin.math.abs

/**
 * How the practice of a language asks its cards (SPEC.md §15; #175): [Reading], the question shown; [Listening], the
 * Hör-Abfrage, its front only read aloud by the language's voice, not shown; [VoiceGone], reading again, as listening
 * was chosen but its voice is no longer on the phone, which the practice says once.
 */
enum class Asking(val listens: Boolean) {
    Reading(listens = false),
    Listening(listens = true),
    VoiceGone(listens = false),
}

/**
 * The Hör-Abfrage of a language (SPEC.md §15; #175): optional, only with a voice without network chosen for it (#157),
 * and with a slower rate for "Langsamer", one fixed step per language of [SLOWER].
 */
object Listening {
    /** The rates "Langsamer" may read at, in percent of the usual one. */
    val SLOWER = listOf(50, 60, 70, 80, 90)

    /** The rate "Langsamer" reads at until chosen otherwise, in percent. */
    const val SLOWER_DEFAULT = 70

    /** Whether listening is offered for a language with [voice] chosen or imported card audio ([hasAudio]). */
    fun offered(voice: String?, voices: List<OfflineVoice>, hasAudio: Boolean = false): Boolean =
        hasAudio || (voice != null && voices.any { it.name == voice })

    /**
     * How the practice asks, [listening] chosen for a language with the voice [voice] and/or imported card audio
     * ([hasAudio]), of [voices] on the phone; none while listening is chosen and the voices are not known yet (when a
     * voice is chosen or no card audio is present), so that no card is shown before it is known.
     * No voices at all is no proof the chosen one is gone, as the speech output gives none also when it has not answered
     * or failed: the practice then reads, this once, and listening stays chosen; only with voices that lack the chosen
     * one is it [Asking.VoiceGone].
     */
    fun asking(listening: Boolean, voice: String?, voices: List<OfflineVoice>?, hasAudio: Boolean = false): Asking? = when {
        !listening -> Asking.Reading
        hasAudio -> if (voice == null || voices != null) Asking.Listening else null
        voices == null -> null
        voices.isEmpty() -> Asking.Reading
        offered(voice, voices) -> Asking.Listening
        else -> Asking.VoiceGone
    }

    /** The step of [SLOWER] nearest to [percent], as one from elsewhere, a backup say, may be any number; halfway, the faster. */
    fun slower(percent: Int): Int = SLOWER.asReversed().minBy { abs(it - percent) }

    /** The rate "Langsamer" reads at, [percent] as [slower] has it, as a factor of the usual rate. */
    fun rate(percent: Int): Float = slower(percent) / 100f
}
