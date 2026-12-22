package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WakeOnLan {

    data class SendResult(
        val success: Boolean,
        val message: String,
        val packetCount: Int = 0
    )

    fun cleanMacAddress(rawMac: String): String {
        val clean = rawMac.trim().replace(":", "").replace("-", "").replace(" ", "").uppercase()
        if (clean.length == 12) {
            return clean.chunked(2).joinToString(":")
        }
        return rawMac.trim().uppercase()
    }

    fun isValidMacAddress(rawMac: String): Boolean {
        val clean = rawMac.trim().replace(":", "").replace("-", "").replace(" ", "")
        if (clean.length != 12) return false
        return clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    fun parseMacBytes(cleanMac: String): ByteArray {
        val hex = cleanMac.replace(":", "").replace("-", "").replace(" ", "")
        require(hex.length == 12) { "MAC address must be 12 hex digits" }
        val bytes = ByteArray(6)
        for (i in 0 until 6) {
            val byteStr = hex.substring(i * 2, i * 2 + 2)
            bytes[i] = byteStr.toInt(16).toByte()
        }
        return bytes
    }

    fun buildMagicPacket(macBytes: ByteArray): ByteArray {
        require(macBytes.size == 6) { "MAC address bytes must be 6" }
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) {
            packet[i] = 0xFF.toByte()
        }
        for (i in 0 until 16) {
            System.arraycopy(macBytes, 0, packet, 6 + i * 6, 6)
        }
        return packet
    }

    suspend fun sendMagicPacket(
        macAddress: String,
        broadcastIp: String = "255.255.255.255",
        port: Int = 9,
        repeatCount: Int = 3
    ): SendResult = withContext(Dispatchers.IO) {
        if (!isValidMacAddress(macAddress)) {
            return@withContext SendResult(
                success = false,
                message = "Endereço MAC inválido: '$macAddress'. Formato esperado: AA:BB:CC:DD:EE:FF"
            )
        }

        val safePort = if (port in 1..65535) port else 9
        val safeBroadcast = broadcastIp.trim().ifEmpty { "255.255.255.255" }

        try {
            val macBytes = parseMacBytes(macAddress)
            val magicPacketBytes = buildMagicPacket(macBytes)

            val targets = mutableListOf<InetAddress>()
            try {
                targets.add(InetAddress.getByName(safeBroadcast))
            } catch (_: Exception) {
                targets.add(InetAddress.getByName("255.255.255.255"))
            }

            if (safeBroadcast != "255.255.255.255") {
                try {
                    targets.add(InetAddress.getByName("255.255.255.255"))
                } catch (_: Exception) {}
            }

            var sentCount = 0
            DatagramSocket().use { socket ->
                socket.broadcast = true

                for (target in targets) {
                    val packet = DatagramPacket(magicPacketBytes, magicPacketBytes.size, target, safePort)
                    for (i in 0 until repeatCount) {
                        socket.send(packet)
                        sentCount++
                        if (i < repeatCount - 1) {
                            delay(30)
                        }
                    }
                }
            }

            val formattedMac = cleanMacAddress(macAddress)
            SendResult(
                success = true,
                message = "Magic Packet enviado ($sentCount pacotes) para $formattedMac via $safeBroadcast:$safePort",
                packetCount = sentCount
            )
        } catch (e: Exception) {
            SendResult(
                success = false,
                message = "Falha ao enviar Magic Packet: ${e.localizedMessage ?: e.message}"
            )
        }
    }
}
