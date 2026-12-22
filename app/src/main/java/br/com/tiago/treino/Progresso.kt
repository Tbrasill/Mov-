package br.com.tiago.treino

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class Semana(val inicio: LocalDate, val dias: Int, val treinos: Int, val volume: Double?, val series: Int)
internal data class Carga(val nome: String, val ultima: Double, val recorde: Double, val anterior: Double?)
internal data class Progresso(val semanas: List<Semana>, val cargas: List<Carga>)

internal fun String.cargaValida() = replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

internal fun calcularProgresso(sessoes: List<Sessao>, hoje: LocalDate): Progresso {
    val ordenadas = sessoes.filter { diaLocal(it.inicio) <= hoje }.sortedBy { it.inicio }
    val cargas = mutableMapOf<String, MutableList<Double>>()
    for (s in ordenadas) {
        val maximos = mutableMapOf<String, Double>()
        for ((chave, valor) in s.cargas) {
            if (chave !in s.feitos) continue
            val kg = valor.cargaValida() ?: continue
            val nome = chave.substringBeforeLast('#')
            maximos[nome] = maxOf(maximos[nome] ?: 0.0, kg)
        }
        maximos.forEach { (nome, valor) -> cargas.getOrPut(nome) { mutableListOf() }.add(valor) }
    }
    val segunda = hoje.minusDays(hoje.dayOfWeek.value - 1L)
    val semanas = (0L..3L).map { n ->
        val inicio = segunda.minusWeeks(n)
        val lista = ordenadas.filter { diaLocal(it.inicio) in inicio..inicio.plusDays(6) }
        val volumes = lista.flatMap { s ->
            s.cargas.mapNotNull { (chave, valor) ->
                if (chave !in s.feitos) return@mapNotNull null
                val reps = s.reps[chave]?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                valor.cargaValida()?.times(reps)
            }
        }
        Semana(inicio, lista.map { diaLocal(it.inicio) }.distinct().size, lista.size,
            volumes.takeIf { it.isNotEmpty() }?.sum(), volumes.size)
    }
    return Progresso(semanas, cargas.map { (nome, kg) ->
        Carga(nome, kg.last(), kg.max(), kg.getOrNull(kg.size - 2))
    }.sortedBy { it.nome })
}

@Composable
internal fun ProgressoTela(vm: TreinoViewModel, abrir: (String) -> Unit) {
    val hoje = LocalDate.now()
    val sessoes = vm.estado.sessoes
    val progresso = remember(sessoes, hoje) { calcularProgresso(sessoes, hoje) }
    val numero = remember { NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR")) }
    val data = DateTimeFormatter.ofPattern("dd/MM")
    Column(Modifier.fillMaxSize()) {
        Topo("Evolução", null)
        LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(22.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Frequência e volume", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    progresso.semanas.forEachIndexed { indice, s ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(if (indice == 0) "Esta semana" else "Desde ${s.inicio.format(data)}",
                                modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text("${s.dias}/7 dias · ${s.treinos} treino${if (s.treinos == 1) "" else "s"}")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(7) { i ->
                                Box(Modifier.weight(1f).height(7.dp).background(if (i < s.dias) Lima else Cartao2, RoundedCornerShape(6.dp)))
                            }
                        }
                        Text(s.volume?.let { "${numero.format(it)} kg · ${s.series} séries com carga e repetições" }
                            ?: "Sem volume registrado", style = MaterialTheme.typography.bodySmall)
                        if (indice < 3) HorizontalDivider()
                    }
                    Text("Volume = carga × repetições feitas. Séries sem os dois valores ficam fora da soma.", color = Suave)
                }
            }
            item {
                Text("Cargas e recordes", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Maior carga das séries marcadas em treinos concluídos no Movê. Toque para abrir o histórico completo.", color = Suave)
            }
            if (progresso.cargas.isEmpty()) item { Text("Registre cargas em um treino para acompanhar sua evolução.") }
            items(progresso.cargas, key = { it.nome }) { c ->
                Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp))
                    .clickable { abrir(c.nome) }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(c.nome, fontWeight = FontWeight.SemiBold)
                    Text("Última ${numero.format(c.ultima)} kg · Recorde ${numero.format(c.recorde)} kg")
                    c.anterior?.let {
                        val delta = c.ultima - it
                        Text(if (delta == 0.0) "Mesma carga do treino anterior"
                            else "${if (delta > 0) "+" else ""}${numero.format(delta)} kg desde o treino anterior", color = Suave)
                    }
                }
            }
        }
    }
}
