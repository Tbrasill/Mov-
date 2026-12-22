package br.com.tiago.treino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun horaMi(ms: Long) = DateTimeFormatter.ofPattern("HH:mm")
    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))

@Composable
internal fun LinhaCardioMi(c: Aerobico) {
    Column(Modifier.fillMaxWidth().background(Cartao2, RoundedCornerShape(16.dp)).padding(14.dp)) {
        Text("${c.tipo} · ${duracao(c.minutos)}", fontWeight = FontWeight.SemiBold)
        Text("Mi Fitness · ${horaMi(c.periodo.inicio)} – ${horaMi(c.periodo.fim)}", style = MaterialTheme.typography.bodySmall)
        if (c.sessaoId != null) Text("Vínculo estimado pelo horário", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ResumoCardioMi(hoje: String) {
    val dados = LocalMi.current
    if (!dados.cardioSelecionado) return
    Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Cardio · Mi Fitness", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = dados.atualizar) { Text("Atualizar") }
        }
        val ultima = dados.atividades.maxByOrNull { it.periodo.inicio }
        val legenda = when {
            dados.aviso != null -> dados.aviso
            dados.coberturaCardio == null -> "Consultando…"
            ultima == null -> "Sem cardio adicional nos últimos 7 dias."
            ultima.dia != hoje -> "Último · ${diaLocal(ultima.periodo.inicio).format(DateTimeFormatter.ofPattern("dd/MM"))} · ${ultima.tipo} · ${duracao(ultima.minutos)}"
            else -> null
        }
        legenda?.let { Text(it, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun RelogioTela(vm: TreinoViewModel, recursos: Set<RecursoMi>) {
    var metrica by remember(recursos) { mutableStateOf<RecursoMi?>(null) }
    val escolha = metrica
    if (escolha == null) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Mi Fitness · Últimos 7 dias", color = Suave)
            for (opcao in recursos) {
                FilledTonalButton(onClick = { metrica = opcao }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Cartao, contentColor = Texto)) {
                    Text(opcao.titulo, Modifier.weight(1f).padding(vertical = 8.dp))
                    Text("›")
                }
            }
        }
        return
    }
    BackHandler { metrica = null }
    val hoje = diaLocal(System.currentTimeMillis())
    val treinos = remember(vm.estado.sessoes, hoje) {
        vm.estado.sessoes.filter { it.periodoMi() != null && diaLocal(it.inicio) in hoje.minusDays(6)..hoje }
            .sortedByDescending { it.inicio }
    }
    var id by remember(escolha) { mutableStateOf<Long?>(null) }
    val treino = treinos.find { it.id == id }
    if (id != null && treino == null) {
        TextButton(onClick = { id = null }) { Text("Treino indisponível · Ver últimos 7 dias") }
        return
    }
    val dados = dadosDoRelogio(vm, Tela.Progresso, escolha, treino)
    val data = DateTimeFormatter.ofPattern("dd/MM")
    fun rotulo(s: Sessao) = "Treino ${s.letra} · ${diaLocal(s.inicio).format(data)} · ${horaMi(s.inicio)}"
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { metrica = null }) { Text("‹ Indicadores") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = dados.atualizar) { Text("Atualizar") }
        }
        Text(escolha.titulo, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (escolha != RecursoMi.SONO && treinos.isNotEmpty()) {
            var aberto by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { aberto = true }) { Text((treino?.let { rotulo(it) } ?: "Últimos 7 dias") + " ▾") }
                DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
                    DropdownMenuItem(text = { Text("Últimos 7 dias") }, onClick = { id = null; aberto = false })
                    treinos.forEach { s ->
                        DropdownMenuItem(text = { Text(rotulo(s)) }, onClick = { id = s.id; aberto = false })
                    }
                }
            }
        }
        dados.aviso?.let { Text(it) }
        if (dados.ativos.isEmpty() && dados.aviso == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (escolha !in dados.ativos) return@Column
        if (escolha == RecursoMi.SONO) Text("Sessões por data de despertar", color = Suave)
        for ((dia, linhas) in dados.medidas.entries.sortedByDescending { it.key.inicio }) {
            Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (treino != null) "Durante o treino" else diaLocal(dia.inicio).format(data), color = Suave)
                if (escolha == RecursoMi.SONO) {
                    val sessoes = dados.sono.filter { it.fim in dia.inicio until dia.fim }
                    if (sessoes.isEmpty()) Text("Sem registro")
                    sessoes.forEach {
                        Text("${horaMi(it.inicio)} – ${horaMi(it.fim)} · ${duracao(((it.fim - it.inicio) / 60_000).toInt())}", fontWeight = FontWeight.SemiBold)
                    }
                }
                linhas.forEach { Text(it, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
