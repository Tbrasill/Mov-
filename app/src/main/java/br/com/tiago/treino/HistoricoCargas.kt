package br.com.tiago.treino

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class SerieRegistrada(val numero: Int?, val kg: Double, val reps: Int? = null)
internal data class RegistroExercicio(
    val rotulo: String, val titulo: String, val series: List<SerieRegistrada>, val maquina: String? = null
)

internal fun registrosExercicio(nome: String, sessoes: List<Sessao>, antigos: List<HistItem>): List<RegistroExercicio> {
    val legado = antigos.mapNotNull { item ->
        val series = item.cargas.filter { it.isFinite() && it > 0 }.map { SerieRegistrada(null, it) }
        if (series.isEmpty()) return@mapNotNull null
        val bloco = "T${item.bloco} · M${item.micro}"
        val data = item.data?.trim()?.takeIf { it.isNotBlank() }
        RegistroExercicio(data ?: bloco, listOfNotNull(data, bloco).joinToString(" · "), series)
    }
    val formato = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")
    val recentes = sessoes.sortedBy { it.inicio }.mapNotNull { s ->
        val series = s.feitos.distinct().mapNotNull serie@{ chave ->
            if (chave.substringBeforeLast('#') != nome) return@serie null
            val indice = chave.substringAfterLast('#').toIntOrNull() ?: return@serie null
            val kg = s.cargas[chave]?.cargaValida() ?: return@serie null
            SerieRegistrada(indice + 1, kg, s.reps[chave]?.toIntOrNull()?.takeIf { it > 0 })
        }.sortedBy { it.numero }
        if (series.isEmpty()) return@mapNotNull null
        val data = Instant.ofEpochMilli(s.inicio).atZone(ZoneId.systemDefault())
        RegistroExercicio(data.format(DateTimeFormatter.ofPattern("dd/MM")),
            "${data.format(formato)} · Treino ${s.letra}", series, s.maquinas[nome]?.takeIf { it.isNotBlank() })
    }
    return legado + recentes
}
