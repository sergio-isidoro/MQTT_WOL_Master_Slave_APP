package com.example.data

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.WolApplication
import com.example.model.AppColorTheme
import com.example.model.AppLanguage
import com.example.model.AppRole
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.MasterPc
import com.example.model.MqttConfig
import com.example.model.ScreenOrientationMode
import com.example.model.SlaveBatteryInfo
import com.example.model.SlavePc
import com.example.model.StatusTimingConfig
import com.example.model.VolumeShortcutConfig
import com.example.model.VolumeTriggerButton
import com.example.model.WakeSchedule
import com.example.util.SecurePrefsHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AppPreferences(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("mqtt_wol_prefs", Context.MODE_PRIVATE)
    private val securePrefs = SecurePrefsHelper(context)

    private val pcLock = Any()
    private val scheduleLock = Any()
    private val logLock = Any()
    private val widgetLock = Any()

    private val _logsFlow = MutableStateFlow<List<LogEntry>>(emptyList())
    val logsFlow: StateFlow<List<LogEntry>> = _logsFlow.asStateFlow()

    private val _roleFlow = MutableStateFlow(getRole())
    val roleFlow: StateFlow<AppRole> = _roleFlow.asStateFlow()

    private val _mqttConfigFlow = MutableStateFlow(getMqttConfig())
    val mqttConfigFlow: StateFlow<MqttConfig> = _mqttConfigFlow.asStateFlow()

    private val _masterPcsFlow = MutableStateFlow(getMasterPcs())
    val masterPcsFlow: StateFlow<List<MasterPc>> = _masterPcsFlow.asStateFlow()

    private val _slavePcsFlow = MutableStateFlow(getSlavePcs())
    val slavePcsFlow: StateFlow<List<SlavePc>> = _slavePcsFlow.asStateFlow()

    private val _keepScreenOnFlow = MutableStateFlow(isKeepScreenOn())
    val keepScreenOnFlow: StateFlow<Boolean> = _keepScreenOnFlow.asStateFlow()

    private val _screenOrientationFlow = MutableStateFlow(getScreenOrientation())
    val screenOrientationFlow: StateFlow<ScreenOrientationMode> = _screenOrientationFlow.asStateFlow()

    private val _timingConfigFlow = MutableStateFlow(getTimingConfig())
    val timingConfigFlow: StateFlow<StatusTimingConfig> = _timingConfigFlow.asStateFlow()

    private val _notifyOnStatusChangeFlow = MutableStateFlow(isNotifyOnStatusChange())
    val notifyOnStatusChangeFlow: StateFlow<Boolean> = _notifyOnStatusChangeFlow.asStateFlow()

    private val _wakeSchedulesFlow = MutableStateFlow(getWakeSchedules())
    val wakeSchedulesFlow: StateFlow<List<WakeSchedule>> = _wakeSchedulesFlow.asStateFlow()

    private val _slaveBatteryFlow = MutableStateFlow(SlaveBatteryInfo())
    val slaveBatteryFlow: StateFlow<SlaveBatteryInfo> = _slaveBatteryFlow.asStateFlow()

    private val _slaveStatesFlow = MutableStateFlow<Map<String, SlaveBatteryInfo>>(emptyMap())
    val slaveStatesFlow: StateFlow<Map<String, SlaveBatteryInfo>> = _slaveStatesFlow.asStateFlow()

    private val _languageFlow = MutableStateFlow(getLanguage())
    val languageFlow: StateFlow<AppLanguage> = _languageFlow.asStateFlow()

    private val _colorThemeFlow = MutableStateFlow(getColorTheme())
    val colorThemeFlow: StateFlow<AppColorTheme> = _colorThemeFlow.asStateFlow()

    private val _fullScreenFlow = MutableStateFlow(isFullScreen())
    val fullScreenFlow: StateFlow<Boolean> = _fullScreenFlow.asStateFlow()

    private val _masterBgServiceFlow = MutableStateFlow(isMasterBackgroundServiceEnabled())
    val masterBgServiceFlow: StateFlow<Boolean> = _masterBgServiceFlow.asStateFlow()

    private val _volumeShortcutFlow = MutableStateFlow(getVolumeShortcutConfig())
    val volumeShortcutFlow: StateFlow<VolumeShortcutConfig> = _volumeShortcutFlow.asStateFlow()

    init {
        if (!prefs.contains(KEY_MASTER_PCS)) {
            persistMasterPcsToPrefs(_masterPcsFlow.value)
        }
        if (!prefs.contains(KEY_SLAVE_PCS)) {
            persistSlavePcsToPrefs(_slavePcsFlow.value)
        }
    }

    // Role
    fun getRole(): AppRole {
        val roleStr = prefs.getString(KEY_APP_ROLE, AppRole.UNSET.name) ?: AppRole.UNSET.name
        return try {
            AppRole.valueOf(roleStr)
        } catch (_: Exception) {
            AppRole.UNSET
        }
    }

    fun setRole(role: AppRole) {
        prefs.edit().putString(KEY_APP_ROLE, role.name).apply()
        _roleFlow.value = role
        addLog(LogLevel.INFO, "Papel do dispositivo definido para: ${role.name}", "SYSTEM")
    }

    // Display & Orientation Settings
    fun isKeepScreenOn(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)

    fun setKeepScreenOn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
        _keepScreenOnFlow.value = enabled
        addLog(LogLevel.INFO, "Ecrã sempre ligado: ${if (enabled) "ATIVADO" else "DESATIVADO"}", "DISPLAY")
    }

    fun getScreenOrientation(): ScreenOrientationMode {
        val modeStr = prefs.getString(KEY_SCREEN_ORIENTATION, ScreenOrientationMode.AUTO.name)
        return try {
            ScreenOrientationMode.valueOf(modeStr ?: ScreenOrientationMode.AUTO.name)
        } catch (_: Exception) {
            ScreenOrientationMode.AUTO
        }
    }

    fun setScreenOrientation(mode: ScreenOrientationMode) {
        prefs.edit().putString(KEY_SCREEN_ORIENTATION, mode.name).apply()
        _screenOrientationFlow.value = mode
        addLog(LogLevel.INFO, "Orientação de ecrã: ${mode.name}", "DISPLAY")
    }

    // Full Screen Mode (Hide Top Status Bar)
    fun isFullScreen(): Boolean = prefs.getBoolean(KEY_FULL_SCREEN, false)

    fun setFullScreen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FULL_SCREEN, enabled).apply()
        _fullScreenFlow.value = enabled
        addLog(LogLevel.INFO, "Ecrã inteiro (ocultar barra): ${if (enabled) "ATIVADO" else "DESATIVADO"}", "DISPLAY")
    }

    // Master Background Service (2º Plano)
    fun isMasterBackgroundServiceEnabled(): Boolean = prefs.getBoolean(KEY_MASTER_BG_SERVICE, false)

    fun setMasterBackgroundServiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASTER_BG_SERVICE, enabled).apply()
        _masterBgServiceFlow.value = enabled
        addLog(LogLevel.INFO, "Serviço Master em 2º plano: ${if (enabled) "ATIVADO" else "DESATIVADO"}", "SERVICE")
    }

    // Status Change Notifications
    fun isNotifyOnStatusChange(): Boolean = prefs.getBoolean(KEY_NOTIFY_STATUS_CHANGE, true)

    fun setNotifyOnStatusChange(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_STATUS_CHANGE, enabled).apply()
        _notifyOnStatusChangeFlow.value = enabled
        addLog(LogLevel.INFO, "Notificações de mudança de estado: ${if (enabled) "ATIVADAS" else "DESATIVADAS"}", "NOTIF")
    }

    // Language Support (PT-PT / EN)
    fun getLanguage(): AppLanguage {
        val langStr = prefs.getString(KEY_APP_LANGUAGE, AppLanguage.PT_PT.name) ?: AppLanguage.PT_PT.name
        return try {
            AppLanguage.valueOf(langStr)
        } catch (_: Exception) {
            AppLanguage.PT_PT
        }
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_APP_LANGUAGE, language.name).apply()
        _languageFlow.value = language
        addLog(LogLevel.INFO, "Idioma alterado para: ${language.displayName}", "SYSTEM")
    }

    // Theme Customization
    fun getColorTheme(): AppColorTheme {
        val themeStr = prefs.getString(KEY_COLOR_THEME, AppColorTheme.CYBER_CYAN.name) ?: AppColorTheme.CYBER_CYAN.name
        return try {
            AppColorTheme.valueOf(themeStr)
        } catch (_: Exception) {
            AppColorTheme.CYBER_CYAN
        }
    }

    fun setColorTheme(theme: AppColorTheme) {
        prefs.edit().putString(KEY_COLOR_THEME, theme.name).apply()
        _colorThemeFlow.value = theme
        addLog(LogLevel.INFO, "Tema de cores alterado para: ${theme.displayName}", "THEME")
    }

    // Timing Configuration for PC Online/Offline verification
    fun getTimingConfig(): StatusTimingConfig {
        val interval = prefs.getInt(KEY_CHECK_INTERVAL, 10)
        val autoCheck = prefs.getBoolean(KEY_AUTO_CHECK, true)
        val timeout = prefs.getInt(KEY_CHECK_TIMEOUT, 1200)
        return StatusTimingConfig(
            intervalSeconds = interval,
            isAutoCheckEnabled = autoCheck,
            timeoutMs = timeout
        )
    }

    fun saveTimingConfig(config: StatusTimingConfig) {
        prefs.edit()
            .putInt(KEY_CHECK_INTERVAL, config.intervalSeconds)
            .putBoolean(KEY_AUTO_CHECK, config.isAutoCheckEnabled)
            .putInt(KEY_CHECK_TIMEOUT, config.timeoutMs.coerceIn(300, 5000))
            .apply()
        _timingConfigFlow.value = config.copy(timeoutMs = config.timeoutMs.coerceIn(300, 5000))
        addLog(LogLevel.INFO, "Intervalo de verificação: ${config.intervalSeconds}s • Timeout: ${config.timeoutMs}ms (Auto: ${config.isAutoCheckEnabled})", "STATUS")
    }

    // MQTT Config (generates unique random topic namespace on fresh install & encrypts secrets)
    fun getMqttConfig(): MqttConfig {
        val host = prefs.getString(KEY_BROKER_HOST, "broker.emqx.io") ?: "broker.emqx.io"
        val port = prefs.getInt(KEY_BROKER_PORT, 1883)

        var clientId = prefs.getString(KEY_CLIENT_ID, "") ?: ""
        if (clientId.isEmpty()) {
            val randomSuffix = UUID.randomUUID().toString().substring(0, 6)
            clientId = "wol_client_$randomSuffix"
            prefs.edit().putString(KEY_CLIENT_ID, clientId).apply()
        }

        val user = prefs.getString(KEY_USERNAME, "") ?: ""

        // Migrate legacy plaintext password from mqtt_wol_prefs to Keystore-backed secure prefs
        val legacyPassword = prefs.getString(KEY_PASSWORD, null)
        val pass = if (legacyPassword != null) {
            if (legacyPassword.isNotEmpty() && !securePrefs.contains(KEY_SECURE_PASSWORD)) {
                securePrefs.putSecureString(KEY_SECURE_PASSWORD, legacyPassword)
            }
            prefs.edit().remove(KEY_PASSWORD).apply()
            securePrefs.getSecureString(KEY_SECURE_PASSWORD, legacyPassword)
        } else {
            securePrefs.getSecureString(KEY_SECURE_PASSWORD, "")
        }

        val ssl = prefs.getBoolean(KEY_USE_SSL, false)

        val cmdTopic: String
        val statusTopic: String
        if (!prefs.contains(KEY_CMD_TOPIC) || !prefs.contains(KEY_STATUS_TOPIC)) {
            val ns = UUID.randomUUID().toString().replace("-", "").take(8)
            cmdTopic = prefs.getString(KEY_CMD_TOPIC, null)?.takeIf { it.isNotBlank() } ?: "wol/$ns/command"
            statusTopic = prefs.getString(KEY_STATUS_TOPIC, null)?.takeIf { it.isNotBlank() } ?: "wol/$ns/status"
            prefs.edit()
                .putString(KEY_CMD_TOPIC, cmdTopic)
                .putString(KEY_STATUS_TOPIC, statusTopic)
                .apply()
        } else {
            cmdTopic = prefs.getString(KEY_CMD_TOPIC, "wol/command") ?: "wol/command"
            statusTopic = prefs.getString(KEY_STATUS_TOPIC, "wol/status") ?: "wol/status"
        }

        val sharedSecret = securePrefs.getSecureString(KEY_SECURE_SHARED_SECRET, "")
        val deviceLabel = prefs.getString(KEY_DEVICE_LABEL, "") ?: ""
        val requireDeepLinkToken = prefs.getBoolean(KEY_REQUIRE_DEEP_LINK_TOKEN, false)
        var deepLinkToken = securePrefs.getSecureString(KEY_SECURE_DEEP_LINK_TOKEN, "")
        if (requireDeepLinkToken && deepLinkToken.isBlank()) {
            deepLinkToken = SecurePrefsHelper.generateRandomToken(16)
            securePrefs.putSecureString(KEY_SECURE_DEEP_LINK_TOKEN, deepLinkToken)
        }

        return MqttConfig(
            brokerHost = host,
            brokerPort = port,
            clientId = clientId,
            username = user,
            password = pass,
            useSsl = ssl,
            commandTopic = cmdTopic,
            statusTopic = statusTopic,
            sharedSecret = sharedSecret,
            deviceLabel = deviceLabel,
            requireDeepLinkToken = requireDeepLinkToken,
            deepLinkToken = deepLinkToken
        )
    }

    fun saveMqttConfig(config: MqttConfig) {
        val cleanDeepLinkToken = if (config.requireDeepLinkToken && config.deepLinkToken.isBlank()) {
            SecurePrefsHelper.generateRandomToken(16)
        } else {
            config.deepLinkToken.trim()
        }
        val normalized = config.copy(
            brokerHost = config.brokerHost.trim().ifEmpty { "broker.emqx.io" },
            clientId = config.clientId.trim().ifEmpty { "wol_client_${UUID.randomUUID().toString().substring(0, 6)}" },
            username = config.username.trim(),
            commandTopic = config.commandTopic.trim().ifEmpty { "wol/command" },
            statusTopic = config.statusTopic.trim().ifEmpty { "wol/status" },
            sharedSecret = config.sharedSecret.trim(),
            deviceLabel = config.deviceLabel.trim(),
            deepLinkToken = cleanDeepLinkToken
        )

        prefs.edit()
            .putString(KEY_BROKER_HOST, normalized.brokerHost)
            .putInt(KEY_BROKER_PORT, normalized.brokerPort)
            .putString(KEY_CLIENT_ID, normalized.clientId)
            .putString(KEY_USERNAME, normalized.username)
            .remove(KEY_PASSWORD)
            .putBoolean(KEY_USE_SSL, normalized.useSsl)
            .putString(KEY_CMD_TOPIC, normalized.commandTopic)
            .putString(KEY_STATUS_TOPIC, normalized.statusTopic)
            .putString(KEY_DEVICE_LABEL, normalized.deviceLabel)
            .putBoolean(KEY_REQUIRE_DEEP_LINK_TOKEN, normalized.requireDeepLinkToken)
            .apply()

        securePrefs.putSecureString(KEY_SECURE_PASSWORD, normalized.password)
        securePrefs.putSecureString(KEY_SECURE_SHARED_SECRET, normalized.sharedSecret)
        securePrefs.putSecureString(KEY_SECURE_DEEP_LINK_TOKEN, normalized.deepLinkToken)

        _mqttConfigFlow.value = normalized
        addLog(LogLevel.INFO, "Configurações MQTT salvas: ${normalized.brokerHost}:${normalized.brokerPort} (TLS: ${normalized.useSsl})", "MQTT")
    }

    // MASTER PCs (thread-safe via pcLock)
    fun getMasterPcs(): List<MasterPc> = synchronized(pcLock) {
        val jsonStr = prefs.getString(KEY_MASTER_PCS, null)
        if (jsonStr.isNullOrEmpty()) return emptyList()

        return try {
            val list = mutableListOf<MasterPc>()
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    MasterPc(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.optString("name", "PC $i"),
                        isDefault = obj.optBoolean("isDefault", i == 0),
                        lastWokenTimestamp = if (obj.has("lastWokenTimestamp")) obj.getLong("lastWokenTimestamp") else null,
                        isOnline = if (obj.has("isOnline")) obj.getBoolean("isOnline") else null,
                        responseTimeMs = if (obj.has("responseTimeMs")) obj.getLong("responseTimeMs") else null,
                        lastCheckedTimestamp = if (obj.has("lastCheckedTimestamp")) obj.getLong("lastCheckedTimestamp") else null,
                        wakeRequestedAt = if (obj.has("wakeRequestedAt")) obj.getLong("wakeRequestedAt") else null,
                        lastBootDurationSeconds = if (obj.has("lastBootDurationSeconds")) obj.getLong("lastBootDurationSeconds") else null,
                        lastSeenOnlineTimestamp = if (obj.has("lastSeenOnlineTimestamp")) obj.getLong("lastSeenOnlineTimestamp") else null,
                        totalWakeCount = obj.optInt("totalWakeCount", 0),
                        successfulWakeCount = obj.optInt("successfulWakeCount", 0),
                        targetSlaveId = obj.optString("targetSlaveId", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistMasterPcsToPrefs(list: List<MasterPc>) {
        val array = JSONArray()
        for (pc in list) {
            val obj = JSONObject().apply {
                put("id", pc.id)
                put("name", pc.name)
                put("isDefault", pc.isDefault)
                if (pc.lastWokenTimestamp != null) put("lastWokenTimestamp", pc.lastWokenTimestamp)
                if (pc.isOnline != null) put("isOnline", pc.isOnline)
                if (pc.responseTimeMs != null) put("responseTimeMs", pc.responseTimeMs)
                if (pc.lastCheckedTimestamp != null) put("lastCheckedTimestamp", pc.lastCheckedTimestamp)
                if (pc.wakeRequestedAt != null) put("wakeRequestedAt", pc.wakeRequestedAt)
                if (pc.lastBootDurationSeconds != null) put("lastBootDurationSeconds", pc.lastBootDurationSeconds)
                if (pc.lastSeenOnlineTimestamp != null) put("lastSeenOnlineTimestamp", pc.lastSeenOnlineTimestamp)
                put("totalWakeCount", pc.totalWakeCount)
                put("successfulWakeCount", pc.successfulWakeCount)
                if (pc.targetSlaveId.isNotBlank()) put("targetSlaveId", pc.targetSlaveId)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_MASTER_PCS, array.toString()).apply()
    }

    fun saveMasterPcs(list: List<MasterPc>) = synchronized(pcLock) {
        persistMasterPcsToPrefs(list)
        _masterPcsFlow.value = list
    }

    fun upsertMasterPc(pc: MasterPc) {
        synchronized(pcLock) {
            val current = getMasterPcs().toMutableList()
            val index = current.indexOfFirst { it.id == pc.id }
            val normalizedPc = if (current.isEmpty()) pc.copy(isDefault = true) else pc

            if (normalizedPc.isDefault) {
                for (i in 0 until current.size) {
                    if (current[i].id != normalizedPc.id && current[i].isDefault) {
                        current[i] = current[i].copy(isDefault = false)
                    }
                }
            }

            if (index >= 0) {
                current[index] = normalizedPc
            } else {
                current.add(normalizedPc)
            }

            if (current.isNotEmpty() && current.none { it.isDefault }) {
                current[0] = current[0].copy(isDefault = true)
            }

            persistMasterPcsToPrefs(current)
            _masterPcsFlow.value = current
        }
        addLog(LogLevel.INFO, "PC do Master salvo: ${pc.name}", "MASTER")
    }

    fun setDefaultMasterPc(id: String) = synchronized(pcLock) {
        val current = getMasterPcs().map { it.copy(isDefault = it.id == id) }
        persistMasterPcsToPrefs(current)
        _masterPcsFlow.value = current
    }

    fun deleteMasterPc(id: String) = synchronized(pcLock) {
        val current = getMasterPcs().toMutableList()
        val removed = current.removeAll { it.id == id }
        if (removed && current.isNotEmpty() && current.none { it.isDefault }) {
            current[0] = current[0].copy(isDefault = true)
        }
        persistMasterPcsToPrefs(current)
        _masterPcsFlow.value = current
    }

    fun updateMasterPcLastWoken(pcName: String) = synchronized(pcLock) {
        val now = System.currentTimeMillis()
        val current = _masterPcsFlow.value.toMutableList()
        var updated = false
        for (i in 0 until current.size) {
            if (current[i].name.equals(pcName, ignoreCase = true)) {
                current[i] = current[i].copy(
                    lastWokenTimestamp = now,
                    wakeRequestedAt = now,
                    totalWakeCount = current[i].totalWakeCount + 1,
                    isChecking = true
                )
                updated = true
            }
        }
        if (updated) {
            persistMasterPcsToPrefs(current)
            _masterPcsFlow.value = current
        }
    }

    private fun normalizePcName(s: String): String =
        s.lowercase().replace("[^a-z0-9]".toRegex(), "").trim()

    fun updateMasterPcOnlineStatus(pcName: String, isOnline: Boolean, responseTimeMs: Long) {
        var notifyTarget: Pair<String, Boolean>? = null
        synchronized(pcLock) {
            val now = System.currentTimeMillis()
            val current = _masterPcsFlow.value.toMutableList()
            var updated = false
            val targetNorm = normalizePcName(pcName)

            for (i in 0 until current.size) {
                val pc = current[i]
                // Strict matching: exact case-insensitive, normalized, or blank pcName when only 1 PC exists.
                // Never misattribute a status report for a DIFFERENT PC name to the single configured PC.
                val matches = pc.name.equals(pcName, ignoreCase = true) ||
                    (targetNorm.isNotEmpty() && normalizePcName(pc.name) == targetNorm) ||
                    (current.size == 1 && pcName.isBlank())
                if (matches) {
                    val previousState = pc.isOnline

                    var bootDuration = pc.lastBootDurationSeconds
                    var successCount = pc.successfulWakeCount
                    var wakeReq = pc.wakeRequestedAt
                    if (isOnline && wakeReq != null) {
                        val deltaSec = ((now - wakeReq) / 1000).coerceAtLeast(1L)
                        bootDuration = deltaSec
                        successCount += 1
                        wakeReq = null
                    }

                    val lastSeen = if (isOnline) now else pc.lastSeenOnlineTimestamp

                    current[i] = pc.copy(
                        isOnline = isOnline,
                        responseTimeMs = responseTimeMs,
                        lastCheckedTimestamp = now,
                        lastSeenOnlineTimestamp = lastSeen,
                        lastBootDurationSeconds = bootDuration,
                        successfulWakeCount = successCount,
                        wakeRequestedAt = wakeReq,
                        isChecking = false
                    )
                    updated = true

                    if (previousState != null && previousState != isOnline) {
                        notifyTarget = Pair(pc.name, isOnline)
                    }
                }
            }
            if (updated) {
                persistMasterPcsToPrefs(current)
                _masterPcsFlow.value = current
            }
        }
        notifyTarget?.let { (name, online) -> showStateChangeNotification(name, online) }
    }

    fun setMasterPcChecking(pcName: String, isChecking: Boolean) = synchronized(pcLock) {
        val current = _masterPcsFlow.value.toMutableList()
        var updated = false
        val targetNorm = normalizePcName(pcName)
        for (i in 0 until current.size) {
            val matches = pcName.isEmpty() ||
                current[i].name.equals(pcName, ignoreCase = true) ||
                (targetNorm.isNotEmpty() && normalizePcName(current[i].name) == targetNorm)
            if (matches) {
                current[i] = current[i].copy(isChecking = isChecking)
                updated = true
            }
        }
        if (updated) {
            _masterPcsFlow.value = current
        }
    }

    fun clearAllChecking() = synchronized(pcLock) {
        val current = _masterPcsFlow.value.toMutableList()
        var updated = false
        for (i in 0 until current.size) {
            if (current[i].isChecking) {
                current[i] = current[i].copy(isChecking = false)
                updated = true
            }
        }
        if (updated) {
            persistMasterPcsToPrefs(current)
            _masterPcsFlow.value = current
        }
    }

    // SLAVE PCs (thread-safe via pcLock)
    fun getSlavePcs(): List<SlavePc> = synchronized(pcLock) {
        val jsonStr = prefs.getString(KEY_SLAVE_PCS, null)
        if (jsonStr.isNullOrEmpty()) return emptyList()

        return try {
            val list = mutableListOf<SlavePc>()
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                list.add(parseSlavePcJson(array.getJSONObject(i), i))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSlavePcJson(obj: JSONObject, index: Int = 0): SlavePc {
        return SlavePc(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.optString("name", "PC $index"),
            macAddress = obj.optString("macAddress", "00:00:00:00:00:00"),
            broadcastIp = obj.optString("broadcastIp", "255.255.255.255"),
            ipAddress = obj.optString("ipAddress", "192.168.1.100"),
            checkPort = obj.optInt("checkPort", 0),
            port = obj.optInt("port", 9),
            isOnline = if (obj.has("isOnline")) obj.getBoolean("isOnline") else null,
            responseTimeMs = if (obj.has("responseTimeMs")) obj.getLong("responseTimeMs") else null,
            lastWokenTimestamp = if (obj.has("lastWokenTimestamp")) obj.getLong("lastWokenTimestamp") else null,
            lastCheckedTimestamp = if (obj.has("lastCheckedTimestamp")) obj.getLong("lastCheckedTimestamp") else null,
            lastSeenOnlineTimestamp = if (obj.has("lastSeenOnlineTimestamp")) obj.getLong("lastSeenOnlineTimestamp") else null,
            totalWakeCount = obj.optInt("totalWakeCount", 0),
            launchPackageOnWake = if (obj.has("launchPackageOnWake")) obj.optString("launchPackageOnWake").ifBlank { null } else null,
            launchAppName = if (obj.has("launchAppName")) obj.optString("launchAppName").ifBlank { null } else null,
            isAwaitingWakeOnline = obj.optBoolean("isAwaitingWakeOnline", false),
            remotePowerBaseUrl = obj.optString("remotePowerBaseUrl", ""),
            remotePowerToken = obj.optString("remotePowerToken", "")
        )
    }

    private fun slavePcToJson(pc: SlavePc): JSONObject = JSONObject().apply {
        put("id", pc.id)
        put("name", pc.name)
        put("macAddress", pc.macAddress)
        put("broadcastIp", pc.broadcastIp)
        put("ipAddress", pc.ipAddress)
        put("checkPort", pc.checkPort)
        put("port", pc.port)
        if (pc.isOnline != null) put("isOnline", pc.isOnline)
        if (pc.responseTimeMs != null) put("responseTimeMs", pc.responseTimeMs)
        if (pc.lastWokenTimestamp != null) put("lastWokenTimestamp", pc.lastWokenTimestamp)
        if (pc.lastCheckedTimestamp != null) put("lastCheckedTimestamp", pc.lastCheckedTimestamp)
        if (pc.lastSeenOnlineTimestamp != null) put("lastSeenOnlineTimestamp", pc.lastSeenOnlineTimestamp)
        put("totalWakeCount", pc.totalWakeCount)
        if (!pc.launchPackageOnWake.isNullOrBlank()) put("launchPackageOnWake", pc.launchPackageOnWake)
        if (!pc.launchAppName.isNullOrBlank()) put("launchAppName", pc.launchAppName)
        put("isAwaitingWakeOnline", pc.isAwaitingWakeOnline)
        if (pc.remotePowerBaseUrl.isNotBlank()) put("remotePowerBaseUrl", pc.remotePowerBaseUrl)
        if (pc.remotePowerToken.isNotBlank()) put("remotePowerToken", pc.remotePowerToken)
    }

    private fun persistSlavePcsToPrefs(list: List<SlavePc>) {
        val array = JSONArray()
        for (pc in list) array.put(slavePcToJson(pc))
        prefs.edit().putString(KEY_SLAVE_PCS, array.toString()).apply()
    }

    fun saveSlavePcs(list: List<SlavePc>) = synchronized(pcLock) {
        persistSlavePcsToPrefs(list)
        _slavePcsFlow.value = list
    }

    fun upsertSlavePc(pc: SlavePc) {
        synchronized(pcLock) {
            val current = getSlavePcs().toMutableList()
            val index = current.indexOfFirst { it.id == pc.id }
            if (index >= 0) {
                current[index] = pc
            } else {
                current.add(pc)
            }
            persistSlavePcsToPrefs(current)
            _slavePcsFlow.value = current
        }
        addLog(LogLevel.INFO, "PC do Slave salvo: ${pc.name} (${pc.macAddress})", "SLAVE")
    }

    fun deleteSlavePc(id: String) {
        synchronized(pcLock) {
            val current = getSlavePcs().toMutableList()
            current.removeAll { it.id == id }
            persistSlavePcsToPrefs(current)
            _slavePcsFlow.value = current
        }
        val volCfg = getVolumeShortcutConfig()
        if (id in volCfg.selectedPcIds) {
            saveVolumeShortcutConfig(volCfg.copy(selectedPcIds = volCfg.selectedPcIds - id))
        }
    }

    // VOLUME SHORTCUT CONFIG (Slave screen-off/locked trigger)
    fun getVolumeShortcutConfig(): VolumeShortcutConfig {
        val enabled = prefs.getBoolean(KEY_VOL_SHORTCUT_ENABLED, false)
        val btnStr = prefs.getString(KEY_VOL_SHORTCUT_BUTTON, VolumeTriggerButton.VOLUME_UP.name)
            ?: VolumeTriggerButton.VOLUME_UP.name
        val triggerButton = try {
            VolumeTriggerButton.valueOf(btnStr)
        } catch (_: Exception) {
            VolumeTriggerButton.VOLUME_UP
        }
        val idsJson = prefs.getString(KEY_VOL_SHORTCUT_PC_IDS, null)
        val selectedIds = mutableSetOf<String>()
        if (!idsJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(idsJson)
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotBlank()) selectedIds.add(v)
                }
            } catch (_: Exception) {}
        }
        return VolumeShortcutConfig(
            enabled = enabled,
            triggerButton = triggerButton,
            selectedPcIds = selectedIds
        )
    }

    fun saveVolumeShortcutConfig(config: VolumeShortcutConfig) {
        val arr = JSONArray()
        config.selectedPcIds.forEach { arr.put(it) }
        prefs.edit()
            .putBoolean(KEY_VOL_SHORTCUT_ENABLED, config.enabled)
            .putString(KEY_VOL_SHORTCUT_BUTTON, config.triggerButton.name)
            .putString(KEY_VOL_SHORTCUT_PC_IDS, arr.toString())
            .apply()
        _volumeShortcutFlow.value = config
    }

    fun toggleVolumeShortcutPc(pcId: String) {
        val current = getVolumeShortcutConfig()
        val updatedIds = if (pcId in current.selectedPcIds) {
            current.selectedPcIds - pcId
        } else {
            current.selectedPcIds + pcId
        }
        saveVolumeShortcutConfig(current.copy(selectedPcIds = updatedIds))
    }

    fun updateSlavePcLastWoken(pcName: String) = synchronized(pcLock) {
        val current = getSlavePcs().toMutableList()
        var updated = false
        for (i in 0 until current.size) {
            if (current[i].name.equals(pcName, ignoreCase = true)) {
                val wasOffline = current[i].isOnline != true
                current[i] = current[i].copy(
                    lastWokenTimestamp = System.currentTimeMillis(),
                    totalWakeCount = current[i].totalWakeCount + 1,
                    isAwaitingWakeOnline = wasOffline
                )
                updated = true
            }
        }
        if (updated) {
            persistSlavePcsToPrefs(current)
            _slavePcsFlow.value = current
        }
    }

    fun updateSlavePcOnlineStatus(pcName: String, isOnline: Boolean, responseTimeMs: Long) {
        var pcToLaunch: SlavePc? = null
        synchronized(pcLock) {
            val now = System.currentTimeMillis()
            val current = getSlavePcs().toMutableList()
            var updated = false
            for (i in 0 until current.size) {
                val pc = current[i]
                if (pc.name.equals(pcName, ignoreCase = true)) {
                    val wasOffline = pc.isOnline != true
                    val shouldLaunch = isOnline && wasOffline && pc.isAwaitingWakeOnline && !pc.launchPackageOnWake.isNullOrBlank()
                    if (shouldLaunch) {
                        pcToLaunch = pc
                    }
                    current[i] = pc.copy(
                        isOnline = isOnline,
                        responseTimeMs = responseTimeMs,
                        lastCheckedTimestamp = now,
                        lastSeenOnlineTimestamp = if (isOnline) now else pc.lastSeenOnlineTimestamp,
                        isAwaitingWakeOnline = if (isOnline) false else pc.isAwaitingWakeOnline
                    )
                    updated = true
                }
            }
            if (updated) {
                persistSlavePcsToPrefs(current)
                _slavePcsFlow.value = current
            }
        }
        if (pcToLaunch != null) {
            triggerAppLaunch(pcToLaunch!!)
        }
    }

    fun triggerAppLaunch(pc: SlavePc): Boolean {
        val pkg = pc.launchPackageOnWake ?: return false
        val appName = pc.launchAppName ?: pkg
        addLog(LogLevel.SUCCESS, "PC '${pc.name}' ligou! A iniciar app: $appName", "AUTO_LAUNCH")
        var started = false
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            if (launchIntent != null) {
                context.startActivity(launchIntent)
                started = true
            } else {
                addLog(LogLevel.WARN, "Não foi possível encontrar intent para iniciar: $pkg", "AUTO_LAUNCH")
            }
        } catch (e: Exception) {
            addLog(LogLevel.WARN, "Aviso ao iniciar $appName: ${e.message}", "AUTO_LAUNCH")
        }
        showAppLaunchNotification(pc)
        return started
    }

    private fun showAppLaunchNotification(pc: SlavePc) {
        val pkg = pc.launchPackageOnWake ?: return
        val appName = pc.launchAppName ?: pkg
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            } ?: return

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getActivity(context, pc.id.hashCode() + 999, launchIntent, flags)
            val notif = NotificationCompat.Builder(context, WolApplication.CHANNEL_ALERTS_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("${pc.name} Ligado!")
                .setContentText("Toque para abrir $appName")
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(pc.id.hashCode() + 999, notif)
        } catch (_: Exception) {}
    }

    // WAKE SCHEDULES (thread-safe via scheduleLock)
    fun getWakeSchedules(): List<WakeSchedule> = synchronized(scheduleLock) {
        val jsonStr = prefs.getString(KEY_WAKE_SCHEDULES, null) ?: return emptyList()
        return try {
            val list = mutableListOf<WakeSchedule>()
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val daysArray = obj.optJSONArray("daysOfWeek")
                val daysSet = mutableSetOf<Int>()
                if (daysArray != null) {
                    for (d in 0 until daysArray.length()) {
                        daysSet.add(daysArray.getInt(d))
                    }
                }
                list.add(
                    WakeSchedule(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        pcName = obj.optString("pcName", ""),
                        hour = obj.optInt("hour", 8),
                        minute = obj.optInt("minute", 0),
                        daysOfWeek = daysSet,
                        isEnabled = obj.optBoolean("isEnabled", true)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistSchedulesToPrefs(schedules: List<WakeSchedule>) {
        val array = JSONArray()
        for (s in schedules) {
            val obj = JSONObject().apply {
                put("id", s.id)
                put("pcName", s.pcName)
                put("hour", s.hour)
                put("minute", s.minute)
                val days = JSONArray()
                s.daysOfWeek.forEach { days.put(it) }
                put("daysOfWeek", days)
                put("isEnabled", s.isEnabled)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_WAKE_SCHEDULES, array.toString()).apply()
    }

    fun saveWakeSchedules(schedules: List<WakeSchedule>) = synchronized(scheduleLock) {
        persistSchedulesToPrefs(schedules)
        _wakeSchedulesFlow.value = schedules
    }

    fun upsertWakeSchedule(schedule: WakeSchedule) {
        synchronized(scheduleLock) {
            val list = getWakeSchedules().toMutableList()
            val idx = list.indexOfFirst { it.id == schedule.id }
            if (idx >= 0) {
                list[idx] = schedule
            } else {
                list.add(schedule)
            }
            persistSchedulesToPrefs(list)
            _wakeSchedulesFlow.value = list
        }
        addLog(LogLevel.INFO, "Agendamento salvo: ${schedule.pcName} às ${schedule.getFormattedTime()}", "SCHEDULE")
    }

    fun markScheduleDisabled(scheduleId: String) = synchronized(scheduleLock) {
        val list = getWakeSchedules().toMutableList()
        val idx = list.indexOfFirst { it.id == scheduleId }
        if (idx >= 0 && list[idx].isEnabled) {
            list[idx] = list[idx].copy(isEnabled = false)
            persistSchedulesToPrefs(list)
            _wakeSchedulesFlow.value = list
        }
    }

    fun deleteWakeSchedule(id: String) = synchronized(scheduleLock) {
        val list = getWakeSchedules().toMutableList()
        list.removeAll { it.id == id }
        persistSchedulesToPrefs(list)
        _wakeSchedulesFlow.value = list
    }

    // SLAVE BATTERY TELEMETRY & MULTI-SLAVE PRESENCE
    fun updateSlaveBattery(info: SlaveBatteryInfo) {
        _slaveBatteryFlow.value = info
    }

    fun updateSlavePresence(info: SlaveBatteryInfo) {
        val key = info.slaveId.ifBlank { "default_slave" }
        synchronized(_slaveStatesFlow) {
            val next = _slaveStatesFlow.value.toMutableMap()
            next[key] = info
            _slaveStatesFlow.value = next
        }
        _slaveBatteryFlow.value = info
    }

    // PER-WIDGET PC MAPPING
    fun getWidgetPcId(widgetId: Int): String? = synchronized(widgetLock) {
        prefs.getString("$KEY_WIDGET_PC_PREFIX$widgetId", null)?.takeIf { it.isNotBlank() }
    }

    fun setWidgetPcId(widgetId: Int, pcId: String?) = synchronized(widgetLock) {
        val key = "$KEY_WIDGET_PC_PREFIX$widgetId"
        if (pcId.isNullOrBlank()) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, pcId).apply()
        }
    }

    fun removeWidgetPcId(widgetId: Int) = synchronized(widgetLock) {
        prefs.edit().remove("$KEY_WIDGET_PC_PREFIX$widgetId").apply()
    }

    // FULL BACKUP / RESTORE
    fun exportFullBackupJson(): String {
        val cfg = getMqttConfig()
        val masterArr = JSONArray()
        getMasterPcs().forEach { pc ->
            masterArr.put(JSONObject().apply {
                put("id", pc.id)
                put("name", pc.name)
                put("isDefault", pc.isDefault)
                if (pc.targetSlaveId.isNotBlank()) put("targetSlaveId", pc.targetSlaveId)
            })
        }
        val slaveArr = JSONArray()
        getSlavePcs().forEach { pc -> slaveArr.put(slavePcToJson(pc)) }
        val schedArr = JSONArray()
        getWakeSchedules().forEach { s ->
            schedArr.put(JSONObject().apply {
                put("id", s.id)
                put("pcName", s.pcName)
                put("hour", s.hour)
                put("minute", s.minute)
                val days = JSONArray()
                s.daysOfWeek.forEach { days.put(it) }
                put("daysOfWeek", days)
                put("isEnabled", s.isEnabled)
            })
        }
        val timing = getTimingConfig()
        return JSONObject().apply {
            put("backupVersion", 1)
            put("exportedAt", System.currentTimeMillis())
            put("role", getRole().name)
            put("mqtt", JSONObject().apply {
                put("brokerHost", cfg.brokerHost)
                put("brokerPort", cfg.brokerPort)
                put("useSsl", cfg.useSsl)
                put("username", cfg.username)
                put("password", cfg.password)
                put("commandTopic", cfg.commandTopic)
                put("statusTopic", cfg.statusTopic)
                put("sharedSecret", cfg.sharedSecret)
                put("deviceLabel", cfg.deviceLabel)
                put("requireDeepLinkToken", cfg.requireDeepLinkToken)
                put("deepLinkToken", cfg.deepLinkToken)
            })
            put("timing", JSONObject().apply {
                put("intervalSeconds", timing.intervalSeconds)
                put("isAutoCheckEnabled", timing.isAutoCheckEnabled)
                put("timeoutMs", timing.timeoutMs)
            })
            put("masterPcs", masterArr)
            put("slavePcs", slaveArr)
            put("wakeSchedules", schedArr)
        }.toString(2)
    }

    fun importFullBackupJson(raw: String): Result<String> {
        return try {
            val root = JSONObject(raw.trim())
            var summaryParts = mutableListOf<String>()

            root.optJSONObject("mqtt")?.let { m ->
                val current = getMqttConfig()
                saveMqttConfig(
                    current.copy(
                        brokerHost = m.optString("brokerHost", current.brokerHost),
                        brokerPort = m.optInt("brokerPort", current.brokerPort),
                        useSsl = m.optBoolean("useSsl", current.useSsl),
                        username = m.optString("username", current.username),
                        password = m.optString("password", current.password),
                        commandTopic = m.optString("commandTopic", current.commandTopic),
                        statusTopic = m.optString("statusTopic", current.statusTopic),
                        sharedSecret = m.optString("sharedSecret", current.sharedSecret),
                        deviceLabel = m.optString("deviceLabel", current.deviceLabel),
                        requireDeepLinkToken = m.optBoolean("requireDeepLinkToken", current.requireDeepLinkToken),
                        deepLinkToken = m.optString("deepLinkToken", current.deepLinkToken)
                    )
                )
                summaryParts.add("MQTT")
            }

            root.optJSONObject("timing")?.let { t ->
                saveTimingConfig(
                    StatusTimingConfig(
                        intervalSeconds = t.optInt("intervalSeconds", 10),
                        isAutoCheckEnabled = t.optBoolean("isAutoCheckEnabled", true),
                        timeoutMs = t.optInt("timeoutMs", 1200)
                    )
                )
            }

            root.optJSONArray("masterPcs")?.let { arr ->
                val imported = mutableListOf<MasterPc>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    imported.add(
                        MasterPc(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", "PC $i"),
                            isDefault = obj.optBoolean("isDefault", i == 0),
                            targetSlaveId = obj.optString("targetSlaveId", "")
                        )
                    )
                }
                if (imported.isNotEmpty()) {
                    if (imported.none { it.isDefault }) imported[0] = imported[0].copy(isDefault = true)
                    saveMasterPcs(imported)
                    summaryParts.add("${imported.size} Master PC(s)")
                }
            }

            root.optJSONArray("slavePcs")?.let { arr ->
                val imported = mutableListOf<SlavePc>()
                for (i in 0 until arr.length()) {
                    imported.add(parseSlavePcJson(arr.getJSONObject(i), i))
                }
                if (imported.isNotEmpty()) {
                    saveSlavePcs(imported)
                    summaryParts.add("${imported.size} Slave PC(s)")
                }
            }

            root.optJSONArray("wakeSchedules")?.let { arr ->
                val imported = mutableListOf<WakeSchedule>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val daysArr = obj.optJSONArray("daysOfWeek")
                    val days = mutableSetOf<Int>()
                    if (daysArr != null) {
                        for (d in 0 until daysArr.length()) days.add(daysArr.getInt(d))
                    }
                    imported.add(
                        WakeSchedule(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            pcName = obj.optString("pcName", ""),
                            hour = obj.optInt("hour", 8),
                            minute = obj.optInt("minute", 0),
                            daysOfWeek = days,
                            isEnabled = obj.optBoolean("isEnabled", true)
                        )
                    )
                }
                saveWakeSchedules(imported)
                summaryParts.add("${imported.size} agendamento(s)")
            }

            val summary = if (summaryParts.isEmpty()) "Backup lido sem alterações." else "Importado: ${summaryParts.joinToString(", ")}"
            addLog(LogLevel.SUCCESS, summary, "BACKUP")
            Result.success(summary)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // STATE NOTIFICATION
    private fun showStateChangeNotification(pcName: String, isOnline: Boolean) {
        if (!isNotifyOnStatusChange()) return
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val isEnglish = getLanguage() == AppLanguage.EN
            val title = if (isOnline) {
                if (isEnglish) "$pcName is ONLINE!" else "$pcName está LIGADO!"
            } else {
                if (isEnglish) "$pcName is OFFLINE" else "$pcName DESLIGOU"
            }
            val text = if (isOnline) {
                if (isEnglish) "The computer responded successfully on the local network." else "O computador respondeu com sucesso aos pings na rede local."
            } else {
                if (isEnglish) "The computer stopped responding on the network." else "O computador deixou de responder na rede."
            }

            val notif = NotificationCompat.Builder(context, WolApplication.CHANNEL_ALERTS_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(pcName.hashCode(), notif)
        } catch (_: Exception) {}
    }

    fun addLog(level: LogLevel, message: String, source: String = "SYSTEM") {
        val entry = LogEntry(
            timestamp = System.currentTimeMillis(),
            level = level,
            source = source,
            message = message
        )
        synchronized(logLock) {
            val current = _logsFlow.value.toMutableList()
            current.add(0, entry)
            while (current.size > MAX_LOG_ENTRIES) {
                current.removeAt(current.size - 1)
            }
            _logsFlow.value = current
        }
    }

    fun clearLogs() {
        synchronized(logLock) {
            _logsFlow.value = emptyList()
        }
    }

    companion object {
        const val MAX_LOG_ENTRIES = 100

        private const val KEY_APP_ROLE = "key_app_role"
        private const val KEY_BROKER_HOST = "key_broker_host"
        private const val KEY_BROKER_PORT = "key_broker_port"
        private const val KEY_CLIENT_ID = "key_client_id"
        private const val KEY_USERNAME = "key_username"
        private const val KEY_PASSWORD = "key_password"
        private const val KEY_USE_SSL = "key_use_ssl"
        private const val KEY_CMD_TOPIC = "key_cmd_topic"
        private const val KEY_STATUS_TOPIC = "key_status_topic"
        private const val KEY_DEVICE_LABEL = "key_device_label"
        private const val KEY_REQUIRE_DEEP_LINK_TOKEN = "key_require_deep_link_token"
        private const val KEY_SECURE_PASSWORD = "sec_mqtt_password"
        private const val KEY_SECURE_SHARED_SECRET = "sec_shared_secret"
        private const val KEY_SECURE_DEEP_LINK_TOKEN = "sec_deep_link_token"
        private const val KEY_MASTER_PCS = "key_master_pcs_v3"
        private const val KEY_SLAVE_PCS = "key_slave_pcs_v3"
        private const val KEY_KEEP_SCREEN_ON = "key_keep_screen_on"
        private const val KEY_SCREEN_ORIENTATION = "key_screen_orientation"
        private const val KEY_CHECK_INTERVAL = "key_check_interval"
        private const val KEY_AUTO_CHECK = "key_auto_check"
        private const val KEY_CHECK_TIMEOUT = "key_check_timeout"
        private const val KEY_NOTIFY_STATUS_CHANGE = "key_notify_status_change"
        private const val KEY_WAKE_SCHEDULES = "key_wake_schedules"
        private const val KEY_APP_LANGUAGE = "key_app_language"
        private const val KEY_COLOR_THEME = "key_color_theme"
        private const val KEY_FULL_SCREEN = "key_full_screen"
        private const val KEY_MASTER_BG_SERVICE = "key_master_bg_service"
        private const val KEY_VOL_SHORTCUT_ENABLED = "key_vol_shortcut_enabled"
        private const val KEY_VOL_SHORTCUT_BUTTON = "key_vol_shortcut_button"
        private const val KEY_VOL_SHORTCUT_PC_IDS = "key_vol_shortcut_pc_ids"
        private const val KEY_WIDGET_PC_PREFIX = "key_widget_pc_"

        @Volatile
        private var INSTANCE: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppPreferences(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun resetForTesting() {
            INSTANCE = null
        }
    }
}
