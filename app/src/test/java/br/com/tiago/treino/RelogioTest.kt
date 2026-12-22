package br.com.tiago.treino

import androidx.health.connect.client.records.ExerciseSessionRecord
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.ZoneId

class RelogioTest {
    @Test fun solicitaEmLoteSomenteOQueFalta() {
        val selecionados = setOf(RecursoMi.CARDIO, RecursoMi.PULSO, RecursoMi.PASSOS)
        val ativos = setOf(RecursoMi.CARDIO.permissao, RecursoMi.SONO.permissao)
        assertEquals(setOf(RecursoMi.PULSO.permissao, RecursoMi.PASSOS.permissao),
            selecionados.permissoesPendentes(ativos))
        assertEquals(setOf(RecursoMi.CARDIO), selecionados.permitidas(ativos))
        assertTrue(emptySet<RecursoMi>().permissoesPendentes(ativos).isEmpty())
        assertTrue(selecionados.permissoesPendentes(RecursoMi.entries.map { it.permissao }.toSet()).isEmpty())
    }

    @Test fun historicoPorExercicioPreservaDatasPesosERepeticoes() {
        val a = s.copy(cargas = mapOf("X#1" to "12,5", "X#0" to "10", "X#2" to "99", "Y#0" to "20"),
            feitos = listOf("X#1", "Y#0", "X#0"), reps = mapOf("X#0" to "8"))
        val b = a.copy(inicio = inicio + 86400000, feitos = listOf("X#1"))
        val registros = registrosExercicio("X", listOf(b, a),
            listOf(HistItem(1, 2, null, listOf(7.0)), HistItem(1, 3, "05/06", listOf(9.0))))
        assertEquals(listOf("T1 · M2", "05/06", "10/06", "11/06"), registros.map { it.rotulo })
        assertTrue(registros[2].titulo.contains("10/06/2025"))
        assertEquals(listOf(SerieRegistrada(1, 10.0, 8), SerieRegistrada(2, 12.5)), registros[2].series)
        assertEquals(listOf(SerieRegistrada(2, 12.5)), registros.last().series)
    }

    @Test fun inicioECalendarioNaoConsultamMedidasDoRelogio() {
        val todos = RecursoMi.entries.toSet()
        for (tela in listOf(Tela.Home, Tela.Calendario, Tela.Detalhe(1, Tela.Calendario))) {
            assertEquals(setOf(RecursoMi.CARDIO), recursosDaTela(tela, todos))
            assertTrue(recursosDaTela(tela, setOf(RecursoMi.SONO)).isEmpty())
        }
        assertTrue(recursosDaTela(Tela.Progresso, todos).isEmpty())
        for (r in todos - RecursoMi.CARDIO) {
            assertEquals(setOf(r), recursosDaTela(Tela.Progresso, todos, r))
            assertTrue(recursosDaTela(Tela.Progresso, todos - r, r).isEmpty())
        }
    }

    @get:Rule val raiz = TemporaryFolder()
    private val hoje = LocalDate.of(2025, 6, 10)
    private val inicio = hoje.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val s = Sessao(inicio, "A", inicio, inicio + 3600000)
    private val atividade = Aerobico(PeriodoMi(inicio, inicio + 1200000), "Corrida")

    @Test fun preferenciasIndependentesPorConta() {
        fun conta(uid: String) = ArquivosConta(raiz.root, uid).apply { preparar(raiz.root, false) }
        val a = conta("a")
        a.gravar(a.miFitness, "1")
        assertTrue(a.escolhasMi().isEmpty())
        val todos = RecursoMi.entries.toSet()
        val acessos = todos.map { it.permissao }.toSet()
        assertEquals(6, acessos.size)
        for (r in todos) {
            a.salvarMi(setOf(r))
            assertEquals(setOf(r), a.escolhasMi().permitidas(acessos))
            assertEquals(todos - r, todos.permitidas(acessos - r.permissao))
            assertTrue(a.escolhasMi().permitidas(acessos - r.permissao).isEmpty())
            assertTrue(conta("b").escolhasMi().isEmpty())
        }
        a.salvarMi(emptySet())
        assertTrue(a.escolhasMi().isEmpty())
    }

    @Test fun distingueMusculacaoDeCardio() {
        assertNull(tipoMi(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING))
        assertEquals("Esteira", tipoMi(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL))
        assertNull(tipoMi(-1))
    }

    @Test fun cardioManualOuNaoFizTemPreferencia() {
        val estado = Estado(sessoes = listOf(s))
        val lista = listOf(atividade, atividade, Aerobico(PeriodoMi(inicio, inicio + 600000), "Outro"))
        val unico = cardioVisivel(lista, estado).single()
        assertEquals(s.id, unico.sessaoId)
        assertEquals(20, unico.minutos)
        assertTrue(estado.cardios.isEmpty())
        for (c in listOf(Cardio(1, inicio, 0), Cardio(2, inicio, 10), Cardio(3, inicio, 10, s.id))) {
            assertTrue(cardioVisivel(lista, estado.copy(cardios = listOf(c))).isEmpty())
        }
    }

    @Test fun avulsoQuandoAmbiguoRemarcadoOuDistante() {
        for (sessoes in listOf(emptyList(), listOf(s.copy(id = 1)), listOf(s, s.copy(id = inicio + 10)))) {
            assertNull(cardioVisivel(listOf(atividade), Estado(sessoes = sessoes)).single().sessaoId)
        }
        val maisTarde = Aerobico(PeriodoMi(inicio + 10800000, inicio + 12000000), "Esteira")
        assertNull(cardioVisivel(listOf(maisTarde), Estado(sessoes = listOf(s))).single().sessaoId)
    }

    @Test fun cardioDepoisDaMeiaNoitePertenceAoTreinoIniciadoNaVespera() {
        val meiaNoite = janelaDia(inicio).fim
        val antes = meiaNoite - 15 * 60_000
        val treino = Sessao(antes, "A", antes, meiaNoite + 30 * 60_000)
        val cardio = Aerobico(PeriodoMi(meiaNoite + 5 * 60_000, meiaNoite + 25 * 60_000), "Esteira")
        val estado = Estado(sessoes = listOf(treino))
        assertEquals(antes, cardioVisivel(listOf(cardio), estado).single().sessaoId)
        val manual = Cardio(1, antes, 20, treino.id)
        assertTrue(cardioVisivel(listOf(cardio), estado.copy(cardios = listOf(manual))).isEmpty())
    }

    @Test fun sonoCruzaMeiaNoiteSemContarEmDobro() {
        val dia = janelaDia(inicio)
        val noite = PeriodoMi(dia.inicio - 3600000, dia.inicio + 21600000)
        assertEquals(listOf(noite), semSobreposicao(listOf(noite, noite, PeriodoMi(dia.inicio, noite.fim))))
        assertTrue(noite.fim in dia.inicio until dia.fim)
        assertEquals(dia.fim, janelaDia(dia.fim).inicio)
    }

    @Test fun frequenciaPorDiaEVolumeSemInventarRepeticoes() {
        val primeira = s.copy(cargas = mapOf("X#0" to "12,5", "X#1" to "100", "Y#0" to "9"),
            feitos = listOf("X#0", "Y#0"), reps = mapOf("X#0" to "8", "X#1" to "5"))
        val segunda = s.copy(inicio = inicio + 1000, cargas = mapOf("X#0" to "10"), feitos = listOf("X#0"))
        val p = calcularProgresso(listOf(segunda, primeira), hoje)
        val semana = p.semanas.first()
        assertEquals(1, semana.dias)
        assertEquals(2, semana.treinos)
        assertEquals(100.0, semana.volume)
        assertEquals(1, semana.series)
        assertNull(p.semanas.last().volume)
        assertEquals(Carga("X", 10.0, 12.5, 12.5), p.cargas.first())
    }

    @Test fun coberturaSemanalUsaAsDatasEfetivamenteConsultadas() {
        val sabado = hoje.plusDays(4)
        val zona = ZoneId.systemDefault()
        fun ms(d: LocalDate) = d.atStartOfDay(zona).toInstant().toEpochMilli()
        val cobertura = PeriodoMi(ms(sabado.minusDays(6)), ms(sabado))
        val segunda = sabado.minusDays(5)
        assertTrue(cobertura.legendaSemana(segunda).contains("09/06 a 14/06"))
        assertTrue(cobertura.legendaSemana(segunda.minusWeeks(1)).contains("parcial · 08/06"))
        assertTrue(cobertura.legendaSemana(segunda.minusWeeks(2)).startsWith("Somente lançamentos manuais"))
    }
}
