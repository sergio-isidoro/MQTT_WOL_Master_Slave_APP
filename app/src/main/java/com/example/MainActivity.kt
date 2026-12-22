package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.example.data.AppPreferences
import com.example.model.AppRole
import com.example.model.ScreenOrientationMode
import com.example.mqtt.MqttProtocol
import com.example.mqtt.SharedMqttHub
import com.example.service.WolMasterService
import com.example.service.WolSlaveService
import com.example.ui.InitRoleScreen
import com.example.ui.MasterScreen
import com.example.ui.SettingsDialog
import com.example.ui.SlaveScreen
import com.example.ui.WolGuideDialog
import com.example.ui.theme.MyApplicationTheme
import com.example.util.AppStrings
import com.example.util.LocalStrings
import com.example.util.VolumeWakeCoordinator
import com.example.util.WakeOnLan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var appPrefs: AppPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleWakeScreen(intent)
        enableEdgeToEdge()

        appPrefs = AppPreferences.getInstance(this)
        applyKeepScreenOn(appPrefs.isKeepScreenOn())
        handleExternalWakeIntent(intent)

        setContent {
            val colorTheme by appPrefs.colorThemeFlow.collectAsState()
            val language by appPrefs.languageFlow.collectAsState()

            MyApplicationTheme(appColorTheme = colorTheme) {
                CompositionLocalProvider(LocalStrings provides AppStrings.get(language)) {
                    val keepScreenOn by appPrefs.keepScreenOnFlow.collectAsState()
                    LaunchedEffect(keepScreenOn) {
                        applyKeepScreenOn(keepScreenOn)
                    }

                    val orientationMode by appPrefs.screenOrientationFlow.collectAsState()
                    LaunchedEffect(orientationMode) {
                        requestedOrientation = when (orientationMode) {
                            ScreenOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            ScreenOrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            ScreenOrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                    }

                    val configuration = LocalConfiguration.current
                    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val isFullScreenPref by appPrefs.fullScreenFlow.collectAsState()
                    val shouldBeFullScreen = isFullScreenPref || isLandscape

                    LaunchedEffect(shouldBeFullScreen) {
                        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                        if (shouldBeFullScreen) {
                            insetsController.hide(WindowInsetsCompat.Type.statusBars())
                            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        } else {
                            insetsController.show(WindowInsetsCompat.Type.statusBars())
                        }
                    }

                    // Keep only the active role's foreground service running
                    val currentRole by appPrefs.roleFlow.collectAsState()
                    val isMasterBgEnabled by appPrefs.masterBgServiceFlow.collectAsState()
                    LaunchedEffect(currentRole, isMasterBgEnabled) {
                        when (currentRole) {
                            AppRole.SLAVE -> {
                                if (WolMasterService.isRunning.value) WolMasterService.stop(this@MainActivity)
                                if (!WolSlaveService.isRunning.value) WolSlaveService.start(this@MainActivity)
                            }
                            AppRole.MASTER -> {
                                if (WolSlaveService.isRunning.value) WolSlaveService.stop(this@MainActivity)
                                if (isMasterBgEnabled && !WolMasterService.isRunning.value) {
                                    WolMasterService.start(this@MainActivity)
                                }
                            }
                            AppRole.UNSET -> Unit
                        }
                    }

                    MainContent(
                        appPrefs = appPrefs,
                        isFullScreenActive = shouldBeFullScreen
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeScreen(intent)
        handleExternalWakeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::appPrefs.isInitialized) {
            applyKeepScreenOn(appPrefs.isKeepScreenOn())
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            clearWakeOverLockScreenFlags()
        }
    }

    private fun applyKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        window.decorView.keepScreenOn = enabled
    }

    private fun clearWakeOverLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(false)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.clearFlags(
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun handleWakeScreen(intent: Intent?) {
        if (intent?.getBooleanExtra("ACTION_WAKE_SCREEN", false) == true) {
            intent.removeExtra("ACTION_WAKE_SCREEN")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
                val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
                km?.requestDismissKeyguard(this, null)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        } else {
            clearWakeOverLockScreenFlags()
        }
        if (intent?.getBooleanExtra(VolumeWakeCoordinator.EXTRA_TRIGGERED_BY_VOLUME, false) == true) {
            val pcNames = intent.getStringExtra(VolumeWakeCoordinator.EXTRA_VOLUME_PC_NAMES).orEmpty()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            nm?.cancel(VolumeWakeCoordinator.NOTIFICATION_ID_VOLUME_LAUNCH)
            val msg = if (pcNames.isNotBlank()) {
                "Atalho Volume: Magic Packet enviado para $pcNames"
            } else {
                "Atalho Volume: Magic Packet enviado!"
            }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun handleExternalWakeIntent(intent: Intent?) {
        if (intent == null) return
        val isDeepLink = intent.action == Intent.ACTION_VIEW && intent.data?.scheme == "wol" && intent.data?.host == "wake"
        val isWakeAction = intent.action == "com.example.ACTION_WAKE_PC"
        if (!isDeepLink && !isWakeAction) return

        val config = appPrefs.getMqttConfig()
        // Protect browsable deep links when token enforcement is enabled
        if (isDeepLink && config.requireDeepLinkToken && config.deepLinkToken.isNotBlank()) {
            val providedToken = intent.data?.getQueryParameter("token") ?: intent.getStringExtra("token")
            if (providedToken != config.deepLinkToken) {
                Toast.makeText(this, "Deep link bloqueado: token inválido ou em falta.", Toast.LENGTH_LONG).show()
                return
            }
        }

        val targetPcId = intent.getStringExtra("pcId")
        val rawTargetName = intent.getStringExtra("pcName")
            ?: intent.data?.getQueryParameter("pcName")
            ?: intent.getStringExtra("targetPc")
            ?: ""

        if (rawTargetName.isBlank() && targetPcId.isNullOrBlank()) return

        lifecycleScope.launch(Dispatchers.IO) {
            val role = appPrefs.getRole()
            if (role == AppRole.MASTER) {
                val masterPcs = appPrefs.getMasterPcs()
                val matched = if (!targetPcId.isNullOrBlank()) masterPcs.firstOrNull { it.id == targetPcId } else null
                val resolvedName = matched?.name ?: rawTargetName.trim()
                if (resolvedName.isBlank()) return@launch

                val payload = MqttProtocol.buildWakeCommand(
                    pcName = resolvedName,
                    senderId = "DEEP_LINK",
                    targetSlaveId = matched?.targetSlaveId.orEmpty(),
                    sharedSecret = config.sharedSecret
                )
                val published = SharedMqttHub.getInstance(this@MainActivity).publishOneShot(
                    context = this@MainActivity,
                    topic = config.commandTopic,
                    payload = payload,
                    qos = 1,
                    clientIdSuffix = "dl"
                )
                if (published) {
                    appPrefs.updateMasterPcLastWoken(resolvedName)
                }
                withContext(Dispatchers.Main) {
                    val msg = if (published) {
                        "Ordem Wake enviada para '$resolvedName'"
                    } else {
                        "Falha ao ligar ao broker MQTT para acordar '$resolvedName'"
                    }
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                }
            } else if (role == AppRole.SLAVE) {
                val slavePcs = appPrefs.getSlavePcs()
                val pc = (if (!targetPcId.isNullOrBlank()) slavePcs.firstOrNull { it.id == targetPcId } else null)
                    ?: MqttProtocol.findMatchingSlavePc(rawTargetName.trim(), slavePcs)

                if (pc != null) {
                    val result = WakeOnLan.sendMagicPacket(pc.macAddress, pc.broadcastIp, pc.port)
                    if (result.success) {
                        appPrefs.updateSlavePcLastWoken(pc.name)
                        if (!pc.launchPackageOnWake.isNullOrBlank()) {
                            appPrefs.triggerAppLaunch(pc)
                        }
                    }
                    withContext(Dispatchers.Main) {
                        val msg = if (result.success) {
                            "Magic Packet transmitido para '${pc.name}'"
                        } else {
                            "Erro WoL para '${pc.name}': ${result.message}"
                        }
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "PC '$rawTargetName' não encontrado no Slave", Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Configure primeiro o papel (Master/Slave) para usar o atalho.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
fun MainContent(
    appPrefs: AppPreferences,
    isFullScreenActive: Boolean = false
) {
    val currentRole by appPrefs.roleFlow.collectAsState()
    val mqttConfig by appPrefs.mqttConfigFlow.collectAsState()
    val keepScreenOn by appPrefs.keepScreenOnFlow.collectAsState()
    val screenOrientation by appPrefs.screenOrientationFlow.collectAsState()
    val timingConfig by appPrefs.timingConfigFlow.collectAsState()
    val notifyOnStatusChange by appPrefs.notifyOnStatusChangeFlow.collectAsState()
    val currentLanguage by appPrefs.languageFlow.collectAsState()
    val currentColorTheme by appPrefs.colorThemeFlow.collectAsState()
    val isFullScreen by appPrefs.fullScreenFlow.collectAsState()
    val isSlaveServiceRunning by WolSlaveService.isRunning.collectAsState()
    val isMasterBgEnabled by appPrefs.masterBgServiceFlow.collectAsState()
    val slavePcs by appPrefs.slavePcsFlow.collectAsState()
    val volumeShortcutConfig by appPrefs.volumeShortcutFlow.collectAsState()
    val context = LocalContext.current

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* notification permission result */ }
    )

    LaunchedEffect(currentRole) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(WolApplication.instance, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentWindowInsets = if (isFullScreenActive) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = currentRole,
                animationSpec = tween(400),
                label = "role_crossfade"
            ) { role ->
                when (role) {
                    AppRole.UNSET -> {
                        InitRoleScreen(
                            onRoleSelected = { newRole ->
                                appPrefs.setRole(newRole)
                            }
                        )
                    }
                    AppRole.MASTER -> {
                        MasterScreen(
                            onOpenSettings = { showSettingsDialog = true },
                            onOpenGuide = { showGuideDialog = true }
                        )
                    }
                    AppRole.SLAVE -> {
                        SlaveScreen(
                            onOpenSettings = { showSettingsDialog = true },
                            onOpenGuide = { showGuideDialog = true }
                        )
                    }
                }
            }

            if (showSettingsDialog) {
                SettingsDialog(
                    currentRole = currentRole,
                    currentConfig = mqttConfig,
                    keepScreenOn = keepScreenOn,
                    screenOrientation = screenOrientation,
                    timingConfig = timingConfig,
                    notifyOnStatusChange = notifyOnStatusChange,
                    currentLanguage = currentLanguage,
                    currentColorTheme = currentColorTheme,
                    isFullScreen = isFullScreen,
                    isSlaveServiceRunning = isSlaveServiceRunning,
                    onToggleSlaveService = { start ->
                        if (start) WolSlaveService.start(context) else WolSlaveService.stop(context)
                    },
                    isMasterBgServiceEnabled = isMasterBgEnabled,
                    onToggleMasterBgService = { enabled ->
                        appPrefs.setMasterBackgroundServiceEnabled(enabled)
                        if (enabled) WolMasterService.start(context) else WolMasterService.stop(context)
                    },
                    slavePcs = slavePcs,
                    volumeShortcutConfig = volumeShortcutConfig,
                    onVolumeShortcutChanged = { cfg -> appPrefs.saveVolumeShortcutConfig(cfg) },
                    onRoleChanged = { newRole ->
                        if (newRole != currentRole) {
                            if (currentRole == AppRole.SLAVE) WolSlaveService.stop(context)
                            if (currentRole == AppRole.MASTER) WolMasterService.stop(context)
                            appPrefs.setRole(newRole)
                        }
                    },
                    onConfigSaved = { newConfig -> appPrefs.saveMqttConfig(newConfig) },
                    onKeepScreenOnChanged = { enabled -> appPrefs.setKeepScreenOn(enabled) },
                    onOrientationChanged = { mode -> appPrefs.setScreenOrientation(mode) },
                    onFullScreenChanged = { enabled -> appPrefs.setFullScreen(enabled) },
                    onTimingConfigSaved = { newTiming -> appPrefs.saveTimingConfig(newTiming) },
                    onNotifyStatusChangeChanged = { enabled -> appPrefs.setNotifyOnStatusChange(enabled) },
                    onLanguageChanged = { newLang -> appPrefs.setLanguage(newLang) },
                    onColorThemeChanged = { newTheme -> appPrefs.setColorTheme(newTheme) },
                    onExportBackup = { appPrefs.exportFullBackupJson() },
                    onImportBackup = { raw -> appPrefs.importFullBackupJson(raw) },
                    onDismiss = { showSettingsDialog = false }
                )
            }

            if (showGuideDialog) {
                WolGuideDialog(onDismiss = { showGuideDialog = false })
            }
        }
    }
}
