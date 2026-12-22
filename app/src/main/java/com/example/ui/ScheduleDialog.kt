package com.example.ui

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.MasterPc
import com.example.model.WakeSchedule
import com.example.receiver.WolScheduleReceiver
import com.example.util.LocalStrings
import java.util.Calendar
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleDialog(
    masterPcs: List<MasterPc>,
    schedules: List<WakeSchedule>,
    onSaveSchedule: (WakeSchedule) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var isAddingNew by remember { mutableStateOf(schedules.isEmpty()) }
    var editingScheduleId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteSchedule by remember { mutableStateOf<WakeSchedule?>(null) }

    var selectedPcName by remember {
        mutableStateOf(masterPcs.firstOrNull { it.isDefault }?.name ?: masterPcs.firstOrNull()?.name ?: "")
    }
    var selectedHour by remember { mutableIntStateOf(8) }
    var selectedMinute by remember { mutableIntStateOf(30) }
    var selectedDays by remember { mutableStateOf(setOf(2, 3, 4, 5, 6)) } // Mon-Fri by default

    fun startEditing(s: WakeSchedule) {
        editingScheduleId = s.id
        selectedPcName = s.pcName
        selectedHour = s.hour
        selectedMinute = s.minute
        selectedDays = s.daysOfWeek
        isAddingNew = true
    }

    fun startCreating() {
        editingScheduleId = null
        selectedPcName = masterPcs.firstOrNull { it.isDefault }?.name ?: masterPcs.firstOrNull()?.name ?: ""
        selectedHour = 8
        selectedMinute = 30
        selectedDays = setOf(2, 3, 4, 5, 6)
        isAddingNew = true
    }

    fun openTimePicker() {
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                selectedHour = hourOfDay
                selectedMinute = minute
            },
            selectedHour,
            selectedMinute,
            true
        ).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.scheduleDialogTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.close)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.scheduleDialogSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (isAddingNew) {
                    // FORM TO ADD NEW SCHEDULE
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (editingScheduleId != null) strings.edit else strings.newScheduleTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // PC Selection Chips or Custom Name when empty
                            Text(strings.selectPcLabel, style = MaterialTheme.typography.labelMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (masterPcs.isEmpty()) {
                                OutlinedTextField(
                                    value = selectedPcName,
                                    onValueChange = { selectedPcName = it },
                                    label = { Text(strings.pcNameSameAsSlaveLabel) },
                                    placeholder = { Text(strings.pcNameExamplePlaceholder) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    masterPcs.forEach { pc ->
                                        FilterChip(
                                            selected = selectedPcName == pc.name,
                                            onClick = { selectedPcName = pc.name },
                                            label = { Text(pc.name) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Time Picker Button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable { openTimePicker() }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.AccessTime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(strings.timeLabel, style = MaterialTheme.typography.bodyMedium)
                                }
                                Text(
                                    text = String.format("%02d:%02d", selectedHour, selectedMinute),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Days of Week Selection
                            Text(strings.repeatLabel, style = MaterialTheme.typography.labelMedium)
                            Spacer(modifier = Modifier.height(6.dp))

                            val days = listOf(
                                2 to strings.dayMon,
                                3 to strings.dayTue,
                                4 to strings.dayWed,
                                5 to strings.dayThu,
                                6 to strings.dayFri,
                                7 to strings.daySat,
                                1 to strings.daySun
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                days.forEach { (dayNum, label) ->
                                    val isSelected = selectedDays.contains(dayNum)
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surface
                                            )
                                            .clickable {
                                                selectedDays = if (isSelected) {
                                                    selectedDays - dayNum
                                                } else {
                                                    selectedDays + dayNum
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (schedules.isNotEmpty()) {
                                    TextButton(onClick = { isAddingNew = false }) {
                                        Text(strings.cancel)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Button(
                                    onClick = {
                                        val cleanName = selectedPcName.trim()
                                        if (cleanName.isEmpty()) {
                                            Toast.makeText(context, strings.enterPcNameScheduleToast, Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        val newSchedule = WakeSchedule(
                                            id = editingScheduleId ?: UUID.randomUUID().toString(),
                                            pcName = cleanName,
                                            hour = selectedHour,
                                            minute = selectedMinute,
                                            daysOfWeek = selectedDays,
                                            isEnabled = true
                                        )
                                        onSaveSchedule(newSchedule)
                                        WolScheduleReceiver.scheduleNextAlarm(context, newSchedule)
                                        Toast.makeText(context, "${strings.scheduleSavedToastPrefix} $cleanName!", Toast.LENGTH_SHORT).show()
                                        editingScheduleId = null
                                        isAddingNew = false
                                    },
                                    enabled = selectedPcName.isNotBlank(),
                                    modifier = Modifier.testTag("save_schedule_button")
                                ) {
                                    Text(strings.saveScheduleBtn)
                                }
                            }
                        }
                    }
                } else {
                    // LIST OF SCHEDULES
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.activeSchedulesTitle} (${schedules.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = { startCreating() },
                            modifier = Modifier.testTag("add_schedule_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.add)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(schedules, key = { it.id }) { schedule ->
                            ScheduleItemCard(
                                schedule = schedule,
                                onToggle = { enabled ->
                                    val updated = schedule.copy(isEnabled = enabled)
                                    onSaveSchedule(updated)
                                    if (enabled) {
                                        WolScheduleReceiver.scheduleNextAlarm(context, updated)
                                    } else {
                                        WolScheduleReceiver.cancelAlarm(context, schedule.id)
                                    }
                                },
                                onEdit = { startEditing(schedule) },
                                onDelete = { pendingDeleteSchedule = schedule }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteSchedule?.let { schedule ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSchedule = null },
            title = { Text(strings.confirmDelete) },
            text = { Text("${strings.confirmDeleteScheduleMsg} (${schedule.pcName} • ${schedule.getFormattedTime()})") },
            confirmButton = {
                Button(
                    onClick = {
                        WolScheduleReceiver.cancelAlarm(context, schedule.id)
                        onDeleteSchedule(schedule.id)
                        pendingDeleteSchedule = null
                    }
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSchedule = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun ScheduleItemCard(
    schedule: WakeSchedule,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = schedule.getFormattedTime(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (schedule.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${schedule.pcName} • ${schedule.getDaysDescription(strings)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = schedule.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("toggle_schedule_${schedule.id}")
                )
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = strings.edit,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
