package com.example.util

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.model.DiscoveredDevice
import com.example.model.RemotePowerAction
import com.example.model.SlaveBatteryInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.FileReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.util.Collections
import java.util.regex.Pattern

object NetworkUtils {

    @Volatile
    var lastArpScanWasRestricted: Boolean = false
        private set

    data class WifiStatus(
        val isConnected: Boolean,
        val ipAddress: String,
        val broadcastAddress: String,
        val interfaceName: String,
        val ssid: String = "",
        val prefixLength: Int = 24
    )

    fun getWifiStatus(context: Context): WifiStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        var isWifi = false

        if (cm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val activeNetwork = cm.activeNetwork
                val caps = cm.getNetworkCapabilities(activeNetwork)
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    isWifi = true
                }
            } else {
                @Suppress("DEPRECATION")
                val netInfo = cm.activeNetworkInfo
                @Suppress("DEPRECATION")
                if (netInfo != null && netInfo.type == ConnectivityManager.TYPE_WIFI && netInfo.isConnected) {
                    isWifi = true
                }
            }
        }

        var ip = "0.0.0.0"
        var bcast = "255.255.255.255"
        var iface = ""
        var prefixLen = 24

        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (ni in interfaces) {
                if (ni.isLoopback || !ni.isUp) continue
                val addresses = Collections.list(ni.inetAddresses)
                for (addr in addresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val hostAddr = addr.hostAddress ?: continue
                        if (ni.name.startsWith("wlan") || hostAddr.startsWith("192.168.") || hostAddr.startsWith("10.") || hostAddr.startsWith("172.")) {
                            ip = hostAddr
                            iface = ni.name

                            for (interfaceAddress in ni.interfaceAddresses) {
                                val broadcast = interfaceAddress.broadcast
                                if (broadcast != null && broadcast is Inet4Address) {
                                    bcast = broadcast.hostAddress ?: "255.255.255.255"
                                    prefixLen = interfaceAddress.networkPrefixLength.toInt().coerceIn(8, 30)
                                }
                            }
                            if (ni.name.startsWith("wlan")) break
                        }
                    }
                }
                if (iface.startsWith("wlan")) break
            }
        } catch (_: Exception) {}

        var ssid = ""
        try {
            val rawSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && cm != null) {
                val activeNetwork = cm.activeNetwork
                val caps = cm.getNetworkCapabilities(activeNetwork)
                val wifiInfo = caps?.transportInfo as? android.net.wifi.WifiInfo
                wifiInfo?.ssid ?: ""
            } else {
                @Suppress("DEPRECATION")
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                wm?.connectionInfo?.ssid ?: ""
            }
            if (rawSsid.isNotBlank() && rawSsid != "<unknown ssid>") {
                ssid = rawSsid.replace("\"", "")
            }
        } catch (_: Exception) {}

        return WifiStatus(
            isConnected = isWifi || ip != "0.0.0.0",
            ipAddress = ip,
            broadcastAddress = bcast,
            interfaceName = iface,
            ssid = ssid,
            prefixLength = prefixLen
        )
    }

    /**
     * Checks if a target computer is ON (Ligado) or OFF (Desligado).
     */
    /**
     * Checks if a target computer is ON (Ligado) or OFF (Desligado) with ICMP ping and TCP socket verification.
     */
    suspend fun checkPcOnline(
        ipOrHost: String,
        customPort: Int = 0,
        timeoutMs: Int = 1200
    ): Pair<Boolean, Long> = withContext(Dispatchers.IO) {
        val cleanHost = ipOrHost.trim()
        if (cleanHost.isBlank() || cleanHost == "255.255.255.255" || cleanHost == "0.0.0.0") {
            return@withContext Pair(false, 0L)
        }

        val startTime = System.currentTimeMillis()

        // 1. Try real system ping binary (standard on Linux/Android) and always destroy on timeout
        var pingProcess: Process? = null
        try {
            val process = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", cleanHost)
                .redirectErrorStream(true)
                .start()
            pingProcess = process
            val finished = process.waitFor(1000, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (finished && process.exitValue() == 0) {
                val elapsed = System.currentTimeMillis() - startTime
                return@withContext Pair(true, elapsed.coerceAtLeast(1L))
            }
            if (!finished) {
                process.destroyForcibly()
            }
        } catch (_: Exception) {
            try { pingProcess?.destroyForcibly() } catch (_: Exception) {}
        } finally {
            try { pingProcess?.inputStream?.close() } catch (_: Exception) {}
            try { pingProcess?.outputStream?.close() } catch (_: Exception) {}
            try { pingProcess?.errorStream?.close() } catch (_: Exception) {}
        }

        // 2. Try InetAddress.isReachable
        try {
            val inet = InetAddress.getByName(cleanHost)
            if (inet.isReachable(timeoutMs.coerceAtMost(600))) {
                val elapsed = System.currentTimeMillis() - startTime
                return@withContext Pair(true, elapsed.coerceAtLeast(1L))
            }

            // 3. Try TCP socket connect on common ports (SMB, RPC, HTTP, SSH, RDP)
            val portsToTry = if (customPort > 0) listOf(customPort) else listOf(445, 135, 80, 22, 3389)
            val socketTimeout = (timeoutMs / portsToTry.size).coerceIn(180, 350)

            for (port in portsToTry) {
                try {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(inet, port), socketTimeout)
                        val elapsed = System.currentTimeMillis() - startTime
                        return@withContext Pair(true, elapsed.coerceAtLeast(1L))
                    }
                } catch (e: java.net.ConnectException) {
                    val msg = e.message?.lowercase() ?: ""
                    // Only count as online if connection was genuinely refused by the active host OS
                    if (msg.contains("refused") || msg.contains("recusada")) {
                        val elapsed = System.currentTimeMillis() - startTime
                        return@withContext Pair(true, elapsed.coerceAtLeast(1L))
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        return@withContext Pair(false, 0L)
    }

    /**
     * Multiple confirmation probes to guarantee accurate status without false positives
     * (Várias confirmações de estado antes de reportar).
     */
    suspend fun verifyPcOnlineConfirmed(
        ipOrHost: String,
        customPort: Int = 0,
        timeoutMs: Int = 1200
    ): Pair<Boolean, Long> = withContext(Dispatchers.IO) {
        val cleanHost = ipOrHost.trim()
        if (cleanHost.isBlank() || cleanHost == "255.255.255.255" || cleanHost == "0.0.0.0") {
            return@withContext Pair(false, 0L)
        }

        val firstCheck = checkPcOnline(cleanHost, customPort, timeoutMs)

        // Run a second confirmation probe with brief delay to avoid false positives
        kotlinx.coroutines.delay(180L)
        val secondCheck = checkPcOnline(cleanHost, customPort, timeoutMs)

        if (firstCheck.first && secondCheck.first) {
            // Both probes confirm online
            return@withContext Pair(true, (firstCheck.second + secondCheck.second) / 2)
        } else if (firstCheck.first || secondCheck.first) {
            // Tie breaker third probe
            kotlinx.coroutines.delay(150L)
            val thirdCheck = checkPcOnline(cleanHost, customPort, timeoutMs)
            val onlineVotes = (if (firstCheck.first) 1 else 0) + (if (secondCheck.first) 1 else 0) + (if (thirdCheck.first) 1 else 0)
            val isOnline = onlineVotes >= 2
            val avgTime = if (isOnline) {
                listOf(firstCheck, secondCheck, thirdCheck).filter { it.first }.map { it.second }.average().toLong()
            } else 0L
            return@withContext Pair(isOnline, avgTime)
        } else {
            // Both confirmed offline
            return@withContext Pair(false, 0L)
        }
    }

    /**
     * Scans local Wi-Fi subnet (e.g. 192.168.1.1 to 254) to discover devices,
     * resolving IP and MAC addresses via ping sweep and Linux kernel ARP table.
     */
    suspend fun scanLocalSubnet(
        context: Context,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<DiscoveredDevice> = withContext(Dispatchers.IO) {
        val wifi = getWifiStatus(context)
        val localIp = wifi.ipAddress
        if (localIp == "0.0.0.0" || !localIp.contains(".")) {
            return@withContext emptyList()
        }

        val hostIps = computeScanTargets(localIp, wifi.prefixLength)
        val activeIps = Collections.synchronizedList(mutableListOf<String>())
        val total = hostIps.size
        var completed = 0

        coroutineScope {
            val chunks = hostIps.chunked(32)
            for (chunk in chunks) {
                chunk.map { testIp ->
                    async {
                        try {
                            val addr = InetAddress.getByName(testIp)
                            val reachable = addr.isReachable(180) || canConnectQuick(addr)
                            if (reachable) {
                                activeIps.add(testIp)
                            }
                        } catch (_: Exception) {}
                        synchronized(this@coroutineScope) {
                            completed++
                            if (completed % 10 == 0 || completed == total) {
                                onProgress(completed, total)
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        // Read ARP table from /proc/net/arp or fall back to `ip neigh show`
        val arpMap = readArpTable()
        lastArpScanWasRestricted = arpMap.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val subnetPrefix = localIp.substring(0, localIp.lastIndexOf(".") + 1)
        val results = mutableListOf<DiscoveredDevice>()
        for (ip in activeIps) {
            val mac = arpMap[ip] ?: ""
            var hostname = ""
            try {
                val addr = InetAddress.getByName(ip)
                val h = addr.hostName
                if (h != ip) {
                    hostname = h
                }
            } catch (_: Exception) {}

            results.add(
                DiscoveredDevice(
                    ip = ip,
                    mac = mac,
                    hostname = hostname,
                    isReachable = true
                )
            )
        }

        // Also add any ARP entries in the same subnet that weren't caught in activeIps
        val targetSet = hostIps.toSet()
        for ((ip, mac) in arpMap) {
            if ((ip in targetSet || ip.startsWith(subnetPrefix)) && results.none { it.ip == ip } && ip != localIp) {
                results.add(
                    DiscoveredDevice(
                        ip = ip,
                        mac = mac,
                        hostname = "",
                        isReachable = true
                    )
                )
            }
        }

        results.sortBy { dev ->
            ipToLong(dev.ip)
        }
        results
    }

    private fun ipToLong(ip: String): Long {
        return try {
            val parts = ip.split(".")
            if (parts.size != 4) return 0L
            ((parts[0].toLong() and 0xFF) shl 24) or
                ((parts[1].toLong() and 0xFF) shl 16) or
                ((parts[2].toLong() and 0xFF) shl 8) or
                (parts[3].toLong() and 0xFF)
        } catch (_: Exception) { 0L }
    }

    private fun longToIp(value: Long): String {
        return "${(value shr 24) and 0xFF}.${(value shr 16) and 0xFF}.${(value shr 8) and 0xFF}.${value and 0xFF}"
    }

    private fun computeScanTargets(localIp: String, prefixLength: Int): List<String> {
        val localLong = ipToLong(localIp)
        if (localLong == 0L) return emptyList()
        // Cap broad subnets (e.g. /16) to the surrounding /22 (1022 hosts) or exact subnet for /23../30
        val effectivePrefix = prefixLength.coerceIn(22, 30)
        val mask = (-1L shl (32 - effectivePrefix)) and 0xFFFFFFFFL
        val network = localLong and mask
        val broadcast = network or (mask.inv() and 0xFFFFFFFFL)
        val targets = mutableListOf<String>()
        var addr = network + 1
        while (addr < broadcast && targets.size < 1022) {
            if (addr != localLong) {
                targets.add(longToIp(addr))
            }
            addr++
        }
        return targets
    }

    private fun canConnectQuick(addr: InetAddress): Boolean {
        for (port in listOf(445, 135, 80)) {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(addr, port), 120)
                    return true
                }
            } catch (e: java.net.ConnectException) {
                return true
            } catch (_: Exception) {}
        }
        return false
    }

    /**
     * Reads /proc/net/arp on Linux/Android and falls back to `ip neigh show` when blocked by SELinux (Android 10+).
     */
    private fun readArpTable(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val macPattern = Pattern.compile("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")
        try {
            BufferedReader(FileReader("/proc/net/arp")).use { reader ->
                var line: String?
                reader.readLine()
                while (reader.readLine().also { line = it } != null) {
                    val tokens = line!!.split("\\s+".toRegex())
                    if (tokens.size >= 4) {
                        val ip = tokens[0]
                        val mac = tokens[3].uppercase()
                        if (macPattern.matcher(mac).matches() && mac != "00:00:00:00:00:00") {
                            map[ip] = mac
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        if (map.isEmpty()) {
            var neighProcess: Process? = null
            try {
                val proc = ProcessBuilder("/system/bin/ip", "neigh", "show")
                    .redirectErrorStream(true)
                    .start()
                neighProcess = proc
                val lladdrPattern = Pattern.compile("^(\\d+\\.\\d+\\.\\d+\\.\\d+)\\s+.*lladdr\\s+([0-9A-Fa-f:]{17})")
                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val matcher = lladdrPattern.matcher(line ?: "")
                        if (matcher.find()) {
                            val ip = matcher.group(1) ?: continue
                            val mac = matcher.group(2)?.uppercase() ?: continue
                            if (mac != "00:00:00:00:00:00") {
                                map[ip] = mac
                            }
                        }
                    }
                }
                if (!proc.waitFor(1500, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                }
            } catch (_: Exception) {
                try { neighProcess?.destroyForcibly() } catch (_: Exception) {}
            }
        }
        return map
    }

    /**
     * Sends an optional local HTTP POST webhook to trigger PC Shutdown / Reboot / Sleep
     * (e.g. via a lightweight local PC agent or Home Assistant webhook).
     */
    suspend fun sendRemotePowerWebhook(
        baseUrl: String,
        token: String,
        action: RemotePowerAction
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) {
            return@withContext Pair(false, "URL de controlo de energia não configurada no Slave.")
        }
        val endpoint = "$cleanBase/${action.wireName}"
        var conn: HttpURLConnection? = null
        try {
            val url = URL(endpoint)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${token.trim()}")
                }
            }
            val body = "{\"action\":\"${action.wireName}\"}".toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val ok = code in 200..299
            val msg = if (ok) {
                "Comando '${action.wireName}' aceite (HTTP $code)"
            } else {
                "Falha no comando '${action.wireName}' (HTTP $code)"
            }
            Pair(ok, msg)
        } catch (e: Exception) {
            Pair(false, "Erro HTTP ao enviar '${action.wireName}': ${e.localizedMessage ?: e.message}")
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Reads battery percentage and charging state for Slave optimization (Melhoria 7)
     */
    fun getBatteryInfo(context: Context): SlaveBatteryInfo {
        try {
            val ifilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val batteryStatus: Intent? = context.registerReceiver(null, ifilter)
            val level: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else 100

            val status: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

            val wifi = getWifiStatus(context)
            val isLowBatteryThrottled = percent <= 15 && !isCharging

            return SlaveBatteryInfo(
                batteryPercent = percent,
                isCharging = isCharging,
                wifiSsid = wifi.ssid.ifBlank { wifi.interfaceName },
                isLowBatteryThrottled = isLowBatteryThrottled,
                timestamp = System.currentTimeMillis()
            )
        } catch (_: Exception) {
            return SlaveBatteryInfo()
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        }
        return true
    }

    fun openBackgroundPowerSettings(context: Context): Boolean {
        val candidates = listOf(
            android.content.ComponentName("com.transsion.phonemaster", "com.transsion.phonemaster.autostart.AutoStartManageActivity"),
            android.content.ComponentName("com.transsion.phonemaster", "com.transsion.phonemaster.MainActivity"),
            android.content.ComponentName("com.transsion.phonemaster", "com.transsion.phonemaster.PowerCenterActivity")
        )
        for (component in candidates) {
            try {
                val intent = Intent().setComponent(component).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return true
            } catch (_: Exception) {}
        }
        // Fallback to standard battery settings
        return try {
            val intent = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        } catch (_: Exception) {
            openBackgroundPowerSettings(context)
        }
    }

    class LockHolder(private val context: Context) {
        private var wakeLock: PowerManager.WakeLock? = null
        private var wifiLock: WifiManager.WifiLock? = null
        private var multicastLock: WifiManager.MulticastLock? = null

        fun acquire(tag: String = "MQTT_WOL:Lock") {
            try {
                if (wakeLock == null) {
                    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag)?.apply {
                        setReferenceCounted(false)
                        acquire()
                    }
                }

                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                if (wm != null && wifiLock == null) {
                    @Suppress("DEPRECATION")
                    wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, tag).apply {
                        setReferenceCounted(false)
                        acquire()
                    }
                }
            } catch (_: Exception) {}
        }

        fun acquireMulticast(tag: String = "MQTT_WOL:Multicast") {
            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
                if (multicastLock == null) {
                    multicastLock = wm.createMulticastLock(tag).apply {
                        setReferenceCounted(false)
                        acquire()
                    }
                } else if (multicastLock?.isHeld == false) {
                    multicastLock?.acquire()
                }
            } catch (_: Exception) {}
        }

        fun releaseMulticast() {
            try {
                multicastLock?.let {
                    if (it.isHeld) it.release()
                }
                multicastLock = null
            } catch (_: Exception) {}
        }

        fun release() {
            try {
                wakeLock?.let {
                    if (it.isHeld) it.release()
                }
                wakeLock = null

                wifiLock?.let {
                    if (it.isHeld) it.release()
                }
                wifiLock = null

                releaseMulticast()
            } catch (_: Exception) {}
        }
    }

    /**
     * Retrieves the list of user-facing launchable apps installed on this device.
     */
    fun getInstalledLauncherApps(context: Context): List<com.example.model.InstalledAppInfo> {
        return try {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, android.content.pm.PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            val currentPkg = context.packageName
            resolveInfos.mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == currentPkg) return@mapNotNull null
                val label = ri.loadLabel(pm)?.toString() ?: pkg
                com.example.model.InstalledAppInfo(packageName = pkg, appName = label)
            }.distinctBy { it.packageName }
             .sortedBy { it.appName.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
