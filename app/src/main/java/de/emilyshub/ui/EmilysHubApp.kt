package de.emilyshub.ui

import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.emilyshub.Hub
import de.emilyshub.R
import de.emilyshub.backup.Backups
import de.emilyshub.data.Design
import de.emilyshub.data.Settings
import de.emilyshub.data.Unopenable
import de.emilyshub.languages.CardSelection
import de.emilyshub.ledger.Ledger
import de.emilyshub.ledger.Subscriptions
import de.emilyshub.notes.Notes
import de.emilyshub.places.Places
import de.emilyshub.routines.OpensTracking
import de.emilyshub.routines.Routines
import de.emilyshub.search.Search
import de.emilyshub.stats.StreakRule
import de.emilyshub.tags.Tags
import de.emilyshub.today.Heute
import de.emilyshub.today.SavedEntries
import de.emilyshub.todos.Todos
import de.emilyshub.ui.backups.BackupScreen
import de.emilyshub.ui.backups.BackupWarningCard
import de.emilyshub.ui.backups.RescueScreen
import de.emilyshub.ui.doku.DokuArea
import de.emilyshub.ui.doku.DokuMenu
import de.emilyshub.ui.fields.LocalProblemReveal
import de.emilyshub.ui.fields.ProblemReveal
import de.emilyshub.ui.inbox.CaptureField
import de.emilyshub.ui.inbox.CaptureScreen
import de.emilyshub.ui.inbox.InboxLine
import de.emilyshub.ui.inbox.InboxScreen
import de.emilyshub.ui.languages.AttachmentViewerScreen
import de.emilyshub.ui.languages.CardEditorScreen
import de.emilyshub.ui.languages.CardEditorTarget
import de.emilyshub.ui.languages.LanguageListScreen
import de.emilyshub.ui.languages.LanguagePageScreen
import de.emilyshub.ui.languages.LanguagesHomeScreen
import de.emilyshub.ui.languages.LanguagesMenu
import de.emilyshub.ui.languages.LessonEditorScreen
import de.emilyshub.ui.languages.LessonEditorTarget
import de.emilyshub.ui.languages.PracticeScreen
import de.emilyshub.ui.languages.WorkloadsDoneWhileShown
import de.emilyshub.ui.languages.TeacherEditorScreen
import de.emilyshub.ui.languages.TeacherListScreen
import de.emilyshub.ui.ledger.BookingEditorScreen
import de.emilyshub.ui.ledger.BookingEditorTarget
import de.emilyshub.ui.ledger.BudgetCalculatorScreen
import de.emilyshub.ui.ledger.LedgerArchiveScreen
import de.emilyshub.ui.ledger.LedgerButton
import de.emilyshub.ui.ledger.LedgerCategoriesScreen
import de.emilyshub.ui.ledger.LedgerIconButton
import de.emilyshub.ui.ledger.LedgerScreen
import de.emilyshub.ui.ledger.LedgerYearScreen
import de.emilyshub.ui.ledger.RecurringEditorScreen
import de.emilyshub.ui.ledger.RecurringListScreen
import de.emilyshub.ui.ledger.SubscriptionEditorScreen
import de.emilyshub.ui.ledger.SubscriptionEditorTarget
import de.emilyshub.ui.ledger.SubscriptionListScreen
import de.emilyshub.ui.lock.LockScreen
import de.emilyshub.ui.navigation.BackStack
import de.emilyshub.ui.navigation.Destination
import de.emilyshub.ui.navigation.Opening
import de.emilyshub.ui.notes.NoteArchiveScreen
import de.emilyshub.ui.notes.NoteEditorScreen
import de.emilyshub.ui.notes.NoteEditorTarget
import de.emilyshub.ui.notes.NoteTabsScreen
import de.emilyshub.ui.notes.NotesScreen
import de.emilyshub.ui.places.PlaceEditorScreen
import de.emilyshub.ui.places.PlaceEditorTarget
import de.emilyshub.ui.places.PlacesScreen
import de.emilyshub.ui.reminders.ReminderPermissions
import de.emilyshub.ui.routines.ArchiveScreen
import de.emilyshub.ui.routines.RoutineEditorScreen
import de.emilyshub.ui.routines.RoutineEditorTarget
import de.emilyshub.ui.routines.RoutinesScreen
import de.emilyshub.ui.routines.RunScreen
import de.emilyshub.ui.routines.rememberStartRun
import de.emilyshub.ui.search.SearchScreen
import de.emilyshub.ui.settings.SettingsScreen
import de.emilyshub.ui.stats.RoutineStatisticsScreen
import de.emilyshub.ui.stats.StatisticsScreen
import de.emilyshub.ui.stats.WeekReviewScreen
import de.emilyshub.ui.status.SetupWarning
import de.emilyshub.ui.status.StatusScreen
import de.emilyshub.ui.status.rememberUse
import de.emilyshub.ui.tags.TagsScreen
import de.emilyshub.ui.theme.EmilysHubTheme
import de.emilyshub.ui.theme.isDark
import de.emilyshub.ui.today.HeuteFolds
import de.emilyshub.ui.today.PractiseCardsButton
import de.emilyshub.ui.today.StreakFlameButton
import de.emilyshub.ui.today.TodayScreen
import de.emilyshub.ui.today.YesterdayScreen
import de.emilyshub.ui.today.rememberEntryButton
import de.emilyshub.ui.today.rememberHeute
import de.emilyshub.ui.todos.TodoArchiveScreen
import de.emilyshub.ui.todos.TodoEditorScreen
import de.emilyshub.ui.todos.TodoEditorTarget
import de.emilyshub.ui.todos.TodosScreen
import de.emilyshub.ui.tracking.HealthRationaleScreen
import de.emilyshub.ui.tracking.TrackingArea
import de.emilyshub.ui.tracking.TrackingMenu
import de.emilyshub.ui.warum.FontLicensesScreen
import de.emilyshub.ui.warum.ReasonEditorScreen
import de.emilyshub.ui.warum.ReasonEditorTarget
import de.emilyshub.ui.warum.ReasonViewerScreen
import de.emilyshub.ui.warum.ReasonsBoard
import de.emilyshub.ui.warum.SafetyPlanScreen
import de.emilyshub.ui.warum.SlideshowScreen
import de.emilyshub.ui.warum.WarumMenu
import de.emilyshub.ui.wishes.WishEditorScreen
import de.emilyshub.ui.wishes.WishEditorTarget
import de.emilyshub.ui.wishes.WishReviewScreen
import de.emilyshub.ui.wishes.WishlistScreen
import kotlin.math.roundToInt

/**
 * The whole UI. Nothing is drawn before the data are opened and the settings known, not even the theme, and nothing but
 * the lock screen while the app is locked (SPEC.md §9). Data that cannot be opened show the way out instead (#100),
 * behind the lock all the same, which counts as on then, as its setting cannot be read. What a reminder tapped asks to
 * open ([opening]) opens once the app is unlocked, over what was open, and [onOpened] says so; "Starten" on a reminder
 * answers it first, then opens its run, or Heute should it be answered already (#103).
 */
@Composable
fun EmilysHubApp(hub: Hub, opening: Opening? = null, onOpened: () -> Unit = {}) {
    val settings = hub.settings
    val lock = hub.appLock
    val authenticator = hub.authenticator
    val activity = LocalActivity.current as ComponentActivity
    // Each time the data may have come to open: on start, and once a way out has opened them.
    var attempt by remember { mutableIntStateOf(0) }
    var unopenable by remember { mutableStateOf<Unopenable?>(null) }
    LaunchedEffect(settings, lock, attempt) {
        val reason = hub.data.check()
        unopenable = reason
        lock.setEnabled(if (reason == null) settings.load().appLockEnabled else true)
    }
    unopenable?.let { reason ->
        EmilysHubTheme(darkTheme = isSystemInDarkTheme()) {
            if (lock.isLocked) {
                LockScreen(onUnlock = { authenticator.authenticate(activity, lock::unlock) })
            } else {
                RescueScreen(reason, hub.data, hub.rescue, onOpened = { attempt++ })
            }
        }
        return
    }
    val current = settings.current ?: return

    val darkTheme = isDark(current.design)
    SystemFollowsDesign(activity, current.design, darkTheme)

    // Keeps the open area and screen while the content is gone behind the lock screen.
    val lockedAwayState = rememberSaveableStateHolder()
    EmilysHubTheme(darkTheme = darkTheme) {
        if (lock.isLocked) {
            LockScreen(onUnlock = { authenticator.authenticate(activity, lock::unlock) })
        } else {
            lockedAwayState.SaveableStateProvider("content") {
                AppShell(hub, current, opening, onOpened)
            }
        }
    }
}

/**
 * What Android draws around and before the app's own frames follows the in-app design too: the
 * status and navigation bar icons, and from Android 12 on the window background and the starting
 * window shown on launch and return. Android keeps the latter choice itself, so it already applies
 * on the next cold start, before the settings are loaded.
 */
@Composable
private fun SystemFollowsDesign(activity: ComponentActivity, design: Design, darkTheme: Boolean) {
    DisposableEffect(activity, design, darkTheme) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // A change recreates the activity, like any dark mode switch; its screen state is kept.
            activity.getSystemService(UiModeManager::class.java).setApplicationNightMode(
                when (design) {
                    Design.System -> UiModeManager.MODE_NIGHT_AUTO
                    Design.Light -> UiModeManager.MODE_NIGHT_NO
                    Design.Dark -> UiModeManager.MODE_NIGHT_YES
                },
            )
        }
        onDispose {}
    }
}

@Composable
private fun AppShell(hub: Hub, settings: Settings, opening: Opening?, onOpened: () -> Unit) {
    // A day's workload of cards done at its limit does its routines, also without an answer (SPEC.md §15; #156).
    WorkloadsDoneWhileShown(hub.flashcards.workloads, hub.day)
    de.emilyshub.ui.today.LearningWorkloadsDoneWhileShown(hub.learning, hub.day)
    // Saves to its end by itself, though the shell is gone meanwhile behind the lock (AppSettings).
    val scope = rememberCoroutineScope()
    var current by rememberSaveable { mutableStateOf(TopLevelDestination.Today) }
    // The screens open over the tabs, each going back to the one it was opened from.
    var stack by rememberSaveable { mutableStateOf(BackStack()) }
    val open = { destination: Destination -> stack = stack.push(destination) }
    val back = { stack = stack.pop() }
    // Here, so that they stay while an entry is open and while another tab shows.
    var tabs by rememberSaveable { mutableStateOf(TabViews()) }
    // An entry of Tracking opened from a routine (#169), once left, saved or not, goes back to where it was opened from.
    val changeTabs = { changed: TabViews ->
        val errand = tabs.errand
        tabs = changed
        if (errand != null && changed.errand == null && current == TopLevelDestination.More) current = errand.from
    }
    // Whether Heute shows yesterday, to catch up on (SPEC.md §1): kept while a screen is open over it, but not past
    // another tab, a new start or the lock, after which Heute shows the day it is again.
    var yesterday by remember { mutableStateOf(false) }
    // Which of Heute's blocks are open (SPEC.md §1): likewise kept while a screen is open over it, but folded again past
    // another tab, a new start or the lock, so that the first look at Heute is always the same.
    var folds by remember { mutableStateOf(HeuteFolds()) }
    // "Starten" on Heute and on a reminder (SPEC.md §2), asking first should another run be running.
    val startRun = rememberStartRun(hub.runs, hub.routines) { occurrence, routine ->
        // Started again from its reminder while it shows, it is not opened twice.
        Destination.Run(occurrence, routine).let { if (stack.top != it) open(it) }
    }
    // "Eintragen" on a routine (#169): the entry of Tracking it opens, behind Tracking's lock too; Heute should it have
    // been answered meanwhile.
    val track: suspend (Long) -> Unit = { occurrenceId ->
        val opens = hub.routines.tracking(occurrenceId)
        if (opens == null) {
            current = TopLevelDestination.Today
        } else {
            val now = hub.day.now().atZone(hub.day.zone())
            tabs = tabs.track(TrackingErrand.of(occurrenceId, opens, now, from = current))
            current = TopLevelDestination.More
        }
        yesterday = false
    }
    // The big button on Heute (#189): the day's morning or evening entry, as "Eintragen" on a routine opens it.
    val trackEntry = { opens: OpensTracking ->
        val now = hub.day.now().atZone(hub.day.zone())
        tabs = tabs.track(TrackingErrand.of(occurrenceId = null, opens, now, from = current))
        current = TopLevelDestination.More
        yesterday = false
    }
    LaunchedEffect(opening) {
        when (opening) {
            null -> return@LaunchedEffect
            // Asked for again while it shows, it is not opened twice.
            is Opening.Show -> if (stack.top != opening.destination) stack = stack.push(opening.destination)
            is Opening.StartRun -> when (val run = hub.startFromReminder(opening.occurrenceId)) {
                // Answered meanwhile: Heute, under what may be open over it, a draft in an editor say.
                null -> {
                    current = TopLevelDestination.Today
                    yesterday = false
                }
                else -> startRun(run.occurrenceId, run.routineId)
            }
            is Opening.Track -> track(opening.occurrenceId)
        }
        onOpened()
    }

    // What a screen over the tabs keeps while one opened from it covers it: what was typed in an editor a note was
    // opened from, say. The tabs keep only what is kept here above.
    val screens = rememberSaveableStateHolder()
    ForgetClosedScreens(screens, stack)
    val openNote = { id: Long -> open(Destination.NoteEditor(NoteEditorTarget.Edit(id))) }
    // A new place, from the places in the settings or right in the field of an editor (#112).
    val newPlace = { open(Destination.PlaceEditor(PlaceEditorTarget.New)) }
    val top = stack.top
    if (top == null) {
        // Heute is the start screen: back from any other area returns there before leaving the app.
        BackHandler(enabled = current != TopLevelDestination.Today) { current = TopLevelDestination.Today }
        // What is open in Sonstiges goes back to its list first; within the Doku or Tracking, to the page it was opened from first.
        BackHandler(enabled = current == TopLevelDestination.More && tabs.more != null) { changeTabs(tabs.backInMore()) }
        // Back from yesterday leads to Heute.
        BackHandler(enabled = current == TopLevelDestination.Today && yesterday) { yesterday = false }
        TopLevelScaffold(
            hub = hub,
            current = current,
            onSelect = {
                yesterday = false
                folds = HeuteFolds()
                // Sonstiges tapped again leads to its list, as the back arrow does. Left for another tab, the Doku and
                // Tracking lock and Sonstiges shows its list again on return.
                if (it == TopLevelDestination.More && current == it) {
                    tabs = tabs.closeMore()
                } else {
                    if (tabs.more?.locks == true) tabs = tabs.closeMore()
                    // Mein Warum comes back as it is looked at, not edited (SPEC.md §18).
                    if (tabs.warumEditing) tabs = tabs.copy(warumEditing = false)
                    current = it
                }
            },
            yesterday = yesterday,
            onYesterdayChange = { yesterday = it },
            folds = folds,
            onFoldsChange = { folds = it },
            tabs = tabs,
            onTabsChange = changeTabs,
            open = open,
            startRun = startRun,
            track = { occurrenceId -> scope.launchNow { track(occurrenceId) } },
            trackEntry = trackEntry,
            onErrandSaved = {
                tabs.errand?.let { errand ->
                    scope.launchNow {
                        // For Heute's button to go until its next window (#189): that it was saved, nothing of it.
                        errand.entry?.let { hub.settings.setEntrySaved(it) }
                        // Only one still open: answered meanwhile, say while Tracking was locked, it stays as it was.
                        errand.occurrenceId?.let { occurrence ->
                            if (hub.routines.tracking(occurrence) != null) hub.routines.markDone(occurrence)
                        }
                    }
                }
                changeTabs(tabs.closeMore())
            },
        )
        if (!settings.remindersAsked) {
            AskOnceSomethingReminds(hub.routines, hub.todos, hub.subscriptions) { scope.launchNow { hub.settings.setRemindersAsked() } }
        }
        return
    }
    BackHandler(onBack = back)
    // Problems found on saving come into view, one per try, on each screen anew (SPEC.md §8).
    val reveal = remember(stack.topStateKey) { ProblemReveal() }
    CompositionLocalProvider(LocalProblemReveal provides reveal) {
        screens.SaveableStateProvider(checkNotNull(stack.topStateKey)) {
            when (top) {
                is Destination.NoteEditor -> NoteEditorScreen(
                    notes = hub.notes,
                    tags = hub.tags,
                    inbox = hub.inbox,
                    target = top.target,
                    onClose = back,
                    learning = hub.learning,
                    onCreateLearningCard = { subjectId, clozeText, source ->
                        open(
                            Destination.LearningCardEditor(
                                de.emilyshub.ui.learning.LearningCardEditorTarget.New(
                                    subjectId = subjectId,
                                    initialText = clozeText,
                                    initialSource = source,
                                ),
                            ),
                        )
                    },
                )
                is Destination.TodoEditor -> TodoEditorScreen(
                    hub.todos, hub.day, hub.wishes, hub.tags, hub.places, hub.notes, hub.inbox, top.target, hub.toneCollection,
                    onClose = back, onOpenNote = openNote, onNewPlace = newPlace,
                )
                Destination.TodoArchive ->
                    TodoArchiveScreen(
                        hub.todos, hub.day, onOpen = { open(Destination.TodoEditor(TodoEditorTarget.Edit(it))) }, onBack = back,
                    )
                is Destination.WishEditor -> WishEditorScreen(
                    wishes = hub.wishes,
                    day = hub.day,
                    todos = hub.todos,
                    tags = hub.tags,
                    notes = hub.notes,
                    languages = hub.languages,
                    learning = hub.learning,
                    target = top.target,
                    onClose = back,
                    onOpenNote = openNote,
                    // A new editor for each wish, so that one opened from another starts afresh.
                    onOpenWish = { stack = stack.replaceTop(Destination.WishEditor(it)) },
                    // The to-do made of it in its place, going back where it would.
                    onOpenTodo = { stack = stack.replaceTop(Destination.TodoEditor(TodoEditorTarget.Edit(it))) },
                )
                Destination.WishReview ->
                    WishReviewScreen(hub.wishes, onOpen = { open(Destination.WishEditor(WishEditorTarget.Edit(it))) }, onBack = back)
                is Destination.BookingEditor -> BookingEditorScreen(hub.ledger, top.target, onClose = back)
                is Destination.RecurringEditor -> RecurringEditorScreen(
                    hub.ledger, hub.subscriptions, top.target, onClose = back,
                    onOpenSubscription = { open(Destination.SubscriptionEditor(it)) },
                )
                Destination.Subscriptions ->
                    SubscriptionListScreen(hub.subscriptions, hub.day, onOpen = { open(Destination.SubscriptionEditor(it)) }, onBack = back)
                is Destination.SubscriptionEditor -> SubscriptionEditorScreen(hub.subscriptions, hub.ledger, top.target, onClose = back)
                is Destination.LanguagePage -> LanguagePageScreen(
                    languages = hub.languages,
                    wishes = hub.wishes,
                    flashcards = hub.flashcards,
                    speech = hub.speech,
                    day = hub.day,
                    languageId = top.languageId,
                    examId = top.examId,
                    cards = top.cards,
                    onOpenLesson = { open(Destination.LessonEditor(LessonEditorTarget.Edit(it))) },
                    onCreateLesson = { open(Destination.LessonEditor(LessonEditorTarget.New(top.languageId))) },
                    onOpenCard = { open(Destination.CardEditor(CardEditorTarget.Edit(it))) },
                    onCreateCard = { open(Destination.CardEditor(CardEditorTarget.New(top.languageId))) },
                    onPractiseSelection = { open(Destination.Practice(top.languageId, selection = it)) },
                    onPractice = { open(Destination.Practice(top.languageId)) },
                    onBack = back,
                )
                is Destination.LessonEditor -> LessonEditorScreen(
                    hub.languages, hub.lessonFiles, hub.flashcards, top.target, onClose = back,
                    onOpenAttachment = { open(Destination.AttachmentViewer(it)) },
                )
                is Destination.CardEditor -> CardEditorScreen(
                    hub.flashcards, hub.speech, hub.inbox, top.target, onClose = back,
                    onOpenCard = { open(Destination.CardEditor(CardEditorTarget.Edit(it))) },
                )
                is Destination.Practice -> PracticeScreen(
                    hub.flashcards, hub.speech, hub.day, top.languageId, onBack = back, selection = top.selection,
                    onEditCard = { open(Destination.CardEditor(CardEditorTarget.Edit(it))) },
                    onPractiseNext = { stack = stack.replaceTop(Destination.Practice(it)) },
                    onPractiseMissed = { stack = stack.replaceTop(Destination.Practice(top.languageId, CardSelection.Missed)) },
                    random = hub.learningRandom,
                )
                is Destination.AttachmentViewer -> AttachmentViewerScreen(hub.lessonFiles, top.attachment, onBack = back)
                is Destination.ReasonEditor -> ReasonEditorScreen(hub.reasons, top.target, onClose = back, onOpenLicenses = { open(Destination.FontLicenses) })
                Destination.FontLicenses -> FontLicensesScreen(onBack = back)
                is Destination.ReasonViewer -> ReasonViewerScreen(hub.reasons, top.reasonId, onBack = back)
                Destination.Slideshow -> SlideshowScreen(hub.reasons, onBack = back)
                Destination.SafetyPlan -> SafetyPlanScreen(hub.safetyPlan, onBack = back)
                Destination.LanguageList ->
                    LanguageListScreen(hub.languages, hub.speech, onOpen = { open(Destination.LanguagePage(it)) }, onBack = back)
                Destination.TeacherList ->
                    TeacherListScreen(hub.languages, onOpen = { open(Destination.TeacherEditor(it)) }, onBack = back)
                is Destination.TeacherEditor -> TeacherEditorScreen(hub.languages, top.target, onClose = back)
                Destination.LearningSubjectList -> de.emilyshub.ui.learning.SubjectListScreen(
                    learning = hub.learning,
                    onOpenSubject = { open(Destination.LearningSubjectPage(it)) },
                    onBack = back,
                )
                Destination.LearningKeywordList -> de.emilyshub.ui.learning.LearningKeywordsScreen(
                    learning = hub.learning,
                    onPractiseKeyword = { kwId ->
                        open(Destination.LearningPractice(subjectId = null, selection = de.emilyshub.learning.LearningSelection.Keyword(kwId)))
                    },
                    onBack = back,
                )
                is Destination.LearningSubjectPage -> de.emilyshub.ui.learning.SubjectPageScreen(
                    learning = hub.learning,
                    day = hub.day,
                    subjectId = top.subjectId,
                    initialCardsTab = top.cards,
                    onCreateCard = { open(Destination.LearningCardEditor(de.emilyshub.ui.learning.LearningCardEditorTarget.New(it))) },
                    onOpenCard = { open(Destination.LearningCardEditor(de.emilyshub.ui.learning.LearningCardEditorTarget.Edit(it))) },
                    onOpenGenerators = { open(Destination.LearningGenerators(top.subjectId)) },
                    onPractice = { open(Destination.LearningPractice(top.subjectId, options = it)) },
                    onPractiseSelection = { open(Destination.LearningPractice(top.subjectId, selection = it)) },
                    onPractiseKeyword = { kwId ->
                        open(Destination.LearningPractice(subjectId = null, selection = de.emilyshub.learning.LearningSelection.Keyword(kwId)))
                    },
                    onBack = back,
                )
                is Destination.LearningGenerators -> de.emilyshub.ui.learning.LearningGeneratorsScreen(
                    learning = hub.learning,
                    subjectId = top.subjectId,
                    onPractiseGenerator = { subId ->
                        open(
                            Destination.LearningPractice(
                                subjectId = top.subjectId,
                                selection = de.emilyshub.learning.LearningSelection.Generator(subId),
                            ),
                        )
                    },
                    onBack = back,
                )
                is Destination.LearningCardEditor -> de.emilyshub.ui.learning.LearningCardEditorScreen(
                    learning = hub.learning,
                    target = top.target,
                    onClose = back,
                )
                is Destination.LearningPractice -> de.emilyshub.ui.learning.LearningPracticeScreen(
                    learning = hub.learning,
                    day = hub.day,
                    subjectId = top.subjectId,
                    selection = top.selection,
                    options = top.options,
                    random = hub.learningRandom,
                    onEditCard = { open(Destination.LearningCardEditor(de.emilyshub.ui.learning.LearningCardEditorTarget.Edit(it))) },
                    onPractiseMissed = {
                        stack = stack.replaceTop(
                            Destination.LearningPractice(top.subjectId, selection = de.emilyshub.learning.LearningSelection.Missed),
                        )
                    },
                    onBack = back,
                )
                Destination.Capture -> CaptureScreen(hub.inbox, onBack = back)
                Destination.HealthRationale -> HealthRationaleScreen(onBack = back)
                Destination.Inbox -> InboxScreen(
                    hub.inbox, hub.todos, hub.flashcards, hub.day, onSort = { into, entry -> open(Destination.sorting(into, entry)) }, onBack = back,
                )
                Destination.Recurring -> RecurringListScreen(hub.ledger, onOpen = { open(Destination.RecurringEditor(it)) }, onBack = back)
                Destination.LedgerArchive ->
                    LedgerArchiveScreen(hub.ledger, onOpen = { stack = stack.openArchivedMonth(it) }, onBack = back)
                is Destination.LedgerYear -> LedgerYearScreen(
                    ledger = hub.ledger,
                    day = hub.day,
                    year = top.year,
                    onYearChange = { stack = stack.replaceTop(Destination.LedgerYear(it)) },
                    onOpenMonth = { open(Destination.Ledger(it)) },
                    onBack = back,
                )
                Destination.LedgerCategories ->
                    LedgerCategoriesScreen(hub.ledger, onOpenCalculator = { open(Destination.BudgetCalculator(null)) }, onBack = back)
                is Destination.BudgetCalculator -> BudgetCalculatorScreen(hub.ledger, top.month, onClose = back)
                is Destination.Ledger -> LedgerScreen(
                    ledger = hub.ledger,
                    day = hub.day,
                    month = top.month,
                    onMonthChange = { stack = stack.replaceTop(Destination.Ledger(it)) },
                    onOpen = { open(Destination.BookingEditor(BookingEditorTarget.Edit(it))) },
                    onCreate = { open(Destination.BookingEditor(BookingEditorTarget.New)) },
                    onOpenCategories = { open(Destination.LedgerCategories) },
                    onOpenRecurring = { open(Destination.Recurring) },
                    onOpenSubscriptions = { open(Destination.Subscriptions) },
                    onOpenArchive = { open(Destination.LedgerArchive) },
                    onOpenYear = { stack = stack.openLedgerYear() },
                    onOpenCalculator = { open(Destination.BudgetCalculator(it)) },
                    onBack = back,
                )
                Destination.NoteTabs -> NoteTabsScreen(hub.notes, onBack = back)
                Destination.NoteArchive -> NoteArchiveScreen(hub.notes, onOpenNote = openNote, onBack = back)
                is Destination.PlaceEditor -> PlaceEditorScreen(hub.places, hub.wifi, hub.location, top.target, onClose = back)
                Destination.Places -> PlacesScreen(
                    places = hub.places,
                    wifi = hub.wifi,
                    location = hub.location,
                    onOpen = { open(Destination.PlaceEditor(PlaceEditorTarget.Edit(it))) },
                    onCreate = newPlace,
                    onBack = back,
                )
                Destination.Status -> StatusScreen(hub.routines, hub.todos, hub.subscriptions, hub::probe, onBack = back)
                Destination.Tags -> TagsScreen(hub.tags, onBack = back)
                Destination.Backups -> BackupScreen(hub.backups, hub.nightlyBackups, hub.data, hub.authenticator, onBack = back)
                Destination.Settings -> SettingsScreen(
                    appSettings = hub.settings,
                    appLock = hub.appLock,
                    canAuthenticate = hub.authenticator::canAuthenticate,
                    tones = hub.toneCollection,
                    onOpenStatus = { open(Destination.Status) },
                    onOpenPlaces = { open(Destination.Places) },
                    onOpenTags = { open(Destination.Tags) },
                    onOpenBackups = { open(Destination.Backups) },
                    onBack = back,
                )
                is Destination.RoutineEditor -> RoutineEditorScreen(
                    hub.routines, hub.day, hub.wishes, hub.tags, hub.places, hub.notes, hub.inbox, hub.languages, hub.learning, top.target, hub.toneCollection,
                    onClose = back, onOpenNote = openNote, onNewPlace = newPlace,
                )
                is Destination.Run -> RunScreen(hub.runs, hub.day, top.occurrenceId, top.routineId, onClose = back)
                Destination.RoutineArchive -> ArchiveScreen(hub.routines, onBack = back)
                is Destination.RoutineStatistics -> RoutineStatisticsScreen(hub.routines, hub.day, top.routineId, onBack = back)
                Destination.Statistics ->
                    StatisticsScreen(
                        hub.routines, hub.todos, hub.day, settings.streakRule,
                        onOpenRoutine = { open(Destination.RoutineStatistics(it)) }, onBack = back,
                        onOpenWeekReview = { open(Destination.WeekReview(hub.weekReviews.thisWeek())) },
                    )
                is Destination.WeekReview -> WeekReviewScreen(
                    reviews = hub.weekReviews,
                    week = top.week,
                    onWeekChange = { stack = stack.replaceTop(Destination.WeekReview(it)) },
                    onBack = back,
                )
                is Destination.Search -> SearchScreen(
                    search = hub.search,
                    query = top.query,
                    onQueryChange = { stack = stack.search(it) },
                    // An entry found opens over the hub.search, which keeps what was searched for.
                    onOpen = { area, id -> open(Destination.found(area, id)) },
                    onBack = back,
                )
            }
        }
    }

}

/**
 * Asks for what reminders need (SPEC.md §11) once something reminds, an active routine, a to-do or an Abo that does, not
 * before.
 */
@Composable
private fun AskOnceSomethingReminds(routines: Routines, todos: Todos, subscriptions: Subscriptions, onAsked: () -> Unit) {
    if (rememberUse(routines, todos, subscriptions)?.reminds == true) ReminderPermissions(onFinished = onAsked)
}

/**
 * The tabs ([current], [onSelect]) with the bar above them, each tab shown as [tabs] has it ([onTabsChange]); what is
 * tapped there opens over them ([open]). What is open in Sonstiges shows its name in the bar, with the arrow back to the
 * list, back within it as [TabViews.backInMore] has it. Heute shows [yesterday] instead, to catch up on, as [onYesterdayChange] has it,
 * and its blocks open as [folds] has it ([onFoldsChange]); "Starten" there starts a run ([startRun]), "Eintragen" opens a
 * routine's entry of Tracking ([track], #169), as does its big button ([trackEntry], #189), which once saved there says
 * so ([onErrandSaved]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopLevelScaffold(
    hub: Hub,
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    yesterday: Boolean,
    onYesterdayChange: (Boolean) -> Unit,
    folds: HeuteFolds,
    onFoldsChange: (HeuteFolds) -> Unit,
    tabs: TabViews,
    onTabsChange: (TabViews) -> Unit,
    open: (Destination) -> Unit,
    startRun: (occurrenceId: Long, routineId: Long) -> Unit,
    track: (occurrenceId: Long) -> Unit,
    trackEntry: (OpensTracking) -> Unit,
    onErrandSaved: () -> Unit,
) {
    // Only while Heute shows, for its list and its flame alike, so that both turn to the new day together; none until
    // all of it is there.
    val heuteDay = if (current == TopLevelDestination.Today) {
        rememberHeute(hub.heute, hub.settings.current?.streakRule ?: StreakRule.DEFAULT)
    } else {
        null
    }
    val openRoutine = { target: RoutineEditorTarget -> open(Destination.RoutineEditor(target)) }
    val openTodo = { target: TodoEditorTarget -> open(Destination.TodoEditor(target)) }
    val openWish = { target: WishEditorTarget -> open(Destination.WishEditor(target)) }
    val openNote = { target: NoteEditorTarget -> open(Destination.NoteEditor(target)) }
    // What is typed in Heute's line for thoughts (SPEC.md §16), kept as Heute changes from a day with nothing to one
    // with entries.
    val thought = rememberSaveable { mutableStateOf("") }
    Scaffold(
        topBar = {
            BoxWithConstraints {
                // The household book is reached from the notes (SPEC.md §1, §13): a button in the middle of the bar,
                // a quarter of the screen wide. The title ends as far left of it as the magnifier begins right of it.
                val ledgerButton = current == TopLevelDestination.Notes
                val buttonWidth = maxWidth / 4
                var magnifierLeft by remember { mutableStateOf<Float?>(null) }
                val titlePlace = if (ledgerButton) {
                    val (buttonLeft, buttonRight) = with(LocalDensity.current) { (maxWidth * 3 / 8).toPx() to (maxWidth * 5 / 8).toPx() }
                    val gap = magnifierLeft?.let { it - buttonRight } ?: with(LocalDensity.current) { TITLE_GAP.toPx() }
                    Modifier.endingAt(buttonLeft - gap, minStart = with(LocalDensity.current) { TITLE_MIN_START.toPx() })
                } else {
                    Modifier
                }
                val moreOpen = tabs.more.takeIf { current == TopLevelDestination.More }
                TopAppBar(
                    navigationIcon = {
                        if (moreOpen != null) {
                            IconButton(onClick = { onTabsChange(tabs.backInMore()) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                            }
                        }
                    },
                    title = {
                        Text(
                            stringResource(moreOpen?.label ?: current.label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = titlePlace.semantics { heading() },
                        )
                    },
                    actions = {
                        // The Doku's settings are in its own menu, there only while it is open (SPEC.md §14).
                        if (moreOpen == MoreEntry.Doku) {
                            DokuMenu(hub.doku, onOpen = { page -> onTabsChange(tabs.copy(doku = tabs.doku.open(page))) })
                        }
                        // Tracking's settings too, in its own menu, there only while it is open (SPEC.md §17).
                        if (moreOpen == MoreEntry.Tracking) {
                            TrackingMenu(hub.tracking, onOpen = { page -> onTabsChange(tabs.copy(tracking = tabs.tracking.open(page))) })
                        }
                        // Where the languages and teachers are managed (SPEC.md §15).
                        if (moreOpen == MoreEntry.Languages) {
                            LanguagesMenu(
                                hub.flashcards,
                                onManageLanguages = { open(Destination.LanguageList) },
                                onManageTeachers = { open(Destination.TeacherList) },
                            )
                        }
                        if (moreOpen == MoreEntry.Learning) {
                            de.emilyshub.ui.learning.LearningMenu(
                                learning = hub.learning,
                                onManageSubjects = { open(Destination.LearningSubjectList) },
                                onManageKeywords = { open(Destination.LearningKeywordList) },
                            )
                        }
                        // Mein Warum is looked at without buttons but the pen, which edits it (SPEC.md §18).
                        if (moreOpen == MoreEntry.Warum) {
                            val editing = tabs.warumEditing
                            IconButton(onClick = { onTabsChange(tabs.copy(warumEditing = !editing)) }) {
                                Icon(
                                    if (editing) Icons.Filled.Check else Icons.Filled.Edit,
                                    contentDescription = stringResource(if (editing) R.string.warum_edit_done else R.string.warum_edit),
                                )
                            }
                        }
                        // Its menu only as it is looked at, with Mein Plan, the slideshow and "Als Bild exportieren" (SPEC.md §18).
                        if (moreOpen == MoreEntry.Warum && !tabs.warumEditing) {
                            WarumMenu(
                                hub.reasons, hub.boardExport,
                                onPlan = { open(Destination.SafetyPlan) },
                                onSlideshow = { open(Destination.Slideshow) },
                            )
                        }
                        // On Heute, not yesterday: compact Lernen button left of Sprachen vocabulary button (#199, #158).
                        if (current == TopLevelDestination.Today && !yesterday) {
                            de.emilyshub.ui.today.PractiseLearningButton(
                                hub.learning,
                                hub.day,
                                onPractise = { open(Destination.LearningPractice(it)) },
                            )
                            PractiseCardsButton(hub.flashcards, hub.day, onPractise = { open(Destination.Practice(it)) })
                        }
                        // On Heute a small "€" for the household book, beside the flame (SPEC.md §1).
                        if (current == TopLevelDestination.Today) {
                            LedgerIconButton(onClick = { open(Destination.Ledger(hub.ledger.thisMonth())) })
                        }
                        // Only on Heute: the streak spurs on there, where the day's routines are ticked off (SPEC.md §1).
                        heuteDay?.flame?.let { StreakFlameButton(it, onOpenStatistics = { open(Destination.Statistics) }) }
                        IconButton(onClick = { open(Destination.Search()) }) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = stringResource(R.string.search),
                                // Where it is seen, not the room around it to tap.
                                modifier = Modifier.onGloballyPositioned { magnifierLeft = it.boundsInRoot().left },
                            )
                        }
                        IconButton(onClick = { open(Destination.Settings) }) {
                            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                        }
                    },
                )
                if (ledgerButton) {
                    // In the bar, below the status bar and the camera in it.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .height(TopAppBarDefaults.TopAppBarExpandedHeight),
                    ) {
                        LedgerButton(
                            onClick = { open(Destination.Ledger(hub.ledger.thisMonth())) },
                            modifier = Modifier.width(buttonWidth),
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = destination == current,
                        onClick = { onSelect(destination) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { TabLabel(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { contentPadding ->
        when (current) {
            TopLevelDestination.Today -> if (yesterday) {
                YesterdayScreen(
                    hub.heute, contentPadding, onToday = { onYesterdayChange(false) }, energyBudget = hub.settings.current?.energyBudget,
                )
            } else {
                TodayScreen(
                    day = heuteDay,
                    heute = hub.heute,
                    contentPadding = contentPadding,
                    folds = folds,
                    onFoldsChange = onFoldsChange,
                    warnings = {
                        SetupWarning(hub.routines, hub.todos, hub.subscriptions, onCheck = { open(Destination.Status) })
                        BackupWarningCard(hub.nightlyBackups, onOpen = { open(Destination.Backups) })
                    },
                    onOpenNote = { openNote(NoteEditorTarget.Edit(it)) },
                    onOpenYesterday = { onYesterdayChange(true) },
                    capture = {
                        CaptureField(hub.inbox, Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp), typed = thought)
                        InboxLine(hub.inbox, onOpen = { open(Destination.Inbox) })
                    },
                    onOpenSubscription = { open(Destination.SubscriptionEditor(SubscriptionEditorTarget.Edit(it))) },
                    onOpenTodo = { openTodo(TodoEditorTarget.Edit(it)) },
                    onOpenRoutine = { openRoutine(RoutineEditorTarget.Edit(it)) },
                    onStartRun = { startRun(it.occurrenceId, it.routineId) },
                    onTrack = { track(it.occurrenceId) },
                    onOpenWeekReview = { open(Destination.WeekReview(it)) },
                    onPractise = { open(Destination.Practice(it)) },
                    onPractiseLearning = { open(Destination.LearningPractice(it)) },
                    energyBudget = hub.settings.current?.energyBudget,
                    entryButton = rememberEntryButton(hub.day, hub.settings.current?.savedEntries ?: SavedEntries()),
                    onOpenEntry = trackEntry,
                )
            }
            TopLevelDestination.Routines -> RoutinesScreen(
                routines = hub.routines,
                tags = hub.tags,
                tagFilter = tabs.routineTagFilter,
                onTagFilterChange = { onTabsChange(tabs.copy(routineTagFilter = it)) },
                contentPadding = contentPadding,
                onOpen = { openRoutine(RoutineEditorTarget.Edit(it)) },
                onCreate = { openRoutine(RoutineEditorTarget.New) },
                onOpenArchive = { open(Destination.RoutineArchive) },
                onOpenStatistics = { open(Destination.Statistics) },
            )
            TopLevelDestination.Todos -> TodosScreen(
                todos = hub.todos,
                day = hub.day,
                tags = hub.tags,
                order = tabs.todoOrder,
                onOrderChange = { onTabsChange(tabs.copy(todoOrder = it)) },
                tagFilter = tabs.todoTagFilter,
                onTagFilterChange = { onTabsChange(tabs.copy(todoTagFilter = it)) },
                contentPadding = contentPadding,
                onOpen = { openTodo(TodoEditorTarget.Edit(it)) },
                onCreate = { openTodo(TodoEditorTarget.New) },
                onOpenArchive = { open(Destination.TodoArchive) },
            )
            TopLevelDestination.More -> when (tabs.more) {
                null -> MoreScreen(contentPadding, onOpen = { onTabsChange(tabs.copy(more = it, warumEditing = false)) })
                MoreEntry.Goals -> WishlistScreen(
                    wishes = hub.wishes,
                    todos = hub.todos,
                    tags = hub.tags,
                    tagFilter = tabs.wishTagFilter,
                    onTagFilterChange = { onTabsChange(tabs.copy(wishTagFilter = it)) },
                    contentPadding = contentPadding,
                    onOpen = { openWish(WishEditorTarget.Edit(it)) },
                    onOpenTodo = { openTodo(TodoEditorTarget.Edit(it)) },
                    onOpenRoutine = { openRoutine(RoutineEditorTarget.Edit(it)) },
                    onOpenExam = { exam -> open(Destination.LanguagePage(exam.languageId, exam.id)) },
                    onOpenCards = { languageId -> open(Destination.LanguagePage(languageId, cards = true)) },
                    onOpenLearningSubject = { subjectId -> open(Destination.LearningSubjectPage(subjectId)) },
                    onCreate = { openWish(WishEditorTarget.New()) },
                    onOpenReview = { open(Destination.WishReview) },
                )
                MoreEntry.Languages -> LanguagesHomeScreen(
                    languages = hub.languages,
                    flashcards = hub.flashcards,
                    day = hub.day,
                    contentPadding = contentPadding,
                    onOpenLanguage = { open(Destination.LanguagePage(it)) },
                    onPractice = { open(Destination.Practice(it)) },
                    onCreateLesson = { open(Destination.LessonEditor(LessonEditorTarget.New())) },
                    onPractiseMissed = { open(Destination.Practice(it, CardSelection.Missed)) },
                )
                MoreEntry.Learning -> de.emilyshub.ui.learning.LearningHomeScreen(
                    learning = hub.learning,
                    day = hub.day,
                    contentPadding = contentPadding,
                    onOpenSubject = { open(Destination.LearningSubjectPage(it)) },
                    onPractice = { id, opts -> open(Destination.LearningPractice(id, options = opts)) },
                    onPractiseMissed = { open(Destination.LearningPractice(it, selection = de.emilyshub.learning.LearningSelection.Missed)) },
                    onPractiseKeyword = { kwId ->
                        open(Destination.LearningPractice(subjectId = null, selection = de.emilyshub.learning.LearningSelection.Keyword(kwId)))
                    },
                )
                MoreEntry.Doku -> DokuArea(
                    hub = hub,
                    pages = tabs.doku,
                    onPagesChange = { onTabsChange(tabs.copy(doku = it)) },
                    contentPadding = contentPadding,
                )
                MoreEntry.Tracking -> TrackingArea(
                    hub = hub,
                    pages = tabs.tracking,
                    onPagesChange = { onTabsChange(tabs.copy(tracking = it)) },
                    contentPadding = contentPadding,
                    start = tabs.trackingStart,
                    errand = tabs.errand?.page,
                    onErrandSaved = onErrandSaved,
                    onErrandLeft = { onTabsChange(tabs.closeMore()) },
                )
                MoreEntry.Warum -> ReasonsBoard(
                    reasons = hub.reasons,
                    editing = tabs.warumEditing,
                    contentPadding = contentPadding,
                    onOpen = { open(Destination.ReasonViewer(it)) },
                    onEdit = { open(Destination.ReasonEditor(ReasonEditorTarget.Edit(it))) },
                    onAdd = { open(Destination.ReasonEditor(ReasonEditorTarget.New)) },
                )
            }
            TopLevelDestination.Notes -> NotesScreen(
                notes = hub.notes,
                view = tabs.notes,
                onViewChange = { onTabsChange(tabs.copy(notes = it)) },
                contentPadding = contentPadding,
                onOpenNote = { openNote(NoteEditorTarget.Edit(it)) },
                onCreateNote = { openNote(NoteEditorTarget.New(it)) },
                onManageTabs = { open(Destination.NoteTabs) },
                onOpenArchive = { open(Destination.NoteArchive) },
            )
        }
    }
}

/**
 * Forgets what a screen over the tabs kept once it is closed, gone from the [stack] (SPEC.md §1), so that opening it
 * again starts afresh; one covered by another keeps it.
 */
@Composable
private fun ForgetClosedScreens(screens: SaveableStateHolder, stack: BackStack) {
    var kept by remember { mutableStateOf(emptySet<String>()) }
    val open = stack.stateKeys.toSet()
    LaunchedEffect(open) {
        (kept - open).forEach(screens::removeState)
        kept = open
    }
}

/**
 * Places the title so that it ends at [end], in the root's pixels, as far right in its slot or as far left of it as that
 * takes, but never starting left of [minStart]: shortened with "…" if it does not fit.
 */
private fun Modifier.endingAt(end: Float, minStart: Float): Modifier = composed {
    var slotLeft by remember { mutableFloatStateOf(0f) }
    onGloballyPositioned { slotLeft = it.positionInRoot().x }
        .layout { measurable, constraints ->
            val room = (end - minStart).roundToInt().coerceIn(0, constraints.maxWidth)
            val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = room))
            layout(placeable.width, placeable.height) {
                placeable.place((end - slotLeft - placeable.width).roundToInt(), 0)
            }
        }
}

/** How far the title keeps from the household book's button until the magnifier is placed, and from the screen's edge. */
private val TITLE_GAP = 8.dp
private val TITLE_MIN_START = 4.dp
