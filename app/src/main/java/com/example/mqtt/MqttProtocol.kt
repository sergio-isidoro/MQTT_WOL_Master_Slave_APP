package com.example.mqtt

import com.example.model.RemotePowerAction
import com.example.model.SlaveBatteryInfo
import com.example.model.SlavePc
import com.example.util.NetworkUtils
import com.example.util.SecurePrefsHelper
import com.example.util.WakeOnLan
import org.json.JSONObject
import kotlin.math.abs

/**
 * Single source of truth for all MQTT JSON message construction, HMAC signing,
 * replay protection, multi-slave routing, and parsing across UI, Services,
 * Receivers, and Widgets.
 */
object MqttProtocol {

    private const val MAX_CLOCK_SKEW_MS = 300_000L // 5 minutes

    sealed class CommandParseResult {
        data object Ignored : CommandParseResult()
        data class Unauthorized(val reason: String) : CommandParseResult()
        data class Wake(val pcName: String) : CommandParseResult()
        data class CheckStatus(val pcName: String) : CommandParseResult()
        data object Ping : CommandParseResult()
        data class RemotePower(val action: RemotePowerAction, val pcName: String) : CommandParseResult()
    }

    sealed class StatusEvent {
        data class PcStatus(
            val pcName: String,
            val isOnline: Boolean,
            val responseTimeMs: Long,
            val slaveId: String,
            val slaveLabel: String,
            val batteryInfo: SlaveBatteryInfo?
        ) : StatusEvent()

        data class WakeAck(
            val isError: Boolean,
            val message: String,
            val pcName: String,
            val mac: String,
            val slaveId: String
        ) : StatusEvent()

        data class PowerAck(
            val isError: Boolean,
            val action: String,
            val pcName: String,
            val message: String,
            val slaveId: String
        ) : StatusEvent()

        data class Pong(
            val message: String,
            val ip: String,
            val slaveId: String,
            val slaveLabel: String,
            val batteryInfo: SlaveBatteryInfo?
        ) : StatusEvent()

        data class SlavePresence(
            val info: SlaveBatteryInfo
        ) : StatusEvent()

        data class RawMessage(
            val status: String,
            val message: String,
            val isError: Boolean
        ) : StatusEvent()
    }

    fun presenceTopicFor(statusTopic: String, slaveId: String): String {
        val base = statusTopic.trim().trimEnd('/').ifEmpty { "wol/status" }
        val cleanId = slaveId.trim().replace("/", "_").ifEmpty { "slave" }
        return "$base/presence/$cleanId"
    }

    fun presenceWildcardTopic(statusTopic: String): String {
        val base = statusTopic.trim().trimEnd('/').ifEmpty { "wol/status" }
        return "$base/presence/+"
    }

    fun matchesTopic(receivedTopic: String, expectedBaseTopic: String): Boolean {
        val base = expectedBaseTopic.trim().trimEnd('/')
        val current = receivedTopic.trim().trimEnd('/')
        return base.isNotEmpty() && (current == base || current.startsWith("$base/"))
    }

    fun isPresenceTopic(receivedTopic: String, statusTopic: String): Boolean {
        val base = statusTopic.trim().trimEnd('/')
        val current = receivedTopic.trim().trimEnd('/')
        return base.isNotEmpty() && current.startsWith("$base/presence/")
    }

    private fun attachSignature(
        json: JSONObject,
        action: String,
        pcName: String,
        timestamp: Long,
        sharedSecret: String
    ) {
        if (sharedSecret.isNotBlank()) {
            val sig = SecurePrefsHelper.hmacSha256Hex(sharedSecret, "$action|$pcName|$timestamp")
            json.put("sig", sig)
        }
    }

    fun buildWakeCommand(
        pcName: String,
        senderId: String,
        targetSlaveId: String = "",
        sharedSecret: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val cleanPc = pcName.trim()
        val json = JSONObject().apply {
            put("action", "wake")
            put("cmd", "wake")
            put("type", "WAKE_COMMAND")
            put("sender", "master")
            put("role", "master")
            put("pcName", cleanPc)
            put("targetPc", cleanPc)
            put("senderId", senderId)
            if (targetSlaveId.isNotBlank()) {
                put("targetSlaveId", targetSlaveId.trim())
            }
            put("timestamp", timestamp)
        }
        attachSignature(json, "wake", cleanPc, timestamp, sharedSecret)
        return json.toString()
    }

    fun buildRemotePowerCommand(
        action: RemotePowerAction,
        pcName: String,
        senderId: String,
        targetSlaveId: String = "",
        sharedSecret: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val cleanPc = pcName.trim()
        val actionWire = action.wireName
        val json = JSONObject().apply {
            put("action", actionWire)
            put("cmd", actionWire)
            put("type", "POWER_COMMAND")
            put("sender", "master")
            put("role", "master")
            put("pcName", cleanPc)
            put("senderId", senderId)
            if (targetSlaveId.isNotBlank()) {
                put("targetSlaveId", targetSlaveId.trim())
            }
            put("timestamp", timestamp)
        }
        attachSignature(json, actionWire, cleanPc, timestamp, sharedSecret)
        return json.toString()
    }

    fun buildCheckStatusCommand(
        pcName: String,
        senderId: String,
        targetSlaveId: String = "",
        sharedSecret: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val cleanPc = pcName.trim()
        val json = JSONObject().apply {
            put("action", "check_status")
            put("cmd", "check_status")
            put("sender", "master")
            put("role", "master")
            put("pcName", cleanPc)
            put("senderId", senderId)
            if (targetSlaveId.isNotBlank()) {
                put("targetSlaveId", targetSlaveId.trim())
            }
            put("timestamp", timestamp)
        }
        attachSignature(json, "check_status", cleanPc, timestamp, sharedSecret)
        return json.toString()
    }

    fun buildPingCommand(
        senderId: String,
        targetSlaveId: String = "",
        sharedSecret: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val json = JSONObject().apply {
            put("action", "ping")
            put("cmd", "ping")
            put("sender", "master")
            put("role", "master")
            put("pcName", "")
            put("senderId", senderId)
            if (targetSlaveId.isNotBlank()) {
                put("targetSlaveId", targetSlaveId.trim())
            }
            put("timestamp", timestamp)
        }
        attachSignature(json, "ping", "", timestamp, sharedSecret)
        return json.toString()
    }

    fun buildStatusReport(
        pc: SlavePc,
        isOnline: Boolean,
        responseTimeMs: Long,
        stateChanged: Boolean,
        isExplicitCheck: Boolean,
        slaveId: String,
        slaveLabel: String,
        batteryInfo: SlaveBatteryInfo?
    ): String {
        return JSONObject().apply {
            put("sender", "slave")
            put("role", "slave")
            put("slaveId", slaveId)
            put("slaveLabel", slaveLabel)
            put("status", if (isOnline) "ONLINE" else "OFFLINE")
            put("action", if (isExplicitCheck) "status_response" else "status_change")
            put("type", "STATUS_REPORT")
            put("pcName", pc.name)
            put("isOnline", isOnline)
            put("responseTimeMs", responseTimeMs)
            put("ip", pc.ipAddress)
            put("mac", pc.macAddress)
            put("stateChanged", stateChanged)
            put("timestamp", System.currentTimeMillis())
            put("message", "Estado de '${pc.name}': ${if (isOnline) "LIGADO (${responseTimeMs}ms)" else "DESLIGADO"}")
            if (batteryInfo != null) {
                put("slaveBattery", batteryInfo.batteryPercent)
                put("isCharging", batteryInfo.isCharging)
                put("wifiSsid", batteryInfo.wifiSsid)
                put("isLowBatteryThrottled", batteryInfo.isLowBatteryThrottled)
            }
        }.toString()
    }

    fun buildWakeAck(
        success: Boolean,
        pcName: String,
        mac: String,
        message: String,
        slaveId: String
    ): String {
        return JSONObject().apply {
            put("sender", "slave")
            put("role", "slave")
            put("slaveId", slaveId)
            put("status", if (success) "OK" else "ERROR")
            put("action", "wake_ack")
            put("type", if (success) "WAKE_CONFIRMATION" else "WAKE_ERROR")
            put("pcName", pcName)
            if (mac.isNotBlank()) put("mac", mac)
            put("message", message)
            put("timestamp", System.currentTimeMillis())
        }.toString()
    }

    fun buildPowerAck(
        success: Boolean,
        action: RemotePowerAction,
        pcName: String,
        message: String,
        slaveId: String
    ): String {
        return JSONObject().apply {
            put("sender", "slave")
            put("role", "slave")
            put("slaveId", slaveId)
            put("status", if (success) "OK" else "ERROR")
            put("action", "power_ack")
            put("powerAction", action.wireName)
            put("pcName", pcName)
            put("message", message)
            put("timestamp", System.currentTimeMillis())
        }.toString()
    }

    fun buildPong(
        wifi: NetworkUtils.WifiStatus,
        slaveId: String,
        slaveLabel: String,
        batteryInfo: SlaveBatteryInfo
    ): String {
        return JSONObject().apply {
            put("sender", "slave")
            put("role", "slave")
            put("slaveId", slaveId)
            put("slaveLabel", slaveLabel)
            put("status", "PONG")
            put("action", "pong")
            put("message", "$slaveLabel ativo! IP: ${wifi.ipAddress} • Bateria: ${batteryInfo.batteryPercent}%")
            put("ip", wifi.ipAddress)
            put("interface", wifi.interfaceName)
            put("slaveBattery", batteryInfo.batteryPercent)
            put("isCharging", batteryInfo.isCharging)
            put("wifiSsid", batteryInfo.wifiSsid.ifBlank { wifi.ssid })
            put("isLowBatteryThrottled", batteryInfo.isLowBatteryThrottled)
            put("timestamp", System.currentTimeMillis())
        }.toString()
    }

    fun buildSlavePresencePayload(
        online: Boolean,
        slaveId: String,
        slaveLabel: String,
        batteryInfo: SlaveBatteryInfo?
    ): String {
        return JSONObject().apply {
            put("sender", "slave")
            put("role", "slave")
            put("action", "slave_presence")
            put("status", if (online) "SLAVE_ONLINE" else "SLAVE_OFFLINE")
            put("slaveId", slaveId)
            put("slaveLabel", slaveLabel)
            put("slaveOnline", online)
            if (batteryInfo != null) {
                put("slaveBattery", batteryInfo.batteryPercent)
                put("isCharging", batteryInfo.isCharging)
                put("wifiSsid", batteryInfo.wifiSsid)
                put("isLowBatteryThrottled", batteryInfo.isLowBatteryThrottled)
            }
            put("timestamp", System.currentTimeMillis())
        }.toString()
    }

    fun parseCommand(
        rawPayload: String,
        ownClientId: String,
        ownSlaveId: String,
        ownSlaveLabel: String,
        sharedSecret: String,
        nowMs: Long = System.currentTimeMillis()
    ): CommandParseResult {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return CommandParseResult.Ignored

        var action = "wake"
        var requestedPcName = ""
        var targetSlaveId = ""
        var senderIdVal = ""
        var timestamp = 0L
        var sig = ""

        if (trimmed.startsWith("{")) {
            val json = try {
                JSONObject(trimmed)
            } catch (_: Exception) {
                return CommandParseResult.Ignored
            }

            action = json.optString("action", json.optString("cmd", json.optString("command", "wake"))).lowercase()
            val statusVal = json.optString("status", "").uppercase()
            senderIdVal = json.optString("senderId", json.optString("sender", ""))

            // Ignore status reports, ACKs, heartbeats, and self-echoes
            if (action == "status_update" ||
                action == "status_change" ||
                action == "status_response" ||
                action == "wake_ack" ||
                action == "power_ack" ||
                action == "slave_presence" ||
                action == "pong" ||
                action == "ack" ||
                statusVal == "STATUS_UPDATE" ||
                statusVal == "ONLINE" ||
                statusVal == "OFFLINE" ||
                statusVal == "SLAVE_ONLINE" ||
                statusVal == "SLAVE_OFFLINE" ||
                statusVal == "PONG" ||
                statusVal == "OK" ||
                statusVal == "ERROR"
            ) {
                return CommandParseResult.Ignored
            }

            if (senderIdVal.isNotBlank() && (
                    senderIdVal == ownClientId ||
                        senderIdVal == ownSlaveId ||
                        senderIdVal == "slave" ||
                        senderIdVal.endsWith("_srv") ||
                        senderIdVal.endsWith("_slv")
                    )
            ) {
                return CommandParseResult.Ignored
            }

            targetSlaveId = json.optString("targetSlaveId", "").trim()
            if (targetSlaveId.isNotEmpty()) {
                val matchesId = targetSlaveId.equals(ownSlaveId, ignoreCase = true) ||
                    targetSlaveId.equals(ownClientId, ignoreCase = true) ||
                    (ownSlaveLabel.isNotBlank() && targetSlaveId.equals(ownSlaveLabel, ignoreCase = true))
                if (!matchesId) {
                    return CommandParseResult.Ignored
                }
            }

            requestedPcName = json.optString(
                "pcName",
                json.optString(
                    "pc_name",
                    json.optString(
                        "targetPc",
                        json.optString(
                            "name",
                            json.optString(
                                "pc",
                                json.optString(
                                    "target",
                                    json.optString("targetMac", json.optString("mac", ""))
                                )
                            )
                        )
                    )
                )
            ).trim()
            timestamp = json.optLong("timestamp", 0L)
            sig = json.optString("sig", "").trim()
        } else {
            // Plain text payload — reject when sharedSecret requires HMAC
            if (sharedSecret.isNotBlank()) {
                return CommandParseResult.Unauthorized("Comando sem assinatura HMAC")
            }
            when {
                trimmed.equals("ping", ignoreCase = true) -> action = "ping"
                trimmed.startsWith("check", ignoreCase = true) -> {
                    action = "check_status"
                    requestedPcName = ""
                }
                else -> {
                    action = "wake"
                    requestedPcName = trimmed
                }
            }
        }

        // Enforce HMAC signature and replay protection when sharedSecret is configured
        if (sharedSecret.isNotBlank()) {
            if (sig.isBlank() || timestamp <= 0L) {
                return CommandParseResult.Unauthorized("Comando rejeitado: assinatura ou timestamp em falta")
            }
            if (abs(nowMs - timestamp) > MAX_CLOCK_SKEW_MS) {
                return CommandParseResult.Unauthorized("Comando rejeitado: timestamp expirado (>5 min)")
            }
            val canonicalData = "$action|$requestedPcName|$timestamp"
            if (!SecurePrefsHelper.verifyHmac(sharedSecret, canonicalData, sig)) {
                return CommandParseResult.Unauthorized("Comando rejeitado: assinatura HMAC inválida")
            }
        }

        return when {
            action == "ping" -> CommandParseResult.Ping
            action == "check_status" -> CommandParseResult.CheckStatus(requestedPcName)
            action == "wake" -> CommandParseResult.Wake(requestedPcName)
            RemotePowerAction.fromWireName(action) != null -> {
                CommandParseResult.RemotePower(RemotePowerAction.fromWireName(action)!!, requestedPcName)
            }
            else -> CommandParseResult.Ignored
        }
    }

    fun parseStatusEvent(topic: String, rawPayload: String): StatusEvent? {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return null

        if (!trimmed.startsWith("{")) {
            return StatusEvent.RawMessage("INFO", trimmed, isError = false)
        }

        return try {
            val json = JSONObject(trimmed)
            val action = json.optString("action", "").lowercase()
            val status = json.optString("status", "OK").uppercase()
            val slaveId = json.optString("slaveId", "").trim()
            val slaveLabel = json.optString("slaveLabel", "").trim().ifEmpty { slaveId.ifEmpty { "Slave" } }
            val pcName = json.optString("pcName", "").trim()
            val msg = json.optString("message", trimmed)

            val batteryInfo = if (json.has("slaveBattery") || action == "slave_presence" || status == "SLAVE_ONLINE" || status == "SLAVE_OFFLINE") {
                val isOnline = when {
                    json.has("slaveOnline") -> json.optBoolean("slaveOnline", true)
                    status == "SLAVE_OFFLINE" -> false
                    else -> true
                }
                SlaveBatteryInfo(
                    batteryPercent = json.optInt("slaveBattery", 100),
                    isCharging = json.optBoolean("isCharging", false),
                    wifiSsid = json.optString("wifiSsid", ""),
                    isLowBatteryThrottled = json.optBoolean("isLowBatteryThrottled", false),
                    timestamp = json.optLong("timestamp", System.currentTimeMillis()),
                    slaveId = slaveId.ifEmpty { "default_slave" },
                    slaveLabel = slaveLabel,
                    isOnline = isOnline
                )
            } else null

            when {
                action == "slave_presence" || status == "SLAVE_ONLINE" || status == "SLAVE_OFFLINE" || topic.contains("/presence/") -> {
                    val info = batteryInfo ?: SlaveBatteryInfo(
                        slaveId = slaveId.ifEmpty { topic.substringAfterLast('/') },
                        slaveLabel = slaveLabel,
                        isOnline = status != "SLAVE_OFFLINE"
                    )
                    StatusEvent.SlavePresence(info)
                }
                action == "status_update" || action == "status_response" || action == "status_change" || json.has("isOnline") -> {
                    StatusEvent.PcStatus(
                        pcName = pcName,
                        isOnline = json.optBoolean("isOnline", false),
                        responseTimeMs = json.optLong("responseTimeMs", 0L),
                        slaveId = slaveId,
                        slaveLabel = slaveLabel,
                        batteryInfo = batteryInfo?.copy(isOnline = true)
                    )
                }
                status == "PONG" || action == "pong" -> {
                    StatusEvent.Pong(
                        message = msg,
                        ip = json.optString("ip", ""),
                        slaveId = slaveId.ifEmpty { "default_slave" },
                        slaveLabel = slaveLabel,
                        batteryInfo = batteryInfo?.copy(isOnline = true)
                    )
                }
                action == "power_ack" -> {
                    StatusEvent.PowerAck(
                        isError = status == "ERROR",
                        action = json.optString("powerAction", ""),
                        pcName = pcName,
                        message = msg,
                        slaveId = slaveId
                    )
                }
                action == "wake_ack" || action == "wake" -> {
                    StatusEvent.WakeAck(
                        isError = status == "ERROR",
                        message = msg,
                        pcName = pcName,
                        mac = json.optString("mac", ""),
                        slaveId = slaveId
                    )
                }
                else -> StatusEvent.RawMessage(
                    status = status,
                    message = msg,
                    isError = status == "ERROR"
                )
            }
        } catch (_: Exception) {
            StatusEvent.RawMessage("INFO", trimmed, isError = false)
        }
    }

    fun normalizeName(s: String): String =
        s.lowercase().replace("[^a-z0-9]".toRegex(), "").trim()

    fun findMatchingSlavePc(requested: String, pcs: List<SlavePc>): SlavePc? {
        if (pcs.isEmpty()) return null
        val req = requested.trim()
        if (req.isEmpty() || req == "*" || req.equals("all", ignoreCase = true) || req.equals("todos", ignoreCase = true)) {
            return pcs.firstOrNull()
        }

        // 1. Exact case-insensitive match
        pcs.firstOrNull { it.name.trim().equals(req, ignoreCase = true) }?.let { return it }

        // 2. Normalized match (handles PC_Sergio vs PC Sergio vs pc-sergio)
        val reqNorm = normalizeName(req)
        if (reqNorm.isNotEmpty()) {
            pcs.firstOrNull { normalizeName(it.name) == reqNorm }?.let { return it }
        }

        // 3. Substring match
        if (reqNorm.length >= 3) {
            pcs.firstOrNull {
                val pNorm = normalizeName(it.name)
                pNorm.contains(reqNorm) || reqNorm.contains(pNorm)
            }?.let { return it }
        }

        // 4. MAC address match
        val cleanReqMac = WakeOnLan.cleanMacAddress(req)
        if (WakeOnLan.isValidMacAddress(cleanReqMac)) {
            pcs.firstOrNull { WakeOnLan.cleanMacAddress(it.macAddress).equals(cleanReqMac, ignoreCase = true) }?.let { return it }
        }

        // 5. Fallback when there is only ONE PC registered in Slave
        if (pcs.size == 1) {
            return pcs.first()
        }

        return null
    }
}
