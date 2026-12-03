package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MemoryNoteEntity
import com.example.data.local.PhoneActionLogEntity
import com.example.data.model.AssistantPersona
import com.example.data.model.PhoneAction
import com.example.data.model.WebSource
import com.example.data.system.DeviceTelemetry

private enum class QuickDialogMode { NONE, DIAL, SMS, ALARM, NOTE }

@Composable
fun PhoneHubScreen(
    activePersona: AssistantPersona,
    telemetry: DeviceTelemetry,
    isFlashlightOn: Boolean,
    isWebSearching: Boolean,
    webResults: List<WebSource>,
    webStatusMessage: String?,
    notes: List<MemoryNoteEntity>,
    actionLogs: List<PhoneActionLogEntity>,
    onExecutePhoneAction: (PhoneAction) -> Unit,
    onSearchWeb: (String) -> Unit,
    onAskCompanionAboutWeb: (String) -> Unit,
    onAddNote: (String, String) -> Unit,
    onDeleteNote: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webQuery by remember { mutableStateOf("") }
    var dialogMode by remember { mutableStateOf(QuickDialogMode.NONE) }
    var fieldOne by remember { mutableStateOf("") }
    var fieldTwo by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Phone & Web Control",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Live device telemetry, direct phone actions, and real internet access",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Live Device Telemetry Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = telemetry.currentTimeFormatted,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = telemetry.networkStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TelemetryStatPill(
                            icon = Icons.Default.BatteryChargingFull,
                            label = "Battery",
                            value = "${telemetry.batteryPercent}%${if (telemetry.isCharging) " ⚡" else ""}",
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatPill(
                            icon = Icons.Default.Public,
                            label = "Ringer",
                            value = telemetry.ringerMode,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Phone Operating Grid
        item {
            Text(
                text = "Operate Phone",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = if (isFlashlightOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                        title = if (isFlashlightOn) "Flash ON" else "Flashlight",
                        highlighted = isFlashlightOn,
                        onClick = { onExecutePhoneAction(PhoneAction.ToggleFlashlight(!isFlashlightOn)) },
                        testTag = "action_flashlight",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Default.Alarm,
                        title = "Set Alarm",
                        onClick = {
                            fieldOne = "07"
                            fieldTwo = "30"
                            dialogMode = QuickDialogMode.ALARM
                        },
                        testTag = "action_alarm",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Default.Timer,
                        title = "5m Timer",
                        onClick = { onExecutePhoneAction(PhoneAction.SetTimer(300, "5-Minute Timer")) },
                        testTag = "action_timer",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.Call,
                        title = "Dialer",
                        onClick = {
                            fieldOne = ""
                            dialogMode = QuickDialogMode.DIAL
                        },
                        testTag = "action_dialer",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.AutoMirrored.Filled.Message,
                        title = "Send SMS",
                        onClick = {
                            fieldOne = ""
                            fieldTwo = ""
                            dialogMode = QuickDialogMode.SMS
                        },
                        testTag = "action_sms",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Default.Wifi,
                        title = "Wi-Fi",
                        onClick = { onExecutePhoneAction(PhoneAction.OpenSettings("wifi")) },
                        testTag = "action_wifi",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.Bluetooth,
                        title = "Bluetooth",
                        onClick = { onExecutePhoneAction(PhoneAction.OpenSettings("bluetooth")) },
                        testTag = "action_bluetooth",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Default.Settings,
                        title = "Device Settings",
                        onClick = { onExecutePhoneAction(PhoneAction.OpenSettings("main")) },
                        testTag = "action_settings",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Default.Add,
                        title = "Save Note",
                        onClick = {
                            fieldOne = ""
                            fieldTwo = ""
                            dialogMode = QuickDialogMode.NOTE
                        },
                        testTag = "action_add_note",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Live Internet Access Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Live Internet Lookup & Page Reader",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    OutlinedTextField(
                        value = webQuery,
                        onValueChange = { webQuery = it },
                        placeholder = { Text(stringResource(R.string.web_search_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("web_search_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSearchWeb(webQuery) },
                            enabled = webQuery.isNotBlank() && !isWebSearching,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("web_search_button")
                        ) {
                            if (isWebSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fetch Live")
                        }

                        OutlinedButton(
                            onClick = {
                                if (webQuery.isNotBlank()) {
                                    val action = if (webQuery.startsWith("http")) {
                                        PhoneAction.OpenUrl(webQuery)
                                    } else {
                                        PhoneAction.WebSearch(webQuery)
                                    }
                                    onExecutePhoneAction(action)
                                }
                            },
                            enabled = webQuery.isNotBlank(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_browser_button")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = "Open in browser")
                        }
                    }

                    if (!webStatusMessage.isNullOrBlank()) {
                        Text(
                            text = webStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    webResults.forEach { src ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url)))
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = src.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.OpenInNew,
                                        contentDescription = "Open webpage",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = src.snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FilledTonalButton(
                                    onClick = {
                                        onAskCompanionAboutWeb(
                                            "Summarize this live web info for me warmly: ${src.title} (${src.url}) — ${src.snippet}"
                                        )
                                    },
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Text("Ask ${activePersona.displayName} to Explain")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Personal Memory Notes Vault
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Personal Vault (${notes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = {
                        fieldOne = ""
                        fieldTwo = ""
                        dialogMode = QuickDialogMode.NOTE
                    }
                ) {
                    Text("+ New Note")
                }
            }
        }

        if (notes.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ask ${activePersona.displayName} to remember anything for you, or tap + New Note.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(notes, key = { it.id }) { note ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = note.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = note.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteNote(note.id) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete note",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Recent Phone Operations Log
        if (actionLogs.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Device Actions",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(actionLogs.take(5), key = { it.id }) { log ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${log.personaName} • ${log.actionTitle}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = log.resultSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // Quick Action Input Dialog
    if (dialogMode != QuickDialogMode.NONE) {
        AlertDialog(
            onDismissRequest = { dialogMode = QuickDialogMode.NONE },
            title = {
                Text(
                    when (dialogMode) {
                        QuickDialogMode.DIAL -> "Open Phone Dialer"
                        QuickDialogMode.SMS -> "Compose SMS Message"
                        QuickDialogMode.ALARM -> "Set Phone Alarm"
                        QuickDialogMode.NOTE -> "Save Memory Note"
                        QuickDialogMode.NONE -> ""
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fieldOne,
                        onValueChange = { fieldOne = it },
                        label = {
                            Text(
                                when (dialogMode) {
                                    QuickDialogMode.DIAL -> "Phone number"
                                    QuickDialogMode.SMS -> "Recipient number"
                                    QuickDialogMode.ALARM -> "Hour (0-23)"
                                    QuickDialogMode.NOTE -> "Title"
                                    QuickDialogMode.NONE -> ""
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (dialogMode != QuickDialogMode.DIAL) {
                        OutlinedTextField(
                            value = fieldTwo,
                            onValueChange = { fieldTwo = it },
                            label = {
                                Text(
                                    when (dialogMode) {
                                        QuickDialogMode.SMS -> "Message text"
                                        QuickDialogMode.ALARM -> "Minute (0-59)"
                                        QuickDialogMode.NOTE -> "Details"
                                        else -> ""
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (dialogMode) {
                            QuickDialogMode.DIAL -> {
                                if (fieldOne.isNotBlank()) {
                                    onExecutePhoneAction(PhoneAction.DialNumber(fieldOne))
                                }
                            }
                            QuickDialogMode.SMS -> {
                                onExecutePhoneAction(PhoneAction.SendSms(fieldOne, fieldTwo))
                            }
                            QuickDialogMode.ALARM -> {
                                val h = fieldOne.toIntOrNull()?.coerceIn(0, 23) ?: 7
                                val m = fieldTwo.toIntOrNull()?.coerceIn(0, 59) ?: 30
                                onExecutePhoneAction(PhoneAction.SetAlarm(h, m, "Optimus Elita Alarm"))
                            }
                            QuickDialogMode.NOTE -> {
                                onAddNote(fieldOne, fieldTwo)
                            }
                            QuickDialogMode.NONE -> {}
                        }
                        dialogMode = QuickDialogMode.NONE
                    }
                ) {
                    Text("Run")
                }
            },
            dismissButton = {
                TextButton(onClick = { dialogMode = QuickDialogMode.NONE }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TelemetryStatPill(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    title: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(82.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            1.dp,
            if (highlighted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
