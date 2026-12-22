package com.example.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.data.AppPreferences
import com.example.model.AppRole
import com.example.model.LogLevel
import com.example.mqtt.MqttProtocol
import com.example.mqtt.SharedMqttHub
import com.example.util.AppStrings
import com.example.util.WakeOnLan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android Quick Settings tile allowing 1-tap Wake-on-LAN without opening the app.
 */
@RequiresApi(Build.VERSION_CODES.N)
class WolQuickSettingsTileService : TileService() {

    private var tileScope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val tile = qsTile ?: return
        val appPrefs = AppPreferences.getInstance(this)
        val strings = AppStrings.get(appPrefs.getLanguage())
        val role = appPrefs.getRole()

        tile.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = strings.tileSending
        }
        tile.updateTile()

        val scope = tileScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO).also { tileScope = it }
        scope.launch {
            val statusMsg = when (role) {
                AppRole.MASTER -> {
                    val pc = appPrefs.getMasterPcs().firstOrNull { it.isDefault }
                        ?: appPrefs.getMasterPcs().firstOrNull()
                    if (pc == null) {
                        strings.tileNoPc
                    } else {
                        val cfg = appPrefs.getMqttConfig()
                        val payload = MqttProtocol.buildWakeCommand(
                            pcName = pc.name,
                            senderId = "QUICK_TILE",
                            targetSlaveId = pc.targetSlaveId,
                            sharedSecret = cfg.sharedSecret
                        )
                        val ok = SharedMqttHub.getInstance(this@WolQuickSettingsTileService).publishOneShot(
                            context = this@WolQuickSettingsTileService,
                            topic = cfg.commandTopic,
                            payload = payload,
                            qos = 1,
                            clientIdSuffix = "tile"
                        )
                        if (ok) {
                            appPrefs.updateMasterPcLastWoken(pc.name)
                            appPrefs.addLog(LogLevel.SUCCESS, "Quick Tile: Wake enviado para '${pc.name}'", "TILE")
                            strings.tileSent
                        } else {
                            appPrefs.addLog(LogLevel.ERROR, "Quick Tile: Falha MQTT para '${pc.name}'", "TILE")
                            strings.tileMqttFailed
                        }
                    }
                }
                AppRole.SLAVE -> {
                    val pc = appPrefs.getSlavePcs().firstOrNull()
                    if (pc == null) {
                        strings.tileNoPc
                    } else {
                        val result = WakeOnLan.sendMagicPacket(pc.macAddress, pc.broadcastIp, pc.port)
                        if (result.success) {
                            appPrefs.updateSlavePcLastWoken(pc.name)
                            appPrefs.addLog(LogLevel.SUCCESS, "Quick Tile: Magic Packet para '${pc.name}'", "TILE")
                            strings.tileSent
                        } else {
                            strings.tileWolError
                        }
                    }
                }
                AppRole.UNSET -> strings.tileConfigure
            }

            qsTile?.let { t ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    t.subtitle = statusMsg
                }
                t.state = Tile.STATE_INACTIVE
                t.updateTile()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tileScope?.cancel()
        tileScope = null
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val appPrefs = AppPreferences.getInstance(this)
        val strings = AppStrings.get(appPrefs.getLanguage())
        when (appPrefs.getRole()) {
            AppRole.MASTER -> {
                val pc = appPrefs.getMasterPcs().firstOrNull { it.isDefault }
                    ?: appPrefs.getMasterPcs().firstOrNull()
                tile.label = pc?.name ?: "MQTT WoL"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = when (pc?.isOnline) {
                        true -> strings.online
                        false -> strings.offline
                        null -> "Master"
                    }
                }
                tile.state = if (pc?.isOnline == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            }
            AppRole.SLAVE -> {
                val pc = appPrefs.getSlavePcs().firstOrNull()
                tile.label = pc?.name ?: "MQTT WoL"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Slave WoL"
                }
                tile.state = if (WolSlaveService.isRunning.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            }
            AppRole.UNSET -> {
                tile.label = "MQTT WoL"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = strings.tileConfigure
                }
                tile.state = Tile.STATE_INACTIVE
            }
        }
        tile.updateTile()
    }
}
