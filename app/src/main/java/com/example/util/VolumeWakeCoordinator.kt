package com.example.util

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.WolApplication
import com.example.data.AppPreferences
import com.example.model.AppRole
import com.example.model.LogLevel
import com.example.model.SlavePc
import com.example.model.VolumeShortcutConfig
import com.example.model.VolumeTriggerButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object VolumeWakeCoordinator {

    const val EXTRA_TRIGGERED_BY_VOLUME = "EXTRA_TRIGGERED_BY_VOLUME"
    const val EXTRA_VOLUME_PC_NAMES = "EXTRA_VOLUME_PC_NAMES"
    const val NOTIFICATION_ID_VOLUME_LAUNCH = 3091
    private const val TRIGGER_COOLDOWN_MS = 2500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastTriggerElapsedMs: Long = 0L

    /**
     * Guard: returns true ONLY when the screen is OFF (non-interactive / display not ON)
     * and the device is not in an active phone call.
     *
     * Note: We intentionally do NOT reject when KeyguardManager.isKeyguardLocked is false
     * while the screen is OFF, because dedicated Slave phones often have "Swipe / None" lock
     * or a 5-second lock delay after pressing the Power button. As soon as the screen is ON
     * (either unlocked or showing the lockscreen), isInteractive is true so this returns false.
     */
    fun isScreenOffAndLocked(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        val isInteractive = pm.isInteractive

        // Also check display state as a secondary confirmation (supports AOD/DOZE as screen-off)
        val displayIsOn = try {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val defaultDisplay = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            defaultDisplay?.state == Display.STATE_ON
        } catch (_: Exception) {
            isInteractive
        }

        if (isInteractive || displayIsOn) {
            return false
        }

        // Never hijack volume keys during an active phone/VoIP call (proximity screen-off)
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val mode = am?.mode ?: AudioManager.MODE_NORMAL
            if (mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION ||
                mode == AudioManager.MODE_RINGTONE
            ) {
                return false
            }
        } catch (_: Exception) {}

        return true
    }

    fun isDeviceKeyguardLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isKeyguardLocked
    }

    fun matchesTriggerButton(isVolumeUp: Boolean, config: VolumeShortcutConfig): Boolean {
        return when (config.triggerButton) {
            VolumeTriggerButton.VOLUME_UP -> isVolumeUp
            VolumeTriggerButton.VOLUME_DOWN -> !isVolumeUp
            VolumeTriggerButton.BOTH -> true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            return nm?.canUseFullScreenIntent() ?: true
        }
        return true
    }

    fun openFullScreenIntentSettings(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            }
        } catch (_: Exception) {}
        try {
            val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {}
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        try {
            val expectedComponent = ComponentName(context.packageName, "com.example.service.WolVolumeAccessibilityService")
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val enabledServices = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            if (enabledServices != null) {
                for (service in enabledServices) {
                    val info = service.resolveInfo?.serviceInfo ?: continue
                    if (info.packageName == expectedComponent.packageName && info.name == expectedComponent.className) {
                        return true
                    }
                }
            }
            val settingValue = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val flattened = expectedComponent.flattenToString()
            val shortFlattened = expectedComponent.flattenToShortString()
            return settingValue.split(':').any {
                it.equals(flattened, ignoreCase = true) || it.equals(shortFlattened, ignoreCase = true)
            }
        } catch (_: Exception) {
            return false
        }
    }

    fun openAccessibilitySettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    /**
     * Evaluates and executes a hardware volume click.
     * Returns true if the click was consumed as a Slave WoL shortcut, false otherwise.
     */
    fun handleVolumeButtonClick(
        context: Context,
        isVolumeUp: Boolean,
        source: String = "Hardware",
        skipScreenCheck: Boolean = false
    ): Boolean {
        val appContext = context.applicationContext
        val appPrefs = AppPreferences.getInstance(appContext)

        if (appPrefs.getRole() != AppRole.SLAVE) return false

        val config = appPrefs.getVolumeShortcutConfig()
        if (!config.enabled || config.selectedPcIds.isEmpty()) return false
        if (!matchesTriggerButton(isVolumeUp, config)) return false
        if (!skipScreenCheck && !isScreenOffAndLocked(appContext)) return false

        val targetPcs: List<SlavePc> = appPrefs.getSlavePcs().filter { it.id in config.selectedPcIds }
        if (targetPcs.isEmpty()) return false

        val nowElapsed = SystemClock.elapsedRealtime()
        synchronized(this) {
            if (nowElapsed - lastTriggerElapsedMs < TRIGGER_COOLDOWN_MS) {
                return true
            }
            lastTriggerElapsedMs = nowElapsed
        }

        val btnLabel = if (isVolumeUp) "Volume +" else "Volume -"
        val pcNamesSummary = targetPcs.joinToString(", ") { it.name }

        // 1. Subtle haptic confirmation
        vibrateBrief(appContext)

        // 2. Wake the screen and open the app immediately ("após click abre na app")
        wakeAndOpenApp(
            launcherContext = context,
            appContext = appContext,
            pcNames = pcNamesSummary,
            btnLabel = btnLabel
        )

        // 3. Transmit Magic Packets in IO coroutine
        scope.launch {
            for (pc in targetPcs) {
                val cleanMac = WakeOnLan.cleanMacAddress(pc.macAddress)
                if (WakeOnLan.isValidMacAddress(cleanMac)) {
                    val result = WakeOnLan.sendMagicPacket(
                        macAddress = cleanMac,
                        broadcastIp = pc.broadcastIp,
                        port = pc.port
                    )
                    if (result.success) {
                        appPrefs.updateSlavePcLastWoken(pc.name)
                        appPrefs.addLog(
                            LogLevel.SUCCESS,
                            "Atalho $btnLabel ($source): Magic Packet enviado para '${pc.name}'",
                            "VOL_WOL"
                        )
                    } else {
                        appPrefs.addLog(
                            LogLevel.ERROR,
                            "Falha WoL por $btnLabel em '${pc.name}': ${result.message}",
                            "VOL_WOL"
                        )
                    }
                }
            }
        }

        return true
    }

    /**
     * Manual test trigger from UI so the user can verify selected PCs wake properly.
     */
    fun triggerSelectedPcsTest(context: Context): String {
        val appContext = context.applicationContext
        val appPrefs = AppPreferences.getInstance(appContext)
        val config = appPrefs.getVolumeShortcutConfig()
        val targetPcs = appPrefs.getSlavePcs().filter { it.id in config.selectedPcIds }
        if (targetPcs.isEmpty()) {
            return "Selecione pelo menos um PC primeiro."
        }
        vibrateBrief(appContext)
        val names = targetPcs.joinToString(", ") { it.name }
        scope.launch {
            for (pc in targetPcs) {
                val cleanMac = WakeOnLan.cleanMacAddress(pc.macAddress)
                if (WakeOnLan.isValidMacAddress(cleanMac)) {
                    val result = WakeOnLan.sendMagicPacket(cleanMac, pc.broadcastIp, pc.port)
                    if (result.success) {
                        appPrefs.updateSlavePcLastWoken(pc.name)
                        appPrefs.addLog(LogLevel.SUCCESS, "Teste Atalho Volume: Magic Packet enviado para '${pc.name}'", "VOL_WOL")
                    } else {
                        appPrefs.addLog(LogLevel.ERROR, "Teste Atalho Volume falhou em '${pc.name}': ${result.message}", "VOL_WOL")
                    }
                }
            }
        }
        return "⚡ Magic Packet enviado para: $names"
    }

    private fun vibrateBrief(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(90L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(90L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(90L)
                }
            }
        } catch (_: Exception) {}
    }

    private fun wakeAndOpenApp(
        launcherContext: Context,
        appContext: Context,
        pcNames: String,
        btnLabel: String
    ) {
        try {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = pm?.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "com.example:VolumeShortcutWake"
            )
            wakeLock?.acquire(6000L)
        } catch (_: Exception) {}

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("ACTION_WAKE_SCREEN", true)
            putExtra(EXTRA_TRIGGERED_BY_VOLUME, true)
            putExtra(EXTRA_VOLUME_PC_NAMES, pcNames)
        }

        // Attempt direct launch using caller context (AccessibilityService is exempt from Android 10+ BAL!)
        try {
            launcherContext.startActivity(launchIntent)
        } catch (_: Exception) {
            try {
                appContext.startActivity(launchIntent)
            } catch (_: Exception) {}
        }

        // Full-screen intent fallback for ForegroundService launch over lockscreen on Android 10–16
        try {
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val fullScreenPendingIntent = PendingIntent.getActivity(
                appContext,
                NOTIFICATION_ID_VOLUME_LAUNCH,
                launchIntent,
                piFlags
            )
            val builder = NotificationCompat.Builder(appContext, WolApplication.CHANNEL_WAKE_LAUNCH_ID)
                .setSmallIcon(android.R.drawable.ic_lock_power_off)
                .setContentTitle("⚡ Atalho $btnLabel • WoL Enviado")
                .setContentText("Magic Packet enviado para: $pcNames")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(fullScreenPendingIntent)
                .setFullScreenIntent(fullScreenPendingIntent, true)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setTimeoutAfter(4000L)
            }

            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIFICATION_ID_VOLUME_LAUNCH, builder.build())
        } catch (_: Exception) {}
    }
}
