package com.example.ui.components

import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.util.findActivity
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun GoogleSignInButton(
    onSignInSuccess: () -> Unit = {},
    onError: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }

    Button(
        onClick = {
            val activity = context.findActivity()
            if (activity == null) {
                onError("Tela indisponível para autenticação. Reabra o app e tente novamente.")
                return@Button
            }
            isLoading = true
            scope.launch {
                try {
                    val serverClientId = context.getString(R.string.default_web_client_id)
                    val credentialManager = CredentialManager.create(activity)
                    val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId)
                        .build()

                    val request = GetCredentialRequest.Builder()
                        .addCredentialOption(signInWithGoogleOption)
                        .build()

                    val result = credentialManager.getCredential(
                        context = activity,
                        request = request
                    )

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
                            onError("Serviço de autenticação indisponível no momento.")
                        } else {
                            auth.signInWithCredential(authCredential).await()
                            onSignInSuccess()
                        }
                    } else {
                        onError("Credencial não reconhecida")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GetCredentialCancellationException) {
                    Log.w("GoogleSignInButton", "Sign-in cancelado pelo usuário: ${e.message}")
                    onError("Autenticação cancelada. Selecione uma conta para continuar.")
                } catch (e: NoCredentialException) {
                    Log.w("GoogleSignInButton", "Nenhuma Conta Google disponível: ${e.message}")
                    onError("Nenhuma Conta Google encontrada neste aparelho. Adicione uma conta nas configurações do Android.")
                } catch (e: GetCredentialException) {
                    Log.w("GoogleSignInButton", "Erro no CredentialManager: ${e.message}", e)
                    onError("Falha ao selecionar Conta Google: ${e.localizedMessage ?: "tente novamente."}")
                } catch (t: Throwable) {
                    Log.e("GoogleSignInButton", "Erro no sign-in", t)
                    onError("Falha ao entrar com Google: ${t.localizedMessage ?: "erro inesperado"}")
                } finally {
                    isLoading = false
                }
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("google_sign_in_button"),
        enabled = !isLoading,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary
        )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Entrar com Google",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
