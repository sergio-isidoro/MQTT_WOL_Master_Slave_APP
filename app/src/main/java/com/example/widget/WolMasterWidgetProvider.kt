package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import android.widget.Toast
import com.example.MainActivity
import com.example.R
import com.example.data.AppPreferences
import com.example.model.LogLevel
import com.example.model.MasterPc
import com.example.mqtt.MqttProtocol
import com.example.mqtt.SharedMqttHub
import com.example.util.AppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WolMasterWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val appPrefs = AppPreferences.getInstance(context)
        for (id in appWidgetIds) {
            appPrefs.removeWidgetPcId(id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        if (intent.action == ACTION_WIDGET_WAKE) {
            val appPrefs = AppPreferences.getInstance(context)
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            val targetPc = resolveWidgetPc(appPrefs, appWidgetId)

            val strings = AppStrings.get(appPrefs.getLanguage())
            if (targetPc == null) {
                Toast.makeText(context, strings.noPcsMaster, Toast.LENGTH_SHORT).show()
                return
            }

            Toast.makeText(context, "${strings.widgetSendingWakePrefix} ${targetPc.name}...", Toast.LENGTH_SHORT).show()
            appPrefs.addLog(LogLevel.INFO, "Comando Wake disparado via Widget para '${targetPc.name}'", "WIDGET")
            appPrefs.updateMasterPcLastWoken(targetPc.name)
            updateAllWidgets(context)

            val pendingResult = goAsync()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

            scope.launch {
                try {
                    val config = appPrefs.getMqttConfig()
                    val payload = MqttProtocol.buildWakeCommand(
                        pcName = targetPc.name,
                        senderId = "ANDROID_WIDGET",
                        targetSlaveId = targetPc.targetSlaveId,
                        sharedSecret = config.sharedSecret
                    )

                    val published = SharedMqttHub.getInstance(context).publishOneShot(
                        context = context,
                        topic = config.commandTopic,
                        payload = payload,
                        qos = 1,
                        clientIdSuffix = "wdg"
                    )
                    if (published) {
                        appPrefs.addLog(LogLevel.SUCCESS, "Wake enviado via Widget para ${targetPc.name}", "WIDGET")
                    } else {
                        appPrefs.addLog(LogLevel.ERROR, "Falha ao enviar Wake via Widget para ${targetPc.name}", "WIDGET")
                    }
                } catch (e: Exception) {
                    appPrefs.addLog(LogLevel.ERROR, "Erro no widget: ${e.message}", "WIDGET")
                } finally {
                    pendingResult.finish()
                }
            }
        } else if (intent.action == ACTION_WIDGET_REFRESH) {
            updateAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_WIDGET_WAKE = "com.example.ACTION_WIDGET_WAKE"
        const val ACTION_WIDGET_REFRESH = "com.example.ACTION_WIDGET_REFRESH"

        fun resolveWidgetPc(appPrefs: AppPreferences, appWidgetId: Int): MasterPc? {
            val pcs = appPrefs.getMasterPcs()
            if (pcs.isEmpty()) return null
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val mappedId = appPrefs.getWidgetPcId(appWidgetId)
                if (!mappedId.isNullOrBlank()) {
                    pcs.firstOrNull { it.id == mappedId }?.let { return it }
                }
            }
            return pcs.firstOrNull { it.isDefault } ?: pcs.firstOrNull()
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widgetComponent = ComponentName(context, WolMasterWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(widgetComponent)
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateAppWidget(context, manager, id)
                }
            }
        }

        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val appPrefs = AppPreferences.getInstance(context)
            val strings = AppStrings.get(appPrefs.getLanguage())
            val targetPc = resolveWidgetPc(appPrefs, appWidgetId)

            val views = RemoteViews(context.packageName, R.layout.widget_master_wol)

            if (targetPc != null) {
                views.setTextViewText(R.id.widget_pc_name, targetPc.name)

                val (statusText, statusColor) = when (targetPc.isOnline) {
                    true -> "● ${strings.online}" to Color.parseColor("#4CAF50")
                    false -> "● ${strings.offline}" to Color.parseColor("#EF5350")
                    null -> "● ${strings.unknown}" to Color.parseColor("#8D99AE")
                }
                views.setTextViewText(R.id.widget_status_text, statusText)
                views.setTextColor(R.id.widget_status_text, statusColor)

                val info = if (targetPc.isChecking) {
                    strings.widgetCheckingStatus
                } else if (targetPc.lastBootDurationSeconds != null) {
                    "${strings.widgetLastBootPrefix} ${targetPc.lastBootDurationSeconds}s"
                } else {
                    strings.widgetTapToWake
                }
                views.setTextViewText(R.id.widget_info_text, info)
            } else {
                views.setTextViewText(R.id.widget_pc_name, strings.widgetNoPcTitle)
                views.setTextViewText(R.id.widget_status_text, "● --")
                views.setTextViewText(R.id.widget_info_text, strings.widgetOpenAppToConfigure)
            }

            val wakeIntent = Intent(context, WolMasterWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_WAKE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val wakePendingIntent = PendingIntent.getBroadcast(context, appWidgetId, wakeIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_btn_wake, wakePendingIntent)

            val appIntent = Intent(context, MainActivity::class.java).apply {
                setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val appPendingIntent = PendingIntent.getActivity(context, 0, appIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_app_title, appPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
