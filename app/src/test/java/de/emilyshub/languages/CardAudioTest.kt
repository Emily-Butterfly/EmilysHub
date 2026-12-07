package de.emilyshub.languages

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestClock
import de.emilyshub.data.inMemoryDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.crypto.KeyGenerator

/**
 * Local encrypted card audio (SPEC.md §9, §15): AES-256-GCM storage, folder Abgleich importing/updating/removing audio
 * without touching it on single-file Abgleich, playback, card deletion, and cleanup after backup restore.
 */
@RunWith(AndroidJUnit4::class)
class CardAudioTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val database = inMemoryDatabase()
    private val clock = TestClock(Instant.parse("2026-12-07T08:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val player = FakeCardAudioPlayer()
    private val folders = mutableMapOf<String, FakeVocabFolder>()

    private fun newAudio(dir: File = File(temp.root, "card-audio")) =
        CardAudio(CardAudioStore({ dir }, { key }), player, Dispatchers.Unconfined)

    private fun newFlashcards(audio: CardAudio = newAudio()) = Flashcards(
        { database }, clock, FakeLessonDocuments(), Dispatchers.Unconfined,
        cardAudio = audio,
        vocabFolderAt = { folders[it] ?: VocabFolder.Empty },
    )

    @After
    fun close() {
        database.close()
    }

    @Test
    fun `CardAudioStore seals bytes with AES-GCM, rejects tampering and wrong keys, and cleans up`() {
        val dir = File(temp.root, "store")
        val store = CardAudioStore({ dir }, { key })
        val plain = FakeCardAudioPlayer.validBytes("v0039")

        store.write(42L, plain)
        assertTrue(store.has(42L))
        assertArrayEquals(plain, store.read(42L))

        val onDisk = File(dir, "card-42.aud").readBytes()
        assertFalse("plaintext must not appear on disk", String(onDisk).contains("v0039"))

        // Tampering flips GCM authentication -> read returns null.
        val tampered = onDisk.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0xFF).toByte() }
        File(dir, "card-42.aud").writeBytes(tampered)
        assertNull(store.read(42L))

        // Restore valid file and test another key -> rejected.
        store.write(42L, plain)
        val otherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertNull(CardAudioStore({ dir }, { otherKey }).read(42L))

        // keepOnly drops orphans and clearAll wipes everything.
        store.write(99L, FakeCardAudioPlayer.validBytes("v0099"))
        store.keepOnly(setOf(42L))
        assertTrue(store.has(42L))
        assertFalse(store.has(99L))
        store.clearAll()
        assertFalse(store.has(42L))
    }

    @Test
    fun `folder Abgleich imports audio for new and existing cards, detects updates and removals, and single-file sync keeps audio`() = runBlocking {
        val audio = newAudio()
        val cards = newFlashcards(audio)
        val arabic = database.languages().insertLanguage(Language(name = "Arabisch"))

        // Existing card without audio yet.
        val existingId = database.cards().insert(Card(languageId = arabic, front = "كَتَبَ", back = "schreiben", vocabKey = "v0001"))

        val mp3One = FakeCardAudioPlayer.validBytes("v0001-a")
        val mp3Two = FakeCardAudioPlayer.validBytes("v0002")
        val folder = FakeVocabFolder().apply {
            putText(
                "vokabeln.json",
                """
                {"vokabeln": [
                  {"id": "v0001", "ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "audio": "audio/v0001.mp3"},
                  {"id": "v0002", "ar_unvokalisiert": "قهوة", "ar_vokalisiert": "قَهْوَةٌ", "bedeutung": "der Kaffee", "audio": "audio/v0002.mp3"},
                  {"id": "v0003", "ar_unvokalisiert": "بيت", "bedeutung": "das Haus", "audio": null}
                ]}
                """.trimIndent(),
            )
            put("audio/v0001.mp3", mp3One)
            put("audio/v0002.mp3", mp3Two)
        }
        folders["tree://ws"] = folder

        val read = cards.readVocabFolder("tree://ws") as VocabFile.Read
        val plan = cards.reconciliation(arabic, read.vocabs, folderAddress = "tree://ws")
        assertEquals(2, plan.added.size)
        assertEquals(1, plan.addedAudio)
        assertEquals(1, plan.changed.size)
        assertEquals(listOf(FieldChange(VocabField.Audio, "", "audio/v0001.mp3")), plan.changed.single().fields)
        assertTrue(plan.missingAudio.isEmpty())
        assertTrue(plan.unplayableAudio.isEmpty())

        val taken = cards.takeOver(arabic, read.vocabs, emptySet(), bothWays = true, folderAddress = "tree://ws")
        assertEquals(VocabsTaken(created = 2, changed = 1, audioImported = 2), taken)
        assertTrue(audio.has(existingId))
        val coffeeId = database.cards().of(arabic).single { it.vocabKey == "v0002" }.id
        val houseId = database.cards().of(arabic).single { it.vocabKey == "v0003" }.id
        assertTrue(audio.has(coffeeId))
        assertFalse(audio.has(houseId))
        assertTrue(cards.observeHasAnyAudio(arabic).first())

        // Playing card audio plays the decrypted bytes via CardAudioPlayer.
        assertTrue(cards.playAudio(existingId, rate = 0.7f))
        assertEquals(listOf(FakeCardAudioPlayer.Played(mp3One, 0.7f)), player.played)

        // Re-syncing the exact same folder is up to date (0 changed).
        val secondPlan = cards.reconciliation(arabic, read.vocabs, folderAddress = "tree://ws")
        assertTrue(secondPlan.upToDate)
        assertEquals(3, secondPlan.unchanged)

        // Single-file sync (no folder) never touches or removes stored audio.
        val singleFileVocabs = (VocabFiles.read(
            """{"vokabeln": [{"id": "v0001", "ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "audio": null}]}""".toByteArray(),
        ) as VocabFile.Read).vocabs
        val singlePlan = cards.reconciliation(arabic, singleFileVocabs, folderAddress = null)
        assertTrue(singlePlan.upToDate)
        assertTrue(audio.has(existingId))

        // Replacing an MP3 and setting another entry's audio to null in the folder updates and removes cleanly.
        val mp3OneUpdated = FakeCardAudioPlayer.validBytes("v0001-b")
        folder.put("audio/v0001.mp3", mp3OneUpdated)
        folder.putText(
            "vokabeln.json",
            """
            {"vokabeln": [
              {"id": "v0001", "ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "audio": "audio/v0001.mp3"},
              {"id": "v0002", "ar_unvokalisiert": "قهوة", "ar_vokalisiert": "قَهْوَةٌ", "bedeutung": "der Kaffee", "audio": null}
            ]}
            """.trimIndent(),
        )
        val updatedRead = cards.readVocabFolder("tree://ws") as VocabFile.Read
        val updatePlan = cards.reconciliation(arabic, updatedRead.vocabs, folderAddress = "tree://ws")
        assertEquals(2, updatePlan.changed.size)
        assertEquals(FieldChange(VocabField.Audio, Reconciliation.EXISTING_AUDIO, "audio/v0001.mp3"), updatePlan.changed[0].fields.single())
        assertEquals(FieldChange(VocabField.Audio, Reconciliation.EXISTING_AUDIO, ""), updatePlan.changed[1].fields.single())

        val updatedTaken = cards.takeOver(arabic, updatedRead.vocabs, emptySet(), bothWays = true, folderAddress = "tree://ws")
        assertEquals(VocabsTaken(created = 0, changed = 2, audioImported = 1), updatedTaken)
        assertArrayEquals(mp3OneUpdated, audio.read(existingId))
        assertFalse(audio.has(coffeeId))

        // Deleting a card removes its local audio file too.
        cards.delete(existingId)
        assertFalse(audio.has(existingId))
        assertFalse(cards.observeHasAnyAudio(arabic).first())
    }

    @Test
    fun `missing folder file, missing audio, and unplayable audio are reported without losing cards`() = runBlocking {
        val audio = newAudio()
        val cards = newFlashcards(audio)
        val arabic = database.languages().insertLanguage(Language(name = "Arabisch"))

        folders["tree://empty"] = FakeVocabFolder()
        assertEquals(VocabFile.MissingInFolder, cards.readVocabFolder("tree://empty"))

        folders["tree://mixed"] = FakeVocabFolder().apply {
            putText(
                "vokabeln.json",
                """
                {"vokabeln": [
                  {"id": "v1", "ar_unvokalisiert": "كتب", "bedeutung": "schreiben", "audio": "audio/missing.mp3"},
                  {"id": "v2", "ar_unvokalisiert": "قهوة", "bedeutung": "der Kaffee", "audio": "audio/bad.mp3"},
                  {"id": "v3", "ar_unvokalisiert": "بيت", "bedeutung": "das Haus", "audio": "audio/huge.mp3"}
                ]}
                """.trimIndent(),
            )
            put("audio/bad.mp3", "NOT_AUDIO".toByteArray())
            put("audio/huge.mp3", ByteArray(CardAudio.MAX_BYTES + 1) { 'M'.code.toByte() })
        }

        val read = cards.readVocabFolder("tree://mixed") as VocabFile.Read
        val plan = cards.reconciliation(arabic, read.vocabs, folderAddress = "tree://mixed")
        assertEquals(3, plan.added.size)
        assertEquals(0, plan.addedAudio)
        assertEquals(listOf("v1"), plan.missingAudio.map { it.key })
        assertEquals(listOf("v2", "v3"), plan.unplayableAudio.map { it.key })

        val taken = cards.takeOver(arabic, read.vocabs, emptySet(), bothWays = false, folderAddress = "tree://mixed")
        assertEquals(VocabsTaken(created = 3, changed = 0, audioImported = 0), taken)
        assertFalse(cards.observeHasAnyAudio(arabic).first())
    }
}
