package br.com.tiago.treino

import kotlinx.serialization.Serializable

/** Trecho extra de uma série com técnica: o drop, a pausa ou o bloco. `kg` só existe no drop set. */
@Serializable
data class Parte(val kg: String = "", val reps: String = "")

/** Marcação para o próximo treino. Não calcula peso: só sinaliza ou aponta outra série ("=2"). */
internal const val SOBE = "sobe"
internal const val DESCE = "desce"
internal fun igualA(serie: Int) = "=$serie"
internal fun serieIgual(marca: String?): Int? = marca?.takeIf { it.startsWith("=") }?.drop(1)?.toIntOrNull()?.takeIf { it > 0 }
internal fun seloMarca(marca: String?): String = when {
    marca == SOBE -> "↑"
    marca == DESCE -> "↓"
    else -> serieIgual(marca)?.let { "=${it}ª" }.orEmpty()
}

internal enum class Tecnica(val titulo: String, val orientacao: String, val parte: String, val adicionar: String, val partesIniciais: Int) {
    DROP("Drop set", "Reduza o peso e continue, sem descanso.", "Drop", "+ Adicionar drop", 1),
    PAUSA("Rest-Pause", "Mesmo peso. Faça a pausa e siga com mais repetições.", "Pausa", "+ Adicionar pausa", 1),
    MUSCLE_ROUND("Muscle round", "Mesmo peso, em blocos curtos.", "Bloco", "+ Adicionar bloco", 1),
    TRES_SETE("Método 3/7", "Mesmo peso, em cinco blocos.", "Bloco", "+ Adicionar bloco", 4),
    BACK_OFF("Back off", "Série com o peso reduzido.", "", "", 0),
}

private fun tecnicaNoTexto(texto: String): Tecnica? {
    val t = texto.lowercase()
    return when {
        "drop" in t -> Tecnica.DROP
        "pause" in t -> Tecnica.PAUSA
        "muscle round" in t -> Tecnica.MUSCLE_ROUND
        "3/7" in t -> Tecnica.TRES_SETE
        "back off" in t -> Tecnica.BACK_OFF
        else -> null
    }
}

/** O plano indica a série da técnica no próprio texto ("8-12 + drop"). Sem indicação, vale a última. */
internal fun tecnicaDaSerie(ex: Exercicio, i: Int): Tecnica? {
    tecnicaNoTexto(ex.series.getOrNull(i).orEmpty())?.let { return it }
    if (ex.series.any { tecnicaNoTexto(it) != null } || i != ex.series.lastIndex) return null
    return ex.tecnica?.let(::tecnicaNoTexto)
}

/** Etiqueta do exercício: menor e maior repetição das séries numéricas. */
internal fun faixaReps(series: List<String>): String? {
    val numeros = series.mapNotNull { Regex("^\\s*(\\d+)(?:\\s*[-–a]\\s*(\\d+))?").find(it) }
        .flatMap { m -> m.groupValues.drop(1).mapNotNull { it.toIntOrNull() } }
    val menor = numeros.minOrNull() ?: return null
    val maior = numeros.max()
    return if (menor == maior) "$menor reps" else "$menor–$maior reps"
}

/** O que foi feito numa série em um treino anterior: peso, repetições, partes e marcação vêm do mesmo registro. */
internal data class Anterior(val kg: String? = null, val reps: String? = null, val partes: List<Parte> = emptyList(), val marca: String? = null)

/**
 * Peso que entra quando o campo fica em branco: o de hoje, se a série já foi feita; o da série apontada
 * pelo "="; senão o da última vez. A seta nunca altera o número.
 */
internal fun pesoBase(i: Int, hoje: (Int) -> String?, anterior: (Int) -> Anterior, visitadas: Set<Int> = emptySet()): String? {
    hoje(i)?.takeIf { it.isNotBlank() }?.let { return it }
    val a = anterior(i)
    val alvo = serieIgual(a.marca)?.minus(1)
    if (alvo != null && alvo != i && alvo !in visitadas) pesoBase(alvo, hoje, anterior, visitadas + i)?.let { return it }
    return a.kg
}

/** Campos em branco repetem o histórico; parte sem repetições e sem peso não é gravada. */
internal fun partesPreenchidas(tecnica: Tecnica?, digitadas: List<Parte>, anteriores: List<Parte>): List<Parte> {
    if (tecnica == null || tecnica == Tecnica.BACK_OFF) return emptyList()
    return digitadas.mapIndexed { n, p ->
        val a = anteriores.getOrNull(n)
        Parte(
            kg = if (tecnica == Tecnica.DROP) p.kg.ifBlank { a?.kg.orEmpty() } else "",
            reps = p.reps.ifBlank { a?.reps.orEmpty() },
        )
    }.filter { it.reps.isNotBlank() || it.kg.isNotBlank() }
}

/** "30 kg × 10 → 22,5 kg × 8" no drop; "30 kg · 10 + 4" nas demais. */
internal fun resumoPartes(tecnica: Tecnica?, kg: String?, reps: String?, partes: List<Parte>): String {
    fun peso(v: String?) = v?.takeIf { it.isNotBlank() }?.let { "${it.replace('.', ',')} kg" } ?: "—"
    fun vezes(v: String?) = v?.takeIf { it.isNotBlank() } ?: "—"
    return if (tecnica == Tecnica.DROP) (listOf(Parte(kg.orEmpty(), reps.orEmpty())) + partes)
        .joinToString(" → ") { "${peso(it.kg.ifBlank { kg })} × ${vezes(it.reps)}" }
    else "${peso(kg)} · ${(listOf(reps) + partes.map { it.reps }).joinToString(" + ") { vezes(it) }} reps"
}

/**
 * Registro que serve de referência para a série. Quem já treinou o exercício na máquina atual nunca
 * recebe número de outra: sem a série nela, sobra só a carga dessa máquina.
 */
internal fun escolherAnterior(sessoes: List<Sessao>, nome: String, chave: String, maquina: String, cargaDaMaquina: () -> String?): Anterior {
    val m = norm(maquina)
    val feitas = sessoes.asReversed().filter { chave in it.feitos || !it.cargas[chave].isNullOrBlank() }
    fun naMaquina(s: Sessao) = norm(s.maquinas[nome].orEmpty()) == m
    val conheceMaquina = m.isNotEmpty() && sessoes.any { s -> naMaquina(s) && s.cargas.keys.any { it.substringBeforeLast('#') == nome } }
    val s = (if (conheceMaquina) feitas.firstOrNull(::naMaquina) else feitas.firstOrNull()) ?: return Anterior(kg = cargaDaMaquina())
    return Anterior(s.cargas[chave]?.takeIf { it.isNotBlank() } ?: cargaDaMaquina(), s.reps[chave], s.partes[chave].orEmpty(), s.ajustes[chave])
}

/** O que foi digitado numa série ainda não registrada. Listas nulas: o usuário não mexeu nas partes. */
internal data class Rascunho(val kg: String = "", val reps: String = "", val partes: List<Parte>? = null, val anteriores: List<Parte>? = null, val origem: List<Parte>? = null) {
    /** O histórico reindexado só vale para a origem de onde saiu; trocar de máquina volta ao dela. */
    fun historico(atual: List<Parte>) = anteriores?.takeIf { origem == atual } ?: atual
}

/**
 * Remove uma parte junto com o histórico da mesma posição, para cada linha seguinte continuar com o seu.
 * Quem não tinha histórico continua sem.
 */
internal fun removerParte(partes: List<Parte>, anteriores: List<Parte>, n: Int): Pair<List<Parte>, List<Parte>> =
    partes.filterIndexed { i, _ -> i != n } to
        List(maxOf(partes.size, anteriores.size)) { anteriores.getOrNull(it) ?: Parte() }.filterIndexed { i, _ -> i != n }
