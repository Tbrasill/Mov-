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
import androidx.compose.ui.draw.clip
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
internal fun ProgressoTela(vm: TreinoViewModel, aba: Int, selecionar: (Int) -> Unit, abrir: (String) -> Unit) {
    val hoje = LocalDate.now()
    val sessoes = vm.estado.sessoes
    val progresso = remember(sessoes, hoje) { calcularProgresso(sessoes, hoje) }
    val numero = remember { NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR")) }
    val data = DateTimeFormatter.ofPattern("dd/MM")
    val recursos = remember(vm.arquivos) { vm.arquivos.escolhasMi() - RecursoMi.CARDIO }
    val abas = if (recursos.isEmpty()) listOf("Treinos", "Cargas") else listOf("Treinos", "Cargas", "Relógio")
    val atual = aba.coerceIn(abas.indices)
    Column(Modifier.fillMaxSize()) {
        Topo("Evolução", null)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Cartao2, RoundedCornerShape(32.dp)).padding(4.dp)) {
            abas.forEachIndexed { i, titulo ->
                Tab(selected = atual == i, onClick = { selecionar(i) },
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                        .background(if (atual == i) Cartao else Cartao2),
                    selectedContentColor = Texto, unselectedContentColor = Suave,
                    text = { Text(titulo, fontWeight = if (atual == i) FontWeight.Bold else FontWeight.Normal) })
            }
        }
        if (atual == 2) {
            RelogioTela(vm, recursos)
            return@Column
        }
        var expandir by remember { mutableStateOf(false) }
        val antigos = remember(progresso.cargas) {
            val recentes = progresso.cargas.map { norm(it.nome) }.toSet()
            vm.exerciciosAntigos().filter { norm(it) !in recentes }
        }
        key(atual) {
            LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (atual == 0) {
                    val semana = progresso.semanas.first()
                    val diferenca = semana.dias - progresso.semanas[1].dias
                    item {
                        Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(22.dp)).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Esta semana", color = Suave)
                            Text(if (semana.dias == 1) "1 dia de treino" else "${semana.dias} dias de treino",
                                fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            val datas = sessoes.map { diaLocal(it.inicio) }.toSet()
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("S", "T", "Q", "Q", "S", "S", "D").forEachIndexed { i, letra ->
                                    val dia = semana.inicio.plusDays(i.toLong())
                                    Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                        Text(letra, color = Suave, fontSize = 12.sp)
                                        Box(Modifier.fillMaxWidth().height(7.dp)
                                            .background(if (dia in datas && dia <= hoje) Lima else Cartao2, RoundedCornerShape(6.dp)))
                                    }
                                }
                            }
                            Text(if (diferenca == 0) "Mesma frequência da semana anterior"
                                else "${if (diferenca > 0) "+" else ""}$diferenca dia${if (kotlin.math.abs(diferenca) == 1) "" else "s"} em relação à semana anterior",
                                color = Suave, fontSize = 13.sp)
                        }
                    }
                    item {
                        Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp)).padding(16.dp)) {
                            Text("Volume da semana", color = Suave)
                            Text(semana.volume?.let { "${numero.format(it)} kg" } ?: "Sem registro", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                            Text("Carga × repetições em ${semana.series} séries", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    item {
                        TextButton(onClick = { expandir = !expandir }) {
                            Text(if (expandir) "Ocultar comparação" else "Comparar últimas quatro semanas")
                        }
                    }
                    if (expandir) items(progresso.semanas) { s ->
                        Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(16.dp)).padding(14.dp)) {
                            Text("${s.inicio.format(data)} a ${minOf(hoje, s.inicio.plusDays(6)).format(data)}", fontWeight = FontWeight.Bold)
                            Text("${s.dias}/7 dias · ${s.treinos} treino${if (s.treinos == 1) "" else "s"} · " +
                                (s.volume?.let { "${numero.format(it)} kg" } ?: "Sem volume"))
                        }
                    }
                    return@LazyColumn
                }
                item {
                    Text("Cargas e recordes", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("Toque no exercício para ver datas, pesos e séries.", color = Suave)
                }
                if (progresso.cargas.isEmpty() && antigos.isEmpty()) item { Text("Marque uma série com carga para iniciar o histórico.") }
                items(progresso.cargas, key = { it.nome }) { c ->
                    Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp))
                        .clickable { abrir(c.nome) }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(c.nome, fontWeight = FontWeight.SemiBold)
                        Text("Última ${numero.format(c.ultima)} kg · Recorde no app ${numero.format(c.recorde)} kg")
                        c.anterior?.let {
                            val delta = c.ultima - it
                            Text(if (delta == 0.0) "Mesma carga do treino anterior"
                                else "${if (delta > 0) "+" else ""}${numero.format(delta)} kg desde o treino anterior", color = Suave)
                        }
                    }
                }
                if (antigos.isNotEmpty()) item { Text("Histórico de planos anteriores", fontWeight = FontWeight.Bold) }
                items(antigos) { nome ->
                    Text(nome, modifier = Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(16.dp))
                        .clickable { abrir(nome) }.padding(16.dp))
                }
            }
        }
    }
}
