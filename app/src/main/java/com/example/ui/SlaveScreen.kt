package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddHome
import com.example.util.ShortcutHelper
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import android.content.Intent
import android.provider.Settings as AndroidSettings
import com.example.model.AppRole
import com.example.model.DiscoveredDevice
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.viewmodel.SlaveViewModel
import com.example.util.LocalStrings
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppPreferences
import com.example.model.LogLevel
import com.example.model.MqttConfig
import com.example.model.MqttConnectionState
import com.example.model.ScreenOrientationMode
import com.example.model.SlavePc
import com.example.model.VolumeShortcutConfig
import com.example.mqtt.MqttManager
import com.example.service.WolSlaveService
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.StatusYellow
import com.example.util.NetworkUtils
import com.example.util.WakeOnLan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SlaveScreen(
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SlaveViewModel = viewModel()
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val appPrefs = viewModel.appPrefs
    val mqttConfig by viewModel.mqttConfig.collectAsState()
    val slavePcs by viewModel.slavePcs.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val isServiceRunning by viewModel.isServiceRunning.collectAsState()
    val effectiveConnectionState by viewModel.serviceConnectionState.collectAsState()
    val keepScreenOn by viewModel.keepScreenOn.collectAsState()
    val orientationMode by viewModel.orientationMode.collectAsState()
    val timingConfig by viewModel.timingConfig.collectAsState()
    val isFullScreen by viewModel.isFullScreen.collectAsState()
    val volumeShortcutConfig by viewModel.volumeShortcutConfig.collectAsState()
    val testingPcId by viewModel.testingPcId.collectAsState()
    val checkingPcId by viewModel.checkingPcId.collectAsState()
    val localTestMessage by viewModel.localTestMessage.collectAsState()

    var showAddEditDialog by remember { mutableStateOf(false) }
    var showNetworkScanner by remember { mutableStateOf(false) }
    var showQrSyncDialog by remember { mutableStateOf(false) }
    var showLogViewer by remember { mutableStateOf(false) }
    var pendingDeletePc by remember { mutableStateOf<SlavePc?>(null) }
    var editingPc by remember { mutableStateOf<SlavePc?>(null) }
    var wifiStatus by remember { mutableStateOf(NetworkUtils.getWifiStatus(context)) }

    // Auto-start Slave background service when entering SlaveScreen
    LaunchedEffect(Unit) {
        if (!isServiceRunning) {
            WolSlaveService.start(context)
        }
    }

    // Periodically update Wi-Fi info
    LaunchedEffect(Unit) {
        while (true) {
            wifiStatus = NetworkUtils.getWifiStatus(context)
            delay(10000)
        }
    }

    fun copyLogsToClipboard() {
        val text = logs.joinToString("\n") { entry ->
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp))
            "[$time] [${entry.source}] ${entry.message}"
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("MQTT WoL Logs", text))
        Toast.makeText(context, strings.logsCopiedToast, Toast.LENGTH_SHORT).show()
    }

    fun testLocalMagicPacket(pc: SlavePc) = viewModel.testLocalMagicPacket(pc)

    fun checkSinglePcOnline(pc: SlavePc) = viewModel.checkSinglePcOnline(pc) { toastMsg ->
        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
    }

    fun testAllSlavePcs() = viewModel.testAllSlavePcs()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("slave_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (!isLandscape) {
                FloatingActionButton(
                    onClick = {
                        editingPc = null
                        showAddEditDialog = true
                    },
                    containerColor = StatusGreen,
                    contentColor = Color(0xFF003314),
                    shape = CircleShape,
                    modifier = Modifier.testTag("add_slave_pc_fab")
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
            val isWidescreen = (maxWidth > maxHeight) || isLandscape

            Column(modifier = Modifier.fillMaxSize()) {
                SlaveHeader(
                    isServiceRunning = isServiceRunning,
                    connectionState = effectiveConnectionState,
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
                    onOpenQrSync = { showQrSyncDialog = true },
                    onOpenSettings = onOpenSettings,
                    onOpenGuide = onOpenGuide
                )

                if (isWidescreen) {
                    // =========================================================================
                    // LANDSCAPE THREE-COLUMN WIDESCREEN COCKPIT
                    // =========================================================================
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // -------------------------------------------------------------
                        // PANE 1 (Left, 270dp): Slave PCs List + Scanner & Add PC
                        // -------------------------------------------------------------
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
                                    text = "${strings.slavePcsShortSection} (${slavePcs.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusGreen,
                                    letterSpacing = 1.sp
                                )
                                OutlinedButton(
                                    onClick = { showNetworkScanner = true },
                                    modifier = Modifier
                                        .height(28.dp)
                                        .testTag("landscape_scan_network_btn"),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeviceHub,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = StatusGreen
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.scanShort, fontSize = 10.sp, color = StatusGreen)
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            if (slavePcs.isEmpty()) {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Computer,
                                            contentDescription = null,
                                            tint = Color.Gray,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = strings.noPcSelected,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = strings.noPcsSlaveHint,
                                            fontSize = 10.sp,
                                            color = Color.Gray,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(slavePcs, key = { it.id }) { pc ->
                                        SlavePcCard(
                                            pc = pc,
                                            isTesting = testingPcId == pc.id,
                                            isChecking = checkingPcId == pc.id,
                                            volumeShortcutConfig = volumeShortcutConfig,
                                            onToggleVolumeTarget = { appPrefs.toggleVolumeShortcutPc(pc.id) },
                                            onTestLocal = { testLocalMagicPacket(pc) },
                                            onCheckOnline = { checkSinglePcOnline(pc) },
                                            onEdit = {
                                                editingPc = pc
                                                showAddEditDialog = true
                                            },
                                            onDelete = { pendingDeletePc = pc }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Button(
                                onClick = {
                                    editingPc = null
                                    showAddEditDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("landscape_add_pc_btn"),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StatusGreen.copy(alpha = 0.2f),
                                    contentColor = StatusGreen
                                ),
                                border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(vertical = 0.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addPcShort, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // -------------------------------------------------------------
                        // PANE 2 (Center, weight 1.15f): Telemetry, Service & MQTT Card
                        // -------------------------------------------------------------
                        Column(
                            modifier = Modifier
                                .weight(1.15f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SlaveFeedbackMessageCard(
                                message = localTestMessage,
                                onClear = { viewModel.clearMessage() }
                            )

                            WifiStatusCard(
                                wifiStatus = wifiStatus,
                                onRefresh = { wifiStatus = NetworkUtils.getWifiStatus(context) }
                            )

                            // Slave Station Channel & Telemetry Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = strings.slaveMqttChannel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StatusGreen
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (effectiveConnectionState == MqttConnectionState.CONNECTED) StatusGreen.copy(alpha = 0.2f) else Color.Gray.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = if (effectiveConnectionState == MqttConnectionState.CONNECTED) strings.onlineUpper else strings.offlineUpper,
                                                color = if (effectiveConnectionState == MqttConnectionState.CONNECTED) StatusGreen else Color.LightGray,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(strings.cmdTopicListenLabel, fontSize = 10.sp, color = Color.Gray)
                                            Text(
                                                text = mqttConfig.commandTopic,
                                                fontSize = 11.sp,
                                                color = Color.White,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(strings.statusTopicAckLabel, fontSize = 10.sp, color = Color.Gray)
                                            Text(
                                                text = mqttConfig.statusTopic,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Heartbeat: ${timingConfig.intervalSeconds}s",
                                            fontSize = 10.sp,
                                            color = Color.LightGray
                                        )
                                        Text(
                                            text = if (isServiceRunning) strings.bgActiveShort else strings.stoppedShort,
                                            fontSize = 10.sp,
                                            color = if (isServiceRunning) StatusGreen else StatusRed,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            VolumeShortcutCard(
                                config = volumeShortcutConfig,
                                slavePcs = slavePcs,
                                onConfigChange = { appPrefs.saveVolumeShortcutConfig(it) },
                                compact = true
                            )

                            if (slavePcs.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { testAllSlavePcs() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .testTag("landscape_test_all_wol_btn"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f)),
                                    contentPadding = PaddingValues(vertical = 0.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PowerSettingsNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = StatusGreen
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.testWolAllPcs, fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // -------------------------------------------------------------
                        // PANE 3 (Right, weight 1.0f): Full-Height Live Event Console
                        // -------------------------------------------------------------
                        Column(
                            modifier = Modifier
                                .weight(1.0f)
                                .fillMaxHeight()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(strings.slaveConsoleTitle, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = StatusGreen.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "${logs.take(5).size}",
                                            fontSize = 9.sp,
                                            color = StatusGreen,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = strings.viewAllLogs,
                                        fontSize = 10.sp,
                                        color = StatusGreen,
                                        modifier = Modifier.clickable { showLogViewer = true }.padding(end = 6.dp)
                                    )
                                    IconButton(
                                        onClick = { copyLogsToClipboard() },
                                        modifier = Modifier
                                            .size(26.dp)
                                            .testTag("copy_logs_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = strings.copyLogsDesc,
                                            tint = Color.LightGray,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { appPrefs.clearLogs() },
                                        modifier = Modifier
                                            .size(26.dp)
                                            .testTag("clear_logs_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = strings.clearLogsDesc,
                                            tint = Color.Gray,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Box(modifier = Modifier.fillMaxSize()) {
                                TerminalLogCard(logs = logs.take(5), modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                            }
                        }
                    }
                } else {
                    // ==========================================
                    // PORTRAIT DASHBOARD
                    // ==========================================
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Wi-Fi Status Banner
                        item {
                            WifiStatusCard(
                                wifiStatus = wifiStatus,
                                onRefresh = { wifiStatus = NetworkUtils.getWifiStatus(context) }
                            )
                        }

                        // Live Feedback & Message Card (Magic Packet...)
                        item {
                            SlaveFeedbackMessageCard(
                                message = localTestMessage,
                                onClear = { viewModel.clearMessage() }
                            )
                        }

                        // Timing info card
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(imageVector = Icons.Default.Sync, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "${strings.pcCheckStatusPrefix} ${if (timingConfig.isAutoCheckEnabled) "${strings.everyPrefix} ${timingConfig.intervalSeconds}s ${strings.sendsUpdatesToMasterSuffix}" else strings.manualMode}",
                                        fontSize = 11.sp,
                                        color = Color(0xFFE8F5E9)
                                    )
                                }
                            }
                        }

                        // Volume button shortcut configuration (Screen Off & Locked -> WoL + Open App)
                        item {
                            VolumeShortcutCard(
                                config = volumeShortcutConfig,
                                slavePcs = slavePcs,
                                onConfigChange = { appPrefs.saveVolumeShortcutConfig(it) }
                            )
                        }

                        // Section Header: Configured PCs on Slave & ARP Scanner Button
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.slavePcsSection} (${slavePcs.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusGreen,
                                    letterSpacing = 1.sp
                                )
                                OutlinedButton(
                                    onClick = { showNetworkScanner = true },
                                    modifier = Modifier.height(32.dp).testTag("open_network_scanner_button"),
                                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f))
                                ) {
                                    Icon(Icons.Default.DeviceHub, contentDescription = null, modifier = Modifier.size(14.dp), tint = StatusGreen)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.scanNetwork, fontSize = 11.sp, color = StatusGreen)
                                }
                            }
                        }



                        // List of PCs configured on Slave
                        if (slavePcs.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(strings.noPcsSlave, color = Color.LightGray)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = {
                                                editingPc = null
                                                showAddEditDialog = true
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen, contentColor = Color(0xFF003314))
                                        ) {
                                            Text(strings.registerPcOnSlave)
                                        }
                                    }
                                }
                            }
                        } else {
                            items(slavePcs, key = { it.id }) { pc ->
                                SlavePcCard(
                                    pc = pc,
                                    isTesting = testingPcId == pc.id,
                                    isChecking = checkingPcId == pc.id,
                                    volumeShortcutConfig = volumeShortcutConfig,
                                    onToggleVolumeTarget = { appPrefs.toggleVolumeShortcutPc(pc.id) },
                                    onTestLocal = { testLocalMagicPacket(pc) },
                                    onCheckOnline = { checkSinglePcOnline(pc) },
                                    onEdit = {
                                        editingPc = pc
                                        showAddEditDialog = true
                                    },
                                    onDelete = { pendingDeletePc = pc }
                                )
                            }
                        }

                        // Live Activity Terminal Header
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.liveTerminal,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusGreen,
                                    letterSpacing = 1.sp
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (logs.isNotEmpty()) {
                                        Text(
                                            text = "${strings.viewAllLogs} (${logs.size})",
                                            fontSize = 11.sp,
                                            color = StatusGreen,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { showLogViewer = true }
                                        )
                                    }
                                    IconButton(onClick = { copyLogsToClipboard() }, modifier = Modifier.size(28.dp)) {
                                        Icon(imageVector = Icons.Default.ContentCopy, contentDescription = strings.copy, tint = Color.LightGray, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { appPrefs.clearLogs() }, modifier = Modifier.size(28.dp)) {
                                        Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = strings.clear, tint = Color.Gray, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        item {
                            TerminalLogCard(logs = logs.take(5))
                        }

                        item {
                            Spacer(modifier = Modifier.height(32.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddEditDialog) {
        AddEditSlavePcDialog(
            initialPc = editingPc,
            onSave = { pc ->
                appPrefs.upsertSlavePc(pc)
            },
            onDismiss = { showAddEditDialog = false }
        )
    }

    if (showNetworkScanner) {
        NetworkScannerDialog(
            existingSlavePcs = slavePcs,
            onDeviceSelected = { dev ->
                val suggestedName = if (dev.hostname.isNotBlank()) dev.hostname else "PC-${dev.ip.substringAfterLast('.')}"
                editingPc = SlavePc(
                    name = suggestedName,
                    macAddress = dev.mac.ifBlank { "00:11:22:33:44:55" },
                    ipAddress = dev.ip,
                    broadcastIp = wifiStatus.broadcastAddress.ifBlank { "255.255.255.255" }
                )
                showAddEditDialog = true
            },
            onDismiss = { showNetworkScanner = false }
        )
    }

    if (showQrSyncDialog) {
        QrSyncDialog(
            role = AppRole.SLAVE,
            currentMqttConfig = mqttConfig,
            pcNames = slavePcs.map { it.name },
            slavePcs = slavePcs,
            onImportSyncData = { data -> viewModel.importQrSync(data) },
            onDismiss = { showQrSyncDialog = false }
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
                        appPrefs.deleteSlavePc(pc.id)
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
private fun SlaveHeader(
    isServiceRunning: Boolean,
    connectionState: MqttConnectionState,
    brokerHost: String,
    keepScreenOn: Boolean,
    orientationMode: ScreenOrientationMode,
    isFullScreen: Boolean = false,
    isLandscape: Boolean = false,
    onToggleKeepScreenOn: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleFullScreen: () -> Unit = {},
    onOpenQrSync: () -> Unit,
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
        // Top row: Role Identity, Service status and prominent Settings button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusGreen.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = strings.slaveRole,
                            color = StatusGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.slaveModeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isServiceRunning) StatusGreen else StatusYellow)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isServiceRunning) strings.serviceActive else strings.serviceStopped,
                        fontSize = 11.sp,
                        color = Color.LightGray
                    )
                }
            }

            // Top action buttons: Settings (ALWAYS VISIBLE & PROMINENT) + More Menu
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("slave_settings_button")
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
                        modifier = Modifier.testTag("slave_more_options")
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
                            text = { Text(strings.qrSync) },
                            leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, tint = StatusGreen) },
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
                                    tint = if (keepScreenOn) StatusGreen else Color.Gray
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
                            leadingIcon = { Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = if (isFullScreen) StatusGreen else Color.LightGray) },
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

        if (!isLandscape) {
            Spacer(modifier = Modifier.height(8.dp))

            // Quick Actions Horizontal Bar: Direct 1-tap access with test tags intact
            Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onOpenQrSync,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.testTag("slave_qr_sync_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode,
                        contentDescription = strings.qrSync,
                        tint = StatusGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = strings.qrSync, fontSize = 12.sp, color = Color.White)
                }
            }

            Surface(
                onClick = onToggleKeepScreenOn,
                shape = RoundedCornerShape(8.dp),
                color = if (keepScreenOn) StatusGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (keepScreenOn) StatusGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.testTag("slave_toggle_screen_on")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LightMode,
                        contentDescription = strings.screenAlwaysOn,
                        tint = if (keepScreenOn) StatusGreen else Color.Gray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (keepScreenOn) strings.screenOnShort else strings.screenAutoShort,
                        fontSize = 12.sp,
                        color = if (keepScreenOn) StatusGreen else Color.LightGray
                    )
                }
            }

            Surface(
                onClick = onToggleOrientation,
                shape = RoundedCornerShape(8.dp),
                color = if (orientationMode != ScreenOrientationMode.AUTO) StatusGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (orientationMode != ScreenOrientationMode.AUTO) StatusGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.testTag("slave_toggle_orientation")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenRotation,
                        contentDescription = strings.screenOrientation,
                        tint = if (orientationMode != ScreenOrientationMode.AUTO) StatusGreen else Color.LightGray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (orientationMode) {
                            ScreenOrientationMode.AUTO -> strings.orientationAuto
                            ScreenOrientationMode.PORTRAIT -> strings.orientationPortrait
                            ScreenOrientationMode.LANDSCAPE -> strings.orientationLandscape
                        },
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }

            Surface(
                onClick = onToggleFullScreen,
                shape = RoundedCornerShape(8.dp),
                color = if (isFullScreen) StatusGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (isFullScreen) StatusGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.testTag("slave_toggle_fullscreen")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenRotation,
                        contentDescription = strings.fullScreen,
                        tint = if (isFullScreen) StatusGreen else Color.LightGray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isFullScreen) strings.fullScreenOnShort else strings.fullScreenShort,
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }

            Surface(
                onClick = onOpenGuide,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.testTag("slave_guide_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = strings.guide,
                        tint = Color.LightGray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = strings.guide, fontSize = 12.sp, color = Color.White)
                }
            }
        }
        }
    }
}

@Composable
private fun WifiStatusCard(
    wifiStatus: NetworkUtils.WifiStatus,
    onRefresh: () -> Unit
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (wifiStatus.isConnected) MaterialTheme.colorScheme.surfaceVariant else StatusRed.copy(alpha = 0.15f)
        ),
        border = BorderStroke(
            1.dp,
            if (wifiStatus.isConnected) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f) else StatusRed.copy(alpha = 0.6f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (wifiStatus.isConnected) Icons.Default.Wifi else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (wifiStatus.isConnected) StatusGreen else StatusRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (wifiStatus.isConnected) strings.wifiConnectedTitle else strings.wifiDisconnectedWarning,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }

                IconButton(onClick = onRefresh, modifier = Modifier.size(26.dp)) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = strings.refreshWifiDesc, tint = Color.LightGray, modifier = Modifier.size(16.dp))
                }
            }

            if (wifiStatus.isConnected) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(strings.phoneLocalIpLabel, fontSize = 10.sp, color = Color.Gray)
                        Text(wifiStatus.ipAddress, fontSize = 12.sp, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${strings.broadcastIp}:", fontSize = 10.sp, color = Color.Gray)
                        Text(wifiStatus.broadcastAddress, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlaveFeedbackMessageCard(
    message: String?,
    onClear: () -> Unit
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (message != null) {
                if (message.contains("Falha") || message.contains("inválido") || message.contains("não encontrado") || message.contains("Aviso") || message.contains("Error", ignoreCase = true) || message.contains("Failed", ignoreCase = true))
                    StatusRed.copy(alpha = 0.5f)
                else
                    StatusGreen.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (message != null) Icons.Default.Bolt else Icons.Default.DeviceHub,
                    contentDescription = null,
                    tint = if (message != null) {
                        if (message.contains("Falha") || message.contains("inválido") || message.contains("não encontrado") || message.contains("Aviso") || message.contains("Error", ignoreCase = true) || message.contains("Failed", ignoreCase = true))
                            StatusRed
                        else
                            StatusGreen
                    } else {
                        Color.Gray
                    },
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (message != null) strings.wolEventsTitle else strings.slaveChannelStatusTitle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (message != null) StatusGreen else Color.LightGray,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = message ?: strings.waitingMasterCommands,
                        fontSize = 12.sp,
                        fontWeight = if (message != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (message != null) Color.White else Color.Gray,
                        maxLines = 2
                    )
                }
            }

            if (message != null) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onClear,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp),
                    border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.6f))
                ) {
                    Text(strings.clear, fontSize = 11.sp, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SlavePcCard(
    pc: SlavePc,
    isTesting: Boolean,
    isChecking: Boolean,
    volumeShortcutConfig: VolumeShortcutConfig = VolumeShortcutConfig(),
    onToggleVolumeTarget: () -> Unit = {},
    onTestLocal: () -> Unit,
    onCheckOnline: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val accent = MaterialTheme.colorScheme.primary
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Computer, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = pc.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Live Status Badge
                    SlaveStatusBadge(isOnline = pc.isOnline, isChecking = isChecking)
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            ShortcutHelper.createPcWakeShortcut(context, pc.name, pc.id)
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(imageVector = Icons.Default.AddHome, contentDescription = strings.createShortcutDesc, tint = StatusGreen, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = strings.editPc, tint = Color.LightGray, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = strings.deletePc, tint = Color.Gray, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("${strings.macAddress}:", fontSize = 10.sp, color = Color.Gray)
                    Text(pc.macAddress, fontSize = 12.sp, color = StatusGreen, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(strings.probeIpLabel, fontSize = 10.sp, color = Color.Gray)
                    Text(pc.ipAddress, fontSize = 12.sp, color = Color.LightGray, fontFamily = FontFamily.Monospace)
                }
            }

            if (!pc.launchPackageOnWake.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Launch,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${strings.autoOpenOnWakePrefix} ${pc.launchAppName ?: pc.launchPackageOnWake}",
                        fontSize = 11.sp,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (volumeShortcutConfig.enabled) {
                val isVolTarget = pc.id in volumeShortcutConfig.selectedPcIds
                val btnLabel = volumeShortcutConfig.triggerButton.localizedLabel(strings)
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleVolumeTarget() }
                        .testTag("pc_volume_toggle_${pc.name}"),
                    shape = RoundedCornerShape(8.dp),
                    color = if (isVolTarget) StatusGreen.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(
                        1.dp,
                        if (isVolTarget) StatusGreen.copy(alpha = 0.55f) else Color.Gray.copy(alpha = 0.3f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = if (isVolTarget) StatusGreen else Color.Gray,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isVolTarget)
                                    "${strings.selectedForVolumePrefix} $btnLabel ${strings.screenOffTag}"
                                else
                                    "${strings.tapToIncludeVolumePrefix} $btnLabel",
                                fontSize = 10.sp,
                                color = if (isVolTarget) StatusGreen else Color.LightGray,
                                fontWeight = if (isVolTarget) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        if (isVolTarget) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusGreen,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCheckOnline,
                    enabled = !isChecking,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isChecking) strings.checking else strings.probeIpButton, fontSize = 11.sp)
                }

                Button(
                    onClick = onTestLocal,
                    enabled = !isTesting,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(38.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusGreen.copy(alpha = 0.2f),
                        contentColor = StatusGreen
                    ),
                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f))
                ) {
                    Icon(imageVector = Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isTesting) strings.firingEllipsis else strings.testWolButton, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SlaveStatusBadge(isOnline: Boolean?, isChecking: Boolean) {
    val strings = LocalStrings.current
    val (color, text) = when {
        isChecking -> Pair(StatusYellow, strings.checkingUpper)
        isOnline == true -> Pair(StatusGreen, strings.onlineUpper)
        isOnline == false -> Pair(StatusRed, strings.offlineUpper)
        else -> Pair(Color.Gray, strings.uncertainUpper)
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = text, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TerminalLogCard(
    logs: List<com.example.model.LogEntry>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("terminal_log_card"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF040814)),
        border = BorderStroke(1.dp, Color(0xFF1B2A4A))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            val displayLogs = logs.take(5)
            val strings = LocalStrings.current
            if (displayLogs.isEmpty()) {
                Text(
                    text = strings.waitingMqttOrders,
                    color = Color.DarkGray,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                displayLogs.forEach { entry ->
                    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp))
                    val color = when (entry.level) {
                        LogLevel.SUCCESS -> StatusGreen
                        LogLevel.ERROR -> StatusRed
                        LogLevel.WARN -> StatusYellow
                        LogLevel.INFO -> Color(0xFF80D8FF)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.5.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = timeStr,
                            color = Color(0xFF546E7A),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "[${entry.source}]",
                            color = Color(0xFF90A4AE),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = entry.message,
                            color = color,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
