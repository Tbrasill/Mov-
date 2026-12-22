package br.com.tiago.treino

import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.FirebaseNetworkException
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

const val CONTA_AUTORIZADA = "tiagobrasilll@gmail.com"

/** Usuário atual do Firebase Auth, atualizado em login e logout. */
@Composable
fun rememberUsuario(): State<FirebaseUser?> {
    val estado = remember { mutableStateOf(FirebaseAuth.getInstance().currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { estado.value = it.currentUser }
        FirebaseAuth.getInstance().addAuthStateListener(l)
        onDispose { FirebaseAuth.getInstance().removeAuthStateListener(l) }
    }
    return estado
}

fun sair() {
    Cronometro.parar()
    SyncStatus.texto = "Entre para ativar o backup"
    FirebaseAuth.getInstance().signOut()
}

private fun mensagemErro(e: Exception): String = when {
    e is FirebaseNetworkException -> "Sem conexão com a internet."
    e is FirebaseAuthException -> when (e.errorCode) {
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND" -> "E-mail ou senha incorretos."
        "ERROR_EMAIL_ALREADY_IN_USE" -> "Este e-mail já tem cadastro. Use \"Entrar com Google\" ou \"Esqueci a senha\"."
        "ERROR_WEAK_PASSWORD" -> "A senha precisa ter pelo menos 6 caracteres."
        "ERROR_INVALID_EMAIL" -> "E-mail inválido."
        "ERROR_TOO_MANY_REQUESTS" -> "Muitas tentativas. Tente de novo em alguns minutos."
        else -> "Não foi possível concluir (${e.errorCode})."
    }
    else -> "Não foi possível concluir. Confira sua conexão e tente novamente."
}

private const val SO_AUTORIZADA = "Este app é de uso pessoal e só aceita a conta autorizada."

@Composable
fun LoginTela() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var carregando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var criar by remember { mutableStateOf(false) }
    var nome by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var verSenha by remember { mutableStateOf(false) }
    val auth = FirebaseAuth.getInstance()
    val autorizado = { email.trim().equals(CONTA_AUTORIZADA, ignoreCase = true) }

    fun rodar(bloco: suspend () -> Unit) {
        carregando = true; erro = null; aviso = null
        scope.launch {
            try { bloco() } catch (_: GetCredentialCancellationException) {
            } catch (e: Exception) { erro = mensagemErro(e) } finally { carregando = false }
        }
    }

    suspend fun validarConta(usuario: FirebaseUser?) {
        if (usuario == null || !usuario.email.equals(CONTA_AUTORIZADA, true)) {
            auth.signOut()
            erro = SO_AUTORIZADA
        } else if (!usuario.isEmailVerified) {
            try {
                usuario.sendEmailVerification().await()
                aviso = "Confirme o link enviado ao seu e-mail e entre novamente."
            } finally {
                auth.signOut()
            }
        }
    }

    fun google() {
        val activity = ctx as Activity
        val id = ctx.resources.getIdentifier("default_web_client_id", "string", ctx.packageName)
        if (id == 0) { erro = "Login Google ainda não está ativado no Firebase deste app."; return }
        rodar {
            val opcao = GetSignInWithGoogleOption.Builder(ctx.getString(id)).build()
            val pedido = GetCredentialRequest.Builder().addCredentialOption(opcao).build()
            val cred = try {
                CredentialManager.create(activity).getCredential(activity, pedido).credential
            } catch (_: androidx.credentials.exceptions.NoCredentialException) {
                erro = "Adicione a conta Google ao aparelho ou entre com e-mail e senha."
                return@rodar
            }
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val g = GoogleIdTokenCredential.createFrom(cred.data)
                val r = auth.signInWithCredential(GoogleAuthProvider.getCredential(g.idToken, null)).await()
                validarConta(r.user)
            } else erro = "Credencial inesperada."
        }
    }

    fun entrar() {
        if (email.isBlank() || senha.isBlank()) { erro = "Informe e-mail e senha."; return }
        if (!autorizado()) { erro = SO_AUTORIZADA; return }
        rodar {
            val r = auth.signInWithEmailAndPassword(email.trim(), senha).await()
            validarConta(r.user)
        }
    }

    fun criarConta() {
        if (nome.isBlank() || email.isBlank() || senha.isBlank()) { erro = "Preencha nome, e-mail e senha."; return }
        if (!autorizado()) { erro = SO_AUTORIZADA; return }
        rodar {
            val r = auth.createUserWithEmailAndPassword(email.trim(), senha).await()
            r.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(nome.trim()).build())?.await()
            criar = false
            validarConta(r.user)
        }
    }

    fun esqueci() {
        if (email.isBlank()) { erro = "Informe o e-mail para receber o link."; return }
        if (!autorizado()) { erro = SO_AUTORIZADA; return }
        rodar { auth.sendPasswordResetEmail(email.trim()).await(); aviso = "Enviamos um e-mail para redefinir a senha. Veja também o spam." }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp).systemBarsPadding().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        Image(painterResource(R.drawable.logo_move), "Movê", Modifier.width(190.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Cartao2).padding(4.dp)) {
            listOf("Entrar", "Criar conta").forEachIndexed { n, t ->
                val sel = (n == 1) == criar
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (sel) Color.White else Color.Transparent).clickable { criar = n == 1; erro = null; aviso = null }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(t, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) Texto else Suave) }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (criar) {
            OutlinedTextField(nome, { nome = it.take(30) }, label = { Text("Nome") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
        }
        OutlinedTextField(
            email, { email = it.trim() }, label = { Text("E-mail") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            senha, { senha = it }, label = { Text("Senha") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (verSenha) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = { TextButton(onClick = { verSenha = !verSenha }) { Text(if (verSenha) "Ocultar" else "Ver", color = Suave, fontSize = 12.sp) } },
        )
        if (!criar) Text(
            "Esqueci a senha", color = Lima, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.End).padding(top = 8.dp).clickable(enabled = !carregando) { esqueci() },
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { if (criar) criarConta() else entrar() }, enabled = !carregando, modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Lima, contentColor = SobreAcento),
        ) {
            if (carregando) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = SobreAcento)
            else Text(if (criar) "Criar conta" else "Entrar", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f), color = Cartao2)
            Text("  ou  ", color = Suave, fontSize = 12.sp)
            HorizontalDivider(Modifier.weight(1f), color = Cartao2)
        }
        Button(
            onClick = ::google, enabled = !carregando, modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Texto),
            border = androidx.compose.foundation.BorderStroke(1.dp, Cartao2),
        ) { Text("Entrar com Google", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        erro?.let { Text(it, color = Color(0xFFD32F2F), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp)) }
        aviso?.let { Text(it, color = Texto, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp)) }
        Text("Uso pessoal · só a conta autorizada entra", color = Suave, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp))
    }
}
