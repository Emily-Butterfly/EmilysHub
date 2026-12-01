package de.emilyshub.ui.settings

import android.Manifest
import android.media.RingtoneManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.emilyshub.BuildConfig
import de.emilyshub.R
import de.emilyshub.data.AppSettings
import de.emilyshub.data.Design
import de.emilyshub.reminders.Tone
import de.emilyshub.reminders.ToneCollection
import de.emilyshub.reminders.notificationsAllowed
import de.emilyshub.security.AppLock
import de.emilyshub.stats.StreakRule
import de.emilyshub.ui.SystemSettings
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.openSettings
import de.emilyshub.ui.reminders.DefaultToneSetting

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    appSettings: AppSettings,
    appLock: AppLock,
    canAuthenticate: () -> Boolean,
    tones: ToneCollection,
    onOpenStatus: () -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenBackups: () -> Unit,
    onBack: () -> Unit,
) {
    val settings = appSettings.current ?: return
    // Each saves to its end by itself, though the screen is gone meanwhile (AppSettings).
    val scope = rememberCoroutineScope()
    val onDesignChange = { design: Design -> scope.launchNow { appSettings.setDesign(design) }; Unit }
    val onAppLockChange = { enabled: Boolean ->
        scope.launchNow {
            appSettings.setAppLockEnabled(enabled)
            appLock.setEnabled(enabled)
        }
        Unit
    }
    val onLookAroundChange = { enabled: Boolean -> scope.launchNow { appSettings.setLookAroundEnabled(enabled) }; Unit }
    val onAlarmToneChange = { tone: Tone -> scope.launchNow { appSettings.setAlarmTone(tone) }; Unit }
    val onNotificationToneChange = { tone: Tone -> scope.launchNow { appSettings.setNotificationTone(tone) }; Unit }
    val onCaptureChange = { enabled: Boolean -> scope.launchNow { appSettings.setCaptureInNotifications(enabled) }; Unit }
    val onStreakRuleChange = { rule: StreakRule -> scope.launchNow { appSettings.setStreakRule(rule) }; Unit }
    val onEnergyBudgetChange = { budget: Int? -> scope.launchNow { appSettings.setEnergyBudget(budget) }; Unit }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.settings), modifier = Modifier.semantics { heading() })
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(R.string.settings_design)
            DesignChoice(selected = settings.design, onSelect = onDesignChange)

            SectionHeader(R.string.settings_security)
            AppLockSwitch(on = settings.appLockEnabled, canAuthenticate = canAuthenticate, onChange = onAppLockChange)

            SectionHeader(R.string.settings_places)
            ListItem(
                headlineContent = { Text(stringResource(R.string.places_manage)) },
                supportingContent = { Text(stringResource(R.string.places_manage_summary)) },
                modifier = Modifier.clickable(onClick = onOpenPlaces),
            )
            SettingSwitch(
                title = stringResource(R.string.settings_look_around),
                summary = stringResource(R.string.settings_look_around_summary),
                checked = settings.lookAroundEnabled,
                onChange = onLookAroundChange,
            )

            SectionHeader(R.string.settings_tags)
            ListItem(
                headlineContent = { Text(stringResource(R.string.tags_manage)) },
                supportingContent = { Text(stringResource(R.string.tags_manage_summary)) },
                modifier = Modifier.clickable(onClick = onOpenTags),
            )

            SectionHeader(R.string.settings_reminders)
            ListItem(
                headlineContent = { Text(stringResource(R.string.checkup_title)) },
                supportingContent = { Text(stringResource(R.string.checkup_summary)) },
                modifier = Modifier.clickable(onClick = onOpenStatus),
            )
            DefaultToneSetting(
                title = stringResource(R.string.settings_alarm_tone),
                kind = RingtoneManager.TYPE_ALARM,
                tone = settings.tones.alarm,
                tones = tones,
                onChange = onAlarmToneChange,
            )
            DefaultToneSetting(
                title = stringResource(R.string.settings_notification_tone),
                kind = RingtoneManager.TYPE_NOTIFICATION,
                tone = settings.tones.notification,
                tones = tones,
                onChange = onNotificationToneChange,
            )

            SectionHeader(R.string.settings_inbox)
            CaptureSwitch(on = settings.captureInNotifications, onChange = onCaptureChange)

            SectionHeader(R.string.settings_today)
            EnergyBudgetSetting(settings.energyBudget, onChange = onEnergyBudgetChange)

            SectionHeader(R.string.settings_statistics)
            StreakRuleSetting(settings.streakRule, onChange = onStreakRuleChange)

            SectionHeader(R.string.settings_backups)
            ListItem(
                headlineContent = { Text(stringResource(R.string.backups_manage)) },
                supportingContent = { Text(stringResource(R.string.backups_manage_summary)) },
                modifier = Modifier.clickable(onClick = onOpenBackups),
            )

            // Which build is installed (SPEC.md §12), only to read.
            Text(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME, BuildConfig.COMMIT),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun DesignChoice(selected: Design, onSelect: (Design) -> Unit) {
    Column(Modifier.selectableGroup()) {
        Design.entries.forEach { design ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = design == selected, role = Role.RadioButton, onClick = { onSelect(design) })
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = design == selected, onClick = null)
                Text(
                    text = stringResource(design.label),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
    }
}

/** Without a fingerprint or screen lock there is nothing to unlock with, so the switch gives way to a hint. */
@Composable
private fun AppLockSwitch(on: Boolean, canAuthenticate: () -> Boolean, onChange: (Boolean) -> Unit) {
    // Checked again on every return, e.g. after setting up a screen lock in Android's settings.
    var deviceSecure by remember { mutableStateOf(canAuthenticate()) }
    LifecycleResumeEffect(canAuthenticate) {
        deviceSecure = canAuthenticate()
        onPauseOrDispose {}
    }
    SettingSwitch(
        title = stringResource(R.string.settings_app_lock),
        summary = stringResource(
            if (deviceSecure) R.string.settings_app_lock_summary else R.string.settings_app_lock_needs_screen_lock,
        ),
        checked = on && deviceSecure,
        enabled = deviceSecure,
        onChange = onChange,
    )
}

/**
 * "Gedanke festhalten in den Benachrichtigungen" (SPEC.md §16): on only while notifications are allowed too, checked
 * again on every return. Turned on without them, it asks for them first and stays off without; once they were turned
 * down, or before Android 13, where there is nothing to ask, it opens Android's settings of the app's notifications.
 */
@Composable
private fun CaptureSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.notificationsAllowed()) }
    var declined by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        allowed = context.notificationsAllowed()
        onPauseOrDispose {}
    }
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        if (granted) onChange(true) else declined = true
    }
    SettingSwitch(
        title = stringResource(R.string.settings_capture),
        summary = stringResource(
            if (allowed || !(on || declined)) R.string.settings_capture_summary else R.string.settings_capture_needs_notifications,
        ),
        checked = on && allowed,
        onChange = { enabled ->
            when {
                !enabled || allowed -> onChange(enabled)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !declined ->
                    requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> context.openSettings(SystemSettings.notifications(context))
            }
        },
    )
}

/** A setting turned on or off, with what it does under its [title]; the whole row is the switch. */
@Composable
private fun SettingSwitch(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

private val Design.label: Int
    @StringRes get() = when (this) {
        Design.System -> R.string.design_system
        Design.Light -> R.string.design_light
        Design.Dark -> R.string.design_dark
    }
