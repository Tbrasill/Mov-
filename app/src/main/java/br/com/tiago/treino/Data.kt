package br.com.tiago.treino

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import androidx.lifecycle.viewModelScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    /** Repetições feitas em cada série (opcional; mesma chave das cargas). */
    val reps: Map<String, String> = emptyMap(),
    /** Drops, pausas ou blocos da série com técnica (mesma chave). */
    val partes: Map<String, List<Parte>> = emptyMap(),
    /** Marcação da série para o próximo treino (mesma chave). */
    val ajustes: Map<String, String> = emptyMap(),
)

/** Cardio em minutos: avulso num dia ou ligado a um treino (`sessaoId`). Não conta série nem mexe na sequência. */
@Serializable
data class Cardio(val id: Long, val quando: Long, val minutos: Int, val sessaoId: Long? = null, val tipo: String = "")

val TIPOS_CARDIO = listOf("Esteira", "Bicicleta indoor", "Pular corda", "Elíptico", "Escada", "Remo", "Caminhada", "Corrida", "Natação", "Outro")

@Serializable
data class Estado(
    val sequencia: List<String> = listOf("A", "B", "C", "D", "E"),
    val proximo: Int = 0,
    val sessoes: List<Sessao> = emptyList(),
    val atual: Sessao? = null,
    val microciclo: Int = 1,
    /** Carimbo da última alteração local (decide quem vence na sincronização). */
    val atualizadoEm: Long = 0,
    /** Treinos apagados que ainda precisam ser apagados no Firebase. */
    val apagadas: List<Long> = emptyList(),
    val cardios: List<Cardio> = emptyList(),
    /** Ids de cardios excluídos, para não voltarem na sincronização. */
    val cardiosApagados: List<Long> = emptyList(),
    /** Motivo de um dia sem treino (chave yyyy-MM-dd; "" = removido). */
    val motivos: Map<String, String> = emptyMap(),
)

internal fun Estado.treinoSugerido(): String {
    if (sequencia.isEmpty()) return "A"
    val inicio = proximo.coerceAtLeast(0) % sequencia.size
    val concluidos = sessoes.asSequence()
        .filter { it.microciclo == microciclo }
        .map { it.letra }
        .toSet()

    // O histórico e o índice de continuidade podem vir de sincronizações diferentes.
    return sequencia.indices.asSequence()
        .map { sequencia[(inicio + it) % sequencia.size] }
        .firstOrNull { it !in concluidos }
        ?: sequencia[inicio]
}

/** Meta de cardio do plano do Gabriel: minutos por semana. */
const val META_CARDIO_SEMANA = 180
val MOTIVOS = listOf("Descanso", "Dor", "Doença", "Viagem")

fun diaIso(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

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

/** Mesmo horário de `base`, no dia informado (mês de 0 a 11). */
fun noDia(base: Long, ano: Int, mes: Int, dia: Int): Long =
    java.util.Calendar.getInstance().apply { timeInMillis = base; set(ano, mes, dia) }.timeInMillis

class TreinoViewModel(
    app: Application,
    private val titular: String,
    val arquivos: ArquivosConta,
    estadoInicial: Estado,
) : AndroidViewModel(app) {
    // Só a rota sobrevive à recriação da atividade. Nunca gravar no Estado do treino.
    internal var caminhoPerfil: List<PaginaPerfil> = emptyList()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val arquivo = arquivos.estado

    private val arquivoPlano = arquivos.plano
    private val planoAssets: Plano = app.assets.open("plano.json").bufferedReader().use { json.decodeFromString(it.readText()) }

    /** Plano: o último baixado do Firestore (guardado no celular) ou, na primeira vez/sem conexão, o que vem no app. */
    var plano by mutableStateOf(
        try { if (arquivoPlano.exists()) json.decodeFromString<Plano>(arquivoPlano.readText()) else planoAssets } catch (_: Exception) { planoAssets }
    )
        private set
    private val historico: Map<String, List<HistItem>> =
        app.assets.open("historico.json").bufferedReader().use { json.decodeFromString(it.readText()) }

    var estado by mutableStateOf(estadoInicial)
        private set

    private fun salvar(nova: Estado, carimbar: Boolean = true) {
        val novo = if (carimbar) nova.copy(atualizadoEm = System.currentTimeMillis()) else nova
        estado = novo
        if (carimbar) agendarEnvio()
        try {
            arquivos.gravar(arquivo, json.encodeToString(Estado.serializer(), novo))
        } catch (e: Exception) {
            registrarFalha(Falha.SALVAR_ESTADO, e)
            SyncStatus.texto = "Falha ao salvar no aparelho. Confira o espaço disponível."
        }
    }

    // ---- Backup no Firestore (banco `geral`): o arquivo local manda; o Firebase espelha em segundo plano ----
    private val db by lazy { FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "geral") }
    private var reconciliado = false
    private var tarefaSync: Job? = null
    private var debounce: Job? = null
    private var aviso: Job? = null
    private val enviados = mutableMapOf<Long, Int>()
    private var hashUsuario = 0
    private var planoIdAtual: String? = null
    private val auth = FirebaseAuth.getInstance()
    private fun uid() = auth.currentUser?.takeIf { it.isEmailVerified && it.uid == titular }?.uid

    internal suspend fun planoDiario(): Pair<PlanoDiario, Boolean> {
        val conta = checkNotNull(uid())
        val doc = db.collection("planos").document("alimentacao-$conta").get(Source.DEFAULT).await()
        check(uid() == conta && doc.getString("alunoId") == conta)
        val plano = Json.decodeFromString<PlanoDiario>(checkNotNull(doc.getString("diario")))
        return plano to doc.metadata.isFromCache
    }

    internal suspend fun notasPessoais(): List<String> {
        val conta = checkNotNull(uid())
        val doc = db.collection("planos").document("notas-alimentacao-$conta").get(Source.SERVER).await()
        check(uid() == conta && doc.getString("alunoId") == conta && !doc.metadata.isFromCache)
        return Json.decodeFromString<List<String>>(checkNotNull(doc.getString("notas")))
    }

    private val observarConta = FirebaseAuth.AuthStateListener {
        tarefaSync?.cancel()
        debounce?.cancel()
        aviso?.cancel()
        reconciliado = false
        enviados.clear()
        hashUsuario = 0
        if (uid() != null) iniciarSync()
    }

    init {
        auth.addAuthStateListener(observarConta)
    }

    override fun onCleared() {
        auth.removeAuthStateListener(observarConta)
        super.onCleared()
    }

    private fun iniciarSync() {
        tarefaSync?.cancel()
        tarefaSync = viewModelScope.launch {
            while (!reconciliado && uid() != null) {
                try {
                    reconciliar()
                    reconciliado = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        SyncStatus.texto = "Conta sem acesso ao backup. Os treinos continuam neste aparelho."
                        return@launch
                    }
                    registrarFalha(Falha.RECUPERAR_BACKUP, e)
                    SyncStatus.texto = "Sem conexão: o backup será feito quando a internet voltar."
                    delay(30_000)
                }
            }
            if (reconciliado && uid() != null) { enviar(); atualizarPlano() }
        }
    }

    private fun atualizarPlano() {
        val id = planoIdAtual ?: return
        viewModelScope.launch {
            try {
                val novo = baixarPlano(db, id)
                if (uid() == null) return@launch
                if (novo != plano) {
                    plano = novo
                    arquivos.gravar(arquivoPlano, json.encodeToString(Plano.serializer(), novo))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                registrarFalha(Falha.ATUALIZAR_PLANO, e)
            }
        }
    }

    private fun agendarEnvio() {
        if (uid() == null) return
        debounce?.cancel()
        debounce = viewModelScope.launch {
            delay(1200)
            if (reconciliado) enviar() else if (tarefaSync?.isActive != true) iniciarSync()
        }
    }

    /** Junta o que está no Firebase com o que está no celular (sem perder nada de nenhum dos lados). */
    private suspend fun reconciliar() {
        val u = uid() ?: return
        val ref = db.collection("usuarios").document(u)
        val doc = ref.get(Source.SERVER).await()
        check(doc.exists() && doc.getBoolean("ativo") != false && uid() == u)
        planoIdAtual = doc.getString("planoId")
        val remotas = ref.collection("sessoes").get(Source.SERVER).await().documents.mapNotNull { d -> d.data?.let { mapaParaSessao(it) } }
        check(uid() == u)
        val locais = estado.sessoes.associateBy { it.id }
        val apagadas = estado.apagadas.toSet()
        val uniao = (locais.values + remotas.filter { it.id !in locais && it.id !in apagadas }).sortedBy { it.inicio }
        // Cardios: união por id (nunca fica só com um lado), menos os excluídos.
        val cardiosFora = (estado.cardiosApagados + ((doc.get("cardiosApagados") as? List<*>)?.mapNotNull { (it as? Number)?.toLong() } ?: emptyList())).toSet()
        val remotos = (doc.get("cardios") as? List<*>)?.mapNotNull { mapaParaCardio(it as? Map<*, *>) } ?: emptyList()
        val cardios = (estado.cardios + remotos.filter { r -> estado.cardios.none { it.id == r.id } }).filter { it.id !in cardiosFora }.sortedBy { it.quando }
        // Motivos: união por dia; no conflito vence o lado mais recente.
        val motivosRem = (doc.get("motivos") as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value.toString() }.orEmpty()
        val motivos = if ((doc.getLong("atualizadoEm") ?: 0) > estado.atualizadoEm) estado.motivos + motivosRem else motivosRem + estado.motivos
        var novo = estado.copy(sessoes = uniao, cardios = cardios, cardiosApagados = cardiosFora.toList(), motivos = motivos)
        val remAt = doc.getLong("atualizadoEm") ?: 0
        if (remAt > estado.atualizadoEm) {
            novo = novo.copy(
                sequencia = (doc.get("sequencia") as? List<*>)?.map { it.toString() }?.takeIf { it.isNotEmpty() } ?: estado.sequencia,
                proximo = doc.getLong("proximo")?.toInt() ?: estado.proximo,
                microciclo = doc.getLong("microciclo")?.toInt() ?: estado.microciclo,
                atual = (doc.get("atual") as? Map<*, *>)?.let { m -> mapaParaSessao(m.entries.associate { it.key.toString() to it.value }) },
                atualizadoEm = remAt,
            )
        }
        salvar(novo, carimbar = false)
        remotas.forEach { enviados[it.id] = it.paraMapa().toString().hashCode() }
    }

    private fun enviar() {
        val user = auth.currentUser?.takeIf { it.uid == titular && it.isEmailVerified } ?: return
        if (!reconciliado) return
        val ref = db.collection("usuarios").document(user.uid)
        val e = estado
        val tarefas = mutableListOf<com.google.android.gms.tasks.Task<*>>()
        val campos = mapOf(
            "nome" to Perfil.nome(arquivos, user.displayName), "email" to user.email, "sequencia" to e.sequencia,
            "proximo" to e.proximo.toLong(), "microciclo" to e.microciclo.toLong(), "atualizadoEm" to e.atualizadoEm, "atual" to e.atual?.paraMapa(),
            "cardios" to e.cardios.map { it.paraMapa() }, "cardiosApagados" to e.cardiosApagados, "motivos" to e.motivos,
        )
        val h = campos.toString().hashCode()
        if (h != hashUsuario) {
            tarefas += ref.set(campos, SetOptions.mergeFields(campos.keys.toList()))
            hashUsuario = h
        }
        for (s in e.sessoes) {
            val hs = s.paraMapa().toString().hashCode()
            if (enviados[s.id] != hs) {
                tarefas += ref.collection("sessoes").document(s.id.toString()).set(s.paraMapa())
                enviados[s.id] = hs
            }
        }
        for (id in e.apagadas) tarefas += ref.collection("sessoes").document(id.toString()).delete()
        if (tarefas.isEmpty()) return
        SyncStatus.texto = "Enviando…"
        aviso?.cancel()
        aviso = viewModelScope.launch { delay(8000); SyncStatus.texto = "Aguardando conexão para enviar o backup." }
        Tasks.whenAll(tarefas).addOnSuccessListener {
            if (uid() == null) return@addOnSuccessListener
            aviso?.cancel()
            SyncStatus.texto = "Backup em dia · " + SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")).format(Date())
            if (e.apagadas.isNotEmpty()) salvar(estado.copy(apagadas = estado.apagadas - e.apagadas.toSet()), carimbar = false)
        }.addOnFailureListener {
            if (uid() == null) return@addOnFailureListener
            // whenAll encapsula a origem. Filtre os erros individuais antes de deduplicar.
            tarefas.asSequence().mapNotNull { tarefa -> tarefa.exception }
                .firstOrNull(::falhaInesperada)
                ?.let { causa -> registrarFalha(Falha.ENVIAR_BACKUP, causa) }
            aviso?.cancel()
            SyncStatus.texto = "Não foi possível enviar o backup (será tentado de novo)."
            hashUsuario = 0; enviados.clear()
        }
    }

    fun treino(letra: String): Treino? = plano.treinos.firstOrNull { it.letra == letra }

    val sugerido: String
        get() = estado.treinoSugerido()

    /** Treino desta letra já finalizado no microciclo atual (o mais recente). */
    fun feitoNoMicro(letra: String): Sessao? = estado.sessoes.lastOrNull { it.letra == letra && it.microciclo == estado.microciclo }

    /** Corrige o dia de um treino salvo, mantendo os horários. */
    fun mudarDia(id: Long, ano: Int, mes: Int, dia: Int) {
        val lista = estado.sessoes.map { s ->
            if (s.id != id) s else {
                val novo = noDia(s.inicio, ano, mes, dia)
                s.copy(inicio = novo, fim = s.fim?.let { it + (novo - s.inicio) })
            }
        }
        val cardios = estado.cardios.map { if (it.sessaoId == id) it.copy(quando = noDia(it.quando, ano, mes, dia)) else it }
        salvar(estado.copy(sessoes = lista.sortedBy { it.inicio }, cardios = cardios))
    }

    /** `quando` é o dia escolhido para o treino; o id continua sendo o momento real em que foi aberto. */
    fun iniciar(letra: String, quando: Long = System.currentTimeMillis()) {
        val atual = estado.atual
        if (atual != null && atual.letra == letra) return
        salvar(estado.copy(atual = Sessao(id = System.currentTimeMillis(), letra = letra, inicio = quando, microciclo = estado.microciclo), cardios = soltarCardios(atual?.id)))
    }

    fun descartarAtual() = salvar(estado.copy(atual = null, cardios = soltarCardios(estado.atual?.id)))

    /** O cardio de um treino descartado ou apagado continua registrado, como avulso. */
    private fun soltarCardios(sessao: Long?) = estado.cardios.map { if (sessao != null && it.sessaoId == sessao) it.copy(sessaoId = null) else it }

    /** `minutos` 0 = o aluno informou que não fez cardio no dia; um lançamento novo no mesmo dia substitui esse aviso. */
    fun novoCardio(quando: Long, minutos: Int, sessaoId: Long? = null, tipo: String = "") {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dia = fmt.format(Date(quando))
        val naoFiz = estado.cardios.filter { it.minutos == 0 && fmt.format(Date(it.quando)) == dia }.map { it.id }
        salvar(estado.copy(
            cardios = estado.cardios.filterNot { it.id in naoFiz } + Cardio(System.currentTimeMillis(), quando, minutos, sessaoId, tipo),
            cardiosApagados = estado.cardiosApagados + naoFiz,
        ))
    }

    fun mudarCardio(id: Long, minutos: Int, tipo: String = "") = salvar(estado.copy(cardios = estado.cardios.map { if (it.id == id) it.copy(minutos = minutos, tipo = tipo) else it }))

    fun apagarCardio(id: Long) = salvar(estado.copy(cardios = estado.cardios.filterNot { it.id == id }, cardiosApagados = estado.cardiosApagados + id))

    /** Grava a série inteira de uma vez, para o backup nunca levar meia série. */
    fun registrarSerie(chave: String, kg: String, reps: String, partes: List<Parte>) {
        val a = estado.atual ?: return
        val v = reps.filter { it.isDigit() }.take(3)
        salvar(estado.copy(atual = a.copy(
            cargas = if (kg.isBlank()) a.cargas - chave else a.cargas + (chave to kg),
            reps = if (v.isEmpty()) a.reps - chave else a.reps + (chave to v),
            partes = if (partes.isEmpty()) a.partes - chave else a.partes + (chave to partes),
            feitos = if (chave !in a.feitos) a.feitos + chave else a.feitos,
        )))
    }

    fun desmarcarSerie(chave: String) {
        val a = estado.atual ?: return
        salvar(estado.copy(atual = a.copy(cargas = a.cargas - chave, reps = a.reps - chave, partes = a.partes - chave, ajustes = a.ajustes - chave, feitos = a.feitos - chave)))
    }

    /** `marca` nula remove a marcação. */
    fun marcarAjuste(chave: String, marca: String?) {
        val a = estado.atual ?: return
        salvar(estado.copy(atual = a.copy(ajustes = if (marca == null) a.ajustes - chave else a.ajustes + (chave to marca))))
    }

    /** Última vez desta série: na máquina atual, se já treinou nela; senão em qualquer uma e, por fim, o histórico antigo. */
    internal fun anterior(ex: Exercicio, i: Int): Anterior {
        val k = chave(ex, i)
        val m = norm(maquinaDe(ex))
        val feitas = estado.sessoes.asReversed().filter { k in it.feitos || !it.cargas[k].isNullOrBlank() }
        val s = feitas.firstOrNull { m.isNotEmpty() && norm(it.maquinas[ex.nome].orEmpty()) == m } ?: feitas.firstOrNull()
        ?: return Anterior(kg = if (ex.carga) ultimaCarga(ex, i) else null)
        return Anterior(s.cargas[k]?.takeIf { it.isNotBlank() } ?: if (ex.carga) ultimaCarga(ex, i) else null, s.reps[k], s.partes[k].orEmpty(), s.ajustes[k])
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
        // A duração é o tempo real aberto, contado a partir do dia escolhido.
        // Treino registrado depois (outro dia): não há duração real para guardar.
        val duracao = if (diaIso(a.inicio) == diaIso(a.id)) a.inicio + (System.currentTimeMillis() - a.id) else null
        val fim = a.copy(fim = duracao, relato = relato.trim())
        // O aluno escolhe o treino que quiser: o microciclo só fecha quando todos da sequência foram feitos,
        // e um treino pulado continua sendo o sugerido.
        val seq = estado.sequencia
        val feitas = estado.sessoes.filter { it.microciclo == estado.microciclo }.map { it.letra }.toSet() + a.letra
        val fechou = seq.all { it in feitas }
        val atualIdx = estado.proximo.coerceIn(0, (seq.size - 1).coerceAtLeast(0))
        val prox = if (fechou) 0 else seq.indices.map { (atualIdx + it) % seq.size }.first { seq[it] !in feitas }
        salvar(estado.copy(sessoes = (estado.sessoes + fim).sortedBy { it.inicio }, atual = null, proximo = prox, microciclo = estado.microciclo + if (fechou) 1 else 0))
    }

    fun setMotivo(dia: String, motivo: String) = salvar(estado.copy(motivos = estado.motivos + (dia to motivo)))

    /** Data prevista para fechar o microciclo `n`, no ritmo de todos os treinos da sequência por semana. */
    fun previsaoMicro(n: Int = estado.microciclo): Long {
        val total = estado.sequencia.size.coerceAtLeast(1)
        val faltam = estado.sequencia.count { feitoNoMicro(it) == null }
        return java.util.Calendar.getInstance().apply {
            val hoje = diaIso(timeInMillis)
            if (estado.sessoes.none { diaIso(it.inicio) == hoje }) add(java.util.Calendar.DAY_OF_MONTH, -1)
            add(java.util.Calendar.DAY_OF_MONTH, (faltam * 7 + total - 1) / total + (n - estado.microciclo) * 7)
        }.timeInMillis
    }

    /** Texto para enviar ao treinador: semana do dia `ref` ou o microciclo (o último com treinos). */
    fun resumo(porMicrociclo: Boolean, ref: Long, aluno: String): String {
        val br = SimpleDateFormat("dd/MM", Locale("pt", "BR"))
        val micro = if (estado.sessoes.any { it.microciclo == estado.microciclo }) estado.microciclo else (estado.microciclo - 1).coerceAtLeast(1)
        val segunda = java.util.Calendar.getInstance().apply { timeInMillis = ref; add(java.util.Calendar.DAY_OF_MONTH, -((get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7)) }
        val semana = (0..6).map { i -> diaIso((segunda.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, i) }.timeInMillis) }
        val treinos = estado.sessoes.filter { if (porMicrociclo) it.microciclo == micro else diaIso(it.inicio) in semana }
        val de = if (porMicrociclo) treinos.firstOrNull()?.let { diaIso(it.inicio) } ?: semana.first() else semana.first()
        val ate = if (porMicrociclo) treinos.lastOrNull()?.let { diaIso(it.inicio) } ?: semana.last() else semana.last()
        fun br(iso: String) = iso.substring(8, 10) + "/" + iso.substring(5, 7)
        val t = StringBuilder("*Resumo de treino · $aluno*\n")
        t.append(if (porMicrociclo) "Microciclo $micro de $totalMicrociclos (${br(de)} a ${br(ate)})" else "Semana de ${br(de)} a ${br(ate)}")
        t.append("\nTreinos: ${treinos.size}\n")
        treinos.forEach { s ->
            val min = s.fim?.let { ((it - s.inicio) / 60000).toInt() }
            t.append("\n*${br.format(Date(s.inicio))} · Treino ${s.letra}* (${treino(s.letra)?.nome.orEmpty()}): ${s.feitos.size} séries")
            if (min != null) t.append(", $min min")
            t.append("\n")
            treino(s.letra)?.exercicios?.forEach { ex ->
                val cargas = ex.series.indices.mapNotNull { i ->
                    s.cargas[chave(ex, i)]?.takeIf { it.isNotBlank() }?.replace('.', ',')?.plus(
                        s.partes[chave(ex, i)].orEmpty().joinToString("") { p -> " + ${p.kg.ifBlank { "mesmo peso" }.replace('.', ',')} × ${p.reps}" }
                    )
                }
                if (cargas.isNotEmpty()) t.append("• ${ex.nome}: ${cargas.joinToString(" / ")} kg\n")
            }
            if (s.relato.isNotBlank()) t.append("Relato: ${s.relato}\n")
        }
        val feitos = estado.cardios.filter { diaIso(it.quando) in de..ate && it.minutos > 0 }
        t.append("\nCardio no período: ${feitos.sumOf { it.minutos }} min")
        if (!porMicrociclo) t.append(" (meta: $META_CARDIO_SEMANA min por semana)")
        if (feitos.isNotEmpty()) t.append(" · " + feitos.groupBy { it.tipo.ifEmpty { "Sem tipo" } }.entries.joinToString(", ") { (tipo, l) -> "${tipo.lowercase()} ${l.sumOf { it.minutos }}" })
        val motivos = estado.motivos.filter { (d, m) -> m.isNotEmpty() && d in de..ate && estado.sessoes.none { diaIso(it.inicio) == d } }
        if (motivos.isNotEmpty()) t.append("\nDias sem treino: " + motivos.toSortedMap().entries.joinToString(", ") { "${br(it.key)} (${it.value.lowercase()})" })
        return t.toString()
    }

    /** Exercícios cuja carga subiu no mês (mês de 0 a 11), comparando sempre na mesma máquina: nome, antes, depois. */
    fun subiramNoMes(ano: Int, mes: Int): List<Triple<String, Double, Double>> {
        val prefixo = "%04d-%02d".format(ano, mes + 1)
        data class Marca(val dia: String, val nome: String, val maquina: String, val carga: Double)
        val marcas = estado.sessoes.sortedBy { it.inicio }.flatMap { s ->
            s.cargas.entries.mapNotNull { (k, v) -> v.toDoubleOrNull()?.let { k.substringBefore("#") to it } }
                .groupBy({ it.first }, { it.second })
                .map { (nome, c) -> Marca(diaIso(s.inicio), nome, norm(s.maquinas[nome].orEmpty()), c.max()) }
        }
        return marcas.groupBy { it.nome to it.maquina }.mapNotNull { (chaveEx, lista) ->
            val noMes = lista.filter { it.dia.startsWith(prefixo) }
            if (noMes.isEmpty()) return@mapNotNull null
            val antes = (lista.lastOrNull { it.dia < prefixo } ?: noMes.first()).carga
            val depois = noMes.maxOf { it.carga }
            if (depois > antes) Triple(chaveEx.first, antes, depois) else null
        }.sortedByDescending { it.third - it.second }
    }

    val totalMicrociclos: Int get() = plano.microciclos.size.coerceAtLeast(1)
    fun microciclo(n: Int): Microciclo? = plano.microciclos.firstOrNull { it.n == n }
    val metaAtual: Microciclo? get() = microciclo(estado.microciclo.coerceAtMost(totalMicrociclos))
    /** Aviso do microciclo que acabou de fechar (ex.: enviar fotos e relatório), até o primeiro treino do novo. */
    val avisoPendente: String?
        get() = if (estado.sessoes.none { it.microciclo == estado.microciclo }) microciclo(estado.microciclo - 1)?.aviso else null

    /** Faixa de carga sugerida quando a meta do microciclo é progredir em %, sobre a última carga. */
    fun faixaSugerida(ex: Exercicio, i: Int): String? {
        val m = metaAtual ?: return null
        if (m.pctMax <= 0) return null
        val base = ultimaCarga(ex, i)?.toDoubleOrNull() ?: return null
        fun r(v: Double) = fmtKg(Math.round(v * 2) / 2.0)
        return "${r(base * (1 + m.pctMin / 100))}–${r(base * (1 + m.pctMax / 100))} kg"
    }

    fun apagarSessao(id: Long) = salvar(estado.copy(sessoes = estado.sessoes.filterNot { it.id == id }, apagadas = estado.apagadas + id, cardios = soltarCardios(id)))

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

    internal fun historicoCargas(nome: String) =
        registrosExercicio(nome, estado.sessoes, historico[norm(nome)].orEmpty())

    internal fun exerciciosAntigos() = historico.values.mapNotNull { itens ->
        itens.lastOrNull { it.nome.isNotBlank() && it.cargas.isNotEmpty() }?.nome
    }.sorted()
}
