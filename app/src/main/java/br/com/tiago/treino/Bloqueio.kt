package br.com.tiago.treino

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

private const val METODOS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
private const val TOLERANCIA_MS = 5 * 60_000L

/** Estado do bloqueio: vale enquanto o processo vive; app recém-aberto começa bloqueado. */
object Bloqueio {
    var liberado by mutableStateOf(false)
    private var saiuEm = 0L

    fun aoSair() { if (liberado) saiuEm = android.os.SystemClock.elapsedRealtime() }
    fun aoVoltar() {
        if (liberado && saiuEm != 0L && android.os.SystemClock.elapsedRealtime() - saiuEm > TOLERANCIA_MS) liberado = false
        saiuEm = 0L
    }
}

/** Pede a biometria (ou o PIN) do aparelho antes de mostrar o conteúdo. Aparelho sem bloqueio de tela entra direto. */
@Composable
fun ExigirBiometria(conteudo: @Composable () -> Unit) {
    val atividade = LocalContext.current as FragmentActivity
    val protege = BiometricManager.from(atividade).canAuthenticate(METODOS) == BiometricManager.BIOMETRIC_SUCCESS
    if (Bloqueio.liberado || !protege) { conteudo(); return }

    fun pedir() {
        BiometricPrompt(
            atividade, ContextCompat.getMainExecutor(atividade),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { Bloqueio.liberado = true }
            },
        ).authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle("Desbloquear o Movê").setAllowedAuthenticators(METODOS).build(),
        )
    }
    LaunchedEffect(Unit) { pedir() }

    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(R.drawable.logo_move), "Movê", Modifier.width(190.dp))
        Spacer(Modifier.height(32.dp))
        Button(onClick = ::pedir, modifier = Modifier.fillMaxWidth()) { Text("Desbloquear") }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = ::sair) { Text("Sair da conta") }
    }
}
