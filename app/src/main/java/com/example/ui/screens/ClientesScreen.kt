package com.example.ui.screens

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Transaction
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenOnSoft
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.ClientVisitUtils
import com.example.util.ContactPickerHelper

@Composable
fun ClientesScreen(
    clients: List<Client>,
    transactions: List<Transaction>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    currentFilter: String,
    onFilterChange: (String) -> Unit,
    onClientClick: (Client) -> Unit,
    onNewClientClick: () -> Unit,
    onImportContactClick: ((name: String, phone: String) -> Unit)? = null,
    archivedClients: List<Client> = emptyList(),
    onRestoreClient: ((Client) -> Unit)? = null,
    appointments: List<Appointment>? = null
) {
    val context = LocalContext.current

    val phonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (uri != null) {
            val info = ContactPickerHelper.extractContactInfo(context, uri)
            if (info != null && onImportContactClick != null) {
                onImportContactClick(info.first, info.second)
            }
        }
    }

    val activeClientsList = remember(clients) { clients.filter { !it.archived } }
    val resolvedArchivedList = remember(clients, archivedClients) {
        if (archivedClients.isNotEmpty()) archivedClients else clients.filter { it.archived }
    }

    // Calculate client totals across active & archived clients
    val allKnownClients = remember(activeClientsList, resolvedArchivedList) {
        (activeClientsList + resolvedArchivedList).distinctBy { it.id }
    }
    val clientTotalsMap = allKnownClients.associate { c ->
        val total = if (appointments != null) {
            ClientVisitUtils.calculateClientProfileStats(c.id, appointments).totalSpent
        } else {
            transactions.filter { it.clientId == c.id && it.type == "entrada" }.sumOf { it.value }
        }
        c.id to total
    }

    val clientTypesMap = remember(allKnownClients, appointments) {
        allKnownClients.associate { c ->
            c.id to ClientVisitUtils.resolveClientClassificationType(c, appointments)
        }
    }

    val baseSource = if (currentFilter == "archived") resolvedArchivedList else activeClientsList

    var list = baseSource.filter {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) true else {
            it.name.lowercase().contains(q) || it.phone.contains(q)
        }
    }

    list = when (currentFilter) {
        "novo" -> list.filter {
            (clientTypesMap[it.id] ?: ClientVisitUtils.resolveClientClassificationType(it, appointments)) == Client.TYPE_NEW
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
        "recorrente" -> list.filter {
            (clientTypesMap[it.id] ?: ClientVisitUtils.resolveClientClassificationType(it, appointments)) == Client.TYPE_RECURRING
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
        "top" -> list.sortedByDescending { clientTotalsMap[it.id] ?: 0.0 }
        else -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF6F6F8))
            .testTag("clientes_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(6.dp)) }

            // Action Buttons: Novo Cliente & Importar Contato
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onNewClientClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("novo_cliente_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Cadastrar",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent(
                                    Intent.ACTION_PICK,
                                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                                )
                                phonePickerLauncher.launch(intent)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        },
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("importar_contatos_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, OrangePrimary),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = OrangeSoft.copy(alpha = 0.5f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContactPhone,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Importar agenda",
                            color = OrangeDeep,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Buscar por nome ou WhatsApp...", color = TextSoft, fontSize = 13.5.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Buscar",
                            tint = TextSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("client_search_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedPlaceholderColor = TextSoft,
                        unfocusedPlaceholderColor = TextSoft,
                        cursorColor = OrangePrimary,
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    ),
                    singleLine = true
                )
            }

            // Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClientFilterChip(
                        label = "Todos (${activeClientsList.size})",
                        selected = currentFilter == "all",
                        onClick = { onFilterChange("all") }
                    )
                    ClientFilterChip(
                        label = "Maior gasto",
                        selected = currentFilter == "top",
                        onClick = { onFilterChange("top") }
                    )
                    ClientFilterChip(
                        label = "Novos",
                        selected = currentFilter == "novo",
                        onClick = { onFilterChange("novo") },
                        modifier = Modifier.testTag("filter_chip_novo")
                    )
                    ClientFilterChip(
                        label = "Recorrentes",
                        selected = currentFilter == "recorrente",
                        onClick = { onFilterChange("recorrente") },
                        modifier = Modifier.testTag("filter_chip_recorrente")
                    )
                    ClientFilterChip(
                        label = "Arquivados (${resolvedArchivedList.size})",
                        selected = currentFilter == "archived",
                        onClick = { onFilterChange("archived") },
                        modifier = Modifier.testTag("filter_chip_archived")
                    )
                }
            }

            // Clients List Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    if (list.isEmpty()) {
                        if (currentFilter == "archived") {
                            EmptyBox(
                                "Nenhum cliente arquivado",
                                "Clientes arquivados são preservados com todo histórico e podem ser restaurados aqui."
                            )
                        } else {
                            EmptyBox("Nenhum cliente encontrado", "Cadastre ou importe contatos da sua lista telefônica.")
                        }
                    } else {
                        Column {
                            list.forEachIndexed { index, client ->
                                val total = clientTotalsMap[client.id] ?: 0.0
                                val initial = (client.name.firstOrNull() ?: '?').uppercase()

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onClientClick(client) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag(
                                            if (client.archived) "archived_client_item_${client.id}"
                                            else "client_item_${client.id}"
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFEBEBF0)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initial,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = OrangeDeep,
                                            fontSize = 15.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = client.name,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val resolvedType = clientTypesMap[client.id]
                                                ?: ClientVisitUtils.resolveClientClassificationType(client, appointments)
                                            BadgeText(
                                                text = if (client.archived) "arquivado" else resolvedType,
                                                bgColor = when {
                                                    client.archived -> Color(0xFFECECEE)
                                                    resolvedType == Client.TYPE_NEW -> OrangeSoft
                                                    else -> GreenSoft
                                                },
                                                textColor = when {
                                                    client.archived -> TextSoft
                                                    resolvedType == Client.TYPE_NEW -> OrangeDeep
                                                    else -> GreenOnSoft
                                                },
                                                modifier = Modifier.testTag("client_type_badge_${client.id}")
                                            )
                                        }
                                        Text(
                                            text = client.phone.ifBlank { "sem telefone cadastrado" },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextSoft,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (client.archived && onRestoreClient != null) {
                                        TextButton(
                                            onClick = { onRestoreClient(client) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("restore_client_button_${client.id}")
                                        ) {
                                            Text(
                                                text = "Restaurar",
                                                color = OrangeDeep,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    } else if (total > 0) {
                                        Text(
                                            text = formatMoney(total),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.5.sp,
                                            color = GreenSuccess
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(4.dp))

                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = TextSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                if (index < list.size - 1) {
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

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }

        // FAB to add client
        FloatingActionButton(
            onClick = onNewClientClick,
            containerColor = OrangePrimary,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
                .testTag("fab_add_client")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Cadastrar cliente",
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun ClientFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) OrangePrimary else Color.White)
            .border(1.dp, if (selected) OrangePrimary else AppBorder, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextPrimary,
            maxLines = 1
        )
    }
}
