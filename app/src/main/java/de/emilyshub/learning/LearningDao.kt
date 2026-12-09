package de.emilyshub.learning

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Lightweight projection of `lern_karten` carrying only [id], [subjectId], and [archived] (without card text, notes,
 * searchText, or occlusion JSON) for fast workload checks.
 */
data class LearningCardSubjectRef(
    val id: Long,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    val archived: Boolean,
)

/**
 * Persistence access for **Lernen** (`lern_faecher`, `lern_themen`, `lern_karten`, `lern_teilfragen`, `lern_protokoll`).
 */
@Dao
interface LearningDao {
    // --- Subject Folders (Ordner für Fächer, #216) ---

    @Query("SELECT * FROM lern_ordner ORDER BY id")
    fun observeFolders(): Flow<List<SubjectFolder>>

    @Query("SELECT * FROM lern_ordner")
    suspend fun allFolders(): List<SubjectFolder>

    @Query("SELECT * FROM lern_ordner WHERE id = :id")
    suspend fun folder(id: Long): SubjectFolder?

    @Insert
    suspend fun insertFolder(folder: SubjectFolder): Long

    @Update
    suspend fun updateFolder(folder: SubjectFolder)

    @Query("DELETE FROM lern_ordner WHERE id = :id")
    suspend fun deleteFolder(id: Long)

    @Query("UPDATE lern_faecher SET folder_id = :toFolderId WHERE folder_id = :fromFolderId")
    suspend fun moveSubjectsFromFolder(fromFolderId: Long, toFolderId: Long?)

    @Query("UPDATE lern_ordner SET parent_id = :toParentId WHERE parent_id = :fromParentId")
    suspend fun moveChildFolders(fromParentId: Long, toParentId: Long?)

    // --- Subjects (Fächer) ---

    @Query("SELECT * FROM lern_faecher ORDER BY id")
    fun observeSubjects(): Flow<List<Subject>>

    @Query("SELECT * FROM lern_faecher WHERE id = :id")
    fun observeSubject(id: Long): Flow<Subject?>

    @Query("SELECT * FROM lern_faecher WHERE id = :id")
    suspend fun subject(id: Long): Subject?

    @Query("SELECT * FROM lern_faecher")
    suspend fun allSubjects(): List<Subject>

    @Insert
    suspend fun insertSubject(subject: Subject): Long

    @Update
    suspend fun updateSubject(subject: Subject)

    @Query("DELETE FROM lern_faecher WHERE id = :id")
    suspend fun deleteSubject(id: Long)

    // --- Topics (Themen) ---

    @Query("SELECT * FROM lern_themen WHERE subject_id = :subjectId ORDER BY id")
    fun observeTopics(subjectId: Long): Flow<List<LearningTopic>>

    @Query("SELECT * FROM lern_themen WHERE id = :id")
    suspend fun topic(id: Long): LearningTopic?

    @Query("SELECT * FROM lern_themen WHERE subject_id = :subjectId")
    suspend fun topicsOf(subjectId: Long): List<LearningTopic>

    @Insert
    suspend fun insertTopic(topic: LearningTopic): Long

    @Update
    suspend fun updateTopic(topic: LearningTopic)

    @Query("DELETE FROM lern_themen WHERE id = :id")
    suspend fun deleteTopic(id: Long)

    // --- Cards (Karten) ---

    @Query("SELECT * FROM lern_karten ORDER BY id")
    fun observeAllCards(): Flow<List<LearningCard>>

    @Query("SELECT * FROM lern_karten WHERE subject_id = :subjectId ORDER BY id")
    fun observeCards(subjectId: Long): Flow<List<LearningCard>>

    @Query("SELECT * FROM lern_karten WHERE id = :id")
    suspend fun card(id: Long): LearningCard?

    @Query("SELECT * FROM lern_karten WHERE subject_id = :subjectId")
    suspend fun cardsOf(subjectId: Long): List<LearningCard>

    @Query("SELECT COUNT(*) FROM lern_karten WHERE subject_id = :subjectId")
    suspend fun cardCount(subjectId: Long): Int

    @Insert
    suspend fun insertCard(card: LearningCard): Long

    @Update
    suspend fun updateCard(card: LearningCard)

    @Query("DELETE FROM lern_karten WHERE id = :id")
    suspend fun deleteCard(id: Long)

    @Query("UPDATE lern_karten SET archived = :archived WHERE subject_id = :subjectId AND kind != 'generator'")
    suspend fun setSubjectCardsArchived(subjectId: Long, archived: Boolean)

    @Query("UPDATE lern_karten SET archived = :archived WHERE topic_id = :topicId AND kind != 'generator'")
    suspend fun setTopicCardsArchived(topicId: Long, archived: Boolean)

    // --- Subquestions (Teilfragen) ---

    @Query("SELECT * FROM lern_teilfragen ORDER BY card_id, id")
    fun observeAllSubquestions(): Flow<List<LearningSubquestion>>

    @Query(
        "SELECT tf.* FROM lern_teilfragen tf " +
            "INNER JOIN lern_karten k ON k.id = tf.card_id " +
            "WHERE k.subject_id = :subjectId ORDER BY tf.card_id, tf.id",
    )
    fun observeSubquestionsOfSubject(subjectId: Long): Flow<List<LearningSubquestion>>

    @Query("SELECT * FROM lern_teilfragen WHERE card_id = :cardId ORDER BY id")
    suspend fun subquestionsOfCard(cardId: Long): List<LearningSubquestion>

    @Query("SELECT * FROM lern_teilfragen WHERE id = :id")
    suspend fun subquestion(id: Long): LearningSubquestion?

    @Insert
    suspend fun insertSubquestion(subquestion: LearningSubquestion): Long

    @Update
    suspend fun updateSubquestion(subquestion: LearningSubquestion)

    @Query("DELETE FROM lern_teilfragen WHERE id = :id")
    suspend fun deleteSubquestion(id: Long)

    // --- Reviews (Antwort-Protokoll) ---

    @Query("SELECT * FROM lern_protokoll WHERE at >= :since ORDER BY at, id")
    fun observeReviewsSince(since: Instant): Flow<List<LearningReview>>

    @Query(
        "SELECT p.* FROM lern_protokoll p " +
            "INNER JOIN lern_karten k ON k.id = p.card_id " +
            "WHERE k.subject_id = :subjectId ORDER BY p.at, p.id",
    )
    fun observeReviewsOfSubject(subjectId: Long): Flow<List<LearningReview>>

    @Insert
    suspend fun insertReview(review: LearningReview): Long

    @Query("DELETE FROM lern_protokoll WHERE id = :id")
    suspend fun deleteReview(id: Long)

    // --- Exams (Prüfungen) ---

    @Query("SELECT * FROM lern_pruefungen WHERE subject_id = :subjectId ORDER BY date, id")
    fun observeExams(subjectId: Long): Flow<List<LearningExam>>

    @Query("SELECT * FROM lern_pruefungen WHERE id = :id")
    fun observeExam(id: Long): Flow<LearningExam?>

    @Query("SELECT * FROM lern_pruefungen WHERE id = :id")
    suspend fun exam(id: Long): LearningExam?

    @Query("SELECT * FROM lern_pruefungen WHERE subject_id = :subjectId")
    suspend fun examsOf(subjectId: Long): List<LearningExam>

    @Insert
    suspend fun insertExam(exam: LearningExam): Long

    @Update
    suspend fun updateExam(exam: LearningExam)

    @Query("DELETE FROM lern_pruefungen WHERE id = :id")
    suspend fun deleteExam(id: Long)

    // --- Keywords (Schlagwörter, strictly separate from everyday tags) ---

    @Query("SELECT * FROM lern_schlagwoerter ORDER BY id")
    fun observeKeywords(): Flow<List<LearningKeyword>>

    @Query("SELECT * FROM lern_schlagwoerter WHERE id = :id")
    fun observeKeyword(id: Long): Flow<LearningKeyword?>

    @Query("SELECT * FROM lern_schlagwoerter WHERE id = :id")
    suspend fun keyword(id: Long): LearningKeyword?

    @Query("SELECT * FROM lern_schlagwoerter")
    suspend fun allKeywords(): List<LearningKeyword>

    @Insert
    suspend fun insertKeyword(keyword: LearningKeyword): Long

    @Update
    suspend fun updateKeyword(keyword: LearningKeyword)

    @Query("DELETE FROM lern_schlagwoerter WHERE id = :id")
    suspend fun deleteKeyword(id: Long)

    @Query("SELECT * FROM lern_thema_schlagwoerter")
    fun observeAllTopicKeywords(): Flow<List<LearningTopicKeyword>>

    @Query("SELECT keyword_id FROM lern_thema_schlagwoerter WHERE topic_id = :topicId")
    suspend fun topicKeywordIds(topicId: Long): List<Long>

    @Insert
    suspend fun insertTopicKeyword(link: LearningTopicKeyword)

    @Query("DELETE FROM lern_thema_schlagwoerter WHERE topic_id = :topicId")
    suspend fun clearTopicKeywords(topicId: Long)

    @Query("SELECT * FROM lern_karte_schlagwoerter")
    fun observeAllCardKeywords(): Flow<List<LearningCardKeyword>>

    @Query("SELECT keyword_id FROM lern_karte_schlagwoerter WHERE card_id = :cardId")
    suspend fun cardKeywordIds(cardId: Long): List<Long>

    @Insert
    suspend fun insertCardKeyword(link: LearningCardKeyword)

    @Query("DELETE FROM lern_karte_schlagwoerter WHERE card_id = :cardId")
    suspend fun clearCardKeywords(cardId: Long)

    // --- Learning images (Lernbilder in Ablage, ADR 0007) ---

    @Query("SELECT * FROM lern_bilder ORDER BY id")
    fun observeAllImages(): Flow<List<LearningImage>>

    @Query("SELECT * FROM lern_bilder ORDER BY id")
    suspend fun allImages(): List<LearningImage>

    @Query("SELECT * FROM lern_bilder WHERE id = :id")
    suspend fun image(id: Long): LearningImage?

    @Query("SELECT * FROM lern_bilder WHERE sha256 = :sha256 LIMIT 1")
    suspend fun imageBySha256(sha256: String): LearningImage?

    @Query("SELECT * FROM lern_bilder WHERE source_sha256 = :sourceSha256 LIMIT 1")
    suspend fun imageBySourceSha256(sourceSha256: String): LearningImage?

    @Query("SELECT COUNT(*) FROM lern_karten WHERE image_id = :imageId")
    suspend fun cardCountForImage(imageId: Long): Int

    @Query("SELECT * FROM lern_bilder WHERE id NOT IN (SELECT DISTINCT image_id FROM lern_karten WHERE image_id IS NOT NULL)")
    suspend fun orphanImages(): List<LearningImage>

    @Insert
    suspend fun insertImage(image: LearningImage): Long

    @Query("DELETE FROM lern_bilder WHERE id = :id")
    suspend fun deleteImage(id: Long)

    // --- Overall Lernen settings (included in backups, #199) ---

    @Query("SELECT * FROM lern_settings WHERE id = ${LearningSettings.ONLY}")
    fun observeSettings(): Flow<LearningSettings?>

    @Query("SELECT * FROM lern_settings WHERE id = ${LearningSettings.ONLY}")
    suspend fun settings(): LearningSettings?

    @Upsert
    suspend fun setSettings(settings: LearningSettings)

    // --- Cross-area integration queries (#199) ---

    @Query("UPDATE routines SET learning_subject_id = NULL WHERE learning_subject_id = :subjectId")
    suspend fun unlinkRoutines(subjectId: Long)

    @Query("SELECT * FROM lern_karten")
    suspend fun allCards(): List<LearningCard>

    @Query("SELECT id, subject_id, archived FROM lern_karten")
    suspend fun allCardSubjectRefs(): List<LearningCardSubjectRef>

    @Query("SELECT * FROM lern_teilfragen")
    suspend fun allSubquestions(): List<LearningSubquestion>

    @Query(
        "SELECT tf.* FROM lern_teilfragen tf " +
            "INNER JOIN lern_karten k ON k.id = tf.card_id " +
            "WHERE k.subject_id = :subjectId AND k.archived = 0 AND tf.active = 1 " +
            "ORDER BY tf.card_id, tf.id",
    )
    suspend fun activeSubquestionsOfSubject(subjectId: Long): List<LearningSubquestion>

    @Query("SELECT * FROM lern_protokoll WHERE at >= :since ORDER BY at, id")
    suspend fun reviewsSince(since: Instant): List<LearningReview>

    @Query(
        "SELECT p.* FROM lern_protokoll p " +
            "INNER JOIN lern_karten k ON k.id = p.card_id " +
            "WHERE k.subject_id = :subjectId AND p.at >= :since " +
            "ORDER BY p.at, p.id",
    )
    suspend fun reviewsOfSubjectSince(subjectId: Long, since: Instant): List<LearningReview>

    @Query("SELECT * FROM lern_pruefungen ORDER BY date, id")
    fun observeAllExams(): Flow<List<LearningExam>>

    @Query(
        "SELECT COUNT(*) FROM lern_teilfragen tf " +
            "INNER JOIN lern_karten k ON k.id = tf.card_id " +
            "WHERE k.subject_id = :subjectId AND k.archived = 0 AND tf.active = 1 AND tf.interval >= ${de.emilyshub.learningcore.SubquestionPlan.SURE_DAYS}",
    )
    suspend fun sureSubquestionCount(subjectId: Long): Int

    @Query("SELECT id FROM wishes WHERE learning_exam_id = :examId")
    suspend fun wishIdsForExam(examId: Long): List<Long>

    @Query("SELECT id FROM wishes WHERE learning_cards_subject_id = :subjectId AND learning_cards_target IS NOT NULL")
    suspend fun wishIdsForCardsSubject(subjectId: Long): List<Long>
}
