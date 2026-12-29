package uz.qadam.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import uz.qadam.app.account.People
import uz.qadam.app.data.PersonRow
import uz.qadam.app.data.Prefs
import uz.qadam.app.data.Theme
import uz.qadam.app.data.Units
import uz.qadam.app.lang.Lang
import uz.qadam.app.res.LocalTexts
import uz.qadam.app.res.Res
import uz.qadam.app.res.painterResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LightPage
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.parts.ChoiceSheet
import uz.qadam.app.ui.parts.Confirm
import uz.qadam.app.ui.parts.Field
import uz.qadam.app.ui.parts.Gap
import uz.qadam.app.ui.parts.Input
import uz.qadam.app.ui.parts.Link
import uz.qadam.app.ui.parts.Page
import uz.qadam.app.ui.parts.PageTitle
import uz.qadam.app.ui.parts.Pill
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.RoundIcon
import uz.qadam.app.ui.parts.SectionTitle
import uz.qadam.app.ui.parts.SettingRow
import uz.qadam.app.ui.parts.Sheet
import uz.qadam.app.ui.parts.SwitchRow
import uz.qadam.app.ui.start.HeightRuler
import uz.qadam.app.ui.start.WeightRuler
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type
import uz.qadam.app.ui.today.GoalSheet
import uz.qadam.core.time.now
import uz.qadam.core.time.of
import uz.qadam.core.time.wallClock

private enum class Open { NAME, HEIGHT, WEIGHT, GOAL, LANGUAGE, THEME, UNITS, TIME, SIGN_OUT, DELETE }

@Composable
fun ProfileScreen(model: AppModel, onPage: (Page) -> Unit, onJoin: () -> Unit, leaving: ProfileModel = viewModel { ProfileModel(model.graph) }) {
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val row by model.person.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val person = row ?: return
    val guest = prefs.owner == Prefs.GUEST
    var open by rememberSaveable { mutableStateOf<Open?>(null) }

    LightPage {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().verticalScroll(rememberScrollState())) {
            Head(model, person, prefs, guest, onJoin) { open = Open.NAME }
            Group(stringResource(Res.string.about_you)) {
                SettingRow(Res.drawable.ic_flag, stringResource(Res.string.daily_goal), { open = Open.GOAL }, value = Look.words.count(person.goal))
                SettingRow(Res.drawable.ic_height, stringResource(Res.string.height), { open = Open.HEIGHT }, value = "${person.heightCm} ${stringResource(Res.string.unit_cm)}")
                SettingRow(Res.drawable.ic_weight, stringResource(Res.string.weight), { open = Open.WEIGHT }, value = "${person.weightKg} ${stringResource(Res.string.unit_kg)}")
            }
            Counting(model, prefs)
            Reminding(model, prefs) { open = Open.TIME }
            Group(stringResource(Res.string.appearance)) {
                SettingRow(Res.drawable.ic_translate, stringResource(Res.string.language), { open = Open.LANGUAGE }, value = LocalTexts.current.lang.label)
                SettingRow(Res.drawable.ic_contrast, stringResource(Res.string.theme), { open = Open.THEME }, value = stringResource(prefs.theme.title))
                SettingRow(Res.drawable.ic_ruler, stringResource(Res.string.units), { open = Open.UNITS }, value = stringResource(prefs.units.title))
            }
            Data(model, onPage)
            Group(null) {
                if (!guest) SettingRow(Res.drawable.ic_logout, stringResource(Res.string.sign_out), { open = Open.SIGN_OUT })
                SettingRow(
                    Res.drawable.ic_delete, stringResource(if (guest) Res.string.delete_everything else Res.string.delete_account),
                    { leaving.problem = null; open = Open.DELETE }, danger = true,
                )
            }
            Text(
                stringResource(Res.string.version, model.graph.setup.version), Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                style = Type.label, color = Look.shades.ink2,
            )
        }
    }

    val close = { open = null }
    when (open) {
        Open.NAME -> NameSheet(person.name, model::rename, close)
        Open.GOAL -> GoalSheet(person.goal, today?.suggestion, { goal -> model.changePerson { copy(goal = goal) } }, close)
        Open.HEIGHT -> NumberSheet(person.heightCm, { model.changePerson { copy(heightCm = it) } }, close) { value, set -> HeightRuler(value, set) }
        Open.WEIGHT -> NumberSheet(person.weightKg, { model.changePerson { copy(weightKg = it) } }, close) { value, set -> WeightRuler(value, set) }
        Open.LANGUAGE -> LanguageSheet(close)
        Open.THEME -> ThemeSheet(model, prefs.theme, close)
        Open.UNITS -> ChoiceSheet(
            stringResource(Res.string.units), Units.entries.map { it to stringResource(it.title) }, prefs.units,
            { model.change { copy(units = it) }; close() }, close,
        )
        Open.TIME -> TimeDialog(prefs.remindAt ?: Prefs().remindAt!!, { model.changeReminders { copy(remindAt = it) } }, close)
        Open.SIGN_OUT -> Confirm(
            stringResource(Res.string.sign_out_question), stringResource(if (model.people.online) Res.string.sign_out_text else Res.string.sign_out_text_phone),
            stringResource(Res.string.sign_out), leaving::signOut, close,
        )
        Open.DELETE -> DeleteSheet(leaving, guest, close)
        null -> Unit
    }
}

private val Theme.title: Int
    get() = when (this) {
        Theme.SYSTEM -> Res.string.theme_system
        Theme.LIGHT -> Res.string.theme_light
        Theme.DARK -> Res.string.theme_dark
    }

private val Units.title: Int
    get() = when (this) {
        Units.KM -> Res.string.units_km
        Units.MILES -> Res.string.units_miles
    }

@Composable
private fun Head(model: AppModel, person: PersonRow, prefs: Prefs, guest: Boolean, onJoin: () -> Unit, onName: () -> Unit) {
    val session by model.people.session.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PageTitle(person.name.ifBlank { stringResource(if (guest) Res.string.guest else Res.string.profile) }, Modifier.weight(1f))
            RoundIcon(Res.drawable.ic_edit, stringResource(Res.string.change_name), onName)
        }
        session?.let { Text(it.email, style = Type.body, color = Look.shades.ink2) }
        if (guest) {
            Column(
                Modifier.fillMaxWidth().padding(top = 14.dp, end = 12.dp).clip(RoundedCornerShape(20.dp)).background(Look.shades.surface).padding(18.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(if (model.people.online) Res.string.guest_text else Res.string.guest_text_phone), style = Type.body)
                PillButton(stringResource(Res.string.create_account), onJoin, Modifier.fillMaxWidth())
            }
        } else {
            Copy(model, prefs)
        }
    }
}

/** Where the person's data is kept, and how fresh the copy in the cloud is. */
@Composable
private fun Copy(model: AppModel, prefs: Prefs) {
    val state by model.people.syncState.collectAsStateWithLifecycle()
    val words = Look.words
    val (icon, text) = when {
        !model.people.online -> Res.drawable.ic_phone to stringResource(Res.string.phone_only)
        state == People.SyncState.RUNNING -> Res.drawable.ic_sync to stringResource(Res.string.syncing)
        state == People.SyncState.OFFLINE -> Res.drawable.ic_cloud_off to stringResource(Res.string.sync_offline)
        state == People.SyncState.FAILED -> Res.drawable.ic_cloud_off to stringResource(Res.string.sync_failed)
        prefs.syncedAt == 0L -> Res.drawable.ic_sync to stringResource(Res.string.not_synced)
        else -> {
            val date = wallClock(prefs.syncedAt).date
            val moment = if (date == LocalDate.now()) words.time(prefs.syncedAt) else words.dayMonth(date)
            Res.drawable.ic_cloud_done to stringResource(Res.string.synced, moment)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = Look.shades.ink2)
        Text(text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.small, color = Look.shades.ink2)
        if (model.people.online && state != People.SyncState.RUNNING) Link(stringResource(Res.string.sync_now), model::syncNow)
    }
}

@Composable
private fun Group(title: String?, rows: @Composable () -> Unit) {
    if (title != null) {
        SectionTitle(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 4.dp))
    } else {
        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), color = Look.shades.line)
    }
    rows()
}

@Composable
private fun Counting(model: AppModel, prefs: Prefs) {
    val host = LocalHost.current
    val allowed by model.allowed.collectAsStateWithLifecycle()
    Group(stringResource(Res.string.counting)) {
        if (!model.feelsSteps) {
            Text(stringResource(Res.string.no_sensor), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = Type.body, color = Look.shades.ink2)
        } else {
            SwitchRow(
                Res.drawable.ic_footprint, stringResource(Res.string.count_steps), prefs.counting && allowed,
                { on -> if (allowed) model.setCounting(on) else host.askToCount() }, about = stringResource(Res.string.count_steps_about),
            )
        }
        host.freeBattery?.let { SettingRow(Res.drawable.ic_battery, stringResource(Res.string.battery), it, about = stringResource(Res.string.battery_about)) }
        host.pinWidget?.let { SettingRow(Res.drawable.ic_widgets, stringResource(Res.string.add_widget), it) }
    }
}

@Composable
private fun Reminding(model: AppModel, prefs: Prefs, onTime: () -> Unit) {
    val at = prefs.remindAt
    val exact = model.graph.device.remindsAwake
    Group(stringResource(Res.string.reminders)) {
        SwitchRow(
            Res.drawable.ic_alarm, stringResource(Res.string.evening_reminder), at != null,
            { on -> model.changeReminders { copy(remindAt = if (on) Prefs().remindAt else null) } }, about = stringResource(if (exact) Res.string.evening_reminder_about else Res.string.evening_reminder_daily),
        )
        if (at != null) {
            SettingRow(Res.drawable.ic_moon, stringResource(Res.string.reminder_time), onTime, value = Look.words.time(LocalTime.of(at / 60, at % 60)))
        }
        if (exact) {
            SwitchRow(
                Res.drawable.ic_chair, stringResource(Res.string.move_reminder), prefs.moveReminder,
                { on -> model.changeReminders { copy(moveReminder = on) } }, about = stringResource(Res.string.move_reminder_about),
            )
        }
    }
}

@Composable
private fun Data(model: AppModel, onPage: (Page) -> Unit) {
    val host = LocalHost.current
    val email = model.graph.setup.supportEmail
    Group(stringResource(Res.string.data)) {
        SettingRow(Res.drawable.ic_download, stringResource(Res.string.export), host::exportDays, about = stringResource(Res.string.export_about))
        SettingRow(Res.drawable.ic_shield, stringResource(Res.string.privacy_policy), { onPage(Page.PRIVACY) })
        SettingRow(Res.drawable.ic_description, stringResource(Res.string.licences), { onPage(Page.LICENCES) })
        if (email.isNotEmpty()) SettingRow(Res.drawable.ic_edit, stringResource(Res.string.write_to_us), { host.writeTo(email) })
    }
}

@Composable
private fun NameSheet(name: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val value = rememberTextFieldState(name)
    val save = { if (value.text.isNotBlank()) { onSave(value.text.toString()); onDismiss() } }
    Sheet(onDismiss) {
        Field(value, stringResource(Res.string.name), Input.NAME, last = true, onDone = save)
        PillButton(stringResource(Res.string.save), save, Modifier.fillMaxWidth(), enabled = value.text.isNotBlank())
    }
}

@Composable
private fun NumberSheet(start: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit, ruler: @Composable (Int, (Int) -> Unit) -> Unit) {
    var value by rememberSaveable { mutableIntStateOf(start) }
    Sheet(onDismiss) {
        ruler(value) { value = it }
        Gap(4.dp)
        PillButton(stringResource(Res.string.save), { onSave(value); onDismiss() }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun LanguageSheet(onDismiss: () -> Unit) {
    val host = LocalHost.current
    ChoiceSheet(
        stringResource(Res.string.language), Lang.entries.map { it to it.label }, LocalTexts.current.lang,
        { onDismiss(); host.choose(it) }, onDismiss,
    )
}

@Composable
private fun ThemeSheet(model: AppModel, theme: Theme, onDismiss: () -> Unit) {
    val host = LocalHost.current
    ChoiceSheet(
        stringResource(Res.string.theme), Theme.entries.map { it to stringResource(it.title) }, theme,
        onSelect = {
            onDismiss()
            model.change { copy(theme = it) }
            host.choose(it)
        },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minute: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(minute / 60, minute % 60, Look.words.hours24)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onSave(state.hour * 60 + state.minute); onDismiss() }) { Text(stringResource(Res.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
        title = { Text(stringResource(Res.string.reminder_time)) },
        text = { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { TimePicker(state) } },
        containerColor = Look.shades.surface,
    )
}

/** Asks for the password once more: nobody else who picks up the phone can delete the account. */
@Composable
private fun DeleteSheet(leaving: ProfileModel, guest: Boolean, onDismiss: () -> Unit) {
    val google = LocalHost.current.google
    // Not rememberTextFieldState: that would write the password to the saved state.
    val password = remember { TextFieldState() }
    val delete = { leaving.delete(password.text.toString()) }
    Sheet({ if (!leaving.busy) onDismiss() }) {
        SectionTitle(stringResource(if (guest) Res.string.delete_everything_question else Res.string.delete_account_question))
        Text(stringResource(if (guest) Res.string.delete_everything_text else Res.string.delete_account_text), style = Type.body, color = Look.shades.ink2)
        if (!guest) {
            Field(
                password, stringResource(Res.string.password), Input.PASSWORD,
                problem = leaving.problem?.let { stringResource(it) }, last = true, onDone = { if (password.text.isNotEmpty()) delete() },
            )
        } else {
            leaving.problem?.let { Text(stringResource(it), style = Type.strong, color = Look.shades.danger) }
        }
        PillButton(
            stringResource(if (guest) Res.string.delete_everything else Res.string.delete_account), delete, Modifier.fillMaxWidth(), Pill.DANGER,
            busy = leaving.busy, enabled = guest || password.text.isNotEmpty(),
        )
        if (!guest && google != null) {
            Link(stringResource(Res.string.delete_with_google), { leaving.deleteWithGoogle(google) }, Modifier.align(Alignment.CenterHorizontally), Look.shades.danger)
        }
        Link(stringResource(Res.string.cancel), onDismiss, Modifier.align(Alignment.CenterHorizontally), Look.shades.ink2)
    }
}
