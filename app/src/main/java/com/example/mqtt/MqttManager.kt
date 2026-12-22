package com.example.mqtt

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.example.model.MqttConfig
import com.example.model.MqttConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class LwtConfig(
    val topic: String,
    val payload: String,
    val qos: Int = 1,
    val retained: Boolean = true
)

class MqttManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectionMutex = Mutex()
    private val connectionGeneration = AtomicLong(0L)

    @Volatile
    private var client: MqttClient? = null
    @Volatile
    private var currentConfig: MqttConfig? = null
    @Volatile
    private var currentLwt: LwtConfig? = null
    private val subscribedTopics = mutableSetOf<String>()

    private val _connectionState = MutableStateFlow(MqttConnectionState.DISCONNECTED)
    val connectionState: StateFlow<MqttConnectionState> = _connectionState.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<Pair<String, String>> = _incomingMessages.asSharedFlow()

    private var reconnectJob: Job? = null
    @Volatile
    private var isUserDisconnected = false
    @Volatile
    private var isDestroyed = false
    @Volatile
    private var reconnectAttempts = 0
    @Volatile
    private var networkAvailable = true
    @Volatile
    private var clientSuffix: String = ""

    private val networkCallbackRegistered = AtomicBoolean(false)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered.getAndSet(true)) return
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasUnavailable = !networkAvailable
                    networkAvailable = true
                    if (!isUserDisconnected && !isDestroyed && _connectionState.value != MqttConnectionState.CONNECTED) {
                        if (wasUnavailable || _connectionState.value == MqttConnectionState.DISCONNECTED || _connectionState.value == MqttConnectionState.ERROR) {
                            reconnectAttempts = 0
                            reconnectJob?.cancel()
                            val gen = connectionGeneration.get()
                            scope.launch { doConnect(gen) }
                        }
                    }
                }

                override fun onLost(network: Network) {
                    networkAvailable = hasActiveInternetNetwork(cm)
                }
            }
            networkCallback = callback
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                cm.registerDefaultNetworkCallback(callback)
            } else {
                cm.registerNetworkCallback(request, callback)
            }
            networkAvailable = hasActiveInternetNetwork(cm)
        } catch (_: Exception) {
            networkCallbackRegistered.set(false)
        }
    }

    private fun unregisterNetworkCallback() {
        if (!networkCallbackRegistered.getAndSet(false)) return
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val cb = networkCallback
            if (cm != null && cb != null) {
                cm.unregisterNetworkCallback(cb)
            }
        } catch (_: Exception) {}
        networkCallback = null
    }

    private fun hasActiveInternetNetwork(cm: ConnectivityManager): Boolean {
        return try {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    fun connect(
        config: MqttConfig,
        topicsToSubscribe: List<String> = emptyList(),
        clientIdSuffix: String = "",
        lwt: LwtConfig? = null
    ) {
        if (isDestroyed) return
        isUserDisconnected = false
        reconnectJob?.cancel()
        reconnectAttempts = 0
        currentConfig = config
        currentLwt = lwt
        clientSuffix = clientIdSuffix
        synchronized(subscribedTopics) {
            subscribedTopics.clear()
            subscribedTopics.addAll(topicsToSubscribe.map { it.trim() }.filter { it.isNotEmpty() })
        }
        registerNetworkCallback()
        val gen = connectionGeneration.incrementAndGet()

        scope.launch {
            doConnect(gen)
        }
    }

    private suspend fun doConnect(expectedGen: Long) = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            if (isUserDisconnected || isDestroyed || expectedGen != connectionGeneration.get()) {
                return@withLock
            }
            val config = currentConfig ?: return@withLock

            _connectionState.value = MqttConnectionState.CONNECTING
            _lastError.value = null

            closeClientSafely(client)
            client = null

            var candidateClient: MqttClient? = null
            try {
                val protocol = if (config.useSsl) "ssl" else "tcp"
                val brokerUri = "$protocol://${config.brokerHost.trim()}:${config.brokerPort}"
                val baseId = if (config.clientId.isNotBlank()) config.clientId else "wol_${System.currentTimeMillis() % 100000}"
                val clientId = when {
                    clientSuffix.isNotBlank() && !baseId.endsWith("_$clientSuffix") -> "${baseId}_$clientSuffix"
                    clientSuffix.isNotBlank() -> baseId
                    !baseId.endsWith("_mst") -> "${baseId}_mst"
                    else -> baseId
                }

                val newClient = MqttClient(brokerUri, clientId, MemoryPersistence())
                candidateClient = newClient

                val options = MqttConnectOptions().apply {
                    isAutomaticReconnect = false
                    isCleanSession = true
                    connectionTimeout = 12
                    keepAliveInterval = 30
                    if (config.username.isNotBlank()) {
                        userName = config.username
                    }
                    if (config.password.isNotBlank()) {
                        password = config.password.toCharArray()
                    }
                    currentLwt?.let { will ->
                        if (will.topic.isNotBlank()) {
                            setWill(
                                will.topic.trim(),
                                will.payload.toByteArray(StandardCharsets.UTF_8),
                                will.qos,
                                will.retained
                            )
                        }
                    }
                }

                newClient.setCallback(object : MqttCallbackExtended {
                    override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                        if (isUserDisconnected || isDestroyed || expectedGen != connectionGeneration.get()) return
                        _connectionState.value = MqttConnectionState.CONNECTED
                        _lastError.value = null
                        reconnectAttempts = 0

                        val topics = synchronized(subscribedTopics) { subscribedTopics.toList() }
                        if (topics.isNotEmpty()) {
                            try {
                                val qosArray = IntArray(topics.size) { 1 }
                                newClient.subscribe(topics.toTypedArray(), qosArray)
                            } catch (e: Exception) {
                                _lastError.value = "Falha ao subscrever: ${e.message}"
                            }
                        }
                    }

                    override fun connectionLost(cause: Throwable?) {
                        if (expectedGen != connectionGeneration.get() || isDestroyed) return
                        _connectionState.value = MqttConnectionState.DISCONNECTED
                        _lastError.value = cause?.localizedMessage ?: "Conexão perdida com o broker"
                        if (!isUserDisconnected) {
                            scheduleReconnect(expectedGen)
                        }
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        if (expectedGen != connectionGeneration.get() || isDestroyed) return
                        if (topic != null && message != null) {
                            val payload = String(message.payload, StandardCharsets.UTF_8)
                            _incomingMessages.tryEmit(Pair(topic, payload))
                        }
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                newClient.connect(options)

                if (isUserDisconnected || isDestroyed || expectedGen != connectionGeneration.get()) {
                    closeClientSafely(newClient)
                    return@withLock
                }

                client = newClient
                _connectionState.value = MqttConnectionState.CONNECTED
                reconnectAttempts = 0
            } catch (e: Exception) {
                closeClientSafely(candidateClient)
                if (isUserDisconnected || isDestroyed || expectedGen != connectionGeneration.get()) {
                    return@withLock
                }
                _connectionState.value = MqttConnectionState.ERROR
                _lastError.value = e.localizedMessage ?: "Erro ao ligar ao broker MQTT"
                scheduleReconnect(expectedGen)
            }
        }
    }

    private fun closeClientSafely(target: MqttClient?) {
        if (target == null) return
        try {
            if (target.isConnected) {
                target.disconnect(500)
            }
        } catch (_: Exception) {}
        try {
            target.close()
        } catch (_: Exception) {}
    }

    private fun scheduleReconnect(expectedGen: Long) {
        if (isUserDisconnected || isDestroyed || expectedGen != connectionGeneration.get()) return
        if (!networkAvailable) return // Wait for NetworkCallback.onAvailable
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            reconnectAttempts++
            val delaySeconds = when {
                reconnectAttempts <= 1 -> 5L
                reconnectAttempts == 2 -> 8L
                reconnectAttempts == 3 -> 12L
                else -> 15L
            }
            delay(delaySeconds * 1000L)
            if (isActive &&
                !isUserDisconnected &&
                !isDestroyed &&
                networkAvailable &&
                expectedGen == connectionGeneration.get() &&
                _connectionState.value != MqttConnectionState.CONNECTED
            ) {
                doConnect(expectedGen)
            }
        }
    }

    fun subscribe(topic: String) {
        val cleanTopic = topic.trim()
        if (cleanTopic.isEmpty()) return
        synchronized(subscribedTopics) {
            subscribedTopics.add(cleanTopic)
        }
        val activeClient = client
        if (activeClient?.isConnected == true) {
            scope.launch {
                try {
                    activeClient.subscribe(cleanTopic, 1)
                } catch (e: Exception) {
                    _lastError.value = "Erro ao subscrever: ${e.message}"
                }
            }
        }
    }

    suspend fun publish(
        topic: String,
        messageText: String,
        qos: Int = 1,
        retained: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanTopic = topic.trim()
        val activeClient = client
        if (cleanTopic.isEmpty() || activeClient == null || !activeClient.isConnected) {
            _lastError.value = "Não é possível publicar: Broker MQTT não está ligado."
            return@withContext false
        }

        try {
            val message = MqttMessage(messageText.toByteArray(StandardCharsets.UTF_8)).apply {
                this.qos = qos
                this.isRetained = retained
            }
            activeClient.publish(cleanTopic, message)
            true
        } catch (e: Exception) {
            _lastError.value = "Falha na publicação MQTT: ${e.localizedMessage ?: e.message}"
            false
        }
    }

    fun disconnect() {
        isUserDisconnected = true
        connectionGeneration.incrementAndGet()
        reconnectJob?.cancel()
        unregisterNetworkCallback()
        if (isDestroyed) return
        scope.launch {
            connectionMutex.withLock {
                closeClientSafely(client)
                client = null
                _connectionState.value = MqttConnectionState.DISCONNECTED
            }
        }
    }

    /**
     * Permanently shuts down this MqttManager, releasing network callbacks, client sockets,
     * and the internal coroutine scope. Use for short-lived instances (tests, one-shot senders)
     * or Service onDestroy().
     */
    fun destroy() {
        if (isDestroyed) return
        isDestroyed = true
        isUserDisconnected = true
        connectionGeneration.incrementAndGet()
        reconnectJob?.cancel()
        unregisterNetworkCallback()
        val activeClient = client
        client = null
        _connectionState.value = MqttConnectionState.DISCONNECTED
        Thread {
            closeClientSafely(activeClient)
        }.start()
        scope.cancel()
    }
}
