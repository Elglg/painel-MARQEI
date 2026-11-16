package com.example.ui.dialogs

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.model.Client
import com.example.data.repository.ClientDeletionImpact
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.ContactPickerHelper
import com.example.util.safeShowDatePicker
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientDialog(
    client: Client? = null,
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        name: String,
        phone: String,
        type: String,
        notes: String,
        customSince: String?,
        customLastVisit: String?,
        birthday: String?
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onArchive: ((String) -> Unit)? = null,
    onRestore: ((String) -> Unit)? = null,
    onInspectDeletion: (suspend (String) -> ClientDeletionImpact)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    var deletionImpact by remember { mutableStateOf<ClientDeletionImpact?>(null) }

    var name by remember(client) { mutableStateOf(client?.name ?: "") }
    var phone by remember(client) { mutableStateOf(client?.phone ?: "") }
    var type by remember(client) { mutableStateOf(client?.type ?: "novo") }
    var notes by remember(client) { mutableStateOf(client?.notes ?: "") }
    var customSince by remember(client) { mutableStateOf(client?.customSince ?: "") }
    var birthday by remember(client) { mutableStateOf(client?.birthday ?: "") }
    var customLastVisit by remember(client) { mutableStateOf(client?.customLastVisit ?: "") }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (uri != null) {
            val info = ContactPickerHelper.extractContactInfo(context, uri)
            if (info != null) {
                if (info.first.isNotBlank()) name = info.first
                if (info.second.isNotBlank()) phone = info.second
            }
        }
    }

    val launchContactPicker = {
        try {
            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            contactPickerLauncher.launch(intent)
        } catch (_: Exception) {}
    }

    fun formatDisplayDate(iso: String): String {
        if (iso.isBlank()) return ""
        val parts = iso.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else iso
    }

    val openDateDialog = { currentIso: String, onDateSelected: (String) -> Unit ->
        val cal = Calendar.getInstance()
        try {
            val parts = currentIso.trim().split("-")
            if (parts.size == 3) {
                cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            }
        } catch (_: Exception) {}
        context.safeShowDatePicker(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ) { year, month, dayOfMonth ->
            val chosen = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
            onDateSelected(chosen)
        }
        Unit
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 36.dp)
                .testTag("client_form_sheet")
        ) {
            // Drag handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFD6D6DC))
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Header: Title + Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (client == null) "Cadastrar cliente" else "Editar cliente",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar",
                        tint = TextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Card: "Importar da agenda do telefone"
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { launchContactPicker() }
                    .testTag("import_contact_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.5.dp, OrangePrimary)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContactPhone,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = "Importar da agenda do telefone",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = OrangeDeep,
                                fontSize = 14.5.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Preenche nome e WhatsApp automaticamente",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextSoft,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Nome do cliente
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do cliente") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_name_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Telefone / WhatsApp with contacts trailing icon
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Telefone / WhatsApp") },
                trailingIcon = {
                    IconButton(onClick = { launchContactPicker() }) {
                        Icon(
                            imageVector = Icons.Default.ContactPhone,
                            contentDescription = "Selecionar dos contatos",
                            tint = OrangePrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_phone_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Tipo de cliente (Novo / Recorrente)
            Text(
                text = "Tipo de cliente",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val isNovo = type == "novo"
                val isRecorrente = type == "recorrente"

                // Novo Button
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (isNovo) 1.5.dp else 1.dp,
                            color = if (isNovo) OrangePrimary else AppBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .background(if (isNovo) OrangeSoft else Color.White)
                        .clickable { type = "novo" }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Novo",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isNovo) FontWeight.Bold else FontWeight.Medium,
                            color = if (isNovo) OrangeDeep else TextPrimary
                        )
                    )
                }

                // Recorrente Button
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (isRecorrente) 1.5.dp else 1.dp,
                            color = if (isRecorrente) OrangePrimary else AppBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .background(if (isRecorrente) OrangeSoft else Color.White)
                        .clickable { type = "recorrente" }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Recorrente",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isRecorrente) FontWeight.Bold else FontWeight.Medium,
                            color = if (isRecorrente) OrangeDeep else TextPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Observações
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Observações") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .testTag("client_notes_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Datas e Histórico Section
            Text(
                text = "Datas e Histórico",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Cliente desde
            Text(
                text = "Cliente desde",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = TextSoft,
                    fontSize = 12.sp
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable {
                        openDateDialog(customSince) { customSince = it }
                    }
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = OrangePrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (customSince.isNotBlank()) formatDisplayDate(customSince) else "Toque para escolher data (DIA/MÊS/ANO)",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (customSince.isNotBlank()) TextPrimary else TextSoft,
                            fontWeight = if (customSince.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Data de aniversário + Lembrete automático
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Data de aniversário",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = TextSoft,
                        fontSize = 12.sp
                    )
                )
                Text(
                    text = "🎂 Lembrete automático",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = OrangeDeep,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp
                    )
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable {
                        openDateDialog(birthday) { birthday = it }
                    }
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Cake,
                        contentDescription = null,
                        tint = OrangePrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (birthday.isNotBlank()) formatDisplayDate(birthday) else "Toque para escolher aniversário (DIA/MÊS/ANO)",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (birthday.isNotBlank()) TextPrimary else TextSoft,
                            fontWeight = if (birthday.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Última visita
            Text(
                text = "Última visita",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = TextSoft,
                    fontSize = 12.sp
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable {
                        openDateDialog(customLastVisit) { customLastVisit = it }
                    }
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = OrangePrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (customLastVisit.isNotBlank()) formatDisplayDate(customLastVisit) else "Toque para escolher data (DIA/MÊS/ANO)",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (customLastVisit.isNotBlank()) TextPrimary else TextSoft,
                            fontWeight = if (customLastVisit.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Salvar cliente Button
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            client?.id,
                            name.trim(),
                            phone.trim(),
                            type,
                            notes.trim(),
                            customSince.ifBlank { null },
                            customLastVisit.ifBlank { null },
                            birthday.ifBlank { null }
                        )
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_client_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OrangePrimary,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (client == null) "Salvar cliente" else "Atualizar cliente",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (client != null) {
                if (!client.archived && onArchive != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showArchiveConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("client_dialog_archive_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.6f))
                    ) {
                        Text("Arquivar cliente", color = OrangeDeep, fontWeight = FontWeight.Bold)
                    }
                } else if (client.archived && onRestore != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onRestore(client.id)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("client_dialog_restore_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OrangePrimary)
                    ) {
                        Text("Restaurar cliente", color = OrangeDeep, fontWeight = FontWeight.Bold)
                    }
                }

                if (onDelete != null && (client.archived || onArchive == null)) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            scope.launch {
                                deletionImpact = onInspectDeletion?.invoke(client.id)
                                showPermanentDeleteConfirm = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("client_dialog_permanent_delete_button")
                    ) {
                        Text("Excluir definitivamente", color = RedDanger, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (client != null && showArchiveConfirm && onArchive != null) {
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            modifier = Modifier.testTag("confirm_archive_client_dialog"),
            title = { Text("Arquivar cliente?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${client.name} sairá da lista principal e não poderá ser selecionado em novos agendamentos. Todos os agendamentos e histórico financeiro serão mantidos intactos."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showArchiveConfirm = false
                        onArchive(client.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                    modifier = Modifier.testTag("confirm_archive_client_button")
                ) {
                    Text("Arquivar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirm = false }) {
                    Text("Cancelar", color = TextSoft)
                }
            }
        )
    }

    if (client != null && showPermanentDeleteConfirm && onDelete != null) {
        val impact = deletionImpact
        AlertDialog(
            onDismissRequest = { showPermanentDeleteConfirm = false },
            modifier = Modifier.testTag("confirm_permanent_delete_dialog"),
            title = { Text("Excluir cliente definitivamente?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    buildString {
                        if (impact != null && (impact.totalAppointments > 0 || impact.transactionsCount > 0)) {
                            append(
                                "Atenção: ${client.name} possui ${impact.totalAppointments} agendamento(s) vinculado(s) (${impact.activeAppointments} não cancelado(s)) e ${impact.transactionsCount} lançamento(s) financeiro(s).\n\n"
                            )
                            append(
                                "Os agendamentos e lançamentos financeiros NÃO serão excluídos e continuarão mostrando \"${client.name}\", mas o cadastro do cliente não poderá mais ser restaurado."
                            )
                        } else {
                            append(
                                "Esta ação removerá permanentemente o cadastro de ${client.name} e não poderá ser desfeita."
                            )
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermanentDeleteConfirm = false
                        onDelete(client.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger),
                    modifier = Modifier.testTag("confirm_permanent_delete_button")
                ) {
                    Text("Excluir definitivamente", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermanentDeleteConfirm = false }) {
                    Text("Voltar", color = TextSoft)
                }
            }
        )
    }
}
