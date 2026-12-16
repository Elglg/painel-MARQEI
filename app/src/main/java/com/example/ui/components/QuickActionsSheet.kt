package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary

import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.width

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickActionsSheet(
    onDismiss: () -> Unit,
    onNewAppointment: () -> Unit,
    onNewClient: () -> Unit,
    onNewTransaction: () -> Unit,
    onManageServices: () -> Unit,
    onBlockTime: () -> Unit,
    onOpenInventory: () -> Unit,
    onImportContact: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPix: () -> Unit = {},
    onOpenAdmin: (() -> Unit)? = null,
    onlineBookingEnabled: Boolean = false,
    pendingOnlineRequestsCount: Int = 0,
    onOpenBookingLink: () -> Unit = {},
    onOpenOnlineBookingRequests: () -> Unit = {},
    hasBusinessAccess: Boolean = false,
    onOpenTeam: () -> Unit = {},
    onRequireBusinessUpgrade: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 36.dp)
                .testTag("quick_actions_sheet")
        ) {
            Text(
                text = "Ações principais",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // 2-column grid row 1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Novo agendamento",
                    icon = Icons.Default.CalendarMonth,
                    onClick = {
                        onDismiss()
                        onNewAppointment()
                    },
                    testTag = "action_new_appointment"
                )
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Cadastrar cliente",
                    icon = Icons.Default.PersonAdd,
                    onClick = {
                        onDismiss()
                        onNewClient()
                    },
                    testTag = "action_new_client"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2-column grid row 2
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Lançar entrada/saída",
                    icon = Icons.Default.MonetizationOn,
                    onClick = {
                        onDismiss()
                        onNewTransaction()
                    },
                    testTag = "action_new_transaction"
                )
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Gerenciar serviços",
                    icon = Icons.Default.Spa,
                    onClick = {
                        onDismiss()
                        onManageServices()
                    },
                    testTag = "action_manage_services"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2-column grid row 3
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Bloquear horário",
                    icon = Icons.Default.Block,
                    onClick = {
                        onDismiss()
                        onBlockTime()
                    },
                    testTag = "action_block_time"
                )
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Produtos e Estoque",
                    icon = Icons.Default.Inventory2,
                    onClick = {
                        onDismiss()
                        onOpenInventory()
                    },
                    testTag = "action_inventory"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2-column grid row 4
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Importar contato",
                    icon = Icons.Default.ContactPhone,
                    onClick = {
                        onDismiss()
                        onImportContact()
                    },
                    testTag = "action_import_contact"
                )
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Notificações",
                    icon = Icons.Default.Notifications,
                    onClick = {
                        onDismiss()
                        onOpenNotifications()
                    },
                    testTag = "action_notifications"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2-column grid row 5: Agendamento por Link & Solicitações Online (Plano Business)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = if (hasBusinessAccess && onlineBookingEnabled) {
                        "Link de Agendamento (Ativo)"
                    } else {
                        "Agendamento por Link"
                    },
                    icon = Icons.Default.Link,
                    businessLocked = !hasBusinessAccess,
                    onClick = {
                        onDismiss()
                        if (hasBusinessAccess) onOpenBookingLink()
                        else onRequireBusinessUpgrade("Agendamento por Link")
                    },
                    testTag = "action_booking_link"
                )
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = if (hasBusinessAccess && pendingOnlineRequestsCount > 0) {
                        "Solicitações Online ($pendingOnlineRequestsCount)"
                    } else {
                        "Solicitações Online"
                    },
                    icon = Icons.Default.MarkEmailUnread,
                    businessLocked = !hasBusinessAccess,
                    onClick = {
                        onDismiss()
                        if (hasBusinessAccess) onOpenOnlineBookingRequests()
                        else onRequireBusinessUpgrade("Solicitações Online")
                    },
                    testTag = "action_online_requests"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2-column grid row 6: Equipe & Comissões (Business) & Assinatura Pix
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Equipe e Comissões",
                    icon = Icons.Default.Groups,
                    businessLocked = !hasBusinessAccess,
                    onClick = {
                        onDismiss()
                        if (hasBusinessAccess) onOpenTeam()
                        else onRequireBusinessUpgrade("Equipe e Comissões")
                    },
                    testTag = "action_team"
                )
                QuickActionCard(
                    modifier = Modifier.weight(1f),
                    title = "Assinatura Pix",
                    icon = Icons.Default.Star,
                    onClick = {
                        onDismiss()
                        onOpenPix()
                    },
                    testTag = "action_pix_subscription"
                )
            }

            if (onOpenAdmin != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionCard(
                        modifier = Modifier.weight(1f),
                        title = "Painel Dono",
                        icon = Icons.Default.AdminPanelSettings,
                        onClick = {
                            onDismiss()
                            onOpenAdmin()
                        },
                        testTag = "action_admin_panel"
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    businessLocked: Boolean = false
) {
    Column(
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                1.5.dp,
                if (businessLocked) Color(0xFFBFDBFE) else OrangeSoft,
                RoundedCornerShape(16.dp)
            )
            .background(Color.White)
            .clickable { onClick() }
            .padding(14.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (businessLocked) Arrangement.SpaceBetween else Arrangement.End,
            verticalAlignment = Alignment.Top
        ) {
            if (businessLocked) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFDBEAFE))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Recurso Plano Business",
                        tint = Color(0xFF1D4ED8),
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "BUSINESS",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1D4ED8)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (businessLocked) Color(0xFFEFF6FF) else OrangeSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (businessLocked) Color(0xFF1D4ED8) else OrangeDeep,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
