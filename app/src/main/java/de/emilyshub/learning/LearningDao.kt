package de.emilyshub.learning

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Persistence access for **Lernen** (`lern_faecher`, `lern_themen`, `lern_karten`, `lern_teilfragen`, `lern_protokoll`).
 */
@Dao
interface LearningDao {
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
}
