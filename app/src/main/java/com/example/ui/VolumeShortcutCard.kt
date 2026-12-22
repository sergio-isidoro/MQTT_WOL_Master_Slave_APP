package com.example.ui

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.SlavePc
import com.example.model.VolumeShortcutConfig
import com.example.model.VolumeTriggerButton
import com.example.service.WolSlaveService
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusYellow
import com.example.util.VolumeWakeCoordinator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VolumeShortcutCard(
    config: VolumeShortcutConfig,
    slavePcs: List<SlavePc>,
    onConfigChange: (VolumeShortcutConfig) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isSlaveServiceRunning by WolSlaveService.isRunning.collectAsState()
    var isAccessibilityActive by remember {
        mutableStateOf(VolumeWakeCoordinator.isAccessibilityServiceEnabled(context))
    }
    var canFullScreenIntent by remember {
        mutableStateOf(VolumeWakeCoordinator.canUseFullScreenIntent(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityActive = VolumeWakeCoordinator.isAccessibilityServiceEnabled(context)
                canFullScreenIntent = VolumeWakeCoordinator.canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (config.enabled) StatusGreen.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Column(modifier = Modifier.padding(if (compact) 11.dp else 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = if (config.enabled) StatusGreen else Color.Gray,
                        modifier = Modifier.size(if (compact) 18.dp else 20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Atalho Botão de Volume",
                            fontSize = if (compact) 12.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (config.enabled) StatusGreen else Color.Gray,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Só com ecrã desligado e bloqueado • Abre app",
                                fontSize = 10.sp,
                                color = Color.LightGray
                            )
                        }
                    }
                }

                Switch(
                    checked = config.enabled,
                    onCheckedChange = { enabled ->
                        val autoSelectFirst = if (enabled && config.selectedPcIds.isEmpty() && slavePcs.isNotEmpty()) {
                            setOf(slavePcs.first().id)
                        } else {
                            config.selectedPcIds
                        }
                        if (enabled && !isSlaveServiceRunning) {
                            WolSlaveService.start(context)
                        }
                        onConfigChange(config.copy(enabled = enabled, selectedPcIds = autoSelectFirst))
                    },
                    modifier = Modifier.testTag("volume_shortcut_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = StatusGreen,
                        checkedTrackColor = StatusGreen.copy(alpha = 0.4f)
                    )
                )
            }

            AnimatedVisibility(visible = config.enabled) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    // 1. Trigger key selection (Volume +, Volume -, or Both)
                    Text(
                        text = "Tecla de disparo:",
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        VolumeTriggerButton.entries.forEach { btn ->
                            val selected = config.triggerButton == btn
                            FilterChip(
                                selected = selected,
                                onClick = { onConfigChange(config.copy(triggerButton = btn)) },
                                label = { Text(btn.label, fontSize = 11.sp) },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusGreen.copy(alpha = 0.25f),
                                    selectedLabelColor = StatusGreen,
                                    selectedLeadingIconColor = StatusGreen
                                ),
                                modifier = Modifier.testTag("volume_trigger_${btn.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 2. Selected target Slave PCs (single or multiple)
                    val activeSelectedIds = config.selectedPcIds.filter { id -> slavePcs.any { it.id == id } }.toSet()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Dispositivo(s) selecionado(s):",
                            fontSize = 11.sp,
                            color = Color.LightGray,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${activeSelectedIds.size} de ${slavePcs.size}",
                            fontSize = 10.sp,
                            color = if (activeSelectedIds.isNotEmpty()) StatusGreen else StatusYellow,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))

                    if (slavePcs.isEmpty()) {
                        Text(
                            text = "Adicione pelo menos 1 PC no Slave para selecionar aqui.",
                            fontSize = 11.sp,
                            color = StatusYellow
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (slavePcs.size > 1) {
                                val allSelected = activeSelectedIds.size == slavePcs.size
                                FilterChip(
                                    selected = allSelected,
                                    onClick = {
                                        val nextIds = if (allSelected) emptySet() else slavePcs.map { it.id }.toSet()
                                        onConfigChange(config.copy(selectedPcIds = nextIds))
                                    },
                                    label = { Text("Todos", fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StatusGreen.copy(alpha = 0.25f),
                                        selectedLabelColor = StatusGreen
                                    )
                                )
                            }

                            slavePcs.forEach { pc ->
                                val isSelected = pc.id in activeSelectedIds
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        val nextIds = if (isSelected) {
                                            activeSelectedIds - pc.id
                                        } else {
                                            activeSelectedIds + pc.id
                                        }
                                        onConfigChange(config.copy(selectedPcIds = nextIds))
                                    },
                                    label = { Text(pc.name, fontSize = 11.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.Check else Icons.Default.Computer,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StatusGreen.copy(alpha = 0.25f),
                                        selectedLabelColor = StatusGreen,
                                        selectedLeadingIconColor = StatusGreen
                                    ),
                                    modifier = Modifier.testTag("volume_pc_chip_${pc.name}")
                                )
                            }
                        }

                        if (activeSelectedIds.isEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = StatusYellow,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Selecione pelo menos um dispositivo para despertar.",
                                    fontSize = 10.sp,
                                    color = StatusYellow
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 3. Background Slave Service check (required for screen-off volume interception)
                    if (!isSlaveServiceRunning) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = StatusYellow.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusYellow.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Serviço Slave parado (necessário com ecrã desligado)",
                                    fontSize = 10.sp,
                                    color = StatusYellow,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { WolSlaveService.start(context) },
                                    modifier = Modifier.height(30.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, StatusYellow),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Iniciar", fontSize = 10.sp, color = StatusYellow, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = StatusGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Deteção de volume com ecrã desligado ativa",
                                    fontSize = 10.sp,
                                    color = StatusGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // 4. Android 14+ Full-Screen Intent permission (ensures app opens over lock screen)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !canFullScreenIntent) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = StatusYellow.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, StatusYellow.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(9.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = StatusYellow,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Permita 'Notificações em ecrã inteiro' para abrir a app automaticamente com o ecrã bloqueado.",
                                        fontSize = 10.sp,
                                        color = Color.LightGray,
                                        lineHeight = 13.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { VolumeWakeCoordinator.openFullScreenIntentSettings(context) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .testTag("open_fullscreen_intent_settings_btn"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, StatusYellow.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = "Permitir Abrir no Ecrã Bloqueado",
                                        fontSize = 11.sp,
                                        color = StatusYellow,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // 5. Accessibility service permission status
                    if (isAccessibilityActive) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = StatusGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Serviço de Teclas (Acessibilidade) ativo",
                                    fontSize = 10.sp,
                                    color = StatusGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(9.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.SettingsAccessibility,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Opcional: Ative 'MQTT WoL — Atalho Volume' em Acessibilidade para resposta instantânea sobre o ecrã bloqueado.",
                                        fontSize = 10.sp,
                                        color = Color.LightGray,
                                        lineHeight = 13.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { VolumeWakeCoordinator.openAccessibilitySettings(context) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .testTag("open_accessibility_settings_btn"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = "Ativar Acessibilidade",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // 6. Quick verification button for selected PCs
                    if (activeSelectedIds.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val feedback = VolumeWakeCoordinator.triggerSelectedPcsTest(context)
                                Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .testTag("test_volume_shortcut_wol_btn"),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = StatusGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Testar WoL nos ${activeSelectedIds.size} PC(s) selecionados",
                                fontSize = 11.sp,
                                color = StatusGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
