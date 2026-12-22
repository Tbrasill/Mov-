package br.com.tiago.treino

import kotlinx.serialization.Serializable

internal const val TODOS_DIAS = "todos-os-dias"

@Serializable
internal data class ItemDiario(
    val nome: String, val quantidade: Int, val unidade: String, val detalhe: String = "",
) {
    init { require(nome.isNotBlank() && quantidade in 1..1_000_000 && unidade.isNotBlank()) }
    fun resumo() = "$nome · $quantidade $unidade" + if (detalhe.isBlank()) "" else " ($detalhe)"
}

@Serializable
internal data class RefeicaoDiaria(
    val faixa: Int, val hora: String, val macros: List<Int>, val itens: List<ItemDiario>,
) {
    init {
        require(faixa in horarios.indices && hora.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]")))
        require(macros.size == 4 && macros.all { it in 0..1_000_000 } && itens.size in 1..100)
    }

    // Normalização a 100% da refeição. Não atribuir peso fictício a claras, fatias ou líquidos.
    fun porcao(): Porcao {
        val nome = horarios[faixa]
        val valores = macros.map { it.toString() } + List(nutrientes.size - macros.size) { "-" }
        val total = Ingrediente(nome, 100.0, valores)
        return Porcao(Prato(nome, listOf(total), 100.0), 100.0, itens)
    }
}

@Serializable
internal data class PlanoDiario(
    val titulo: String, val aguaMl: Int, val refeicoes: List<RefeicaoDiaria>, val temNotas: Boolean = false,
) {
    init {
        require(titulo.isNotBlank() && aguaMl > 0 && refeicoes.isNotEmpty())
        require(refeicoes.distinctBy { it.faixa }.size == refeicoes.size)
    }
    val kcal get() = refeicoes.sumOf { it.macros.first() }
    fun cardapio(): Cardapio = refeicoes.associate { horarios[it.faixa] to listOf(it.porcao()) }
    fun compras(feito: Cardapio): List<String> = refeicoes.filterNot { horarios[it.faixa] in feito }
        .flatMap { it.itens }.groupBy { it.nome to it.unidade }.values.map { grupo ->
            val item = grupo.first()
            if (grupo.size == 1) item.resumo()
            else "${item.nome} · ${grupo.sumOf { it.quantidade.toLong() }} ${item.unidade}"
        }
}

internal fun Porcao.descricao() = if (origem.isEmpty()) null else origem.joinToString("\n") { it.resumo() }
