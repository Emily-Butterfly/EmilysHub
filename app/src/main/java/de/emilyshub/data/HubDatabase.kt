package de.emilyshub.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import de.emilyshub.backup.BackupDao
import de.emilyshub.inbox.InboxDao
import de.emilyshub.inbox.InboxEntry
import de.emilyshub.languages.Exam
import de.emilyshub.languages.Card
import de.emilyshub.languages.CardDao
import de.emilyshub.languages.CardGoal
import de.emilyshub.languages.CardPrompt
import de.emilyshub.languages.CardReview
import de.emilyshub.languages.CardSettings
import de.emilyshub.languages.Language
import de.emilyshub.languages.LanguageDao
import de.emilyshub.languages.Lesson
import de.emilyshub.languages.LessonAttachment
import de.emilyshub.languages.LessonTopic
import de.emilyshub.languages.Teacher
import de.emilyshub.languages.TeacherLanguage
import de.emilyshub.languages.Topic
import de.emilyshub.ledger.Booking
import de.emilyshub.ledger.ClosedBudget
import de.emilyshub.ledger.ClosedMonth
import de.emilyshub.ledger.LedgerCategory
import de.emilyshub.ledger.LedgerDao
import de.emilyshub.ledger.MonthBudget
import de.emilyshub.ledger.MonthTotalBudget
import de.emilyshub.ledger.OpeningBalance
import de.emilyshub.ledger.RecurringBooking
import de.emilyshub.ledger.SkippedEntry
import de.emilyshub.ledger.StandardTotalBudget
import de.emilyshub.ledger.Subscription
import de.emilyshub.ledger.SubscriptionDao
import de.emilyshub.notes.GeneralTab
import de.emilyshub.notes.Note
import de.emilyshub.notes.NoteDao
import de.emilyshub.notes.NoteFolder
import de.emilyshub.notes.NoteGoal
import de.emilyshub.notes.NoteRoutine
import de.emilyshub.notes.NoteTab
import de.emilyshub.notes.NoteTag
import de.emilyshub.notes.NoteTodo
import de.emilyshub.places.Place
import de.emilyshub.places.PlaceDao
import de.emilyshub.places.PlaceWifi
import de.emilyshub.routines.ChecklistItem
import de.emilyshub.routines.ChecklistTick
import de.emilyshub.routines.Occurrence
import de.emilyshub.routines.RestDay
import de.emilyshub.routines.Routine
import de.emilyshub.routines.RoutineDao
import de.emilyshub.routines.RoutinePlace
import de.emilyshub.routines.RoutineTag
import de.emilyshub.routines.RunDao
import de.emilyshub.routines.RunRow
import de.emilyshub.search.SearchDao
import de.emilyshub.stats.WeekReviewDao
import de.emilyshub.tags.Tag
import de.emilyshub.tags.TagDao
import de.emilyshub.todos.Todo
import de.emilyshub.todos.TodoChecklistItem
import de.emilyshub.todos.TodoDao
import de.emilyshub.todos.TodoPlace
import de.emilyshub.todos.TodoTag
import de.emilyshub.vault.VaultDao
import de.emilyshub.warum.PlanDao
import de.emilyshub.warum.PlanEntry
import de.emilyshub.warum.PlanSectionSetting
import de.emilyshub.warum.Reason
import de.emilyshub.warum.ReasonDao
import de.emilyshub.wishes.Wish
import de.emilyshub.wishes.WishDao
import de.emilyshub.wishes.WishTag
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

/**
 * The app's only database, encrypted with SQLCipher (SPEC.md §9).
 *
 * Every schema change bumps [VERSION] and adds a hand-written migration to [MIGRATIONS]. There is
 * deliberately no destructive fallback: a missing migration fails loudly instead of wiping data.
 */
@Database(
    entities = [
        Setting::class, Routine::class, Occurrence::class, RestDay::class, ChecklistItem::class, ChecklistTick::class, Tag::class, RoutineTag::class,
        Place::class, PlaceWifi::class, RoutinePlace::class,
        Todo::class, TodoChecklistItem::class, TodoTag::class, TodoPlace::class,
        Wish::class, WishTag::class,
        NoteTab::class, Note::class, NoteFolder::class, GeneralTab::class,
        NoteGoal::class, NoteTodo::class, NoteRoutine::class, NoteTag::class,
        LedgerCategory::class, Booking::class, RecurringBooking::class, ClosedMonth::class, SkippedEntry::class,
        ClosedBudget::class, OpeningBalance::class, MonthBudget::class, StandardTotalBudget::class, MonthTotalBudget::class,
        Subscription::class,
        Language::class, Teacher::class, TeacherLanguage::class, Lesson::class, Exam::class, Topic::class, LessonTopic::class,
        LessonAttachment::class,
        InboxEntry::class,
        RunRow::class,
        Card::class, CardPrompt::class, CardReview::class, CardGoal::class, CardSettings::class,
        Reason::class,
        PlanSectionSetting::class, PlanEntry::class,
        de.emilyshub.learning.SubjectFolder::class,
        de.emilyshub.learning.Subject::class, de.emilyshub.learning.LearningExam::class,
        de.emilyshub.learning.LearningTopic::class, de.emilyshub.learning.LearningCard::class,
        de.emilyshub.learning.LearningSubquestion::class, de.emilyshub.learning.LearningReview::class,
        de.emilyshub.learning.LearningKeyword::class, de.emilyshub.learning.LearningTopicKeyword::class,
        de.emilyshub.learning.LearningCardKeyword::class, de.emilyshub.learning.LearningImage::class,
        de.emilyshub.learning.LearningSettings::class,
    ],
    version = HubDatabase.VERSION,
)
@TypeConverters(Converters::class)
abstract class HubDatabase : RoomDatabase() {
    abstract fun settings(): SettingsDao

    abstract fun routines(): RoutineDao

    abstract fun tags(): TagDao

    abstract fun places(): PlaceDao

    abstract fun todos(): TodoDao

    abstract fun wishes(): WishDao

    abstract fun notes(): NoteDao

    abstract fun ledger(): LedgerDao

    abstract fun subscriptions(): SubscriptionDao

    abstract fun languages(): LanguageDao

    abstract fun cards(): CardDao

    abstract fun learning(): de.emilyshub.learning.LearningDao

    abstract fun inbox(): InboxDao

    abstract fun runs(): RunDao

    abstract fun search(): SearchDao

    abstract fun backup(): BackupDao

    abstract fun reasons(): ReasonDao

    abstract fun plan(): PlanDao

    abstract fun vault(): VaultDao

    abstract fun weekReview(): WeekReviewDao

    companion object {
        const val VERSION = 82
        internal const val NAME = "emilyshub.db"
        private const val KEY_BYTES = 32

        /**
         * Opens the database with its 256-bit [key]; a wrong key fails on first access, and one of a newer version of the
         * app with a [NewerSchemaException], leaving it as it is.
         */
        fun open(context: Context, key: ByteArray, name: String = NAME): HubDatabase =
            Room.databaseBuilder(context, HubDatabase::class.java, name)
                .openHelperFactory(NoticingNewer(openHelpers(key)))
                .addMigrations(*MIGRATIONS.toTypedArray())
                .build()

        /** The file of the app's database on the phone, or of one by another [name]. */
        fun file(context: Context, name: String = NAME): File = context.getDatabasePath(name)

        /** SQLCipher's, for databases with the 256-bit [key]: the app's database, and those its backups are migrated in. */
        fun openHelpers(key: ByteArray): SupportSQLiteOpenHelper.Factory {
            require(key.size == KEY_BYTES) { "The database key must be $KEY_BYTES bytes" }
            System.loadLibrary("sqlcipher")
            return SupportOpenHelperFactory(rawKey(key))
        }

        /** From each version to the next; also for backups of older versions (SPEC.md §10). */
        val MIGRATIONS: List<Migration> = listOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
            MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
            MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16,
            MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22,
            MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28,
            MIGRATION_28_29, MIGRATION_29_30, MIGRATION_30_31, MIGRATION_31_32, MIGRATION_32_33, MIGRATION_33_34,
            MIGRATION_34_35, MIGRATION_35_36, MIGRATION_36_37, MIGRATION_37_38, MIGRATION_38_39, MIGRATION_39_40,
            MIGRATION_40_41, MIGRATION_41_42, MIGRATION_42_43, MIGRATION_43_44,
            MIGRATION_44_45, MIGRATION_45_46, MIGRATION_46_47, MIGRATION_47_48, MIGRATION_48_49,
            MIGRATION_49_50, MIGRATION_50_51, MIGRATION_51_52, MIGRATION_52_53, MIGRATION_53_54, MIGRATION_54_55, MIGRATION_55_56, MIGRATION_56_57, MIGRATION_57_58, MIGRATION_58_59, MIGRATION_59_60, MIGRATION_60_61, MIGRATION_61_62, MIGRATION_62_63, MIGRATION_63_64, MIGRATION_64_65, MIGRATION_65_66, MIGRATION_66_67, MIGRATION_67_68, MIGRATION_68_69, MIGRATION_69_70, MIGRATION_70_71, MIGRATION_71_72, MIGRATION_72_73, MIGRATION_73_74, MIGRATION_74_75, MIGRATION_75_76, MIGRATION_76_77, MIGRATION_77_78, MIGRATION_78_79, MIGRATION_79_80, MIGRATION_80_81, MIGRATION_81_82,
        )

        /** SQLCipher's raw-key form, x'<64 hex digits>': the key is used as is, without slow passphrase derivation. */
        internal fun rawKey(key: ByteArray): ByteArray =
            "x'${key.toHexString()}'".toByteArray()
    }
}

/** The database was written by a newer version of the app, with a schema of [version] (#100). */
class NewerSchemaException(val version: Int) : IllegalStateException("The database is of a newer version")

/**
 * Opens with [factory], only one of a newer version fails with a [NewerSchemaException] before anything is changed, and
 * nothing is ever deleted as damaged, so that the app can lay it aside instead (#100).
 */
private class NoticingNewer(private val factory: SupportSQLiteOpenHelper.Factory) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val callback = configuration.callback
        val noticing = object : SupportSQLiteOpenHelper.Callback(callback.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = callback.onConfigure(db)

            override fun onCreate(db: SupportSQLiteDatabase) = callback.onCreate(db)

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                callback.onUpgrade(db, oldVersion, newVersion)

            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                throw NewerSchemaException(oldVersion)

            override fun onOpen(db: SupportSQLiteDatabase) = callback.onOpen(db)

            override fun onCorruption(db: SupportSQLiteDatabase) = Unit
        }
        return factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name)
                .callback(noticing)
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .allowDataLossOnRecovery(configuration.allowDataLossOnRecovery)
                .build(),
        )
    }
}
