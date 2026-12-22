package com.example.model

enum class AppRole {
    UNSET,
    MASTER,
    SLAVE
}

enum class MqttConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class ScreenOrientationMode {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}

enum class AppLanguage(val code: String, val displayName: String) {
    PT_PT("pt-PT", "Português"),
    EN("en", "English"),
    ES("es", "Español"),
    FR("fr", "Français"),
    DE("de", "Deutsch"),
    IT("it", "Italiano")
}

enum class AppColorTheme(val displayName: String, val primaryHex: Long) {
    CYBER_CYAN("Cyber Cyan", 0xFF00E5FF),
    EMERALD_MATRIX("Emerald Matrix", 0xFF00E676),
    SUNSET_AMBER("Sunset Amber", 0xFFFF9100),
    ELECTRIC_PURPLE("Electric Purple", 0xFFD500F9),
    CRIMSON_RED("Crimson Red", 0xFFFF1744),
    MIDNIGHT_OLED("Midnight OLED", 0xFF80D8FF)
}

data class MqttConfig(
    val brokerHost: String = "broker.emqx.io",
    val brokerPort: Int = 1883,
    val clientId: String = "",
    val username: String = "",
    val password: String = "",
    val useSsl: Boolean = false,
    val commandTopic: String = "wol/command",
    val statusTopic: String = "wol/status",
    val sharedSecret: String = "",
    val deviceLabel: String = "",
    val requireDeepLinkToken: Boolean = false,
    val deepLinkToken: String = ""
)

enum class RemotePowerAction(val wireName: String) {
    SHUTDOWN("shutdown"),
    REBOOT("reboot"),
    SLEEP("sleep");

    companion object {
        fun fromWireName(raw: String): RemotePowerAction? =
            entries.firstOrNull { it.wireName.equals(raw.trim(), ignoreCase = true) }
    }
}

// Master stores the PC Name plus received live Online/Offline status & Boot Statistics
data class MasterPc(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "PC Gamer",
    val isDefault: Boolean = true,
    val lastWokenTimestamp: Long? = null,
    val isOnline: Boolean? = null, // null = Desconhecido, true = Ligado, false = Desligado
    val responseTimeMs: Long? = null,
    val lastCheckedTimestamp: Long? = null,
    val isChecking: Boolean = false,
    // Boot-Time & Uptime statistics
    val wakeRequestedAt: Long? = null,
    val lastBootDurationSeconds: Long? = null,
    val lastSeenOnlineTimestamp: Long? = null,
    val totalWakeCount: Int = 0,
    val successfulWakeCount: Int = 0,
    // Optional target Slave ID/label (empty = any Slave)
    val targetSlaveId: String = ""
)

// Slave stores technical network config (Name, MAC, Broadcast IP, IP local para ping, Port)
data class SlavePc(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "PC Gamer",
    val macAddress: String = "00:11:22:33:44:55",
    val broadcastIp: String = "255.255.255.255",
    val ipAddress: String = "192.168.1.100", // IP local do PC para verificação de status Ligado/Desligado
    val checkPort: Int = 0, // 0 = ICMP + sondagem inteligente de portas padrão (445, 135, 80, 22)
    val port: Int = 9,
    val lastWokenTimestamp: Long? = null,
    val isOnline: Boolean? = null,
    val responseTimeMs: Long? = null,
    val lastCheckedTimestamp: Long? = null,
    val lastSeenOnlineTimestamp: Long? = null,
    val totalWakeCount: Int = 0,
    // Auto-launch App on transition to Online after Magic Packet
    val launchPackageOnWake: String? = null,
    val launchAppName: String? = null,
    val isAwaitingWakeOnline: Boolean = false,
    // Optional local HTTP webhook for Shutdown / Reboot / Sleep
    val remotePowerBaseUrl: String = "",
    val remotePowerToken: String = ""
)

// Installed App model for selection in Slave PC configuration
data class InstalledAppInfo(
    val packageName: String,
    val appName: String
)

// Local Network Device Discovery result (Melhoria 1)
data class DiscoveredDevice(
    val ip: String,
    val mac: String = "",
    val hostname: String = "",
    val isReachable: Boolean = true,
    val isAlreadyConfigured: Boolean = false
)

// Wake Schedule definition (Melhoria 6)
data class WakeSchedule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val pcName: String,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Set<Int> = emptySet(), // 1 = Dom, 2 = Seg, ..., 7 = Sáb. Vazio = Executa apenas 1x
    val isEnabled: Boolean = true
) {
    fun isOneShot(): Boolean = daysOfWeek.isEmpty()

    fun getFormattedTime(): String = String.format("%02d:%02d", hour, minute)

    fun getDaysDescription(): String = getDaysDescription(isEnglish = false)

    fun getDaysDescription(strings: com.example.util.AppStrings): String {
        if (daysOfWeek.isEmpty()) return strings.scheduleOnce
        if (daysOfWeek.size == 7) return strings.scheduleEveryDay
        if (daysOfWeek == setOf(2, 3, 4, 5, 6)) return strings.scheduleWeekdays
        if (daysOfWeek == setOf(1, 7)) return strings.scheduleWeekends
        val dayNames = mapOf(
            1 to strings.daySun,
            2 to strings.dayMon,
            3 to strings.dayTue,
            4 to strings.dayWed,
            5 to strings.dayThu,
            6 to strings.dayFri,
            7 to strings.daySat
        )
        return daysOfWeek.sorted().mapNotNull { dayNames[it] }.joinToString(", ")
    }

    fun getDaysDescription(isEnglish: Boolean): String {
        if (daysOfWeek.isEmpty()) return if (isEnglish) "Once" else "Uma vez"
        if (daysOfWeek.size == 7) return if (isEnglish) "Every day" else "Todos os dias"
        if (daysOfWeek == setOf(2, 3, 4, 5, 6)) return if (isEnglish) "Weekdays (Mon-Fri)" else "Dias úteis (Seg-Sex)"
        if (daysOfWeek == setOf(1, 7)) return if (isEnglish) "Weekends (Sat-Sun)" else "Fim de semana (Sáb-Dom)"
        val dayNames = if (isEnglish) {
            mapOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat")
        } else {
            mapOf(1 to "Dom", 2 to "Seg", 3 to "Ter", 4 to "Qua", 5 to "Qui", 6 to "Sex", 7 to "Sáb")
        }
        return daysOfWeek.sorted().mapNotNull { dayNames[it] }.joinToString(", ")
    }
}

// Slave Hardware & Battery State reported to Master
data class SlaveBatteryInfo(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val wifiSsid: String = "",
    val isLowBatteryThrottled: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    val slaveId: String = "",
    val slaveLabel: String = "",
    val isOnline: Boolean = false
)

data class StatusTimingConfig(
    val intervalSeconds: Int = 10, // 5s, 10s, 30s, 60s ou 0 (manual)
    val isAutoCheckEnabled: Boolean = true,
    val timeoutMs: Int = 1200
)

data class WolCommandPayload(
    val action: String = "wake", // "wake", "ping", "check_status"
    val pcName: String = "",
    val senderId: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class WolAckPayload(
    val status: String = "OK", // "OK", "ERROR", "PONG", "STATUS_UPDATE", "SLAVE_HEARTBEAT"
    val action: String = "wake",
    val pcName: String = "",
    val mac: String = "",
    val isOnline: Boolean? = null,
    val responseTimeMs: Long? = null,
    val slaveId: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val message: String = "",
    // Battery and hardware telemetry from Slave (Melhoria 7)
    val slaveBattery: Int? = null,
    val isCharging: Boolean? = null,
    val wifiSsid: String? = null
)

// QR Sync Payload
data class QrSyncData(
    val v: Int = 2,
    val broker: String,
    val port: Int,
    val cmdTopic: String,
    val statusTopic: String,
    val pcs: List<String>,
    val useSsl: Boolean = false,
    val username: String = "",
    val password: String = "",
    val sharedSecret: String = "",
    val fullSlavePcs: List<SlavePc> = emptyList()
)

data class LogEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val level: LogLevel = LogLevel.INFO,
    val source: String = "SYSTEM",
    val message: String = ""
)

enum class LogLevel {
    INFO,
    SUCCESS,
    WARN,
    ERROR
}

enum class VolumeTriggerButton(val label: String) {
    VOLUME_UP("Volume +"),
    VOLUME_DOWN("Volume -"),
    BOTH("Volume + ou -");

    fun localizedLabel(strings: com.example.util.AppStrings): String = when (this) {
        VOLUME_UP -> strings.volumeUp
        VOLUME_DOWN -> strings.volumeDown
        BOTH -> strings.volumeBoth
    }
}

data class VolumeShortcutConfig(
    val enabled: Boolean = false,
    val triggerButton: VolumeTriggerButton = VolumeTriggerButton.VOLUME_UP,
    val selectedPcIds: Set<String> = emptySet()
)
