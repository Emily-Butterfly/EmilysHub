package de.emilyshub.languages

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * The languages, teachers, who teaches what, the lessons, and the topics and exams with what lessons treated which
 * (SPEC.md §15), as [Languages] reads and writes them.
 */
@Dao
interface LanguageDao {
    @Query("SELECT * FROM languages")
    fun observeLanguages(): Flow<List<Language>>

    @Query("SELECT * FROM languages")
    suspend fun languages(): List<Language>

    @Query("SELECT * FROM languages WHERE id = :id")
    suspend fun language(id: Long): Language?

    @Insert
    suspend fun insertLanguage(language: Language): Long

    @Update
    suspend fun updateLanguage(language: Language)

    @Query("DELETE FROM languages WHERE id = :id")
    suspend fun deleteLanguage(id: Long)

    @Query("SELECT * FROM teachers")
    fun observeTeachers(): Flow<List<Teacher>>

    @Query("SELECT * FROM teachers WHERE id = :id")
    suspend fun teacher(id: Long): Teacher?

    @Insert
    suspend fun insertTeacher(teacher: Teacher): Long

    @Update
    suspend fun updateTeacher(teacher: Teacher)

    @Query("DELETE FROM teachers WHERE id = :id")
    suspend fun deleteTeacher(id: Long)

    @Query("SELECT * FROM teacher_languages")
    fun observeTeaching(): Flow<List<TeacherLanguage>>

    @Query("SELECT * FROM teacher_languages")
    suspend fun teaching(): List<TeacherLanguage>

    @Query("SELECT language_id FROM teacher_languages WHERE teacher_id = :teacherId")
    suspend fun languagesOf(teacherId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTeaching(teaching: List<TeacherLanguage>)

    @Query("DELETE FROM teacher_languages WHERE teacher_id = :teacherId")
    suspend fun deleteTeachingOf(teacherId: Long)

    @Query("SELECT * FROM lessons")
    fun observeLessons(): Flow<List<Lesson>>

    @Query("SELECT * FROM lessons WHERE id = :id")
    suspend fun lesson(id: Long): Lesson?

    @Insert
    suspend fun insertLesson(lesson: Lesson): Long

    @Update
    suspend fun updateLesson(lesson: Lesson)

    @Query("DELETE FROM lessons WHERE id = :id")
    suspend fun deleteLesson(id: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM lessons WHERE language_id = :languageId)")
    suspend fun languageHasLessons(languageId: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM lessons WHERE teacher_id = :teacherId)")
    suspend fun teacherHasLessons(teacherId: Long): Boolean

    /** Whether the language has topics, exams or cards. */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM topics WHERE language_id = :languageId UNION ALL SELECT 1 FROM exams WHERE language_id = :languageId " +
            "UNION ALL SELECT 1 FROM cards WHERE language_id = :languageId)",
    )
    suspend fun languageHasStudies(languageId: Long): Boolean

    /** The voice that reads the language's cards aloud, or none (SPEC.md §15; #157). */
    @Query("UPDATE languages SET voice = :voice WHERE id = :languageId")
    suspend fun setVoice(languageId: Long, voice: String?)

    /** How many ways of the language's cards a day's workload asks at most, none for no limit (SPEC.md §15; #156). */
    @Query("UPDATE languages SET daily_limit = :limit WHERE id = :languageId")
    suspend fun setDailyLimit(languageId: Long, limit: Int?)

    /** When the language's side of its cards is asked without its vowel marks (SPEC.md §15; #154, #174). */
    @Query("UPDATE languages SET vowel_marks_hidden = :hidden WHERE id = :languageId")
    suspend fun setVowelMarksHidden(languageId: Long, hidden: VowelMarksHidden)

    /** Whether the cards of the language [languageId] show their Wurzel (SPEC.md §15; #172). */
    @Query("UPDATE languages SET show_roots = :shown WHERE id = :languageId")
    suspend fun setShowRoots(languageId: Long, shown: Boolean)

    /** Whether the practice of the language's cards is the Hör-Abfrage (SPEC.md §15; #175). */
    @Query("UPDATE languages SET listening = :listening WHERE id = :languageId")
    suspend fun setListening(languageId: Long, listening: Boolean)

    /** The rate "Langsamer" reads the language's cards at in the Hör-Abfrage, in percent (SPEC.md §15; #175). */
    @Query("UPDATE languages SET slower_percent = :percent WHERE id = :languageId")
    suspend fun setSlowerPercent(languageId: Long, percent: Int)

    /** Whether the Hör-Abfrage asks for the heard target language typed instead of the meaning (#203). */
    @Query("UPDATE languages SET listening_target = :target, listening_strict_marks = :strictMarks WHERE id = :languageId")
    suspend fun setListeningInput(languageId: Long, target: Boolean, strictMarks: Boolean)

    /** Whether the practice of the language's cards asks for the answer typed (SPEC.md §15; #153). */
    @Query("UPDATE languages SET typed_answers = :typed WHERE id = :languageId")
    suspend fun setTypedAnswers(languageId: Long, typed: Boolean)

    /** How many new cards a day the language takes (SPEC.md §15). */
    @Query("UPDATE languages SET new_cards_per_day = :count WHERE id = :languageId")
    suspend fun setNewCardsPerDay(languageId: Long, count: Int)

    /** The routines done by the cards of the language are so no more (SPEC.md §15; #106). */
    @Query("UPDATE routines SET vocabulary_language_id = NULL WHERE vocabulary_language_id = :languageId")
    suspend fun releaseRoutines(languageId: Long)

    /** The languages that have cards. */
    @Query("SELECT DISTINCT language_id FROM cards")
    fun observeLanguagesWithCards(): Flow<List<Long>>

    @Query("SELECT * FROM topics")
    fun observeTopics(): Flow<List<Topic>>

    @Query("SELECT * FROM topics WHERE language_id = :languageId")
    suspend fun topicsOf(languageId: Long): List<Topic>

    @Query("SELECT * FROM topics WHERE id = :id")
    suspend fun topic(id: Long): Topic?

    @Insert
    suspend fun insertTopic(topic: Topic): Long

    @Update
    suspend fun updateTopic(topic: Topic)

    @Update
    suspend fun updateTopics(topics: List<Topic>)

    @Query("DELETE FROM topics WHERE id = :id")
    suspend fun deleteTopic(id: Long)

    @Query("SELECT * FROM exams")
    fun observeExams(): Flow<List<Exam>>

    @Query("SELECT * FROM exams WHERE id = :id")
    suspend fun exam(id: Long): Exam?

    @Insert
    suspend fun insertExam(exam: Exam): Long

    @Update
    suspend fun updateExam(exam: Exam)

    @Query("DELETE FROM exams WHERE id = :id")
    suspend fun deleteExam(id: Long)

    @Query("SELECT * FROM lesson_topics")
    fun observeLessonTopics(): Flow<List<LessonTopic>>

    @Query("SELECT topic_id FROM lesson_topics WHERE lesson_id = :lessonId")
    suspend fun topicsOfLesson(lessonId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLessonTopics(lessonTopics: List<LessonTopic>)

    @Query("DELETE FROM lesson_topics WHERE lesson_id = :lessonId")
    suspend fun deleteTopicsOfLesson(lessonId: Long)

    @Query("SELECT * FROM lesson_attachments WHERE lesson_id = :lessonId ORDER BY position")
    suspend fun attachmentsOf(lessonId: Long): List<LessonAttachment>

    @Query("SELECT * FROM lesson_attachments")
    fun observeAttachments(): Flow<List<LessonAttachment>>

    @Insert
    suspend fun insertAttachments(attachments: List<LessonAttachment>)

    @Update
    suspend fun updateAttachments(attachments: List<LessonAttachment>)

    @Query("DELETE FROM lesson_attachments WHERE id IN (:ids)")
    suspend fun deleteAttachments(ids: List<Long>)
}
