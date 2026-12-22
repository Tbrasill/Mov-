package br.com.tiago.treino

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.*
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

internal data class DadosMi(
    val ativos: Set<RecursoMi> = emptySet(),
    val atividades: List<Aerobico> = emptyList(),
    val sono: List<PeriodoMi> = emptyList(),
    val medidas: Map<PeriodoMi, List<String>> = emptyMap(),
    val aviso: String? = null,
    val coberturaCardio: PeriodoMi? = null,
    val cardioSelecionado: Boolean = false,
    val atualizar: () -> Unit = {},
)

private class MedidasPeriodo(val janela: PeriodoMi) {
    val pulso = PulsoMi(janela)
    var km: Double? = null
    var passos: Long? = null
    var kcal: Double? = null
    fun contem(p: PeriodoMi) = p.inicio >= janela.inicio && p.fim <= janela.fim

    fun linhas(ativos: Set<RecursoMi>) = buildList {
        if (RecursoMi.PASSOS in ativos) add(passos?.let { "$it passos" } ?: "Sem passos registrados")
        if (RecursoMi.PULSO in ativos) add(pulso.resumo())
        if (RecursoMi.DISTANCIA in ativos) add(km?.let { "%.2f km".format(it) } ?: "Sem distância registrada")
        if (RecursoMi.CALORIAS in ativos) add(kcal?.let { "${it.roundToInt()} kcal ativas" } ?: "Sem calorias ativas registradas")
    }
}

private fun periodo(startTime: java.time.Instant, endTime: java.time.Instant) = PeriodoMi(startTime.toEpochMilli(), endTime.toEpochMilli())

internal suspend fun HealthConnectClient.atualizarMi(
    escolhas: Set<RecursoMi>, treino: Sessao?, agora: Long = System.currentTimeMillis()
): DadosMi {
    val permitidos = escolhas.permitidas(permissionController.getGrantedPermissions())
    val ativos = permitidos.toMutableSet()
    val hoje = diaLocal(agora)
    val dias = (0L..6L).map {
        janelaDia(hoje.minusDays(it).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
    val semana = PeriodoMi(dias.last().inicio, agora)
    val janelaTreino = treino?.periodoMi(agora)?.takeIf { it.inicio >= semana.inicio }
    if (treino != null && janelaTreino == null) {
        return DadosMi(aviso = "Mi Fitness · Disponível para treinos dos últimos 7 dias com horário original e duração de até 6 horas.")
    }
    val janelaCardio = if (janelaTreino == null) semana else PeriodoMi(
        maxOf(semana.inicio, janelaTreino.inicio - 3_600_000),
        minOf(agora, janelaTreino.fim + 3_600_000)
    )
    val atividades = mutableListOf<Aerobico>()
    val sono = mutableListOf<PeriodoMi>()
    suspend fun ler(recurso: RecursoMi, bloco: suspend () -> Unit) {
        if (recurso !in ativos) return
        try {
            bloco()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ativos.remove(recurso)
        }
    }
    ler(RecursoMi.CARDIO) {
        lerMi(ExerciseSessionRecord::class, janelaCardio) {
            val p = periodo(it.startTime, it.endTime)
            val tipo = tipoMi(it.exerciseType)
            if (tipo != null && p.inicio >= semana.inicio && p.fim <= agora &&
                p.fim - p.inicio in 60_000L..24 * 3_600_000L) atividades.add(Aerobico(p, tipo))
        }
    }
    if (treino == null) ler(RecursoMi.SONO) {
        // Buscar também a noite que começou antes do primeiro dia visível.
        lerMi(SleepSessionRecord::class, PeriodoMi(semana.inicio - 86_400_000, agora)) {
            val p = periodo(it.startTime, it.endTime)
            if (p.fim in semana.inicio..agora) sono.add(p)
        }
    }
    val cardios = atividades.filter { RecursoMi.CARDIO in ativos }
    val intervalos = if (treino == null) dias else listOfNotNull(janelaTreino)
    val medidas = (intervalos + if (treino == null) cardios.map { it.periodo } else emptyList()).distinct().map { MedidasPeriodo(it) }
    val janela = if (treino == null) semana else janelaTreino
    if (janela != null) {
        ler(RecursoMi.PASSOS) {
            lerMi(StepsRecord::class, janela) { r ->
                val p = periodo(r.startTime, r.endTime)
                for (m in medidas) if (m.contem(p)) m.passos = (m.passos ?: 0L) + r.count
            }
        }
        ler(RecursoMi.PULSO) {
            lerMi(HeartRateRecord::class, janela) { registro ->
                for (m in medidas) {
                    if (m.janela.intersecao(periodo(registro.startTime, registro.endTime)) == null) continue
                    registro.samples.forEach {
                        m.pulso.incluir(registro.metadata.dataOrigin.packageName, it.time.toEpochMilli(), it.beatsPerMinute)
                    }
                }
            }
        }
        ler(RecursoMi.DISTANCIA) {
            lerMi(DistanceRecord::class, janela) { r ->
                val p = periodo(r.startTime, r.endTime)
                for (m in medidas) if (m.contem(p)) m.km = (m.km ?: 0.0) + r.distance.inKilometers
            }
        }
        ler(RecursoMi.CALORIAS) {
            lerMi(ActiveCaloriesBurnedRecord::class, janela) { r ->
                val p = periodo(r.startTime, r.endTime)
                for (m in medidas) if (m.contem(p)) m.kcal = (m.kcal ?: 0.0) + r.energy.inKilocalories
            }
        }
    }
    ativos.retainAll(escolhas.permitidas(permissionController.getGrantedPermissions()))
    return DadosMi(
        ativos,
        cardios.filter { RecursoMi.CARDIO in ativos },
        if (RecursoMi.SONO in ativos) semSobreposicao(sono) else emptyList(),
        medidas.associate { it.janela to it.linhas(ativos) },
        if (ativos != escolhas) "Alguns dados estão indisponíveis. Confira as permissões no Perfil." else null,
        coberturaCardio = janelaCardio.takeIf { RecursoMi.CARDIO in ativos }
    )
}
