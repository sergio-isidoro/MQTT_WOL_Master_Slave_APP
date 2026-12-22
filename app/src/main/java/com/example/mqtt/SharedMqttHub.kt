package com.example.mqtt

import android.content.Context
import com.example.data.AppPreferences
import com.example.model.LogLevel
import com.example.model.MqttConfig
import com.example.model.MqttConnectionState
import com.example.widget.WolMasterWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class MasterAckBanner(
    val message: String,
    val isError: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Process-wide singleton MQTT connection hub for the Master role.
 * Ensures MasterScreen and WolMasterService share a single MQTT connection
 * (eliminating dual-client collisions and duplicate message processing).
 */
class SharedMqttHub private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val appPrefs = AppPreferences.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mqttManager = MqttManager(appContext)

    @Volatile
    private var uiActive = false
    @Volatile
    private var serviceActive = false
    @Volatile
    private var connectedConfigSnapshot: MqttConfig? = null

    val connectionState: StateFlow<MqttConnectionState> = mqttManager.connectionState
    val lastError: StateFlow<String?> = mqttManager.lastError

    private val _lastAckFlow = MutableStateFlow<MasterAckBanner?>(null)
    val lastAckFlow: StateFlow<MasterAckBanner?> = _lastAckFlow.asStateFlow()

    init {
        scope.launch {
            appPrefs.mqttConfigFlow.collect { config ->
                if ((uiActive || serviceActive) && connectedConfigSnapshot != config) {
                    connectInternal(config)
                }
            }
        }

        scope.launch {
            mqttManager.incomingMessages.collect { (topic, payload) ->
                val statusTopic = appPrefs.mqttConfigFlow.value.statusTopic
                if (!MqttProtocol.matchesTopic(topic, statusTopic)) return@collect

                val event = MqttProtocol.parseStatusEvent(topic, payload) ?: return@collect
                when (event) {
                    is MqttProtocol.StatusEvent.SlavePresence -> {
                        appPrefs.updateSlavePresence(event.info)
                        val label = event.info.slaveLabel.ifBlank { event.info.slaveId }
                        val level = if (event.info.isOnline) LogLevel.INFO else LogLevel.WARN
                        appPrefs.addLog(
                            level,
                            "Slave '$label': ${if (event.info.isOnline) "ONLINE (${event.info.batteryPercent}%)" else "OFFLINE"}",
                            "PRESENCE"
                        )
                    }
                    is MqttProtocol.StatusEvent.PcStatus -> {
                        event.batteryInfo?.let { appPrefs.updateSlavePresence(it) }
                        appPrefs.updateMasterPcOnlineStatus(event.pcName, event.isOnline, event.responseTimeMs)
                        WolMasterWidgetProvider.updateAllWidgets(appContext)
                        _lastAckFlow.value = MasterAckBanner(
                            message = "[ESTADO] '${event.pcName}': ${if (event.isOnline) "LIGADO (${event.responseTimeMs}ms)" else "DESLIGADO"}",
                            isError = false
                        )
                    }
                    is MqttProtocol.StatusEvent.WakeAck -> {
                        val macSuffix = if (event.mac.isNotBlank() && !event.message.contains(event.mac)) " • MAC: ${event.mac}" else ""
                        _lastAckFlow.value = MasterAckBanner(
                            message = if (event.isError) "[ERRO] ${event.message}" else "[WOL ACK] ${event.message}$macSuffix",
                            isError = event.isError
                        )
                        appPrefs.addLog(
                            if (event.isError) LogLevel.ERROR else LogLevel.SUCCESS,
                            "Resposta do Slave: ${event.message}",
                            "WOL_ACK"
                        )
                        WolMasterWidgetProvider.updateAllWidgets(appContext)
                    }
                    is MqttProtocol.StatusEvent.PowerAck -> {
                        _lastAckFlow.value = MasterAckBanner(
                            message = if (event.isError) "[ERRO ENERGIA] ${event.message}" else "[ENERGIA] ${event.message}",
                            isError = event.isError
                        )
                        appPrefs.addLog(
                            if (event.isError) LogLevel.ERROR else LogLevel.SUCCESS,
                            "Ação ${event.action} em '${event.pcName}': ${event.message}",
                            "POWER"
                        )
                    }
                    is MqttProtocol.StatusEvent.Pong -> {
                        event.batteryInfo?.let { appPrefs.updateSlavePresence(it) }
                        _lastAckFlow.value = MasterAckBanner(
                            message = "[PONG] ${event.message}",
                            isError = false
                        )
                        appPrefs.addLog(LogLevel.SUCCESS, "Resposta PONG de ${event.slaveLabel}: ${event.message}", "PING")
                    }
                    is MqttProtocol.StatusEvent.RawMessage -> {
                        _lastAckFlow.value = MasterAckBanner(
                            message = "[${event.status}] ${event.message}",
                            isError = event.isError
                        )
                        appPrefs.addLog(
                            if (event.isError) LogLevel.ERROR else LogLevel.INFO,
                            "Resposta do Slave: ${event.message}",
                            "ACK"
                        )
                    }
                }
            }
        }
    }

    @Synchronized
    fun setUiActive(active: Boolean) {
        uiActive = active
        reconcileConnection()
    }

    @Synchronized
    fun setServiceActive(active: Boolean) {
        serviceActive = active
        reconcileConnection()
    }

    @Synchronized
    private fun reconcileConnection() {
        if (uiActive || serviceActive) {
            val config = appPrefs.getMqttConfig()
            if (connectedConfigSnapshot != config || connectionState.value == MqttConnectionState.DISCONNECTED) {
                connectInternal(config)
            }
        } else {
            connectedConfigSnapshot = null
            mqttManager.disconnect()
        }
    }

    fun reconnectNow() {
        connectInternal(appPrefs.getMqttConfig())
    }

    private fun connectInternal(config: MqttConfig) {
        connectedConfigSnapshot = config
        val topics = listOf(
            config.statusTopic.trim(),
            MqttProtocol.presenceWildcardTopic(config.statusTopic)
        )
        mqttManager.connect(config, topics, clientIdSuffix = "mst")
    }

    fun clearAck() {
        _lastAckFlow.value = null
    }

    suspend fun publish(topic: String, payload: String, qos: Int = 1, retained: Boolean = false): Boolean {
        return mqttManager.publish(topic, payload, qos, retained)
    }

    /**
     * Publishes a command from short-lived contexts (Widget, AlarmReceiver, TileService, Deep Link).
     * Reuses the active shared connection when already connected, otherwise opens a temporary client
     * and cleanly destroys it in `finally` to prevent coroutine/socket leaks.
     */
    suspend fun publishOneShot(
        context: Context,
        topic: String,
        payload: String,
        qos: Int = 1,
        clientIdSuffix: String = "oneshot"
    ): Boolean {
        if (connectionState.value == MqttConnectionState.CONNECTED) {
            if (mqttManager.publish(topic, payload, qos)) {
                return true
            }
        }
        val config = AppPreferences.getInstance(context).getMqttConfig()
        val tempClient = MqttManager(context.applicationContext)
        return try {
            tempClient.connect(config, emptyList(), clientIdSuffix = clientIdSuffix)
            val state = withTimeoutOrNull(6000L) {
                tempClient.connectionState.first {
                    it == MqttConnectionState.CONNECTED || it == MqttConnectionState.ERROR
                }
            }
            if (state == MqttConnectionState.CONNECTED) {
                val ok = tempClient.publish(topic, payload, qos)
                delay(250L)
                ok
            } else {
                false
            }
        } finally {
            tempClient.destroy()
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: SharedMqttHub? = null

        fun getInstance(context: Context): SharedMqttHub {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SharedMqttHub(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun resetForTesting() {
            INSTANCE?.mqttManager?.destroy()
            INSTANCE = null
        }
    }
}
