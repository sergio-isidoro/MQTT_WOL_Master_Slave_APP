package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Assessment
import com.example.util.ShortcutHelper
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.RemotePowerAction
import com.example.model.SlaveBatteryInfo
import com.example.ui.viewmodel.MasterViewModel
import com.example.util.LocalStrings
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppPreferences
import com.example.model.AppRole
import com.example.model.LogLevel
import com.example.model.MasterPc
import com.example.model.MqttConnectionState
import com.example.model.ScreenOrientationMode
import com.example.mqtt.MqttManager
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.StatusYellow
import com.example.widget.WolMasterWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MasterScreen(
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MasterViewModel = viewModel()
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val appPrefs = viewModel.appPrefs
    val mqttConfig by viewModel.mqttConfig.collectAsState()
    val masterPcs by viewModel.masterPcs.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val schedules by viewModel.schedules.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val lastAck by viewModel.lastAck.collectAsState()
    val slaveStates by viewModel.slaveStates.collectAsState()
    val keepScreenOn by viewModel.keepScreenOn.collectAsState()
    val orientationMode by viewModel.orientationMode.collectAsState()
    val isFullScreen by viewModel.isFullScreen.collectAsState()

    val triggerAnimation by viewModel.triggerAnimation.collectAsState()
    val lastSentMessage by viewModel.lastSentMessage.collectAsState()
    val isCheckingStatus by viewModel.isCheckingStatus.collectAsState()

    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingPc by remember { mutableStateOf<MasterPc?>(null) }
    var statsPc by remember { mutableStateOf<MasterPc?>(null) }
    var pendingDeletePc by remember { mutableStateOf<MasterPc?>(null) }
    var pendingPowerAction by remember { mutableStateOf<Pair<MasterPc, RemotePowerAction>?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showQrSyncDialog by remember { mutableStateOf(false) }
    var showLogViewer by remember { mutableStateOf(false) }

    val selectedPc = masterPcs.firstOrNull { it.isDefault } ?: masterPcs.firstOrNull()
    val activeSlaves = remember(slaveStates) { slaveStates.values.toList() }
    val onlineSlaveCount = activeSlaves.count { it.isOnline }
    val primarySlaveInfo = activeSlaves.firstOrNull { it.isOnline } ?: activeSlaves.firstOrNull()

    // Register UI interest in the shared Master MQTT connection (no duplicate client!)
    DisposableEffect(Unit) {
        viewModel.onScreenActive(true)
        onDispose {
            viewModel.onScreenActive(false)
        }
    }

    fun vibratePhone() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vm?.defaultVibrator
                if (vibrator != null && vibrator.hasVibrator()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (vibrator != null && vibrator.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(70)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    fun sendWakeCommand(pc: MasterPc) {
        vibratePhone()
        viewModel.sendWakeCommand(pc)
    }

    fun requestCheckStatus(pcName: String = "") {
        viewModel.requestCheckStatus(pcName)
    }

    fun sendPingCommand() {
        vibratePhone()
        viewModel.sendPingCommand()
        Toast.makeText(context, strings.pingSentToast, Toast.LENGTH_SHORT).show()
    }

    fun sendBroadcastWakeAll() {
        vibratePhone()
        viewModel.sendBroadcastWakeAll()
        Toast.makeText(context, strings.wakeAllSentToast, Toast.LENGTH_SHORT).show()
    }

    fun copyLogsToClipboard() {
        val text = logs.joinToString("\n") { entry ->
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp))
            "[$time] [${entry.source}] ${entry.message}"
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Master Logs", text))
        Toast.makeText(context, strings.logsCopiedToast, Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("master_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (!isLandscape) {
                FloatingActionButton(
                    onClick = {
                        editingPc = null
                        showAddEditDialog = true
                    },
                    containerColor = accent,
                    contentColor = onAccent,
                    shape = CircleShape,
                    modifier = Modifier.testTag("add_master_pc_fab")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = strings.addPc)
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWidescreen = maxWidth > maxHeight

            Column(modifier = Modifier.fillMaxSize()) {
                // Top Master Header with Quick Toggles
                MasterHeader(
                    connectionState = connectionState,
                    brokerHost = mqttConfig.brokerHost,
                    keepScreenOn = keepScreenOn,
                    orientationMode = orientationMode,
                    isFullScreen = isFullScreen,
                    isLandscape = isWidescreen,
                    onToggleKeepScreenOn = { appPrefs.setKeepScreenOn(!keepScreenOn) },
                    onToggleOrientation = {
                        val next = when (orientationMode) {
                            ScreenOrientationMode.PORTRAIT -> ScreenOrientationMode.LANDSCAPE
                            ScreenOrientationMode.LANDSCAPE -> ScreenOrientationMode.AUTO
                            ScreenOrientationMode.AUTO -> ScreenOrientationMode.PORTRAIT
                        }
                        appPrefs.setScreenOrientation(next)
                    },
                    onToggleFullScreen = { appPrefs.setFullScreen(!isFullScreen) },
                    onOpenSchedule = { showScheduleDialog = true },
                    onOpenQrSync = { showQrSyncDialog = true },
                    onReconnect = { viewModel.reconnect() },
                    onOpenSettings = onOpenSettings,
                    onOpenGuide = onOpenGuide
                )

                if (isWidescreen) {
                    // ==============================================================
                    // WIDESCREEN EXECUTIVE 3-COLUMN AMOLED COCKPIT
                    // ==============================================================
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // ----------------------------------------------------------
                        // PANE 1: DEVICES LIST & SELECTOR (Width 270dp)
                        // ----------------------------------------------------------
                        Column(
                            modifier = Modifier
                                .width(270.dp)
                                .fillMaxHeight()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.devicesSection} (${masterPcs.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    letterSpacing = 1.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = { requestCheckStatus() },
                                        modifier = Modifier.size(28.dp).testTag("landscape_check_all_btn")
                                    ) {
                                        Icon(Icons.Default.Sync, contentDescription = strings.verifyAll, tint = accent, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            editingPc = null
                                            showAddEditDialog = true
                                        },
                                        modifier = Modifier.size(28.dp).testTag("landscape_add_pc_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = strings.addPc, tint = accent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (masterPcs.isEmpty()) {
                                    item {
                                        Text(
                                            text = strings.noPcsMasterShortHint,
                                            fontSize = 11.sp,
                                            color = Color.Gray,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else {
                                    items(masterPcs, key = { it.id }) { pc ->
                                        MasterPcListItem(
                                            pc = pc,
                                            isSelected = pc.id == selectedPc?.id,
                                            onSelect = { appPrefs.setDefaultMasterPc(pc.id) },
                                            onWake = { sendWakeCommand(pc) },
                                            onViewStats = { statsPc = pc },
                                            onShortcut = { ShortcutHelper.createPcWakeShortcut(context, pc.name, pc.id) },
                                            onEdit = {
                                                editingPc = pc
                                                showAddEditDialog = true
                                            },
                                            onDelete = { pendingDeletePc = pc }
                                        )
                                    }
                                }
                            }
                        }

                        // ----------------------------------------------------------
                        // PANE 2: HERO WAKE COCKPIT (AMOLED GLOW) (Weight 1.25f)
                        // ----------------------------------------------------------
                        Column(
                            modifier = Modifier
                                .weight(1.25f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Top
                        ) {
                            MasterWakeHeroCard(
                                targetPc = selectedPc,
                                isTriggering = triggerAnimation,
                                isConnected = connectionState == MqttConnectionState.CONNECTED,
                                isCheckingStatus = isCheckingStatus,
                                onWakeClick = { selectedPc?.let { sendWakeCommand(it) } },
                                onCheckStatusClick = { selectedPc?.let { requestCheckStatus(it.name) } },
                                onViewStats = { selectedPc?.let { statsPc = it } },
                                onAddPc = {
                                    editingPc = null
                                    showAddEditDialog = true
                                },
                                onCreateShortcut = {
                                    selectedPc?.let { ShortcutHelper.createPcWakeShortcut(context, it.name, it.id) }
                                }
                            )

                            if (lastSentMessage != null || lastAck != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                MasterFeedbackCard(
                                    lastSentMessage = lastSentMessage,
                                    slaveAck = lastAck?.message,
                                    isError = lastAck?.isError == true,
                                    onClear = { viewModel.clearFeedback() }
                                )
                            }
                        }

                        // ----------------------------------------------------------
                        // PANE 3: SLAVE TELEMETRY & LIVE CONSOLE (Weight 1.0f)
                        // ----------------------------------------------------------
                        Column(
                            modifier = Modifier
                                .weight(1.0f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Remote Slave Station Card (LIVE LWT presence & battery telemetry)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Sensors,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (activeSlaves.size > 1) "${strings.slaveStation} ($onlineSlaveCount/${activeSlaves.size})" else strings.slaveStation,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        val sColor = when {
                                            onlineSlaveCount > 0 -> StatusGreen
                                            activeSlaves.isNotEmpty() -> StatusRed
                                            else -> StatusYellow
                                        }
                                        val sLabel = when {
                                            onlineSlaveCount > 0 -> strings.slaveOnline
                                            activeSlaves.isNotEmpty() -> strings.slaveOffline
                                            else -> strings.slaveWaiting
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = sColor.copy(alpha = 0.15f),
                                            border = BorderStroke(1.dp, sColor.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                text = sLabel,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = sColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    primarySlaveInfo?.let { info ->
                                        Spacer(modifier = Modifier.height(4.dp))
                                        val chargeIcon = if (info.isCharging) " (⚡)" else ""
                                        val ssidText = if (info.wifiSsid.isNotBlank()) " • ${info.wifiSsid}" else ""
                                        val lowBatWarn = if (info.isLowBatteryThrottled) " • Eco" else ""
                                        Text(
                                            text = "${info.slaveLabel}: ${info.batteryPercent}%$chargeIcon$ssidText$lowBatWarn",
                                            fontSize = 10.sp,
                                            color = if (info.isLowBatteryThrottled) StatusYellow else Color.LightGray,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { sendPingCommand() },
                                            modifier = Modifier.weight(1f).height(32.dp).testTag("landscape_ping_slave_btn"),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                                        ) {
                                            Text(strings.pingSlave, fontSize = 10.sp, color = accent)
                                        }
                                        Button(
                                            onClick = { sendBroadcastWakeAll() },
                                            modifier = Modifier.weight(1f).height(32.dp).testTag("landscape_wake_all_btn"),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = accent)
                                        ) {
                                            Text(strings.wakeAll, fontSize = 10.sp, color = onAccent, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // Live Event Console Card
                            Card(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(strings.liveTerminal, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = strings.viewAllLogs,
                                                fontSize = 9.sp,
                                                color = accent,
                                                modifier = Modifier.clickable { showLogViewer = true }.padding(end = 6.dp)
                                            )
                                            IconButton(onClick = { copyLogsToClipboard() }, modifier = Modifier.size(22.dp)) {
                                                Icon(imageVector = Icons.Default.ContentCopy, contentDescription = strings.copy, tint = Color.LightGray, modifier = Modifier.size(13.dp))
                                            }
                                            IconButton(onClick = { appPrefs.clearLogs() }, modifier = Modifier.size(22.dp)) {
                                                Icon(imageVector = Icons.Default.Delete, contentDescription = strings.clear, tint = Color.Gray, modifier = Modifier.size(13.dp))
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (logs.isEmpty()) {
                                            item {
                                                Text(
                                                    text = strings.waitingEvents,
                                                    fontSize = 10.sp,
                                                    color = Color.Gray,
                                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                                )
                                            }
                                        } else {
                                            items(logs) { entry ->
                                                val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp))
                                                val color = when (entry.level) {
                                                    LogLevel.SUCCESS -> StatusGreen
                                                    LogLevel.ERROR -> StatusRed
                                                    LogLevel.WARN -> StatusYellow
                                                    LogLevel.INFO -> Color.LightGray
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    Text(text = "[$timeStr]", color = Color.Gray, fontSize = 9.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "[${entry.source}] ${entry.message}",
                                                        color = color,
                                                        fontSize = 9.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // ==========================================
                    // VERTICAL (PORTRAIT) DASHBOARD
                    // ==========================================
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Big Tactile Power Button & Controller Hero (MOVED TO TOP)
                        item {
                            MasterWakeHeroCard(
                                targetPc = selectedPc,
                                isTriggering = triggerAnimation,
                                isConnected = connectionState == MqttConnectionState.CONNECTED,
                                isCheckingStatus = isCheckingStatus,
                                onWakeClick = { selectedPc?.let { sendWakeCommand(it) } },
                                onCheckStatusClick = { selectedPc?.let { requestCheckStatus(it.name) } },
                                onViewStats = { selectedPc?.let { statsPc = it } },
                                onAddPc = {
                                    editingPc = null
                                    showAddEditDialog = true
                                },
                                onCreateShortcut = {
                                    selectedPc?.let { ShortcutHelper.createPcWakeShortcut(context, it.name, it.id) }
                                }
                            )
                        }

                        // Compact Slave Presence & Telemetry pill in Portrait mode
                        item {
                            val sColor = when {
                                onlineSlaveCount > 0 -> StatusGreen
                                activeSlaves.isNotEmpty() -> StatusRed
                                else -> StatusYellow
                            }
                            val sText = when {
                                onlineSlaveCount > 0 -> {
                                    val info = primarySlaveInfo
                                    val extra = if (info != null) " • ${info.batteryPercent}%${if (info.isCharging) " ⚡" else ""}${if (info.wifiSsid.isNotBlank()) " • ${info.wifiSsid}" else ""}" else ""
                                    "${strings.slaveStation}: ${strings.slaveOnline}$extra"
                                }
                                activeSlaves.isNotEmpty() -> "${strings.slaveStation}: ${strings.slaveOffline}"
                                else -> "${strings.slaveStation}: ${strings.slaveWaiting}"
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = sColor.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, sColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(sText, color = sColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(
                                        text = strings.pingSlave,
                                        color = accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { sendPingCommand() }.padding(start = 8.dp)
                                    )
                                }
                            }
                        }

                        // Feedback Banner
                        if (lastSentMessage != null || lastAck != null) {
                            item {
                                MasterFeedbackCard(
                                    lastSentMessage = lastSentMessage,
                                    slaveAck = lastAck?.message,
                                    isError = lastAck?.isError == true,
                                    onClear = { viewModel.clearFeedback() }
                                )
                            }
                        }

                        // Devices Management List (Only devices section)
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.devicesListSection} (${masterPcs.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    letterSpacing = 1.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButtonWithIcon(
                                        text = strings.verifyAll,
                                        icon = Icons.Default.Sync,
                                        onClick = { requestCheckStatus() }
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = {
                                            editingPc = null
                                            showAddEditDialog = true
                                        },
                                        modifier = Modifier.size(30.dp).testTag("master_add_pc_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = strings.addPc, tint = accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }

                        if (masterPcs.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(imageVector = Icons.Default.Computer, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(strings.noPcsMasterTitle, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = strings.noPcsMasterHint,
                                            fontSize = 11.sp,
                                            color = Color.LightGray,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            items(masterPcs, key = { it.id }) { pc ->
                                MasterPcListItem(
                                    pc = pc,
                                    isSelected = pc.id == selectedPc?.id,
                                    onSelect = { appPrefs.setDefaultMasterPc(pc.id) },
                                    onWake = { sendWakeCommand(pc) },
                                    onViewStats = { statsPc = pc },
                                    onShortcut = { ShortcutHelper.createPcWakeShortcut(context, pc.name, pc.id) },
                                    onEdit = {
                                        editingPc = pc
                                        showAddEditDialog = true
                                    },
                                    onDelete = { pendingDeletePc = pc }
                                )
                            }
                        }

                        // Activity Log
                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.activityHistory,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    letterSpacing = 1.sp
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (logs.isNotEmpty()) {
                                        Text(
                                            text = "${strings.viewAllLogs} (${logs.size})",
                                            color = accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { showLogViewer = true }
                                        )
                                        Text(
                                            text = strings.clear,
                                            color = Color.Gray,
                                            fontSize = 11.sp,
                                            modifier = Modifier.clickable { appPrefs.clearLogs() }
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            MasterActivityLogCard(logs = logs.take(4))
                        }

                        item {
                            Spacer(modifier = Modifier.height(72.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddEditDialog) {
        AddEditMasterPcDialog(
            initialPc = editingPc,
            availableSlaves = activeSlaves,
            onSave = { pc ->
                appPrefs.upsertMasterPc(pc)
                WolMasterWidgetProvider.updateAllWidgets(context)
            },
            onDismiss = { showAddEditDialog = false }
        )
    }

    if (showScheduleDialog) {
        ScheduleDialog(
            masterPcs = masterPcs,
            schedules = schedules,
            onSaveSchedule = { s -> appPrefs.upsertWakeSchedule(s) },
            onDeleteSchedule = { id -> appPrefs.deleteWakeSchedule(id) },
            onDismiss = { showScheduleDialog = false }
        )
    }

    if (showQrSyncDialog) {
        QrSyncDialog(
            role = AppRole.MASTER,
            currentMqttConfig = mqttConfig,
            pcNames = masterPcs.map { it.name },
            onImportSyncData = { data -> viewModel.importQrSync(data) },
            onDismiss = { showQrSyncDialog = false }
        )
    }

    statsPc?.let { pc ->
        PcStatsDialog(
            pc = pc,
            onSendRemotePower = { action ->
                pendingPowerAction = pc to action
            },
            onDismiss = { statsPc = null }
        )
    }

    pendingDeletePc?.let { pc ->
        AlertDialog(
            onDismissRequest = { pendingDeletePc = null },
            title = { Text(strings.confirmDelete) },
            text = { Text("${strings.confirmDeletePcMsg} (${pc.name})") },
            confirmButton = {
                Button(
                    onClick = {
                        appPrefs.deleteMasterPc(pc.id)
                        WolMasterWidgetProvider.updateAllWidgets(context)
                        pendingDeletePc = null
                    }
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePc = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    pendingPowerAction?.let { (pc, action) ->
        val actionLabel = when (action) {
            RemotePowerAction.SHUTDOWN -> strings.shutdown
            RemotePowerAction.REBOOT -> strings.reboot
            RemotePowerAction.SLEEP -> strings.sleep
        }
        AlertDialog(
            onDismissRequest = { pendingPowerAction = null },
            title = { Text("$actionLabel • ${pc.name}") },
            text = { Text(strings.confirmPowerActionMsg) },
            confirmButton = {
                Button(
                    onClick = {
                        vibratePhone()
                        viewModel.sendRemotePower(pc, action)
                        pendingPowerAction = null
                    }
                ) {
                    Text(actionLabel.uppercase())
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerAction = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showLogViewer) {
        LogViewerDialog(
            logs = logs,
            onCopyAll = { copyLogsToClipboard() },
            onClearAll = { appPrefs.clearLogs() },
            onDismiss = { showLogViewer = false }
        )
    }
}

@Composable
private fun MasterHeader(
    connectionState: MqttConnectionState,
    brokerHost: String,
    keepScreenOn: Boolean,
    orientationMode: ScreenOrientationMode,
    isFullScreen: Boolean = false,
    isLandscape: Boolean = false,
    onToggleKeepScreenOn: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleFullScreen: () -> Unit = {},
    onOpenSchedule: () -> Unit,
    onOpenQrSync: () -> Unit,
    onReconnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val strings = LocalStrings.current
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Top row: Role Identity, MQTT status and prominent Settings button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = strings.masterRole,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.masterModeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onReconnect)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when (connectionState) {
                                    MqttConnectionState.CONNECTED -> StatusGreen
                                    MqttConnectionState.CONNECTING -> StatusYellow
                                    MqttConnectionState.DISCONNECTED -> Color.Gray
                                    MqttConnectionState.ERROR -> StatusRed
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (connectionState) {
                            MqttConnectionState.CONNECTED -> strings.mqttConnected
                            MqttConnectionState.CONNECTING -> strings.mqttConnecting
                            MqttConnectionState.DISCONNECTED -> strings.mqttDisconnected
                            MqttConnectionState.ERROR -> strings.mqttError
                        },
                        fontSize = 11.sp,
                        color = Color.LightGray
                    )


                }
            }

            // Top action buttons: Settings (ALWAYS VISIBLE & PROMINENT) + More Menu
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button")
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = strings.settings,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.testTag("master_more_options")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = strings.moreOptions,
                            tint = Color.LightGray
                        )
                    }

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.schedules) },
                            leadingIcon = { Icon(Icons.Default.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = {
                                showMoreMenu = false
                                onOpenSchedule()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.qrSync) },
                            leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onOpenQrSync()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (keepScreenOn) strings.screenAlwaysOnActive else strings.screenAlwaysOn) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.LightMode,
                                    contentDescription = null,
                                    tint = if (keepScreenOn) MaterialTheme.colorScheme.primary else Color.Gray
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                onToggleKeepScreenOn()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("${strings.screenOrientation}: ${orientationMode.name}") },
                            leadingIcon = { Icon(Icons.Default.ScreenRotation, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onToggleOrientation()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isFullScreen) strings.fullScreenActive else strings.fullScreen) },
                            leadingIcon = { Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = if (isFullScreen) MaterialTheme.colorScheme.primary else Color.LightGray) },
                            onClick = {
                                showMoreMenu = false
                                onToggleFullScreen()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.guide) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onOpenGuide()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineStatusBadge(
    isOnline: Boolean?,
    isChecking: Boolean
) {
    val strings = LocalStrings.current
    val (color, text) = when {
        isChecking -> Pair(StatusYellow, strings.checkingUpper)
        isOnline == true -> Pair(StatusGreen, strings.onlineUpper)
        isOnline == false -> Pair(StatusRed, strings.offlineUpper)
        else -> Pair(Color.Gray, strings.uncertainUpper)
    }

    Surface(
        shape = RoundedCornerShape(5.dp),
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(0.8.dp, color.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(3.5.dp))
            Text(text = text, color = color, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MasterWakeHeroCard(
    targetPc: MasterPc?,
    isTriggering: Boolean,
    isConnected: Boolean,
    isCheckingStatus: Boolean,
    onWakeClick: () -> Unit,
    onCheckStatusClick: () -> Unit,
    onViewStats: () -> Unit,
    onAddPc: () -> Unit,
    onCreateShortcut: () -> Unit
) {
    val strings = LocalStrings.current
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val isOnline = targetPc?.isOnline
    val haloColor = when {
        targetPc == null -> accent
        isTriggering || targetPc.isChecking -> StatusYellow
        isOnline == true -> StatusGreen
        isOnline == false -> StatusRed
        else -> accent
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isConnected && targetPc != null) 1.05f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.2.dp, haloColor.copy(alpha = if (isConnected) 0.5f else 0.2f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = null,
                        tint = haloColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = targetPc?.name ?: strings.noPcSelected,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                if (targetPc != null) {
                    OnlineStatusBadge(isOnline = targetPc.isOnline, isChecking = targetPc.isChecking || isCheckingStatus)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (targetPc != null) {
                // Compact Tactile Power Button
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .scale(if (isTriggering) 0.92f else pulseScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    haloColor.copy(alpha = if (isTriggering) 0.5f else 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                        .clickable(onClick = onWakeClick)
                        .testTag("hero_wake_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        color = if (isTriggering) haloColor else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = 2.dp,
                            color = if (isConnected) haloColor else Color.Gray
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = strings.wakePc,
                                tint = if (isTriggering) onAccent else if (isConnected) haloColor else Color.Gray,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isTriggering) strings.waking else "${strings.wakeCommandPrefix} ${targetPc.name.uppercase()}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = if (isConnected) haloColor else Color.Gray
                )

                // Boot duration badge
                if (targetPc.lastBootDurationSeconds != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable { onViewStats() }
                    ) {
                        Text(
                            text = "⏱ ${strings.bootShortPrefix} ${targetPc.lastBootDurationSeconds}s • ${strings.viewHistoryShort}",
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action Row: Quick Check Status, Stats, and Shortcut Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onCheckStatusClick,
                        enabled = !isCheckingStatus,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(32.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.LightGray)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isCheckingStatus) strings.checking else strings.verify,
                            fontSize = 11.sp,
                            color = Color.LightGray
                        )
                    }

                    OutlinedButton(
                        onClick = onViewStats,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(0.9f).height(32.dp).testTag("view_stats_button")
                    ) {
                        Icon(imageVector = Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(12.dp), tint = accent)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(strings.history, fontSize = 11.sp, color = accent)
                    }

                    OutlinedButton(
                        onClick = onCreateShortcut,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(0.9f).height(32.dp).testTag("hero_create_shortcut_btn")
                    ) {
                        Icon(imageVector = Icons.Default.AddHome, contentDescription = null, modifier = Modifier.size(12.dp), tint = accent)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(strings.shortcut, fontSize = 11.sp, color = accent)
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.noPcsHeroHint,
                    fontSize = 11.sp,
                    color = Color.LightGray,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onAddPc,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier.height(34.dp).testTag("hero_add_first_pc_btn")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp), tint = onAccent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.addComputerButton, color = onAccent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun TextButtonWithIcon(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = text, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MasterFeedbackCard(
    lastSentMessage: String?,
    slaveAck: String?,
    isError: Boolean,
    onClear: () -> Unit
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isError) StatusRed.copy(alpha = 0.6f) else StatusGreen.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isError) StatusRed else StatusGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isError) strings.slaveWarningTitle else strings.realtimeResponseTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Text(strings.clear, fontSize = 11.sp, color = Color.Gray, modifier = Modifier.clickable(onClick = onClear))
            }

            if (lastSentMessage != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "▶ Master: $lastSentMessage", fontSize = 11.sp, color = Color.LightGray)
            }

            if (slaveAck != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "◀ Slave: $slaveAck",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isError) StatusRed else StatusGreen
                )
            }
        }
    }
}

@Composable
private fun MasterPcListItem(
    pc: MasterPc,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onWake: () -> Unit,
    onViewStats: () -> Unit,
    onShortcut: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (isSelected) accent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = null,
                        tint = if (isSelected) accent else Color.LightGray,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pc.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    OnlineStatusBadge(isOnline = pc.isOnline, isChecking = pc.isChecking)
                }

                Spacer(modifier = Modifier.height(1.dp))

                val subText = when {
                    pc.isChecking -> strings.checkingRealStatus
                    pc.isOnline == true -> {
                        val bootStr = if (pc.lastBootDurationSeconds != null) " • ${strings.bootShortPrefix} ${pc.lastBootDurationSeconds}s" else ""
                        "${strings.online} (${pc.responseTimeMs ?: 0}ms)$bootStr"
                    }
                    pc.isOnline == false -> strings.offlineOnLan
                    else -> strings.tapToSelect
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (pc.isOnline == true) StatusGreen else Color.Gray,
                    fontSize = 10.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onShortcut,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddHome,
                        contentDescription = strings.createShortcutDesc,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = onViewStats,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Assessment,
                        contentDescription = strings.stats,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = strings.edit,
                        tint = Color.LightGray,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = strings.delete,
                        tint = Color.Gray,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Button(
                    onClick = onWake,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(strings.wakeShort, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun MasterActivityLogCard(logs: List<com.example.model.LogEntry>) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (logs.isEmpty()) {
                Text(
                    text = strings.noLogsYet,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            } else {
                logs.forEach { entry ->
                    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp))
                    val color = when (entry.level) {
                        LogLevel.SUCCESS -> StatusGreen
                        LogLevel.ERROR -> StatusRed
                        LogLevel.WARN -> StatusYellow
                        LogLevel.INFO -> Color.LightGray
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(text = "[$timeStr]", color = Color.Gray, fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "[${entry.source}] ${entry.message}",
                            color = color,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
