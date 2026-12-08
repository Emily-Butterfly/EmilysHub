package de.emilyshub.languages

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import de.emilyshub.data.InputText
import de.emilyshub.ledger.Money
import java.io.Serializable
import java.time.LocalDate
import java.util.Locale

/**
 * A language taught (SPEC.md §15): by its [name], which no other reads the same as. Archived, it is offered no more,
 * and its sessions and cards stay, its cards not asked.
 */
@Entity(tableName = "languages")
data class Language(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    /** How many new cards of the Vokabeltrainer a day's workload takes at most (SPEC.md §15), of [NEW_CARDS]. */
    @ColumnInfo(name = "new_cards_per_day", defaultValue = "10") val newCardsPerDay: Int = NEW_CARDS_DEFAULT,
    /**
     * The name of the voice of the phone's speech output that reads its cards aloud (SPEC.md §15; #157), one that needs
     * no network; none until one is chosen, and then nothing is read.
     */
    val voice: String? = null,
    /**
     * Whether the practice of its cards asks for the answer typed rather than uncovered (SPEC.md §15; #153): uncovered
     * until chosen otherwise.
     */
    @ColumnInfo(name = "typed_answers", defaultValue = "0") val typedAnswers: Boolean = false,
    /**
     * When the side in the language is asked without its vowel marks, uncovered with them (SPEC.md §15; #154): never
     * until chosen, for sure cards only, or always (#174).
     */
    @ColumnInfo(name = "vowel_marks_hidden", defaultValue = "'never'") val vowelMarksHidden: VowelMarksHidden = VowelMarksHidden.Never,
    /** How many ways of its cards a day's workload asks at most (SPEC.md §15; #156), of [DailyLimits.PER_LANGUAGE]; none, no limit. */
    @ColumnInfo(name = "daily_limit") val dailyLimit: Int? = null,
    /**
     * Whether its cards show their Wurzel, in the editor, the practice and the search (SPEC.md §15; #172); none until
     * chosen or a Vokabeldatei with roots taken over, and then as [Roots.shownByDefault] has it by its name.
     */
    @ColumnInfo(name = "show_roots") val showRoots: Boolean? = null,
    /**
     * Whether its practice is the Hör-Abfrage, its front read aloud by its [voice] and not shown (SPEC.md §15; #175):
     * reading until chosen, and again once the voice is gone.
     */
    @ColumnInfo(name = "listening", defaultValue = "0") val listening: Boolean = false,
    /** The rate "Langsamer" reads at in the Hör-Abfrage, in percent of the usual one, of [Listening.SLOWER] (#175). */
    @ColumnInfo(name = "slower_percent", defaultValue = "70") val slowerPercent: Int = Listening.SLOWER_DEFAULT,
    /** Whether the Hör-Abfrage asks for the heard target language typed instead of the German meaning (#203). */
    @ColumnInfo(name = "listening_target", defaultValue = "0") val listeningTarget: Boolean = false,
    /** Whether Arabic vowel marks & Shadda count strictly when typing the heard target language (#203). */
    @ColumnInfo(name = "listening_strict_marks", defaultValue = "0") val listeningStrictMarks: Boolean = false,
) {
    /** Whether its cards show their Wurzel (#172): as chosen, else for Arabic only. */
    val rootsShown: Boolean get() = showRoots ?: Roots.shownByDefault(name)

    companion object {
        /** The longest a language's name may be, in characters. */
        const val NAME_MAX = 50

        /** How many new cards a day may take. */
        val NEW_CARDS = 0..50

        /** How many new cards a day a language takes until set otherwise. */
        const val NEW_CARDS_DEFAULT = 10

        /**
         * The language a keyboard is asked for to type in the language named [name] (#153): the one called so in German
         * or English (#175), as for its voices ([isCalled], #157); none for a name that is no language, as nowhere else does a
         * language have a code.
         */
        fun keyboardLocale(name: String): Locale? {
            if (name.isBlank()) return null
            return Locale.getISOLanguages().map(Locale::forLanguageTag).firstOrNull { isCalled(it, name) }
        }

        /**
         * Whether [locale] speaks the language named [name] (#157, #175): its language called so in German, as the app
         * is, or in English, so that "Thai" counts as "Thailändisch" and "Arabic" as "Arabisch".
         */
        fun isCalled(locale: Locale, name: String): Boolean {
            val wanted = name.trim()
            return wanted.isNotEmpty() && listOf(Locale.GERMAN, Locale.ENGLISH).any { locale.getDisplayLanguage(it).equals(wanted, ignoreCase = true) }
        }
    }
}

/**
 * A teacher (SPEC.md §15): by [name], with a [note], teaching one language or more ([TeacherLanguage]). Archived, they
 * are offered no more, and their sessions stay.
 */
@Entity(tableName = "teachers")
data class Teacher(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
) {
    companion object {
        /** The longest a teacher's name may be, in characters. */
        const val NAME_MAX = 80

        /** The longest a teacher's note may be, in characters. */
        const val NOTE_MAX = 1000
    }
}

/** That the teacher [teacherId] teaches the language [languageId]. Gone with either; a language with sessions never goes. */
@Entity(
    tableName = "teacher_languages",
    primaryKeys = ["teacher_id", "language_id"],
    foreignKeys = [
        ForeignKey(entity = Teacher::class, parentColumns = ["id"], childColumns = ["teacher_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Language::class, parentColumns = ["id"], childColumns = ["language_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("language_id")],
)
data class TeacherLanguage(
    @ColumnInfo(name = "teacher_id") val teacherId: Long,
    @ColumnInfo(name = "language_id") val languageId: Long,
)

/**
 * A session of a language held (SPEC.md §15), called a lesson here so as not to be taken for an editor's session: on
 * [date], for [minutes], of the language [languageId] with the teacher [teacherId], what it cost if known ([priceCents];
 * for the evaluation only, never a booking) and a [note] in Markdown. Neither its language nor its teacher can be deleted
 * while it is there.
 */
@Entity(
    tableName = "lessons",
    foreignKeys = [
        ForeignKey(entity = Language::class, parentColumns = ["id"], childColumns = ["language_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = Teacher::class, parentColumns = ["id"], childColumns = ["teacher_id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("language_id"), Index("teacher_id")],
)
data class Lesson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val minutes: Int,
    @ColumnInfo(name = "language_id") val languageId: Long,
    @ColumnInfo(name = "teacher_id") val teacherId: Long,
    @ColumnInfo(name = "price_cents") val priceCents: Long? = null,
    val note: String = "",
)

/** What keeps a [LessonDraft] from being saved, each shown at its field in the editor. */
enum class LessonProblem {
    DateMissing,
    MinutesInvalid,
    LanguageMissing,
    TeacherMissing,
    PriceInvalid,
    NoteTooLong,

    /** Its language is archived or gone, and it was not the one saved: only when saving, by [Languages.save]. */
    LanguageNotOffered,

    /** Its teacher is archived, gone or does not teach its language, and was not the one saved: only when saving. */
    TeacherNotOffered,

    /** A topic typed is missing or too long as a name. */
    TopicInvalid,

    /**
     * A topic chosen or typed is not of its language, or is gone, or is of an exam taken, and it was not saved with it:
     * only when saving.
     */
    TopicNotOffered,

    /** More attachments than a lesson may have ([LessonFiles.MAX_ATTACHMENTS]). */
    TooManyAttachments,
}

/**
 * A lesson as typed into its editor (SPEC.md §15): its [date], its [minutes] as typed, its language and teacher, a
 * [price] in euros with a comma, none if left empty, its [note], and the topics it treated: those of its language
 * chosen ([topicIds]) and those typed anew ([newTopics]), which saving puts on the language's list; and its photos and
 * PDFs ([attachments]), in order. Serializable, so that the editor keeps it.
 */
data class LessonDraft(
    val date: LocalDate?,
    val minutes: String = "",
    val languageId: Long? = null,
    val teacherId: Long? = null,
    val price: String = "",
    val note: String = "",
    val topicIds: Set<Long> = emptySet(),
    val newTopics: List<String> = emptyList(),
    val attachments: List<AttachmentRef> = emptyList(),
) : Serializable {

    /** Whether it has topics, chosen or typed. */
    val hasTopics: Boolean get() = topicIds.isNotEmpty() || newTopics.isNotEmpty()

    /** Of the language [id]: another loses its topics, which are those of the language it had. */
    fun withLanguage(id: Long): LessonDraft =
        if (id == languageId) this else copy(languageId = id, topicIds = emptySet(), newTopics = emptyList())

    /** Its note as it is saved. */
    val cleanedNote: String get() = InputText.multiLine(note)

    /** As it is saved: its note cleaned, the minutes and price without spaces around them. */
    fun cleaned() = copy(minutes = minutes.trim(), price = price.trim(), note = cleanedNote)

    /** Its price in cents; none if left empty or not a price. */
    val priceCents: Long? get() = price.takeIf { it.isNotBlank() }?.let(Money::parse)

    private val minutesValue: Int? get() = minutes.trim().toIntOrNull()?.takeIf { it in MINUTES }

    /** What keeps it from being saved; none if it can be. */
    val problems: Set<LessonProblem>
        get() = buildSet {
            if (date == null) add(LessonProblem.DateMissing)
            if (minutesValue == null) add(LessonProblem.MinutesInvalid)
            if (languageId == null) add(LessonProblem.LanguageMissing)
            if (teacherId == null) add(LessonProblem.TeacherMissing)
            if (price.isNotBlank() && Money.parse(price) == null) add(LessonProblem.PriceInvalid)
            if (InputText.lengthOf(cleanedNote) > NOTE_MAX) add(LessonProblem.NoteTooLong)
            if (newTopics.any { InputText.nameProblem(it, Topic.NAME_MAX, emptyList()) != null }) add(LessonProblem.TopicInvalid)
            if (attachments.size > LessonFiles.MAX_ATTACHMENTS) add(LessonProblem.TooManyAttachments)
        }

    /** The lesson it saves as, under [id]; only without [problems]. */
    fun toLesson(id: Long = 0): Lesson {
        require(problems.isEmpty()) { "Invalid lesson: $problems" }
        return Lesson(
            id = id, date = checkNotNull(date), minutes = checkNotNull(minutesValue), languageId = checkNotNull(languageId),
            teacherId = checkNotNull(teacherId), priceCents = priceCents, note = cleanedNote,
        )
    }

    companion object {
        /** How long a lesson may be, in minutes: up to a whole day. */
        val MINUTES = 1..1440

        /** The lengths offered at a tap (SPEC.md §15). */
        val QUICK_MINUTES = listOf(30, 45, 60, 90)

        /** The longest a lesson's note may be, in characters (SPEC.md §15). */
        const val NOTE_MAX = 100_000

        /** [lesson] as its editor opens it, with the topics [topicIds] it treated and its [attachments]. */
        fun of(lesson: Lesson, topicIds: Set<Long> = emptySet(), attachments: List<AttachmentRef> = emptyList()) = LessonDraft(
            date = lesson.date, minutes = lesson.minutes.toString(), languageId = lesson.languageId, teacherId = lesson.teacherId,
            price = lesson.priceCents?.let(Money::typed).orEmpty(), note = lesson.note, topicIds = topicIds,
            attachments = attachments,
        )
    }
}

/**
 * A lesson being edited (SPEC.md §15): a new one ([New]), or the one saved under [id] as it was when the editor opened
 * ([original]). Serializable, so that the editor keeps it.
 */
data class LessonEditing(val id: Long?, val original: LessonDraft?) : Serializable {
    companion object {
        val New = LessonEditing(id = null, original = null)
    }
}

/** What keeps a [TeacherDraft] from being saved (SPEC.md §15), each shown at its field in the editor. */
enum class TeacherProblem {
    NameMissing,
    NameTooLong,
    NoteTooLong,
    LanguagesMissing,
}

/** A teacher as typed into their editor: [name], [note] and the languages they teach. Serializable, so the editor keeps it. */
data class TeacherDraft(val name: String = "", val note: String = "", val languageIds: Set<Long> = emptySet()) : Serializable {
    /** Their name on a single line, as it is saved. */
    val cleanedName: String get() = InputText.singleLine(name)

    /** Their note as it is saved. */
    val cleanedNote: String get() = InputText.multiLine(note)

    /** As they are saved: their name and note cleaned. */
    fun cleaned() = copy(name = cleanedName, note = cleanedNote)

    /** What keeps their name from being saved; none if it can be. */
    val nameProblem: TeacherProblem?
        get() = when {
            !InputText.isVisible(cleanedName) -> TeacherProblem.NameMissing
            InputText.lengthOf(cleanedName) > Teacher.NAME_MAX -> TeacherProblem.NameTooLong
            else -> null
        }

    /** What keeps them from being saved; none if they can be. */
    val problems: Set<TeacherProblem>
        get() = buildSet {
            nameProblem?.let(::add)
            if (InputText.lengthOf(cleanedNote) > Teacher.NOTE_MAX) add(TeacherProblem.NoteTooLong)
            if (languageIds.isEmpty()) add(TeacherProblem.LanguagesMissing)
        }
}

/** A teacher being edited: a new one ([New]), or the one saved under [id]. Serializable, so that the editor keeps it. */
data class TeacherEditing(val id: Long?, val original: TeacherDraft?) : Serializable {
    companion object {
        val New = TeacherEditing(id = null, original = null)
    }
}
