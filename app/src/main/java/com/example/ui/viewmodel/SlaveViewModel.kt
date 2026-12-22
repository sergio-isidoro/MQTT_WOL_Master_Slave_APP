package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.MqttConfig
import com.example.model.MqttConnectionState
import com.example.model.QrSyncData
import com.example.model.ScreenOrientationMode
import com.example.model.SlaveBatteryInfo
import com.example.model.SlavePc
import com.example.model.StatusTimingConfig
import com.example.model.VolumeShortcutConfig
import com.example.service.WolSlaveService
import com.example.util.NetworkUtils
import com.example.util.WakeOnLan
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SlaveViewModel(application: Application) : AndroidViewModel(application) {

    val appPrefs: AppPreferences = AppPreferences.getInstance(application)

    val mqttConfig: StateFlow<MqttConfig> = appPrefs.mqttConfigFlow
    val slavePcs: StateFlow<List<SlavePc>> = appPrefs.slavePcsFlow
    val logs: StateFlow<List<LogEntry>> = appPrefs.logsFlow
    val isServiceRunning: StateFlow<Boolean> = WolSlaveService.isRunning
    val serviceConnectionState: StateFlow<MqttConnectionState> = WolSlaveService.slaveConnectionState
    val keepScreenOn: StateFlow<Boolean> = appPrefs.keepScreenOnFlow
    val orientationMode: StateFlow<ScreenOrientationMode> = appPrefs.screenOrientationFlow
    val timingConfig: StateFlow<StatusTimingConfig> = appPrefs.timingConfigFlow
    val isFullScreen: StateFlow<Boolean> = appPrefs.fullScreenFlow
    val volumeShortcutConfig: StateFlow<VolumeShortcutConfig> = appPrefs.volumeShortcutFlow
    val batteryInfo: StateFlow<SlaveBatteryInfo> = appPrefs.slaveBatteryFlow

    private val _testingPcId = MutableStateFlow<String?>(null)
    val testingPcId: StateFlow<String?> = _testingPcId.asStateFlow()

    private val _checkingPcId = MutableStateFlow<String?>(null)
    val checkingPcId: StateFlow<String?> = _checkingPcId.asStateFlow()

    private val _localTestMessage = MutableStateFlow<String?>(null)
    val localTestMessage: StateFlow<String?> = _localTestMessage.asStateFlow()

    fun clearMessage() {
        _localTestMessage.value = null
    }

    fun setLocalMessage(message: String?) {
        _localTestMessage.value = message
    }

    fun testLocalMagicPacket(pc: SlavePc) {
        _testingPcId.value = pc.id
        viewModelScope.launch {
            appPrefs.addLog(LogLevel.INFO, "A enviar teste local de Magic Packet para '${pc.name}'...", "WOL")
            val lockHolder = NetworkUtils.LockHolder(getApplication())
            lockHolder.acquireMulticast("SlaveViewModel:TestWoL")
            val result = try {
                WakeOnLan.sendMagicPacket(
                    macAddress = pc.macAddress,
                    broadcastIp = pc.broadcastIp,
                    port = pc.port
                )
            } finally {
                lockHolder.releaseMulticast()
            }
            _localTestMessage.value = result.message
            if (result.success) {
                appPrefs.updateSlavePcLastWoken(pc.name)
                appPrefs.addLog(LogLevel.SUCCESS, result.message, "WOL")
            } else {
                appPrefs.addLog(LogLevel.ERROR, result.message, "WOL")
            }
            delay(1500)
            _testingPcId.value = null
        }
    }

    fun checkSinglePcOnline(pc: SlavePc, onAutoLaunchFeedback: (String) -> Unit = {}) {
        _checkingPcId.value = pc.id
        viewModelScope.launch {
            val wasAlreadyOnline = pc.isOnline == true
            val (isOnline, responseTimeMs) = NetworkUtils.checkPcOnline(pc.ipAddress, pc.checkPort, timingConfig.value.timeoutMs)
            appPrefs.updateSlavePcOnlineStatus(pc.name, isOnline, responseTimeMs)
            _localTestMessage.value = "PC '${pc.name}' (${pc.ipAddress}): ${if (isOnline) "LIGADO (${responseTimeMs}ms)" else "DESLIGADO"}"

            if (wasAlreadyOnline || isOnline) {
                if (!pc.launchPackageOnWake.isNullOrBlank()) {
                    val launched = appPrefs.triggerAppLaunch(pc)
                    if (launched) {
                        onAutoLaunchFeedback("A abrir ${pc.launchAppName ?: pc.launchPackageOnWake}...")
                    } else {
                        onAutoLaunchFeedback("PC Ligado! App '${pc.launchAppName ?: pc.launchPackageOnWake}' não instalada.")
                    }
                } else {
                    onAutoLaunchFeedback("PC Ligado! (Nenhuma app configurada para auto-abrir)")
                }
            }
            delay(1000)
            _checkingPcId.value = null
        }
    }

    fun testAllSlavePcs() {
        viewModelScope.launch {
            val pcs = appPrefs.getSlavePcs()
            appPrefs.addLog(LogLevel.INFO, "A disparar teste WoL para todos os PCs (${pcs.size})...", "WOL")
            val lockHolder = NetworkUtils.LockHolder(getApplication())
            lockHolder.acquireMulticast("SlaveViewModel:TestAll")
            var count = 0
            try {
                pcs.forEach { pc ->
                    WakeOnLan.sendMagicPacket(pc.macAddress, pc.broadcastIp, pc.port)
                    count++
                    delay(120)
                }
            } finally {
                lockHolder.releaseMulticast()
            }
            _localTestMessage.value = "Pacotes WoL enviados para todos os $count PCs!"
            appPrefs.addLog(LogLevel.SUCCESS, "WoL emitido para $count PCs no Slave", "WOL")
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
        if (data.fullSlavePcs.isNotEmpty()) {
            val currentPcs = appPrefs.getSlavePcs().toMutableList()
            data.fullSlavePcs.forEach { imported ->
                val idx = currentPcs.indexOfFirst { it.id == imported.id || it.name.equals(imported.name, ignoreCase = true) }
                if (idx >= 0) {
                    currentPcs[idx] = imported
                } else {
                    currentPcs.add(imported)
                }
            }
            appPrefs.saveSlavePcs(currentPcs)
        }
    }
}
