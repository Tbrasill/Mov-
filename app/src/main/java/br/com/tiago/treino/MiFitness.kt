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

private const val aviso = "Escolha o que o Movê pode ler do Mi Fitness pelo Health Connect deste aparelho. Confira se os dados são seus. Início, Calendário e detalhes de treino consultam apenas cardio. O vínculo considera até uma hora antes ou depois do treino. Em Evolução, escolha uma métrica para consultar os últimos 7 dias ou o horário de um treino. Para o sono, a data do despertar pode incluir a noite anterior. Só suas escolhas ficam salvas nesta conta. Dados do relógio ficam fora dos relatórios e da sincronização do Movê. Desmarque e salve para parar a leitura. Revogue permissões no Health Connect para remover o acesso do app. Os originais continuam na fonte."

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
internal fun MiFitness(voltar: () -> Unit) {
    val arquivos = LocalArquivos.current
    key(arquivos) { PreferenciasMi(arquivos, voltar) }
}

@Composable
private fun PreferenciasMi(arquivos: ArquivosConta, voltar: () -> Unit) {
    val contexto = LocalContext.current
    var escolhas by remember { mutableStateOf(arquivos.escolhasMi()) }
    var acesso by remember { mutableStateOf(emptySet<String>()) }
    var erro by remember { mutableStateOf<String?>(null) }
    var revisao by remember { mutableIntStateOf(0) }
    var rascunho by remember { mutableStateOf(escolhas) }
    var detalhes by remember { mutableStateOf(false) }
    var conferido by remember { mutableStateOf(false) }
    var pendente by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf(false) }
    fun retornar() {
        if (rascunho != escolhas) confirmar = true else voltar()
    }
    androidx.activity.compose.BackHandler { retornar() }
    Topo("Mi Fitness", ::retornar)
    if (confirmar) AlertDialog(onDismissRequest = { confirmar = false },
        title = { Text("Descartar alterações?") },
        text = { Text("As escolhas anteriores continuarão valendo.") },
        confirmButton = { TextButton(onClick = voltar) { Text("Descartar") } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Continuar editando") } })
    val status = remember(revisao) {
        runCatching { HealthConnectClient.getSdkStatus(contexto) }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)
    }
    fun salvar(novas: Set<RecursoMi>): Boolean {
        return runCatching { arquivos.salvarMi(novas) }
            .onSuccess { escolhas = novas; rascunho = novas; erro = null }
            .onFailure { erro = "Não foi possível salvar a escolha. Confira as permissões no Health Connect." }.isSuccess
    }
    fun abrir(intent: Intent) {
        runCatching { contexto.startActivity(intent) }.onFailure { erro = "Não foi possível abrir. Confira os apps instalados." }
    }
    fun loja(pacote: String) = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$pacote".toUri())
    val launcher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        pendente = false
        revisao++
    }
    LifecycleResumeEffect(Unit) {
        revisao++
        onPauseOrDispose { acesso = emptySet(); conferido = false }
    }
    LaunchedEffect(revisao) {
        if (status == HealthConnectClient.SDK_AVAILABLE) {
            try {
                acesso = HealthConnectClient.getOrCreate(contexto).permissionController.getGrantedPermissions()
                erro = null
                conferido = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                erro = "Não foi possível conferir o acesso ao Health Connect."
            }
        }
    }
    Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Escolha os dados que o Movê pode ler pelo Health Connect. Só os indicadores marcados serão solicitados.")
        TextButton(onClick = { detalhes = !detalhes }) { Text(if (detalhes) "Ocultar detalhes" else "Privacidade e sincronização") }
        if (detalhes) {
            Text(aviso, style = MaterialTheme.typography.bodySmall)
            Text("No Mi Fitness, abra Perfil → Dados de terceiros → Health Connect e compartilhe as categorias desejadas.")
            TextButton(onClick = { abrir(contexto.packageManager.getLaunchIntentForPackage(XIAOMI) ?: loja(XIAOMI)) }) {
                Text("Abrir Mi Fitness")
            }
        }
        val disponivel = status == HealthConnectClient.SDK_AVAILABLE
        for (recurso in RecursoMi.entries) {
            val marcado = recurso in rascunho
            val autorizado = recurso.permissao in acesso
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(recurso.titulo, fontWeight = FontWeight.SemiBold)
                    Text(recurso.descricao, style = MaterialTheme.typography.bodySmall)
                    if (marcado && recurso in escolhas && conferido && !autorizado) Text("Pausado • sem permissão", color = Lima)
                }
                Checkbox(checked = marcado, enabled = !pendente && (marcado || disponivel),
                    modifier = Modifier.semantics { contentDescription = recurso.titulo },
                    onCheckedChange = { ligar ->
                        rascunho = if (ligar) rascunho + recurso else rascunho - recurso
                    })
            }
        }
        val faltantes = rascunho.permissoesPendentes(acesso)
        val pedir = faltantes.isNotEmpty() && disponivel && conferido
        val soRemover = rascunho != escolhas && escolhas.containsAll(rascunho)
        Button(modifier = Modifier.fillMaxWidth(), enabled = !pendente &&
            (soRemover || (conferido && (pedir || rascunho != escolhas))), onClick = {
            if (salvar(rascunho) && pedir && !soRemover) {
                pendente = true
                runCatching { launcher.launch(faltantes) }.onFailure {
                    pendente = false
                    erro = "Abra as permissões no Health Connect."
                }
            }
        }) {
            Text(when {
                pendente -> "Aguardando autorização…"
                pedir && !soRemover -> "Autorizar selecionados"
                rascunho != escolhas -> "Salvar escolhas"
                escolhas.isEmpty() -> "Selecione os indicadores"
                else -> "Escolhas salvas"
            })
        }
        if (rascunho != escolhas) Text("Alterações ainda não salvas.", style = MaterialTheme.typography.bodySmall)
        if (conferido && escolhas.isNotEmpty()) {
            val n = escolhas.permitidas(acesso).size
            Text("$n de ${escolhas.size} com acesso.", style = MaterialTheme.typography.bodySmall)
            if (n < escolhas.size) Text("As escolhas sem permissão ficam salvas e pausadas até você conceder o acesso no Health Connect.", style = MaterialTheme.typography.bodySmall)
        }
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
internal fun dadosDoRelogio(
    vm: TreinoViewModel, tela: Tela, metrica: RecursoMi? = null, sessao: Sessao? = null,
): DadosMi {
    if (tela == Tela.Progresso && metrica == null) return DadosMi()
    val arquivos = vm.arquivos
    val contexto = LocalContext.current
    val treino = sessao ?: (tela as? Tela.Detalhe)?.let { t -> vm.estado.sessoes.find { it.id == t.id } }
    if (tela is Tela.Detalhe && treino == null) return DadosMi()
    val escolhas = remember(arquivos, tela, metrica) {
        recursosDaTela(tela, arquivos.escolhasMi(), metrica)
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
    var dados by remember(arquivos, tela, revisao, treino, escolhas) { mutableStateOf(DadosMi()) }
    LaunchedEffect(arquivos, tela, revisao, treino, escolhas) {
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

internal fun recursosDaTela(tela: Tela, escolhas: Set<RecursoMi>, metrica: RecursoMi? = null): Set<RecursoMi> =
    when (tela) {
        Tela.Home, Tela.Calendario, is Tela.Detalhe -> escolhas.intersect(setOf(RecursoMi.CARDIO))
        Tela.Progresso -> escolhas.filterTo(mutableSetOf()) { it == metrica && it != RecursoMi.CARDIO }
        else -> emptySet()
    }
