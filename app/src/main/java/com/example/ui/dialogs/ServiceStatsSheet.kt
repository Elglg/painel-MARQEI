package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.ui.screens.EmptyBox
import com.example.ui.screens.formatMoney
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.ClientVisitUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceStatsSheet(
    appointments: List<Appointment>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val statsMap = mutableMapOf<String, Pair<Int, Double>>()
    appointments
        .distinctBy { it.id }
        .filter { ClientVisitUtils.isFinalizedAppointment(it) }
        .forEach { appt ->
        val entries = appt.resolvedServices()
        if (entries.isEmpty()) {
            val key = appt.service.ifBlank { "Serviço" }
            val current = statsMap[key] ?: (0 to 0.0)
            statsMap[key] = (current.first + 1) to (current.second + appt.value)
        } else if (entries.size == 1) {
            val key = entries[0].name.ifBlank { "Serviço" }
            val current = statsMap[key] ?: (0 to 0.0)
            statsMap[key] = (current.first + 1) to (current.second + appt.value)
        } else {
            entries.forEach { entry ->
                val key = entry.name.ifBlank { "Serviço" }
                val current = statsMap[key] ?: (0 to 0.0)
                statsMap[key] = (current.first + 1) to (current.second + entry.price)
            }
        }
    }
    val stats = statsMap.entries
        .map { (name, pair) -> Triple(name, pair.first, pair.second) }
        .sortedByDescending { it.second }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("service_stats_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ranking de Serviços", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                if (stats.isEmpty()) {
                    EmptyBox("Nenhum dado", "Cadastre e conclua atendimentos para gerar o ranking.")
                } else {
                    Column {
                        stats.forEachIndexed { index, (name, count, rev) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GreenSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${index + 1}", color = GreenSuccess, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$count atendimento(s) · faturamento ${formatMoney(rev)}", fontSize = 12.sp, color = TextSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (index < stats.size - 1) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(AppBorder)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
