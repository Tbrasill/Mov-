package br.com.tiago.treino

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Pessego = Color(0xFFFFE9DE)
private val LaranjaTexto = Color(0xFFA8430A)

@Composable
private fun Etiqueta(texto: String, fundo: Color = Cartao, corTexto: Color = Texto, borda: Color = Cartao2) {
    Text(
        texto, color = corTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(fundo).border(1.dp, borda, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Etiquetas(ex: Exercicio, categoria: Color?) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (categoria != null) {
            if (ex.grupo.isNotBlank()) Etiqueta(ex.grupo, categoria, Color.White, categoria)
        }
        if (ex.series.isNotEmpty()) Etiqueta(if (ex.series.size == 1) "1 série" else "${ex.series.size} séries")
        faixaReps(ex.series)?.let { Etiqueta(it) }
        ex.tempo?.let { Etiqueta(it) }
        if (categoria != null) ex.tecnica?.let { Etiqueta("⚡ $it", Pessego, Texto, Lima) }
    }
}

/** Exercício fechado: ordem ou ✓, nome e etiquetas. */
@Composable
internal fun LinhaSessao(ex: Exercicio, ordem: Int, feitas: Int, total: Int, cor: Color, abrir: () -> Unit) {
    val pronto = feitas == total
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir exercício", onClick = abrir).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (pronto) cor else Color.Transparent)
                .border(1.5.dp, if (pronto) cor else if (feitas > 0) Lima else Cartao2, CircleShape)
                .semantics { contentDescription = if (pronto) "Concluído" else if (feitas > 0) "Em andamento" else "Não iniciado" },
            contentAlignment = Alignment.Center,
        ) {
            if (pronto) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
            else Text("$ordem", color = if (feitas > 0) Lima else Suave, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ex.nome, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(5.dp))
            Etiquetas(ex, cor)
        }
        Icon(Icons.Default.KeyboardArrowDown, null, tint = Suave)
    }
}

/** Parte digitada guardada como "peso|reps;peso|reps", para sobreviver à recriação da tela. */
private fun lerPartes(texto: String) = if (texto.isEmpty()) emptyList() else texto.split(';').map { Parte(it.substringBefore('|'), it.substringAfter('|')) }
private fun escreverPartes(partes: List<Parte>) = partes.joinToString(";") { "${it.kg}|${it.reps}" }

private fun soDigitos(v: String) = v.filter { it.isDigit() }.take(3)

@Composable
private fun CampoSerie(valor: String, dica: String?, rotulo: String, decimal: Boolean, modifier: Modifier, mudar: (String) -> Unit) {
    val unidade = if (decimal) "kg" else "reps"
    val toques = remember { MutableInteractionSource() }
    val focado by toques.collectIsFocusedAsState()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // BasicTextField: o respiro interno do campo do Material quebrava "22,5" nas linhas de drop.
        BasicTextField(
            value = if (decimal) kgBr(valor) else valor,
            onValueChange = { mudar(if (decimal) limpaCarga(it) else soDigitos(it)) },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, textAlign = TextAlign.Center, color = Texto),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            interactionSource = toques,
            modifier = Modifier.weight(1f).semantics { contentDescription = rotulo },
            decorationBox = { campo ->
                Box(
                    Modifier.fillMaxWidth().height(48.dp).border(if (focado) 2.dp else 1.dp, if (focado) Lima else Suave, RoundedCornerShape(12.dp)).padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (valor.isEmpty()) Text(dica?.let { if (decimal) kgBr(it) else it }.orEmpty(), color = Suave, fontSize = 16.sp, maxLines = 1)
                    campo()
                }
            },
        )
        Spacer(Modifier.width(4.dp))
        Text(unidade, color = Suave, fontSize = 12.sp)
    }
}

/** Drops, pausas e blocos: cresce para baixo, uma linha por parte. */
@Composable
private fun CamposDePartes(tecnica: Tecnica, partes: List<Parte>, anteriores: List<Parte>, mudar: (List<Parte>) -> Unit, remover: (Int) -> Unit) {
    partes.forEachIndexed { n, p ->
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val nome = "${tecnica.parte} ${if (tecnica == Tecnica.DROP) n + 1 else n + 2}"
            Text(nome, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Suave, modifier = Modifier.width(48.dp))
            if (tecnica == Tecnica.DROP) CampoSerie(p.kg, anteriores.getOrNull(n)?.kg, "Peso: $nome", true, Modifier.weight(1f)) { v -> mudar(partes.mapIndexed { i, a -> if (i == n) a.copy(kg = v) else a }) }
            CampoSerie(p.reps, anteriores.getOrNull(n)?.reps, "Repetições: $nome", false, Modifier.weight(1f)) { v -> mudar(partes.mapIndexed { i, a -> if (i == n) a.copy(reps = v) else a }) }
            IconButton(onClick = { remover(n) }, modifier = Modifier.width(32.dp)) { Icon(Icons.Default.Close, "Remover $nome", tint = Suave) }
        }
    }
    TextButton(onClick = { mudar(partes + Parte()) }) { Text(tecnica.adicionar, color = LaranjaTexto, fontWeight = FontWeight.Bold) }
}

@Composable
private fun TituloTecnica(tecnica: Tecnica) {
    Text("⚡ ${tecnica.titulo} · ${tecnica.orientacao}", color = LaranjaTexto, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
}

/** Uma cápsula por série: o que foi feito hoje ou, se pendente, o da última vez com a marcação deixada. */
@Composable
private fun Capsula(numero: Int, feita: Boolean, atual: Boolean, kg: String?, reps: String?, meta: String, marca: String?, extras: Int, tecnica: Boolean, carga: Boolean, cor: Color, modifier: Modifier, tocar: () -> Unit) {
    val selo = seloMarca(marca)
    // Marca, número e unidade com tamanhos diferentes para "=1ª 32,5kg" caber numa cápsula estreita.
    val principal = buildAnnotatedString {
        if (selo.isNotEmpty()) withStyle(SpanStyle(fontSize = 11.sp, color = LaranjaTexto)) { append("$selo ") }
        if (!carga) append(reps ?: meta) else {
            append(kg?.let(::kgBr) ?: "—")
            withStyle(SpanStyle(fontSize = 10.sp, color = Suave)) { append("kg") }
        }
    }
    val segunda = if (!carga) "reps" else reps?.let { "$it reps" } ?: meta
    // Os selos ficam na borda de cima, fora da área do texto.
    Box(modifier) {
        Column(
            Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(22.dp)).background(if (feita) Pessego else Cartao)
                .then(if (atual) Modifier.border(BorderStroke(1.5.dp, Lima), RoundedCornerShape(22.dp)) else Modifier)
                .clickable(onClickLabel = if (feita) "Corrigir série $numero" else "Escolher série $numero", onClick = tocar).padding(start = 2.dp, end = 2.dp, top = 11.dp, bottom = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(principal, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
            Text(segunda, color = Suave, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(17.dp).clip(CircleShape).background(if (feita) cor else Cartao2)
                .semantics { contentDescription = if (feita) "Série $numero feita" else "Série $numero" },
            contentAlignment = Alignment.Center,
        ) {
            if (feita) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
            else Text("$numero", fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, color = Suave)
        }
        if (tecnica) Text(
            if (extras > 0) "⚡+$extras" else "⚡", fontSize = 9.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, color = LaranjaTexto,
            modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(50)).background(Pessego).border(1.dp, Lima, RoundedCornerShape(50)).padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun BotaoMarca(texto: String, descricao: String, ativo: Boolean, tocar: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(onClick = tocar).semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(if (ativo) Texto else Cartao), contentAlignment = Alignment.Center) {
            Text(texto, color = if (ativo) Color.White else Texto, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

/** Exercício aberto: vídeo, técnica, cápsulas e o registro de uma série por vez. */
@Composable
internal fun ExercicioSessao(
    vm: TreinoViewModel, ex: Exercicio, sessao: Sessao, cor: Color,
    abrirVideo: (Exercicio, Boolean) -> Unit, evolucao: (String) -> Unit, recolher: () -> Unit,
) {
    var escolhida by rememberSaveable(sessao.id, ex.nome) { mutableStateOf(-1) }
    var ultima by rememberSaveable(sessao.id, ex.nome) { mutableStateOf(-1) }
    var escolhendoIgual by rememberSaveable(sessao.id, ex.nome) { mutableStateOf(false) }
    var editando by rememberSaveable(sessao.id, ex.nome) { mutableStateOf(-1) }
    fun feita(i: Int) = chave(ex, i) in sessao.feitos
    fun hoje(i: Int) = if (feita(i)) sessao.cargas[chave(ex, i)] else null
    val anteriores = ex.series.indices.map { vm.anterior(ex, it) }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(20.dp)).background(Fundo).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable(enabled = ex.videos.isNotEmpty(), onClickLabel = "Ver vídeo") { abrirVideo(ex, false) }) {
                Miniatura(ex.videos.firstOrNull(), 48)
                if (ex.videos.isNotEmpty()) Box(Modifier.align(Alignment.Center).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, "Vídeo", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(ex.nome, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f).clickable(onClickLabel = "Recolher exercício", onClick = recolher))
            ex.descanso.takeIf { it != "00:00" }?.let { d ->
                Box(
                    Modifier.heightIn(min = 48.dp).clickable(onClickLabel = "Iniciar descanso") { Cronometro.regressivo(descansoSegundos(d)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(Modifier.clip(RoundedCornerShape(50)).border(1.dp, Lima, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.move_treino_intervalo), "Intervalo", Modifier.size(14.dp), tint = Lima)
                        Spacer(Modifier.width(4.dp))
                        Text(d, color = LaranjaTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            IconButton(onClick = recolher, modifier = Modifier.width(32.dp)) { Icon(Icons.Default.KeyboardArrowUp, "Recolher", tint = Suave) }
        }
        Spacer(Modifier.height(8.dp))
        Etiquetas(ex, null)
        ex.tecnica?.let { t ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Pessego).border(1.dp, Lima, RoundedCornerShape(12.dp))
                    .clickable(enabled = ex.tecnicaVideos.isNotEmpty()) { abrirVideo(ex, true) }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⚡ Técnica: $t", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (ex.tecnicaVideos.isNotEmpty()) Text("▶ ver vídeo", color = LaranjaTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        ex.notas.forEach { Text(it, color = Suave, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
        if (ex.carga) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { MaquinaLinha(vm, ex, true) }
            TextButton(onClick = { evolucao(ex.nome) }) {
                Icon(painterResource(R.drawable.move_evolucao), null, tint = Suave, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Evolução", color = Suave, fontSize = 12.sp)
            }
        }

        if (ex.series.isEmpty()) {
            val k = chave(ex, 0)
            val pronto = k in sessao.feitos
            Button(onClick = { vm.alternarFeito(k) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = ButtonDefaults.buttonColors(containerColor = if (pronto) cor else Lima)) {
                Text(if (pronto) "✓ Feito" else "Marcar como feito", color = Color.White, fontWeight = FontWeight.Bold)
            }
            return@Column
        }

        val j = escolhida.takeIf { it in ex.series.indices && !feita(it) } ?: ex.series.indices.firstOrNull { !feita(it) } ?: -1
        val cabem = ex.series.size <= 4
        Row(
            (if (cabem) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState())).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            ex.series.forEachIndexed { i, meta ->
                val k = chave(ex, i)
                val a = anteriores[i]
                val pronta = feita(i)
                val tecnica = tecnicaDaSerie(ex, i)
                val extras = if (pronta) sessao.partes[k].orEmpty().size else a.partes.size
                Capsula(
                    i + 1, pronta, i == j,
                    kg = if (pronta) sessao.cargas[k]?.takeIf { it.isNotBlank() } else a.kg,
                    reps = if (pronta) sessao.reps[k] else a.reps,
                    meta = meta, marca = if (pronta) sessao.ajustes[k] else a.marca, extras = extras,
                    tecnica = tecnica != null, carga = ex.carga, cor = cor,
                    modifier = if (cabem) Modifier.weight(1f) else Modifier.width(80.dp),
                ) { if (pronta) editando = i else escolhida = i }
            }
        }
        ex.series.indices.forEach { i ->
            val k = chave(ex, i)
            val tecnica = tecnicaDaSerie(ex, i)
            val partes = sessao.partes[k].orEmpty()
            if (feita(i) && tecnica != null && partes.isNotEmpty()) Text(
                "⚡ ${i + 1}ª  " + resumoPartes(tecnica, sessao.cargas[k], sessao.reps[k], partes), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(Pessego).clickable { editando = i }.padding(12.dp),
            )
        }

        // Marcação opcional da última série registrada, para o próximo treino.
        val alvo = ultima.takeIf { it in ex.series.indices && feita(it) } ?: ex.series.indices.lastOrNull { feita(it) } ?: -1
        if (ex.carga && alvo >= 0) {
            val k = chave(ex, alvo)
            val marca = sessao.ajustes[k]
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (escolhendoIgual) {
                    Text("${alvo + 1}ª igual a qual?", color = Suave, fontSize = 12.sp)
                    ex.series.indices.filter { it != alvo }.forEach { i ->
                        BotaoMarca("${i + 1}ª", "Igual à ${i + 1}ª série", serieIgual(marca) == i + 1) { vm.marcarAjuste(k, igualA(i + 1)); escolhendoIgual = false }
                    }
                    BotaoMarca("✕", "Cancelar", false) { escolhendoIgual = false }
                } else {
                    Text("${alvo + 1}ª no próximo", color = Suave, fontSize = 12.sp)
                    BotaoMarca("↓", "Diminuir no próximo treino", marca == DESCE) { vm.marcarAjuste(k, DESCE.takeIf { marca != DESCE }) }
                    BotaoMarca("↑", "Aumentar no próximo treino", marca == SOBE) { vm.marcarAjuste(k, SOBE.takeIf { marca != SOBE }) }
                    if (ex.series.size > 1) BotaoMarca("=", "Igual a outra série", serieIgual(marca) != null) {
                        if (serieIgual(marca) != null) vm.marcarAjuste(k, null) else escolhendoIgual = true
                    }
                }
            }
        }

        if (j >= 0) {
            val k = chave(ex, j)
            val a = anteriores[j]
            val tecnica = tecnicaDaSerie(ex, j)
            val base = pesoBase(j, ::hoje, { anteriores.getOrNull(it) ?: Anterior() })
            val temPartes = tecnica != null && tecnica != Tecnica.BACK_OFF
            val chaveRascunho = "${sessao.id}|$k"
            // Uma carga digitada antes desta tela existir continua no campo.
            val rascunho = vm.rascunhos[chaveRascunho] ?: Rascunho(kg = sessao.cargas[k].orEmpty())
            val kg = rascunho.kg
            val reps = rascunho.reps
            val partes = rascunho.partes ?: List(if (temPartes) a.partes.size.takeIf { it > 0 } ?: tecnica!!.partesIniciais else 0) { Parte() }
            val historico = rascunho.historico(a.partes)
            Text("Série ${j + 1} de ${ex.series.size} · meta ${ex.series[j]}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (tecnica != null) TituloTecnica(tecnica)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (temPartes) Text(if (tecnica == Tecnica.DROP) "Inicial" else "${tecnica!!.parte} 1", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Suave, modifier = Modifier.width(48.dp))
                if (ex.carga) CampoSerie(kg, base, "Peso", true, Modifier.weight(1f)) { vm.rascunhos[chaveRascunho] = rascunho.copy(kg = it) }
                CampoSerie(reps, a.reps, "Repetições", false, Modifier.weight(1f)) { vm.rascunhos[chaveRascunho] = rascunho.copy(reps = it) }
                if (temPartes) Spacer(Modifier.width(32.dp))
            }
            if (temPartes) CamposDePartes(tecnica!!, partes, historico, { vm.rascunhos[chaveRascunho] = rascunho.copy(partes = it) }) { n ->
                val (restantes, referencias) = removerParte(partes, historico, n)
                vm.rascunhos[chaveRascunho] = rascunho.copy(partes = restantes, anteriores = referencias, origem = a.partes)
            }
            Button(
                onClick = {
                    vm.registrarSerie(k, if (ex.carga) kg.ifBlank { base.orEmpty() } else "", reps.ifBlank { a.reps.orEmpty() }, partesPreenchidas(tecnica, partes, historico))
                    vm.rascunhos.remove(chaveRascunho)
                    ultima = j; escolhida = -1; escolhendoIgual = false
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Lima),
            ) { Text("Registrar série ${j + 1}", color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
    if (editando in ex.series.indices && feita(editando)) DialogoSerie(vm, ex, sessao, editando) { editando = -1 }
}

/** Correção de uma série já registrada e a marcação para o próximo treino. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoSerie(vm: TreinoViewModel, ex: Exercicio, sessao: Sessao, i: Int, fechar: () -> Unit) {
    val k = chave(ex, i)
    val tecnica = tecnicaDaSerie(ex, i)
    val temPartes = tecnica != null && tecnica != Tecnica.BACK_OFF
    var kg by rememberSaveable(k) { mutableStateOf(sessao.cargas[k].orEmpty()) }
    var reps by rememberSaveable(k) { mutableStateOf(sessao.reps[k].orEmpty()) }
    var texto by rememberSaveable(k) { mutableStateOf(escreverPartes(sessao.partes[k].orEmpty())) }
    var marca by rememberSaveable(k) { mutableStateOf(sessao.ajustes[k].orEmpty()) }
    var escolhendo by rememberSaveable(k) { mutableStateOf(serieIgual(sessao.ajustes[k]) != null) }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Série ${i + 1} de ${ex.series.size}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${ex.nome} · meta ${ex.series[i]}", color = Suave, fontSize = 13.sp)
                if (tecnica != null) TituloTecnica(tecnica)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    if (ex.carga) CampoSerie(kg, null, "Peso", true, Modifier.weight(1f)) { kg = it }
                    CampoSerie(reps, null, "Repetições", false, Modifier.weight(1f)) { reps = it }
                }
                if (temPartes) CamposDePartes(tecnica!!, lerPartes(texto), emptyList(), { texto = escreverPartes(it) }) { n -> texto = escreverPartes(lerPartes(texto).filterIndexed { i, _ -> i != n }) }
                if (ex.carga) {
                    Text("No próximo treino (opcional)", color = Suave, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(marca == SOBE, { marca = if (marca == SOBE) "" else SOBE; escolhendo = false }, { Text("↑ Aumentar") })
                        FilterChip(marca == DESCE, { marca = if (marca == DESCE) "" else DESCE; escolhendo = false }, { Text("↓ Diminuir") })
                        if (ex.series.size > 1) FilterChip(escolhendo, { escolhendo = !escolhendo; marca = "" }, { Text("= Igual a outra") })
                    }
                    if (escolhendo) {
                        Text("Igual a qual série?", color = Suave, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ex.series.indices.filter { it != i }.forEach { n -> FilterChip(serieIgual(marca) == n + 1, { marca = igualA(n + 1) }, { Text("${n + 1}ª") }) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.registrarSerie(k, if (ex.carga) kg else "", reps, partesPreenchidas(tecnica, lerPartes(texto), emptyList()))
                vm.marcarAjuste(k, marca.ifEmpty { null })
                fechar()
            }) { Text("Salvar") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.desmarcarSerie(k); fechar() }) { Text("Desmarcar") }
                TextButton(onClick = fechar) { Text("Cancelar") }
            }
        },
    )
}
