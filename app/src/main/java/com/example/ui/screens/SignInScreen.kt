package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.theme.OrangePrimary
import com.example.util.findActivity
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val LoginInk = Color(0xFF0E1428)
private val LoginSlate = Color(0xFF43495C)
private val LoginMutedIcon = Color(0xFF98A0B3)
private val LoginCardBorder = Color(0xFFF2E6DC)
private val LoginDivider = Color(0xFFF3ECE6)
private val LoginWarmBg = Color.White

@Composable
fun SignInScreen(
    onSignInSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun launchGoogleSignIn() {
        val activity = context.findActivity()
        if (activity == null) {
            errorMessage = "Não foi possível obter a janela do aplicativo. Reabra e tente novamente."
            return
        }
        val defaultWebClientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            errorMessage = "Identificador do cliente Google não configurado no aplicativo."
            return
        }

        isLoading = true
        errorMessage = null

        scope.launch {
            try {
                val credentialManager = CredentialManager.create(activity)
                val googleIdOption = GetSignInWithGoogleOption.Builder(defaultWebClientId)
                    .build()

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()

                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential

                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val idToken = googleIdTokenCredential.idToken
                    val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                    val auth = try {
                        FirebaseAuth.getInstance()
                    } catch (_: Throwable) {
                        null
                    }
                    if (auth == null) {
                        errorMessage = "Serviço de autenticação indisponível. Tente novamente."
                    } else {
                        auth.signInWithCredential(authCredential).await()
                        onSignInSuccess()
                    }
                } else {
                    errorMessage = "Tipo de credencial inválida."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                android.util.Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
            } catch (e: NoCredentialException) {
                android.util.Log.w("Auth", "No Google credentials found: ${e.message}", e)
                errorMessage = "Nenhuma Conta Google encontrada neste aparelho. Adicione uma conta nas configurações do Android para entrar."
            } catch (e: GetCredentialException) {
                android.util.Log.w("Auth", "CredentialManager error: ${e.message}", e)
                errorMessage = e.localizedMessage ?: "Falha ao autenticar com o Google."
            } catch (t: Throwable) {
                android.util.Log.e("Auth", "Unexpected error on Google Sign-In", t)
                errorMessage = t.localizedMessage ?: "Falha ao autenticar com o Google."
            } finally {
                isLoading = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LoginWarmBg)
            .testTag("sign_in_screen"),
        contentAlignment = Alignment.Center
    ) {
        // Full-bleed decorative organic waves matching reference aesthetic
        LoginBackgroundDecoration(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(6.dp))

                // User's MARQEI Logo (light clean version matching the white center canvas)
                Image(
                    painter = painterResource(id = R.drawable.ic_marqei_logo_light),
                    contentDescription = "Logo MARQEI",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(width = 148.dp, height = 104.dp)
                        .testTag("sign_in_logo_image")
                )

                Text(
                    text = "MARQEI",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    color = LoginInk
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Signature curved orange underline swoosh
                Canvas(
                    modifier = Modifier
                        .width(128.dp)
                        .height(8.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val swoosh = Path().apply {
                        moveTo(0f, h * 0.78f)
                        quadraticTo(w * 0.5f, -h * 0.3f, w, h * 0.65f)
                        quadraticTo(w * 0.5f, h * 0.25f, 0f, h * 0.78f)
                        close()
                    }
                    drawPath(
                        path = swoosh,
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFFFFA03A),
                                Color(0xFFFF6D00),
                                Color(0xFFFF982E)
                            )
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Painel da Beleza",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = LoginInk,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Gestão de Clientes, Agenda & Finanças",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = LoginSlate,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Clean elevated feature card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White.copy(alpha = 0.96f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, LoginCardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)
                    ) {
                        LoginFeatureRow(
                            icon = Icons.Default.CloudDone,
                            title = "Banco de Dados na Nuvem",
                            desc = "Seus clientes, agenda e faturamento salvos e sincronizados no Firebase Firestore."
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 13.dp),
                            thickness = 1.dp,
                            color = LoginDivider
                        )
                        LoginFeatureRow(
                            icon = Icons.Default.Lock,
                            title = "Segurança com Conta Google",
                            desc = "Acesso exclusivo com sua conta, mantendo seus dados protegidos."
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 13.dp),
                            thickness = 1.dp,
                            color = LoginDivider
                        )
                        LoginFeatureRow(
                            icon = Icons.Default.Devices,
                            title = "Acesso em Qualquer Aparelho",
                            desc = "Entre pelo celular ou tablet e continue de onde parou sem perder nada."
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                if (errorMessage != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
                        border = BorderStroke(1.dp, Color(0xFFFFCDD2))
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            color = Color(0xFFC62828),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Elevated White + Orange-bordered Google Sign-In Pill Button
                Button(
                    onClick = { launchGoogleSignIn() },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 4.dp,
                        pressedElevation = 1.dp
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = LoginInk,
                        disabledContainerColor = Color.White.copy(alpha = 0.85f)
                    ),
                    border = BorderStroke(1.5.dp, Color(0xFFFF8A24))
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = OrangePrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            GoogleColorGMark(modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(20.dp)
                                    .background(Color(0xFFFFB570))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Continuar com o Google",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = LoginInk
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Security footer with orange shield badge + vertical accent line
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(30.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = OrangePrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color(0xFFFFB570))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Acesso exclusivo com sua Conta Google. Seus dados e agendamentos ficam salvos com segurança na nuvem.",
                        fontSize = 11.5.sp,
                        color = LoginSlate,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun LoginBackgroundDecoration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Soft warm circles on right and lower-left
        drawCircle(
            color = Color(0xFFFFF1E4).copy(alpha = 0.72f),
            radius = w * 0.42f,
            center = Offset(w * 0.94f, h * 0.22f)
        )
        drawCircle(
            color = Color(0xFFFFF4EA).copy(alpha = 0.8f),
            radius = w * 0.28f,
            center = Offset(w * 0.88f, h * 0.36f)
        )
        drawCircle(
            color = Color(0xFFFFF2E6).copy(alpha = 0.7f),
            radius = w * 0.48f,
            center = Offset(w * 0.26f, h * 0.96f)
        )

        // Top-left soft peach secondary wave
        val topSecondary = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.52f, 0f)
            cubicTo(
                w * 0.34f, h * 0.08f,
                w * 0.12f, h * 0.14f,
                0f, h * 0.27f
            )
            close()
        }
        drawPath(
            path = topSecondary,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFD8B5).copy(alpha = 0.78f), Color(0xFFFFEBD8).copy(alpha = 0.45f)),
                start = Offset(0f, 0f),
                end = Offset(w * 0.45f, h * 0.22f)
            )
        )

        // Top-left vibrant orange wave
        val topPrimary = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.38f, 0f)
            cubicTo(
                w * 0.24f, h * 0.055f,
                w * 0.09f, h * 0.09f,
                w * 0.06f, h * 0.165f
            )
            cubicTo(
                w * 0.04f, h * 0.205f,
                w * 0.015f, h * 0.22f,
                0f, h * 0.245f
            )
            close()
        }
        drawPath(
            path = topPrimary,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFA032), Color(0xFFFF6D00), Color(0xFFFF4E00)),
                start = Offset(0f, 0f),
                end = Offset(w * 0.32f, h * 0.22f)
            )
        )

        // Bottom-right soft amber secondary wave
        val bottomMid = Path().apply {
            moveTo(w * 0.26f, h)
            cubicTo(
                w * 0.45f, h * 0.90f,
                w * 0.66f, h * 0.87f,
                w, h * 0.76f
            )
            lineTo(w, h)
            close()
        }
        drawPath(
            path = bottomMid,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFB25E), Color(0xFFFF8C1A)),
                start = Offset(w * 0.3f, h),
                end = Offset(w, h * 0.78f)
            )
        )

        // Bottom-right primary vibrant orange wave
        val bottomPrimary = Path().apply {
            moveTo(w * 0.50f, h)
            cubicTo(
                w * 0.66f, h * 0.93f,
                w * 0.82f, h * 0.91f,
                w, h * 0.82f
            )
            lineTo(w, h)
            close()
        }
        drawPath(
            path = bottomPrimary,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFF7D0A), Color(0xFFFF5200)),
                start = Offset(w * 0.55f, h),
                end = Offset(w, h * 0.84f)
            )
        )
    }
}

@Composable
private fun LoginFeatureRow(
    icon: ImageVector,
    title: String,
    desc: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFFFF1E3), Color(0xFFFFE4CA))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OrangePrimary,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = LoginInk
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                fontSize = 12.sp,
                color = LoginSlate,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = LoginMutedIcon,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun GoogleColorGMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = w * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(w - strokeWidth, h - strokeWidth)
        val topLeft = Offset(inset, inset)

        // Red top-left arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -148f,
            sweepAngle = 103f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 148f,
            sweepAngle = 66f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue right-bottom arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = 0f,
            sweepAngle = 46f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue horizontal bar of the G
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(w * 0.52f, h * 0.50f),
            end = Offset(w - inset * 0.20f, h * 0.50f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}
