package de.emilyshub.languages

/**
 * In-memory [VocabFolder] for tests: holds relative paths (such as `vokabeln.json` and `audio/v0039.mp3`) mapped to
 * their raw bytes.
 */
class FakeVocabFolder(initial: Map<String, ByteArray> = emptyMap()) : VocabFolder {
    val files = initial.toMutableMap()

    fun put(path: String, bytes: ByteArray) {
        files[path] = bytes
    }

    fun putText(path: String, text: String) {
        files[path] = text.toByteArray()
    }

    override suspend fun read(path: String, limit: Int): ByteArray? =
        files[path]?.let { if (it.size <= limit) it else it.copyOf(limit) }
}

/**
 * In-memory [CardAudioPlayer] for Robolectric tests: accepts bytes starting with [VALID_PREFIX] (default `"MP3"`) as
 * playable audio, and records every playback call and stop call.
 */
class FakeCardAudioPlayer(private val validator: (ByteArray) -> Boolean = { it.startsWithPrefix(VALID_PREFIX) }) : CardAudioPlayer {
    data class Played(val bytes: ByteArray, val rate: Float) {
        override fun equals(other: Any?): Boolean =
            other is Played && bytes.contentEquals(other.bytes) && rate == other.rate

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + rate.hashCode()
    }

    val played = mutableListOf<Played>()
    var stops = 0

    override fun isPlayable(bytes: ByteArray): Boolean = bytes.isNotEmpty() && validator(bytes)

    override suspend fun play(bytes: ByteArray, rate: Float) {
        played += Played(bytes.copyOf(), rate)
    }

    override fun stop() {
        stops++
    }

    companion object {
        val VALID_PREFIX = "MP3".toByteArray()

        fun validBytes(tag: String = "audio"): ByteArray = VALID_PREFIX + ":$tag".toByteArray()

        private fun ByteArray.startsWithPrefix(prefix: ByteArray): Boolean =
            size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }
    }
}
