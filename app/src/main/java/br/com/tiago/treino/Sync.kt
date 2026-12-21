package br.com.tiago.treino

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Texto de situação do backup, mostrado no Perfil. */
object SyncStatus {
    var texto by mutableStateOf("Entre para ativar o backup")
}

fun Sessao.paraMapa(): Map<String, Any?> = mapOf(
    "id" to id, "letra" to letra, "inicio" to inicio, "fim" to fim, "cargas" to cargas, "feitos" to feitos,
    "microciclo" to microciclo.toLong(), "relato" to relato, "maquinas" to maquinas,
)

fun mapaParaSessao(m: Map<String, Any?>): Sessao? = try {
    fun mapa(x: Any?) = (x as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value.toString() }.orEmpty()
    Sessao(
        id = (m["id"] as Number).toLong(), letra = m["letra"] as String, inicio = (m["inicio"] as Number).toLong(),
        fim = (m["fim"] as? Number)?.toLong(), cargas = mapa(m["cargas"]),
        feitos = (m["feitos"] as? List<*>)?.map { it.toString() }.orEmpty(),
        microciclo = (m["microciclo"] as? Number)?.toInt() ?: 1, relato = m["relato"] as? String ?: "", maquinas = mapa(m["maquinas"]),
    )
} catch (_: Exception) {
    null
}
