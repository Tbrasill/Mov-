package br.com.tiago.treino

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Versão publicada em `app/versao` por tools/publicar.py; o APK fica em partes na subcoleção. */
private data class Versao(val codigo: Long, val nome: String, val partes: Int, val sha256: String)

private fun documentoVersao() =
    FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "geral").collection("app").document("versao")

@Suppress("DEPRECATION")
private fun codigoInstalado(c: Context): Long = c.packageManager.getPackageInfo(c.packageName, 0).let {
    if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong()
}

private suspend fun versaoNova(c: Context): Versao? {
    val d = documentoVersao().get(Source.SERVER).await()
    val codigo = d.getLong("versionCode") ?: return null
    if (codigo <= codigoInstalado(c)) return null
    val partes = d.getLong("partes") ?: return null
    val hash = d.getString("sha256") ?: return null
    if (!metadadosValidos(codigo, partes, hash)) return null
    return Versao(codigo, d.getString("versionName").orEmpty(), partes.toInt(), hash)
}

internal fun metadadosValidos(codigo: Long, partes: Long, hash: String): Boolean =
    codigo in 1L..2_100_000_000L && partes in 1L..256L && hash.matches(Regex("[0-9a-f]{64}"))

@Suppress("DEPRECATION")
private fun conferirPacote(c: Context, arquivo: File, codigo: Long) {
    val gerenciador = c.packageManager
    val flags = if (android.os.Build.VERSION.SDK_INT >= 28) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else PackageManager.GET_SIGNATURES
    val novo = checkNotNull(gerenciador.getPackageArchiveInfo(arquivo.path, flags))
    val instalado = gerenciador.getPackageInfo(c.packageName, flags)
    check(novo.packageName == c.packageName)
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        check(novo.longVersionCode == codigo)
        val assinantes = checkNotNull(novo.signingInfo).apkContentsSigners
        check(assinantes.isNotEmpty() &&
            assinantes.toSet() == checkNotNull(instalado.signingInfo).apkContentsSigners.toSet())
    } else {
        check(novo.versionCode.toLong() == codigo)
        val assinantes = checkNotNull(novo.signatures)
        check(assinantes.isNotEmpty() && assinantes.toSet() == instalado.signatures?.toSet())
    }
}

private fun sha256(f: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    f.inputStream().use { entrada ->
        val buf = ByteArray(65536)
        while (true) { val n = entrada.read(buf); if (n < 0) break; md.update(buf, 0, n) }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private suspend fun baixar(c: Context, v: Versao, progresso: (Float) -> Unit): File {
    val pasta = File(c.cacheDir, "atualizacao").apply { mkdirs() }
    val apk = File(pasta, "move-${v.codigo}.apk")
    if (apk.exists() && withContext(Dispatchers.IO) { sha256(apk) } == v.sha256) return apk
    pasta.listFiles()?.forEach { it.delete() }
    apk.outputStream().use { saida ->
        for (i in 0 until v.partes) {
            val d = documentoVersao().collection("partes").document("${v.codigo}-$i").get(Source.SERVER).await()
            val bytes = d.getBlob("dados")?.toBytes() ?: error("parte $i ausente")
            withContext(Dispatchers.IO) { saida.write(bytes) }
            progresso((i + 1f) / v.partes)
        }
    }
    check(withContext(Dispatchers.IO) { sha256(apk) } == v.sha256) { apk.delete(); "arquivo corrompido" }
    return apk
}

private fun instalar(c: Context, apk: File) {
    if (!c.packageManager.canRequestPackageInstalls()) {
        // O Android exige liberar a instalação uma vez; depois é só tocar em Atualizar de novo.
        c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}")))
        return
    }
    val uri = FileProvider.getUriForFile(c, "${c.packageName}.arquivos", apk)
    c.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
}

/** Mostra o app, ou a tela de atualização obrigatória quando há versão nova. Sem rede, o app abre normalmente. */
@Composable
fun ExigirAtualizacao(conteudo: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var nova by remember { mutableStateOf<Versao?>(null) }
    var progresso by remember { mutableStateOf<Float?>(null) }
    var erro by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        val busca = escopo.launch {
            try { nova = versaoNova(contexto) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                registrarFalha(Falha.CONSULTAR_VERSAO, e)
            }
        }
        onPauseOrDispose { busca.cancel() }
    }

    val v = nova
    if (v == null) { conteudo(); return }

    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Atualização necessária", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text("Atualize o Movê para continuar. Versão ${v.nome}.", textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        val p = progresso
        if (p != null) {
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text("Baixando… ${(p * 100).toInt()}%")
        } else {
            if (erro) {
                Text("Não deu certo. Confira a internet e tente de novo.", textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = {
                    escopo.launch {
                        erro = false; progresso = 0f
                        try {
                            val arquivo = baixar(contexto, v) { progresso = it }
                            withContext(Dispatchers.IO) { conferirPacote(contexto, arquivo, v.codigo) }
                            instalar(contexto, arquivo)
                        }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            registrarFalha(Falha.INSTALAR_APK, e)
                            erro = true
                        }
                        finally { progresso = null }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Atualizar") }
        }
    }
}
