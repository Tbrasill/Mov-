package br.com.tiago.treino

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.Normalizer

@Serializable
data class Plano(
    val treinador: String = "",
    val cref: String = "",
    val observacoesGerais: List<String> = emptyList(),
    val planejamento: String = "",
    val treinos: List<Treino> = emptyList(),
    val microciclos: List<Microciclo> = emptyList(),
)

@Serializable
data class Microciclo(
    val n: Int,
    val meta: String = "",
    val pctMin: Double = 0.0,
    val pctMax: Double = 0.0,
    val aviso: String? = null,
)

@Serializable
data class Treino(
    val letra: String,
    val nome: String,
    val nota: List<String> = emptyList(),
    val exercicios: List<Exercicio> = emptyList(),
)

@Serializable
data class Exercicio(
    val nome: String,
    val grupo: String = "",
    val series: List<String> = emptyList(),
    val tempo: String? = null,
    val descanso: String = "00:00",
    val tecnica: String? = null,
    val notas: List<String> = emptyList(),
    val carga: Boolean = true,
    val videos: List<String> = emptyList(),
    val tecnicaVideos: List<String> = emptyList(),
)

@Serializable
data class HistItem(
    val bloco: Int = 0,
    val micro: Int = 0,
    val data: String? = null,
    val cargas: List<Double> = emptyList(),
    val nome: String = "",
)

/** Cargas e séries feitas ficam por chave "nome do exercício#índice da série". */
@Serializable
data class Sessao(
    val id: Long,
    val letra: String,
    val inicio: Long,
    val fim: Long? = null,
    val cargas: Map<String, String> = emptyMap(),
    val feitos: List<String> = emptyList(),
    val microciclo: Int = 1,
    val relato: String = "",
    /** Máquina/marca usada em cada exercício (chave = nome do exercício). */
    val maquinas: Map<String, String> = emptyMap(),
)

@Serializable
data class Estado(
    val sequencia: List<String> = listOf("A", "B", "C", "D", "E"),
    val proximo: Int = 0,
    val sessoes: List<Sessao> = emptyList(),
    val atual: Sessao? = null,
    val microciclo: Int = 1,
)

fun norm(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9 ]+"), " ")
        .replace(Regex("\\s+"), " ").trim()

fun chave(ex: Exercicio, i: Int) = "${ex.nome}#$i"

fun fmtKg(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** "01:30" -> 90; "AUTOSUGERIDO" -> 90. */
fun descansoSegundos(s: String): Int {
    val m = Regex("(\\d+):(\\d+)").find(s) ?: return 90
    return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
}

class TreinoViewModel(app: Application) : AndroidViewModel(app) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val arquivo = File(app.filesDir, "estado.json")

    val plano: Plano = app.assets.open("plano.json").bufferedReader().use { json.decodeFromString(it.readText()) }
    private val historico: Map<String, List<HistItem>> =
        app.assets.open("historico.json").bufferedReader().use { json.decodeFromString(it.readText()) }

    var estado by mutableStateOf(carregar())
        private set

    private fun carregar(): Estado = try {
        if (arquivo.exists()) json.decodeFromString(arquivo.readText()) else Estado()
    } catch (_: Exception) {
        Estado()
    }

    private fun salvar(novo: Estado) {
        estado = novo
        try {
            val tmp = File(arquivo.parentFile, "estado.json.tmp")
            tmp.writeText(json.encodeToString(Estado.serializer(), novo))
            tmp.renameTo(arquivo)
        } catch (_: Exception) {
        }
    }

    fun treino(letra: String): Treino? = plano.treinos.firstOrNull { it.letra == letra }

    val sugerido: String
        get() = estado.sequencia.getOrNull(estado.proximo % estado.sequencia.size.coerceAtLeast(1)) ?: "A"

    fun iniciar(letra: String) {
        val atual = estado.atual
        if (atual != null && atual.letra == letra) return
        salvar(estado.copy(atual = Sessao(id = System.currentTimeMillis(), letra = letra, inicio = System.currentTimeMillis(), microciclo = estado.microciclo)))
    }

    fun descartarAtual() = salvar(estado.copy(atual = null))

    fun setCarga(chave: String, valor: String) {
        val a = estado.atual ?: return
        salvar(estado.copy(atual = a.copy(cargas = a.cargas + (chave to valor))))
    }

    fun alternarFeito(chave: String) {
        val a = estado.atual ?: return
        val f = if (chave in a.feitos) a.feitos - chave else a.feitos + chave
        salvar(estado.copy(atual = a.copy(feitos = f)))
    }

    fun setMaquina(nome: String, valor: String) {
        val a = estado.atual ?: return
        salvar(estado.copy(atual = a.copy(maquinas = a.maquinas + (nome to valor.trim()))))
    }

    /** Vincula (ou corrige) a máquina de um exercício em um treino já salvo. */
    fun setMaquinaSessao(id: Long, nome: String, valor: String) {
        salvar(estado.copy(sessoes = estado.sessoes.map { if (it.id == id) it.copy(maquinas = it.maquinas + (nome to valor.trim())) else it }))
    }

    /** Máquina do exercício: a escolhida nesta sessão ou, por padrão, a última usada. */
    fun maquinaDe(ex: Exercicio): String =
        estado.atual?.maquinas?.get(ex.nome) ?: ultimaMaquina(ex.nome).orEmpty()

    fun ultimaMaquina(nome: String): String? =
        estado.sessoes.asReversed().firstNotNullOfOrNull { it.maquinas[nome]?.takeIf { m -> m.isNotBlank() } }

    /** Marcas já usadas (mais recentes primeiro), para sugerir sem digitar. */
    fun maquinasUsadas(nome: String): List<String> {
        val todas = estado.sessoes.asReversed().flatMap { s -> s.maquinas.entries.sortedBy { if (it.key == nome) 0 else 1 }.map { it.value } }
        return todas.filter { it.isNotBlank() }.distinctBy { norm(it) }.take(8)
    }

    /** Já treinou este exercício nesta máquina? */
    fun temHistoricoNaMaquina(ex: Exercicio, maquina: String): Boolean =
        maquina.isBlank() || estado.sessoes.any { norm(it.maquinas[ex.nome].orEmpty()) == norm(maquina) && it.cargas.keys.any { k -> k.startsWith(ex.nome + "#") } }

    fun finalizar(relato: String = "") {
        val a0 = estado.atual ?: return
        // Quem treinou sem trocar a máquina fica registrado com a última usada.
        val usados = (a0.cargas.keys + a0.feitos).map { it.substringBefore("#") }.toSet()
        val padrao = usados.filter { it !in a0.maquinas }.mapNotNull { n -> ultimaMaquina(n)?.let { n to it } }.toMap()
        val a = a0.copy(maquinas = a0.maquinas + padrao)
        val fim = a.copy(fim = System.currentTimeMillis(), relato = relato.trim())
        val seq = estado.sequencia
        val pos = seq.indexOf(a.letra)
        val prox = if (pos >= 0) (pos + 1) % seq.size else estado.proximo
        // Uma volta completa pela sequência fecha o microciclo.
        val fechou = pos >= 0 && pos + 1 >= seq.size
        salvar(estado.copy(sessoes = estado.sessoes + fim, atual = null, proximo = prox, microciclo = estado.microciclo + if (fechou) 1 else 0))
    }

    val totalMicrociclos: Int get() = plano.microciclos.size.coerceAtLeast(1)
    fun microciclo(n: Int): Microciclo? = plano.microciclos.firstOrNull { it.n == n }
    val metaAtual: Microciclo? get() = microciclo(estado.microciclo.coerceAtMost(totalMicrociclos))
    /** Aviso do microciclo que acabou de fechar (ex.: enviar fotos e relatório), até o primeiro treino do novo. */
    val avisoPendente: String?
        get() = if (estado.sessoes.none { it.microciclo == estado.microciclo }) microciclo(estado.microciclo - 1)?.aviso else null

    /** Carga sugerida (meio da faixa de progressão, em múltiplos de 0,5 kg) quando a meta do microciclo é aumentar. */
    fun cargaSugerida(ex: Exercicio, i: Int): String? {
        val m = metaAtual ?: return null
        if (m.pctMax <= 0) return null
        val base = ultimaCarga(ex, i)?.toDoubleOrNull() ?: return null
        return fmtKg(Math.round(base * (1 + (m.pctMin + m.pctMax) / 200) * 2) / 2.0)
    }

    /** Faixa de carga sugerida quando a meta do microciclo é progredir em %, sobre a última carga. */
    fun faixaSugerida(ex: Exercicio, i: Int): String? {
        val m = metaAtual ?: return null
        if (m.pctMax <= 0) return null
        val base = ultimaCarga(ex, i)?.toDoubleOrNull() ?: return null
        fun r(v: Double) = fmtKg(Math.round(v * 2) / 2.0)
        return "${r(base * (1 + m.pctMin / 100))}–${r(base * (1 + m.pctMax / 100))} kg"
    }

    fun moverSequencia(i: Int, delta: Int) {
        val seq = estado.sequencia.toMutableList()
        val j = i + delta
        if (j !in seq.indices) return
        val sugeridaLetra = sugerido
        seq[i] = seq[j].also { seq[j] = seq[i] }
        salvar(estado.copy(sequencia = seq, proximo = seq.indexOf(sugeridaLetra).coerceAtLeast(0)))
    }

    fun definirProximo(letra: String) {
        val p = estado.sequencia.indexOf(letra)
        if (p >= 0) salvar(estado.copy(proximo = p))
    }

    fun apagarSessao(id: Long) = salvar(estado.copy(sessoes = estado.sessoes.filterNot { it.id == id }))

    /** Carga da última vez: sessões do app primeiro; depois os treinos antigos. */
    fun ultimaCarga(ex: Exercicio, i: Int): String? {
        // Primeiro a última carga na mesma máquina; se nunca treinou nela, a última em qualquer máquina.
        val m = norm(maquinaDe(ex))
        if (m.isNotEmpty()) for (s in estado.sessoes.asReversed()) {
            if (norm(s.maquinas[ex.nome].orEmpty()) != m) continue
            val v = s.cargas[chave(ex, i)] ?: s.cargas.entries.lastOrNull { it.key.startsWith(ex.nome + "#") && it.value.isNotBlank() }?.value
            if (!v.isNullOrBlank()) return v
        }
        for (s in estado.sessoes.asReversed()) {
            val v = s.cargas[chave(ex, i)]
            if (!v.isNullOrBlank()) return v
        }
        for (s in estado.sessoes.asReversed()) {
            val v = s.cargas.entries.lastOrNull { it.key.startsWith(ex.nome + "#") && it.value.isNotBlank() }?.value
            if (v != null) return v
        }
        val h = historico[norm(ex.nome)]?.lastOrNull() ?: return null
        val c = h.cargas.getOrNull(i) ?: h.cargas.lastOrNull() ?: return null
        return fmtKg(c)
    }

    /** Maior carga de cada treino do exercício: blocos antigos primeiro, depois as sessões do app. */
    fun evolucao(nome: String): List<Pair<String, Double>> {
        val fmt = java.text.SimpleDateFormat("dd/MM", java.util.Locale("pt", "BR"))
        val out = mutableListOf<Pair<String, Double>>()
        historico[norm(nome)]?.forEach { h -> h.cargas.maxOrNull()?.let { out += "T${h.bloco}·M${h.micro}" to it } }
        estado.sessoes.forEach { s ->
            val m = s.cargas.entries.filter { it.key.startsWith("$nome#") }.mapNotNull { it.value.toDoubleOrNull() }.maxOrNull()
            if (m != null) out += fmt.format(java.util.Date(s.inicio)) to m
        }
        return out
    }
}
