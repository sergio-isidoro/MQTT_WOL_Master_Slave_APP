package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.model.AppColorTheme
import com.example.model.AppLanguage
import com.example.model.AppRole
import com.example.model.MqttConfig
import com.example.model.ScreenOrientationMode
import com.example.model.SlavePc
import com.example.model.StatusTimingConfig
import com.example.model.VolumeShortcutConfig
import com.example.mqtt.MqttManager
import com.example.receiver.WolScheduleReceiver
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.StatusYellow
import com.example.util.LocalStrings
import com.example.util.SecurePrefsHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun SettingsDialog(
    currentRole: AppRole,
    currentConfig: MqttConfig,
    keepScreenOn: Boolean,
    screenOrientation: ScreenOrientationMode,
    timingConfig: StatusTimingConfig,
    notifyOnStatusChange: Boolean = true,
    currentLanguage: AppLanguage = AppLanguage.PT_PT,
    currentColorTheme: AppColorTheme = AppColorTheme.CYBER_CYAN,
    isFullScreen: Boolean = false,
    isSlaveServiceRunning: Boolean = false,
    onToggleSlaveService: (Boolean) -> Unit = {},
    isMasterBgServiceEnabled: Boolean = false,
    onToggleMasterBgService: (Boolean) -> Unit = {},
    slavePcs: List<SlavePc> = emptyList(),
    volumeShortcutConfig: VolumeShortcutConfig = VolumeShortcutConfig(),
    onVolumeShortcutChanged: (VolumeShortcutConfig) -> Unit = {},
    onRoleChanged: (AppRole) -> Unit,
    onConfigSaved: (MqttConfig) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onOrientationChanged: (ScreenOrientationMode) -> Unit,
    onTimingConfigSaved: (StatusTimingConfig) -> Unit,
    onNotifyStatusChangeChanged: (Boolean) -> Unit = {},
    onLanguageChanged: (AppLanguage) -> Unit = {},
    onColorThemeChanged: (AppColorTheme) -> Unit = {},
    onFullScreenChanged: (Boolean) -> Unit = {},
    onExportBackup: () -> String = { "" },
    onImportBackup: (String) -> Result<String> = { Result.failure(UnsupportedOperationException()) },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    var selectedRole by remember { mutableStateOf(currentRole) }
    var brokerHost by remember { mutableStateOf(currentConfig.brokerHost) }
    var brokerPort by remember { mutableStateOf(currentConfig.brokerPort.toString()) }
    var clientId by remember { mutableStateOf(currentConfig.clientId) }
    var username by remember { mutableStateOf(currentConfig.username) }
    var password by remember { mutableStateOf(currentConfig.password) }
    var showPassword by remember { mutableStateOf(false) }
    var useSsl by remember { mutableStateOf(currentConfig.useSsl) }
    var commandTopic by remember { mutableStateOf(currentConfig.commandTopic) }
    var statusTopic by remember { mutableStateOf(currentConfig.statusTopic) }
    var sharedSecret by remember { mutableStateOf(currentConfig.sharedSecret) }
    var showSecret by remember { mutableStateOf(false) }
    var deviceLabel by remember { mutableStateOf(currentConfig.deviceLabel) }
    var requireDeepLinkToken by remember { mutableStateOf(currentConfig.requireDeepLinkToken) }
    var deepLinkToken by remember { mutableStateOf(currentConfig.deepLinkToken) }

    var backupPasteText by remember { mutableStateOf("") }
    var backupFeedback by remember { mutableStateOf<String?>(null) }
    var backupIsError by remember { mutableStateOf(false) }

    var localKeepScreenOn by remember { mutableStateOf(keepScreenOn) }
    androidx.compose.runtime.LaunchedEffect(keepScreenOn) {
        localKeepScreenOn = keepScreenOn
    }
    var localOrientation by remember { mutableStateOf(screenOrientation) }
    var localFullScreen by remember { mutableStateOf(isFullScreen) }
    var localNotifyStatusChange by remember { mutableStateOf(notifyOnStatusChange) }
    var selectedInterval by remember { mutableStateOf(timingConfig.intervalSeconds) }
    var selectedTimeoutMs by remember { mutableStateOf(timingConfig.timeoutMs) }
    var isAutoCheckEnabled by remember { mutableStateOf(timingConfig.isAutoCheckEnabled) }
    var selectedLanguage by remember { mutableStateOf(currentLanguage) }
    androidx.compose.runtime.LaunchedEffect(currentLanguage) {
        selectedLanguage = currentLanguage
    }
    var selectedColorTheme by remember { mutableStateOf(currentColorTheme) }
    var localVolumeShortcut by remember { mutableStateOf(volumeShortcutConfig) }

    val strings = LocalStrings.current

    var testStatus by remember { mutableStateOf<String?>(null) }
    var testSucceeded by remember { mutableStateOf<Boolean?>(null) }
    var isTesting by remember { mutableStateOf(false) }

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
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.92f)
                    .padding(vertical = 12.dp)
                    .testTag("settings_dialog"),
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
                            imageVector = Icons.Default.Hub,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.settings,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_settings_button")
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = Color.LightGray)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ==============================
                // IDIOMA (LANGUAGE)
                // ==============================
                Text(
                    text = strings.language.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = strings.language,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val languages = AppLanguage.entries
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (i in languages.indices step 2) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (j in 0..1) {
                                        if (i + j < languages.size) {
                                            val lang = languages[i + j]
                                            val isSelected = selectedLanguage == lang
                                            Surface(
                                                onClick = {
                                                    selectedLanguage = lang
                                                    onLanguageChanged(lang)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("language_option_${lang.code}"),
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent,
                                                border = BorderStroke(
                                                    if (isSelected) 1.5.dp else 1.dp,
                                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = lang.displayName,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.LightGray,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ==============================
                // TEMA DE CORES (COLOR THEME)
                // ==============================
                Text(
                    text = strings.colorTheme.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = strings.colorTheme,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val themes = AppColorTheme.entries
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (i in themes.indices step 2) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (j in 0..1) {
                                        if (i + j < themes.size) {
                                            val t = themes[i + j]
                                            val isSelected = selectedColorTheme == t
                                            Surface(
                                                onClick = {
                                                    selectedColorTheme = t
                                                    onColorThemeChanged(t)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("theme_option_${t.name}"),
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) Color(t.primaryHex).copy(alpha = 0.2f) else Color.Transparent,
                                                border = BorderStroke(
                                                    if (isSelected) 1.5.dp else 1.dp,
                                                    if (isSelected) Color(t.primaryHex) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(t.primaryHex))
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = t.displayName,
                                                        fontSize = 11.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSelected) Color.White else Color.LightGray,
                                                        maxLines = 1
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

                Spacer(modifier = Modifier.height(14.dp))

                // ==============================
                // ECRÃ E ORIENTAÇÃO (HORIZONTAL / VERTICAL)
                // ==============================
                Text(
                    text = strings.displayAndOrientation,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Keep Screen On Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(imageVector = Icons.Default.LightMode, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(strings.screenAlwaysOn, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(strings.keepScreenOnSubtitle, fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                            Switch(
                                checked = localKeepScreenOn,
                                onCheckedChange = { enabled ->
                                    localKeepScreenOn = enabled
                                    onKeepScreenOnChanged(enabled)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = accent,
                                    checkedTrackColor = accent.copy(alpha = 0.4f)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Full Screen Toggle (Ocultar Barra Superior)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(imageVector = Icons.Default.ScreenRotation, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(strings.fullScreen, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(strings.fullScreenSubtitle, fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                            Switch(
                                checked = localFullScreen,
                                onCheckedChange = { localFullScreen = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = accent,
                                    checkedTrackColor = accent.copy(alpha = 0.4f)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Screen Orientation Mode
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.ScreenRotation, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("${strings.screenOrientation}:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = localOrientation == ScreenOrientationMode.AUTO,
                                onClick = { localOrientation = ScreenOrientationMode.AUTO },
                                label = { Text(strings.orientationAutoSensor, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.25f),
                                    selectedLabelColor = accent
                                )
                            )
                            FilterChip(
                                selected = localOrientation == ScreenOrientationMode.PORTRAIT,
                                onClick = { localOrientation = ScreenOrientationMode.PORTRAIT },
                                label = { Text(strings.orientationPortrait, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.25f),
                                    selectedLabelColor = accent
                                )
                            )
                            FilterChip(
                                selected = localOrientation == ScreenOrientationMode.LANDSCAPE,
                                onClick = { localOrientation = ScreenOrientationMode.LANDSCAPE },
                                label = { Text(strings.orientationLandscape, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.25f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // ==============================
                // SERVIÇO EM 2º PLANO (BACKGROUND 24/7)
                // ==============================
                Text(
                    text = strings.backgroundServiceSection,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        if (selectedRole == AppRole.SLAVE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(imageVector = Icons.Default.Hub, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(strings.slaveBgTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text(
                                            text = if (isSlaveServiceRunning)
                                                strings.slaveBgActiveDesc
                                            else
                                                strings.slaveBgStoppedDesc,
                                            fontSize = 11.sp,
                                            color = Color.LightGray
                                        )
                                    }
                                }
                                Switch(
                                    checked = isSlaveServiceRunning,
                                    onCheckedChange = { onToggleSlaveService(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = StatusGreen,
                                        checkedTrackColor = StatusGreen.copy(alpha = 0.4f)
                                    )
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(imageVector = Icons.Default.Hub, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(strings.masterBgTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text(
                                            text = if (isMasterBgServiceEnabled)
                                                strings.masterBgActiveDesc
                                            else
                                                strings.masterBgStoppedDesc,
                                            fontSize = 11.sp,
                                            color = Color.LightGray
                                        )
                                    }
                                }
                                Switch(
                                    checked = isMasterBgServiceEnabled,
                                    onCheckedChange = { onToggleMasterBgService(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = accent,
                                        checkedTrackColor = accent.copy(alpha = 0.4f)
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Continuous Execution Card
                Text(
                    text = strings.backgroundSupport.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusGreen,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                val lifecycleOwner = LocalLifecycleOwner.current
                var isIgnoringBatteryOpt by remember {
                    mutableStateOf(com.example.util.NetworkUtils.isIgnoringBatteryOptimizations(context))
                }
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            isIgnoringBatteryOpt = com.example.util.NetworkUtils.isIgnoringBatteryOptimizations(context)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Hub, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.continuousBgTitle, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isIgnoringBatteryOpt) {
                                strings.continuousBgAllowedDesc
                            } else {
                                strings.continuousBgPromptDesc
                            },
                            fontSize = 11.sp,
                            color = Color.LightGray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isIgnoringBatteryOpt) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = StatusGreen.copy(alpha = 0.15f),
                                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f).height(36.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.continuousBgConfirmedBadge, fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        com.example.util.NetworkUtils.requestIgnoreBatteryOptimizations(context)
                                        isIgnoringBatteryOpt = com.example.util.NetworkUtils.isIgnoringBatteryOptimizations(context)
                                    },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    border = BorderStroke(1.dp, StatusGreen)
                                ) {
                                    Text(strings.openBatteryOpt, fontSize = 10.sp, color = StatusGreen, maxLines = 1)
                                }
                            }

                            OutlinedButton(
                                onClick = { com.example.util.NetworkUtils.openBackgroundPowerSettings(context) },
                                modifier = Modifier.weight(1f).height(36.dp),
                                border = BorderStroke(1.dp, Color.LightGray)
                            ) {
                                Text(strings.backgroundGuide, fontSize = 10.sp, color = Color.White, maxLines = 1)
                            }
                        }

                        if (!WolScheduleReceiver.canScheduleExactAlarms(context)) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = StatusYellow.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, StatusYellow.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = strings.exactAlarmWarning,
                                        fontSize = 11.sp,
                                        color = StatusYellow
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = { WolScheduleReceiver.openExactAlarmSettings(context) },
                                        border = BorderStroke(1.dp, StatusYellow),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(strings.allowExactAlarms, fontSize = 10.sp, color = StatusYellow, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // ==============================
                // ESTADO LIGADO / DESLIGADO (TIMINGS & NOTIFICAÇÕES)
                // ==============================
                Text(
                    text = strings.statusOnlineOfflineSection,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Verificação Automática (EXCLUSIVA DO SLAVE)
                        if (selectedRole == AppRole.SLAVE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(imageVector = Icons.Default.Timer, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(strings.autoCheckTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text(strings.autoCheckDesc, fontSize = 11.sp, color = Color.Gray)
                                    }
                                }
                                Switch(
                                    checked = isAutoCheckEnabled,
                                    onCheckedChange = { isAutoCheckEnabled = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = StatusGreen,
                                        checkedTrackColor = StatusGreen.copy(alpha = 0.4f)
                                    )
                                )
                            }

                            if (isAutoCheckEnabled) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(strings.checkIntervalLabel, fontSize = 12.sp, color = Color.LightGray)
                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(1, 5, 10, 30, 60).forEach { sec ->
                                        FilterChip(
                                            selected = selectedInterval == sec,
                                            onClick = { selectedInterval = sec },
                                            label = { Text("${sec}s", fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = StatusGreen.copy(alpha = 0.25f),
                                                selectedLabelColor = StatusGreen
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Text(strings.timeoutLabel, fontSize = 12.sp, color = Color.LightGray)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(800, 1200, 2000).forEach { ms ->
                                        FilterChip(
                                            selected = selectedTimeoutMs == ms,
                                            onClick = { selectedTimeoutMs = ms },
                                            label = { Text("${ms}ms", fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = StatusGreen.copy(alpha = 0.25f),
                                                selectedLabelColor = StatusGreen
                                            )
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        // Status Notification Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.notifyStatusTitle, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text(strings.notifyStatusDesc, fontSize = 11.sp, color = Color.Gray)
                            }
                            Switch(
                                checked = localNotifyStatusChange,
                                onCheckedChange = { localNotifyStatusChange = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = StatusGreen,
                                    checkedTrackColor = StatusGreen.copy(alpha = 0.4f)
                                )
                            )
                        }
                    }
                }

                if (selectedRole == AppRole.SLAVE) {
                    Spacer(modifier = Modifier.height(14.dp))
                    VolumeShortcutCard(
                        config = localVolumeShortcut,
                        slavePcs = slavePcs,
                        onConfigChange = {
                            localVolumeShortcut = it
                            onVolumeShortcutChanged(it)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Role Switching Section
                Text(
                    text = strings.deviceRoleSection,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${strings.currentModePrefix} ${selectedRole.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (selectedRole == AppRole.MASTER) strings.masterModeBrief else strings.slaveModeBrief,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.LightGray
                            )
                        }

                        Button(
                            onClick = {
                                selectedRole = if (selectedRole == AppRole.MASTER) AppRole.SLAVE else AppRole.MASTER
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent.copy(alpha = 0.2f),
                                contentColor = accent
                            ),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                        ) {
                            Icon(imageVector = Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.toggleSwitch, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // MQTT Broker Settings
                Text(
                    text = "BROKER MQTT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Presets Chips
                Text(strings.quickPresetsLabel, fontSize = 12.sp, color = Color.Gray)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = brokerHost == "broker.emqx.io",
                        onClick = {
                            brokerHost = "broker.emqx.io"
                            brokerPort = "1883"
                            useSsl = false
                        },
                        label = { Text("EMQX", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.25f),
                            selectedLabelColor = accent
                        )
                    )
                    FilterChip(
                        selected = brokerHost == "test.mosquitto.org",
                        onClick = {
                            brokerHost = "test.mosquitto.org"
                            brokerPort = "1883"
                            useSsl = false
                        },
                        label = { Text("Mosquitto", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.25f),
                            selectedLabelColor = accent
                        )
                    )
                    FilterChip(
                        selected = brokerHost == "broker.hivemq.com",
                        onClick = {
                            brokerHost = "broker.hivemq.com"
                            brokerPort = "1883"
                            useSsl = false
                        },
                        label = { Text("HiveMQ", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.25f),
                            selectedLabelColor = accent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = brokerHost,
                    onValueChange = { brokerHost = it },
                    label = { Text(strings.brokerHostLabel) },
                    placeholder = { Text(strings.brokerHostPlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_broker_host"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        focusedLabelColor = accent
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brokerPort,
                        onValueChange = { brokerPort = it },
                        label = { Text(strings.portLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_broker_port"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            focusedLabelColor = accent
                        )
                    )

                    OutlinedTextField(
                        value = clientId,
                        onValueChange = { clientId = it },
                        label = { Text("Client ID") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                clientId = "wol_${UUID.randomUUID().toString().substring(0, 6)}"
                            }) {
                                Icon(imageVector = Icons.Default.Refresh, contentDescription = strings.generateNewIdDesc, tint = Color.Gray)
                            }
                        },
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("input_client_id"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            focusedLabelColor = accent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(strings.usernameOptionalLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            focusedLabelColor = accent
                        )
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.passwordOptionalLabel) },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = Color.Gray
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            focusedLabelColor = accent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // SSL Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(strings.useSslTitle, fontSize = 14.sp, color = Color.White)
                        Text(strings.useSslSubtitle, fontSize = 11.sp, color = Color.Gray)
                    }
                    Switch(
                        checked = useSsl,
                        onCheckedChange = {
                            useSsl = it
                            if (it && brokerPort == "1883") brokerPort = "8883"
                            if (!it && brokerPort == "8883") brokerPort = "1883"
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = accent,
                            checkedTrackColor = accent.copy(alpha = 0.4f)
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Topic direction clarification
                val isSlave = selectedRole == AppRole.SLAVE
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${strings.topicDistributionHeader} (${if (isSlave) strings.modeSlaveLabel else strings.modeMasterLabel})",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isSlave)
                                strings.topicDistributionSlaveDesc
                            else
                                strings.topicDistributionMasterDesc,
                            fontSize = 11.sp,
                            color = Color.LightGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = commandTopic,
                    onValueChange = { commandTopic = it },
                    label = { Text(if (isSlave) strings.cmdTopicSlaveLabel else strings.cmdTopicMasterLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        focusedLabelColor = accent
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = statusTopic,
                    onValueChange = { statusTopic = it },
                    label = { Text(if (isSlave) strings.statusTopicSlaveLabel else strings.statusTopicMasterLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        focusedLabelColor = accent
                    )
                )

                Spacer(modifier = Modifier.height(18.dp))

                // SECURITY & MULTI-SLAVE SECTION
                Text(
                    text = strings.securitySection,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.sharedSecretLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = sharedSecret,
                            onValueChange = { sharedSecret = it },
                            placeholder = { Text(strings.sharedSecretPlaceholder, fontSize = 12.sp) },
                            singleLine = true,
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row {
                                    IconButton(onClick = { showSecret = !showSecret }) {
                                        Icon(
                                            if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null,
                                            tint = Color.Gray
                                        )
                                    }
                                    IconButton(onClick = { sharedSecret = SecurePrefsHelper.generateRandomToken(20) }) {
                                        Icon(Icons.Default.Refresh, contentDescription = strings.generateSecretDesc, tint = accent)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("input_shared_secret"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent,
                                focusedLabelColor = accent
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = deviceLabel,
                            onValueChange = { deviceLabel = it },
                            label = { Text(strings.deviceLabelTitle) },
                            placeholder = { Text(strings.deviceLabelPlaceholder, fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent,
                                focusedLabelColor = accent
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.requireDeepLinkToken, fontSize = 13.sp, color = Color.White)
                                Text(
                                    text = if (requireDeepLinkToken && deepLinkToken.isNotBlank()) "Token: $deepLinkToken" else strings.deepLinkProtectDesc,
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                            Switch(
                                checked = requireDeepLinkToken,
                                onCheckedChange = { enabled ->
                                    requireDeepLinkToken = enabled
                                    if (enabled && deepLinkToken.isBlank()) {
                                        deepLinkToken = SecurePrefsHelper.generateRandomToken(16)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = accent,
                                    checkedTrackColor = accent.copy(alpha = 0.4f)
                                )
                            )
                        }

                        if (requireDeepLinkToken && deepLinkToken.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("WoL Token", deepLinkToken))
                                        Toast.makeText(context, strings.tokenCopiedToast, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.copy, fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { deepLinkToken = SecurePrefsHelper.generateRandomToken(16) },
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.newLabel, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // BACKUP & RESTORE SECTION
                Text(
                    text = strings.backupSection,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        OutlinedButton(
                            onClick = {
                                val json = onExportBackup()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("MQTT_WOL_BACKUP", json))
                                backupFeedback = strings.backupCopiedToast
                                backupIsError = false
                                Toast.makeText(context, backupFeedback, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.exportBackup, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = backupPasteText,
                            onValueChange = { backupPasteText = it },
                            label = { Text(strings.backupPasteLabel) },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val result = onImportBackup(backupPasteText)
                                result.onSuccess { msg ->
                                    backupFeedback = msg
                                    backupIsError = false
                                    backupPasteText = ""
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    backupFeedback = "${strings.errorPrefix}: ${err.message}"
                                    backupIsError = true
                                }
                            },
                            enabled = backupPasteText.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.importBackup, fontSize = 12.sp)
                        }
                        backupFeedback?.let { msg ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(msg, fontSize = 11.sp, color = if (backupIsError) StatusRed else StatusGreen)
                        }
                    }
                }

                testStatus?.let { status ->
                    Spacer(modifier = Modifier.height(12.dp))
                    val statusColor = when (testSucceeded) {
                        true -> StatusGreen
                        false -> StatusRed
                        null -> accent
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = statusColor.copy(alpha = 0.15f)
                        ),
                        border = BorderStroke(
                            1.dp,
                            statusColor.copy(alpha = 0.5f)
                        )
                    ) {
                        Text(
                            text = status,
                            color = statusColor,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            isTesting = true
                            testSucceeded = null
                            testStatus = "${strings.testingBrokerPrefix} $brokerHost..."
                            scope.launch {
                                val testMgr = MqttManager(context)
                                try {
                                    val testConfig = MqttConfig(
                                        brokerHost = brokerHost.trim(),
                                        brokerPort = brokerPort.toIntOrNull() ?: 1883,
                                        clientId = "test_${System.currentTimeMillis() % 10000}",
                                        username = username.trim(),
                                        password = password.trim(),
                                        useSsl = useSsl
                                    )
                                    testMgr.connect(testConfig)
                                    delay(2500)
                                    if (testMgr.connectionState.value == com.example.model.MqttConnectionState.CONNECTED) {
                                        testSucceeded = true
                                        testStatus = strings.testBrokerOk
                                    } else {
                                        val err = testMgr.lastError.value ?: strings.testBrokerFailed
                                        testSucceeded = false
                                        testStatus = "${strings.errorPrefix.uppercase()}: $err"
                                    }
                                } catch (e: Exception) {
                                    testSucceeded = false
                                    testStatus = "${strings.errorPrefix.uppercase()}: ${e.message}"
                                } finally {
                                    testMgr.destroy()
                                    isTesting = false
                                }
                            }
                        },
                        enabled = !isTesting,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isTesting) strings.testingEllipsis else strings.testBrokerButton, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            val newConfig = MqttConfig(
                                brokerHost = brokerHost.trim().ifEmpty { "broker.emqx.io" },
                                brokerPort = brokerPort.toIntOrNull() ?: 1883,
                                clientId = clientId.trim().ifEmpty { "wol_client_${UUID.randomUUID().toString().substring(0, 6)}" },
                                username = username.trim(),
                                password = password.trim(),
                                useSsl = useSsl,
                                commandTopic = commandTopic.trim().ifEmpty { "wol/command" },
                                statusTopic = statusTopic.trim().ifEmpty { "wol/status" },
                                sharedSecret = sharedSecret.trim(),
                                deviceLabel = deviceLabel.trim(),
                                requireDeepLinkToken = requireDeepLinkToken,
                                deepLinkToken = deepLinkToken.trim()
                            )
                            onRoleChanged(selectedRole)
                            onConfigSaved(newConfig)
                            onKeepScreenOnChanged(localKeepScreenOn)
                            onOrientationChanged(localOrientation)
                            onTimingConfigSaved(
                                StatusTimingConfig(
                                    intervalSeconds = selectedInterval,
                                    isAutoCheckEnabled = isAutoCheckEnabled,
                                    timeoutMs = selectedTimeoutMs
                                )
                            )
                            onNotifyStatusChangeChanged(localNotifyStatusChange)
                            onLanguageChanged(selectedLanguage)
                            onColorThemeChanged(selectedColorTheme)
                            onFullScreenChanged(localFullScreen)
                            onVolumeShortcutChanged(localVolumeShortcut)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.save, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
        }
    }
}
