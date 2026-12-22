package br.com.tiago.treino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PerfilTela(vm: TreinoViewModel, voltar: () -> Unit) {
    val arquivos = LocalArquivos.current
    var caminho by remember(arquivos) { mutableStateOf(vm.caminhoPerfil.ifEmpty { listOf(PaginaPerfil.PERFIL) }) }
    SideEffect { vm.caminhoPerfil = caminho }
    val pagina = caminho.last()
    fun ir(destino: PaginaPerfil) { caminho = caminho + destino }
    fun retornar() {
        if (caminho.size > 1) caminho = caminho.dropLast(1) else voltar()
    }
    BackHandler { retornar() }
    if (pagina == PaginaPerfil.DADOS) {
        DadosPessoaisTela(::retornar)
        return
    }
    val u by rememberUsuario()
    key(pagina) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (pagina != PaginaPerfil.MI) Topo(pagina.titulo, ::retornar) {
                if (pagina == PaginaPerfil.PERFIL) {
                    IconButton(onClick = { ir(PaginaPerfil.AJUSTES) }) { Icon(Icons.Default.Settings, "Configurações") }
                }
            }
            when (pagina) {
                PaginaPerfil.PERFIL -> {
                    val nome = remember(arquivos, Perfil.versao) { Perfil.nome(arquivos, u?.displayName) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(64.dp) { ir(PaginaPerfil.DADOS) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(nome, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Conta pessoal", color = Suave)
                        }
                        IconButton(onClick = { ir(PaginaPerfil.DADOS) }) { Icon(Icons.Default.Edit, "Editar perfil") }
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao)
                        .clickable { ir(PaginaPerfil.DADOS) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, null, tint = Lima)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Dados pessoais", fontWeight = FontWeight.Bold)
                            Text("Nome, nascimento, peso e altura", color = Suave, fontSize = 13.sp)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                    }
                    Spacer(Modifier.height(24.dp))
                    Dispositivos(pagina, ::ir)
                }
                PaginaPerfil.RELOGIO, PaginaPerfil.BALANCA -> Dispositivos(pagina, ::ir)
                PaginaPerfil.MI -> MiFitness(::retornar)
                PaginaPerfil.AJUSTES -> ConfiguracoesPerfil(u?.email.orEmpty(), ::ir) {
                    vm.caminhoPerfil = emptyList()
                    sair()
                }
                PaginaPerfil.DADOS -> Unit
            }
        }
    }
}

@Composable
private fun ConfiguracoesPerfil(email: String, ir: (PaginaPerfil) -> Unit, encerrar: () -> Unit) {
    val contexto = LocalContext.current
    val versao = remember(contexto) {
        contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName.orEmpty()
    }
    var confirmar by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp)).padding(16.dp)) {
            Text("Conta Google", fontWeight = FontWeight.Bold)
            Text(email, color = Suave)
        }
        Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp)).padding(16.dp)) {
            Text("Privacidade", fontWeight = FontWeight.Bold)
            Text("Nascimento e medidas ficam neste aparelho. Os indicadores do relógio só são lidos com sua autorização.", fontSize = 14.sp)
            TextButton(onClick = { ir(PaginaPerfil.DADOS) }) { Text("Editar dados pessoais") }
            TextButton(onClick = { ir(PaginaPerfil.MI) }) { Text("Permissões do Mi Fitness") }
        }
        Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp)).padding(16.dp)) {
            Text("Sobre o Movê", fontWeight = FontWeight.Bold)
            Text("Versão $versao · Canal pessoal", color = Suave)
        }
        OutlinedButton(onClick = { confirmar = true }, modifier = Modifier.fillMaxWidth()) { Text("Sair da conta") }
    }
    if (confirmar) AlertDialog(onDismissRequest = { confirmar = false },
        title = { Text("Sair da conta?") },
        text = { Text("Os dados locais ficam neste aparelho para quando você voltar.") },
        confirmButton = { TextButton(onClick = { confirmar = false; encerrar() }) { Text("Sair") } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } })
}
