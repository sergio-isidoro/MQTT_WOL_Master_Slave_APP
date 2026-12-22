package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CyanPrimaryDark
import com.example.ui.theme.StatusYellow

@Composable
fun WolGuideDialog(onDismiss: () -> Unit) {
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 24.dp)
                .testTag("wol_guide_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(scrollState)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = CyanPrimaryDark,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Guia Wake-on-LAN",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar", tint = Color.LightGray)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Para o seu computador ligar através de Magic Packets, são necessárias 3 configurações:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.LightGray
                )

                Spacer(modifier = Modifier.height(16.dp))

                GuideSectionCard(
                    number = "1",
                    title = "BIOS / UEFI da Placa-Mãe",
                    content = "• Reinicie o PC e aceda à BIOS (DEL ou F2).\n" +
                            "• Procure por: 'Power Management', 'APM Configuration' ou 'Advanced'.\n" +
                            "• Ative: 'Wake on LAN', 'Power On by PCIe/PCI' ou 'PME Event Wake'.\n" +
                            "• Ative suporte a estados S3/S4/S5 e desative 'EuP / ErP Ready' (para manter a placa de rede energizada quando desligado)."
                )

                Spacer(modifier = Modifier.height(12.dp))

                GuideSectionCard(
                    number = "2",
                    title = "Configuração do Windows",
                    content = "• Abra o 'Gestor de Dispositivos' -> Adaptadores de Rede -> Sua Placa Ethernet -> Propriedades.\n" +
                            "• Separador 'Gestão de Energia': Marque 'Permitir que este dispositivo reactive o computador' e 'Permitir apenas Magic Packet'.\n" +
                            "• Separador 'Avançadas': Ative 'Magic Packet para Reativar' (Wake on Magic Packet) e 'Shutdown Wake-On-Lan'.\n" +
                            "• IMPORTANTE: Nas Opções de Energia do Windows, desative o 'Arranque Rápido' (Fast Startup), pois ele pode impedir o WoL."
                )

                Spacer(modifier = Modifier.height(12.dp))

                Spacer(modifier = Modifier.height(12.dp))

                GuideSectionCard(
                    number = "3",
                    title = "Rede Local & Wi-Fi",
                    content = "• O PC alvo deve estar ligado por cabo de rede (Ethernet) ao router para maior fiabilidade.\n" +
                            "• O telemóvel SLAVE deve estar ligado à mesma rede Wi-Fi local.\n" +
                            "• O telemóvel MASTER pode estar em qualquer lugar com Internet (4G, 5G, Wi-Fi do trabalho)."
                )

                Spacer(modifier = Modifier.height(12.dp))

                GuideSectionCard(
                    number = "4",
                    title = "Master vs Slave: Como o Nome Funciona",
                    content = "• No MASTER: Basta cadastrar o Nome do PC (ex: 'PC Gamer'). Não necessita de MAC nem IP.\n" +
                            "• No SLAVE: Cadastre o mesmo Nome ('PC Gamer') associado ao respetivo Endereço MAC e IP de Broadcast.\n" +
                            "• Quando você toca em 'Wake' no Master, a ordem com o nome é enviada por MQTT. O Slave recebe o nome, faz o match na sua tabela e envia o Magic Packet!"
                )

                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = StatusYellow.copy(alpha = 0.1f)),
                    border = BorderStroke(1.dp, StatusYellow.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Settings, contentDescription = null, tint = StatusYellow, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Dica: Teste primeiro o botão 'Testar Envio Local' no Slave para confirmar que o PC desperta na rede local antes de testar via MQTT.",
                            fontSize = 12.sp,
                            color = StatusYellow
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSectionCard(
    number: String,
    title: String,
    content: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(24.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = CyanPrimaryDark.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, CyanPrimaryDark)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = number, color = CyanPrimaryDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFCFD8DC),
                lineHeight = 18.sp
            )
        }
    }
}
