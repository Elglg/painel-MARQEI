package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.onboarding.TourTargetId
import com.example.ui.onboarding.TourTargetRegistry
import com.example.ui.onboarding.tourTarget
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BusinessLogoUtils

@Composable
fun TopBar(
    businessName: String,
    businessSubtitle: String,
    businessLogoBase64: String = "",
    notificationsEnabled: Boolean,
    isSyncing: Boolean = false,
    syncError: String? = null,
    trialDaysRemaining: Int? = null,
    isAdmin: Boolean = false,
    onPixClick: () -> Unit = {},
    onAdminClick: () -> Unit = {},
    staffWorkspaceCount: Int = 0,
    onSwitchToStaffMode: () -> Unit = {},
    onEditBusinessNameClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onBackupClick: () -> Unit,
    onHelpClick: (() -> Unit)? = null,
    tourTargetRegistry: TourTargetRegistry? = null
) {
    val avatarBitmap = remember(businessLogoBase64) {
        BusinessLogoUtils.decodeBase64ToImageBitmap(businessLogoBase64)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("top_bar"),
        color = Color.White,
        shadowElevation = 1.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            val isNarrow = maxWidth < 360.dp
            val horizontalPad = if (isNarrow) 10.dp else 16.dp
            val actionSpacing = if (isNarrow) 4.dp else 8.dp
            val actionButtonSize = if (isNarrow) 32.dp else 38.dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Business Avatar / Logo
                Box(
                    modifier = Modifier
                        .size(if (isNarrow) 38.dp else 42.dp)
                        .clip(CircleShape)
                        .background(OrangeSoft)
                        .clickable { onEditBusinessNameClick() }
                        .testTag("top_bar_business_avatar"),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = "Logotipo do negócio",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("top_bar_business_logo_image")
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.ic_marqei_logo_light),
                            contentDescription = "Logo MARQEI",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("top_bar_default_app_logo")
                        )
                    }
                }

                Spacer(modifier = Modifier.width(if (isNarrow) 8.dp else 12.dp))

                // Business Name & Subtitle
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                        .tourTarget(tourTargetRegistry, TourTargetId.TOPBAR_SERVICES_OR_BUSINESS)
                        .clickable { onEditBusinessNameClick() }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = businessName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isNarrow) 15.sp else 16.5.sp,
                                color = TextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Editar perfil do negócio",
                            tint = OrangePrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = businessSubtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSoft,
                            fontSize = if (isNarrow) 11.sp else 12.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (staffWorkspaceCount > 0) {
                    IconButton(
                        onClick = onSwitchToStaffMode,
                        modifier = Modifier
                            .size(actionButtonSize)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFDBEAFE))
                            .testTag("topbar_switch_staff_mode")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = "Entrar no Modo Equipe",
                            tint = Color(0xFF1D4ED8),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(actionSpacing))
                }

                // Botão Admin (Área do Dono do App)
                if (isAdmin) {
                    IconButton(
                        onClick = onAdminClick,
                        modifier = Modifier
                            .size(actionButtonSize)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFEF3C7))
                            .testTag("admin_panel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Painel do Dono",
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(actionSpacing))
                }

                // Selo / Botão de Teste Grátis (abre tela de assinatura Pix)
                if (trialDaysRemaining != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFFFFF7ED))
                            .clickable { onPixClick() }
                            .padding(horizontal = if (isNarrow) 7.dp else 9.dp, vertical = 6.dp)
                            .testTag("trial_badge_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isNarrow) "🎁 ${trialDaysRemaining}d" else "🎁 ${trialDaysRemaining}d teste",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangeDeep,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.width(actionSpacing))
                }

                // Central de Ajuda e Guia
                if (onHelpClick != null) {
                    IconButton(
                        onClick = onHelpClick,
                        modifier = Modifier
                            .size(actionButtonSize)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF6F6F8))
                            .tourTarget(tourTargetRegistry, TourTargetId.TOPBAR_HELP)
                            .testTag("help_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Central de Ajuda e Guia",
                            tint = OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(actionSpacing))
                }

                // Notifications button with active indicator
                Box {
                    IconButton(
                        onClick = onNotificationsClick,
                        modifier = Modifier
                            .size(actionButtonSize)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF6F6F8))
                            .testTag("notifications_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Configurar notificações",
                            tint = if (notificationsEnabled) OrangePrimary else TextSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (notificationsEnabled) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(GreenSuccess)
                                .align(Alignment.TopEnd)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(actionSpacing))

                // Backup & Cloud sync button with real-time status badge
                Box {
                    IconButton(
                        onClick = onBackupClick,
                        modifier = Modifier
                            .size(actionButtonSize)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF6F6F8))
                            .testTag("backup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Backup,
                            contentDescription = "Backup e sincronização na nuvem",
                            tint = if (isSyncing) OrangePrimary else if (syncError != null) Color(0xFFEF4444) else TextSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Cloud status dot: Green = Online, Orange = Sincronizando, Red = Erro de rede
                    val dotColor = when {
                        syncError != null -> Color(0xFFEF4444)
                        isSyncing -> OrangePrimary
                        else -> GreenSuccess
                    }
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .align(Alignment.TopEnd)
                    )
                }
            }
        }
    }
}
