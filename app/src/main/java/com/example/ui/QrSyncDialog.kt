package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import com.example.util.LocalStrings
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AppRole
import com.example.model.MasterPc
import com.example.model.MqttConfig
import com.example.model.QrSyncData
import com.example.model.SlavePc
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrSyncDialog(
    role: AppRole,
    currentMqttConfig: MqttConfig,
    pcNames: List<String>,
    slavePcs: List<SlavePc> = emptyList(),
    onImportSyncData: (QrSyncData) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var selectedTab by remember { mutableIntStateOf(if (role == AppRole.SLAVE) 0 else 1) }
    var includeCredentials by remember { mutableStateOf(false) }
    var includeFullSlavePcs by remember { mutableStateOf(false) }

    // Generate QR payload (always includes useSsl and sharedSecret; credentials & full Slave PCs optional)
    val qrJsonString = remember(currentMqttConfig, pcNames, slavePcs, includeCredentials, includeFullSlavePcs) {
        val json = JSONObject().apply {
            put("v", 2)
            put("broker", currentMqttConfig.brokerHost)
            put("port", currentMqttConfig.brokerPort)
            put("useSsl", currentMqttConfig.useSsl)
            put("cmdTopic", currentMqttConfig.commandTopic)
            put("statusTopic", currentMqttConfig.statusTopic)
            if (currentMqttConfig.sharedSecret.isNotBlank()) {
                put("sharedSecret", currentMqttConfig.sharedSecret)
            }
            if (includeCredentials) {
                if (currentMqttConfig.username.isNotBlank()) put("username", currentMqttConfig.username)
                if (currentMqttConfig.password.isNotBlank()) put("password", currentMqttConfig.password)
            }
            val arr = JSONArray()
            pcNames.forEach { arr.put(it) }
            put("pcs", arr)
            if (includeFullSlavePcs && slavePcs.isNotEmpty()) {
                val fullArr = JSONArray()
                slavePcs.forEach { pc ->
                    fullArr.put(JSONObject().apply {
                        put("id", pc.id)
                        put("name", pc.name)
                        put("macAddress", pc.macAddress)
                        put("broadcastIp", pc.broadcastIp)
                        put("ipAddress", pc.ipAddress)
                        put("checkPort", pc.checkPort)
                        put("port", pc.port)
                        if (!pc.launchPackageOnWake.isNullOrBlank()) put("launchPackageOnWake", pc.launchPackageOnWake)
                        if (!pc.launchAppName.isNullOrBlank()) put("launchAppName", pc.launchAppName)
                        if (pc.remotePowerBaseUrl.isNotBlank()) put("remotePowerBaseUrl", pc.remotePowerBaseUrl)
                        if (pc.remotePowerToken.isNotBlank()) put("remotePowerToken", pc.remotePowerToken)
                    })
                }
                put("fullSlavePcs", fullArr)
            }
        }
        json.toString()
    }

    val qrBitmap = remember(qrJsonString) {
        generateQrBitmap(qrJsonString, 512)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sincronização QR Code",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Tabs: Exportar / Ler QR Code
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Gerar QR (Exportar)", fontWeight = FontWeight.SemiBold) },
                        icon = { Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Ler QR / Colar", fontWeight = FontWeight.SemiBold) },
                        icon = { Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (selectedTab == 0) {
                    // TAB 0: EXPORT QR CODE
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Aponte a câmara do outro dispositivo para sincronizar instantaneamente o broker MQTT e todos os nomes dos PCs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        qrBitmap?.let { bmp ->
                            Box(
                                modifier = Modifier
                                    .size(220.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(androidx.compose.ui.graphics.Color.White)
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "QR Code de Sincronização",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "PCs incluídos: ${pcNames.joinToString(", ")}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = includeCredentials,
                                onCheckedChange = { includeCredentials = it }
                            )
                            Text(
                                text = strings.includeCredentials,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (role == AppRole.SLAVE && slavePcs.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = includeFullSlavePcs,
                                    onCheckedChange = { includeFullSlavePcs = it }
                                )
                                Text(
                                    text = strings.includeFullSlavePcs,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("MQTT_WOL_SYNC", qrJsonString)
                                cm.setPrimaryClip(clip)
                                Toast.makeText(context, "Código copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("copy_sync_code_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Copiar Código Texto")
                        }
                    }
                } else {
                    // TAB 1: SCAN QR CODE / PASTE
                    QrScanView(
                        onQrScanned = { payloadStr ->
                            parseAndImport(payloadStr, context, onImportSyncData, onDismiss)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QrScanView(
    onQrScanned: (String) -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    // Auto-request permission on opening scanner tab if not granted yet
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    var manualCodeText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (hasCameraPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
            ) {
                CameraXScanner(onQrDetected = onQrScanned)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Aponte a câmara para o QR Code exibido no outro telemóvel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Permissão de câmara necessária para ler o QR Code diretamente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Permitir Câmara")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Manual Paste Option
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Ou colar código de sincronização:",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualCodeText,
                    onValueChange = { manualCodeText = it },
                    label = { Text("Código JSON copiado") },
                    modifier = Modifier.fillMaxWidth().testTag("paste_code_input"),
                    maxLines = 3,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val text = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                if (text.isNotBlank()) {
                                    manualCodeText = text
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Colar")
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (manualCodeText.isNotBlank()) {
                            onQrScanned(manualCodeText)
                        } else {
                            Toast.makeText(context, "Cole o código antes de importar", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("import_sync_button"),
                    enabled = manualCodeText.isNotBlank()
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Importar Configurações")
                }
            }
        }
    }
}

@Composable
private fun CameraXScanner(onQrDetected: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasDetected = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val cameraProviderFuture = remember(context) { ProcessCameraProvider.getInstance(context) }

    DisposableEffect(cameraProviderFuture, executor) {
        onDispose {
            try {
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            } catch (_: Exception) {}
            executor.shutdownNow()
        }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)

            cameraProviderFuture.addListener({
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                        try {
                            if (!hasDetected.get()) {
                                val text = decodeQr(imageProxy)
                                if (text != null && text.isNotBlank() && hasDetected.compareAndSet(false, true)) {
                                    previewView.post {
                                        onQrDetected(text)
                                    }
                                }
                            }
                        } finally {
                            imageProxy.close()
                        }
                    }

                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                } catch (_: Exception) {}
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun decodeQr(image: ImageProxy): String? {
    return try {
        val yPlane = image.planes[0]
        val yBuffer = yPlane.buffer
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val width = image.width
        val height = image.height

        val yData = ByteArray(width * height)
        val remaining = yBuffer.remaining()

        if (rowStride == width && pixelStride == 1 && remaining >= width * height) {
            yBuffer.get(yData, 0, width * height)
        } else if (pixelStride == 1) {
            for (row in 0 until height) {
                yBuffer.position(row * rowStride)
                yBuffer.get(yData, row * width, width)
            }
        } else {
            var offset = 0
            for (row in 0 until height) {
                val rowStart = row * rowStride
                for (col in 0 until width) {
                    yData[offset++] = yBuffer.get(rowStart + col * pixelStride)
                }
            }
        }

        val rotation = image.imageInfo.rotationDegrees
        val (finalData, finalWidth, finalHeight) = rotateYData(yData, width, height, rotation)

        val source = PlanarYUVLuminanceSource(
            finalData,
            finalWidth,
            finalHeight,
            0,
            0,
            finalWidth,
            finalHeight,
            false
        )

        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        val reader = MultiFormatReader().apply { setHints(hints) }

        // 1. Try HybridBinarizer
        try {
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            return reader.decodeWithState(bitmap).text
        } catch (_: Exception) {}

        // 2. Try GlobalHistogramBinarizer
        try {
            val bitmap = BinaryBitmap(GlobalHistogramBinarizer(source))
            return reader.decodeWithState(bitmap).text
        } catch (_: Exception) {}

        // 3. Try Inverted Luminance (for OLED / dark theme QR codes)
        try {
            val invertedSource = source.invert()
            val bitmap = BinaryBitmap(HybridBinarizer(invertedSource))
            return reader.decodeWithState(bitmap).text
        } catch (_: Exception) {}

        null
    } catch (_: Exception) {
        null
    }
}

private fun rotateYData(
    data: ByteArray,
    width: Int,
    height: Int,
    rotation: Int
): Triple<ByteArray, Int, Int> {
    return when (rotation) {
        90 -> {
            val rotated = ByteArray(width * height)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    rotated[x * height + (height - y - 1)] = data[x + y * width]
                }
            }
            Triple(rotated, height, width)
        }
        180 -> {
            val rotated = ByteArray(width * height)
            for (i in 0 until width * height) {
                rotated[i] = data[width * height - 1 - i]
            }
            Triple(rotated, width, height)
        }
        270 -> {
            val rotated = ByteArray(width * height)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    rotated[(width - x - 1) * height + y] = data[x + y * width]
                }
            }
            Triple(rotated, height, width)
        }
        else -> Triple(data, width, height)
    }
}

private fun parseAndImport(
    raw: String,
    context: Context,
    onImport: (QrSyncData) -> Unit,
    onDismiss: () -> Unit
) {
    try {
        val json = JSONObject(raw.trim())
        val broker = json.optString("broker", "broker.emqx.io")
        val port = json.optInt("port", 1883)
        val useSsl = json.optBoolean("useSsl", port == 8883)
        val username = json.optString("username", "")
        val password = json.optString("password", "")
        val sharedSecret = json.optString("sharedSecret", "")
        val cmdTopic = json.optString("cmdTopic", "wol/command")
        val statusTopic = json.optString("statusTopic", "wol/status")

        val pcs = mutableListOf<String>()
        val arr = json.optJSONArray("pcs")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val n = arr.getString(i).trim()
                if (n.isNotEmpty()) pcs.add(n)
            }
        }

        val fullSlavePcs = mutableListOf<SlavePc>()
        val fullArr = json.optJSONArray("fullSlavePcs")
        if (fullArr != null) {
            for (i in 0 until fullArr.length()) {
                val obj = fullArr.getJSONObject(i)
                fullSlavePcs.add(
                    SlavePc(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        name = obj.optString("name", "PC $i"),
                        macAddress = obj.optString("macAddress", "00:00:00:00:00:00"),
                        broadcastIp = obj.optString("broadcastIp", "255.255.255.255"),
                        ipAddress = obj.optString("ipAddress", "192.168.1.100"),
                        checkPort = obj.optInt("checkPort", 0),
                        port = obj.optInt("port", 9),
                        launchPackageOnWake = obj.optString("launchPackageOnWake", "").ifBlank { null },
                        launchAppName = obj.optString("launchAppName", "").ifBlank { null },
                        remotePowerBaseUrl = obj.optString("remotePowerBaseUrl", ""),
                        remotePowerToken = obj.optString("remotePowerToken", "")
                    )
                )
            }
        }

        if (pcs.isEmpty() && fullSlavePcs.isEmpty()) {
            Toast.makeText(context, "Código lido sem PCs especificados!", Toast.LENGTH_SHORT).show()
        }

        val data = QrSyncData(
            v = json.optInt("v", 2),
            broker = broker,
            port = port,
            cmdTopic = cmdTopic,
            statusTopic = statusTopic,
            pcs = pcs,
            useSsl = useSsl,
            username = username,
            password = password,
            sharedSecret = sharedSecret,
            fullSlavePcs = fullSlavePcs
        )
        onImport(data)
        Toast.makeText(context, "Sincronizado com sucesso! ${if (fullSlavePcs.isNotEmpty()) fullSlavePcs.size else pcs.size} PCs importados.", Toast.LENGTH_LONG).show()
        onDismiss()
    } catch (e: Exception) {
        Toast.makeText(context, "Formato QR inválido: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun generateQrBitmap(content: String, size: Int): Bitmap? {
    return try {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        bmp
    } catch (_: Exception) {
        null
    }
}
