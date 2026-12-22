package br.com.tiago.treino

import java.io.File
import java.text.Normalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val REPOUSO = "descanso"
internal val horarios = listOf("Café da manhã", "Lanche da manhã", "Almoço", "Lanche da tarde", "Jantar", "Ceia")
internal val nutrientes = listOf("Energia", "Proteína", "Carboidratos", "Gorduras", "Fibras", "Cálcio", "Ferro", "Magnésio", "Potássio", "Sódio", "Vitamina C")

internal fun String.buscaAlimento() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "")

internal fun String.pesoValido(): Double? = trim().takeIf { Regex("[0-9]{1,6}([.,][0-9]{1,3})?").matches(it) }
    ?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 && it <= 100000 }

@Serializable
internal data class Ingrediente(val nome: String, val g: Double, val por100: List<String>) {
    init { require(g.isFinite() && g > 0 && por100.size == nutrientes.size) }
    companion object {
        fun taco(linha: String): Ingrediente {
            val campos = linha.split('\t')
            return Ingrediente(campos[1], 100.0, campos.drop(2))
        }
    }
}

// O plano guarda uma cópia da receita. Alterações futuras não reescrevem refeições antigas.
@Serializable
internal data class Prato(
    val nome: String,
    val itens: List<Ingrediente>,
    val rendimento: Double,
    val passos: List<String> = emptyList(),
    val porcoes: Int = 1,
) {
    init { require(nome.isNotBlank() && itens.isNotEmpty() && rendimento.isFinite() && rendimento > 0 && porcoes > 0) }
    fun porcao() = Porcao(this, rendimento / porcoes)
}

@Serializable
internal data class Porcao(val prato: Prato, val g: Double, val origem: List<ItemDiario> = emptyList()) {
    init { require(g.isFinite() && g > 0) }
    fun ingredientes() = prato.itens.map { it.copy(g = it.g * (g / prato.rendimento)) }
}

internal fun Ingrediente.porcao() = Prato(nome, listOf(this), g).porcao()

internal data class TotalNutriente(val valor: Double?, val parcial: Boolean, val traco: Boolean)
internal fun calcular(itens: List<Ingrediente>) = nutrientes.indices.map { i ->
    val valores = itens.mapNotNull { a -> a.por100[i].toDoubleOrNull()?.let { it * a.g / 100 } }
    val tracos = itens.count { it.por100[i] == "Tr" }
    TotalNutriente(valores.takeIf { it.isNotEmpty() }?.sum(), (valores.size + tracos < itens.size), tracos > 0)
}

internal typealias Cardapio = Map<String, List<Porcao>>

internal fun refeicoesOrdenadas(chaves: Set<String>, horario: (String) -> String): List<String> =
    horarios.filter { it in chaves }
        .sortedWith(compareBy<String> { horario(it).isBlank() }.thenBy(horario))

internal fun Estado.sessaoRegistradaNoDia(dia: String): Sessao? =
    sessoes.lastOrNull { diaIso(it.inicio) == dia }

internal fun Estado.treinoDoDia(dia: String): String? =
    atual?.takeIf { diaIso(it.inicio) == dia }?.letra
        ?: sessaoRegistradaNoDia(dia)?.letra

internal fun Cardapio.alterar(refeicao: String, itens: List<Porcao>) =
    if (itens.isEmpty()) this - refeicao else this + (refeicao to itens)

@Serializable
internal data class DiarioAlimentar(
    val planos: Map<String, Cardapio> = emptyMap(),
    val receitas: List<Prato> = emptyList(),
    val consumo: Map<String, Cardapio> = emptyMap(),
    val dataEscolha: String = "",
    val escolha: String = "",
    val dataCompra: String = "",
    val comprados: Set<String> = emptySet(),
    val horas: Map<String, String> = emptyMap(),
) {
    fun registrar(dia: String, hora: String, itens: List<Porcao>): DiarioAlimentar {
        val atualizado = consumo[dia].orEmpty().alterar(hora, itens)
        return copy(consumo = if (atualizado.isEmpty()) consumo - dia else consumo + (dia to atualizado))
    }

    fun compras(dia: String, plano: String) = planos[plano].orEmpty()
        .filterKeys { it !in consumo[dia].orEmpty() }.values.flatten()
        .flatMap { it.ingredientes() }.groupBy { it.nome }.mapValues { (_, itens) -> itens.sumOf { it.g } }

    fun removerEscolhaDoDia(dia: String): DiarioAlimentar =
        if (dataEscolha == dia) copy(dataEscolha = "", escolha = "") else this

    fun vinculo(dia: String, estado: Estado, sugerido: String): String {
        estado.treinoDoDia(dia)?.let { return it }
        val padrao = if (estado.motivos[dia] == "Descanso") REPOUSO else sugerido
        return escolha.takeIf { dataEscolha == dia && (it == REPOUSO || it in estado.sequencia) } ?: padrao
    }
}

internal class ArquivoAlimentar(private val conta: ArquivosConta) {
    private val destino = conta.alimentacao
    fun ler() = synchronized(ArquivoAlimentar::class.java) {
        if (destino.exists()) Json.decodeFromString<DiarioAlimentar>(destino.readText()) else DiarioAlimentar()
    }
    fun salvar(dados: DiarioAlimentar?) = synchronized(ArquivoAlimentar::class.java) {
        if (dados == null) {
            for (arquivo in listOf(File(destino.path + ".tmp"), destino)) check(!arquivo.exists() || arquivo.delete())
        } else conta.gravar(destino, Json.encodeToString(dados))
    }

    fun apagarDadosAlimentares(dia: String): DiarioAlimentar = synchronized(ArquivoAlimentar::class.java) {
        // A exclusão também é oferecida quando um campo do diário impede a leitura completa.
        val campos = runCatching { Json.parseToJsonElement(destino.readText()) as? JsonObject }.getOrNull()
        fun texto(chave: String) = (campos?.get(chave) as? JsonPrimitive)?.takeIf { it.isString }?.content
        val escolha = texto("escolha")?.takeIf { it.isNotBlank() }
        val restante = if (texto("dataEscolha") == dia && escolha != null) {
            DiarioAlimentar(dataEscolha = dia, escolha = escolha)
        } else null
        salvar(restante)
        restante ?: DiarioAlimentar()
    }
}
