package de.emilyshub.warum

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.withTransaction
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * The six sections of the plan for hard moments (SPEC.md §18), in their order, as the Safety Planning Intervention
 * (Stanley and Brown 2012) lays them out; kept by [stored].
 */
enum class PlanSection(val stored: String) {
    /** "Woran ich merke, dass es schwer wird". */
    WarningSigns("warning_signs"),

    /** "Was ich selbst tun kann". */
    Coping("coping"),

    /** "Menschen und Orte, die mich ablenken". */
    Distraction("distraction"),

    /** "Menschen, die ich um Hilfe bitten kann". */
    Helpers("helpers"),

    /** "Fachliche Hilfe". */
    Professionals("professionals"),

    /** "Was mich sicherer macht". */
    Safety("safety"),
}

/** How the user changed a [PlanSection]: under her own [title], none for the app's, or [hidden]. Without a row, neither. */
@Entity(tableName = "plan_sections")
data class PlanSectionSetting(
    @PrimaryKey val section: String,
    val title: String? = null,
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
)

/** An entry of the plan in the user's own words, in its [section] at its [position], the lowest first. */
@Entity(tableName = "plan_entries", indices = [Index("section")])
data class PlanEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val section: String,
    val text: String,
    val position: Int,
)

/** A section of the plan as it is: under her own [title] or, with none, the app's; [hidden] or not; with its [entries] in order. */
data class PlanPart(
    val section: PlanSection,
    val title: String?,
    val hidden: Boolean,
    val entries: List<PlanEntry>,
) {
    /** Whether the plan, looked at, shows it: not hidden, and not empty. */
    val shown: Boolean get() = !hidden && entries.isNotEmpty()
}

/** What keeps an entry of the plan from being saved. */
enum class PlanProblem {
    /** It shows nothing. */
    Empty,

    /** More than [SafetyPlan.ENTRY_MAX] characters. */
    TooLong,

    /** The entry changed was deleted meanwhile. */
    Gone,
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM plan_sections")
    fun observeSections(): Flow<List<PlanSectionSetting>>

    /** In each section's order: by position, and of two at the same, the one written first. */
    @Query("SELECT * FROM plan_entries ORDER BY position, id")
    fun observeEntries(): Flow<List<PlanEntry>>

    @Query("SELECT * FROM plan_sections WHERE section = :section")
    suspend fun section(section: String): PlanSectionSetting?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setSection(setting: PlanSectionSetting)

    @Query("SELECT * FROM plan_entries WHERE section = :section ORDER BY position, id")
    suspend fun entriesOf(section: String): List<PlanEntry>

    @Query("SELECT * FROM plan_entries WHERE id = :id")
    suspend fun find(id: Long): PlanEntry?

    @Query("SELECT MAX(position) FROM plan_entries WHERE section = :section")
    suspend fun lastPosition(section: String): Int?

    @Insert
    suspend fun insert(entry: PlanEntry): Long

    @Query("UPDATE plan_entries SET text = :text WHERE id = :id")
    suspend fun setText(id: Long, text: String)

    @Query("UPDATE plan_entries SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM plan_entries WHERE id = :id")
    suspend fun delete(id: Long)
}

/**
 * The plan for hard moments of Mein Warum (SPEC.md §18; #177): in the user's own words, what helps in a crisis, one
 * thing after the other. The app gives only its six [PlanSection]s, to be renamed and hidden; everything in them comes
 * from her, no numbers, links or advice of the app's. Like the board, nothing keeps when it was opened, the search
 * passes it by, and it is in the backups. [database] is only called on [io], since the first call opens it. Writes run
 * to the end once started, even if the screen that started them goes away.
 */
class SafetyPlan(
    private val database: () -> HubDatabase,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val dao get() = database().plan()

    /** All six sections in their order, hidden and empty ones too. */
    fun parts(): Flow<List<PlanPart>> = flow {
        emitAll(
            combine(dao.observeSections(), dao.observeEntries()) { settings, entries ->
                val bySection = settings.associateBy { it.section }
                val entriesOf = entries.groupBy { it.section }
                PlanSection.entries.map { section ->
                    val setting = bySection[section.stored]
                    PlanPart(section, setting?.title, setting?.hidden ?: false, entriesOf[section.stored].orEmpty())
                }
            },
        )
    }.flowOn(io)

    /** Adds [text] as an entry at the end of [section]; refused, with nothing saved, for its problems. */
    suspend fun add(section: PlanSection, text: String): Saving<PlanProblem> {
        val cleaned = InputText.singleLine(text)
        problemsOf(cleaned).takeIf { it.isNotEmpty() }?.let { return Saving.Refused(it) }
        return write {
            database().withTransaction {
                val position = (dao.lastPosition(section.stored) ?: -1) + 1
                Saving.Saved(dao.insert(PlanEntry(section = section.stored, text = cleaned, position = position)))
            }
        }
    }

    /** The entry [id] with [text] in its place; refused, with nothing saved, for its problems, or if it is gone. */
    suspend fun change(id: Long, text: String): Saving<PlanProblem> {
        val cleaned = InputText.singleLine(text)
        problemsOf(cleaned).takeIf { it.isNotEmpty() }?.let { return Saving.Refused(it) }
        return write {
            database().withTransaction {
                if (dao.find(id) == null) return@withTransaction Saving.Refused(setOf(PlanProblem.Gone))
                dao.setText(id, cleaned)
                Saving.Saved(id)
            }
        }
    }

    /** Deletes the entry [id], if it is still there. */
    suspend fun delete(id: Long) = write { dao.delete(id) }

    /** Moves the entry [id] one place up in its section ("Nach vorn"); the first stays. */
    suspend fun forward(id: Long) = moveBy(id, -1)

    /** Moves the entry [id] one place down in its section ("Nach hinten"); the last stays. */
    suspend fun back(id: Long) = moveBy(id, 1)

    /** Moves the entry [id] to [index] in its section, as dragged there; past the end, it goes last. */
    suspend fun move(id: Long, index: Int) = write {
        database().withTransaction {
            val entry = dao.find(id) ?: return@withTransaction
            val order = dao.entriesOf(entry.section).toMutableList()
            order.removeAll { it.id == id }
            order.add(index.coerceIn(0, order.size), entry)
            order.forEachIndexed { position, it -> if (it.position != position) dao.setPosition(it.id, position) }
        }
    }

    /**
     * Puts [section] under [title], on one line; blank, under the app's heading again. False, with nothing changed, for
     * more than [TITLE_MAX] characters.
     */
    suspend fun rename(section: PlanSection, title: String): Boolean {
        val cleaned = InputText.singleLine(title)
        if (InputText.lengthOf(cleaned) > TITLE_MAX) return false
        val own = cleaned.takeIf(InputText::isVisible)
        write {
            database().withTransaction {
                val setting = dao.section(section.stored) ?: PlanSectionSetting(section.stored)
                dao.setSection(setting.copy(title = own))
            }
        }
        return true
    }

    /** Hides [section] from the plan as it is looked at, or shows it again; its entries and heading stay. */
    suspend fun hide(section: PlanSection, hidden: Boolean) = write {
        database().withTransaction {
            val setting = dao.section(section.stored) ?: PlanSectionSetting(section.stored)
            dao.setSection(setting.copy(hidden = hidden))
        }
    }

    private suspend fun moveBy(id: Long, step: Int) = write {
        database().withTransaction {
            val entry = dao.find(id) ?: return@withTransaction
            val index = dao.entriesOf(entry.section).indexOfFirst { it.id == id }
            move(id, (index + step).coerceAtLeast(0))
        }
    }

    private fun problemsOf(text: String): Set<PlanProblem> = buildSet {
        if (!InputText.isVisible(text)) add(PlanProblem.Empty)
        if (InputText.lengthOf(text) > ENTRY_MAX) add(PlanProblem.TooLong)
    }

    private suspend fun <T> write(block: suspend () -> T): T = withContext(io + NonCancellable) { block() }

    companion object {
        /** The longest entry, in characters (SPEC.md §18). */
        const val ENTRY_MAX = 300

        /** The longest heading of a section, in characters (SPEC.md §18). */
        const val TITLE_MAX = 100
    }
}
