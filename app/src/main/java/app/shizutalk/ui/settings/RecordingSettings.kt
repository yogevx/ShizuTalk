package app.shizutalk.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.shizutalk.R
import app.shizutalk.data.AutoRecord
import app.shizutalk.ui.AppLanguage
import app.shizutalk.ui.AppSwitch
import app.shizutalk.ui.Readiness

@Composable
fun RecordingPage(readiness: Readiness, onOpenApps: () -> Unit) {
    val settings = observedSettings()
    val auto = settings.autoRecord
    Section(stringResource(R.string.rec_auto_section))
    Group {
        AutoRow(
            stringResource(R.string.rec_auto_contacts), stringResource(R.string.rec_auto_contacts_hint),
            auto.contactsIn, { settings.autoRecord = auto.copy(contactsIn = it) },
            auto.contactsOut, { settings.autoRecord = auto.copy(contactsOut = it) },
        )
        AutoRow(
            stringResource(R.string.rec_auto_others), stringResource(R.string.rec_auto_others_hint),
            auto.othersIn, { settings.autoRecord = auto.copy(othersIn = it) },
            auto.othersOut, { settings.autoRecord = auto.copy(othersOut = it) },
        )
        AutoRow(
            stringResource(R.string.rec_auto_hidden), stringResource(R.string.rec_auto_hidden_hint),
            auto.hiddenIn, { settings.autoRecord = auto.copy(hiddenIn = it) },
            null, null,
        )
    }
    Note(autoSentence(auto))
    if (auto.usesContacts && !readiness.contacts) {
        Note(stringResource(R.string.record_unknown_no_contacts), MaterialTheme.colorScheme.tertiary)
    }
    ExceptionsSection()
    Section(stringResource(R.string.call_apps_section))
    Group {
        ClickRow(stringResource(R.string.call_apps_title), callAppsSummary(), onOpenApps)
    }
    Section(stringResource(R.string.rec_manual_section))
    Group {
        SwitchRow(stringResource(R.string.rec_offer_title), stringResource(R.string.rec_offer_hint), settings.notifyOffer) { settings.notifyOffer = it }
        FloatingButtonRow()
    }
    Note(stringResource(R.string.rec_manual_note))
    Section(stringResource(R.string.settings_audio))
    Group {
        RecordingQualityRow()
        SwitchRow(
            stringResource(R.string.mute_side_title),
            stringResource(if (settings.recordMono) R.string.mute_side_mono else R.string.mute_side_hint),
            settings.muteMySide && !settings.recordMono,
            enabled = !settings.recordMono,
        ) { settings.muteMySide = it }
        VibrateRow()
    }
}

@Composable
private fun AutoRow(
    title: String,
    hint: String,
    incoming: Boolean,
    onIncoming: (Boolean) -> Unit,
    outgoing: Boolean?,
    onOutgoing: ((Boolean) -> Unit)?,
) {
    Column(Modifier.tile().settingAnchor(title).padding(top = 12.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            hint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(4.dp))
        DirectionRow(stringResource(R.string.rec_incoming), Icons.AutoMirrored.Rounded.CallReceived, incoming, onIncoming)
        if (outgoing != null && onOutgoing != null) {
            DirectionRow(stringResource(R.string.rec_outgoing), Icons.AutoMirrored.Rounded.CallMade, outgoing, onOutgoing)
        }
    }
}

@Composable
private fun DirectionRow(label: String, icon: ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
        AppSwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun autoSentence(auto: AutoRecord): String =
    if (!auto.any) stringResource(R.string.rec_auto_none)
    else stringResource(R.string.rec_auto_some, AppLanguage.list(LocalContext.current, autoParts(auto)))

@Composable
private fun autoParts(auto: AutoRecord): List<String> {
    val parts = mutableListOf<String>()
    listOf(
        Triple(R.string.rec_short_contacts, auto.contactsIn to R.string.rec_short_contacts_in, auto.contactsOut to R.string.rec_short_contacts_out),
        Triple(R.string.rec_short_others, auto.othersIn to R.string.rec_short_others_in, auto.othersOut to R.string.rec_short_others_out),
    ).forEach { (both, incoming, outgoing) ->
        when {
            incoming.first && outgoing.first -> parts.add(stringResource(both))
            incoming.first -> parts.add(stringResource(incoming.second))
            outgoing.first -> parts.add(stringResource(outgoing.second))
        }
    }
    if (auto.hiddenIn) parts.add(stringResource(R.string.rec_short_hidden))
    return parts
}

@Composable
fun recordingSummary(): String {
    val settings = observedSettings()
    val auto = settings.autoRecord
    val who = when {
        auto.everything -> stringResource(R.string.record_all)
        !auto.any -> stringResource(R.string.rec_short_none)
        else -> AppLanguage.list(LocalContext.current, autoParts(auto))
    }
    return stringResource(
        R.string.quality_summary,
        who,
        stringResource(formatShort(settings.recordFormat)),
        stringResource(qualityLabel(settings.recordQuality)),
    )
}
