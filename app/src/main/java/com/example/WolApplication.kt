package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class WolApplication : Application() {
    companion object {
        const val CHANNEL_ID = "wol_slave_channel"
        const val CHANNEL_NAME = "WoL Slave MQTT Service"
        const val CHANNEL_ALERTS_ID = "wol_alerts_channel"
        const val CHANNEL_ALERTS_NAME = "WoL Alertas de Estado"
        const val CHANNEL_WAKE_LAUNCH_ID = "wol_wake_launch_channel"
        const val CHANNEL_WAKE_LAUNCH_NAME = "WoL Atalho de Ecrã Bloqueado"
        lateinit var instance: WolApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val slaveChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notificação contínua do serviço Slave para escutar comandos MQTT e enviar Magic Packets"
                setShowBadge(false)
            }
            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS_ID,
                CHANNEL_ALERTS_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notificações quando o estado de um PC é alterado (Ligado / Desligado)"
                setShowBadge(true)
            }
            val wakeLaunchChannel = NotificationChannel(
                CHANNEL_WAKE_LAUNCH_ID,
                CHANNEL_WAKE_LAUNCH_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Permite abrir a aplicação ao acionar o atalho de volume com o ecrã bloqueado"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(slaveChannel)
            manager?.createNotificationChannel(alertsChannel)
            manager?.createNotificationChannel(wakeLaunchChannel)
        }
    }
}
