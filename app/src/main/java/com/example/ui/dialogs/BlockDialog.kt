package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.safeShowDatePicker
import com.example.util.safeShowTimePicker
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockDialog(
    initialDate: String,
    onDismiss: () -> Unit,
    onSave: (date: String, start: String, end: String, reason: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var date by remember(initialDate) { mutableStateOf(initialDate) }
    var start by remember { mutableStateOf("12:00") }
    var end by remember { mutableStateOf("13:00") }
    var reason by remember { mutableStateOf("") }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp)
                .testTag("block_form")
        ) {
            Text("Bloquear horário", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

            Spacer(modifier = Modifier.height(14.dp))

            // Date picker
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(11.dp))
                    .background(Color.White)
                    .clickable {
                        val parsed = try { LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE) } catch (e: Exception) { LocalDate.now() }
                        context.safeShowDatePicker(
                            parsed.year,
                            parsed.monthValue - 1,
                            parsed.dayOfMonth
                        ) { y, m, d ->
                            try {
                                val sel = LocalDate.of(y, m + 1, d)
                                date = sel.format(DateTimeFormatter.ISO_LOCAL_DATE)
                            } catch (_: Exception) {}
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.CalendarMonth, contentDescription = null, tint = OrangePrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Data: $date", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Start and End time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.dp, AppBorder, RoundedCornerShape(11.dp))
                        .background(Color.White)
                        .clickable {
                            val parts = start.split(":").mapNotNull { it.toIntOrNull() }
                            val h = (if (parts.isNotEmpty()) parts[0] else 12).coerceIn(0, 23)
                            val m = (if (parts.size > 1) parts[1] else 0).coerceIn(0, 59)
                            context.safeShowTimePicker(h, m, true) { ch, cm ->
                                start = String.format(Locale.US, "%02d:%02d", ch, cm)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Column {
                        Text("Início", fontSize = 11.sp, color = TextSoft)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Schedule, contentDescription = null, tint = OrangePrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(start, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.dp, AppBorder, RoundedCornerShape(11.dp))
                        .background(Color.White)
                        .clickable {
                            val parts = end.split(":").mapNotNull { it.toIntOrNull() }
                            val h = (if (parts.isNotEmpty()) parts[0] else 13).coerceIn(0, 23)
                            val m = (if (parts.size > 1) parts[1] else 0).coerceIn(0, 59)
                            context.safeShowTimePicker(h, m, true) { ch, cm ->
                                end = String.format(Locale.US, "%02d:%02d", ch, cm)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Column {
                        Text("Fim", fontSize = 11.sp, color = TextSoft)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Schedule, contentDescription = null, tint = OrangePrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(end, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Motivo do bloqueio") },
                placeholder = { Text("Almoço, compromisso, folga...") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = OrangePrimary,
                    unfocusedLabelColor = TextSoft,
                    focusedPlaceholderColor = TextSoft,
                    unfocusedPlaceholderColor = TextSoft,
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = { onSave(date, start, end, reason) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Text("Bloquear Horário", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
