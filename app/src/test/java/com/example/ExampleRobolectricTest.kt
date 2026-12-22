package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import com.example.model.AppRole
import com.example.model.MasterPc
import com.example.model.ScreenOrientationMode
import com.example.model.SlavePc
import com.example.model.StatusTimingConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("mqtt_wol_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPreferences.resetForTesting()
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("MQTT WoL", appName)
    }

    @Test
    fun `app preferences initializes cleanly on fresh run with separate master and slave pcs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences.getInstance(context)

        // Verify no NullPointerException and default role is UNSET
        assertNotNull(prefs.roleFlow.value)
        assertEquals(AppRole.UNSET, prefs.roleFlow.value)

        // Verify Master PCs list has only Name (no MAC needed)
        // Verify clean initialization with NO pre-configured devices (both Master and Slave start empty)
        assertNotNull(prefs.masterPcsFlow.value)
        assertTrue(prefs.masterPcsFlow.value.isEmpty())
        assertNotNull(prefs.slavePcsFlow.value)
        assertTrue(prefs.slavePcsFlow.value.isEmpty())

        // Verify adding a new PC to Master by name only
        prefs.upsertMasterPc(MasterPc(name = "Novo Desktop"))
        assertTrue(prefs.masterPcsFlow.value.any { it.name == "Novo Desktop" })

        // Verify adding corresponding PC to Slave with MAC and IP
        prefs.upsertSlavePc(SlavePc(name = "Novo Desktop", macAddress = "11:22:33:44:55:66", ipAddress = "192.168.1.180"))
        assertTrue(prefs.slavePcsFlow.value.any { it.name == "Novo Desktop" && it.macAddress == "11:22:33:44:55:66" })

        // Verify online status update
        prefs.updateMasterPcOnlineStatus("Novo Desktop", true, 15L)
        val updated = prefs.masterPcsFlow.value.first { it.name == "Novo Desktop" }
        assertEquals(true, updated.isOnline)
        assertEquals(15L, updated.responseTimeMs)

        // Verify keep screen on toggle
        prefs.setKeepScreenOn(true)
        assertEquals(true, prefs.keepScreenOnFlow.value)

        // Verify screen orientation mode
        prefs.setScreenOrientation(ScreenOrientationMode.LANDSCAPE)
        assertEquals(ScreenOrientationMode.LANDSCAPE, prefs.screenOrientationFlow.value)

        // Verify status timing config
        prefs.saveTimingConfig(StatusTimingConfig(intervalSeconds = 5, isAutoCheckEnabled = true))
        assertEquals(5, prefs.timingConfigFlow.value.intervalSeconds)
        assertEquals(true, prefs.timingConfigFlow.value.isAutoCheckEnabled)

        // Verify Wake Schedule persistence (Melhoria 6)
        val testSchedule = com.example.model.WakeSchedule(
            pcName = "Novo Desktop",
            hour = 7,
            minute = 45,
            daysOfWeek = setOf(2, 3, 4, 5, 6)
        )
        prefs.upsertWakeSchedule(testSchedule)
        val savedSchedules = prefs.getWakeSchedules()
        assertTrue(savedSchedules.any { it.pcName == "Novo Desktop" && it.hour == 7 && it.minute == 45 })

        // Verify Battery telemetry (Melhoria 7)
        prefs.updateSlaveBattery(com.example.model.SlaveBatteryInfo(batteryPercent = 88, isCharging = true, wifiSsid = "TestWifi"))
        assertEquals(88, prefs.slaveBatteryFlow.value.batteryPercent)
        assertTrue(prefs.slaveBatteryFlow.value.isCharging)

        // Verify Boot Time & Wake Stats (Melhoria 8)
        prefs.updateMasterPcLastWoken("Novo Desktop")
        val wokenPc = prefs.masterPcsFlow.value.first { it.name == "Novo Desktop" }
        assertTrue(wokenPc.isChecking)
        assertEquals(1, wokenPc.totalWakeCount)

        // Confirm online: boot duration calculated
        prefs.updateMasterPcOnlineStatus("Novo Desktop", true, 10L)
        val onlinePc = prefs.masterPcsFlow.value.first { it.name == "Novo Desktop" }
        assertEquals(true, onlinePc.isOnline)
        assertNotNull(onlinePc.lastBootDurationSeconds)
        assertEquals(1, onlinePc.successfulWakeCount)

        // Verify role transition
        prefs.setRole(AppRole.MASTER)
        assertEquals(AppRole.MASTER, prefs.roleFlow.value)

        // Verify Language setting and switching (PT-PT / EN)
        assertEquals(com.example.model.AppLanguage.PT_PT, prefs.languageFlow.value)
        prefs.setLanguage(com.example.model.AppLanguage.EN)
        assertEquals(com.example.model.AppLanguage.EN, prefs.languageFlow.value)
        assertEquals(com.example.model.AppLanguage.EN, prefs.getLanguage())
        prefs.setLanguage(com.example.model.AppLanguage.PT_PT)
        assertEquals(com.example.model.AppLanguage.PT_PT, prefs.languageFlow.value)

        // Verify Color Theme customization
        assertEquals(com.example.model.AppColorTheme.CYBER_CYAN, prefs.colorThemeFlow.value)
        prefs.setColorTheme(com.example.model.AppColorTheme.EMERALD_MATRIX)
        assertEquals(com.example.model.AppColorTheme.EMERALD_MATRIX, prefs.colorThemeFlow.value)
        assertEquals(com.example.model.AppColorTheme.EMERALD_MATRIX, prefs.getColorTheme())
        prefs.setColorTheme(com.example.model.AppColorTheme.MIDNIGHT_OLED)
        assertEquals(com.example.model.AppColorTheme.MIDNIGHT_OLED, prefs.colorThemeFlow.value)

        // Verify logs ring buffer keeps up to 100 entries (newest first)
        prefs.clearLogs()
        for (i in 1..125) {
            prefs.addLog(com.example.model.LogLevel.INFO, "Log message #$i", "TEST")
        }
        assertEquals(AppPreferences.MAX_LOG_ENTRIES, prefs.logsFlow.value.size)
        assertEquals("Log message #125", prefs.logsFlow.value.first().message)
        assertEquals("Log message #26", prefs.logsFlow.value.last().message)
    }

    @Test
    fun `slave pc auto-launch app config and offline to online transition trigger`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences.getInstance(context)

        // 1. Configure a Slave PC with an auto-launch app
        val pcWithApp = SlavePc(
            name = "Workstation",
            macAddress = "AA:BB:CC:DD:EE:FF",
            ipAddress = "192.168.1.50",
            isOnline = false,
            launchPackageOnWake = "com.example.remotedesktop",
            launchAppName = "AnyDesk / RDP"
        )
        prefs.upsertSlavePc(pcWithApp)

        val retrievedPc = prefs.getSlavePcs().first { it.name == "Workstation" }
        assertEquals("com.example.remotedesktop", retrievedPc.launchPackageOnWake)
        assertEquals("AnyDesk / RDP", retrievedPc.launchAppName)
        assertEquals(false, retrievedPc.isAwaitingWakeOnline)

        // 2. Issuing WoL while offline arms isAwaitingWakeOnline = true
        prefs.updateSlavePcLastWoken("Workstation")
        val armedPc = prefs.getSlavePcs().first { it.name == "Workstation" }
        assertEquals(true, armedPc.isAwaitingWakeOnline)

        // 3. Status changes to online (OFFLINE -> ONLINE transition)
        // This triggers app launch and disarms isAwaitingWakeOnline so it only fires once
        prefs.updateSlavePcOnlineStatus("Workstation", isOnline = true, responseTimeMs = 25L)
        val onlinePc = prefs.getSlavePcs().first { it.name == "Workstation" }
        assertEquals(true, onlinePc.isOnline)
        assertEquals(false, onlinePc.isAwaitingWakeOnline) // disarmed

        // 4. Subsequent online check while still online must NOT re-arm or re-fire
        prefs.updateSlavePcOnlineStatus("Workstation", isOnline = true, responseTimeMs = 20L)
        val stillOnlinePc = prefs.getSlavePcs().first { it.name == "Workstation" }
        assertEquals(false, stillOnlinePc.isAwaitingWakeOnline)

        // 5. Configure Slave PC with NO auto-launch app ("Nenhuma")
        val pcNoApp = SlavePc(
            name = "Server",
            macAddress = "11:22:33:44:55:66",
            ipAddress = "192.168.1.60",
            isOnline = false,
            launchPackageOnWake = null,
            launchAppName = null
        )
        prefs.upsertSlavePc(pcNoApp)
        val retrievedServer = prefs.getSlavePcs().first { it.name == "Server" }
        assertEquals(null, retrievedServer.launchPackageOnWake)
        assertEquals(null, retrievedServer.launchAppName)
    }

    @Test
    fun `slave volume shortcut configuration and screen-off locked guard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences.getInstance(context)
        prefs.setRole(AppRole.SLAVE)

        val pc1 = SlavePc(id = "pc-1", name = "PC 1", macAddress = "AA:BB:CC:DD:EE:01", ipAddress = "192.168.1.10")
        val pc2 = SlavePc(id = "pc-2", name = "PC 2", macAddress = "AA:BB:CC:DD:EE:02", ipAddress = "192.168.1.11")
        prefs.upsertSlavePc(pc1)
        prefs.upsertSlavePc(pc2)

        // Default is disabled with no selected PCs
        val initial = prefs.getVolumeShortcutConfig()
        assertEquals(false, initial.enabled)
        assertEquals(com.example.model.VolumeTriggerButton.VOLUME_UP, initial.triggerButton)
        assertTrue(initial.selectedPcIds.isEmpty())

        // Enable with VOLUME_DOWN and select both PCs
        val updated = com.example.model.VolumeShortcutConfig(
            enabled = true,
            triggerButton = com.example.model.VolumeTriggerButton.VOLUME_DOWN,
            selectedPcIds = setOf("pc-1", "pc-2")
        )
        prefs.saveVolumeShortcutConfig(updated)
        assertEquals(true, prefs.volumeShortcutFlow.value.enabled)
        assertEquals(com.example.model.VolumeTriggerButton.VOLUME_DOWN, prefs.volumeShortcutFlow.value.triggerButton)
        assertEquals(setOf("pc-1", "pc-2"), prefs.volumeShortcutFlow.value.selectedPcIds)

        // Button matching
        assertEquals(false, com.example.util.VolumeWakeCoordinator.matchesTriggerButton(isVolumeUp = true, updated))
        assertEquals(true, com.example.util.VolumeWakeCoordinator.matchesTriggerButton(isVolumeUp = false, updated))

        // Toggle off pc-1
        prefs.toggleVolumeShortcutPc("pc-1")
        assertEquals(setOf("pc-2"), prefs.getVolumeShortcutConfig().selectedPcIds)

        // Deleting pc-2 also removes it from selectedPcIds
        prefs.deleteSlavePc("pc-2")
        assertTrue(prefs.getVolumeShortcutConfig().selectedPcIds.isEmpty())

        // By default in Robolectric screen is interactive/unlocked -> guard must block trigger
        prefs.saveVolumeShortcutConfig(
            com.example.model.VolumeShortcutConfig(
                enabled = true,
                triggerButton = com.example.model.VolumeTriggerButton.BOTH,
                selectedPcIds = setOf("pc-1")
            )
        )
        val handledWhileUnlocked = com.example.util.VolumeWakeCoordinator.handleVolumeButtonClick(
            context = context,
            isVolumeUp = true,
            source = "Test"
        )
        assertEquals(false, handledWhileUnlocked)
    }

    @Test
    fun `master pc single default exclusivity on edit and invalid ip rejection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences.getInstance(context)

        val pcA = MasterPc(id = "a", name = "PC A", isDefault = true)
        val pcB = MasterPc(id = "b", name = "PC B", isDefault = false)
        prefs.upsertMasterPc(pcA)
        prefs.upsertMasterPc(pcB)

        // Edit PC B to become default -> PC A must no longer be default
        prefs.upsertMasterPc(pcB.copy(isDefault = true))
        val listAfterEdit = prefs.getMasterPcs()
        assertEquals(1, listAfterEdit.count { it.isDefault })
        assertEquals("b", listAfterEdit.first { it.isDefault }.id)

        // Verify blank/zero/broadcast IPs are rejected quickly without false positives
        kotlinx.coroutines.runBlocking {
            assertEquals(false, com.example.util.NetworkUtils.verifyPcOnlineConfirmed("").first)
            assertEquals(false, com.example.util.NetworkUtils.verifyPcOnlineConfirmed("0.0.0.0").first)
            assertEquals(false, com.example.util.NetworkUtils.verifyPcOnlineConfirmed("255.255.255.255").first)
        }
    }
}


