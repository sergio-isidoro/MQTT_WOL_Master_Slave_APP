package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.WolApplication
import com.example.data.AppPreferences
import com.example.model.AppRole
import com.example.model.LogLevel
import com.example.model.MqttConnectionState
import com.example.model.SlaveBatteryInfo
import com.example.model.SlavePc
import com.example.mqtt.LwtConfig
import com.example.mqtt.MqttManager
import com.example.mqtt.MqttProtocol
import com.example.util.NetworkUtils
import com.example.util.VolumeWakeCoordinator
import com.example.util.WakeOnLan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

class WolSlaveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var appPrefs: AppPreferences
    private lateinit var mqttManager: MqttManager
    private lateinit var lockHolder: NetworkUtils.LockHolder
    private var periodicCheckJob: Job? = null
    private var burstCheckJob: Job? = null
    private var heartbeatJob: Job? = null
    private var screenOffMediaSession: MediaSession? = null
    private var silentAudioTrack: AudioTrack? = null
    private var isScreenReceiverRegistered = false
    private var isVolumeReceiverRegistered = false
    private var savedMusicVolume: Int = -1
    private var isVolumeArmActive = false
    @Volatile
    private var isAdjustingVolumeInternally = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    mainHandler.post { updateScreenOffVolumeSession(fromScreenOffBroadcast = true) }
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    mainHandler.post { deactivateScreenOffVolumeSession() }
                }
            }
        }
    }

    private val volumeChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_VOLUME_CHANGED) return
            if (!isVolumeArmActive || isAdjustingVolumeInternally) return

            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            if (streamType != AudioManager.STREAM_MUSIC) return

            val newVol = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
            val prevVol = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, -1)
            if (newVol < 0 || prevVol < 0 || newVol == prevVol) return

            val isVolumeUp = newVol > prevVol
            val handled = VolumeWakeCoordinator.handleVolumeButtonClick(
                context = this@WolSlaveService,
                isVolumeUp = isVolumeUp,
                source = "Tecla Volume"
            )
            if (handled) {
                deactivateScreenOffVolumeSession()
            } else {
                // Restore media volume silently so accidental presses of the non-configured key don't alter volume
                restoreVolumeSilently(prevVol)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        appPrefs = AppPreferences.getInstance(this)
        mqttManager = MqttManager(this)
        lockHolder = NetworkUtils.LockHolder(this)
        try {
            lockHolder.acquire("WolSlaveService:Running")
        } catch (_: Exception) {}

        _isRunning.value = true
        appPrefs.addLog(LogLevel.INFO, "Serviço Slave iniciado com monitor de estado e suporte 24/7", "SERVICE")

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("A ligar ao broker MQTT..."),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification("A ligar ao broker MQTT..."))
            }
        } catch (e: Exception) {
            appPrefs.addLog(LogLevel.WARN, "Aviso no startForeground: ${e.message}", "SERVICE")
        }
        setupScreenStateReceiver()
        setupMqttListener()
        startPeriodicStatusCheck()
        startPresenceHeartbeat()
    }

    private fun setupScreenStateReceiver() {
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(screenStateReceiver, filter)
            }
            isScreenReceiverRegistered = true
        } catch (_: Exception) {}

        scope.launch(Dispatchers.Main) {
            appPrefs.volumeShortcutFlow.collect {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (pm?.isInteractive == false) {
                    updateScreenOffVolumeSession(fromScreenOffBroadcast = false)
                } else {
                    deactivateScreenOffVolumeSession()
                }
            }
        }
    }

    private fun updateScreenOffVolumeSession(fromScreenOffBroadcast: Boolean = false) {
        try {
            if (appPrefs.getRole() != AppRole.SLAVE) {
                deactivateScreenOffVolumeSession()
                return
            }
            val cfg = appPrefs.getVolumeShortcutConfig()
            if (!cfg.enabled || cfg.selectedPcIds.isEmpty()) {
                deactivateScreenOffVolumeSession()
                return
            }
            if (!fromScreenOffBroadcast) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (pm?.isInteractive != false) {
                    deactivateScreenOffVolumeSession()
                    return
                }
            }

            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val audioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
            if (audioMode == AudioManager.MODE_IN_CALL ||
                audioMode == AudioManager.MODE_IN_COMMUNICATION ||
                audioMode == AudioManager.MODE_RINGTONE
            ) {
                deactivateScreenOffVolumeSession()
                return
            }

            // Respect active music playback from other apps before starting our silent track
            if (!isVolumeArmActive && audioManager?.isMusicActive == true) {
                deactivateScreenOffVolumeSession()
                return
            }

            // 1. Start silent looping AudioTrack so Android's PhoneWindowManager never drops screen-off volume keys
            if (silentAudioTrack == null) {
                startSilentAudioTrack()
            }

            // 2. Register VOLUME_CHANGED_ACTION fallback and ensure media volume isn't pinned at 0 or max
            if (!isVolumeReceiverRegistered && audioManager != null) {
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                savedMusicVolume = curVol
                if (maxVol >= 2) {
                    val safeVol = when {
                        curVol <= 0 -> 1
                        curVol >= maxVol -> maxVol - 1
                        else -> curVol
                    }
                    if (safeVol != curVol) {
                        restoreVolumeSilently(safeVol)
                    }
                }
                val volFilter = IntentFilter(ACTION_VOLUME_CHANGED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(volumeChangedReceiver, volFilter, Context.RECEIVER_EXPORTED)
                } else {
                    registerReceiver(volumeChangedReceiver, volFilter)
                }
                isVolumeReceiverRegistered = true
            }

            // 3. Activate MediaSession with VolumeProvider on Main Looper
            if (screenOffMediaSession == null) {
                val session = MediaSession(this, "WolSlaveVolumeSession")
                @Suppress("DEPRECATION")
                session.setFlags(
                    MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
                )
                session.setCallback(object : MediaSession.Callback() {}, mainHandler)
                session.setMetadata(
                    MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, "MQTT WoL Slave")
                        .build()
                )
                val state = PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f, SystemClock.elapsedRealtime())
                    .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)
                    .build()
                session.setPlaybackState(state)
                session.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 100, 50) {
                    override fun onAdjustVolume(direction: Int) {
                        if (direction != 0) {
                            val handled = VolumeWakeCoordinator.handleVolumeButtonClick(
                                context = this@WolSlaveService,
                                isVolumeUp = direction > 0,
                                source = "MediaSession"
                            )
                            if (handled) {
                                mainHandler.post { deactivateScreenOffVolumeSession() }
                            }
                        }
                    }
                })
                session.isActive = true
                screenOffMediaSession = session
            }

            isVolumeArmActive = true
        } catch (_: Exception) {}
    }

    private fun startSilentAudioTrack() {
        try {
            val sampleRate = 8000
            val sampleCount = sampleRate // 1 second of 16-bit mono silence
            val silentBuffer = ByteArray(sampleCount * 2) // all zeros = digital silence
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(silentBuffer.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(silentBuffer, 0, silentBuffer.size)
            track.setLoopPoints(0, sampleCount, -1)
            track.setVolume(0f)
            track.play()
            silentAudioTrack = track
        } catch (_: Exception) {
            silentAudioTrack = null
        }
    }

    private fun stopSilentAudioTrack() {
        try {
            silentAudioTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        } catch (_: Exception) {}
        silentAudioTrack = null
    }

    private fun restoreVolumeSilently(targetVolume: Int) {
        if (targetVolume < 0) return
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            isAdjustingVolumeInternally = true
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
            mainHandler.postDelayed({ isAdjustingVolumeInternally = false }, 250L)
        } catch (_: Exception) {
            isAdjustingVolumeInternally = false
        }
    }

    private fun deactivateScreenOffVolumeSession() {
        isVolumeArmActive = false
        if (isVolumeReceiverRegistered) {
            try {
                unregisterReceiver(volumeChangedReceiver)
            } catch (_: Exception) {}
            isVolumeReceiverRegistered = false
        }
        stopSilentAudioTrack()
        try {
            screenOffMediaSession?.let {
                it.isActive = false
                it.release()
            }
        } catch (_: Exception) {}
        screenOffMediaSession = null

        if (savedMusicVolume >= 0) {
            val toRestore = savedMusicVolume
            savedMusicVolume = -1
            restoreVolumeSilently(toRestore)
        }
    }

    private fun getSlaveId(clientId: String = appPrefs.getMqttConfig().clientId): String {
        val base = clientId.trim().ifEmpty { "slave" }
        return if (base.endsWith("_srv")) base else "${base}_srv"
    }

    private fun getSlaveLabel(): String {
        val custom = appPrefs.getMqttConfig().deviceLabel.trim()
        return custom.ifEmpty { Build.MODEL ?: "Slave" }
    }

    private fun buildCurrentBatteryInfo(online: Boolean = true): SlaveBatteryInfo {
        val raw = NetworkUtils.getBatteryInfo(this)
        return raw.copy(
            slaveId = getSlaveId(),
            slaveLabel = getSlaveLabel(),
            isOnline = online
        )
    }

    private fun publishPresence(online: Boolean) {
        val config = appPrefs.getMqttConfig()
        val sId = getSlaveId(config.clientId)
        val sLabel = getSlaveLabel()
        val info = if (online) buildCurrentBatteryInfo(online = true) else null
        if (info != null) {
            appPrefs.updateSlaveBattery(info)
        }
        val topic = MqttProtocol.presenceTopicFor(config.statusTopic, sId)
        val payload = MqttProtocol.buildSlavePresencePayload(online, sId, sLabel, info)
        scope.launch {
            mqttManager.publish(topic, payload, qos = 1, retained = true)
        }
    }

    private fun startPresenceHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(60_000L)
                if (mqttManager.connectionState.value == MqttConnectionState.CONNECTED) {
                    val info = buildCurrentBatteryInfo(online = true)
                    appPrefs.updateSlaveBattery(info)
                    val config = appPrefs.getMqttConfig()
                    val topic = MqttProtocol.presenceTopicFor(config.statusTopic, info.slaveId)
                    val payload = MqttProtocol.buildSlavePresencePayload(true, info.slaveId, info.slaveLabel, info)
                    mqttManager.publish(topic, payload, qos = 1, retained = true)
                }
            }
        }
    }

    private fun setupMqttListener() {
        scope.launch {
            appPrefs.mqttConfigFlow.collectLatest { config ->
                val cmdTopic = config.commandTopic.trim()
                val sId = getSlaveId(config.clientId)
                val sLabel = config.deviceLabel.trim().ifEmpty { Build.MODEL ?: "Slave" }
                val lwt = LwtConfig(
                    topic = MqttProtocol.presenceTopicFor(config.statusTopic, sId),
                    payload = MqttProtocol.buildSlavePresencePayload(online = false, slaveId = sId, slaveLabel = sLabel, batteryInfo = null),
                    qos = 1,
                    retained = true
                )
                mqttManager.connect(config, listOf(cmdTopic), clientIdSuffix = "srv", lwt = lwt)
            }
        }

        var previousState: MqttConnectionState? = null
        scope.launch {
            mqttManager.connectionState.collect { state ->
                _slaveConnectionState.value = state
                _slaveLastError.value = mqttManager.lastError.value
                val brokerHost = appPrefs.mqttConfigFlow.value.brokerHost

                val notificationText = when (state) {
                    MqttConnectionState.CONNECTED -> "Ligado ao MQTT ($brokerHost) • Pronto para ordens WoL"
                    MqttConnectionState.CONNECTING -> "A ligar ao broker $brokerHost..."
                    MqttConnectionState.DISCONNECTED -> "Desligado do MQTT. A aguardar reconexão..."
                    MqttConnectionState.ERROR -> "Erro de conexão MQTT: ${mqttManager.lastError.value ?: "Falha"}"
                }
                updateNotification(notificationText)

                if (state == MqttConnectionState.CONNECTED && previousState != MqttConnectionState.CONNECTED) {
                    publishPresence(online = true)
                }

                if (state != previousState) {
                    previousState = state
                    val level = when (state) {
                        MqttConnectionState.CONNECTED -> LogLevel.SUCCESS
                        MqttConnectionState.ERROR -> LogLevel.ERROR
                        else -> LogLevel.INFO
                    }
                    appPrefs.addLog(level, notificationText, "MQTT")
                }
            }
        }

        scope.launch {
            mqttManager.incomingMessages.collect { (topic, payload) ->
                handleIncomingMessage(topic, payload)
            }
        }
    }

    private fun startPeriodicStatusCheck() {
        periodicCheckJob?.cancel()
        periodicCheckJob = scope.launch {
            while (isActive) {
                val timing = appPrefs.getTimingConfig()
                val batteryInfo = buildCurrentBatteryInfo(online = true)
                appPrefs.updateSlaveBattery(batteryInfo)
                val baseInterval = timing.intervalSeconds
                val effectiveIntervalSec = if (batteryInfo.isLowBatteryThrottled && baseInterval > 0) {
                    (baseInterval * 2).coerceAtLeast(30)
                } else {
                    baseInterval
                }

                if (timing.isAutoCheckEnabled && effectiveIntervalSec > 0) {
                    checkAllPcsStatus(timing.timeoutMs)
                    delay(effectiveIntervalSec * 1000L)
                } else {
                    delay(5000L)
                }
            }
        }
    }

    private val lastConfirmedStates = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private suspend fun checkAllPcsStatus(timeoutMs: Int = 1200) {
        val pcs = appPrefs.getSlavePcs()
        for (pc in pcs) {
            checkAndPublishPcStatus(pc, timeoutMs, isExplicitCheck = false)
        }
    }

    private suspend fun checkAndPublishPcStatus(
        pc: SlavePc,
        timeoutMs: Int = 1200,
        isExplicitCheck: Boolean = false
    ): Pair<Boolean, Long> {
        val (isOnline, responseTimeMs) = NetworkUtils.verifyPcOnlineConfirmed(pc.ipAddress, pc.checkPort, timeoutMs)
        appPrefs.updateSlavePcOnlineStatus(pc.name, isOnline, responseTimeMs)

        val previousState = lastConfirmedStates[pc.name]
        val stateChanged = previousState == null || previousState != isOnline
        lastConfirmedStates[pc.name] = isOnline

        if (stateChanged || isExplicitCheck) {
            val config = appPrefs.getMqttConfig()
            val batteryInfo = buildCurrentBatteryInfo(online = true)
            val statusPayload = MqttProtocol.buildStatusReport(
                pc = pc,
                isOnline = isOnline,
                responseTimeMs = responseTimeMs,
                stateChanged = stateChanged,
                isExplicitCheck = isExplicitCheck,
                slaveId = batteryInfo.slaveId,
                slaveLabel = batteryInfo.slaveLabel,
                batteryInfo = batteryInfo
            )
            mqttManager.publish(config.statusTopic, statusPayload, qos = 0)

            if (stateChanged && previousState != null) {
                appPrefs.addLog(
                    if (isOnline) LogLevel.SUCCESS else LogLevel.INFO,
                    "Transição de estado para '${pc.name}': ${if (isOnline) "LIGADO" else "DESLIGADO"}",
                    "STATUS"
                )
            }
        }

        return Pair(isOnline, responseTimeMs)
    }

    private fun handleIncomingMessage(topic: String, rawPayload: String) {
        val config = appPrefs.getMqttConfig()
        if (!MqttProtocol.matchesTopic(topic, config.commandTopic)) return

        val sId = getSlaveId(config.clientId)
        val sLabel = getSlaveLabel()
        val parsed = MqttProtocol.parseCommand(
            rawPayload = rawPayload,
            ownClientId = config.clientId,
            ownSlaveId = sId,
            ownSlaveLabel = sLabel,
            sharedSecret = config.sharedSecret
        )

        if (parsed is MqttProtocol.CommandParseResult.Ignored) return

        if (parsed is MqttProtocol.CommandParseResult.Unauthorized) {
            appPrefs.addLog(LogLevel.WARN, parsed.reason, "SECURITY")
            scope.launch {
                val errAck = MqttProtocol.buildWakeAck(false, "", "", parsed.reason, sId)
                mqttManager.publish(config.statusTopic, errAck)
            }
            return
        }

        appPrefs.addLog(LogLevel.INFO, "Ordem recebida no tópico '$topic': $rawPayload", "MQTT")

        scope.launch {
            try {
                when (parsed) {
                    is MqttProtocol.CommandParseResult.Ping -> {
                        val wifi = NetworkUtils.getWifiStatus(this@WolSlaveService)
                        val batteryInfo = buildCurrentBatteryInfo(online = true)
                        val pong = MqttProtocol.buildPong(wifi, sId, sLabel, batteryInfo)
                        mqttManager.publish(config.statusTopic, pong)
                        appPrefs.addLog(LogLevel.SUCCESS, "Ping respondido (PONG) para o Master", "MQTT")
                    }
                    is MqttProtocol.CommandParseResult.CheckStatus -> {
                        val slavePcs = appPrefs.getSlavePcs()
                        val targetPcs = if (parsed.pcName.isNotEmpty()) {
                            val matched = MqttProtocol.findMatchingSlavePc(parsed.pcName, slavePcs)
                            if (matched != null) listOf(matched) else slavePcs
                        } else {
                            slavePcs
                        }
                        for (p in targetPcs) {
                            checkAndPublishPcStatus(p, appPrefs.getTimingConfig().timeoutMs, isExplicitCheck = true)
                        }
                        appPrefs.addLog(LogLevel.INFO, "Comando de verificação executado para: ${targetPcs.map { it.name }}", "STATUS")
                    }
                    is MqttProtocol.CommandParseResult.RemotePower -> {
                        val slavePcs = appPrefs.getSlavePcs()
                        val target = MqttProtocol.findMatchingSlavePc(parsed.pcName, slavePcs)
                        if (target == null) {
                            val msg = "PC '${parsed.pcName}' não encontrado no Slave para '${parsed.action.wireName}'."
                            mqttManager.publish(config.statusTopic, MqttProtocol.buildPowerAck(false, parsed.action, parsed.pcName, msg, sId))
                            appPrefs.addLog(LogLevel.ERROR, msg, "POWER")
                            return@launch
                        }
                        val (ok, msg) = NetworkUtils.sendRemotePowerWebhook(
                            baseUrl = target.remotePowerBaseUrl,
                            token = target.remotePowerToken,
                            action = parsed.action
                        )
                        mqttManager.publish(config.statusTopic, MqttProtocol.buildPowerAck(ok, parsed.action, target.name, msg, sId))
                        appPrefs.addLog(if (ok) LogLevel.SUCCESS else LogLevel.ERROR, "${target.name}: $msg", "POWER")
                    }
                    is MqttProtocol.CommandParseResult.Wake -> {
                        wakeAndUnlockScreen()

                        val slavePcs = appPrefs.getSlavePcs()
                        if (slavePcs.isEmpty()) {
                            val msg = "Nenhum PC cadastrado no Slave para despertar! Adicione um PC nas definições do Slave."
                            mqttManager.publish(config.statusTopic, MqttProtocol.buildWakeAck(false, parsed.pcName, "", msg, sId))
                            appPrefs.addLog(LogLevel.ERROR, "Comando rejeitado: Nenhum PC configurado no Slave", "SLAVE")
                            return@launch
                        }

                        val target = MqttProtocol.findMatchingSlavePc(parsed.pcName, slavePcs)
                        if (target == null) {
                            val availableNames = slavePcs.joinToString(", ") { "'${it.name}'" }
                            val msg = "PC '${parsed.pcName}' não coincide com nenhum PC no Slave! PCs disponíveis: $availableNames"
                            mqttManager.publish(config.statusTopic, MqttProtocol.buildWakeAck(false, parsed.pcName, "", msg, sId))
                            appPrefs.addLog(LogLevel.ERROR, msg, "SLAVE")
                            return@launch
                        }

                        val cleanMac = WakeOnLan.cleanMacAddress(target.macAddress)
                        if (!WakeOnLan.isValidMacAddress(cleanMac)) {
                            val msg = "PC '${target.name}' encontrado no Slave, mas o MAC '${target.macAddress}' é inválido."
                            mqttManager.publish(config.statusTopic, MqttProtocol.buildWakeAck(false, target.name, "", msg, sId))
                            appPrefs.addLog(LogLevel.ERROR, msg, "WOL")
                            return@launch
                        }

                        appPrefs.addLog(LogLevel.INFO, "A emitir Magic Packet para '${target.name}' ($cleanMac)...", "WOL")
                        lockHolder.acquireMulticast("WolSlaveService:MagicPacket")
                        val result = try {
                            WakeOnLan.sendMagicPacket(
                                macAddress = cleanMac,
                                broadcastIp = target.broadcastIp,
                                port = target.port
                            )
                        } finally {
                            lockHolder.releaseMulticast()
                        }

                        if (result.success) {
                            appPrefs.updateSlavePcLastWoken(target.name)
                            appPrefs.addLog(LogLevel.SUCCESS, result.message, "WOL")
                            mqttManager.publish(
                                config.statusTopic,
                                MqttProtocol.buildWakeAck(true, target.name, cleanMac, "Magic Packet transmitido para '${target.name}' ($cleanMac)", sId)
                            )

                            burstCheckJob?.cancel()
                            burstCheckJob = scope.launch {
                                for (i in 1..15) {
                                    delay(3000)
                                    val (online, _) = checkAndPublishPcStatus(target, 1000)
                                    if (online) {
                                        appPrefs.addLog(LogLevel.SUCCESS, "PC '${target.name}' iniciou e agora está LIGADO (ONLINE)!", "STATUS")
                                        break
                                    }
                                }
                            }
                        } else {
                            appPrefs.addLog(LogLevel.ERROR, result.message, "WOL")
                            mqttManager.publish(
                                config.statusTopic,
                                MqttProtocol.buildWakeAck(false, target.name, cleanMac, result.message, sId)
                            )
                        }
                    }
                    else -> Unit
                }
            } catch (e: Exception) {
                appPrefs.addLog(LogLevel.ERROR, "Erro ao processar comando: ${e.message}", "SERVICE")
            }
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, launchIntent, flags)

        return NotificationCompat.Builder(this, WolApplication.CHANNEL_ID)
            .setContentTitle("MQTT WoL Slave Ativo")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotification(statusText: String) {
        try {
            val notification = buildNotification(statusText)
            val manager = getSystemService(NOTIFICATION_SERVICE) as? android.app.NotificationManager
            manager?.notify(NOTIFICATION_ID, notification)
        } catch (_: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun wakeAndUnlockScreen() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = pm?.newWakeLock(
                android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP or
                android.os.PowerManager.ON_AFTER_RELEASE,
                "com.example:SlaveWakeScreenLock"
            )
            wakeLock?.acquire(10000L) // 10 seconds wake lock
        } catch (_: Exception) {}

        try {
            val intent = Intent(this@WolSlaveService, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("ACTION_WAKE_SCREEN", true)
            }
            startActivity(intent)
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        _slaveConnectionState.value = MqttConnectionState.DISCONNECTED
        _slaveLastError.value = null
        mainHandler.removeCallbacksAndMessages(null)
        if (isScreenReceiverRegistered) {
            try {
                unregisterReceiver(screenStateReceiver)
            } catch (_: Exception) {}
            isScreenReceiverRegistered = false
        }
        deactivateScreenOffVolumeSession()
        periodicCheckJob?.cancel()
        burstCheckJob?.cancel()
        heartbeatJob?.cancel()
        // Publish retained offline presence before shutting down socket
        try {
            val cfg = appPrefs.getMqttConfig()
            val sId = getSlaveId(cfg.clientId)
            val topic = MqttProtocol.presenceTopicFor(cfg.statusTopic, sId)
            val payload = MqttProtocol.buildSlavePresencePayload(false, sId, getSlaveLabel(), null)
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(800L) {
                    mqttManager.publish(topic, payload, qos = 1, retained = true)
                }
            }
        } catch (_: Exception) {}
        lockHolder.release()
        mqttManager.destroy()
        scope.cancel()
        appPrefs.addLog(LogLevel.WARN, "Serviço Slave encerrado", "SERVICE")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 2001
        const val ACTION_STOP = "com.example.service.STOP_SLAVE"
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        private const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _slaveConnectionState = MutableStateFlow(MqttConnectionState.DISCONNECTED)
        val slaveConnectionState: StateFlow<MqttConnectionState> = _slaveConnectionState.asStateFlow()

        private val _slaveLastError = MutableStateFlow<String?>(null)
        val slaveLastError: StateFlow<String?> = _slaveLastError.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, WolSlaveService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WolSlaveService::class.java).apply {
                action = ACTION_STOP
            }
            context.stopService(intent)
        }
    }
}
