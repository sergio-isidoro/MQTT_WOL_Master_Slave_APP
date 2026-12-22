package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.MasterPc
import com.example.model.RemotePowerAction
import com.example.util.LocalStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PcStatsDialog(
    pc: MasterPc,
    onSendRemotePower: ((RemotePowerAction) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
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
                            Icons.Default.Assessment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.pcStatsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.close)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // PC Name & Status Header Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Computer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = pc.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val (statusText, statusColor) = when (pc.isOnline) {
                                true -> strings.onlineFullUpper to Color(0xFF4CAF50)
                                false -> strings.offlineUpper to Color(0xFFEF5350)
                                null -> strings.uncertainUpper to Color(0xFF8D99AE)
                            }
                            Text(
                                text = "● $statusText",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Metric Cards Grid
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Boot Duration
                    MetricRow(
                        icon = Icons.Default.Timer,
                        label = strings.bootTime,
                        value = if (pc.lastBootDurationSeconds != null) "${pc.lastBootDurationSeconds} ${strings.seconds}" else strings.notMeasuredYet
                    )

                    // Ping Latency
                    MetricRow(
                        icon = Icons.Default.Speed,
                        label = strings.latencyLabel,
                        value = if (pc.responseTimeMs != null && pc.isOnline == true) "${pc.responseTimeMs} ms" else strings.unavailable
                    )

                    // Success Rate & Wake Counts
                    val successRate = if (pc.totalWakeCount > 0) {
                        val rate = (pc.successfulWakeCount.toFloat() / pc.totalWakeCount * 100).toInt()
                        "$rate% (${pc.successfulWakeCount}/${pc.totalWakeCount} ${strings.requestsSuffix})"
                    } else {
                        strings.zeroWakes
                    }
                    MetricRow(
                        icon = Icons.Default.Timeline,
                        label = strings.wolSuccessRateLabel,
                        value = successRate
                    )

                    // Last Seen Online
                    MetricRow(
                        icon = Icons.Default.Assessment,
                        label = strings.lastSeenOnlineLabel,
                        value = if (pc.lastSeenOnlineTimestamp != null) dateFormat.format(Date(pc.lastSeenOnlineTimestamp)) else strings.neverSeenOnline
                    )

                    // Last Wake Sent
                    MetricRow(
                        icon = Icons.Default.Timer,
                        label = strings.lastWakeSentLabel,
                        value = if (pc.lastWokenTimestamp != null) dateFormat.format(Date(pc.lastWokenTimestamp)) else strings.neverSent
                    )
                }

                if (onSendRemotePower != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = strings.remotePowerSection,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSendRemotePower(RemotePowerAction.SLEEP) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.sleep, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onSendRemotePower(RemotePowerAction.REBOOT) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.reboot, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onSendRemotePower(RemotePowerAction.SHUTDOWN) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.shutdown, fontSize = 11.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().testTag("close_stats_button")
                ) {
                    Text(strings.close)
                }
            }
        }
    }
}

@Composable
private fun MetricRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
