package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.AppPreferences
import com.example.model.AppRole
import com.example.model.LogLevel
import com.example.service.WolMasterService
import com.example.service.WolSlaveService

/**
 * Restores scheduled Wake-on-LAN alarms and active background services
 * after device reboot or app update.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val appPrefs = AppPreferences.getInstance(context)
        val schedules = appPrefs.getWakeSchedules()
        var rescheduled = 0
        for (schedule in schedules) {
            if (schedule.isEnabled) {
                WolScheduleReceiver.scheduleNextAlarm(context, schedule)
                rescheduled++
            }
        }
        if (rescheduled > 0) {
            appPrefs.addLog(LogLevel.INFO, "Boot/update: $rescheduled agendamento(s) restaurado(s)", "BOOT")
        }

        try {
            when (appPrefs.getRole()) {
                AppRole.SLAVE -> WolSlaveService.start(context)
                AppRole.MASTER -> {
                    if (appPrefs.isMasterBackgroundServiceEnabled()) {
                        WolMasterService.start(context)
                    }
                }
                AppRole.UNSET -> Unit
            }
        } catch (e: Exception) {
            appPrefs.addLog(LogLevel.WARN, "Não foi possível iniciar serviço após boot: ${e.message}", "BOOT")
        }
    }
}
