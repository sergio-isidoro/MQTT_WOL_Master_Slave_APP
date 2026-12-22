package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.WolApplication
import com.example.data.AppPreferences
import com.example.model.LogLevel
import com.example.model.MqttConnectionState
import com.example.mqtt.SharedMqttHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Foreground Service that keeps the shared Master MQTT hub active in the background
 * without opening a duplicate MQTT connection alongside MasterScreen.
 */
class WolMasterService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var appPrefs: AppPreferences
    private lateinit var hub: SharedMqttHub

    override fun onCreate() {
        super.onCreate()
        appPrefs = AppPreferences.getInstance(this)
        hub = SharedMqttHub.getInstance(this)

        startInForeground("A monitorizar estado dos computadores em 2º plano...")
        _isRunning.value = true
        hub.setServiceActive(true)

        appPrefs.addLog(LogLevel.INFO, "Serviço Master iniciado em 2º plano (ligação partilhada)", "MASTER_SVC")

        scope.launch {
            hub.connectionState.collect { state ->
                _masterConnectionState.value = state
                when (state) {
                    MqttConnectionState.CONNECTED -> updateNotification("Ligado ao broker • Notificações ativas")
                    MqttConnectionState.CONNECTING -> updateNotification("A ligar ao broker MQTT...")
                    MqttConnectionState.ERROR -> updateNotification("Aviso: Falha ao ligar ao broker MQTT")
                    MqttConnectionState.DISCONNECTED -> updateNotification("Desconectado do broker MQTT")
                }
            }
        }
    }

    private fun startInForeground(statusText: String) {
        val notification = buildNotification(statusText)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (_: Exception) {}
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
            .setContentTitle("MQTT WoL Master Ativo")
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

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        hub.setServiceActive(false)
        _masterConnectionState.value = hub.connectionState.value
        scope.cancel()
        appPrefs.addLog(LogLevel.INFO, "Serviço Master em 2º plano encerrado", "MASTER_SVC")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 2002
        const val ACTION_STOP = "com.example.service.STOP_MASTER"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _masterConnectionState = MutableStateFlow(MqttConnectionState.DISCONNECTED)
        val masterConnectionState: StateFlow<MqttConnectionState> = _masterConnectionState.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, WolMasterService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WolMasterService::class.java).apply {
                action = ACTION_STOP
            }
            context.stopService(intent)
        }
    }
}
