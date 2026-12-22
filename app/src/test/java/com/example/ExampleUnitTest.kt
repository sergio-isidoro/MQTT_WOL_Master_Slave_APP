package com.example

import com.example.util.WakeOnLan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun testMacAddressValidation() {
        assertTrue(WakeOnLan.isValidMacAddress("00:11:22:33:44:55"))
        assertTrue(WakeOnLan.isValidMacAddress("AA-BB-CC-DD-EE-FF"))
        assertTrue(WakeOnLan.isValidMacAddress("aabbccddeeff"))
        assertTrue(WakeOnLan.isValidMacAddress("00 11 22 33 44 55"))

        assertFalse(WakeOnLan.isValidMacAddress("00:11:22:33:44")) // too short
        assertFalse(WakeOnLan.isValidMacAddress("00:11:22:33:44:55:66")) // too long
        assertFalse(WakeOnLan.isValidMacAddress("00:11:22:33:44:ZZ")) // invalid hex
    }

    @Test
    fun testCleanMacAddress() {
        assertEquals("00:11:22:33:44:55", WakeOnLan.cleanMacAddress("001122334455"))
        assertEquals("AA:BB:CC:DD:EE:FF", WakeOnLan.cleanMacAddress("aa-bb-cc-dd-ee-ff"))
    }

    @Test
    fun testBuildMagicPacket() {
        val macBytes = WakeOnLan.parseMacBytes("00:11:22:33:44:55")
        assertEquals(6, macBytes.size)
        assertEquals(0x00.toByte(), macBytes[0])
        assertEquals(0x11.toByte(), macBytes[1])
        assertEquals(0x55.toByte(), macBytes[5])

        val magicPacket = WakeOnLan.buildMagicPacket(macBytes)
        // Magic packet length must be 102 bytes (6 + 16 * 6)
        assertEquals(102, magicPacket.size)

        // First 6 bytes must be 0xFF
        for (i in 0 until 6) {
            assertEquals(0xFF.toByte(), magicPacket[i])
        }

        // Next 16 repetitions of the 6-byte MAC
        for (r in 0 until 16) {
            for (m in 0 until 6) {
                assertEquals(macBytes[m], magicPacket[6 + r * 6 + m])
            }
        }
    }
}
