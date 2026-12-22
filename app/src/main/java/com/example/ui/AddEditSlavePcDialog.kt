package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.example.model.InstalledAppInfo
import com.example.util.NetworkUtils
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.SlavePc
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.util.LocalStrings
import com.example.util.WakeOnLan
import java.util.UUID

@Composable
fun AddEditSlavePcDialog(
    initialPc: SlavePc?,
    onSave: (SlavePc) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf(initialPc?.name ?: "") }
    var rawMac by remember { mutableStateOf(initialPc?.macAddress ?: "") }
    var ipAddress by remember { mutableStateOf(initialPc?.ipAddress ?: "192.168.1.100") }
    var broadcastIp by remember { mutableStateOf(initialPc?.broadcastIp ?: "255.255.255.255") }
    var port by remember { mutableStateOf((initialPc?.port ?: 9).toString()) }
    var checkPort by remember { mutableStateOf((initialPc?.checkPort ?: 0).toString()) }
    var remotePowerBaseUrl by remember { mutableStateOf(initialPc?.remotePowerBaseUrl ?: "") }
    var remotePowerToken by remember { mutableStateOf(initialPc?.remotePowerToken ?: "") }
    var launchPackage by remember { mutableStateOf(initialPc?.launchPackageOnWake) }
    var launchAppName by remember { mutableStateOf(initialPc?.launchAppName) }
    var showAppSelectorDialog by remember { mutableStateOf(false) }

    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.92f)
                    .padding(vertical = 12.dp)
                    .testTag("add_edit_slave_pc_dialog"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(scrollState)
                ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = StatusGreen,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (initialPc == null) strings.configurePcSlaveTitle else strings.editPcSlaveTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_add_slave_pc_button")
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = Color.LightGray)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Explanatory note
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = StatusGreen.copy(alpha = 0.1f)),
                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = StatusGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.slavePcInfoNote,
                            fontSize = 11.sp,
                            color = Color(0xFFE8F5E9),
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.exactPcNameLabel) },
                    placeholder = { Text(strings.slavePcNamePlaceholder) },
                    singleLine = true,
                    supportingText = {
                        Text(strings.mustMatchSlaveName, color = Color.Gray, fontSize = 11.sp)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_slave_pc_name"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusGreen,
                        focusedLabelColor = StatusGreen
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = rawMac,
                    onValueChange = {
                        rawMac = it
                        errorMsg = null
                    },
                    label = { Text(strings.nicMacAddressLabel) },
                    placeholder = { Text("00:11:22:33:44:55") },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = {
                        if (errorMsg != null) {
                            Text(text = errorMsg!!, color = StatusRed, fontSize = 11.sp)
                        } else {
                            Text(strings.macHexHint, color = Color.Gray, fontSize = 11.sp)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_slave_pc_mac"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusGreen,
                        focusedLabelColor = StatusGreen
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { rawMac = WakeOnLan.cleanMacAddress(rawMac) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.formatMacBtn, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { rawMac = "00:11:22:33:44:55" },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.exampleBtn, fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // IP Local do PC para verificação de status
                OutlinedTextField(
                    value = ipAddress,
                    onValueChange = { ipAddress = it },
                    label = { Text(strings.localPcIpLabel) },
                    placeholder = { Text("192.168.1.100") },
                    singleLine = true,
                    supportingText = {
                        Text(strings.localPcIpHint, color = Color.Gray, fontSize = 11.sp)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_slave_pc_ip"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusGreen,
                        focusedLabelColor = StatusGreen
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = broadcastIp,
                        onValueChange = { broadcastIp = it },
                        label = { Text(strings.wolBroadcastLabel) },
                        placeholder = { Text("255.255.255.255") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("input_slave_pc_broadcast"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StatusGreen,
                            focusedLabelColor = StatusGreen
                        )
                    )

                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it },
                        label = { Text(strings.wolPortShortLabel) },
                        placeholder = { Text("9") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_slave_pc_port"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StatusGreen,
                            focusedLabelColor = StatusGreen
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = checkPort,
                    onValueChange = { checkPort = it },
                    label = { Text(strings.checkPort) },
                    placeholder = { Text("0") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusGreen,
                        focusedLabelColor = StatusGreen
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Optional Remote Power Control HTTP Webhook (Shutdown / Reboot / Sleep)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = strings.remotePowerSection,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.remotePowerDesc,
                            fontSize = 10.sp,
                            color = Color.LightGray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = remotePowerBaseUrl,
                            onValueChange = { remotePowerBaseUrl = it },
                            label = { Text(strings.remotePowerUrlLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StatusGreen,
                                focusedLabelColor = StatusGreen
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = remotePowerToken,
                            onValueChange = { remotePowerToken = it },
                            label = { Text(strings.bearerTokenOptionalLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StatusGreen,
                                focusedLabelColor = StatusGreen
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Auto-launch App on transition to Online after Magic Packet
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Launch,
                                contentDescription = null,
                                tint = StatusGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.autoLaunchTitle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = strings.autoLaunchDesc,
                            fontSize = 10.sp,
                            color = Color.LightGray,
                            lineHeight = 14.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { showAppSelectorDialog = true }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (!launchPackage.isNullOrBlank()) (launchAppName ?: launchPackage!!) else strings.noneNoLaunch,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!launchPackage.isNullOrBlank()) StatusGreen else Color.LightGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!launchPackage.isNullOrBlank()) {
                                    Text(
                                        text = launchPackage!!,
                                        fontSize = 10.sp,
                                        color = Color.Gray,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!launchPackage.isNullOrBlank()) {
                                    IconButton(
                                        onClick = {
                                            launchPackage = null
                                            launchAppName = null
                                        },
                                        modifier = Modifier.size(28.dp).testTag("clear_auto_launch_app_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = strings.removeAppDesc,
                                            tint = Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }

                                OutlinedButton(
                                    onClick = { showAppSelectorDialog = true },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp).testTag("choose_auto_launch_app_btn"),
                                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = if (launchPackage.isNullOrBlank()) strings.chooseAppBtn else strings.changeBtn,
                                        fontSize = 11.sp,
                                        color = StatusGreen
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            errorMsg = strings.enterPcNameError
                            return@Button
                        }
                        val cleanedMac = WakeOnLan.cleanMacAddress(rawMac)
                        if (!WakeOnLan.isValidMacAddress(cleanedMac)) {
                            errorMsg = strings.invalidMacError
                            return@Button
                        }

                        val pc = SlavePc(
                            id = initialPc?.id ?: UUID.randomUUID().toString(),
                            name = name.trim(),
                            macAddress = cleanedMac,
                            broadcastIp = broadcastIp.trim().ifEmpty { "255.255.255.255" },
                            ipAddress = ipAddress.trim().ifEmpty { "192.168.1.100" },
                            checkPort = checkPort.toIntOrNull()?.takeIf { it in 0..65535 } ?: 0,
                            port = port.toIntOrNull()?.takeIf { it in 1..65535 } ?: 9,
                            lastWokenTimestamp = initialPc?.lastWokenTimestamp,
                            isOnline = initialPc?.isOnline,
                            responseTimeMs = initialPc?.responseTimeMs,
                            lastCheckedTimestamp = initialPc?.lastCheckedTimestamp,
                            lastSeenOnlineTimestamp = initialPc?.lastSeenOnlineTimestamp,
                            totalWakeCount = initialPc?.totalWakeCount ?: 0,
                            launchPackageOnWake = launchPackage?.ifBlank { null },
                            launchAppName = launchAppName?.ifBlank { null },
                            isAwaitingWakeOnline = initialPc?.isAwaitingWakeOnline ?: false,
                            remotePowerBaseUrl = remotePowerBaseUrl.trim(),
                            remotePowerToken = remotePowerToken.trim()
                        )
                        onSave(pc)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_slave_pc_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusGreen,
                        contentColor = Color(0xFF003314)
                    )
                ) {
                    Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.saveOnSlaveBtn, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        }
    }

    if (showAppSelectorDialog) {
        AppSelectorDialog(
            currentPackage = launchPackage,
            onAppSelected = { pkg, appName ->
                launchPackage = pkg
                launchAppName = appName
                showAppSelectorDialog = false
            },
            onDismiss = { showAppSelectorDialog = false }
        )
    }
}

@Composable
fun AppSelectorDialog(
    currentPackage: String?,
    onAppSelected: (packageName: String?, appName: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var searchQuery by remember { mutableStateOf("") }
    val allApps = remember { NetworkUtils.getInstalledLauncherApps(context) }
    val filteredApps = remember(searchQuery, allApps) {
        if (searchQuery.isBlank()) {
            allApps
        } else {
            val q = searchQuery.trim().lowercase()
            allApps.filter { it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = null,
                            tint = StatusGreen,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.chooseAppTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = Color.LightGray)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.searchInstalledAppPlaceholder, fontSize = 12.sp) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusGreen,
                        focusedLabelColor = StatusGreen
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Option 1: "Nenhuma (Não abrir nada)"
                    item {
                        Surface(
                            onClick = {
                                onAppSelected(null, null)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (currentPackage.isNullOrBlank()) StatusGreen.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (currentPackage.isNullOrBlank()) StatusGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("app_option_none")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Gray.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                        tint = Color.LightGray,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = strings.noneNoLaunch,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (currentPackage.isNullOrBlank()) StatusGreen else Color.White
                                    )
                                    Text(
                                        text = strings.noneNoLaunchDesc,
                                        fontSize = 10.sp,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }
                    }

                    if (filteredApps.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (searchQuery.isBlank()) strings.noOtherAppsFound else "${strings.noAppsMatchPrefix} '$searchQuery'",
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    } else {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isSelected = app.packageName == currentPackage
                            Surface(
                                onClick = {
                                    onAppSelected(app.packageName, app.appName)
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) StatusGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) StatusGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("app_option_${app.packageName}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(StatusGreen.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Launch,
                                            contentDescription = null,
                                            tint = StatusGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) StatusGreen else Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            fontSize = 10.sp,
                                            color = Color.Gray,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            maxLines = 1,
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
    }
}
