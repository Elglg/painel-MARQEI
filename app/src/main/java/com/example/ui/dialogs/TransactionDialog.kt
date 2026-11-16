package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Transaction
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.parseFiniteDoubleOrDefault
import com.example.util.safeShowDatePicker
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDialog(
    transaction: Transaction?,
    clients: List<Client>,
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        type: String,
        desc: String,
        value: Double,
        date: String,
        clientId: String?,
        paymentMethod: String?
    ) -> Unit,
    onDelete: (String) -> Unit,
    lookupClients: List<Client> = clients,
    appointments: List<Appointment>? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectableClients = remember(clients) { clients.filter { !it.archived } }

    var type by remember(transaction) { mutableStateOf(transaction?.type ?: "entrada") }
    var desc by remember(transaction) { mutableStateOf(transaction?.desc ?: "") }
    var valueStr by remember(transaction) {
        mutableStateOf(if (transaction != null) String.format(java.util.Locale.US, "%.2f", transaction.value) else "")
    }
    var date by remember(transaction) {
        mutableStateOf(transaction?.date ?: LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))
    }
    var selectedClientId by remember(transaction) { mutableStateOf(transaction?.clientId ?: "") }
    var paymentMethod by remember(transaction) { mutableStateOf(transaction?.paymentMethod ?: "Pix") }

    var clientMenuExpanded by remember { mutableStateOf(false) }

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
                .padding(bottom = 32.dp)
                .testTag("transaction_form")
        ) {
            Text(
                text = if (transaction != null) "Editar lançamento" else "Lançamento financeiro",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Type Toggle: Entrada / Saída
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (type == "entrada") GreenSoft else Color(0xFFF6F6F8))
                        .border(1.5.dp, if (type == "entrada") GreenSuccess else AppBorder, RoundedCornerShape(11.dp))
                        .clickable { type = "entrada" }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "↑ Entrada",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = if (type == "entrada") GreenSuccess else TextPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (type == "saida") RedSoft else Color(0xFFF6F6F8))
                        .border(1.5.dp, if (type == "saida") RedDanger else AppBorder, RoundedCornerShape(11.dp))
                        .clickable { type = "saida" }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "↓ Saída",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = if (type == "saida") RedDanger else TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val standardTextFieldColors = OutlinedTextFieldDefaults.colors(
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

            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Descrição") },
                placeholder = { Text("Ex: Mensalidade, Aluguel, Esmaltes...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trans_desc_input"),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = valueStr,
                onValueChange = { valueStr = it },
                label = { Text("Valor (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trans_value_input"),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Date picker button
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

            Spacer(modifier = Modifier.height(10.dp))

            // Client selector (optional)
            Text("Cliente (opcional):", fontSize = 12.sp, color = TextSoft)
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(11.dp))
                    .background(Color.White)
                    .clickable { clientMenuExpanded = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                val currentClient = lookupClients.find { it.id == selectedClientId }
                    ?: selectableClients.find { it.id == selectedClientId }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = currentClient?.let {
                            if (it.archived) "${it.name} (arquivado)" else it.name
                        } ?: "— Nenhum cliente vinculado —",
                        fontSize = 13.5.sp,
                        color = if (currentClient != null) TextPrimary else TextSoft,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Selecionar cliente",
                        tint = TextSoft,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (clientMenuExpanded) {
                FullScreenClientSelectorDialog(
                    clients = selectableClients,
                    selectedClient = selectableClients.find { it.id == selectedClientId },
                    onClientSelected = { client ->
                        selectedClientId = client?.id ?: ""
                        clientMenuExpanded = false
                    },
                    onDismiss = { clientMenuExpanded = false },
                    appointments = appointments
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Payment method chips
            Text("Forma de pagamento:", fontSize = 12.sp, color = TextSoft)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Pix", "Dinheiro", "Cartão", "Boleto").forEach { m ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (paymentMethod == m) OrangePrimary else Color(0xFFF0F0F4))
                            .clickable { paymentMethod = m }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(m, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (paymentMethod == m) Color.White else TextPrimary, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val amount = valueStr.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    onSave(
                        transaction?.id,
                        type,
                        desc,
                        amount,
                        date,
                        selectedClientId.ifBlank { null },
                        paymentMethod
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_trans_button"),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Text("Salvar Lançamento", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            if (transaction != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onDelete(transaction.id) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = RedSoft, contentColor = RedDanger),
                    border = null
                ) {
                    Text("Remover Lançamento", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }
        }
    }
}
