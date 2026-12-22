package br.com.tiago.treino

import androidx.fragment.app.FragmentActivity
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal val Fundo = Color(0xFFFBF4E8)
internal val Cartao = Color(0xFFFFFCF6)
internal val Cartao2 = Color(0xFFF1E4CE)
internal val Lima = Color(0xFFF2640A) // acento (laranja do logo)
internal val SobreAcento = Color.White
private val Verde = Color(0xFF2E9E5B)
internal val Laranja = Color(0xFFE8452C)
internal val Azul = Color(0xFF3B55E0)
private val Roxo = Color(0xFF8E5BE8)
private val Ciano = Color(0xFF17A8B4)
internal val Texto = Color(0xFF1E1712)
internal val Suave = Color(0xFF8A7A6A)
private val PtBr = Locale("pt", "BR")

/** Cor de cada treino (A..E). O texto sobre ela é escuro nas claras. */
private fun corTreino(letra: String): Color = when (letra) {
    "A" -> Laranja; "B" -> Azul; "C" -> Verde; "D" -> Roxo; else -> Ciano
}
private fun sobre(cor: Color): Color = Color.White

private fun thumb(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

class MainActivity : FragmentActivity() {
    override fun onStart() { super.onStart(); Bloqueio.aoVoltar() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) Bloqueio.aoSair() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Lima, onPrimary = SobreAcento, background = Fundo, surface = Cartao,
                    onSurface = Texto, onBackground = Texto, surfaceVariant = Cartao2, onSurfaceVariant = Suave,
                    surfaceContainer = Cartao, surfaceContainerHigh = Cartao, surfaceContainerHighest = Cartao2,
                    outline = Suave, outlineVariant = Cartao2, secondaryContainer = Cartao2,
                ),
            ) {
                Surface(Modifier.fillMaxSize(), color = Fundo) {
                    val usuario by rememberUsuario()
                    val conta = usuario
                    when {
                        conta == null || !conta.email.equals(CONTA_AUTORIZADA, true) || !conta.isEmailVerified -> {
                            SideEffect { Bloqueio.liberado = true }
                            LoginTela()
                        }
                        else -> key(conta.uid) {
                            ExigirAtualizacao { ExigirBiometria { AbrirConta(application, conta.uid) } }
                        }
                    }
                }
            }
        }
    }
}

val LocalArquivos = staticCompositionLocalOf<ArquivosConta> { error("Conta ainda não aberta") }

@Composable
private fun AbrirConta(app: android.app.Application, uid: String) {
    var tentativa by remember { mutableIntStateOf(0) }
    val abertura by produceState<Result<Pair<ArquivosConta, Estado>>?>(null, tentativa) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val arquivos = ArquivosConta(app.noBackupFilesDir, uid)
                val perfil = app.getSharedPreferences("perfil", android.content.Context.MODE_PRIVATE)
                // A entrada atual exige a conta pessoal verificada. Outras contas nunca herdam o legado.
                val usuario = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                check(usuario?.uid == uid && usuario.isEmailVerified)
                val dono = usuario.email.equals(CONTA_AUTORIZADA, true)
                arquivos.preparar(app.filesDir, dono, perfil.getString("nome", null))
                if (dono && arquivos.nome.exists()) perfil.edit().remove("nome").apply()
                val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                val estado = if (arquivos.estado.exists()) {
                    val texto = arquivos.estado.readText()
                    try {
                        json.decodeFromString<Estado>(texto)
                    } catch (erro: kotlinx.serialization.SerializationException) {
                        registrarFalha(Falha.LER_ESTADO, erro)
                        arquivos.preservarEstadoInvalido()
                        Estado()
                    }
                } else Estado()
                arquivos to estado
            }.onFailure { registrarFalha(Falha.ABRIR_CONTA, it) }
        }
    }
    val dados = abertura?.getOrNull()
    when {
        dados != null -> {
            val (arquivos, estado) = dados
            val vm = viewModel<TreinoViewModel>(key = uid) { TreinoViewModel(app, uid, arquivos, estado) }
            CompositionLocalProvider(LocalArquivos provides vm.arquivos) { App(vm) }
        }
        abertura == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Não foi possível abrir os dados desta conta. Verifique o espaço disponível no aparelho.")
            Button(onClick = { tentativa++ }) { Text("Tentar novamente") }
            TextButton(onClick = { sair() }) { Text("Sair da conta") }
        }
    }
}

val LocalAbrirOrientacoes = compositionLocalOf<() -> Unit> { {} }

@Composable
fun App(vm: TreinoViewModel) {
    val comida = lembrarAlimentacao(vm)
    var tela by remember(vm) { mutableStateOf<Tela>(
        if (vm.caminhoPerfil.isNotEmpty()) Tela.Perfil else vm.estado.atual?.let { Tela.Sessao(it.letra) } ?: Tela.Home
    ) }
    val mesCalendario = remember { mutableStateOf(Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }) }
    val diaCalendario = remember { mutableStateOf(diaChave(System.currentTimeMillis())) }
    val estadoDaSessao = key(vm.estado.atual?.id) { rememberSaveableStateHolder() }
    var video by remember { mutableStateOf<Pair<Exercicio, Boolean>?>(null) }
    fun ir(t: Tela) { tela = t }
    fun voltar() { tela = tela.destinoAoVoltar() }
    BackHandler(enabled = tela != Tela.Home && video == null) {
        voltar()
    }
    val comBarra = tela == Tela.Home || tela == Tela.Calendario || tela == Tela.Info() || tela == Tela.Progresso
    val relogio = when (tela) {
        Tela.Home, Tela.Calendario, is Tela.Detalhe -> dadosDoRelogio(vm, tela)
        else -> DadosMi()
    }
    var abaProgresso by remember { mutableIntStateOf(0) }
    CompositionLocalProvider(LocalMi provides relogio, LocalAbrirOrientacoes provides { ir(Tela.Info(tela)) }) {
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        when (val t = tela) {
            Tela.Home -> Home(vm, comida, ::ir) { letra, quando -> vm.iniciar(letra, quando); tela = Tela.Sessao(letra) }
            Tela.Alimentacao -> AlimentacaoTela(vm, comida, ::voltar)
            is Tela.Ver -> VerTela(vm, t.letra, ::voltar, { ex, tec -> video = ex to tec }, { ir(Tela.Evolucao(it, t)) }, { ir(Tela.Detalhe(it, t)) }) { quando ->
                vm.iniciar(t.letra, quando); ir(Tela.Sessao(t.letra, t))
            }
            is Tela.Sessao -> estadoDaSessao.SaveableStateProvider("sessao") {
                SessaoTela(
                    vm = vm,
                    letra = t.letra,
                    voltar = ::voltar,
                    aposFinalizar = { ir(Tela.Home) },
                    abrirVideo = { ex, tec -> video = ex to tec },
                    evolucao = { ir(Tela.Evolucao(it, t)) },
                )
            }
            Tela.Calendario -> CalendarioTela(vm, mesCalendario, diaCalendario, { ir(Tela.Detalhe(it, t)) }, { ir(Tela.Sessao(it, t)) }) { letra, quando ->
                vm.iniciar(letra, quando); ir(Tela.Sessao(letra, t))
            }
            is Tela.Detalhe -> DetalheTela(vm, t.id, ::voltar)
            is Tela.Evolucao -> EvolucaoTela(vm, t.nome, ::voltar)
            Tela.Progresso -> ProgressoTela(vm, abaProgresso, { abaProgresso = it }) { ir(Tela.Evolucao(it, t)) }
            is Tela.Info -> InfoTela(vm, if (t.origem != null) ::voltar else null)
            Tela.Perfil -> PerfilTela(vm) { vm.caminhoPerfil = emptyList(); tela = Tela.Home }
        }
        if (comBarra) BarraInferior(tela, Modifier.align(Alignment.BottomCenter), ::ir)
        video?.let { (ex, tec) -> VideoModal(ex, tec) { video = null } }
    }
    }
}

@Composable
private fun BarraInferior(tela: Tela, modifier: Modifier, ir: (Tela) -> Unit) {
    Surface(modifier.padding(bottom = 12.dp), shape = RoundedCornerShape(40.dp), color = Cartao, shadowElevation = 10.dp) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable
            fun item(destino: Tela, icone: Int, desc: String) {
                val sel = tela == destino
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(if (sel) Lima else Color.Transparent).clickable { ir(destino) },
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(icone), desc, tint = if (sel) SobreAcento else Color(0xFF75081B)) }
            }
            item(Tela.Home, R.drawable.move_inicio, "Início")
            item(Tela.Calendario, R.drawable.move_calendario, "Calendário")
            item(Tela.Progresso, R.drawable.move_evolucao, "Evolução")
            item(Tela.Info(), R.drawable.move_orientacoes, "Orientações")
        }
    }
}

@Composable
internal fun Topo(titulo: String, voltar: (() -> Unit)?, acoes: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (voltar != null) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Cartao2).clickable(onClick = voltar), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar")
            }
            Spacer(Modifier.width(12.dp))
        } else Spacer(Modifier.width(8.dp))
        Text(titulo, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        acoes()
    }
}

private fun dataCurta(ms: Long) = SimpleDateFormat("dd/MM HH:mm", PtBr).format(Date(ms))
private fun diaChave(ms: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

@Composable
private fun primeiroNome(): String {
    val u by rememberUsuario()
    val v = Perfil.versao
    val arquivos = LocalArquivos.current
    return remember(v, u, arquivos) { Perfil.nome(arquivos, u?.displayName).substringBefore(" ") }
}

@Composable
private fun Miniatura(id: String?, tamanho: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(tamanho.dp).clip(RoundedCornerShape((tamanho / 4).dp)).background(Cartao2)) {
        if (id != null) AsyncImage(
            model = thumb(id), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = 1.8f, scaleY = 1.8f),
        ) else Icon(painterResource(R.drawable.move_treino_haltere), null, tint = Suave, modifier = Modifier.align(Alignment.Center).size((tamanho / 2).dp))
    }
}

/** "LEGS & PULL" -> "Legs & Pull". */
private fun nomeBonito(n: String) = n.lowercase(PtBr).split(" ").joinToString(" ") { p -> p.replaceFirstChar { it.uppercase() } }

@Composable
internal fun LogoMove(altura: Dp) {
    // O ponto ocupa uma margem própria, sem sobrepor ou alterar a arte original.
    Image(
        painterResource(R.drawable.logo_move),
        contentDescription = "Movê",
        modifier = Modifier.height(altura).drawBehind {
            val raio = size.height * 0.08f
            drawCircle(Lima, raio, Offset(size.width - raio, size.height - raio))
        }.absolutePadding(right = altura * 0.22f),
    )
}

@Composable
private fun Home(vm: TreinoViewModel, comida: ControleAlimentar, ir: (Tela) -> Unit, comecar: (String, Long) -> Unit) {
    val e = vm.estado
    val atual = e.atual
    val escolha = comida.escolhaHoje(vm)
    val sugerido = vm.sugerido
    val escolhaManual = escolha?.takeUnless { it == REPOUSO || it == sugerido }
    val letra = atual?.letra ?: escolhaManual ?: sugerido
    var escolhendoDia by remember { mutableStateOf(false) }
    var cardio by remember { mutableStateOf(false) }
    var editarCardio by remember { mutableStateOf<Cardio?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LogoMove(altura = 30.dp)
                Spacer(Modifier.weight(1f))
                Avatar(46.dp) { ir(Tela.Perfil) }
            }
        }
        item { MicroCartao(vm) }
        item { SemanaFaixa(vm, ir) }
        item { AtalhosDia(vm, comida, ir) }
        if (escolha == REPOUSO && atual == null) {
            item { RotuloTreino(R.drawable.move_treino_descanso, "Hoje · Descanso", Texto) }
        } else item { ProximoCartao(vm, letra, escolhaManual != null, ir) { escolhendoDia = true } }
        item { OutrosTreinos(vm, if (escolha == REPOUSO) "" else letra, ir) }
        item {
            val hoje = diaChave(System.currentTimeMillis())
            val deHoje = e.cardios.filter { diaChave(it.quando) == hoje }
            val naoFiz = deHoje.isNotEmpty() && deHoje.all { it.minutos == 0 }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ResumoCardioMi(hoje)
                LocalMi.current.atividades.filter { it.dia == hoje }.forEach { LinhaCardioMi(it) }
                deHoje.forEach { c ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).clickable { editarCardio = c; cardio = true }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Hoje: " + if (c.minutos > 0) listOfNotNull(c.tipo.ifEmpty { "cardio" }, duracao(c.minutos)).joinToString(" · ") else "não fiz cardio", fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("alterar ou remover", fontSize = 13.sp, color = Lima, fontWeight = FontWeight.Bold)
                    }
                }
                if (!naoFiz) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Cartao2).clickable { editarCardio = null; cardio = true }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    RotuloTreino(R.drawable.move_treino_cardio, "Registrar cardio", Texto)
                }
            }
        }
    }
    if (escolhendoDia) DiaDialog(letra, { escolhendoDia = false }) { comecar(letra, it) }
    if (cardio) CardioDialog(vm, editarCardio, System.currentTimeMillis(), null) { cardio = false }
}

@Composable
private fun MicroCartao(vm: TreinoViewModel) {
    val e = vm.estado
    val total = e.sequencia.size
    val feitos = e.sequencia.count { vm.feitoNoMicro(it) != null }
    val faltam = total - feitos
    val previsao = vm.previsaoMicro()
    val abrirOrient = LocalAbrirOrientacoes.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Cartao).clickable { abrirOrient() }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MICROCICLO ${e.microciclo.coerceAtMost(vm.totalMicrociclos)} DE ${vm.totalMicrociclos}", color = Lima, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("$feitos/$total treinos", color = Suave, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            for (n in 1..total) Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(if (n <= feitos) Lima else Cartao2))
        }
        Spacer(Modifier.height(8.dp))
        Text("${if (faltam == 1) "Falta 1 treino" else "Faltam $faltam treinos"} · previsão: ${dia(previsao)}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        vm.avisoPendente?.let { Text(it, color = Laranja, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** Semana de segunda a domingo: o dia treinado mostra a letra; o ponto azul-claro marca cardio. */
@Composable
private fun SemanaFaixa(vm: TreinoViewModel, ir: (Tela) -> Unit) {
    val e = vm.estado
    val hoje = diaChave(System.currentTimeMillis())
    val segunda = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) + 5) % 7)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("SEG", "TER", "QUA", "QUI", "SEX", "SÁB", "DOM").forEachIndexed { i, nome ->
            val d = (segunda.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
            val chaveDia = diaChave(d.timeInMillis)
            val treinos = e.sessoes.filter { diaChave(it.inicio) == chaveDia }
            val ultimo = treinos.lastOrNull()
            val temCardio = LocalMi.current.atividades.any { it.dia == chaveDia } || e.cardios.any { diaChave(it.quando) == chaveDia && it.minutos > 0 }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(nome, color = if (chaveDia == hoje) Lima else Suave, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(if (ultimo != null) corTreino(ultimo.letra) else Cartao)
                        .border(1.5.dp, if (chaveDia == hoje) Lima else Cartao2, CircleShape)
                        .clickable { if (ultimo != null) ir(Tela.Detalhe(ultimo.id, Tela.Home)) else ir(Tela.Calendario) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (ultimo != null) treinos.joinToString("") { it.letra }.takeLast(2) else "${d.get(Calendar.DAY_OF_MONTH)}",
                        color = if (ultimo != null) Color.White else Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (temCardio) Ciano else Color.Transparent))
            }
        }
    }
}

@Composable
private fun ProximoCartao(vm: TreinoViewModel, letra: String, escolhidoParaHoje: Boolean, ir: (Tela) -> Unit, comecar: () -> Unit) {
    val atual = vm.estado.atual
    val cor = Color(0xFF252422)
    val abrir = { ir(if (atual != null) Tela.Sessao(letra) else Tela.Ver(letra)) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cor).clickable { abrir() }.padding(18.dp)) {
        val titulo = when {
            atual != null -> "EM ANDAMENTO"
            escolhidoParaHoje -> "TREINO ESCOLHIDO PARA HOJE"
            else -> "PRÓXIMO TREINO"
        }
        Text(titulo, color = sobre(cor).copy(alpha = 0.75f), fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(nomeBonito(vm.treino(letra)?.nome.orEmpty()), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("Treino $letra · ${vm.treino(letra)?.exercicios?.size ?: 0} exercícios", color = Color.LightGray, fontSize = 13.sp)
            }
            Icon(painterResource(R.drawable.move_treino_haltere), null, Modifier.size(55.dp).graphicsLayer(rotationZ = -35f), tint = Lima.copy(alpha = 0.65f))
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFF782F)).clickable { if (atual != null) abrir() else comecar() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            RotuloTreino(R.drawable.move_treino_iniciar_treino, if (atual != null) "Continuar treino" else "Iniciar treino", Texto)
        }
        if (atual != null) Text("Descartar treino em andamento", color = sobre(cor).copy(alpha = 0.75f), fontSize = 13.sp,
            modifier = Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally).clickable { vm.descartarAtual() })
    }
}

/** Qualquer treino pode ser feito em qualquer dia; o sugerido continua esperando. */
@Composable
private fun OutrosTreinos(vm: TreinoViewModel, letra: String, ir: (Tela) -> Unit) {
    val e = vm.estado
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Cartao).padding(16.dp)) {
        Text(if (e.atual != null) "Outros treinos" else "Quer fazer outro hoje? Toque nele.", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            e.sequencia.filter { it != letra }.forEach { l ->
                val feito = vm.feitoNoMicro(l) != null
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(if (feito) Cartao2 else Color.Transparent)
                            .border(1.5.dp, if (feito) Lima else Cartao2, CircleShape).clickable { ir(Tela.Ver(l)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (feito) Icon(Icons.Default.Check, "Treino $l feito", tint = Lima)
                        else Text(l, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(nomeBonito(vm.treino(l)?.nome?.substringBefore(" ").orEmpty()), color = Suave, fontSize = 11.sp)
                }
            }
        }
        if (letra.isNotEmpty() && e.atual == null && vm.feitoNoMicro(letra) == null) Text("O $letra continua esperando por você.", color = Suave, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Onde o aluno está no plano: microciclo, treinos feitos e a meta. Aparece nas telas de treino. */
@Composable
private fun MicroResumo(vm: TreinoViewModel) {
    val e = vm.estado
    val abrirOrient = LocalAbrirOrientacoes.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Cartao).clickable { abrirOrient() }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MICROCICLO ${e.microciclo.coerceAtMost(vm.totalMicrociclos)} DE ${vm.totalMicrociclos}", color = Lima, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("${e.sequencia.count { vm.feitoNoMicro(it) != null }}/${e.sequencia.size} treinos", color = Suave, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            for (n in 1..vm.totalMicrociclos) Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(50)).background(if (n < e.microciclo) Lima else if (n == e.microciclo) Lima.copy(alpha = 0.55f) else Cartao2))
        }
        vm.metaAtual?.let { Spacer(Modifier.height(10.dp)); Text(it.meta, fontSize = 14.sp) }
    }
}

@Composable
private fun LinhaExercicio(ex: Exercicio, feitas: Int, total: Int, cor: Color, abrir: () -> Unit) {
    val pronto = feitas == total
    val porSeries = !ex.preparo() && ex.series.isNotEmpty()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).clickable(onClick = abrir).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(if (pronto) cor else Cartao2), contentAlignment = Alignment.Center) {
            if (pronto) Icon(Icons.Default.Check, "Feito", tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ex.nome, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp)
            Text(
                if (!porSeries) (if (pronto) "feito" else ex.grupo) else if (pronto) "$total séries feitas" else if (feitas > 0) "$feitas de $total séries" else "$total séries",
                color = Suave, fontSize = 13.sp,
            )
        }
        Icon(Icons.Default.KeyboardArrowDown, "Abrir", tint = Suave)
    }
}

/** A Malu comemora cada exercício concluído; some sozinha ou ao tocar. */
@Composable
private fun AvisoMalu(titulo: String, detalhe: String, modifier: Modifier, fechar: () -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Texto).clickable(onClick = fechar).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.malu_avatar), "Malu", Modifier.size(64.dp).clip(CircleShape))
        Spacer(Modifier.width(14.dp))
        Column {
            Text("MALU", color = Lima, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(titulo, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(detalhe, color = Color.White, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SessaoTela(
    vm: TreinoViewModel,
    letra: String,
    voltar: () -> Unit,
    aposFinalizar: () -> Unit,
    abrirVideo: (Exercicio, Boolean) -> Unit,
    evolucao: (String) -> Unit,
) {
    val treino = vm.treino(letra)
    val sessao = vm.estado.atual
    LaunchedEffect(letra) { vm.iniciar(letra) }
    if (treino == null || sessao == null) { Box(Modifier.fillMaxSize()) {}; return }
    val cor = corTreino(letra)
    var abrirTimer by remember { mutableStateOf(false) }
    var abertoPrep by rememberSaveable { mutableStateOf(false) }
    var abertoTreino by rememberSaveable { mutableStateOf(false) }
    var concluir by remember { mutableStateOf(false) }
    var relato by remember { mutableStateOf("") }
    val total = treino.exercicios.sumOf { if (it.preparo() || it.series.isEmpty()) 1 else it.series.size }
    val feitos = sessao.feitos.size
    fun chaves(ex: Exercicio) = if (ex.preparo() || ex.series.isEmpty()) listOf(chave(ex, 0)) else ex.series.indices.map { chave(ex, it) }
    fun completo(ex: Exercicio) = chaves(ex).all { it in sessao.feitos }
    val completos = treino.exercicios.filter { completo(it) }.map { it.nome }.toSet()
    var aberto by rememberSaveable(letra) { mutableStateOf(treino.exercicios.firstOrNull { !completo(it) }?.nome.orEmpty()) }
    var vistos by remember { mutableStateOf(completos) }
    var avisoMalu by remember { mutableStateOf<Exercicio?>(null) }
    LaunchedEffect(completos) {
        val ex = treino.exercicios.firstOrNull { it.nome in completos - vistos }
        vistos = completos
        if (ex != null) {
            avisoMalu = ex
            // Só passa ao próximo se as cargas já foram anotadas; senão o cartão fica aberto para anotar.
            val semCarga = ex.carga && !ex.preparo() && ex.series.indices.any { sessao.cargas[chave(ex, it)].isNullOrBlank() }
            if (!semCarga && aberto == ex.nome) aberto = treino.exercicios.firstOrNull { !completo(it) }?.nome.orEmpty()
        }
    }
    LaunchedEffect(avisoMalu) { if (avisoMalu != null) { delay(4500); avisoMalu = null } }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Topo("Treino $letra", voltar) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(Lima).clickable { concluir = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                RotuloTreino(R.drawable.move_treino_finalizar_treino, "Finalizar", SobreAcento)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            val outroDia = if (diaChave(sessao.inicio) != diaChave(System.currentTimeMillis())) " · dia ${dia(sessao.inicio)}" else ""
            Text("${treino.nome} · $feitos de $total séries$outroDia", color = Suave, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { if (total == 0) 0f else (feitos.toFloat() / total).coerceIn(0f, 1f) }, color = cor, trackColor = Cartao2, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { MicroResumo(vm) }
            if (treino.nota.isNotEmpty()) item {
                Text(treino.nota.joinToString(" "), color = Lima, fontSize = 14.sp)
            }
            items(treino.exercicios) { ex ->
                if (ex.nome == aberto && ex.preparo()) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Cartao)) { PreparoTabela(vm, listOf(ex), sessao, cor, abrirVideo) {} }
                else if (ex.nome == aberto) CartaoExercicio(vm, ex, sessao, cor, abrirVideo, evolucao) {}
                else LinhaExercicio(ex, chaves(ex).count { it in sessao.feitos }, chaves(ex).size, cor) { aberto = ex.nome }
            }
            item { CardioCartao(vm, vm.estado.cardios.filter { it.sessaoId == sessao.id }, sessao.inicio, sessao.id) }
            item { Spacer(Modifier.height(80.dp)) }
        }
        CronometroBarra()
    }
    if (Cronometro.modo == Cronometro.Modo.Parado) FloatingActionButton(
        onClick = { abrirTimer = true }, containerColor = Lima, contentColor = SobreAcento,
        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
    ) { Icon(painterResource(R.drawable.move_treino_cronometro), "Timer e cronômetro") }
    avisoMalu?.let { ex ->
        val n = chaves(ex).size
        AvisoMalu(
            if (completos.size == treino.exercicios.size) "Treino completo!" else "Exercício concluído!",
            if (ex.series.isEmpty() || ex.preparo()) "${ex.nome}: feito." else "${ex.nome}: $n de $n séries.",
            Modifier.align(Alignment.BottomCenter).padding(12.dp),
        ) { avisoMalu = null }
    }
    }
    if (abrirTimer) CronometroDialogo { abrirTimer = false }
    if (concluir) AlertDialog(
        onDismissRequest = { concluir = false },
        title = { Text("Finalizar treino?") },
        text = {
            Column {
                Text("$feitos séries marcadas. A sequência avança para o próximo treino.")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = relato, onValueChange = { relato = it }, label = { Text("Relato para o Gabriel (opcional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { concluir = false; vm.finalizar(relato); aposFinalizar() }) { Text("Finalizar") } },
        dismissButton = { TextButton(onClick = { concluir = false }) { Text("Continuar") } },
    )
}

/** Carga digitada: aceita vírgula ou ponto, no máximo um separador e 2 casas ("12,5" = 12,5 kg). Guardada com ponto. */
private fun limpaCarga(entrada: String): String {
    val t = entrada.replace(',', '.').filter { it.isDigit() || it == '.' }
    val i = t.indexOf('.')
    if (i < 0) return t.take(4)
    return t.substring(0, i).take(4) + "." + t.substring(i + 1).replace(".", "").take(2)
}
private fun kgBr(v: String) = v.replace('.', ',')

private val GRUPOS_PREPARO = setOf("Alongamento", "Mobilidade", "Abdome")
private fun Exercicio.preparo() = grupo in GRUPOS_PREPARO
private fun limpaTempo(t: String) = t.replace(Regex("(?<=\\d)[Oo]"), "0")

private fun resumoSeries(ex: Exercicio): String? {
    if (ex.series.isEmpty()) return null
    val f = ex.series.distinct()
    return if (f.size == 1) "${ex.series.size} × ${f[0]}" else ex.series.joinToString(" · ")
}

/** Um só container: o cabeçalho abre/recolhe e, aberto, o conteúdo aparece dentro dele. */
@Composable
private fun SecaoContainer(icone: Int, titulo: String, resumo: String, aberta: Boolean, cor: Color, fundo: Color, alternar: () -> Unit, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(fundo)) {
        Row(Modifier.fillMaxWidth().clickable { alternar() }.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icone), null, tint = cor)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(titulo, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(resumo, color = Suave, fontSize = 12.sp)
            }
            Icon(if (aberta) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, if (aberta) "Recolher" else "Expandir", tint = Suave)
        }
        if (aberta) conteudo()
    }
}

/** Alongamento, mobilidade e abdômen: só nome, tempo/séries e um "feito" por exercício (sem carga). */
@Composable
private fun PreparoTabela(vm: TreinoViewModel, lista: List<Exercicio>, sessao: Sessao?, cor: Color, abrirVideo: (Exercicio, Boolean) -> Unit, aoFeito: (Exercicio) -> Unit) {
    if (lista.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        lista.forEachIndexed { idx, ex ->
            HorizontalDivider(color = Cartao2)
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable(enabled = ex.videos.isNotEmpty()) { abrirVideo(ex, false) }) {
                        Miniatura(ex.videos.firstOrNull(), 44)
                        if (ex.videos.isNotEmpty()) Box(Modifier.align(Alignment.Center).size(20.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.PlayArrow, "Vídeo", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ex.nome, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp)
                        val meta = listOfNotNull(ex.tempo, resumoSeries(ex), ex.descanso.takeIf { it != "00:00" }?.let { "⏱ $it" }).joinToString(" · ")
                        if (meta.isNotEmpty()) Text(meta, color = Suave, fontSize = 12.sp)
                    }
                    if (sessao != null) {
                        val k = chave(ex, 0)
                        val feito = k in sessao.feitos
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (feito) cor else Cartao2).clickable { vm.alternarFeito(k); if (!feito) aoFeito(ex) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Default.Check, "Feito", tint = if (feito) sobre(cor) else Suave) }
                    }
                }
                ex.tecnica?.let { Text("Técnica: $it", color = Lima, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
                ex.notas.forEach { Text(it, color = Suave, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
    }
}

/** Calendário do Android: devolve o dia escolhido, sem permitir datas futuras. */
private fun escolherDia(ctx: android.content.Context, base: Long, escolhido: (Int, Int, Int) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = base }
    android.app.DatePickerDialog(ctx, { _, a, m, d -> escolhido(a, m, d) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
        .apply { datePicker.maxDate = System.currentTimeMillis() }
        .show()
}

private fun dia(ms: Long) = SimpleDateFormat("dd/MM", PtBr).format(Date(ms))

@Composable
private fun VerTela(vm: TreinoViewModel, letra: String, sair: () -> Unit, abrirVideo: (Exercicio, Boolean) -> Unit, evolucao: (String) -> Unit, verRegistro: (Long) -> Unit, comecar: (Long) -> Unit) {
    val treino = vm.treino(letra) ?: return
    val cor = corTreino(letra)
    val atual = vm.estado.atual
    var confirmarTroca by remember { mutableStateOf(false) }
    var escolhendoDia by remember { mutableStateOf(false) }
    val feito = vm.feitoNoMicro(letra)
    var abertoPrep by rememberSaveable { mutableStateOf(false) }
    var abertoTreino by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Topo("Treino $letra", sair) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(Lima).clickable { if (atual?.letra == letra) comecar(atual.inicio) else if (atual != null) confirmarTroca = true else escolhendoDia = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(if (atual?.letra == letra) "Continuar" else if (feito != null) "Fazer de novo" else "Iniciar treino", color = SobreAcento, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("${treino.nome} · ${treino.exercicios.size} exercícios", color = Suave, fontSize = 13.sp)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { MicroResumo(vm) }
            if (feito != null && atual?.letra != letra) item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).clickable { verRegistro(feito.id) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, null, tint = Lima)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Feito neste microciclo", fontWeight = FontWeight.SemiBold)
                        Text("${dia(feito.inicio)} · ${feito.feitos.size} séries · ver registro", color = Suave, fontSize = 13.sp)
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Suave)
                }
            }
            if (treino.nota.isNotEmpty()) item { Text(treino.nota.joinToString(" "), color = Lima, fontSize = 14.sp) }
            val prep = treino.exercicios.filter { it.preparo() }
            val princ = treino.exercicios.filter { !it.preparo() }
            if (prep.isNotEmpty()) item {
                SecaoContainer(R.drawable.move_treino_alongamento, "Alongamento, mobilidade e abdômen", "${prep.size} exercícios", abertoPrep, cor, Cartao, { abertoPrep = !abertoPrep }) {
                    PreparoTabela(vm, prep, null, cor, abrirVideo) {}
                }
            }
            item {
                SecaoContainer(R.drawable.move_treino_exercicio, "Treino", "${princ.size} exercícios", abertoTreino, cor, Cartao2.copy(alpha = 0.5f), { abertoTreino = !abertoTreino }) {
                    Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        princ.forEach { ex -> CartaoExercicio(vm, ex, null, cor, abrirVideo, evolucao) {} }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (confirmarTroca) AlertDialog(
        onDismissRequest = { confirmarTroca = false },
        title = { Text("Já há um treino em andamento") },
        text = { Text("O treino ${atual?.letra} está aberto, com as cargas lançadas até agora. Iniciar o treino $letra descarta o treino ${atual?.letra} em andamento.") },
        confirmButton = { TextButton(onClick = { confirmarTroca = false; escolhendoDia = true }) { Text("Iniciar $letra") } },
        dismissButton = { TextButton(onClick = { confirmarTroca = false }) { Text("Cancelar") } },
    )
    if (escolhendoDia) DiaDialog(letra, { escolhendoDia = false }, comecar)
}

@Composable
private fun DiaDialog(letra: String, fechar: () -> Unit, comecar: (Long) -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Que dia é este treino?") },
        text = { Text("O treino $letra fica registrado no calendário no dia escolhido.") },
        confirmButton = { TextButton(onClick = { fechar(); comecar(System.currentTimeMillis()) }) { Text("Hoje, ${dia(System.currentTimeMillis())}") } },
        dismissButton = {
            TextButton(onClick = {
                fechar()
                escolherDia(ctx, System.currentTimeMillis()) { a, m, d -> comecar(noDia(System.currentTimeMillis(), a, m, d)) }
            }) { Text("Outro dia") }
        },
    )
}

@Composable
private fun MaquinaLinha(vm: TreinoViewModel, ex: Exercicio, editavel: Boolean) {
    val maquina = vm.maquinaDe(ex)
    var abrir by remember { mutableStateOf(false) }
    if (!editavel && maquina.isEmpty()) return
    Row(
        Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(Cartao2).clickable(enabled = editavel) { abrir = true }.padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.move_configuracoes), null, tint = Suave, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (maquina.isEmpty()) "Informar máquina" else maquina, color = if (maquina.isEmpty()) Suave else Texto, fontSize = 12.sp)
    }
    if (editavel && maquina.isNotEmpty() && !vm.temHistoricoNaMaquina(ex, maquina))
        Text("Primeira vez nesta máquina: a carga sugerida vem de outra.", color = Suave, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    if (abrir) MaquinaDialog(maquina, vm.maquinasUsadas(ex.nome), { vm.setMaquina(ex.nome, it); abrir = false }) { abrir = false }
}

@Composable
private fun MaquinaDialog(inicial: String, sugestoes: List<String>, salvar: (String) -> Unit, fechar: () -> Unit) {
    var texto by remember { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Máquina usada") },
        text = {
            Column {
                Text("Informe a marca ou o modelo. Nas próximas vezes, o app mostra as últimas cargas dessa máquina.", color = Suave, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = texto, onValueChange = { texto = it.take(30) }, singleLine = true, placeholder = { Text("Ex.: Technogym") }, modifier = Modifier.fillMaxWidth())
                if (sugestoes.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sugestoes.forEach { m -> Text(m, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Cartao2).clickable { texto = m }.padding(horizontal = 12.dp, vertical = 6.dp)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { salvar(texto) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CartaoExercicio(
    vm: TreinoViewModel, ex: Exercicio, sessao: Sessao?, cor: Color,
    abrirVideo: (Exercicio, Boolean) -> Unit, evolucao: (String) -> Unit, aoFeito: () -> Unit,
) {
    var editandoReps by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Cartao).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable(enabled = ex.videos.isNotEmpty()) { abrirVideo(ex, false) }) {
                Miniatura(ex.videos.firstOrNull(), 64)
                if (ex.videos.isNotEmpty()) Box(Modifier.align(Alignment.Center).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, "Vídeo", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(ex.nome, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ex.grupo, color = sobre(cor), fontSize = 11.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(cor).padding(horizontal = 9.dp, vertical = 3.dp))
                    ex.tempo?.let { Text(it, color = Suave, fontSize = 12.sp) }
                    ex.descanso.takeIf { it != "00:00" }?.let { d ->
                        Row(Modifier.clip(RoundedCornerShape(50)).clickable(enabled = sessao != null) {
                            Cronometro.regressivo(descansoSegundos(d))
                        }.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.move_treino_intervalo), "Intervalo", Modifier.size(15.dp), tint = Suave)
                            Text(d, color = if (sessao != null) Lima else Suave, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (ex.carga) IconButton(onClick = { evolucao(ex.nome) }) { Icon(painterResource(R.drawable.move_evolucao), "Evolução", tint = Suave) }
        }
        if (ex.carga) MaquinaLinha(vm, ex, sessao != null)
        ex.tecnica?.let { t ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bolt, null, tint = Lima, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Técnica: $t", color = Lima, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (ex.tecnicaVideos.isNotEmpty()) Text("ver vídeo", color = Suave, fontSize = 12.sp, modifier = Modifier.clickable { abrirVideo(ex, true) })
            }
        }
        ex.notas.forEach { Text(it, color = Suave, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
        if (ex.series.isEmpty()) {
            if (sessao == null) return@Column
            val k = chave(ex, 0)
            val feito = k in sessao.feitos
            Row(
                Modifier.padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(if (feito) cor else Cartao2).clickable { vm.alternarFeito(k) }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Check, null, tint = if (feito) sobre(cor) else Suave)
                Spacer(Modifier.width(8.dp))
                Text(if (feito) "Feito" else "Marcar como feito", color = if (feito) sobre(cor) else Texto)
            }
        } else {
            // Até 4 séries cabem na largura (todas visíveis); acima disso a fileira rola de lado.
            val cabem = ex.series.size <= 4
            Row(
                (if (cabem) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState())).padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ex.series.forEachIndexed { i, faixa ->
                    val k = chave(ex, i)
                    val feito = sessao != null && k in sessao.feitos
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = if (cabem) Modifier.weight(1f) else Modifier.width(74.dp)) {
                        val reps = sessao?.reps?.get(k)
                        Box(
                            Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp)).background(if (feito) cor else Cartao2)
                                .clickable(enabled = sessao != null) { editandoReps = i },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (feito) Icon(Icons.Default.Check, null, tint = sobre(cor), modifier = Modifier.size(if (reps != null) 20.dp else 24.dp))
                                else Text("%02d".format(i + 1), fontWeight = FontWeight.Bold, fontSize = if (reps != null) 16.sp else 18.sp, color = Suave)
                                if (reps != null) Text("$reps reps", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (feito) sobre(cor) else Texto)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(faixa, color = Suave, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 13.sp, modifier = Modifier.height(28.dp))
                        if (ex.carga && sessao == null) {
                            vm.ultimaCarga(ex, i)?.let { Text("última: ${kgBr(it)} kg", color = Suave, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)) }
                        } else if (ex.carga && sessao != null) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = kgBr(sessao.cargas[k].orEmpty()),
                                onValueChange = { vm.setCarga(k, limpaCarga(it)) },
                                placeholder = { Text(vm.ultimaCarga(ex, i)?.let { kgBr(it) } ?: "kg", color = Suave, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, textAlign = TextAlign.Center, color = Texto),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            )
                            val ant = vm.ultimaCarga(ex, i)
                            val sug = vm.cargaSugerida(ex, i)
                            if (sug != null) Text("usar ${kgBr(sug)}", color = SobreAcento, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(Lima).clickable { vm.setCarga(k, sug) }.padding(horizontal = 8.dp, vertical = 3.dp))
                            if (ant != null) Text("ant. ${kgBr(ant)}", color = Suave, fontSize = 11.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(50)).clickable { vm.setCarga(k, ant) }.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
            }
        }
    }
    editandoReps?.let { n ->
        val k = chave(ex, n)
        val feitoAgora = sessao?.feitos?.contains(k) == true
        var texto by remember(n) { mutableStateOf(sessao?.reps?.get(k).orEmpty()) }
        val foco = remember { androidx.compose.ui.focus.FocusRequester() }
        fun salvar() { vm.registrarSerie(k, texto); editandoReps = null }
        LaunchedEffect(n) { foco.requestFocus() }
        AlertDialog(
            onDismissRequest = { editandoReps = null },
            icon = { Icon(painterResource(R.drawable.move_treino_series), null) },
            title = { Text("Série ${"%02d".format(n + 1)}") },
            text = {
                Column {
                    Text("${ex.nome}${ex.series.getOrNull(n)?.let { " · faixa $it" }.orEmpty()}", color = Suave, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = texto, onValueChange = { texto = it.filter { c -> c.isDigit() }.take(3) }, singleLine = true,
                        leadingIcon = { Icon(painterResource(R.drawable.move_treino_repeticoes), null) },
                        label = { Text("Repetições feitas (opcional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { salvar() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(foco),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { salvar() }) { Text(if (feitoAgora) "Salvar" else "Concluir série") } },
            dismissButton = {
                Row {
                    if (feitoAgora) TextButton(onClick = { vm.desmarcarSerie(k); editandoReps = null }) { Text("Desmarcar") }
                    TextButton(onClick = { editandoReps = null }) { Text("Cancelar") }
                }
            },
        )
    }
}

/** 90 -> "1 h 30 min"; 45 -> "45 min". */
internal fun duracao(min: Int) = if (min < 60) "$min min" else "${min / 60} h" + (if (min % 60 > 0) " ${min % 60} min" else "")

/** Cartão de cardio: lista os lançamentos (tocar edita) e permite registrar mais. `quando` nulo = só leitura de novos. */
private fun iconeCardio(tipo: String) = when (tipo) {
    "Bicicleta", "Bicicleta indoor" -> R.drawable.move_treino_bicicleta
    "Corrida" -> R.drawable.move_treino_corrida
    "Caminhada" -> R.drawable.move_treino_caminhada
    else -> R.drawable.move_treino_cardio
}

@Composable
private fun RotuloTreino(icone: Int, texto: String, cor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(icone), null, Modifier.size(20.dp), tint = cor)
        Text(texto, color = cor, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CardioCartao(vm: TreinoViewModel, lista: List<Cardio>, quando: Long?, sessaoId: Long? = null) {
    var editando by remember { mutableStateOf<Cardio?>(null) }
    var novo by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cardio", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        LocalMi.current.aviso?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        LocalMi.current.atividades.filter { c ->
            if (sessaoId != null) c.sessaoId == sessaoId else quando != null && c.dia == diaChave(quando)
        }.forEach { LinhaCardioMi(it) }
        val naoFiz = quando?.let { q -> vm.estado.cardios.firstOrNull { it.minutos == 0 && diaChave(it.quando) == diaChave(q) } }
        (lista + listOfNotNull(naoFiz)).distinctBy { it.id }.forEach { c ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Cartao2).clickable { editando = c }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(iconeCardio(c.tipo)), null, tint = Ciano, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (c.minutos > 0) listOfNotNull(c.tipo.ifEmpty { null }, duracao(c.minutos)).joinToString(" · ") else "Não fiz cardio", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("alterar ou remover", color = Suave, fontSize = 11.sp)
            }
        }
        if (quando != null && naoFiz == null) Text("+ Registrar cardio", color = Lima, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { novo = true }.padding(vertical = 8.dp))
    }
    if (novo || editando != null) CardioDialog(vm, editando, quando, sessaoId) { novo = false; editando = null }
}

/** Minutos de um cardio: `c` nulo registra um novo em `quando`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardioDialog(vm: TreinoViewModel, c: Cardio?, quando: Long?, sessaoId: Long?, fechar: () -> Unit) {
    var texto by remember(c?.id) { mutableStateOf(c?.minutos?.takeIf { it > 0 }?.toString().orEmpty()) }
    var tipo by remember(c?.id) { mutableStateOf(c?.tipo.orEmpty()) }
    val diaDoCardio = c?.quando ?: quando
    // "Não fiz" só faz sentido se o dia não tem cardio registrado.
    val jaFez = diaDoCardio != null && vm.estado.cardios.any { it.id != c?.id && it.minutos > 0 && diaChave(it.quando) == diaChave(diaDoCardio) }
    val minutos = texto.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Cardio") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Tipo", color = Suave, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)) {
                    TIPOS_CARDIO.forEach { t ->
                        Text(t, fontSize = 13.sp, color = if (tipo == t) Color.White else Texto, modifier = Modifier.clip(RoundedCornerShape(50)).background(if (tipo == t) Lima else Cartao2).clickable { tipo = if (tipo == t) "" else t }.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                OutlinedTextField(
                    value = texto, onValueChange = { texto = it.filter { d -> d.isDigit() }.take(3) }, singleLine = true,
                    label = { Text("Quantos minutos?") }, suffix = { Text("min") },
                    supportingText = { Text(if (minutos >= 60) "= ${duracao(minutos)}" else "Em minutos: 1 h 30 = 90") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 20, 30, 45).forEach { m ->
                        Text("$m", modifier = Modifier.clip(RoundedCornerShape(50)).background(Cartao2).clickable { texto = "$m" }.padding(horizontal = 16.dp, vertical = 10.dp))
                    }
                }
                if (!jaFez && c?.minutos != 0) Text("Não fiz cardio neste dia", color = Lima, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp).clip(RoundedCornerShape(50)).clickable {
                    if (c != null) vm.mudarCardio(c.id, 0) else if (quando != null) vm.novoCardio(quando, 0, sessaoId)
                    fechar()
                }.padding(vertical = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = minutos > 0, onClick = {
                if (c != null) vm.mudarCardio(c.id, minutos, tipo) else if (quando != null) vm.novoCardio(quando, minutos, sessaoId, tipo)
                fechar()
            }) { Text("Salvar") }
        },
        dismissButton = {
            Row {
                if (c != null) TextButton(onClick = { vm.apagarCardio(c.id); fechar() }) { Text("Remover") }
                TextButton(onClick = { fechar() }) { Text("Cancelar") }
            }
        },
    )
}

@Composable
private fun CalendarioTela(
    vm: TreinoViewModel, mesEstado: MutableState<Calendar>, diaEstado: MutableState<String>,
    abrir: (Long) -> Unit, continuar: (String) -> Unit, registrar: (String, Long) -> Unit,
) {
    val hoje = Calendar.getInstance()
    var mesRef by mesEstado
    var selecionado by diaEstado
    val aerobicos = LocalMi.current.atividades
    var escolhendoTreino by remember { mutableStateOf(false) }
    val contexto = LocalContext.current
    val usuario by rememberUsuario()
    // Dias previstos: fim do microciclo atual, dias de aviso do plano e fim do plano.
    val marcos: Map<String, Pair<Int, String>> = if (vm.estado.microciclo > vm.totalMicrociclos) emptyMap() else
        (vm.estado.microciclo..vm.totalMicrociclos).mapNotNull { n ->
            val aviso = vm.microciclo(n)?.aviso
            if (n != vm.estado.microciclo && n != vm.totalMicrociclos && aviso == null) null
            else diaChave(vm.previsaoMicro(n)) to (n to (aviso ?: ""))
        }.toMap()
    val porDia = vm.estado.sessoes.groupBy { diaChave(it.inicio) }
    val ano = mesRef.get(Calendar.YEAR); val mes = mesRef.get(Calendar.MONTH)
    val diasNoMes = mesRef.getActualMaximum(Calendar.DAY_OF_MONTH)
    val offset = (mesRef.get(Calendar.DAY_OF_WEEK) + 5) % 7 // segunda = 0
    fun chaveDia(d: Int) = "%04d-%02d-%02d".format(ano, mes + 1, d)
    val treinosNoMes = (1..diasNoMes).count { porDia.containsKey(chaveDia(it)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Topo("Calendário", null) }
        item {
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(SimpleDateFormat("MMMM", PtBr).format(mesRef.time).replaceFirstChar { it.uppercase() }, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("$ano · $treinosNoMes ${if (treinosNoMes == 1) "dia treinado" else "dias treinados"}", color = Suave, fontSize = 13.sp)
                    }
                    IconButton(onClick = { mesRef = (mesRef.clone() as Calendar).apply { add(Calendar.MONTH, -1) } }) { Icon(Icons.Default.ChevronLeft, "Mês anterior") }
                    IconButton(onClick = { mesRef = (mesRef.clone() as Calendar).apply { add(Calendar.MONTH, 1) } }) { Icon(Icons.Default.ChevronRight, "Próximo mês") }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("SEG", "TER", "QUA", "QUI", "SEX", "SÁB", "DOM").forEach { Text(it, color = Suave, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(6.dp))
                val celulas = offset + diasNoMes
                val linhas = (celulas + 6) / 7
                for (r in 0 until linhas) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0 until 7) {
                            val d = r * 7 + c - offset + 1
                            Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                                if (d in 1..diasNoMes) {
                                    val k = chaveDia(d)
                                    val letra = porDia[k]?.lastOrNull()?.letra
                                    val corDia = letra?.let { corTreino(it) }
                                    val eHoje = hoje.get(Calendar.YEAR) == ano && hoje.get(Calendar.MONTH) == mes && hoje.get(Calendar.DAY_OF_MONTH) == d
                                    Box(
                                        Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                                            .background(corDia ?: Cartao)
                                            .then(if (k == selecionado) Modifier.border(2.dp, Texto, RoundedCornerShape(12.dp)) else if (eHoje) Modifier.border(1.dp, Suave, RoundedCornerShape(12.dp)) else Modifier)
                                            .clickable { selecionado = k },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("$d", color = if (corDia != null) sobre(corDia) else Texto, fontSize = 14.sp, fontWeight = if (corDia != null || eHoje) FontWeight.Bold else FontWeight.Normal)
                                        marcos[k]?.let { (n, aviso) ->
                                            Icon(
                                                if (aviso.isNotEmpty()) Icons.Default.Notifications else Icons.Default.Flag,
                                                if (aviso.isNotEmpty()) "Aviso do microciclo $n" else "Fim previsto do microciclo $n",
                                                tint = if (corDia != null) Color.White else if (n == vm.totalMicrociclos) Texto else Lima,
                                                modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(12.dp),
                                            )
                                        }
                                        if (aerobicos.any { it.dia == k } || vm.estado.cardios.any { diaChave(it.quando) == k && it.minutos > 0 }) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(6.dp).clip(CircleShape).background(if (corDia != null) Color.White else Ciano))
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    listOf("A", "B", "C", "D", "E").forEach { l ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(corTreino(l)))
                            Spacer(Modifier.width(5.dp))
                            Text(l, color = Suave, fontSize = 11.sp)
                        }
                    }
                }
                if (vm.estado.microciclo <= vm.totalMicrociclos) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Flag, null, tint = Lima, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Previsão: microciclo ${vm.estado.microciclo} em ${dia(vm.previsaoMicro())} · plano em ${SimpleDateFormat("dd/MM/yyyy", PtBr).format(Date(vm.previsaoMicro(vm.totalMicrociclos)))}", color = Suave, fontSize = 12.sp)
                }
            }
        }
        item {
            val doDia = porDia[selecionado].orEmpty()
            val partes = selecionado.split("-")
            val dataTxt = if (partes.size == 3) "${partes[2]}/${partes[1]}" else selecionado
            val cardiosDia = vm.estado.cardios.filter { diaChave(it.quando) == selecionado }
            val quandoCardio = if (partes.size == 3 && selecionado <= diaChave(System.currentTimeMillis())) noDia(System.currentTimeMillis(), partes[0].toInt(), partes[1].toInt() - 1, partes[2].toInt()) else null
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (doDia.isEmpty()) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).padding(16.dp)) {
                    Column {
                        Text(if (cardiosDia.none { it.minutos > 0 } && aerobicos.none { it.dia == selecionado }) "Sem treino" else "Só cardio", fontWeight = FontWeight.SemiBold, color = Suave)
                        Text(dataTxt, color = Suave, fontSize = 13.sp)
                        vm.estado.motivos[selecionado]?.takeIf { it.isNotEmpty() }?.let { Text("Motivo: ${it.lowercase()}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                doDia.forEach { s ->
                    val cor = corTreino(s.letra)
                    val min = s.fim?.let { ((it - s.inicio) / 60000).toInt() }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).clickable { abrir(s.id) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(cor), contentAlignment = Alignment.Center) { Text(s.letra, color = sobre(cor), fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(vm.treino(s.letra)?.nome.orEmpty(), fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(dataTxt, "${s.feitos.size} séries", min?.let { "$it min" }).joinToString(" · "), color = Suave, fontSize = 13.sp)
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Suave)
                    }
                }
            }
            marcos[selecionado]?.let { (n, aviso) ->
                Text(if (aviso.isNotEmpty()) "Previsto para fechar o microciclo $n: $aviso" else if (n == vm.totalMicrociclos) "Previsão de término do plano." else "Previsão de término do microciclo $n.", color = Lima, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            if (quandoCardio != null) Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Lima).clickable { escolhendoTreino = true }.padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) { Text(if (doDia.isEmpty()) "Registrar treino" else "Registrar outro treino", color = SobreAcento, fontWeight = FontWeight.Bold) }
            if (quandoCardio != null && doDia.isEmpty()) {
                Text("Não treinou? Marque o motivo.", color = Suave, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MOTIVOS.forEach { m ->
                        val marcado = vm.estado.motivos[selecionado] == m
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (marcado) Texto else Cartao2).clickable { vm.setMotivo(selecionado, if (marcado) "" else m) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(m, fontSize = 12.sp, color = if (marcado) Color.White else Texto)
                        }
                    }
                }
            }
            if (quandoCardio != null || cardiosDia.isNotEmpty()) CardioCartao(vm, cardiosDia, quandoCardio)
            if (escolhendoTreino && quandoCardio != null) {
                val atual = vm.estado.atual
                if (atual != null) AlertDialog(
                    onDismissRequest = { escolhendoTreino = false },
                    title = { Text("Há um treino em andamento") },
                    text = { Text("Finalize ou descarte o treino ${atual.letra} antes de registrar outro.") },
                    confirmButton = { TextButton(onClick = { escolhendoTreino = false; continuar(atual.letra) }) { Text("Abrir treino ${atual.letra}") } },
                    dismissButton = { TextButton(onClick = { escolhendoTreino = false }) { Text("Cancelar") } },
                ) else AlertDialog(
                    onDismissRequest = { escolhendoTreino = false },
                    title = { Text("Qual treino, $dataTxt?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            vm.estado.sequencia.forEach { l ->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Cartao2).clickable { escolhendoTreino = false; registrar(l, quandoCardio) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(34.dp).clip(CircleShape).background(corTreino(l)), contentAlignment = Alignment.Center) { Text(l, color = Color.White, fontWeight = FontWeight.Bold) }
                                    Spacer(Modifier.width(12.dp))
                                    Text(vm.treino(l)?.nome.orEmpty(), color = Texto, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    if (vm.feitoNoMicro(l) != null) Icon(Icons.Default.Check, "Já feito neste microciclo", tint = Lima)
                                }
                            }
                            Text("Conta no microciclo atual. Anote as séries e toque em Finalizar.", color = Suave, fontSize = 12.sp)
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { escolhendoTreino = false }) { Text("Cancelar") } },
                )
            }
            }
        }
        item {
            val ref = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(selecionado)?.time ?: System.currentTimeMillis()
            val segunda = Calendar.getInstance().apply { timeInMillis = ref; add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) + 5) % 7)) }
            val domingo = (segunda.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 6) }
            val periodo = diaChave(segunda.timeInMillis)..diaChave(domingo.timeInMillis)
            val minutos = vm.estado.cardios.filter { diaChave(it.quando) in periodo }.sumOf { it.minutos } +
                aerobicos.filter { it.dia in periodo }.sumOf { it.minutos }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Cartao).padding(16.dp)) {
                Row { Text("Cardio da semana", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text("$minutos de $META_CARDIO_SEMANA min", fontWeight = FontWeight.Bold, color = Ciano) }
                Text("${dia(segunda.timeInMillis)} a ${dia(domingo.timeInMillis)}", color = Suave, fontSize = 12.sp)
                val relogio = LocalMi.current
                val cobertura = relogio.coberturaCardio
                if (cobertura != null) {
                    Text(cobertura.legendaSemana(diaLocal(segunda.timeInMillis)), fontSize = 13.sp)
                } else if (relogio.cardioSelecionado) {
                    Text(if (relogio.aviso != null) "Somente lançamentos manuais. Confira o acesso ao Mi Fitness."
                        else "Consultando o cardio no Mi Fitness…", fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Cartao2)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((minutos.toFloat() / META_CARDIO_SEMANA).coerceIn(0f, 1f)).background(Ciano))
                }
            }
        }
        item {
            val ref = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(selecionado)?.time ?: System.currentTimeMillis()
            fun enviar(porMicrociclo: Boolean) {
                val texto = vm.resumo(porMicrociclo, ref, Perfil.nome(vm.arquivos, usuario?.displayName))
                contexto.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), "Enviar resumo"))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Cartao).padding(16.dp)) {
                Text("Resumo para o Gabriel", fontWeight = FontWeight.SemiBold)
                vm.avisoPendente?.let { Text(it, color = Laranja, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
                Text("Treinos, cargas, cardio e motivos, prontos para enviar.", color = Suave, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Da semana" to false, "Do microciclo" to true).forEach { (rotulo, micro) ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Cartao2).clickable { enviar(micro) }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(rotulo, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                    }
                }
            }
        }
        item {
            val subiram = vm.subiramNoMes(ano, mes)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Cartao).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RotuloTreino(R.drawable.move_treino_carga, "Cargas que subiram no mês", Texto)
                if (subiram.isEmpty()) Text("Nenhuma ainda. A comparação aparece quando você repetir um exercício na mesma máquina com mais carga.", color = Suave, fontSize = 13.sp)
                subiram.forEach { (nome, antes, depois) ->
                    Row { Text(nome, fontSize = 13.sp, modifier = Modifier.weight(1f)); Text("${kgBr(fmtKg(antes))} → ${kgBr(fmtKg(depois))} kg", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Verde) }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Cartao).padding(16.dp)) {
                    Column(Modifier.align(Alignment.CenterStart)) { Text("$treinosNoMes", fontSize = 34.sp, fontWeight = FontWeight.Bold); Text("dias treinados no mês", color = Suave, fontSize = 12.sp) }
                }
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Cartao).padding(16.dp)) {
                    Column(Modifier.align(Alignment.CenterStart)) { Text("${vm.estado.sessoes.size}", fontSize = 34.sp, fontWeight = FontWeight.Bold); Text("treinos no total", color = Suave, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun DetalheTela(vm: TreinoViewModel, id: Long, voltar: () -> Unit) {
    val s = vm.estado.sessoes.firstOrNull { it.id == id }
    val t = s?.let { vm.treino(it.letra) }
    var apagar by remember { mutableStateOf(false) }
    var editarMaquina by remember { mutableStateOf<Exercicio?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Topo(if (s != null) "Treino ${s.letra} · ${dataCurta(s.inicio)}" else "Treino", voltar) {
            if (s != null) IconButton(onClick = { apagar = true }) { Icon(Icons.Default.Delete, "Apagar") }
        }
        if (s != null && t != null) LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cartao).clickable { escolherDia(ctx, s.inicio) { a, m, d -> vm.mudarDia(s.id, a, m, d) } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CalendarMonth, null, tint = Lima)
                    Spacer(Modifier.width(12.dp))
                    Text("Dia do treino: ${dia(s.inicio)}", modifier = Modifier.weight(1f))
                    Text("alterar", color = Suave, fontSize = 13.sp)
                }
            }
            item { CardioCartao(vm, vm.estado.cardios.filter { it.sessaoId == s.id }, s.inicio, s.id) }
            items(t.exercicios.filter { ex -> ex.series.indices.any { s.cargas[chave(ex, it)]?.isNotBlank() == true } }) { ex ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cartao).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Miniatura(ex.videos.firstOrNull(), 52)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(ex.nome, fontWeight = FontWeight.SemiBold)
                        val mq = s.maquinas[ex.nome].orEmpty()
                        Row(
                            Modifier.padding(vertical = 3.dp).clip(RoundedCornerShape(50)).background(Cartao2).clickable { editarMaquina = ex }.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(painterResource(R.drawable.move_configuracoes), null, tint = Suave, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (mq.isEmpty()) "Vincular máquina" else mq, color = if (mq.isEmpty()) Suave else Texto, fontSize = 12.sp)
                        }
                        Text(ex.series.indices.joinToString("  ·  ") { i -> s.cargas[chave(ex, i)]?.takeIf { it.isNotBlank() }?.let { "${kgBr(it)} kg" }.let { kg -> val r = s.reps[chave(ex, i)]; if (kg == null) "—" else if (r != null) "$kg × $r" else kg } }, color = Suave)
                    }
                }
            }
        }
    }
    editarMaquina?.let { ex ->
        if (s != null) MaquinaDialog(s.maquinas[ex.nome].orEmpty(), vm.maquinasUsadas(ex.nome), { vm.setMaquinaSessao(s.id, ex.nome, it); editarMaquina = null }) { editarMaquina = null }
    }
    if (apagar && s != null) AlertDialog(
        onDismissRequest = { apagar = false },
        title = { Text("Apagar este treino do histórico?") },
        confirmButton = { TextButton(onClick = { apagar = false; vm.apagarSessao(s.id); voltar() }) { Text("Apagar") } },
        dismissButton = { TextButton(onClick = { apagar = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun EvolucaoTela(vm: TreinoViewModel, nome: String, voltar: () -> Unit) {
    val registros = remember(nome, vm.estado.sessoes) { vm.historicoCargas(nome) }
    val pontos = registros.map { it.rotulo to it.series.maxOf { serie -> serie.kg } }
    Column(Modifier.fillMaxSize()) {
        Topo("Evolução", voltar)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(nome, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    if (pontos.size < 2) {
                        Text(if (pontos.isEmpty()) "Ainda não há cargas registradas para este exercício." else "Só há uma carga registrada (${kgBr(fmtKg(pontos[0].second))} kg). O gráfico aparece com dois treinos.", color = Suave)
                    } else {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Cartao).padding(16.dp)) {
                            Text("Maior carga por treino (kg)", color = Suave, fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            val min = pontos.minOf { it.second }; val max = pontos.maxOf { it.second }
                            val faixa = (max - min).takeIf { it > 0 } ?: 1.0
                            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                                val w = size.width; val h = size.height
                                fun pos(i: Int, v: Double) = Offset(w * i / (pontos.size - 1), (h - 12f) - ((v - min) / faixa).toFloat() * (h - 24f))
                                val path = Path()
                                pontos.forEachIndexed { i, p -> val o = pos(i, p.second); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                                drawPath(path, Lima, style = Stroke(width = 5f, cap = StrokeCap.Round))
                                pontos.forEachIndexed { i, p -> drawCircle(Lima, 7f, pos(i, p.second)); drawCircle(Cartao, 3.5f, pos(i, p.second)) }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(pontos.first().first, color = Suave, fontSize = 11.sp); Text(pontos.last().first, color = Suave, fontSize = 11.sp)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Lima).padding(16.dp)) {
                                Column { Text(kgBr(fmtKg(pontos.maxOf { it.second })), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = SobreAcento); RotuloTreino(R.drawable.move_treino_recorde_pessoal, "recorde (kg)", SobreAcento) }
                            }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Cartao).padding(16.dp)) {
                                val d = pontos.last().second - pontos.first().second
                                Column { Text((if (d > 0) "+" else "") + kgBr(fmtKg(d)), fontSize = 30.sp, fontWeight = FontWeight.Bold); Text("desde o primeiro", color = Suave, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
            if (registros.isNotEmpty()) item { RotuloTreino(R.drawable.move_treino_historico, "Histórico de cargas", Texto) }
            items(registros.asReversed()) { registro ->
                Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(registro.titulo, fontWeight = FontWeight.SemiBold)
                    registro.maquina?.let { Text(it, color = Suave, fontSize = 13.sp) }
                    registro.series.forEach { serie ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(serie.numero?.let { "Série $it" } ?: "Carga", color = Suave)
                            Text(kgBr(fmtKg(serie.kg)) + " kg" + (serie.reps?.let { " × $it" } ?: ""))
                        }
                    }
                }
            }
        }
    }
}

private val REGRAS = listOf(
    Triple(R.drawable.move_treino_aquecimento, "Antes de começar", listOf(
        "Ajuste o peso para a quantidade de repetições de cada série.",
        "Alongamento e mobilidade são obrigatórios.",
        "Se precisar, faça 1 série de aquecimento com 5 a 6 repetições antes da falha.",
    )),
    Triple(R.drawable.move_treino_barra_com_anilhas, "Intensidade", listOf(
        "Penúltima série: 1 a 2 repetições antes da falha.",
        "Última série: falha máxima.",
        "Falha = falha técnica. Perdeu o padrão, não insista.",
        "Cadência 2/0/3/0: descida controlada, subida mais forte. Evite força elástica na transição.",
    )),
    Triple(R.drawable.move_treino_cardio, "Cardio", listOf("180 min por semana, entre 130 e 140 bpm. Fracione como preferir.")),
)

private fun rotuloMicro(m: Microciclo): Pair<String, Color> = when {
    m.pctMax > 0 -> "AUMENTAR ${m.pctMin.toInt()}–${m.pctMax.toInt()}%" to Laranja
    m.meta.contains("limites", true) -> "MANTER · FAIXA MÁXIMA" to Azul
    m.meta.contains("técnica", true) -> "MANTER · TÉCNICA" to Roxo
    else -> "CALIBRAR" to Lima
}

@Composable
private fun InfoTela(vm: TreinoViewModel, voltar: (() -> Unit)?) {
    var aba by rememberSaveable { mutableIntStateOf(0) }
    val atual = vm.estado.microciclo.coerceAtMost(vm.totalMicrociclos)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Topo("Orientações", voltar) }
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Cartao).padding(4.dp)) {
                listOf("Microciclos", "Regras", "Dúvidas").forEachIndexed { n, t ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (aba == n) Lima else Color.Transparent).clickable { aba = n }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(t, color = if (aba == n) SobreAcento else Suave, fontWeight = if (aba == n) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp) }
                }
            }
        }
        when (aba) {
            0 -> {
                item { Text("${vm.plano.treinador} · ${vm.plano.cref}", color = Suave, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp)) }
                items(vm.plano.microciclos) { m ->
                    val estado = if (m.n < atual) 0 else if (m.n == atual) 1 else 2
                    val (rotulo, corR) = rotuloMicro(m)
                    Row(Modifier.fillMaxWidth().alpha(if (estado == 2) 0.55f else 1f).height(IntrinsicSize.Min)) {
                        Column(Modifier.width(28.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.padding(top = 4.dp).size(if (estado == 1) 16.dp else 12.dp).clip(CircleShape)
                                    .background(if (estado == 2) Cartao2 else Lima)
                            )
                            Box(Modifier.weight(1f).width(2.dp).background(Cartao2))
                        }
                        Column(Modifier.weight(1f).padding(bottom = 14.dp)) {
                            Text(if (estado == 1) "MICROCICLO ${m.n} · VOCÊ ESTÁ AQUI" else "MICROCICLO ${m.n}${if (estado == 0) " · FEITO" else ""}", color = if (estado == 1) Lima else Suave, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                            Text(rotulo, color = corR, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(50)).background(corR.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp))
                            Text(m.meta, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                            m.aviso?.let { Text("⚠ $it", color = Lima, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
                        }
                    }
                }
            }
            1 -> {
                item {
                    var aberto by rememberSaveable { mutableIntStateOf(0) }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        REGRAS.forEachIndexed { n, (icone, titulo, regras) ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).clickable { aberto = if (aberto == n) -1 else n }.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(painterResource(icone), null)
                                    Spacer(Modifier.width(10.dp))
                                    Text(titulo, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                    Icon(if (aberto == n) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = Suave)
                                }
                                if (aberto == n) regras.forEach { Text("•  $it", color = Texto.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                                else Text("${regras.size} ${if (regras.size == 1) "regra" else "regras"}", color = Suave, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
            else -> {
                item {
                    var aberto by rememberSaveable { mutableIntStateOf(-1) }
                    val mcAumento = vm.plano.microciclos.filter { it.pctMax > 0 }.map { it.n }
                    val mcFotos = vm.plano.microciclos.filter { it.aviso != null }.map { it.n }
                    fun lista(l: List<Int>) = if (l.size <= 1) l.joinToString() else l.dropLast(1).joinToString(", ") + " e " + l.last()
                    val duvidas = listOf(
                        "Quando aumento a carga?" to "Só nos microciclos de progressão (${lista(mcAumento)}): aumente de 5 a 10% e reduza 2 a 3 repetições. O app sugere o valor em cada série.",
                        "E se eu não aguentar a carga sugerida?" to "Mantenha a anterior. A sugestão é um guia: você escolhe o peso que consegue ou que a máquina permite.",
                        "E quando só mantenho?" to "Mantenha a carga e busque o limite máximo da faixa de repetições ou melhore a técnica.",
                        "Como registro o cardio?" to "No fim do treino, no cartão Cardio, toque em Registrar cardio e informe os minutos. Fora do treino, toque em Registrar cardio na tela inicial (vale para hoje) ou abra o Calendário e escolha o dia. Se não fez, toque em Não fiz cardio neste dia. O cardio não muda a sequência dos treinos.",
                        "Esqueci de registrar um treino. E agora?" to "No Calendário, toque no dia, depois em Registrar treino, escolha a letra, anote as séries e finalize. Ele conta no microciclo atual e fica sem duração.",
                        "Como aviso que não treinei?" to "No Calendário, toque no dia e marque o motivo: descanso, dor, doença ou viagem.",
                        "Como mando o resumo para o Gabriel?" to "No Calendário, em Resumo para o Gabriel, escolha a semana ou o microciclo e envie pelo aplicativo que preferir.",
                        "Como registro as repetições?" to "Toque no número da série (01, 02…), digite quantas repetições fez e toque em Concluir série. Pode ficar em branco: a série é marcada como feita do mesmo jeito. O número pode ser maior ou menor que a faixa do plano.",
                        "Como uso o timer?" to "Toque no botão do relógio, no canto da tela do treino: escolha um tempo pronto, digite outro ou ligue o cronômetro, que conta para cima. Também dá para tocar no tempo do exercício (⏱ 01:00) para iniciar o timer com o descanso do plano. Dá para pausar ou somar 30 segundos.",
                        "O que é falha?" to "Falha técnica: perdeu o padrão de movimento, não insista.",
                        "Quando envio fotos?" to "Ao fim dos microciclos ${lista(mcFotos)}, com o relatório para o Gabriel.",
                        "Quanto de aeróbico?" to "180 min por semana, entre 130 e 140 bpm.",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        duvidas.forEachIndexed { n, (q, a) ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cartao).clickable { aberto = if (aberto == n) -1 else n }.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(q, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Icon(if (aberto == n) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = Suave)
                                }
                                if (aberto == n) Text(a, color = Suave, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VideoModal(ex: Exercicio, comecaNaTecnica: Boolean, fechar: () -> Unit) {
    var idx by remember { mutableIntStateOf(0) }
    val temTecnica = ex.tecnica != null && ex.tecnicaVideos.isNotEmpty()
    var naTecnica by remember { mutableStateOf(comecaNaTecnica && temTecnica) }
    val ids = if (naTecnica) ex.tecnicaVideos else ex.videos
    val titulo = if (naTecnica) "Técnica: ${ex.tecnica}" else ex.nome
    val ctx = LocalContext.current
    Dialog(onDismissRequest = fechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(24.dp), color = Cartao, modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.72f)) {
            Column(Modifier.padding(12.dp)) {
                Text(titulo, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(4.dp))
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
                    key(idx, naTecnica) {
                        AndroidView(factory = { c ->
                            WebView(c).apply {
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webViewClient = WebViewClient()
                                webChromeClient = WebChromeClient()
                                setBackgroundColor(android.graphics.Color.BLACK)
                                // O player exige que o app se identifique (Referer) para liberar a reprodução embutida.
                                loadUrl("https://www.youtube.com/embed/${ids[idx]}?playsinline=1&rel=0&autoplay=1&modestbranding=1", mapOf("Referer" to "https://br.com.tiago.treino"))
                            }
                        }, onRelease = { it.destroy() }, modifier = Modifier.fillMaxSize())
                    }
                }
                if (temTecnica) Row(
                    Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(Cartao2).clickable { naTecnica = !naTecnica; idx = 0 }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Bolt, null, tint = Lima, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (naTecnica) "Voltar ao exercício" else "Ver técnica: ${ex.tecnica}", color = Lima, fontSize = 13.sp)
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = fechar) { Text("Voltar") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${ids[idx]}"))) }) { Text("YouTube") }
                    if (ids.size > 1) TextButton(onClick = { idx = (idx + 1) % ids.size }) { Text("Outro vídeo (${idx + 1}/${ids.size})") }
                }
            }
        }
    }
}
