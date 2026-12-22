package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.MasterPc
import com.example.model.MqttConfig
import com.example.model.MqttConnectionState
import com.example.model.QrSyncData
import com.example.model.RemotePowerAction
import com.example.model.ScreenOrientationMode
import com.example.model.SlaveBatteryInfo
import com.example.model.WakeSchedule
import com.example.mqtt.MasterAckBanner
import com.example.mqtt.MqttProtocol
import com.example.mqtt.SharedMqttHub
import com.example.widget.WolMasterWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MasterViewModel(application: Application) : AndroidViewModel(application) {

    val appPrefs: AppPreferences = AppPreferences.getInstance(application)
    val hub: SharedMqttHub = SharedMqttHub.getInstance(application)

    val mqttConfig: StateFlow<MqttConfig> = appPrefs.mqttConfigFlow
    val masterPcs: StateFlow<List<MasterPc>> = appPrefs.masterPcsFlow
    val logs: StateFlow<List<LogEntry>> = appPrefs.logsFlow
    val schedules: StateFlow<List<WakeSchedule>> = appPrefs.wakeSchedulesFlow
    val connectionState: StateFlow<MqttConnectionState> = hub.connectionState
    val lastAck: StateFlow<MasterAckBanner?> = hub.lastAckFlow
    val slaveStates: StateFlow<Map<String, SlaveBatteryInfo>> = appPrefs.slaveStatesFlow
    val keepScreenOn: StateFlow<Boolean> = appPrefs.keepScreenOnFlow
    val orientationMode: StateFlow<ScreenOrientationMode> = appPrefs.screenOrientationFlow
    val isFullScreen: StateFlow<Boolean> = appPrefs.fullScreenFlow

    private val _triggerAnimation = MutableStateFlow(false)
    val triggerAnimation: StateFlow<Boolean> = _triggerAnimation.asStateFlow()

    private val _lastSentMessage = MutableStateFlow<String?>(null)
    val lastSentMessage: StateFlow<String?> = _lastSentMessage.asStateFlow()

    private val _isCheckingStatus = MutableStateFlow(false)
    val isCheckingStatus: StateFlow<Boolean> = _isCheckingStatus.asStateFlow()

    fun onScreenActive(active: Boolean) {
        hub.setUiActive(active)
    }

    fun reconnect() {
        hub.reconnectNow()
    }

    fun clearFeedback() {
        _lastSentMessage.value = null
        hub.clearAck()
    }

    fun sendWakeCommand(pc: MasterPc) {
        _triggerAnimation.value = true
        viewModelScope.launch {
            val cfg = appPrefs.getMqttConfig()
            val payload = MqttProtocol.buildWakeCommand(
                pcName = pc.name,
                senderId = cfg.clientId,
                targetSlaveId = pc.targetSlaveId,
                sharedSecret = cfg.sharedSecret
            )
            val success = hub.publish(cfg.commandTopic, payload)
            if (success) {
                _lastSentMessage.value = "Ordem WoL enviada para '${pc.name}'"
                appPrefs.updateMasterPcLastWoken(pc.name)
                WolMasterWidgetProvider.updateAllWidgets(getApplication())
                appPrefs.addLog(LogLevel.INFO, "Comando WoL enviado para '${pc.name}'", "MASTER")
            } else {
                _lastSentMessage.value = "Falha ao enviar: verifique ligação ao broker MQTT"
                appPrefs.addLog(LogLevel.ERROR, "Falha ao enviar WoL: Broker não ligado", "MASTER")
            }
            delay(1200)
            _triggerAnimation.value = false
        }
    }

    fun sendRemotePower(pc: MasterPc, action: RemotePowerAction) {
        viewModelScope.launch {
            val cfg = appPrefs.getMqttConfig()
            val payload = MqttProtocol.buildRemotePowerCommand(
                action = action,
                pcName = pc.name,
                senderId = cfg.clientId,
                targetSlaveId = pc.targetSlaveId,
                sharedSecret = cfg.sharedSecret
            )
            val ok = hub.publish(cfg.commandTopic, payload)
            if (ok) {
                _lastSentMessage.value = "Ordem '${action.wireName}' enviada para '${pc.name}'"
                appPrefs.addLog(LogLevel.INFO, "Ordem remota '${action.wireName}' enviada para '${pc.name}'", "POWER")
            } else {
                _lastSentMessage.value = "Falha ao enviar '${action.wireName}': broker não ligado"
                appPrefs.addLog(LogLevel.ERROR, "Falha ao enviar '${action.wireName}' para '${pc.name}'", "POWER")
            }
        }
    }

    fun requestCheckStatus(pcName: String = "") {
        _isCheckingStatus.value = true
        viewModelScope.launch {
            appPrefs.setMasterPcChecking(pcName, true)
            val cfg = appPrefs.getMqttConfig()
            val targetSlaveId = if (pcName.isNotBlank()) {
                appPrefs.getMasterPcs().firstOrNull { it.name.equals(pcName, ignoreCase = true) }?.targetSlaveId.orEmpty()
            } else ""

            val payload = MqttProtocol.buildCheckStatusCommand(
                pcName = pcName,
                senderId = cfg.clientId,
                targetSlaveId = targetSlaveId,
                sharedSecret = cfg.sharedSecret
            )
            hub.publish(cfg.commandTopic, payload)
            _lastSentMessage.value = if (pcName.isNotEmpty()) {
                "Pedido de verificação enviado para '$pcName'"
            } else {
                "Pedido de verificação enviado para todos os PCs"
            }
            appPrefs.addLog(LogLevel.INFO, "Solicitada verificação ao Slave via MQTT: ${if (pcName.isNotEmpty()) pcName else "Todos"}", "STATUS")

            delay(3000)
            appPrefs.clearAllChecking()
            _isCheckingStatus.value = false
        }
    }

    fun sendPingCommand(targetSlaveId: String = "") {
        viewModelScope.launch {
            val cfg = appPrefs.getMqttConfig()
            val payload = MqttProtocol.buildPingCommand(
                senderId = cfg.clientId,
                targetSlaveId = targetSlaveId,
                sharedSecret = cfg.sharedSecret
            )
            val ok = hub.publish(cfg.commandTopic, payload)
            if (ok) {
                appPrefs.addLog(LogLevel.INFO, "Ping enviado ao Slave via MQTT", "PING")
            }
        }
    }

    fun sendBroadcastWakeAll() {
        viewModelScope.launch {
            val pcs = appPrefs.getMasterPcs()
            val cfg = appPrefs.getMqttConfig()
            for (pc in pcs) {
                val payload = MqttProtocol.buildWakeCommand(
                    pcName = pc.name,
                    senderId = cfg.clientId,
                    targetSlaveId = pc.targetSlaveId,
                    sharedSecret = cfg.sharedSecret
                )
                hub.publish(cfg.commandTopic, payload)
                appPrefs.updateMasterPcLastWoken(pc.name)
                delay(250)
            }
            WolMasterWidgetProvider.updateAllWidgets(getApplication())
            appPrefs.addLog(LogLevel.SUCCESS, "WoL transmitido para todos os PCs (${pcs.size})", "BROADCAST")
        }
    }

    fun importQrSync(data: QrSyncData) {
        val current = appPrefs.getMqttConfig()
        appPrefs.saveMqttConfig(
            current.copy(
                brokerHost = data.broker,
                brokerPort = data.port,
                useSsl = data.useSsl,
                username = data.username.ifBlank { current.username },
                password = data.password.ifBlank { current.password },
                commandTopic = data.cmdTopic,
                statusTopic = data.statusTopic,
                sharedSecret = data.sharedSecret.ifBlank { current.sharedSecret }
            )
        )
        val existing = appPrefs.getMasterPcs()
        data.pcs.forEach { pcName ->
            if (existing.none { it.name.equals(pcName, ignoreCase = true) }) {
                appPrefs.upsertMasterPc(MasterPc(name = pcName, isDefault = appPrefs.getMasterPcs().isEmpty()))
            }
        }
        WolMasterWidgetProvider.updateAllWidgets(getApplication())
    }
}
