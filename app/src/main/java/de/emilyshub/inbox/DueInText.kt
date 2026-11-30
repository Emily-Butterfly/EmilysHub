package de.emilyshub.inbox

import de.emilyshub.todos.Due
import de.emilyshub.todos.MoveTo
import java.io.Serializable
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * When a line says something is due (SPEC.md §16; #171): its [due], and if it said "am Wochenende" that it is due
 * [overWeekend], from its Saturday until its Sunday as in the menu of Heute (§1); and the [title] that is left without it.
 */
data class FoundDue(val due: Due, val title: String, val overWeekend: Boolean = false) : Serializable

/**
 * Finds a date and a time in the first line of an Eingang entry sorted in as a to-do (SPEC.md §16; #171), in plain German:
 * "heute", "morgen", "übermorgen"; a weekday, written out or short ("Donnerstag", "Do", "nächsten Montag"), the next such
 * day, today left out; "am 3.12.", "3.12.2026", "3. Dezember", one without a year that has gone by in the next year; "in
 * 3 Tagen", "in 2 Wochen"; "nächste Woche", its Monday, and "am Wochenende", as in the menu of Heute; times as "um 15 Uhr",
 * "15:30" or "15.30 Uhr", but not "halb 4", which is ambiguous. A time alone is today. In doubt, with two dates or two
 * times, or one that is none (a 31 February, 25 o'clock), nothing is found. Only logic: no Android.
 */
object DueInText {

    /** What [line] says is due, seen on [today], and the title without it; none if it says nothing, or nothing clear. */
    fun find(line: String, today: LocalDate): FoundDue? {
        val taken = mutableListOf<IntRange>()
        val dates = mutableListOf<Found<DateFound?>>()
        val times = mutableListOf<Found<LocalTime?>>()
        TIMES.forEach { pattern -> pattern.findAll(line).forEach { match -> take(match, taken)?.let { times += Found(it, timeOf(match)) } } }
        DATES.forEach { (pattern, read) ->
            pattern.findAll(line).forEach { match -> take(match, taken)?.let { dates += Found(it, read(match, today)) } }
        }
        if (dates.size > 1 || times.size > 1 || dates.isEmpty() && times.isEmpty()) return null
        val date = dates.singleOrNull()?.let { it.value ?: return null }
        val time = times.singleOrNull()?.let { it.value ?: return null }
        val day = date?.date ?: today
        val due = if (time != null) Due.At(day, time) else Due.On(day)
        return FoundDue(due, titleWithout(line, taken), overWeekend = date?.overWeekend == true)
    }

    /** The match's range, taken unless it overlaps one taken already. */
    private fun take(match: MatchResult, taken: MutableList<IntRange>): IntRange? {
        val range = match.range
        if (taken.any { it.first <= range.last && range.first <= it.last }) return null
        taken += range
        return range
    }

    /** [line] without the [taken] parts, its spaces made single and a comma or dash left at an end gone; all of it if nothing else is left. */
    private fun titleWithout(line: String, taken: List<IntRange>): String {
        val left = StringBuilder(line)
        taken.sortedByDescending { it.first }.forEach { left.replace(it.first, it.last + 1, " ") }
        val title = left.toString().replace(SPACES, " ").trim().trim(',', ';', '-', '–', ' ')
        return title.ifEmpty { line.trim() }
    }

    /** The time [match] of [TIMES] says; none if there is no such time, as 25 o'clock. */
    private fun timeOf(match: MatchResult): LocalTime? {
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].takeIf { it.isNotEmpty() }?.toInt() ?: 0
        return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
    }

    /** A day said, [overWeekend] if "am Wochenende". */
    private class DateFound(val date: LocalDate, val overWeekend: Boolean = false)

    /** What was found at [range] of the line: its [value], none if it is no day or time there is. */
    private class Found<T>(val range: IntRange, val value: T)

    /** Of the groups [range] of [match], the number of the one that matched, as which of several words it was. */
    private fun firstGroup(match: MatchResult, range: IntRange): Int = range.first { match.groups[it] != null }

    /** Not within a word: no letter or digit right before. */
    private const val START = "(?<![\\p{L}\\p{N}])"

    /** Not within a word: no letter or digit right after. */
    private const val END = "(?![\\p{L}\\p{N}])"

    /** Not within a number either, as "12.5 Uhr". */
    private const val TIME_START = "(?<![\\p{L}\\p{N}.,])"

    /** Spaces, to make single. */
    private val SPACES = Regex("\\s+")

    /** Whatever the case. */
    private val IGNORE = setOf(RegexOption.IGNORE_CASE)

    /** "um 15 Uhr", "15.30 Uhr", then "15:30". */
    private val TIMES = listOf(
        Regex("$TIME_START(?:um\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*uhr$END", IGNORE),
        Regex("$TIME_START(?:um\\s+)?(\\d{1,2}):(\\d{2})$END", IGNORE),
    )

    /** The months, written out or short, January first. */
    private val MONTHS = listOf(
        "jan(?:uar)?", "feb(?:ruar)?", "m(?:ä|ae)r(?:z)?", "apr(?:il)?", "mai", "jun(?:i)?", "jul(?:i)?", "aug(?:ust)?",
        "sep(?:t(?:ember)?)?", "okt(?:ober)?", "nov(?:ember)?", "dez(?:ember)?",
    )

    /** The weekdays written out, Monday first. */
    private val WEEKDAYS = listOf("montag", "dienstag", "mittwoch", "donnerstag", "freitag", "samstag", "sonntag")

    /** Short, as in "Do", Monday first; "So" only capitalised, as "so" is a word of its own. */
    private val SHORT_WEEKDAYS = listOf("[Mm][Oo]", "[Dd][Ii]", "[Mm][Ii]", "[Dd][Oo]", "[Ff][Rr]", "[Ss][Aa]", "S[Oo]")

    /** Not a short weekday but a title, as "Fr. Müller". */
    private const val NOT_TITLE = "(?!\\.\\s*\\p{Lu})"

    /** "Morgen" as the time of day, not tomorrow: "jeden Morgen", "am Morgen". */
    private const val NOT_MORNING = "(?<!(?:am|jeden|guten|diesen|heute)\\s)"

    /** "nächsten Montag", "kommenden Do": the next one, as without. */
    private const val NEXT = "(?:(?:n(?:ä|ae)chste[nr]?|kommende[nr]?)\\s+)?"

    /** Each way a date is said, the longer before the shorter, with how it reads on a day. */
    private val DATES: List<Pair<Regex, (MatchResult, LocalDate) -> DateFound?>> = listOf(
        Regex("$START(?:am\\s+)?(\\d{1,2})\\.\\s*(?:${MONTHS.joinToString("|") { "($it)" }})\\.?(?:\\s+(\\d{4}))?$END", IGNORE) to { match, today ->
            val month = firstGroup(match, 2..13) - 1
            val year = match.groups[14]?.value?.toInt()
            dateOf(today, match.groupValues[1].toInt(), month, year)
        },
        Regex("$START(?:am\\s+)?(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})?(?![\\p{N}])") to { match, today ->
            dateOf(today, match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].takeIf { it.isNotEmpty() }?.toInt())
        },
        Regex("${START}in\\s+(\\d{1,3}|einem|einer)\\s+(tag|tagen|woche|wochen)$END", IGNORE) to { match, today ->
            val count = match.groupValues[1].toLongOrNull() ?: 1
            DateFound(if (match.groupValues[2].lowercase().startsWith("tag")) today.plusDays(count) else today.plusWeeks(count))
        },
        Regex("${START}n(?:ä|ae)chste\\s+woche$END", IGNORE) to { _, today -> DateFound(MoveTo.NextWeek.from(today)) },
        Regex("${START}am\\s+wochenende$END", IGNORE) to { _, today -> DateFound(MoveTo.Weekend.from(today), overWeekend = true) },
        Regex("$START(?:(heute)|$NOT_MORNING(morgen)|((?:ü|ue)bermorgen))$END", IGNORE) to { match, today ->
            DateFound(today.plusDays(firstGroup(match, 1..3) - 1L))
        },
        Regex("$START(?:am\\s+)?$NEXT(?:${WEEKDAYS.joinToString("|") { "($it)" }})$END", IGNORE) to { match, today ->
            nextWeekday(today, firstGroup(match, 1..7))
        },
        Regex("$START(?:[Aa]m\\s+)?(?i:$NEXT)(?:${SHORT_WEEKDAYS.joinToString("|") { "($it)" }})$NOT_TITLE\\.?$END") to { match, today ->
            nextWeekday(today, firstGroup(match, 1..7))
        },
    )

    /** The next [day] of the week (1 Monday) after [today]. */
    private fun nextWeekday(today: LocalDate, day: Int) = DateFound(today.with(TemporalAdjusters.next(DayOfWeek.of(day))))

    /**
     * [day].[month]. of [year], or without one, the next such day from [today] on, a 29 February the next there is; none if
     * there is no such day.
     */
    private fun dateOf(today: LocalDate, day: Int, month: Int, year: Int?): DateFound? {
        if (year != null) return dayOf(year, month, day)?.let(::DateFound)
        return (today.year..today.year + LEAP_CYCLE).firstNotNullOfOrNull { dayOf(it, month, day)?.takeIf { date -> !date.isBefore(today) } }
            ?.let(::DateFound)
    }

    /** The day, if there is one. */
    private fun dayOf(year: Int, month: Int, day: Int): LocalDate? = try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }

    /** Years enough to come to a 29 February. */
    private const val LEAP_CYCLE = 8
}
