package br.com.tiago.treino

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.io.File

/** Perfil local: nome e foto escolhidos no app; sem eles, valem o nome e a foto da conta Google. */
object Perfil {
    var versao by mutableIntStateOf(0)

    private fun prefs(c: Context) = c.getSharedPreferences("perfil", Context.MODE_PRIVATE)
    fun arquivoFoto(c: Context) = File(c.filesDir, "perfil.jpg")

    fun nome(c: Context, padrao: String?): String =
        prefs(c).getString("nome", null)?.takeIf { it.isNotBlank() } ?: padrao?.takeIf { it.isNotBlank() } ?: "Tiago"

    fun salvarNome(c: Context, nome: String) { prefs(c).edit().putString("nome", nome.trim()).apply(); versao++ }

    /** Recorta o centro em quadrado, reduz para até 512 px e guarda. */
    fun salvarFoto(c: Context, uri: Uri): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var amostra = 1
        while (bounds.outWidth / amostra > 1024 && bounds.outHeight / amostra > 1024) amostra *= 2
        val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = amostra }) } ?: return false
        val lado = minOf(bmp.width, bmp.height)
        val quad = Bitmap.createBitmap(bmp, (bmp.width - lado) / 2, (bmp.height - lado) / 2, lado, lado)
        val fim = Bitmap.createScaledBitmap(quad, minOf(lado, 512), minOf(lado, 512), true)
        arquivoFoto(c).outputStream().use { fim.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        versao++
        true
    }.getOrDefault(false)

    fun removerFoto(c: Context) { arquivoFoto(c).delete(); versao++ }
}

/** Foto redonda: a escolhida no app, senão a do Google, senão a inicial do nome. */
@Composable
fun Avatar(tamanho: Dp, modifier: Modifier = Modifier, aoTocar: (() -> Unit)? = null) {
    val c = LocalContext.current
    val u by rememberUsuario()
    val v = Perfil.versao
    val bmp = remember(v) { Perfil.arquivoFoto(c).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }
    val nome = Perfil.nome(c, u?.displayName)
    Box(modifier.size(tamanho).clip(CircleShape).then(if (aoTocar != null) Modifier.clickable { aoTocar() } else Modifier).background(Cartao2), contentAlignment = Alignment.Center) {
        val google = u?.photoUrl?.toString()
        when {
            bmp != null -> Image(bmp.asImageBitmap(), "Foto de perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            google != null -> AsyncImage(google.replace("=s96-c", "=s400-c"), "Foto de perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> Image(painterResource(R.drawable.malu_avatar), "Malu", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun PerfilTela(voltar: () -> Unit) {
    val c = LocalContext.current
    val u by rememberUsuario()
    val v = Perfil.versao
    var nome by remember(v) { mutableStateOf(Perfil.nome(c, u?.displayName)) }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) Perfil.salvarFoto(c, uri) }
    val temFotoLocal = remember(v) { Perfil.arquivoFoto(c).exists() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Topo("Perfil", voltar)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(120.dp) { escolher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            Spacer(Modifier.height(10.dp))
            Text("Trocar foto", color = Lima, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { escolher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            if (temFotoLocal) Text("Usar a foto do Google", color = Suave, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).clickable { Perfil.removerFoto(c) })
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = nome, onValueChange = { nome = it.take(30) }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Cartao).padding(14.dp)) {
            Column {
                Text("Conta Google", color = Suave, fontSize = 12.sp)
                Text(u?.email ?: "—")
                Spacer(Modifier.height(8.dp))
                Text("Backup", color = Suave, fontSize = 12.sp)
                Text(SyncStatus.texto, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Lima).clickable { Perfil.salvarNome(c, nome); voltar() }.padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Salvar", color = SobreAcento, fontWeight = FontWeight.Bold) }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Cartao2).clickable { sair() }.padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Sair da conta", fontWeight = FontWeight.Bold) }
        }
    }
}
