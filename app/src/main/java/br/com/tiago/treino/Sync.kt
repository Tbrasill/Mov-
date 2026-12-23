package br.com.tiago.treino

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Texto de situação do backup, mostrado no Perfil. */
object SyncStatus {
    var texto by mutableStateOf("Entre para ativar o backup")
}

fun Sessao.paraMapa(): Map<String, Any?> = mapOf(
    "id" to id, "letra" to letra, "inicio" to inicio, "fim" to fim, "cargas" to cargas, "feitos" to feitos,
    "microciclo" to microciclo.toLong(), "relato" to relato, "maquinas" to maquinas, "reps" to reps,
) + listOfNotNull(
    // Só vão quando usados: assim uma sessão sem técnica ou marcação continua no formato anterior.
    partes.takeIf { it.isNotEmpty() }?.let { p -> "partes" to p.mapValues { (_, l) -> l.map { mapOf("kg" to it.kg, "reps" to it.reps) } } },
    ajustes.takeIf { it.isNotEmpty() }?.let { "ajustes" to it },
)

fun mapaParaSessao(m: Map<String, Any?>): Sessao? = try {
    fun mapa(x: Any?) = (x as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value.toString() }.orEmpty()
    Sessao(
        id = (m["id"] as Number).toLong(), letra = m["letra"] as String, inicio = (m["inicio"] as Number).toLong(),
        fim = (m["fim"] as? Number)?.toLong(), cargas = mapa(m["cargas"]),
        feitos = (m["feitos"] as? List<*>)?.map { it.toString() }.orEmpty(),
        microciclo = (m["microciclo"] as? Number)?.toInt() ?: 1, relato = m["relato"] as? String ?: "", maquinas = mapa(m["maquinas"]), reps = mapa(m["reps"]),
        partes = (m["partes"] as? Map<*, *>)?.entries?.associate { (k, v) ->
            k.toString() to (v as? List<*>).orEmpty().mapNotNull { p ->
                (p as? Map<*, *>)?.let { Parte(it["kg"]?.toString().orEmpty(), it["reps"]?.toString().orEmpty()) }
            }
        }.orEmpty(),
        ajustes = mapa(m["ajustes"]),
    )
} catch (_: Exception) {
    null
}

/** Lê o plano do aluno e os bancos (exercícios e técnicas) do Firestore e monta o mesmo modelo usado pelo app. */
suspend fun baixarPlano(db: FirebaseFirestore, planoId: String): Plano {
    fun lista(x: Any?) = (x as? List<*>)?.map { it.toString() }.orEmpty()
    val ref = db.collection("planos").document(planoId)
    val p = ref.get(Source.SERVER).await()
    check(p.exists()) { "plano inexistente" }
    val treinosDocs = ref.collection("treinos").get(Source.SERVER).await().documents
    val exs = db.collection("exercicios").get(Source.SERVER).await().documents.associateBy { it.id }
    val tecs = db.collection("tecnicas").get(Source.SERVER).await().documents.associateBy { it.id }
    val trei = db.collection("treinadores").document(p.getString("treinadorId") ?: "gabriel").get(Source.SERVER).await()
    val treinos = treinosDocs.sortedBy { it.getString("letra") }.map { t ->
        val itens = (t.get("itens") as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.sortedBy { (it["ordem"] as? Number)?.toInt() ?: 0 }
        Treino(
            letra = t.getString("letra") ?: t.id, nome = t.getString("nome") ?: "", nota = lista(t.get("nota")),
            exercicios = itens.mapNotNull { m ->
                val ex = exs[m["exercicioId"] as? String] ?: return@mapNotNull null
                val tec = (m["tecnicaId"] as? String)?.let { tecs[it] }
                Exercicio(
                    nome = ex.getString("nome") ?: return@mapNotNull null, grupo = ex.getString("grupo").orEmpty(),
                    series = lista(m["series"]), tempo = m["tempo"] as? String, descanso = m["descanso"] as? String ?: "00:00",
                    tecnica = tec?.getString("nome"), notas = lista(m["notas"]), carga = m["carga"] as? Boolean ?: true,
                    videos = lista(ex.get("videos")), tecnicaVideos = lista(tec?.get("videos")),
                )
            },
        )
    }
    check(treinos.isNotEmpty()) { "plano sem treinos" }
    val micro = (p.get("microciclos") as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map { m ->
        Microciclo(
            n = (m["n"] as Number).toInt(), meta = m["meta"] as? String ?: "", pctMin = (m["pctMin"] as? Number)?.toDouble() ?: 0.0,
            pctMax = (m["pctMax"] as? Number)?.toDouble() ?: 0.0, aviso = m["aviso"] as? String,
        )
    }.sortedBy { it.n }
    return Plano(
        treinador = trei.getString("nome").orEmpty(), cref = trei.getString("cref").orEmpty(), observacoesGerais = lista(p.get("observacoesGerais")),
        planejamento = p.getString("planejamento").orEmpty(), treinos = treinos, microciclos = micro,
    )
}

fun Cardio.paraMapa(): Map<String, Any?> = mapOf("id" to id, "quando" to quando, "minutos" to minutos.toLong(), "sessaoId" to sessaoId, "tipo" to tipo)

fun mapaParaCardio(m: Map<*, *>?): Cardio? {
    val id = (m?.get("id") as? Number)?.toLong() ?: return null
    return Cardio(id, (m["quando"] as? Number)?.toLong() ?: return null, (m["minutos"] as? Number)?.toInt() ?: return null, (m["sessaoId"] as? Number)?.toLong(), m["tipo"] as? String ?: "")
}
