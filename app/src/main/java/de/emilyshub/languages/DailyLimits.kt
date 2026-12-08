package de.emilyshub.languages

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import de.emilyshub.data.InputText
import de.emilyshub.learningcore.AskedToday as CoreAskedToday
import de.emilyshub.learningcore.BacklogItem
import de.emilyshub.learningcore.BacklogShares
import java.time.LocalDate
import java.time.ZoneId

/**
 * The ways of a language's cards answered on a day, as the limits count them (SPEC.md §15; #156): those the day's
 * workload asked ([inWorkload]), which count against a limit, each once however often "Nochmal" brings it; and those
 * due when answered ([wasDue]), in the workload or in a topic or exam practised, which still count to the backlog.
 */
data class AskedToday(val inWorkload: Set<PromptKey> = emptySet(), val wasDue: Set<PromptKey> = emptySet()) {
    companion object {
        /** Of [reviews], those given on [today] as told in [zone]. */
        fun of(reviews: List<CardReview>, today: LocalDate, zone: ZoneId): AskedToday {
            val core = CoreAskedToday.of(reviews.map(CardReview::toCoreEntry), today, zone)
            return AskedToday(inWorkload = core.inWorkload, wasDue = core.wasDue)
        }
    }
}

/** A language's [backlog] on a day, by its [id] and [name], to share the overall limit out by (#156). */
data class Backlog(val id: Long, val name: String, val backlog: Int)

/**
 * The limits of how many ways of its cards a day's workload asks (SPEC.md §15; #156): one for each language and one over
 * all, shared out by backlog, so that what piled up in a break comes over several days.
 */
object DailyLimits {
    /** What a language's own limit may be. */
    val PER_LANGUAGE = 20..500

    /** What the overall limit may be. */
    val OVERALL = 20..1_000

    /**
     * The backlog of a language's [cards] on [today]: the ways due and those answered today while due ([asked]), so
     * that it stays the same over the day as they are practised.
     */
    fun backlog(cards: List<CardWithPrompts>, asked: AskedToday, today: LocalDate): Int =
        BacklogShares.backlog(cards.flatMap { it.prompts }.map(Prompt::toSubquestion), CoreAskedToday(asked.inWorkload, asked.wasDue), today)

    /**
     * The overall [limit] shared out by the [backlogs] of the languages not archived: each the limit times its backlog
     * over all of them, rounded so that the shares add up to the limit, the largest remainder first, by name if alike.
     * One without a backlog gets none.
     */
    fun shares(limit: Int, backlogs: List<Backlog>): Map<Long, Int> =
        BacklogShares.shares(limit, backlogs.map { BacklogItem(it.id, it.name, it.backlog) }, InputText.byName)

    /** A language's limit on a day: the smaller of its [own] and its [share]; none without either. */
    fun limitOf(own: Int?, share: Int?): Int? = BacklogShares.limitOf(own, share)

    /**
     * The workload on [today] of each of the [languages] not archived, by its id: of its [cards], with what was
     * answered today of [reviews] (told in [zone]), under the smaller of its own limit and its share of the [overall];
     * on a Schontag ([restDay], #168), without new cards.
     */
    fun workloads(
        languages: List<Language>,
        cards: List<CardWithPrompts>,
        reviews: List<CardReview>,
        overall: Int?,
        today: LocalDate,
        zone: ZoneId,
        restDay: Boolean = false,
    ): Map<Long, Workload> {
        val open = languages.filterNot { it.archived }
        val byLanguage = cards.groupBy { it.languageId }
        val languageOf = cards.associate { it.id to it.languageId }
        val reviewsBy = reviews.groupBy { languageOf[it.cardId] }
        val asked = open.associate { it.id to AskedToday.of(reviewsBy[it.id].orEmpty(), today, zone) }
        val shares = overall?.let { limit ->
            shares(limit, open.map { Backlog(it.id, it.name, backlog(byLanguage[it.id].orEmpty(), asked.getValue(it.id), today)) })
        }.orEmpty()
        return open.associate { language ->
            language.id to Workload.of(
                byLanguage[language.id].orEmpty(),
                language.newCardsPerDay,
                today,
                limit = limitOf(language.dailyLimit, shares[language.id]),
                asked = asked.getValue(language.id),
                restDay = restDay,
            )
        }
    }
}

/**
 * The Vokabeltrainer's settings over all languages (SPEC.md §15), in the backups unlike the device's: how many ways of
 * the cards of all languages together the day's workloads ask at most ([dailyLimit], #156), none for no limit. A single
 * row ([id] [ONLY]), none at all meaning no limit.
 */
@Entity(tableName = "card_settings")
data class CardSettings(
    @PrimaryKey val id: Int = ONLY,
    @ColumnInfo(name = "daily_limit") val dailyLimit: Int? = null,
) {
    companion object {
        /** The id of its only row. */
        const val ONLY = 1
    }
}
