package br.com.tiago.treino

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import kotlin.math.roundToInt
import kotlin.reflect.KClass

internal const val XIAOMI = "com.xiaomi.wearable"
internal data class PeriodoMi(val inicio: Long, val fim: Long) {
    fun intersecao(outro: PeriodoMi): PeriodoMi? =
        PeriodoMi(maxOf(inicio, outro.inicio), minOf(fim, outro.fim)).takeIf { it.inicio < it.fim }
}

internal fun Sessao.periodoMi(agora: Long = System.currentTimeMillis()): PeriodoMi? {
    val ate = fim ?: return null
    if (inicio <= 0 || ate > agora || ate - inicio > 6 * 3_600_000L) return null
    if (inicio !in (id - 60_000)..(id + 60_000) || ate <= inicio) return null
    return PeriodoMi(inicio, ate)
}

internal class PulsoMi(private val periodo: PeriodoMi) {
    private var soma = 0L
    private var total = 0L
    private var pico = 0L

    fun incluir(origem: String, instante: Long, bpm: Long) {
        if (origem != XIAOMI || instante !in periodo.inicio until periodo.fim || bpm <= 0) return
        soma += bpm
        total++
        pico = maxOf(pico, bpm)
    }

    fun resumo() = if (total == 0L) "Sem batimentos compartilhados nesse horário."
        else "Média ${(soma.toDouble() / total).roundToInt()} bpm · Pico $pico bpm"
}

internal suspend fun <T : Record> HealthConnectClient.lerMi(
    tipo: KClass<T>, periodo: PeriodoMi, receber: (T) -> Unit,
) {
    var pagina: String? = null
    do {
        val resposta = readRecords(ReadRecordsRequest(
            recordType = tipo,
            timeRangeFilter = TimeRangeFilter.between(
                Instant.ofEpochMilli(periodo.inicio), Instant.ofEpochMilli(periodo.fim)
            ),
            dataOriginFilter = setOf(DataOrigin(XIAOMI)),
            pageToken = pagina,
        ))
        resposta.records.forEach {
            if (it.metadata.dataOrigin.packageName == XIAOMI) receber(it)
        }
        pagina = resposta.pageToken
    } while (pagina != null)
}
