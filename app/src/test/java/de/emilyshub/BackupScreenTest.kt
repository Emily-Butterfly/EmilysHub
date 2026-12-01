package de.emilyshub

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.doku.DokuDatabase
import de.emilyshub.doku.PatientDraft
import de.emilyshub.doku.PatientOrder
import de.emilyshub.tracking.TrackingDatabase
import de.emilyshub.tracking.TrackingSetting
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/**
 * The backups in the settings (SPEC.md §10): the backup password set once, a backup saved to a file chosen in Android's
 * dialog, and one loaded from there with its password, replacing all data only once confirmed; and the folder for the
 * nightly backups.
 */
@RunWith(AndroidJUnit4::class)
class BackupScreenTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()

    @Test
    fun `the backup password is set once, with at least 10 characters, typed the same twice`() {
        launchApp().use {
            openBackups()
            compose.onNodeWithText("Backup speichern").performScrollTo().assertIsNotEnabled()

            setPassword("Flieder", "Flieder")
            compose.onNodeWithText("Mindestens 10 Zeichen").assertIsDisplayed()
            setPassword(PASSWORD, "Flieder und lila")
            compose.onNodeWithText("Die beiden Passwörter sind nicht gleich").assertIsDisplayed()
            setPassword(PASSWORD, PASSWORD)

            compose.onNodeWithText("Das Backup-Passwort ist festgelegt.", substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Passwort festlegen").assertDoesNotExist()
            assertTrue(runBlocking { app.backups.hasPassword() })
        }
    }

    @Test
    fun `the backup password is changed with the old one, and a wrong old one is told`() {
        runBlocking { app.backups.setPassword(PASSWORD) }
        launchApp().use {
            openBackups()
            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()
            compose.onNodeWithText("Backups, die schon gespeichert sind, öffnen weiter nur mit dem alten.", substring = true)
                .assertIsDisplayed()

            changePassword(old = "Lila und Flieder", new = NEW_PASSWORD)
            compose.onNodeWithText("Das alte Passwort stimmt nicht").assertIsDisplayed()
            changePassword(old = PASSWORD, new = NEW_PASSWORD)

            compose.onNode(isDialog()).assertDoesNotExist()
            compose.onNodeWithText("Das Backup-Passwort ist geändert.").performScrollTo().assertIsDisplayed()
        }
        assertFalse(runBlocking { app.backups.changePassword(PASSWORD, PASSWORD) })
        assertTrue(runBlocking { app.backups.changePassword(NEW_PASSWORD, NEW_PASSWORD) })
    }

    @Test
    fun `a forgotten backup password is set anew past the app lock, and leaving off changes nothing`() {
        app.authenticator.deviceSecure = true
        runBlocking { app.backups.setPassword(PASSWORD) }
        launchApp().use {
            compose.unlockWithFingerprint(app.authenticator)
            openBackups()
            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()
            compose.onNodeWithText("Passwort vergessen?").performScrollTo().performClick()
            compose.onNodeWithText("lassen sich dann nicht mehr öffnen", substring = true).assertIsDisplayed()
            val prompts = app.authenticator.prompts
            compose.onNodeWithText("Weiter").performClick()
            // The app lock, though the app is open.
            assertEquals(prompts + 1, app.authenticator.prompts)
            compose.onNodeWithText("Neues Backup-Passwort").assertDoesNotExist()
            app.authenticator.succeed()
            compose.waitForIdle()

            compose.onNodeWithText("Neues Backup-Passwort").assertIsDisplayed()
            compose.onNodeWithText("Abbrechen").performClick()
            assertTrue(runBlocking { app.backups.changePassword(PASSWORD, PASSWORD) })

            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()
            compose.onNodeWithText("Passwort vergessen?").performScrollTo().performClick()
            compose.onNodeWithText("Weiter").performClick()
            app.authenticator.succeed()
            compose.waitForIdle()
            newPassword(NEW_PASSWORD, NEW_PASSWORD)
            compose.onNodeWithText("Passwort festlegen").performClick()
            compose.onNodeWithText("Das Backup-Passwort ist geändert.").performScrollTo().assertIsDisplayed()
        }
        assertTrue(runBlocking { app.backups.changePassword(NEW_PASSWORD, NEW_PASSWORD) })
    }

    @Test
    fun `leaving off at the change, at the warning or at the app lock keeps the old password`() {
        app.authenticator.deviceSecure = true
        runBlocking { app.backups.setPassword(PASSWORD) }
        launchApp().use {
            compose.unlockWithFingerprint(app.authenticator)
            openBackups()
            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()
            compose.onNode(hasSetTextAction() and hasText("Altes Passwort")).performTextReplacement(PASSWORD)
            newPassword(NEW_PASSWORD, NEW_PASSWORD)
            compose.onNodeWithText("Abbrechen").performClick()

            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()
            compose.onNodeWithText("Passwort vergessen?").performScrollTo().performClick()
            compose.onNodeWithText("Abbrechen").performClick()
            compose.onNode(isDialog()).assertDoesNotExist()

            // The prompt dismissed, nothing follows.
            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()
            compose.onNodeWithText("Passwort vergessen?").performScrollTo().performClick()
            compose.onNodeWithText("Weiter").performClick()
            compose.onNodeWithText("Neues Backup-Passwort").assertDoesNotExist()
        }
        assertTrue(runBlocking { app.backups.changePassword(PASSWORD, PASSWORD) })
    }

    @Test
    fun `past the app lock a new password is asked anew once the screen comes back`() {
        app.authenticator.deviceSecure = true
        runBlocking { app.backups.setPassword(PASSWORD) }
        launchApp().use { scenario ->
            compose.unlockWithFingerprint(app.authenticator)
            openBackups()
            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()
            compose.onNodeWithText("Passwort vergessen?").performScrollTo().performClick()
            compose.onNodeWithText("Weiter").performClick()
            app.authenticator.succeed()
            compose.waitForIdle()
            compose.onNodeWithText("Neues Backup-Passwort").assertIsDisplayed()

            scenario.recreate()

            compose.onNodeWithText("Neues Backup-Passwort").assertDoesNotExist()
            compose.onNodeWithText("lassen sich dann nicht mehr öffnen", substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun `without a screen lock a forgotten password cannot be set anew, and the screen says what it takes`() {
        runBlocking { app.backups.setPassword(PASSWORD) }
        launchApp().use {
            openBackups()
            compose.onNodeWithText("Passwort ändern").performScrollTo().performClick()

            compose.onNode(hasText("Passwort vergessen?") and hasClickAction()).assertDoesNotExist()
            compose.onNodeWithText("Richte in den Android-Einstellungen eine Displaysperre ein", substring = true)
                .performScrollTo().assertIsDisplayed()
            assertEquals(0, app.authenticator.prompts)
        }
        assertTrue(runBlocking { app.backups.changePassword(PASSWORD, PASSWORD) })
    }

    @Test
    fun `a backup is saved to the file chosen in Android's dialog, offered a name with the date`() {
        app.routine("Vitamine", "07:30")
        val saved = ByteArrayOutputStream()
        shadowOf(app.contentResolver).registerOutputStream(FILE, saved)

        launchApp().use { scenario ->
            openBackups()
            setPassword(PASSWORD, PASSWORD)
            compose.onNodeWithText("Backup speichern").performScrollTo().performClick()

            val request = scenario.documentRequest()
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, request.action)
            assertEquals("EmilysHub-Backup-2026-10-23.emhb", request.getStringExtra(Intent.EXTRA_TITLE))
            scenario.answer(request, FILE)

            compose.onNodeWithText("Backup gespeichert.").performScrollTo().assertIsDisplayed()
        }
        val backup = runBlocking { app.backups.open({ ByteArrayInputStream(saved.toByteArray()) }, PASSWORD) }
        assertEquals(1, backup.summary.routines)
    }

    @Test
    fun `a backup is loaded with its password, and replaces all data once that is confirmed`() {
        aBackupOfVitaminsThenYoga()
        // As on a new device, where no backup password is set yet.
        app.settingsDao.values.clear()

        launchApp().use { scenario ->
            openBackups()
            compose.onNodeWithText("Backup laden").performScrollTo().performClick()
            val request = scenario.documentRequest()
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, request.action)
            scenario.answer(request, FILE)

            enterBackupPassword("Lila und Flieder")
            compose.onNodeWithText("Das Passwort passt nicht zu diesem Backup.").assertIsDisplayed()
            enterBackupPassword(PASSWORD)

            compose.onNodeWithText("Backup laden?").assertIsDisplayed()
            compose.onNodeWithText("Das Backup vom 23.10.2026, 07:00 ersetzt alle Daten", substring = true).assertIsDisplayed()
            compose.onNodeWithText("Im Backup: 1 Routine, 0 To-dos, 0 Ziele, 0 Notizen, 0 Orte und 1 Tag.").assertIsDisplayed()
            compose.onNodeWithText("Sein Passwort wird dann auch dein Backup-Passwort auf diesem Gerät.").assertIsDisplayed()
            assertEquals(listOf("Yoga"), routineNames())
            compose.onNodeWithText("Ersetzen").performClick()

            compose.onNodeWithText("Backup geladen.").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Das Backup-Passwort ist festgelegt.", substring = true).performScrollTo().assertIsDisplayed()
            assertEquals(listOf("Vitamine"), routineNames())
        }
    }

    @Test
    fun `a backup not confirmed changes nothing`() {
        aBackupOfVitaminsThenYoga()

        launchApp().use { scenario ->
            openBackups()
            compose.onNodeWithText("Backup laden").performScrollTo().performClick()
            scenario.answer(scenario.documentRequest(), FILE)
            enterBackupPassword(PASSWORD)
            compose.onNodeWithText("Sein Passwort wird", substring = true).assertDoesNotExist()

            compose.onNodeWithText("Abbrechen").performClick()

            compose.onNodeWithText("Backup laden?").assertDoesNotExist()
            assertEquals(listOf("Yoga"), routineNames())
        }
    }

    @Test
    fun `a file that is no backup is named as such`() {
        shadowOf(app.contentResolver).registerInputStreamSupplier(FILE) { ByteArrayInputStream("Einkaufsliste".toByteArray()) }

        launchApp().use { scenario ->
            openBackups()
            compose.onNodeWithText("Backup laden").performScrollTo().performClick()
            scenario.answer(scenario.documentRequest(), FILE)
            enterBackupPassword(PASSWORD)

            compose.onNodeWithText("Diese Datei ist kein Backup von EmilysHub.").assertIsDisplayed()
        }
    }

    @Test
    fun `the nightly backups go to a folder chosen once, and the first is made there right away`() {
        launchApp().use { scenario ->
            openBackups()
            compose.onNodeWithText("Ordner wählen").performScrollTo().assertIsNotEnabled()
            setPassword(PASSWORD, PASSWORD)
            compose.onNodeWithText("Noch kein Ordner gewählt.").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Ordner wählen").performScrollTo().performClick()
            val request = scenario.documentRequest()
            assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, request.action)
            scenario.answer(request, FOLDER)

            compose.onNodeWithText("Ordner: Backups").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Letztes Backup: 23.10.2026, 07:00").performScrollTo().assertIsDisplayed()
            assertEquals(listOf("EmilysHub-Backup-2026-10-23-070000.emhb"), app.backupFolder.fileNames())
            assertTrue(app.backupFolder.kept)

            compose.onNodeWithText("Ausschalten").performScrollTo().performClick()
            compose.onNodeWithText("Noch kein Ordner gewählt.").performScrollTo().assertIsDisplayed()
            assertFalse(app.backupFolder.kept)
        }
    }

    @Test
    fun `a nightly backup that failed is told`() {
        runBlocking {
            app.backups.setPassword(PASSWORD)
            app.nightlyBackups.choose(FOLDER.toString())
        }
        app.backupFolder.failing = true
        runBlocking { app.nightlyBackups.backUp() }

        launchApp().use {
            openBackups()

            compose.onNodeWithText("Das letzte Backup in der Nacht ist fehlgeschlagen.", substring = true)
                .performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `a backup with a Doku asks for the Doku password it was made with, and brings the Doku back`() {
        aBackupWithFrauMThenHerrK()

        launchApp().use { scenario ->
            loadBackup(scenario)

            compose.onNodeWithText("Auch die Dokumentation wird durch die aus dem Backup ersetzt.").assertIsDisplayed()
            compose.onNodeWithText("Ersetzen").assertIsNotEnabled()
            enterDokuPassword("Falsch und falsch")
            compose.onNodeWithText("Ersetzen").performClick()
            compose.onNodeWithText("Falsches Doku-Passwort").assertIsDisplayed()
            assertEquals(listOf("Yoga"), routineNames())

            enterDokuPassword(DOKU_PASSWORD)
            compose.onNodeWithText("Ersetzen").performClick()

            compose.onNodeWithText("Backup geladen.").performScrollTo().assertIsDisplayed()
            assertEquals(listOf("Vitamine"), routineNames())
        }
        assertEquals(listOf("Frau M."), patientNames())
    }

    @Test
    fun `a backup loaded without the Doku leaves the Doku as it is`() {
        aBackupWithFrauMThenHerrK()

        launchApp().use { scenario ->
            loadBackup(scenario)
            compose.onNodeWithText("Ohne Dokumentation einspielen").performClick()

            compose.onNodeWithText("Backup geladen.").performScrollTo().assertIsDisplayed()
            assertEquals(listOf("Vitamine"), routineNames())
        }
        assertEquals(listOf("Frau M.", "Herr K."), patientNames())
    }

    @Test
    fun `a backup without a Doku does not ask for one`() {
        aBackupOfVitaminsThenYoga()

        launchApp().use { scenario ->
            loadBackup(scenario)

            compose.onNodeWithText("Auch die Dokumentation", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Ohne Dokumentation einspielen").assertDoesNotExist()
        }
    }

    @Test
    fun `a backup with Tracking asks for the Tracking password it was made with, and brings Tracking back`() {
        aBackupWithTrackingThenChanged()

        launchApp().use { scenario ->
            loadBackup(scenario)

            compose.onNodeWithText("Auch Tracking wird durch das aus dem Backup ersetzt.").assertIsDisplayed()
            compose.onNodeWithText("Ersetzen").assertIsNotEnabled()
            enterTrackingPassword("Falsch und falsch")
            compose.onNodeWithText("Ersetzen").performClick()
            compose.onNodeWithText("Falsches Tracking-Passwort").assertIsDisplayed()
            assertEquals(listOf("Yoga"), routineNames())

            enterTrackingPassword(TRACKING_PASSWORD)
            compose.onNodeWithText("Ersetzen").performClick()

            compose.onNodeWithText("Backup geladen.").performScrollTo().assertIsDisplayed()
            assertEquals(listOf("Vitamine"), routineNames())
        }
        assertEquals("Wert A", trackingProbe())
    }

    @Test
    fun `a backup with the Doku and Tracking asks for both passwords, or loads without both`() {
        runBlocking {
            app.tracking.load()
            app.tracking.setUp(TRACKING_PASSWORD)
        }
        aBackupWithFrauMThenHerrK()
        app.tracking.lock()

        launchApp().use { scenario ->
            loadBackup(scenario)
            enterDokuPassword(DOKU_PASSWORD)
            compose.onNodeWithText("Ersetzen").assertIsNotEnabled()
            enterTrackingPassword(TRACKING_PASSWORD)
            compose.onNodeWithText("Ersetzen").assertIsEnabled()

            compose.onNodeWithText("Ohne Dokumentation und Tracking einspielen").performClick()

            compose.onNodeWithText("Backup geladen.").performScrollTo().assertIsDisplayed()
        }
        assertEquals(listOf("Frau M.", "Herr K."), patientNames())
    }

    @Test
    fun `a backup with the Doku and Tracking brings back Tracking alone, with only its password`() {
        runBlocking {
            app.tracking.load()
            app.tracking.setUp(TRACKING_PASSWORD)
            app.tracking.withDatabase { it.settings().put(TrackingSetting("probe", "Wert A")) }
        }
        aBackupWithFrauMThenHerrK()
        runBlocking { app.tracking.withDatabase { it.settings().put(TrackingSetting("probe", "Wert B")) } }
        app.tracking.lock()

        launchApp().use { scenario ->
            loadBackup(scenario)
            compose.onNodeWithText("Ohne Dokumentation einspielen").assertIsNotEnabled()
            enterTrackingPassword(TRACKING_PASSWORD)
            compose.onNodeWithText("Ohne Dokumentation einspielen").performClick()

            compose.onNodeWithText("Backup geladen.").performScrollTo().assertIsDisplayed()
        }
        assertEquals("Wert A", trackingProbe())
        assertEquals(listOf("Frau M.", "Herr K."), patientNames())
    }

    @Test
    fun `the backups are to be copied off the phone`() {
        launchApp().use {
            openBackups()

            compose.onNodeWithText("Kopiere deine Backups regelmäßig vom Handy weg", substring = true)
                .performScrollTo().assertIsDisplayed()
        }
    }

    /** A backup with the routine Vitamine and a tag, in [FILE]; since then, Vitamine is gone and Yoga there. */
    private fun aBackupOfVitaminsThenYoga() {
        val vitamins = app.routine("Vitamine", "07:30")
        app.tag("Gesundheit")
        val file = ByteArrayOutputStream()
        runBlocking {
            app.backups.setPassword(PASSWORD)
            app.backups.export { file }
            app.routines.delete(vitamins)
        }
        app.routine("Yoga", "18:00")
        shadowOf(app.contentResolver).registerInputStreamSupplier(FILE) { ByteArrayInputStream(file.toByteArray()) }
    }

    /** [aBackupOfVitaminsThenYoga], with a Doku of Frau M. in it; since then, Herr K. has come, and the Doku is locked. */
    private fun aBackupWithFrauMThenHerrK() {
        runBlocking {
            app.doku.load()
            app.doku.setUp(DOKU_PASSWORD)
            app.patients.create(PatientDraft("Frau M."))
        }
        aBackupOfVitaminsThenYoga()
        runBlocking { app.patients.create(PatientDraft("Herr K.")) }
        app.doku.lock()
    }

    private fun loadBackup(scenario: ActivityScenario<MainActivity>) {
        openBackups()
        compose.onNodeWithText("Backup laden").performScrollTo().performClick()
        scenario.answer(scenario.documentRequest(), FILE)
        enterBackupPassword(PASSWORD)
    }

    /** [aBackupOfVitaminsThenYoga], with Tracking holding "Wert A" in it; since then, it holds "Wert B" and is locked. */
    private fun aBackupWithTrackingThenChanged() {
        runBlocking {
            app.tracking.load()
            app.tracking.setUp(TRACKING_PASSWORD)
            app.tracking.withDatabase { it.settings().put(TrackingSetting("probe", "Wert A")) }
        }
        aBackupOfVitaminsThenYoga()
        runBlocking { app.tracking.withDatabase { it.settings().put(TrackingSetting("probe", "Wert B")) } }
        app.tracking.lock()
    }

    private fun trackingProbe(): String? = runBlocking {
        assertTrue(app.tracking.unlockWithPassword(TRACKING_PASSWORD))
        app.tracking.withDatabase { it.settings().get("probe") }
    }

    private fun enterTrackingPassword(password: String) {
        compose.onNode(hasSetTextAction() and hasText("Tracking-Passwort") and hasAnyAncestor(isDialog())).performTextReplacement(password)
    }

    private fun enterDokuPassword(password: String) {
        compose.onNode(hasSetTextAction() and hasText("Doku-Passwort") and hasAnyAncestor(isDialog())).performTextReplacement(password)
    }

    private fun patientNames(): List<String> = runBlocking {
        assertTrue(app.doku.unlockWithPassword(DOKU_PASSWORD))
        checkNotNull(app.patients.active(PatientOrder.Name)).map { it.name }.sorted()
    }

    @After
    fun closeDoku() {
        app.doku.lock()
        app.deleteDatabase(DokuDatabase.NAME)
        app.tracking.lock()
        app.deleteDatabase(TrackingDatabase.NAME)
    }

    @Test
    fun `without a backup there is nothing to confirm as copied away`() {
        launchApp().use {
            openBackups()

            compose.onNodeWithText("Heute weggekopiert").performScrollTo().assertIsNotEnabled()
        }
    }

    @Test
    fun `copying away is confirmed for today, which can be taken back right away`() {
        runBlocking {
            app.backups.setPassword("Flieder und Lila")
            app.backups.export { ByteArrayOutputStream() }
        }
        launchApp().use {
            openBackups()
            compose.onNodeWithText("Noch nie ausgelagert.").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Heute weggekopiert").performScrollTo().performClick()

            compose.onNodeWithText("Zuletzt ausgelagert am 23.10.2026.").performScrollTo().assertIsDisplayed()
            // Only one bar to take back at a time.
            compose.onNodeWithText("Heute weggekopiert").assertIsNotEnabled()
            assertEquals(LocalDate.parse("2026-10-23"), runBlocking { app.nightlyBackups.state() }.copiedAway)

            compose.onNodeWithText("Rückgängig").performClick()

            compose.onNodeWithText("Noch nie ausgelagert.").performScrollTo().assertIsDisplayed()
            assertEquals(null, runBlocking { app.nightlyBackups.state() }.copiedAway)
        }
    }

    private fun openBackups() {
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        compose.onNodeWithText("Backups verwalten").performScrollTo().performClick()
    }

    private fun setPassword(password: String, repeated: String) {
        compose.onNode(hasSetTextAction() and hasText("Passwort")).performTextReplacement(password)
        compose.onNode(hasSetTextAction() and hasText("Passwort wiederholen")).performTextReplacement(repeated)
        compose.onNodeWithText("Passwort festlegen").performScrollTo().performClick()
    }

    private fun changePassword(old: String, new: String) {
        compose.onNode(hasSetTextAction() and hasText("Altes Passwort")).performTextReplacement(old)
        newPassword(new, new)
        compose.onNodeWithText("Ändern").performClick()
    }

    private fun newPassword(password: String, repeated: String) {
        compose.onNode(hasSetTextAction() and hasText("Neues Passwort")).performTextReplacement(password)
        compose.onNode(hasSetTextAction() and hasText("Neues Passwort wiederholen")).performTextReplacement(repeated)
    }

    private fun enterBackupPassword(password: String) {
        compose.onNode(hasSetTextAction() and hasText("Passwort") and hasAnyAncestor(isDialog())).performTextReplacement(password)
        compose.onNodeWithText("Öffnen").performClick()
    }

    private fun routineNames() = runBlocking { app.routines.inUse().first() }.map { it.name }

    /** What the app asked Android's file dialog for. */
    private fun ActivityScenario<MainActivity>.documentRequest(): Intent {
        var request: Intent? = null
        onActivity { request = shadowOf(it).nextStartedActivityForResult.intent }
        return checkNotNull(request)
    }

    /** The user picks [file] in Android's file dialog. */
    private fun ActivityScenario<MainActivity>.answer(request: Intent, file: Uri) {
        onActivity { shadowOf(it).receiveResult(request, Activity.RESULT_OK, Intent().setData(file)) }
        compose.waitForIdle()
    }

    private companion object {
        const val PASSWORD = "Flieder und Lila"
        const val NEW_PASSWORD = "Lavendel im Juni"
        const val DOKU_PASSWORD = "Doku-Geheimnis"
        const val TRACKING_PASSWORD = "Tracking-Geheimnis"
        val FILE: Uri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3ABackup.emhb")
        val FOLDER: Uri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ABackups")
    }
}
