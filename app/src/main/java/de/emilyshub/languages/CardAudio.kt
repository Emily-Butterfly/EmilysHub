package de.emilyshub.languages

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.CoroutineContext

/**
 * A folder chosen in Android's folder dialog holding a Vokabeldatei (`vokabeln.json`) and the audio files it names
 * (SPEC.md §15, Abgleich). Only read, never kept.
 */
interface VocabFolder {
    /**
     * Reads the file at the relative [path] (segments separated by `/`, e.g. `audio/v0039.mp3`), at most [limit] bytes
     * of it; none if it is not there, is a folder, or cannot be read.
     */
    suspend fun read(path: String, limit: Int): ByteArray?

    companion object {
        /** A folder with nothing in it, as when no folder port is wired. */
        val Empty: VocabFolder = object : VocabFolder {
            override suspend fun read(path: String, limit: Int): ByteArray? = null
        }
    }
}

/**
 * A folder chosen through Android's Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`), at [tree]: walks relative
 * paths under it and caches each directory listing for the life of one Abgleich so reading many audio files queries
 * each folder only once.
 */
class DocumentVocabFolder(
    context: Context,
    private val tree: Uri,
    private val io: CoroutineContext = Dispatchers.IO,
) : VocabFolder {
    private val resolver = context.contentResolver
    private val rootId = DocumentsContract.getTreeDocumentId(tree)
    private val directories = mutableMapOf<String, List<Entry>>()

    override suspend fun read(path: String, limit: Int): ByteArray? = withContext(io) {
        val segments = path.split('/').filter(String::isNotEmpty)
        if (segments.isEmpty()) return@withContext null
        runCatching {
            var currentId = rootId
            for (index in 0 until segments.lastIndex) {
                val child = findChild(currentId, segments[index], directory = true) ?: return@runCatching null
                currentId = child.documentId
            }
            val file = findChild(currentId, segments.last(), directory = false) ?: return@runCatching null
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, file.documentId)
            resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(CHUNK)
                while (buffer.size() < limit) {
                    val read = input.read(chunk, 0, minOf(CHUNK, limit - buffer.size()))
                    if (read < 0) break
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
        }.getOrNull()
    }

    /** The child of [parentId] named [name] (exact match first, else ignoring case), a directory or a file as asked. */
    private fun findChild(parentId: String, name: String, directory: Boolean): Entry? {
        val entries = childrenOf(parentId).filter { it.directory == directory }
        return entries.firstOrNull { it.name == name } ?: entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

    private fun childrenOf(parentId: String): List<Entry> = synchronized(directories) {
        directories.getOrPut(parentId) {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE)
            resolver.query(uri, columns, null, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0) ?: continue
                        val id = cursor.getString(1) ?: continue
                        val mime = cursor.getString(2)
                        add(Entry(name, id, directory = mime == Document.MIME_TYPE_DIR))
                    }
                }
            }.orEmpty()
        }
    }

    private data class Entry(val name: String, val documentId: String, val directory: Boolean)

    private companion object {
        const val CHUNK = 64 * 1024
    }
}

/**
 * Local-only encrypted storage for imported audio files of vocabulary cards (SPEC.md §9, §15): each card's audio in a
 * file of its own (`card-<id>.aud`) in [folder], sealed with AES-256-GCM under [key] and bound to its filename so no
 * file stands in for another. Never written in plain text, and not part of backups; restored devices sync the folder
 * again. Blocking: call off the main thread.
 */
class CardAudioStore(private val folder: () -> File, private val key: () -> SecretKey) {
    /** Keeps [plain] encrypted for card [cardId], replacing any earlier audio of it. */
    fun write(cardId: Long, plain: ByteArray) {
        val name = fileName(cardId)
        val dir = folder().apply { mkdirs() }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, ByteArray(IV_BYTES).also(random::nextBytes)))
            updateAAD(name.toByteArray())
        }
        val sealed = cipher.iv + cipher.doFinal(plain)
        val temp = File(dir, name + TEMP)
        try {
            FileOutputStream(temp).use { out ->
                out.write(sealed)
                out.fd.sync()
            }
            Files.move(temp.toPath(), File(dir, name).toPath(), ATOMIC_MOVE)
        } catch (e: java.io.IOException) {
            temp.delete()
            throw e
        }
    }

    /** The audio kept for card [cardId], decrypted; none if missing, damaged, or under another key. */
    fun read(cardId: Long): ByteArray? {
        if (cardId <= 0L) return null
        val name = fileName(cardId)
        val file = File(folder(), name)
        if (!file.isFile) return null
        val sealed = file.readBytes()
        if (sealed.size < IV_BYTES + TAG_BITS / 8) return null
        return try {
            Cipher.getInstance(TRANSFORMATION).run {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
                updateAAD(name.toByteArray())
                doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
            }
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    /** Whether card [cardId] has an encrypted audio file stored. */
    fun has(cardId: Long): Boolean = cardId > 0L && File(folder(), fileName(cardId)).isFile

    /** Deletes the audio file of card [cardId], if any. */
    fun delete(cardId: Long) {
        if (cardId > 0L) File(folder(), fileName(cardId)).delete()
    }

    /** Deletes all audio files except those of [validCardIds], and any leftover temp files. */
    fun keepOnly(validCardIds: Set<Long>) {
        val dir = folder()
        if (!dir.isDirectory) return
        val kept = validCardIds.mapTo(mutableSetOf(), ::fileName)
        dir.listFiles().orEmpty().forEach { file ->
            if (file.name.endsWith(TEMP) || (NAME.matches(file.name) && file.name !in kept)) {
                file.delete()
            }
        }
    }

    /** Deletes every stored card audio file, as after restoring a backup whose card ids may belong to other cards. */
    fun clearAll() = keepOnly(emptySet())

    private fun fileName(cardId: Long): String {
        require(cardId > 0L) { "Not a card id: $cardId" }
        return "card-$cardId$SUFFIX"
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val SUFFIX = ".aud"
        private const val TEMP = ".tmp"
        private val NAME = Regex("card-[1-9][0-9]*\\.aud")
        private val random = SecureRandom()
    }
}

/** Validates and plays decrypted audio bytes in memory, never writing plain text to disk (SPEC.md §9, §15). */
interface CardAudioPlayer {
    /** Whether Android finds playable audio in [bytes]. */
    fun isPlayable(bytes: ByteArray): Boolean

    /** Plays [bytes] at [rate] times usual speed (slower below 1 for "Langsamer"); stops any earlier playback. */
    suspend fun play(bytes: ByteArray, rate: Float = 1f)

    /** Stops current playback and releases its resources. */
    fun stop()
}

/**
 * [CardAudioPlayer] using Android's [MediaPlayer] and [MediaMetadataRetriever] over an in-memory [MediaDataSource]
 * (API 23+, minSdk is 30), so decrypted audio never touches storage.
 */
class AndroidCardAudioPlayer(private val io: CoroutineContext = Dispatchers.IO) : CardAudioPlayer {
    private val lock = Any()
    private var current: MediaPlayer? = null
    private var generation = 0L

    override fun isPlayable(bytes: ByteArray): Boolean = bytes.isNotEmpty() && runCatching {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(ByteArrayMediaDataSource(bytes))
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        }
    }.getOrDefault(false)

    override suspend fun play(bytes: ByteArray, rate: Float) {
        val ticket = synchronized(lock) {
            releaseLocked()
            ++generation
        }
        val prepared = withContext(io) {
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(AUDIO_ATTRIBUTES)
                    setDataSource(ByteArrayMediaDataSource(bytes))
                    setOnCompletionListener { finished -> releaseIfCurrent(finished) }
                    setOnErrorListener { failed, _, _ ->
                        releaseIfCurrent(failed)
                        true
                    }
                    prepare()
                }
            }.getOrNull()
        } ?: return

        synchronized(lock) {
            if (generation != ticket) {
                runCatching { prepared.release() }
                return
            }
            current = prepared
            runCatching {
                if (rate != 1f) {
                    runCatching { prepared.playbackParams = prepared.playbackParams.setSpeed(rate.coerceIn(0.5f, 2f)) }
                }
                if (!prepared.isPlaying) prepared.start()
            }.onFailure {
                releaseIfCurrent(prepared)
            }
        }
    }

    override fun stop() {
        synchronized(lock) {
            generation++
            releaseLocked()
        }
    }

    private fun releaseIfCurrent(player: MediaPlayer) {
        synchronized(lock) {
            if (current === player) current = null
        }
        runCatching { player.release() }
    }

    private fun releaseLocked() {
        val previous = current
        current = null
        if (previous != null) {
            runCatching {
                if (previous.isPlaying) previous.stop()
            }
            runCatching { previous.release() }
        }
    }

    private companion object {
        val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}

/** Exposes an in-memory [ByteArray] directly to Android's media APIs without creating any file on disk. */
private class ByteArrayMediaDataSource(private val data: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0 || position >= data.size) return -1
        val count = minOf(size.toLong(), data.size - position).toInt()
        System.arraycopy(data, position.toInt(), buffer, offset, count)
        return count
    }

    override fun getSize(): Long = data.size.toLong()

    override fun close() = Unit
}

/**
 * Local encrypted audio for vocabulary cards (SPEC.md §15): stored in [store], validated and played in memory by
 * [player], and observed reactively as audio files are imported, updated, or deleted.
 */
class CardAudio(
    private val store: CardAudioStore,
    private val player: CardAudioPlayer,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val changes = MutableStateFlow(0L)

    /** Whether [bytes] holds playable audio within [MAX_BYTES]. */
    fun isPlayable(bytes: ByteArray): Boolean = bytes.size in 1..MAX_BYTES && player.isPlayable(bytes)

    /** Whether card [cardId] has audio stored. */
    suspend fun has(cardId: Long): Boolean = withContext(io) { store.has(cardId) }

    /** Whether card [cardId] has audio stored, updating as audio changes. */
    fun observeHas(cardId: Long): Flow<Boolean> = changes.map { store.has(cardId) }.distinctUntilChanged().flowOn(io)

    /** Whether any card of [cardIds] has audio stored, updating as cards or audio change. */
    fun observeHasAny(cardIds: Flow<List<Long>>): Flow<Boolean> =
        combine(cardIds, changes) { ids, _ -> ids.any(store::has) }.distinctUntilChanged().flowOn(io)

    /** The decrypted audio of card [cardId]; none if absent or unreadable. */
    suspend fun read(cardId: Long): ByteArray? = withContext(io) { store.read(cardId) }

    /** Stores [bytes] encrypted for card [cardId]. */
    suspend fun save(cardId: Long, bytes: ByteArray) = withContext(io + NonCancellable) {
        store.write(cardId, bytes)
        changes.value++
    }

    /** Deletes any audio stored for card [cardId]. */
    suspend fun delete(cardId: Long) = withContext(io + NonCancellable) {
        if (store.has(cardId)) {
            store.delete(cardId)
            changes.value++
        }
    }

    /** Deletes orphaned audio files whose card no longer exists. */
    suspend fun clearUp(validCardIds: Set<Long>) = withContext(io + NonCancellable) {
        store.keepOnly(validCardIds)
    }

    /** Deletes every local card audio file, as when a backup replaces the database. */
    suspend fun clearAll() = withContext(io + NonCancellable) {
        store.clearAll()
        changes.value++
    }

    /** Plays the audio of card [cardId] at [rate] times usual speed; whether the card had audio to play. */
    suspend fun play(cardId: Long, rate: Float = 1f): Boolean {
        val bytes = read(cardId) ?: return false
        player.play(bytes, rate)
        return true
    }

    /** Stops any playing card audio. */
    fun stop() = player.stop()

    companion object {
        /** The largest audio file accepted for a single vocabulary card: 2 MB. */
        const val MAX_BYTES = 2 * 1024 * 1024
    }
}
