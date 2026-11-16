package com.example.ui.dialogs

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.AppSettings
import com.example.notifications.NotificationHelper
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.ui.theme.TextSoft2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSaveAllSettings: (
        enabled: Boolean,
        minutesBefore: Int,
        notifyCancelled: Boolean,
        notifyBirthday: Boolean,
        notifyArrived: Boolean,
        notifyNewClient: Boolean,
        notifyOnlineBooking: Boolean,
        notifyUpcoming: Boolean
    ) -> Unit,
    onTestCategoryNotification: (String) -> Unit,
    testFeedbackMessage: String? = null,
    onClearTestFeedback: () -> Unit = {}
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var enabled by remember(settings) { mutableStateOf(settings.notificationsEnabled) }
    var minutesBefore by remember(settings) { mutableIntStateOf(settings.reminderMinutesBefore) }

    var notifyCancelled by remember(settings) { mutableStateOf(settings.notifyCancelledAppointments) }
    var notifyBirthday by remember(settings) { mutableStateOf(settings.notifyClientBirthday) }
    var notifyArrived by remember(settings) { mutableStateOf(settings.notifyClientArrived) }
    var notifyNewClient by remember(settings) { mutableStateOf(settings.notifyNewClient) }
    var notifyOnlineBooking by remember(settings) { mutableStateOf(settings.notifyOnlineBookingRequest) }
    var notifyUpcoming by remember(settings) { mutableStateOf(settings.notifyUpcomingReminder) }

    // Selected item detail sheet
    var activeCategoryItem by remember { mutableStateOf<String?>(null) }

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.canPostNotifications(context))
    }
    var hasExactAlarmPermission by remember {
        mutableStateOf(NotificationHelper.canScheduleExactAlarms(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = NotificationHelper.canPostNotifications(context)
                hasExactAlarmPermission = NotificationHelper.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
    }

    ModalBottomSheet(
        onDismissRequest = {
            onClearTestFeedback()
            onSaveAllSettings(
                enabled,
                minutesBefore,
                notifyCancelled,
                notifyBirthday,
                notifyArrived,
                notifyNewClient,
                notifyOnlineBooking,
                notifyUpcoming
            )
            onDismiss()
        },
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
                .testTag("notification_settings_sheet")
        ) {
            // Header matching user reference image
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        onSaveAllSettings(
                            enabled,
                            minutesBefore,
                            notifyCancelled,
                            notifyBirthday,
                            notifyArrived,
                            notifyNewClient,
                            notifyOnlineBooking,
                            notifyUpcoming
                        )
                        onDismiss()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar",
                        tint = TextPrimary
                    )
                }

                Text(
                    text = "Notificações",
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.size(36.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Permission Warning if Android 13+ and not granted
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFD599))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = OrangeDeep,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Permissão necessária",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = OrangeDeep
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "O Android precisa da sua autorização para enviar avisos de agendamentos na barra de notificações.",
                            fontSize = 12.sp,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Permitir notificações", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            if (!hasExactAlarmPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8EE)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFD599))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "Alarmes exatos recomendados",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = OrangeDeep
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Para garantir que o lembrete dispare exatamente $minutesBefore minutos antes do horário marcado, permita alarmes e lembretes para o MARQEI.",
                            fontSize = 12.sp,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                try {
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    context.startActivity(intent)
                                } catch (_: Throwable) {
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, OrangePrimary)
                        ) {
                            Text("Configurar alarmes exatos", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OrangeDeep)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // TOP CARD: "Ativar notificações"
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = if (enabled) OrangePrimary else TextSoft,
                        modifier = Modifier.size(24.dp)
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ativar notificações",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = if (enabled) "Ativadas" else "Desativadas",
                            fontSize = 12.5.sp,
                            color = TextSoft
                        )
                    }

                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            onSaveAllSettings(
                                it,
                                minutesBefore,
                                notifyCancelled,
                                notifyBirthday,
                                notifyArrived,
                                notifyNewClient,
                                notifyOnlineBooking,
                                notifyUpcoming
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = OrangePrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // LIST OF CATEGORIES FROM USER PHOTO
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                Column {
                    NotificationCategoryRow(
                        title = "Agendamento cancelado",
                        subtitle = if (notifyCancelled && enabled) "Push, Sininho" else "Desativado",
                        isActive = notifyCancelled && enabled,
                        onClick = { activeCategoryItem = "Agendamento cancelado" }
                    )

                    DividerLine()

                    NotificationCategoryRow(
                        title = "Cliente aniversariante",
                        subtitle = if (notifyBirthday && enabled) "Push, Sininho" else "Desativado",
                        isActive = notifyBirthday && enabled,
                        onClick = { activeCategoryItem = "Cliente aniversariante" }
                    )

                    DividerLine()

                    NotificationCategoryRow(
                        title = "Cliente chegou",
                        subtitle = if (notifyArrived && enabled) "Push, Sininho" else "Desativado",
                        isActive = notifyArrived && enabled,
                        onClick = { activeCategoryItem = "Cliente chegou" }
                    )

                    DividerLine()

                    NotificationCategoryRow(
                        title = "Cliente novo",
                        subtitle = if (notifyNewClient && enabled) "Push, Sininho" else "Desativado",
                        isActive = notifyNewClient && enabled,
                        onClick = { activeCategoryItem = "Cliente novo" }
                    )

                    DividerLine()

                    NotificationCategoryRow(
                        title = "Solicitação de agendamento online",
                        subtitle = if (notifyOnlineBooking && enabled) "Push, Sininho" else "Desativado",
                        isActive = notifyOnlineBooking && enabled,
                        onClick = { activeCategoryItem = "Solicitação de agendamento online" }
                    )

                    DividerLine()

                    NotificationCategoryRow(
                        title = "Lembrete de agendamento próximo",
                        subtitle = if (notifyUpcoming && enabled) "Push, Som · $minutesBefore min antes" else "Desativado",
                        isActive = notifyUpcoming && enabled,
                        onClick = { activeCategoryItem = "Lembrete de agendamento próximo" }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (!testFeedbackMessage.isNullOrBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .testTag("notification_test_feedback"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = testFeedbackMessage,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Test 30-min Appointment Reminder Flow button
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    onTestCategoryNotification("Lembrete de agendamento próximo")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("test_upcoming_reminder_button"),
                shape = RoundedCornerShape(11.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, OrangePrimary)
            ) {
                Text(
                    "🔔 Testar lembrete ($minutesBefore min antes)",
                    color = OrangeDeep,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )
            }
        }
    }

    // Modal Sheet to customize a tapped category
    activeCategoryItem?.let { categoryName ->
        val categorySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeCategoryItem = null },
            sheetState = categorySheetState,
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
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = categoryName,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp)
                    )
                    IconButton(onClick = { activeCategoryItem = null }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Toggle for this specific category
                val currentCategoryActive = when (categoryName) {
                    "Agendamento cancelado" -> notifyCancelled
                    "Cliente aniversariante" -> notifyBirthday
                    "Cliente chegou" -> notifyArrived
                    "Cliente novo" -> notifyNewClient
                    "Solicitação de agendamento online" -> notifyOnlineBooking
                    else -> notifyUpcoming
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF8F8FA))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notificação Push & Sininho", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                        Text("Exibir banner e tocar aviso sonoro", fontSize = 12.sp, color = TextSoft)
                    }
                    Switch(
                        checked = currentCategoryActive,
                        onCheckedChange = { isChecked ->
                            when (categoryName) {
                                "Agendamento cancelado" -> notifyCancelled = isChecked
                                "Cliente aniversariante" -> notifyBirthday = isChecked
                                "Cliente chegou" -> notifyArrived = isChecked
                                "Cliente novo" -> notifyNewClient = isChecked
                                "Solicitação de agendamento online" -> notifyOnlineBooking = isChecked
                                else -> notifyUpcoming = isChecked
                            }
                            onSaveAllSettings(
                                enabled,
                                minutesBefore,
                                notifyCancelled,
                                notifyBirthday,
                                notifyArrived,
                                notifyNewClient,
                                notifyOnlineBooking,
                                notifyUpcoming
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = OrangePrimary
                        )
                    )
                }

                // If upcoming reminder, let user choose time
                if (categoryName == "Lembrete de agendamento próximo") {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Antecedência do aviso:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextSoft)
                    Spacer(modifier = Modifier.height(8.dp))

                    listOf(15 to "15 minutos antes", 30 to "30 minutos antes", 60 to "1 hora antes", 120 to "2 horas antes").forEach { (mins, label) ->
                        val isSelected = minutesBefore == mins
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) OrangeSoft else Color(0xFFF8F8FA))
                                .border(1.dp, if (isSelected) OrangePrimary else AppBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    minutesBefore = mins
                                    onSaveAllSettings(
                                        enabled,
                                        mins,
                                        notifyCancelled,
                                        notifyBirthday,
                                        notifyArrived,
                                        notifyNewClient,
                                        notifyOnlineBooking,
                                        notifyUpcoming
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) OrangeDeep else TextPrimary
                            )
                            if (isSelected) {
                                Text("✓", color = OrangeDeep, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (!testFeedbackMessage.isNullOrBlank()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                        border = androidx.compose.foundation.BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = testFeedbackMessage,
                            fontSize = 12.sp,
                            color = TextPrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onTestCategoryNotification(categoryName)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("test_category_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text("Testar notificação de \"$categoryName\"", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun NotificationCategoryRow(
    title: String,
    subtitle: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = if (isActive) TextSoft else TextSoft2
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSoft2,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun DividerLine() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0xFFEEEEF2))
    )
}
