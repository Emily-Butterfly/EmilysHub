package de.emilyshub.languages

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Reading a Vokabeldatei (SPEC.md §15, Abgleich; #165). Robolectric, for Android's org.json. */
@RunWith(AndroidJUnit4::class)
class VocabFileTest {

    @Test
    fun `a vocable reads as a card, its kind the note, its root the Wurzel, its category the topic, all else passed over`() {
        val file = read(
            """
            {
              "meta": {"sprache": "Modernes Hocharabisch (Fusha)", "gesamt_neu": 2},
              "vokabeln": [
                {"ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ / يَكْتُبُ", "wurzel": "ك-ت-ب", "wortart": "Verb (Form I)",
                 "bedeutung": "schreiben", "kategorie": "Basis-Verben", "status": "bekannt", "fehler_zaehler": 3, "neu_vom_tutor": true},
                {"ar_unvokalisiert": "فانتا", "wurzel": "—", "wortart": "Eigenname", "bedeutung": "Fanta (Getränk)"},
                {"id": 61, "ar_unvokalisiert": "قهوة", "ar_vokalisiert": "  قَهْوَةٌ ", "bedeutung": "der Kaffee"}
              ]
            }
            """,
        )

        assertEquals(
            VocabFile.Read(
                listOf(
                    Vocab(1, "كتب", "كتب", "كَتَبَ / يَكْتُبُ", "schreiben", "Verb (Form I)", "Basis-Verben", root = "ك-ت-ب"),
                    Vocab(2, "فانتا", "فانتا", "فانتا", "Fanta (Getränk)", "Eigenname"),
                    Vocab(3, "61", "قهوة", "قَهْوَةٌ", "der Kaffee"),
                ),
            ),
            file,
        )
        assertEquals(true, (file as VocabFile.Read).vocabs[2].hasId)
        assertEquals("Verb (Form I) · Wurzel ك-ت-ب", file.vocabs[0].formerNote)
    }

    @Test
    fun `an entry without its writing or meaning, or with a field too long, does not read, and keys twice are left out`() {
        val file = read(
            """
            {"vokabeln": [
              {"ar_unvokalisiert": "بيت", "bedeutung": "das Haus"},
              {"ar_unvokalisiert": "باب"},
              {"bedeutung": "ohne Wort"},
              "kein Objekt",
              {"ar_unvokalisiert": "قلم", "bedeutung": "${"x".repeat(Card.BACK_MAX + 1)}"},
              {"ar_unvokalisiert": "درس", "bedeutung": "lernen", "kategorie": "${"k".repeat(Topic.NAME_MAX + 1)}"},
              {"ar_unvokalisiert": "أفضل", "bedeutung": "ich bevorzuge"},
              {"ar_unvokalisiert": "أفضل", "bedeutung": "besser"},
              {"id": "v1", "ar_unvokalisiert": "شمس", "bedeutung": "die Sonne"},
              {"id": "v1", "ar_unvokalisiert": "قمر", "bedeutung": "der Mond"},
              {"ar_unvokalisiert": "نجم", "bedeutung": "der Stern", "wurzel": "${"ن".repeat(Card.ROOT_MAX + 1)}"}
            ]}
            """,
        ) as VocabFile.Read

        assertEquals(listOf("بيت"), file.vocabs.map { it.key })
        assertEquals(listOf(2, 3, 4, 5, 6, 11), file.unreadable)
        assertEquals(listOf(7, 8, 9, 10), file.duplicate)
    }

    @Test
    fun `a file too large, with too many vocables, or no object with a list vokabeln is refused`() {
        assertEquals(VocabFile.TooLarge, VocabFiles.read(ByteArray(VocabFiles.MAX_BYTES + 1) { ' '.code.toByte() }))
        val many = List(VocabFiles.MAX_VOCABS + 1) { """{"ar_unvokalisiert": "w$it", "bedeutung": "b"}""" }.joinToString(",")
        assertEquals(VocabFile.TooMany, read("""{"vokabeln": [$many]}"""))
        assertEquals(VocabFile.NotVocabFile, read("kitab;Buch"))
        assertEquals(VocabFile.NotVocabFile, read("""[{"ar_unvokalisiert": "كتب", "bedeutung": "schreiben"}]"""))
        assertEquals(VocabFile.NotVocabFile, read("""{"woerter": []}"""))
        assertEquals(VocabFile.NotVocabFile, read("""{"vokabeln": [ """))
        assertEquals(VocabFile.NotVocabFile, VocabFiles.read(byteArrayOf(0xC3.toByte(), 0x28)))
        // A byte order mark ahead of it is no reason.
        assertEquals(1, (read("\uFEFF{\"vokabeln\": [{\"ar_unvokalisiert\": \"كتب\", \"bedeutung\": \"schreiben\"}]}") as VocabFile.Read).vocabs.size)
    }

    @Test
    fun `an optional relative audio path is read, null stays absent, and unsafe paths are ignored`() {
        val file = read(
            """
            {"vokabeln": [
              {"id": "v0039", "ar_unvokalisiert": "كتب", "bedeutung": "schreiben", "audio": "audio/v0039.mp3"},
              {"id": "v0040", "ar_unvokalisiert": "قهوة", "bedeutung": "der Kaffee", "audio": null},
              {"id": "v0041", "ar_unvokalisiert": "بيت", "bedeutung": "das Haus", "audio": "audio\\v0041.mp3"},
              {"id": "v0042", "ar_unvokalisiert": "شمس", "bedeutung": "die Sonne", "audio": "../secret.mp3"},
              {"id": "v0043", "ar_unvokalisiert": "قمر", "bedeutung": "der Mond", "audio": "/abs/v0043.mp3"}
            ]}
            """,
        ) as VocabFile.Read

        assertEquals(
            listOf("audio/v0039.mp3", null, "audio/v0041.mp3", null, null),
            file.vocabs.map { it.audio },
        )
    }

    private fun read(json: String): VocabFile = VocabFiles.read(json.trimIndent().toByteArray())
}
