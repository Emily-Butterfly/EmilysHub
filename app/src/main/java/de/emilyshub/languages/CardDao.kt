package de.emilyshub.languages

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** The cards of the Vokabeltrainer, their Teilfragen and the answers to them (SPEC.md §15; #202). */
@Dao
interface CardDao {
    @Query("SELECT * FROM cards")
    fun observeAll(): Flow<List<Card>>

    @Query("SELECT * FROM cards")
    suspend fun all(): List<Card>

    @Transaction
    @Query("SELECT * FROM cards")
    fun observeAllWithPrompts(): Flow<List<CardWithPrompts>>

    @Transaction
    @Query("SELECT * FROM cards")
    suspend fun allWithPrompts(): List<CardWithPrompts>

    @Query("SELECT * FROM cards WHERE language_id = :languageId")
    fun observeOf(languageId: Long): Flow<List<Card>>

    @Query("SELECT * FROM cards WHERE language_id = :languageId")
    suspend fun of(languageId: Long): List<Card>

    @Transaction
    @Query("SELECT * FROM cards WHERE language_id = :languageId")
    fun observeWithPromptsOf(languageId: Long): Flow<List<CardWithPrompts>>

    @Transaction
    @Query("SELECT * FROM cards WHERE language_id = :languageId")
    suspend fun withPromptsOf(languageId: Long): List<CardWithPrompts>

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun card(id: Long): Card?

    @Transaction
    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun cardWithPrompts(id: Long): CardWithPrompts?

    @Insert
    suspend fun insertCard(card: Card): Long

    @Insert
    suspend fun insertPrompt(prompt: CardPrompt): Long

    @Insert
    suspend fun insertPrompts(prompts: List<CardPrompt>)

    /** Inserts [card] together with its initial Teilfragen (vocab directions, cloze blanks, optional sentence order; #202, #203, #204). */
    @Transaction
    suspend fun insert(card: Card, orderExample: Boolean = false): Long {
        val id = insertCard(card)
        insertPrompts(CardPrompt.initialFor(id, card, orderExample = orderExample))
        return id
    }

    @Update
    suspend fun update(card: Card)

    @Update
    suspend fun updatePrompt(prompt: CardPrompt)

    @Query("SELECT * FROM card_prompts WHERE card_id = :cardId ORDER BY position, id")
    suspend fun promptsOf(cardId: Long): List<CardPrompt>

    @Query("SELECT p.* FROM card_prompts p JOIN cards c ON c.id = p.card_id WHERE c.language_id = :languageId ORDER BY p.card_id, p.position, p.id")
    suspend fun promptsOfLanguage(languageId: Long): List<CardPrompt>

    @Query("DELETE FROM card_prompts WHERE card_id = :cardId AND prompt_key = :promptKey")
    suspend fun deletePrompt(cardId: Long, promptKey: String)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insert(review: CardReview): Long

    /** The answers given from [since] on, of all languages (#156). */
    @Query("SELECT * FROM card_reviews WHERE at >= :since")
    fun observeReviewsSince(since: Instant): Flow<List<CardReview>>

    @Query("SELECT * FROM card_reviews WHERE at >= :since")
    suspend fun reviewsSince(since: Instant): List<CardReview>

    @Query("SELECT * FROM card_settings WHERE id = ${CardSettings.ONLY}")
    fun observeSettings(): Flow<CardSettings?>

    @Query("SELECT * FROM card_settings WHERE id = ${CardSettings.ONLY}")
    suspend fun settings(): CardSettings?

    @Upsert
    suspend fun setSettings(settings: CardSettings)

    @Query("SELECT * FROM card_goals WHERE goal_id = :goalId")
    suspend fun goal(goalId: Long): CardGoal?

    @Query("SELECT * FROM card_goals WHERE language_id = :languageId")
    suspend fun goalsOf(languageId: Long): List<CardGoal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setGoal(goal: CardGoal)

    @Query("DELETE FROM card_goals WHERE goal_id = :goalId")
    suspend fun deleteGoal(goalId: Long)

    /** How many cards of the language are "sicher" (SPEC.md §15), all their Teilfragen (#141, #202). */
    @Query("SELECT COUNT(*) FROM cards c WHERE c.language_id = :languageId AND ${Card.SURE_SQL}")
    suspend fun sureCount(languageId: Long): Int

    /** Deletes the answers to the card [cardId] asked from its back (#141, #202). */
    @Query("DELETE FROM card_reviews WHERE card_id = :cardId AND prompt_key = '${CardPrompt.BACK}'")
    suspend fun deleteReverseReviews(cardId: Long)

    @Query("DELETE FROM card_reviews WHERE id = :id")
    suspend fun deleteReview(id: Long)

    @Query("SELECT * FROM card_reviews WHERE card_id = :cardId ORDER BY id")
    suspend fun reviewsOf(cardId: Long): List<CardReview>

    /** The answers to the cards of the language [languageId], its Protokoll (#178). */
    @Query("SELECT r.* FROM card_reviews r JOIN cards c ON c.id = r.card_id WHERE c.language_id = :languageId ORDER BY r.at, r.id")
    suspend fun reviewsOfLanguage(languageId: Long): List<CardReview>

    /** The answers to the cards of the language [languageId], as they change: what tells which hakt (#149). */
    @Query("SELECT r.* FROM card_reviews r JOIN cards c ON c.id = r.card_id WHERE c.language_id = :languageId")
    fun observeReviewsOf(languageId: Long): Flow<List<CardReview>>

}
