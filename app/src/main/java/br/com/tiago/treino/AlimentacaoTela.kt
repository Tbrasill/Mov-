package br.com.tiago.treino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal class ControleAlimentar(private val arquivo: ArquivoAlimentar, private val scope: CoroutineScope) {
    var diario by mutableStateOf<DiarioAlimentar?>(null)
        private set
    var erro by mutableStateOf<String?>(null)
    var ocupado by mutableStateOf(false)
    var dia by mutableStateOf(diaIso(System.currentTimeMillis()))

    fun carregar() {
        if (ocupado) return
        ocupado = true
        scope.launch {
            val leitura = withContext(Dispatchers.IO) { runCatching { arquivo.ler() } }
            diario = leitura.getOrNull()
            erro = if (leitura.isFailure) "Não foi possível abrir a alimentação. O arquivo foi preservado." else null
            ocupado = false
        }
    }

    fun salvar(novo: DiarioAlimentar?, concluir: () -> Unit = {}) {
        if (ocupado || (diario == null && novo != null)) return
        ocupado = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { arquivo.salvar(novo) }.isSuccess }
            ocupado = false
            if (ok) {
                diario = novo ?: DiarioAlimentar()
                erro = null
                concluir()
            } else erro = "Não foi possível salvar. Confira o espaço disponível e tente de novo."
        }
    }

    fun escolhaHoje(vm: TreinoViewModel): String? {
        if (vm.estado.treinoDoDia(dia) != null) return null
        return diario?.vinculo(dia, vm.estado, vm.sugerido)
    }
}

@Composable
internal fun lembrarAlimentacao(vm: TreinoViewModel): ControleAlimentar {
    val scope = rememberCoroutineScope()
    val c = remember(vm) { ControleAlimentar(ArquivoAlimentar(vm.arquivos), scope) }
    LaunchedEffect(c) {
        c.carregar()
        while (isActive) {
            c.dia = diaIso(System.currentTimeMillis())
            delay(15000)
        }
    }
    return c
}

private fun TreinoViewModel.rotulo(chave: String) =
    when (chave) {
        TODOS_DIAS -> "Todos os dias"
        REPOUSO -> "Descanso"
        else -> "Treino $chave · " + (treino(chave)?.nome ?: "Ficha")
    }

@Composable
internal fun AtalhosDia(vm: TreinoViewModel, c: ControleAlimentar, ir: (Tela) -> Unit) {
    var escolher by remember { mutableStateOf(false) }
    val emAndamento = vm.estado.atual?.takeIf { diaIso(it.inicio) == c.dia }
    val registrado = vm.estado.sessaoRegistradaNoDia(c.dia)
    val acaoTreino = when {
        emAndamento != null -> "Continuar treino"
        registrado != null -> "Ver treino registrado"
        else -> "Trocar ou marcar descanso"
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        listOf("Treino de hoje", "Alimentação").forEachIndexed { i, nome ->
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp))
                .background(if (i == 0) Cartao else Color(0xFFFFE9DE))
                .clickable {
                    when {
                        i != 0 -> ir(Tela.Alimentacao)
                        emAndamento != null -> ir(Tela.Sessao(emAndamento.letra))
                        registrado != null -> ir(Tela.Detalhe(registrado.id, Tela.Home))
                        else -> escolher = true
                    }
                }.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Image(painterResource(if (i == 0) R.drawable.move_treinos else R.drawable.move_alimentacao), null, Modifier.size(21.dp))
                Text(nome, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(if (i == 0) acaoTreino else "Diário e receitas", fontSize = 13.sp)
            }
        }
    }
    if (escolher) EscolherTreino(vm, c) { escolher = false }
}

@Composable
private fun EscolherTreino(vm: TreinoViewModel, c: ControleAlimentar, fechar: () -> Unit) {
    val dados = c.diario

    AlertDialog(onDismissRequest = fechar, icon = { Image(painterResource(R.drawable.move_treino_trocar_treino), null) }, title = { Text("Treino de hoje") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when {
                dados == null -> Text(c.erro ?: "Carregando…")
                c.escolhaHoje(vm) == null -> Text("O treino em andamento ou já registrado define a dieta de hoje.")
                else -> {
                    Text("A escolha vale só hoje, neste aparelho. A sequência da ficha e as refeições registradas são preservadas.")
                    if (dados.dataEscolha == c.dia) {
                        TextButton(enabled = !c.ocupado, onClick = {
                            c.salvar(dados.removerEscolhaDoDia(c.dia), fechar)
                        }) { Text("Remover escolha de hoje") }
                    }
                    (vm.estado.sequencia + REPOUSO).distinct().forEach { chave ->
                        TextButton(enabled = !c.ocupado, onClick = {
                            c.salvar(dados.copy(dataEscolha = c.dia, escolha = chave)) {
                                fechar()
                            }
                        }) { Text(if (chave == REPOUSO) "Não vou treinar hoje" else vm.rotulo(chave)) }
                    }
                }
            }
            if (dados != null) c.erro?.let { Text(it) }
        }
    }, confirmButton = { TextButton(onClick = fechar) { Text("Fechar") } })
}

private val formato = DecimalFormat("0.###", DecimalFormatSymbols(Locale.forLanguageTag("pt-BR")))
private fun Double.br() = formato.format(this)
private val tinta = Color(0xFF75081B)

@Composable
private fun Bloco(conteudo: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = conteudo)
}

@Composable
private fun Linha(titulo: String, detalhe: String, icone: Int? = null, tocar: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFE9DE))
        .clickable(onClick = tocar).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) {
            Image(painterResource(icone), null)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(titulo, fontWeight = FontWeight.Bold)
            if (detalhe.isNotEmpty()) Text(detalhe, fontSize = 13.sp)
        }
        Text("›", fontSize = 24.sp)
    }
}

@Composable
private fun Totais(itens: List<Ingrediente>) {
    if (itens.isEmpty()) { Text("Sem itens"); return }
    val valores = remember(itens) { calcular(itens) }
    fun numero(i: Int): String {
        val t = valores[i]
        val unidade = when (i) { 0 -> " kcal"; in 1..4 -> " g"; else -> " mg" }
        val v = t.valor ?: return if (t.traco) "traço" else "sem dado"
        return (if (v > 0 && v < 0.01) "<0,01" else v.br()) + unidade + (if (t.traco) " + tr." else "")
    }
    Text("≈ " + numero(0) + if (valores[0].parcial) " *" else "", fontSize = 25.sp, fontWeight = FontWeight.Bold)
    for (inicio in listOf(1, 5)) {
        Text(if (inicio == 1) "Macronutrientes e fibras" else "Micronutrientes", color = tinta, fontWeight = FontWeight.Bold)
        for (i in inicio..(if (inicio == 1) 4 else 10) step 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (j in i..i+1) Column(Modifier.weight(1f)) {
                    Text(nutrientes[j], fontSize = 12.sp)
                    Text(numero(j) + if (valores[j].parcial && (valores[j].valor != null || valores[j].traco)) " *" else "", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    if (valores.any { it.parcial }) Text("* Parcial quando faltam valores. Ausência de dado não equivale a zero.", fontSize = 12.sp)
    if (valores.any { it.traco }) Text("Tr. indica quantidade em traços.", fontSize = 12.sp)
}

private fun List<Porcao>.componentes() = flatMap { it.ingredientes() }
private fun List<Porcao>.resumo() = joinToString("\n") { it.descricao() ?: (it.prato.nome + " · " + it.g.br() + " g") }

@Composable
private fun Campo(valor: String, titulo: String, numero: Boolean = false, editar: (String) -> Unit) {
    OutlinedTextField(valor, { if (it.length <= if (numero) 10 else 400) editar(it) }, Modifier.fillMaxWidth(),
        label = { Text(titulo) }, singleLine = numero,
        keyboardOptions = KeyboardOptions(keyboardType = if (numero) KeyboardType.Decimal else KeyboardType.Text))
}

@Composable
private fun SelecionarItem(catalogo: List<Ingrediente>, receitas: List<Prato>, incluir: (Porcao) -> Unit) {
    var busca by remember { mutableStateOf("") }
    var escolhido by remember { mutableStateOf<Porcao?>(null) }
    var peso by remember { mutableStateOf("") }
    val item = escolhido
    if (item == null) {
        Campo(busca, "Buscar alimento em gramas") { busca = it }
        val termos = busca.buscaAlimento().trim().split(' ')
        var limite by remember(busca) { mutableIntStateOf(10) }
        val resultados = remember(busca, catalogo, receitas) {
            (receitas.asSequence() + catalogo.asSequence().map { it.porcao().prato })
                .filter { p -> termos.all { it in p.nome.buscaAlimento() } }
                .toList()
        }
        if (resultados.isEmpty()) Text("Nenhum resultado. Tente outro nome.")
        if (busca.isNotBlank() && resultados.size > limite) TextButton(onClick = { limite += 20 }) { Text("Mostrar mais resultados") }
        if (busca.isNotBlank() || receitas.isNotEmpty()) resultados.take(limite).forEach { p ->
            if (busca.isNotBlank() || p.passos.isNotEmpty()) {
                TextButton(onClick = {
                    escolhido = p.porcao()
                    peso = escolhido!!.g.br()
                }) { Text(if (p.passos.isEmpty()) p.nome else "Receita · " + p.nome) }
            }
        }
    } else {
        Text(item.prato.nome, fontWeight = FontWeight.Bold)
        Campo(peso, "Quantidade (g)", true) { peso = it }
        val g = peso.pesoValido()
        Row {
            Button(enabled = g != null, onClick = {
                incluir(item.copy(g = g!!))
                escolhido = null
                busca = ""
            }) { Text("Adicionar") }
            TextButton(onClick = { escolhido = null }) { Text("Voltar") }
        }
    }
}

@Composable
private fun EditarItens(itens: List<Porcao>, mudar: (List<Porcao>) -> Unit) {
    var editar by remember { mutableIntStateOf(-1) }
    var peso by remember { mutableStateOf("") }
    itens.getOrNull(editar)?.let { atual ->
        AlertDialog(onDismissRequest = { editar = -1 }, title = { Text(atual.prato.nome) },
            text = { Campo(peso, "Quantidade (g)", true) { peso = it } },
            confirmButton = { TextButton(enabled = peso.pesoValido() != null, onClick = {
                mudar(itens.toMutableList().apply { set(editar, atual.copy(g = peso.pesoValido()!!)) })
                editar = -1
            }) { Text("Aplicar") } },
            dismissButton = { TextButton(onClick = { editar = -1 }) { Text("Cancelar") } })
    }
    itens.forEachIndexed { i, item ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.descricao() ?: (item.prato.nome + " · " + item.g.br() + " g"), Modifier.weight(1f))
            if (item.origem.isEmpty()) IconButton(onClick = { editar = i; peso = item.g.br() }) {
                Image(painterResource(R.drawable.move_alimentacao_balanca_de_cozinha), "Alterar peso")
            }
            TextButton(onClick = { mudar(itens.filterIndexed { j, _ -> j != i }) }) { Text("Remover") }
        }
    }
}

private val iconesRefeicao = horarios.zip(listOf(
    R.drawable.move_alimentacao_cafe_da_manha, R.drawable.move_alimentacao_lanche_da_manha,
    R.drawable.move_alimentacao_almoco, R.drawable.move_alimentacao_lanche_da_tarde,
    R.drawable.move_alimentacao_jantar, R.drawable.move_alimentacao_ceia,
)).toMap()

@Composable
private fun LegendaComida(icone: Int, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(icone), null, Modifier.size(20.dp))
        Text(texto, fontWeight = FontWeight.Bold)
    }
}

private enum class PaginaComida(val titulo: String) {
    HOJE("Alimentação"), GUIA("Guia alimentar"), RECEITAS("Receitas"), COMPRAS("Compras"),
    PLANOS("Meus planos"), PLANO("Editar plano"), EDITAR("Planejar refeição"),
    PREVISAO("Dieta prevista"), CONSULTAR("Refeição prevista"), DIARIO("Refeições de hoje"),
    COMER("Registrar refeição"), RECEITA("Minha receita"), PREPARO("Preparo"), USAR("Usar no plano"),
    PRIVACIDADE("Dados e fontes"), NOTAS("Suplementação e medicação"),
}

@Composable
internal fun AlimentacaoTela(vm: TreinoViewModel, c: ControleAlimentar, sair: () -> Unit) {
    val contexto = LocalContext.current
    val dados = c.diario
    var base by remember { mutableStateOf<List<Ingrediente>?>(null) }
    var falha by remember { mutableStateOf(false) }
    LaunchedEffect(contexto) {
        base = withContext(Dispatchers.IO) {
            runCatching { contexto.assets.open("taco.tsv").bufferedReader().useLines { linhas ->
                linhas.map { Ingrediente.taco(it) }.toList()
            } }.getOrNull()
        }
        falha = base == null
    }
    val alimentos = base
    if (dados == null || alimentos == null) {
        var confirmar by remember { mutableStateOf(false) }
        if (confirmar) AlertDialog(onDismissRequest = { confirmar = false },
            title = { Text("Apagar o diário e os planos locais?") },
            text = { Text("Inclui receitas, compras e histórico. O plano da conta e o cache do Firebase permanecem. A ação não pode ser desfeita.") },
            confirmButton = { TextButton(onClick = { confirmar = false; c.salvar(null, sair) }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } })
        Column {
            Topo("Alimentação", sair)
            if (falha) {
                Text("Catálogo indisponível. Reabra a tela.")
                c.erro?.let { Text(it, color = tinta) }
            }
            else if (c.erro != null) {
                Text(c.erro.orEmpty())
                Button(onClick = { c.carregar() }) { Text("Tentar de novo") }
            } else CircularProgressIndicator()
            if (!c.ocupado && (falha || c.erro != null)) {
                TextButton(onClick = { confirmar = true }) { Text("Excluir alimentação deste aparelho") }
            }
        }
        return
    }
    key(c.dia, vm.arquivos) { PainelComida(vm, c, dados, alimentos, sair) }
}

@Composable
private fun PainelComida(vm: TreinoViewModel, c: ControleAlimentar, d: DiarioAlimentar, base: List<Ingrediente>, sair: () -> Unit) {
    val dia = c.dia
    val atual = d.vinculo(dia, vm.estado, vm.sugerido)
    var remoto by remember { mutableStateOf<Pair<PlanoDiario, Boolean>?>(null) }
    var tentando by remember { mutableStateOf(true) }
    LaunchedEffect(tentando) {
        if (tentando) {
            remoto = try { withTimeoutOrNull(12000) { vm.planoDiario() } ?: remoto }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
            tentando = false
        }
    }
    val geral = remoto?.first
    val padrao = remember(geral) { geral?.cardapio().orEmpty() }
    val usaGeral = geral != null && atual !in d.planos
    val previsto = d.planos[atual] ?: padrao
    val feito = d.consumo[dia].orEmpty()
    val chaves = (vm.estado.sequencia + REPOUSO + atual + d.planos.keys).distinct()
    var tela by remember { mutableStateOf(PaginaComida.HOJE) }
    var plano by remember { mutableStateOf(atual) }
    var hora by remember { mutableStateOf("") }
    var indice by remember { mutableIntStateOf(-1) }
    var treino by remember { mutableStateOf(false) }
    var apagar by remember { mutableStateOf(false) }
    val cardapio = if (plano == TODOS_DIAS) padrao else d.planos[plano].orEmpty()
    var ajuste by remember { mutableStateOf<String?>(null) }
    fun horario(h: String) = d.horas[h] ?: geral?.refeicoes?.find { horarios[it.faixa] == h }?.hora.orEmpty()
    val receita = d.receitas.getOrNull(indice)
    val abas = PaginaComida.entries.take(4)
    val aba = when (tela) {
        PaginaComida.PREVISAO, PaginaComida.CONSULTAR, PaginaComida.NOTAS -> PaginaComida.GUIA
        PaginaComida.RECEITA, PaginaComida.PREPARO, PaginaComida.USAR -> PaginaComida.RECEITAS
        PaginaComida.COMPRAS -> tela
        else -> PaginaComida.HOJE
    }
    fun voltar() {
        if (c.ocupado) return
        tela = when (tela) {
            PaginaComida.HOJE -> return sair()
            PaginaComida.CONSULTAR -> PaginaComida.PREVISAO
            PaginaComida.EDITAR -> PaginaComida.PLANO
            PaginaComida.PLANO -> PaginaComida.PLANOS
            PaginaComida.COMER -> PaginaComida.DIARIO
            PaginaComida.PREPARO, PaginaComida.RECEITA -> PaginaComida.RECEITAS
            PaginaComida.USAR -> PaginaComida.PREPARO
            PaginaComida.PREVISAO, PaginaComida.NOTAS -> PaginaComida.GUIA
            else -> PaginaComida.HOJE
        }
    }
    fun atualizarPlano(itens: List<Porcao>, momento: String, fim: PaginaComida) {
        val novo = cardapio.alterar(momento, itens)
        c.salvar(d.copy(planos = if (novo.isEmpty()) d.planos - plano else d.planos + (plano to novo))) { tela = fim }
    }
    BackHandler { voltar() }
    ajuste?.let { h ->
        val ctx = LocalContext.current
        DisposableEffect(h) {
            val (hh, mm) = horario(h).split(":").map { it.toInt() }
            val dialogo = android.app.TimePickerDialog(ctx, { _, horas, minutos ->
                c.salvar(d.copy(horas = d.horas + (h to String.format(Locale.ROOT, "%02d:%02d", horas, minutos))))
            }, hh, mm, true)
            dialogo.setOnDismissListener { ajuste = null }
            dialogo.show()
            onDispose { dialogo.dismiss() }
        }
    }
    if (treino) EscolherTreino(vm, c) { treino = false }
    if (apagar) AlertDialog(onDismissRequest = { apagar = false },
        title = { Text("Apagar os dados locais?") },
        text = { Text("Remove receitas, planos locais, compras e registros deste aparelho. O plano da conta e o cache do Firebase permanecem. A ação não pode ser desfeita.") },
        confirmButton = { TextButton(onClick = {
            apagar = false
            c.salvar(null) { tela = PaginaComida.HOJE; indice = -1; plano = vm.sugerido; hora = "" }
        }) { Text("Apagar") } },
        dismissButton = { TextButton(onClick = { apagar = false }) { Text("Cancelar") } })
    Column(Modifier.fillMaxSize()) {
        Topo(tela.titulo, ::voltar)
        if (c.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
        c.erro?.let { Text(it, Modifier.padding(12.dp), color = tinta) }
        key(tela, plano.takeIf { tela != PaginaComida.USAR }, hora) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (tela == PaginaComida.HOJE || tela == PaginaComida.GUIA) {
                    if (tentando) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if (geral == null || remoto?.second == true) {
                        TextButton(onClick = { tentando = true }) {
                            Text(if (geral == null) "Plano da conta indisponível · Tentar novamente" else "Plano em cache · Atualizar")
                        }
                    }
                }
                when (tela) {
                    PaginaComida.HOJE -> {
                        Linha(vm.rotulo(atual), if (usaGeral) "Plano diário · Treino e descanso" else "Dieta de hoje · Treino e descanso") { treino = true }
                        if (usaGeral) {
                            Linha(geral.titulo, "Previsto · ${geral.kcal} kcal · Água ${(geral.aguaMl / 1000.0).br()} L", R.drawable.move_alimentacao_guia_alimentar) {
                                tela = PaginaComida.GUIA
                            }
                        }
                        Bloco {
                            Text("Consumido hoje", fontWeight = FontWeight.Bold)
                            if (feito.isEmpty()) Text("Nenhuma refeição registrada.")
                            else Totais(feito.values.flatten().componentes())
                        }
                        val total = (previsto.keys + feito.keys).size
                        val resumo = when {
                            total == 0 -> "Registrar uma refeição avulsa"
                            total == 1 -> if (feito.isEmpty()) "1 refeição pendente" else "1 refeição registrada"
                            else -> "${feito.size} de $total refeições registradas"
                        }
                        Linha("Ver refeições", resumo, R.drawable.move_alimentacao_garfo_e_faca) { tela = PaginaComida.DIARIO }
                        if (previsto.isEmpty() && !tentando) Text("Monte seu plano para este dia ou registre uma refeição avulsa.")
                        Linha("Meus planos", "Montar ou editar por treino e descanso") { tela = PaginaComida.PLANOS }
                        Text("O plano da conta vem do Firebase. O diário, as receitas e os ajustes ficam neste aparelho.", fontSize = 12.sp)
                        TextButton(onClick = { tela = PaginaComida.PRIVACIDADE }) { Text("Dados, exclusão e fonte nutricional") }
                    }
                    PaginaComida.GUIA, PaginaComida.PLANOS -> {
                        val consulta = tela == PaginaComida.GUIA
                        if (!consulta) Text("Um plano específico substitui o plano diário inteiro nos dias vinculados. Ao remover a última refeição, volta a valer o plano diário.")
                        if (consulta && geral != null) {
                            Bloco {
                                Linha(geral.titulo, "Todos os dias · ${geral.refeicoes.size} refeições · Água ${(geral.aguaMl / 1000.0).br()} L") {
                                    plano = TODOS_DIAS
                                    tela = PaginaComida.PREVISAO
                                }
                                Text("Valores informados no plano")
                                Totais(padrao.values.flatten().componentes())
                                geral.refeicoes.forEachIndexed { i, r ->
                                    val percentual = if (geral.kcal > 0) String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", r.macros[0] * 100.0 / geral.kcal) else "—"
                                    val h = horarios[r.faixa]
                                    Linha("${i+1} · ${horario(h)} · $h", "${r.macros[0]} kcal · $percentual", iconesRefeicao[h]) {
                                        plano = TODOS_DIAS
                                        hora = h
                                        tela = PaginaComida.CONSULTAR
                                    }
                                }
                            }
                            if (geral.temNotas) Linha("Suplementação e medicação", "Consultar online") { tela = PaginaComida.NOTAS }
                        }
                        if (consulta && d.planos.isEmpty() && geral == null && !tentando) Text("Sem planos locais. Use Hoje → Meus planos.")
                        for (k in chaves) {
                            val lista = d.planos[k].orEmpty()
                            if (consulta && lista.isEmpty()) continue
                            Bloco {
                                val detalhe = when (lista.size) {
                                    0 -> "Criar plano"
                                    1 -> "1 refeição"
                                    else -> "${lista.size} refeições"
                                }
                                Linha(vm.rotulo(k), detalhe) {
                                    plano = k
                                    tela = if (consulta) PaginaComida.PREVISAO else PaginaComida.PLANO
                                }
                                if (consulta) Totais(lista.values.flatten().componentes())
                            }
                        }
                    }
                    PaginaComida.DIARIO, PaginaComida.PREVISAO, PaginaComida.PLANO -> {
                        val hoje = tela == PaginaComida.DIARIO
                        val consulta = tela == PaginaComida.PREVISAO
                        Text(vm.rotulo(if (hoje) atual else plano), fontWeight = FontWeight.Bold)
                        if (hoje && tentando && atual !in d.planos) Text("Buscando o plano da conta…", fontSize = 13.sp)
                        if (hoje && feito.isNotEmpty()) Text("As refeições registradas mantêm os itens originais mesmo se o treino mudar.", fontSize = 13.sp)
                        for (h in horarios) {
                            val lista = if (hoje) feito[h] ?: previsto[h] else cardapio[h]
                            if (consulta && lista == null) continue
                            val exibeHora = ((hoje && usaGeral) || (consulta && plano == TODOS_DIAS)) && horario(h).isNotBlank()
                            val rotulo = (if (hoje && h in feito) "✓ " else "") + (if (exibeHora) horario(h) + " · " else "") + h
                            Linha(rotulo, lista?.resumo() ?: "Adicionar itens", iconesRefeicao[h]) {
                                hora = h
                                if (hoje) plano = if (usaGeral) TODOS_DIAS else atual
                                tela = when {
                                    hoje -> PaginaComida.COMER
                                    consulta -> PaginaComida.CONSULTAR
                                    else -> PaginaComida.EDITAR
                                }
                            }
                            if (exibeHora && hoje) TextButton(onClick = { ajuste = h }) { Text("Ajustar horário") }
                        }
                    }
                    PaginaComida.CONSULTAR -> {
                        val itens = cardapio[hora].orEmpty()
                        Text(hora, fontWeight = FontWeight.Bold)
                        itens.forEach { p ->
                            Bloco {
                                Text(p.descricao() ?: "${p.prato.nome} · ${p.g.br()} g")
                                if (p.prato.passos.isNotEmpty()) p.ingredientes().forEach { Text("${it.nome} · ${it.g.br()} g") }
                                Totais(p.ingredientes())
                            }
                        }
                        if (itens.size > 1) Bloco { Text("Total da refeição"); Totais(itens.componentes()) }
                    }
                    PaginaComida.COMER, PaginaComida.EDITAR -> {
                        val registrar = tela == PaginaComida.COMER
                        // Uma resposta tardia do Firebase nunca deve substituir uma edição em andamento.
                        var itens by remember {
                            mutableStateOf(if (registrar) feito[hora] ?: previsto[hora].orEmpty() else cardapio[hora].orEmpty())
                        }
                        LegendaComida(iconesRefeicao.getValue(hora), hora)
                        if (registrar && itens.isEmpty()) {
                            if (tentando && atual !in d.planos) Text("Buscando o plano da conta…", fontSize = 13.sp)
                            previsto[hora]?.let { planejado ->
                                TextButton(onClick = { itens = planejado }) { Text("Usar refeição prevista") }
                            }
                        }
                        Bloco {
                            EditarItens(itens) { itens = it }
                            if (registrar && itens.isNotEmpty()) {
                                TextButton(onClick = { itens = emptyList() }) {
                                    LegendaComida(R.drawable.move_alimentacao_substituir_alimento, "Comi diferente")
                                }
                            }
                            SelecionarItem(base, d.receitas) { itens = itens + it }
                        }
                        if (itens.isNotEmpty()) Bloco { Totais(itens.componentes()) }
                        Button(enabled = !c.ocupado && itens.isNotEmpty(), onClick = {
                            if (registrar) c.salvar(d.registrar(dia, hora, itens)) { tela = PaginaComida.DIARIO }
                            else atualizarPlano(itens, hora, PaginaComida.PLANO)
                        }) { LegendaComida(if (registrar) R.drawable.move_alimentacao_registrar_consumo else R.drawable.move_alimentacao_guia_alimentar,
                            if (!registrar) "Salvar no plano" else if (hora in feito) "Atualizar registro" else "Marcar como consumido") }
                        if (hora in (if (registrar) feito else cardapio)) TextButton(onClick = {
                            if (registrar) c.salvar(d.registrar(dia, hora, emptyList())) { tela = PaginaComida.DIARIO }
                            else atualizarPlano(emptyList(), hora, PaginaComida.PLANO)
                        }) { Text(if (registrar) "Desfazer registro" else "Remover refeição do plano") }
                    }
                    PaginaComida.RECEITAS -> {
                        Button(onClick = { indice = -1; tela = PaginaComida.RECEITA }) { Text("Nova receita") }
                        d.receitas.forEachIndexed { i, r ->
                            Linha(r.nome, "${r.porcoes} porções · ${r.porcao().g.br()} g cada") { indice = i; tela = PaginaComida.PREPARO }
                        }
                    }
                    PaginaComida.RECEITA -> EditorReceita(base, receita) { r ->
                        val lista = d.receitas.toMutableList()
                        if (indice < 0) lista.add(r) else lista[indice] = r
                        c.salvar(d.copy(receitas = lista)) { indice = if (indice < 0) lista.lastIndex else indice; tela = PaginaComida.PREPARO }
                    }
                    PaginaComida.PREPARO -> if (receita != null) {
                        Text(receita.nome, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Bloco {
                            LegendaComida(R.drawable.move_alimentacao_ingredientes, "Ingredientes")
                            receita.itens.forEach { Text("${it.nome} · ${it.g.br()} g") }
                            LegendaComida(R.drawable.move_alimentacao_modo_de_preparo, "Modo de preparo")
                            receita.passos.forEachIndexed { i, s -> Text("${i+1}. $s") }
                        }
                        Button(onClick = { plano = atual; tela = PaginaComida.USAR }) { Text("Usar no plano") }
                        TextButton(onClick = { tela = PaginaComida.RECEITA }) { Text("Editar receita") }
                        ResumoReceita(receita)
                    }
                    PaginaComida.USAR -> if (receita != null) {
                        Text(receita.nome)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            chaves.forEach { k -> FilterChip(plano == k, { plano = k }, { Text(vm.rotulo(k)) }) }
                        }
                        var peso by remember { mutableStateOf(receita.porcao().g.br()) }
                        Campo(peso, "Quantidade (g)", true) { peso = it }
                        val g = peso.pesoValido()
                        if (g != null) {
                            Bloco { Totais(Porcao(receita, g).ingredientes()) }
                            Text("Adicionar a uma refeição de ${vm.rotulo(plano)}")
                            horarios.forEach { h -> Linha(h, cardapio[h]?.resumo().orEmpty()) {
                                atualizarPlano(cardapio[h].orEmpty() + Porcao(receita, g), h, PaginaComida.PLANO)
                            } }
                        }
                    }
                    PaginaComida.COMPRAS -> {
                        Text("Ingredientes das refeições pendentes de hoje · Peso comestível")
                        val compras = if (usaGeral) geral.compras(feito).map { it to it }
                            else d.compras(dia, atual).toSortedMap().map { (nome, g) -> "$nome:${g.br()}" to "$nome · ${g.br()} g" }
                        if (compras.isEmpty()) Text("Sem ingredientes pendentes.")
                        val marcados = if (d.dataCompra == dia) d.comprados else emptySet()
                        compras.forEach { (chave, descricao) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(chave in marcados, { sim ->
                                    c.salvar(d.copy(dataCompra = dia, comprados = if (sim) marcados + chave else marcados - chave))
                                }, enabled = !c.ocupado)
                                Text(descricao, Modifier.weight(1f))
                            }
                        }
                    }
                    PaginaComida.NOTAS -> {
                        Text("Transcrição fornecida pelo titular, sem avaliação ou alteração da prescrição. Não gera lembretes ou registros automáticos.")
                        var notas by remember { mutableStateOf<List<String>?>(null) }
                        LaunchedEffect(vm) {
                            notas = try { withTimeoutOrNull(12000) { vm.notasPessoais() }.orEmpty() }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { emptyList() }
                        }
                        when {
                            notas == null -> CircularProgressIndicator()
                            notas.isNullOrEmpty() -> Text("Não foi possível confirmar as anotações. Confira a conexão e reabra a tela.")
                            else -> notas.orEmpty().forEach { Bloco { Text(it) } }
                        }
                    }
                    PaginaComida.PRIVACIDADE -> {
                        Text("O plano pessoal e as anotações vêm da conta no Firebase, com acesso administrativo e possível cache no aparelho. A exclusão local não remove esse plano nem o cache. Para excluir o plano remoto, solicite ao administrador do projeto.")
                        Text("Receitas, compras, consumo, horários ajustados e planos criados aqui ficam somente neste aparelho, por conta. Sair mantém os arquivos. Limpar os dados ou desinstalar apaga os registros locais.")
                        Text("Fonte · NEPA/UNICAMP. Tabela brasileira de composição de alimentos – TACO. 4ª edição revisada e ampliada. Campinas, 2011.")
                        Text("Estimativas por peso comestível. Escolha o alimento cru ou preparado conforme a pesagem. O rendimento não corrige perdas de nutrientes no cozimento. O Movê não prescreve dietas.")
                        TextButton(onClick = { apagar = true }) { Text("Apagar diário e planos locais") }
                    }
                }
            }
        }
        Surface(shape = RoundedCornerShape(22.dp), color = Cartao, modifier = Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                abas.forEach { destino ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                        .background(if (aba == destino) Color(0xFFFFE9DE) else Color.Transparent)
                        .clickable(enabled = !c.ocupado) { tela = destino }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val icone = when (destino) {
                            PaginaComida.HOJE -> R.drawable.move_alimentacao_diario_alimentar
                            PaginaComida.GUIA -> R.drawable.move_alimentacao_guia_alimentar
                            PaginaComida.RECEITAS -> R.drawable.move_alimentacao_receitas
                            else -> R.drawable.move_alimentacao_lista_de_compras
                        }
                        Image(painterResource(icone), null, Modifier.size(22.dp))
                        Text(when (destino) {
                            PaginaComida.HOJE -> "Hoje"
                            PaginaComida.GUIA -> "Guia"
                            else -> destino.titulo
                        }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (aba == destino) tinta else Texto)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResumoReceita(r: Prato) {
    var modo by remember { mutableIntStateOf(0) }
    Bloco {
        LegendaComida(R.drawable.move_alimentacao_porcao, "${r.rendimento.br()} g · ${r.porcoes} porções de ${r.porcao().g.br()} g")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Porção", "Inteira", "100 g").forEachIndexed { i, s ->
                FilterChip(modo == i, { modo = i }, { Text(s) })
            }
        }
        Totais(when (modo) { 0 -> r.porcao().ingredientes(); 1 -> r.itens; else -> Porcao(r, 100.0).ingredientes() })
    }
}

@Composable
private fun EditorReceita(base: List<Ingrediente>, r: Prato?, salvar: (Prato) -> Unit) {
    var nome by remember { mutableStateOf(r?.nome.orEmpty()) }
    var itens by remember { mutableStateOf(r?.itens?.map { it.porcao() }.orEmpty()) }
    var peso by remember { mutableStateOf(r?.rendimento?.br().orEmpty()) }
    var porcoes by remember { mutableStateOf(r?.porcoes?.toString() ?: "1") }
    var passos by remember { mutableStateOf(r?.passos ?: listOf("")) }
    Campo(nome, "Nome da receita") { nome = it }
    Bloco {
        EditarItens(itens) { itens = it }
        SelecionarItem(base, emptyList()) { itens = itens + it }
    }
    Text("Ingredientes · ${itens.sumOf { it.g }.br()} g")
    Campo(peso, "Peso final pronto (g)", true) { peso = it }
    Campo(porcoes, "Número de porções", true) { porcoes = it }
    val g = peso.pesoValido()
    val n = porcoes.toIntOrNull()
    val valido = itens.isNotEmpty() && g != null && n != null && n in 1..1000 && g / n >= 0.01
    if (valido) ResumoReceita(Prato("Prévia", itens.componentes(), g!!, porcoes = n!!))
    Text("Modo de preparo", fontWeight = FontWeight.Bold)
    passos.forEachIndexed { i, s ->
        Campo(s, "Passo ${i+1}") { texto -> passos = passos.toMutableList().apply { set(i, texto) } }
    }
    TextButton(onClick = { passos = passos + "" }) { Text("+ Passo") }
    Text("Alterações não modificam planos ou registros anteriores.", fontSize = 12.sp)
    Button(enabled = valido && nome.isNotBlank() && passos.any { it.isNotBlank() }, onClick = {
        salvar(Prato(nome.trim(), itens.componentes(), g!!, passos.filter { it.isNotBlank() }, n!!))
    }) { Text("Salvar receita") }
}
