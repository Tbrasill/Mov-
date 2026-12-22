package br.com.tiago.treino

import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val aviso = "Escolha o que o Movê pode ler do Mi Fitness pelo Health Connect deste aparelho. Confira se os dados são seus. Ao abrir o Início ou o Calendário, o Movê atualiza os últimos 7 dias em memória. No detalhe, consulta o horário do treino e procura cardio até uma hora antes ou depois. Só suas escolhas ficam salvas nesta conta. Dados do relógio ficam fora dos relatórios e da sincronização do Movê. Desmarque para parar a leitura. Revogue permissões no Health Connect para remover o acesso do app. Os originais continuam na fonte."

class PrivacidadeSaudeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Movê e Health Connect", style = MaterialTheme.typography.headlineSmall)
                        Text(aviso)
                        Button(onClick = { finish() }) { Text("Voltar") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiFitness() {
    val arquivos = LocalArquivos.current
    key(arquivos) { PreferenciasMi(arquivos) }
}

@Composable
private fun PreferenciasMi(arquivos: ArquivosConta) {
    val contexto = LocalContext.current
    var escolhas by remember { mutableStateOf(arquivos.escolhasMi()) }
    var acesso by remember { mutableStateOf(emptySet<String>()) }
    var erro by remember { mutableStateOf<String?>(null) }
    var revisao by remember { mutableIntStateOf(0) }
    var aberto by remember { mutableStateOf(false) }
    var pendente by remember { mutableStateOf(false) }
    val status = remember(revisao) {
        runCatching { HealthConnectClient.getSdkStatus(contexto) }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)
    }
    fun salvar(novas: Set<RecursoMi>): Boolean {
        return runCatching { arquivos.salvarMi(novas) }
            .onSuccess { escolhas = novas; erro = null }
            .onFailure { erro = "Não foi possível salvar a escolha. Confira as permissões no Health Connect." }.isSuccess
    }
    fun abrir(intent: Intent) {
        runCatching { contexto.startActivity(intent) }.onFailure { erro = "Não foi possível abrir. Confira os apps instalados." }
    }
    fun loja(pacote: String) = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$pacote".toUri())
    val launcher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { concedidas ->
        if (concedidas.isEmpty()) erro = "Sem autorização. Confira as permissões no Health Connect."
        pendente = false
        revisao++
    }
    LifecycleResumeEffect(Unit) {
        revisao++
        onPauseOrDispose { acesso = emptySet() }
    }
    LaunchedEffect(revisao, aberto) {
        if (aberto && status == HealthConnectClient.SDK_AVAILABLE) {
            try {
                acesso = HealthConnectClient.getOrCreate(contexto).permissionController.getGrantedPermissions()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                erro = "Não foi possível conferir o acesso ao Health Connect."
            }
        }
    }
    Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Integrações", color = Suave)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mi Fitness", fontWeight = FontWeight.Bold)
                Text("Health Connect · ${escolhas.size} selecionados", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { aberto = !aberto }) { Text(if (aberto) "Fechar" else "Configurar") }
        }
        if (!aberto) return@Column
        Text(aviso, style = MaterialTheme.typography.bodySmall)
        Text("No Mi Fitness, abra Perfil → Dados de terceiros → Health Connect e compartilhe as categorias desejadas.")
        TextButton(onClick = { abrir(contexto.packageManager.getLaunchIntentForPackage(XIAOMI) ?: loja(XIAOMI)) }) {
            Text("Abrir Mi Fitness")
        }
        val disponivel = status == HealthConnectClient.SDK_AVAILABLE
        for (recurso in RecursoMi.entries) {
            val marcado = recurso in escolhas
            val autorizado = recurso.permissao in acesso
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(recurso.titulo, fontWeight = FontWeight.SemiBold)
                    Text(recurso.descricao, style = MaterialTheme.typography.bodySmall)
                    if (marcado && !autorizado) Text("Pausado • sem permissão", color = Lima)
                }
                Switch(checked = marcado, enabled = !pendente && (marcado || disponivel),
                    modifier = Modifier.semantics { contentDescription = recurso.titulo },
                    onCheckedChange = { ligar ->
                        when {
                            !ligar -> salvar(escolhas - recurso)
                            autorizado -> salvar(escolhas + recurso)
                            else -> {
                                if (!salvar(escolhas + recurso)) return@Switch
                                pendente = true
                                runCatching { launcher.launch(setOf(recurso.permissao)) }.onFailure {
                                    pendente = false
                                    erro = "Abra as permissões no Health Connect."
                                }
                            }
                        }
                    })
            }
        }
        Text("As escolhas são salvas na hora. O cardio manual tem prioridade.", style = MaterialTheme.typography.bodySmall)
        when (status) {
            HealthConnectClient.SDK_AVAILABLE ->
                TextButton(onClick = { abrir(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }) {
                    Text("Gerenciar permissões no Health Connect")
                }
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                TextButton(onClick = { abrir(loja("com.google.android.apps.healthdata")) }) { Text("Instalar ou atualizar Health Connect") }
            else -> Text("Health Connect indisponível neste aparelho.")
        }
        if (escolhas.isNotEmpty()) TextButton(enabled = !pendente, onClick = { salvar(emptySet()) }) {
            Text("Desconectar desta conta")
        }
        erro?.let { Text(it) }
    }
}

internal val LocalMi = compositionLocalOf { DadosMi() }

@Composable
internal fun dadosDoRelogio(vm: TreinoViewModel, tela: Tela): DadosMi {
    if (tela != Tela.Home && tela != Tela.Calendario && tela !is Tela.Detalhe) return DadosMi()
    val arquivos = vm.arquivos
    val contexto = LocalContext.current
    val treino = (tela as? Tela.Detalhe)?.let { t -> vm.estado.sessoes.find { it.id == t.id } }
    if (tela is Tela.Detalhe && treino == null) return DadosMi()
    val escolhas = remember(arquivos, tela) {
        val selecionadas = arquivos.escolhasMi()
        if (tela is Tela.Detalhe) selecionadas - RecursoMi.SONO else selecionadas
    }
    if (escolhas.isEmpty()) return DadosMi()
    var revisao by remember { mutableIntStateOf(0) }
    var visivel by remember { mutableStateOf(false) }
    LifecycleResumeEffect(arquivos) {
        visivel = true
        revisao++
        onPauseOrDispose { visivel = false }
    }
    if (!visivel) return DadosMi()
    var dados by remember(arquivos, tela, revisao, treino) { mutableStateOf(DadosMi()) }
    LaunchedEffect(arquivos, tela, revisao, treino) {
        val resultado = try {
            withContext(Dispatchers.IO) { HealthConnectClient.getOrCreate(contexto).atualizarMi(escolhas, treino) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DadosMi(aviso = "Health Connect indisponível. Confira a conexão no Perfil.")
        }
        if (visivel) dados = resultado
    }
    val estado = vm.estado
    val lista = remember(dados.atividades, estado.cardios, estado.sessoes) {
        cardioVisivel(dados.atividades, estado)
    }
    return dados.copy(atividades = lista, cardioSelecionado = RecursoMi.CARDIO in escolhas, atualizar = { revisao++ })
}
