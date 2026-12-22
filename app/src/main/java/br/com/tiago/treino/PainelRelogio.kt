package br.com.tiago.treino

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
    val dados = LocalMi.current
    Column(Modifier.fillMaxWidth().background(Cartao2, RoundedCornerShape(16.dp)).padding(14.dp)) {
        Text("${c.tipo} · ${duracao(c.minutos)}", fontWeight = FontWeight.SemiBold)
        Text("Mi Fitness · ${horaMi(c.periodo.inicio)} – ${horaMi(c.periodo.fim)}", style = MaterialTheme.typography.bodySmall)
        if (c.sessaoId != null) Text("Vínculo estimado pelo horário", style = MaterialTheme.typography.bodySmall)
        if (dados.medidas.containsKey(janelaDia(c.periodo.inicio))) {
            dados.medidas[c.periodo].orEmpty().forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
internal fun PainelDiaMi(quando: Long = System.currentTimeMillis(), inicio: Boolean = false) {
    val dados = LocalMi.current
    val janela = janelaDia(quando)
    val dias = dados.medidas.keys.filter { it == janelaDia(it.inicio) }.sortedByDescending { it.inicio }
    val aviso = dados.aviso
    if (aviso != null) Text(aviso, style = MaterialTheme.typography.bodySmall)
    if (dados.ativos.isEmpty() || janela !in dias) return
    val comSono = RecursoMi.SONO in dados.ativos
    val comMedidas = dados.medidas[janela].orEmpty().isNotEmpty()
    if (!inicio && !comSono && !comMedidas) return
    var historico by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mi Fitness", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = dados.atualizar) { Text("Atualizar") }
        }
        if (inicio && RecursoMi.CARDIO in dados.ativos) {
            val ultima = dados.atividades.maxByOrNull { it.periodo.inicio }
            Text(if (ultima == null) "Sem cardio adicional nos últimos 7 dias."
                else "Último cardio · ${diaLocal(ultima.periodo.inicio).format(DateTimeFormatter.ofPattern("dd/MM"))} · ${ultima.tipo} · ${duracao(ultima.minutos)}")
        }
        if (comMedidas || comSono) {
            for (dia in if (historico) dias else listOf(janela)) {
                HorizontalDivider()
                Text(diaLocal(dia.inicio).format(DateTimeFormatter.ofPattern("dd/MM")), color = Suave)
                if (comSono) {
                    val sessoes = dados.sono.filter { it.fim in dia.inicio until dia.fim }
                    if (sessoes.isEmpty()) Text("Sono · Sem registro")
                    sessoes.forEach {
                        Text("Sessão de sono · ${duracao(((it.fim - it.inicio) / 60_000).toInt())}", fontWeight = FontWeight.SemiBold)
                        Text("${horaMi(it.inicio)} – ${horaMi(it.fim)} · Data do despertar", style = MaterialTheme.typography.bodySmall)
                    }
                }
                dados.medidas[dia].orEmpty().forEach { Text(it) }
            }
            if (inicio) TextButton(onClick = { historico = !historico }) {
                Text(if (historico) "Mostrar só hoje" else "Ver últimos 7 dias")
            }
        }
    }
}

@Composable
internal fun MedidasTreinoMi(s: Sessao) {
    val dados = LocalMi.current
    val periodo = s.periodoMi()
    val linhas = dados.medidas[periodo].orEmpty()
    dados.aviso?.let { Text(it) }
    if (linhas.isEmpty()) return
    Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(16.dp)).padding(16.dp)) {
        Text("Mi Fitness · Horário do treino", fontWeight = FontWeight.Bold)
        linhas.forEach { Text(it) }
    }
}
