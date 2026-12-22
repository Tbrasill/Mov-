package br.com.tiago.treino

import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.Instant
import java.time.ZoneId

internal enum class RecursoMi(val titulo: String, val descricao: String, val permissao: String) {
    CARDIO("Cardio", "Exercícios aeróbicos no calendário e na meta semanal", "android.permission.health.READ_EXERCISE"),
    PULSO("Frequência cardíaca", "Média e pico por dia e por treino", "android.permission.health.READ_HEART_RATE"),
    SONO("Sono", "Horário e duração das sessões por dia de despertar", "android.permission.health.READ_SLEEP"),
    PASSOS("Passos", "Contagem de passos registrada pelo relógio", "android.permission.health.READ_STEPS"),
    DISTANCIA("Distância", "Quilômetros registrados", "android.permission.health.READ_DISTANCE"),
    CALORIAS("Calorias ativas", "Energia em atividade, em kcal", "android.permission.health.READ_ACTIVE_CALORIES_BURNED")
}

internal fun ArquivosConta.escolhasMi(): Set<RecursoMi> = runCatching {
    val nomes = miFitness.readLines().toSet()
    RecursoMi.entries.filterTo(mutableSetOf()) { it.name in nomes }
}.getOrDefault(emptySet())

internal fun ArquivosConta.salvarMi(opcoes: Set<RecursoMi>) {
    gravar(miFitness, opcoes.joinToString("\n") { it.name })
}

internal fun Set<RecursoMi>.permitidas(acessos: Set<String>) =
    filterTo(mutableSetOf()) { it.permissao in acessos }

internal fun Set<RecursoMi>.permissoesPendentes(acessos: Set<String>) =
    mapTo(mutableSetOf()) { it.permissao } - acessos

internal fun tipoMi(tipo: Int): String? = when (tipo) {
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Esteira"
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Corrida"
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Caminhada"
    ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Trilha"
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Bicicleta"
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Bicicleta indoor"
    ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elíptico"
    ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING,
    ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> "Escada"
    ExerciseSessionRecord.EXERCISE_TYPE_ROWING,
    ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Remo"
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Natação"
    ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
    else -> null
}

internal data class Aerobico(val periodo: PeriodoMi, val tipo: String, val sessaoId: Long? = null) {
    val dia = diaIso(periodo.inicio)
    val minutos = ((periodo.fim - periodo.inicio) / 60_000).toInt()
}

// Horários sobrepostos ficam com o registro mais longo. Nenhuma alteração em Estado.
internal fun semSobreposicao(periodos: List<PeriodoMi>): List<PeriodoMi> {
    val unicos = mutableListOf<PeriodoMi>()
    for (p in periodos.sortedByDescending { it.fim - it.inicio }) {
        if (p.fim > p.inicio && unicos.none { it.intersecao(p) != null }) unicos.add(p)
    }
    return unicos.sortedBy { it.inicio }
}

internal fun cardioVisivel(atividades: List<Aerobico>, estado: Estado): List<Aerobico> {
    val periodos = atividades.associateBy { it.periodo }
    val manuais = estado.cardios.groupBy { diaIso(it.quando) }
    val horarios = estado.sessoes.mapNotNull { s -> s.periodoMi()?.let { s to it } }
    val vinculados = estado.cardios.mapNotNull { it.sessaoId }.toSet()
    return semSobreposicao(periodos.keys.toList()).mapNotNull { periodo ->
        val atividade = periodos.getValue(periodo)
        val dia = atividade.dia
        val simultaneas = horarios.filter { it.second.intersecao(periodo) != null }.map { it.first }
        val treino = if (simultaneas.isNotEmpty()) simultaneas.singleOrNull()
        else estado.sessoes.singleOrNull { diaIso(it.inicio) == dia }?.takeIf { s ->
            val janela = s.periodoMi() ?: return@takeIf false
            periodo.inicio <= janela.fim + 3_600_000 && periodo.fim >= janela.inicio - 3_600_000
        }
        if (treino?.id in vinculados || simultaneas.any { it.id in vinculados } || manuais[dia].orEmpty().any {
            it.minutos == 0 || it.sessaoId == null || treino == null || it.sessaoId == treino.id
        }) null else atividade.copy(sessaoId = treino?.id)
    }
}

internal fun diaLocal(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun PeriodoMi.legendaSemana(segunda: java.time.LocalDate): String {
    val de = maxOf(segunda, diaLocal(inicio))
    val ate = minOf(segunda.plusDays(6), diaLocal(fim))
    if (de > ate) return "Somente lançamentos manuais. Semana fora dos 7 dias do Mi Fitness."
    val data = java.time.format.DateTimeFormatter.ofPattern("dd/MM")
    val datas = if (de == ate) de.format(data) else "${de.format(data)} a ${ate.format(data)}"
    val fonte = if (de > segunda) "Mi Fitness parcial" else "Mi Fitness"
    return "$fonte · $datas. Lançamentos manuais da semana incluídos."
}

internal fun janelaDia(ms: Long): PeriodoMi {
    val dia = diaLocal(ms)
    val zona = ZoneId.systemDefault()
    return PeriodoMi(dia.atStartOfDay(zona).toInstant().toEpochMilli(),
        dia.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli())
}
