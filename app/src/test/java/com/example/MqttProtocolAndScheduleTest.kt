package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import com.example.model.AppLanguage
import com.example.model.MasterPc
import com.example.model.RemotePowerAction
import com.example.model.SlaveBatteryInfo
import com.example.model.SlavePc
import com.example.model.WakeSchedule
import com.example.mqtt.MqttProtocol
import com.example.receiver.WolScheduleReceiver
import com.example.util.AppStrings
import com.example.util.SecurePrefsHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MqttProtocolAndScheduleTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("mqtt_wol_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(SecurePrefsHelper.PREFS_FILE_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        AppPreferences.resetForTesting()
    }

    @Test
    fun `hmac signing accepts valid command and rejects tampered or expired command`() {
        val secret = "super_secret_hmac_key"
        val now = 1_700_000_000_000L

        val signed = MqttProtocol.buildWakeCommand(
            pcName = "Workstation",
            senderId = "master_1",
            targetSlaveId = "Casa",
            sharedSecret = secret,
            timestamp = now
        )

        val valid = MqttProtocol.parseCommand(
            rawPayload = signed,
            ownClientId = "slave_1",
            ownSlaveId = "slave_1_srv",
            ownSlaveLabel = "Casa",
            sharedSecret = secret,
            nowMs = now + 5_000L
        )
        assertTrue(valid is MqttProtocol.CommandParseResult.Wake)
        assertEquals("Workstation", (valid as MqttProtocol.CommandParseResult.Wake).pcName)

        // Wrong secret must be unauthorized
        val badSecret = MqttProtocol.parseCommand(
            rawPayload = signed,
            ownClientId = "slave_1",
            ownSlaveId = "slave_1_srv",
            ownSlaveLabel = "Casa",
            sharedSecret = "wrong_secret",
            nowMs = now + 5_000L
        )
        assertTrue(badSecret is MqttProtocol.CommandParseResult.Unauthorized)

        // Expired timestamp (>5 min) must be unauthorized
        val expired = MqttProtocol.parseCommand(
            rawPayload = signed,
            ownClientId = "slave_1",
            ownSlaveId = "slave_1_srv",
            ownSlaveLabel = "Casa",
            sharedSecret = secret,
            nowMs = now + 400_000L
        )
        assertTrue(expired is MqttProtocol.CommandParseResult.Unauthorized)

        // Different targetSlaveId must be ignored
        val wrongTarget = MqttProtocol.parseCommand(
            rawPayload = signed,
            ownClientId = "slave_2",
            ownSlaveId = "slave_2_srv",
            ownSlaveLabel = "Escritorio",
            sharedSecret = secret,
            nowMs = now + 5_000L
        )
        assertTrue(wrongTarget is MqttProtocol.CommandParseResult.Ignored)
    }

    @Test
    fun `remote power ping check status and anti echo parsing`() {
        val powerPayload = MqttProtocol.buildRemotePowerCommand(
            action = RemotePowerAction.REBOOT,
            pcName = "NAS",
            senderId = "mst_1"
        )
        val parsedPower = MqttProtocol.parseCommand(powerPayload, "slv_1", "slv_1_srv", "Home", "")
        assertTrue(parsedPower is MqttProtocol.CommandParseResult.RemotePower)
        assertEquals(RemotePowerAction.REBOOT, (parsedPower as MqttProtocol.CommandParseResult.RemotePower).action)
        assertEquals("NAS", parsedPower.pcName)

        val ackPayload = MqttProtocol.buildWakeAck(true, "NAS", "AA:BB:CC:DD:EE:FF", "ok", "slv_1_srv")
        val ignoredAck = MqttProtocol.parseCommand(ackPayload, "slv_1", "slv_1_srv", "Home", "")
        assertTrue(ignoredAck is MqttProtocol.CommandParseResult.Ignored)

        val presencePayload = MqttProtocol.buildSlavePresencePayload(
            online = true,
            slaveId = "slv_1_srv",
            slaveLabel = "Home",
            batteryInfo = SlaveBatteryInfo(batteryPercent = 72, isCharging = true, wifiSsid = "MyWiFi")
        )
        val presenceEvent = MqttProtocol.parseStatusEvent("wol/abc/status/presence/slv_1_srv", presencePayload)
        assertTrue(presenceEvent is MqttProtocol.StatusEvent.SlavePresence)
        val info = (presenceEvent as MqttProtocol.StatusEvent.SlavePresence).info
        assertTrue(info.isOnline)
        assertEquals(72, info.batteryPercent)
        assertEquals("Home", info.slaveLabel)

        val pcs = listOf(
            SlavePc(name = "PC Gamer", macAddress = "AA:BB:CC:DD:EE:01"),
            SlavePc(name = "Servidor Casa", macAddress = "11:22:33:44:55:66")
        )
        assertEquals("PC Gamer", MqttProtocol.findMatchingSlavePc("pc_gamer", pcs)?.name)
        assertEquals("Servidor Casa", MqttProtocol.findMatchingSlavePc("11-22-33-44-55-66", pcs)?.name)
        assertNull(MqttProtocol.findMatchingSlavePc("NaoExiste", pcs))
    }

    @Test
    fun `schedule next trigger computes one shot and repeating weekdays accurately`() {
        // Wednesday 2026-12-23 at 10:00
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 23, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // One-shot later today at 15:30 -> same day
        val laterToday = WakeSchedule(pcName = "PC", hour = 15, minute = 30, daysOfWeek = emptySet())
        val laterCal = Calendar.getInstance().apply { timeInMillis = WolScheduleReceiver.computeNextTriggerTimeMillis(laterToday, now) }
        assertEquals(23, laterCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(15, laterCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, laterCal.get(Calendar.MINUTE))

        // One-shot earlier today at 08:00 -> tomorrow (24th)
        val tomorrow = WakeSchedule(pcName = "PC", hour = 8, minute = 0, daysOfWeek = emptySet())
        val tomorrowCal = Calendar.getInstance().apply { timeInMillis = WolScheduleReceiver.computeNextTriggerTimeMillis(tomorrow, now) }
        assertEquals(24, tomorrowCal.get(Calendar.DAY_OF_MONTH))

        // Repeating Friday (Calendar.FRIDAY = 6) at 09:00 -> Dec 25
        val fridayOnly = WakeSchedule(pcName = "PC", hour = 9, minute = 0, daysOfWeek = setOf(Calendar.FRIDAY))
        val friCal = Calendar.getInstance().apply { timeInMillis = WolScheduleReceiver.computeNextTriggerTimeMillis(fridayOnly, now) }
        assertEquals(Calendar.FRIDAY, friCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(25, friCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `preferences generates unique topics encrypts password supports backup widgets and strict status matching`() {
        val prefs = AppPreferences.getInstance(context)
        val cfg = prefs.getMqttConfig()
        assertNotEquals("wol/command", cfg.commandTopic)
        assertTrue(cfg.commandTopic.startsWith("wol/") && cfg.commandTopic.endsWith("/command"))
        assertTrue(cfg.statusTopic.startsWith("wol/") && cfg.statusTopic.endsWith("/status"))

        // Password stored securely (not in plain mqtt_wol_prefs)
        prefs.saveMqttConfig(cfg.copy(password = "s3cr3t!", sharedSecret = "hmac123", useSsl = true, brokerPort = 8883))
        val plainPrefs = context.getSharedPreferences("mqtt_wol_prefs", Context.MODE_PRIVATE)
        assertFalse(plainPrefs.contains("key_password"))
        assertEquals("s3cr3t!", prefs.getMqttConfig().password)
        assertEquals("hmac123", prefs.getMqttConfig().sharedSecret)
        assertTrue(prefs.getMqttConfig().useSsl)

        // Strict status matching: 1 configured PC must NOT update for a different PC name
        prefs.upsertMasterPc(MasterPc(id = "pc-a", name = "PC Alpha", isDefault = true))
        prefs.updateMasterPcOnlineStatus("PC Outro", true, 12L)
        assertNull(prefs.getMasterPcs().first().isOnline)
        prefs.updateMasterPcOnlineStatus("PC Alpha", true, 12L)
        assertEquals(true, prefs.getMasterPcs().first().isOnline)

        // Per-widget mapping
        prefs.setWidgetPcId(42, "pc-a")
        assertEquals("pc-a", prefs.getWidgetPcId(42))
        prefs.removeWidgetPcId(42)
        assertNull(prefs.getWidgetPcId(42))

        // Multi-slave presence map
        prefs.updateSlavePresence(SlaveBatteryInfo(slaveId = "s1", slaveLabel = "Casa", batteryPercent = 85, isOnline = true))
        prefs.updateSlavePresence(SlaveBatteryInfo(slaveId = "s2", slaveLabel = "Escritorio", batteryPercent = 40, isOnline = false))
        assertEquals(2, prefs.slaveStatesFlow.value.size)
        assertEquals(85, prefs.slaveStatesFlow.value["s1"]?.batteryPercent)

        // Backup export & restore
        prefs.upsertSlavePc(SlavePc(id = "slv-1", name = "PC Alpha", macAddress = "AA:BB:CC:DD:EE:FF", remotePowerBaseUrl = "http://192.168.1.50:8085"))
        prefs.upsertWakeSchedule(WakeSchedule(id = "sch-1", pcName = "PC Alpha", hour = 7, minute = 0))
        val backupJson = prefs.exportFullBackupJson()

        context.getSharedPreferences("mqtt_wol_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(SecurePrefsHelper.PREFS_FILE_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        AppPreferences.resetForTesting()
        val restoredPrefs = AppPreferences.getInstance(context)
        val result = restoredPrefs.importFullBackupJson(backupJson)
        assertTrue(result.isSuccess)
        assertEquals("s3cr3t!", restoredPrefs.getMqttConfig().password)
        assertEquals("http://192.168.1.50:8085", restoredPrefs.getSlavePcs().first().remotePowerBaseUrl)
        assertNotNull(restoredPrefs.getWakeSchedules().firstOrNull { it.id == "sch-1" })
    }

    @Test
    fun `all 6 languages persist cleanly have no flag emojis and provide distinct translated strings`() {
        val prefs = AppPreferences.getInstance(context)
        val expectedLanguages = listOf(
            AppLanguage.PT_PT,
            AppLanguage.EN,
            AppLanguage.ES,
            AppLanguage.FR,
            AppLanguage.DE,
            AppLanguage.IT
        )
        assertEquals(6, AppLanguage.entries.size)
        assertEquals(expectedLanguages, AppLanguage.entries)

        val settingsTitles = mutableSetOf<String>()
        val wakePcLabels = mutableSetOf<String>()
        val guideTitles = mutableSetOf<String>()
        val weekdaySchedule = WakeSchedule(pcName = "PC", hour = 8, minute = 30, daysOfWeek = setOf(2, 3, 4, 5, 6))
        val customDaysSchedule = WakeSchedule(pcName = "PC", hour = 8, minute = 30, daysOfWeek = setOf(2, 4))

        for (lang in AppLanguage.entries) {
            // No regional-indicator flag emojis in display names
            assertFalse(
                "Language ${lang.name} displayName must not contain flag emojis",
                lang.displayName.any { it.code in 0xD83C..0xD83C }
            )

            // Persistence round-trip
            prefs.setLanguage(lang)
            assertEquals(lang, prefs.getLanguage())
            assertEquals(lang, prefs.languageFlow.value)

            // All AppStrings properties non-blank
            val strings = AppStrings.get(lang)
            val getters = AppStrings::class.java.declaredMethods
                .filter { it.name.startsWith("get") && it.parameterCount == 0 && it.returnType == String::class.java }
            assertTrue("Expected >150 string getters, got ${getters.size}", getters.size > 150)
            for (getter in getters) {
                val value = getter.invoke(strings) as String
                assertTrue("Getter ${getter.name} blank for ${lang.name}", value.isNotBlank())
            }

            // Localized schedule descriptions non-blank
            assertTrue(weekdaySchedule.getDaysDescription(strings).isNotBlank())
            assertTrue(customDaysSchedule.getDaysDescription(strings).isNotBlank())
            assertTrue(customDaysSchedule.getDaysDescription(strings).contains(strings.dayMon))
            assertTrue(customDaysSchedule.getDaysDescription(strings).contains(strings.dayWed))

            settingsTitles.add(strings.settings)
            wakePcLabels.add(strings.wakePc)
            guideTitles.add(strings.guideTitle)
        }

        assertEquals("Each language should have a distinct settings title", 6, settingsTitles.size)
        assertEquals("Each language should have a distinct wakePc label", 6, wakePcLabels.size)
        assertEquals("Each language should have a distinct guideTitle", 6, guideTitles.size)
    }
}
