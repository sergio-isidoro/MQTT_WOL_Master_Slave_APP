package com.example.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.data.AppPreferences
import com.example.model.LogLevel
import com.example.model.WakeSchedule
import com.example.mqtt.MqttProtocol
import com.example.mqtt.SharedMqttHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class WolScheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID) ?: return
        val pcName = intent.getStringExtra(EXTRA_PC_NAME) ?: return

        val appPrefs = AppPreferences.getInstance(context)
        appPrefs.addLog(LogLevel.INFO, "Despertador agendado disparado para: $pcName", "SCHEDULE")

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val config = appPrefs.getMqttConfig()
                val targetSlaveId = appPrefs.getMasterPcs()
                    .firstOrNull { it.name.equals(pcName, ignoreCase = true) }
                    ?.targetSlaveId
                    .orEmpty()

                val payload = MqttProtocol.buildWakeCommand(
                    pcName = pcName,
                    senderId = "SCHEDULER_ALARM",
                    targetSlaveId = targetSlaveId,
                    sharedSecret = config.sharedSecret
                )

                val published = SharedMqttHub.getInstance(context).publishOneShot(
                    context = context,
                    topic = config.commandTopic,
                    payload = payload,
                    qos = 1,
                    clientIdSuffix = "sch"
                )
                if (published) {
                    appPrefs.updateMasterPcLastWoken(pcName)
                    appPrefs.addLog(LogLevel.SUCCESS, "Comando Wake agendado enviado via MQTT para '$pcName'", "SCHEDULE")
                } else {
                    appPrefs.addLog(LogLevel.ERROR, "Falha ao publicar Wake agendado para '$pcName'", "SCHEDULE")
                }

                // Disable one-shot schedules after firing; reschedule repeating ones
                val targetSchedule = appPrefs.getWakeSchedules().firstOrNull { it.id == scheduleId }
                if (targetSchedule != null) {
                    if (targetSchedule.isOneShot()) {
                        appPrefs.markScheduleDisabled(scheduleId)
                        appPrefs.addLog(LogLevel.INFO, "Agendamento único '$pcName' desativado após execução", "SCHEDULE")
                    } else if (targetSchedule.isEnabled) {
                        scheduleNextAlarm(context, targetSchedule)
                    }
                }
            } catch (e: Exception) {
                appPrefs.addLog(LogLevel.ERROR, "Erro no agendador de WoL: ${e.message}", "SCHEDULE")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SCHEDULED_WAKE = "com.example.ACTION_SCHEDULED_WAKE"
        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
        const val EXTRA_PC_NAME = "extra_pc_name"

        fun canScheduleExactAlarms(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                return am?.canScheduleExactAlarms() ?: true
            }
            return true
        }

        fun openExactAlarmSettings(context: Context) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            } catch (_: Exception) {}
        }

        fun computeNextTriggerTimeMillis(
            schedule: WakeSchedule,
            now: Calendar = Calendar.getInstance()
        ): Long {
            val calendar = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
                set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val validDays = schedule.daysOfWeek.filter { it in Calendar.SUNDAY..Calendar.SATURDAY }.toSet()
            if (validDays.isEmpty()) {
                if (!calendar.after(now)) {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                }
            } else {
                var guard = 0
                while ((!calendar.after(now) || !validDays.contains(calendar.get(Calendar.DAY_OF_WEEK))) && guard < 8) {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                    guard++
                }
            }
            return calendar.timeInMillis
        }

        fun scheduleNextAlarm(context: Context, schedule: WakeSchedule) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            val intent = Intent(context, WolScheduleReceiver::class.java).apply {
                action = ACTION_SCHEDULED_WAKE
                putExtra(EXTRA_SCHEDULE_ID, schedule.id)
                putExtra(EXTRA_PC_NAME, schedule.pcName)
            }

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                schedule.id.hashCode(),
                intent,
                flags
            )

            val triggerTime = computeNextTriggerTimeMillis(schedule)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                }
            } catch (_: SecurityException) {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
        }

        fun cancelAlarm(context: Context, scheduleId: String) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, WolScheduleReceiver::class.java).apply {
                action = ACTION_SCHEDULED_WAKE
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                scheduleId.hashCode(),
                intent,
                flags
            )
            alarmManager.cancel(pendingIntent)
        }
    }
}
