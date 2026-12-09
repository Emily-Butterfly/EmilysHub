package de.emilyshub.learning

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.ReviewLogEntry
import de.emilyshub.learningcore.Subquestion
import de.emilyshub.learningcore.SubquestionPlan
import java.time.Instant
import java.time.LocalDate

/**
 * A nestable folder (**Ordner**) for organizing **Fächer** in **Lernen** (#216), e.g. Klinik → Chirurgie.
 * Deleting a folder lifts its direct child folders and subjects one level up (`ON DELETE SET NULL`).
 */
@Entity(
    tableName = "lern_ordner",
    foreignKeys = [
        ForeignKey(
            entity = SubjectFolder::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("parent_id")],
)
data class SubjectFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "parent_id") val parentId: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
) {
    companion object {
        const val NAME_MAX = 100
    }
}

/**
 * A **Fach** in **Lernen** (CONTEXT.md; ADR 0005; #197, #216), e.g. Physiologie, Anatomie, Neurologie.
 * Archived subjects keep all their data but are excluded from active workloads and practice.
 */
@Entity(
    tableName = "lern_faecher",
    foreignKeys = [
        ForeignKey(
            entity = SubjectFolder::class,
            parentColumns = ["id"],
            childColumns = ["folder_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("folder_id")],
)
data class Subject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val archived: Boolean = false,
    @ColumnInfo(name = "new_per_day") val newPerDay: Int = DEFAULT_NEW_PER_DAY,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    /** Per-subject daily backlog limit (20–500, step 10; #199); null means no per-subject limit. */
    @ColumnInfo(name = "daily_limit") val dailyLimit: Int? = null,
    /** Optional enclosing [SubjectFolder] (#216); null means top-level in Lernen. */
    @ColumnInfo(name = "folder_id") val folderId: Long? = null,
    /** Pinned subjects are kept at the top of Lernen (#216). */
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
) {
    companion object {
        const val NAME_MAX = 100
        const val DEFAULT_NEW_PER_DAY = 10
        const val MIN_NEW_PER_DAY = 0
        const val MAX_NEW_PER_DAY = 200
    }
}

/**
 * Overall settings for **Lernen** across all subjects (#199), persisted in backups separately from device settings:
 * [dailyLimit] caps the total subquestions asked across all active subjects per day (20–1000, step 10; null = no limit),
 * strictly independent of Sprachen (`card_settings`).
 */
@Entity(tableName = "lern_settings")
data class LearningSettings(
    @PrimaryKey val id: Int = ONLY,
    @ColumnInfo(name = "daily_limit") val dailyLimit: Int? = null,
) {
    companion object {
        const val ONLY = 1
    }
}

/**
 * An exam (**Prüfung**) of a [Subject] in **Lernen** (#198): by [name] on [date], optionally marked [taken]
 * with a free-text [result]. Deleting an exam leaves its topics intact with `exam_id = NULL`.
 */
@Entity(
    tableName = "lern_pruefungen",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("subject_id")],
)
data class LearningExam(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    val name: String,
    val date: LocalDate,
    @ColumnInfo(defaultValue = "0") val taken: Boolean = false,
    val result: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Instant,
) {
    companion object {
        const val NAME_MAX = 80
        const val RESULT_MAX = 1000
    }
}

/**
 * A topic (**Thema**) within a [Subject] (CONTEXT.md; #197, #198), optionally assigned to a [LearningExam]
 * ([examId]). Deleting a topic leaves its cards without a topic (`ON DELETE SET NULL`).
 */
@Entity(
    tableName = "lern_themen",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = LearningExam::class,
            parentColumns = ["id"],
            childColumns = ["exam_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("subject_id"), Index("exam_id")],
)
data class LearningTopic(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    val name: String,
    val done: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "exam_id") val examId: Long? = null,
) {
    companion object {
        const val NAME_MAX = 200
    }
}

/**
 * A **Lernbild** stored encrypted in the **Ablage** (`Vault`, ADR 0007; #214): each row owns exactly one
 * random UUID `.att` file ([file]), deduplicated across cards by normalized [sha256] or original [sourceSha256].
 */
@Entity(
    tableName = "lern_bilder",
    indices = [
        Index(value = ["sha256"], unique = true),
        Index(value = ["source_sha256"]),
        Index(value = ["file"], unique = true),
    ],
)
data class LearningImage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sha256: String,
    @ColumnInfo(name = "source_sha256") val sourceSha256: String? = null,
    val file: String,
    val bytes: Long,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)

/**
 * A card in **Lernen** (CONTEXT.md; ADR 0005, ADR 0007; #197, #214): holds the cloze markup [text], optional [note],
 * provenance fields [source] (`quelle`) and [edition] (`stand`), the stripped plaintext [searchText] for global search,
 * and optionally a [LearningImage] reference ([imageId]) with relative occlusion rectangles ([occlusionJson]).
 */
@Entity(
    tableName = "lern_karten",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = LearningTopic::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = LearningImage::class,
            parentColumns = ["id"],
            childColumns = ["image_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("subject_id"), Index("topic_id"), Index("learn_key"), Index("image_id")],
)
data class LearningCard(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "topic_id") val topicId: Long? = null,
    val kind: String = KIND_CLOZE,
    val text: String,
    val note: String = "",
    @ColumnInfo(name = "quelle") val source: String = "",
    @ColumnInfo(name = "stand") val edition: String = "",
    @ColumnInfo(name = "search_text") val searchText: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "learn_key") val learnKey: String? = null,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(name = "image_id") val imageId: Long? = null,
    @ColumnInfo(name = "occlusion_json") val occlusionJson: String? = null,
) {
    companion object {
        const val KIND_CLOZE = "cloze"
        const val KIND_GENERATOR = "generator"
        const val KIND_IMAGE_OCCLUSION = "image_occlusion"
        const val KIND_SEQUENCE = "sequence"
        const val SEQUENCE_KEY = "order"
        const val KEY_MAX = 200
        const val TEXT_MAX = 10_000
        const val NOTE_MAX = 10_000
        const val SOURCE_MAX = 1_000
        const val EDITION_MAX = 200
    }
}

/**
 * A single individually scheduled **Teilfrage** of a [LearningCard] (CONTEXT.md; ADR 0005; #197),
 * identified within its card by [subquestionKey] (e.g. `"c1"`, `"c2"`).
 */
@Entity(
    tableName = "lern_teilfragen",
    foreignKeys = [
        ForeignKey(
            entity = LearningCard::class,
            parentColumns = ["id"],
            childColumns = ["card_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("card_id"),
        Index(value = ["card_id", "schluessel"], unique = true),
    ],
)
data class LearningSubquestion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "card_id") val cardId: Long,
    @ColumnInfo(name = "schluessel") val subquestionKey: String,
    @ColumnInfo(name = "anspruch") val demand: Demand = Demand.Medium,
    val active: Boolean = true,
    val stability: Double? = null,
    val difficulty: Double? = null,
    @ColumnInfo(name = "first_review") val firstReview: LocalDate? = null,
    @ColumnInfo(name = "last_review") val lastReview: LocalDate? = null,
    val due: LocalDate? = null,
    val interval: Int? = null,
) {
    /** The FSRS-6 scheduling state of this Teilfrage. */
    val plan: SubquestionPlan
        get() = SubquestionPlan(
            stability = stability,
            difficulty = difficulty,
            firstReview = firstReview,
            lastReview = lastReview,
            due = due,
            interval = interval,
        )

    /** Converts this persisted row into the shared learning core's [Subquestion]. */
    fun toCore(): Subquestion<Long> = Subquestion(
        key = id,
        cardId = cardId,
        plan = plan,
        demand = demand,
    )

    /** Returns a copy updated with [newPlan]. */
    fun withPlan(newPlan: SubquestionPlan): LearningSubquestion = copy(
        stability = newPlan.stability,
        difficulty = newPlan.difficulty,
        firstReview = newPlan.firstReview,
        lastReview = newPlan.lastReview,
        due = newPlan.due,
        interval = newPlan.interval,
    )
}

/**
 * An append-only review log entry for a [LearningSubquestion] in **Lernen** (ADR 0006; #197).
 * Carried in the dedicated `review_logs` backup record outside the 20 MB main JSON limit.
 */
@Entity(
    tableName = "lern_protokoll",
    foreignKeys = [
        ForeignKey(
            entity = LearningSubquestion::class,
            parentColumns = ["id"],
            childColumns = ["teilfrage_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = LearningCard::class,
            parentColumns = ["id"],
            childColumns = ["card_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("teilfrage_id"),
        Index("card_id"),
        Index("at"),
    ],
)
data class LearningReview(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "teilfrage_id") val subquestionId: Long,
    @ColumnInfo(name = "card_id") val cardId: Long,
    val at: Instant,
    val grade: Int,
    @ColumnInfo(name = "was_due") val wasDue: Boolean = false,
    @ColumnInfo(name = "in_workload") val inWorkload: Boolean = false,
    @ColumnInfo(name = "origin", defaultValue = "'card'") val origin: String = ORIGIN_CARD,
) {
    /** Converts this review log row into the shared learning core's [ReviewLogEntry]. */
    fun toCore(): ReviewLogEntry<Long> = ReviewLogEntry(
        id = id,
        cardId = cardId,
        key = subquestionId,
        at = at,
        grade = grade,
        wasDue = wasDue,
        inWorkload = inWorkload,
    )

    companion object {
        const val ORIGIN_CARD = "card"
        const val ORIGIN_GENERATOR = "generator"
    }
}

/**
 * A cross-subject **Schlagwort** inside **Lernen** (CONTEXT.md; ADR 0005; #198), strictly separate from the shared
 * everyday `tags` of Routinen, To-dos, Ziele, and Notizen (ADR 0001).
 */
@Entity(tableName = "lern_schlagwoerter")
data class LearningKeyword(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
) {
    companion object {
        const val NAME_MAX = 80
    }
}

/** Links a [LearningTopic] to a [LearningKeyword] (`lern_thema_schlagwoerter`). */
@Entity(
    tableName = "lern_thema_schlagwoerter",
    primaryKeys = ["topic_id", "keyword_id"],
    foreignKeys = [
        ForeignKey(
            entity = LearningTopic::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = LearningKeyword::class,
            parentColumns = ["id"],
            childColumns = ["keyword_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("keyword_id")],
)
data class LearningTopicKeyword(
    @ColumnInfo(name = "topic_id") val topicId: Long,
    @ColumnInfo(name = "keyword_id") val keywordId: Long,
)

/** Links a [LearningCard] to a [LearningKeyword] (`lern_karte_schlagwoerter`). */
@Entity(
    tableName = "lern_karte_schlagwoerter",
    primaryKeys = ["card_id", "keyword_id"],
    foreignKeys = [
        ForeignKey(
            entity = LearningCard::class,
            parentColumns = ["id"],
            childColumns = ["card_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = LearningKeyword::class,
            parentColumns = ["id"],
            childColumns = ["keyword_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("keyword_id")],
)
data class LearningCardKeyword(
    @ColumnInfo(name = "card_id") val cardId: Long,
    @ColumnInfo(name = "keyword_id") val keywordId: Long,
)
