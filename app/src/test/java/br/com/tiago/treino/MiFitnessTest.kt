package br.com.tiago.treino

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MiFitnessTest {
    @get:Rule val pasta = TemporaryFolder()

    @Test fun adesaoFicaNaConta() {
        val a = ArquivosConta(pasta.root, "um").apply { preparar(pasta.root, false) }
        val b = ArquivosConta(pasta.root, "dois").apply { preparar(pasta.root, false) }
        assertFalse(a.miFitness.exists())
        a.gravar(a.miFitness, "1")
        assertFalse(b.miFitness.exists())
        assertTrue(a.miFitness.delete())
        assertFalse(a.miFitness.exists())
    }

    @Test fun excluiTreinosSemHorarioConfiavel() {
        val s = Sessao(100000, "A", 100000, 200000)
        assertEquals(PeriodoMi(100000, 200000), s.periodoMi(200000))
        assertNull(s.periodoMi(199999))
        assertNull(s.copy(fim = null).periodoMi())
        assertNull(s.copy(id = 90000000).periodoMi())
        assertNull(s.copy(fim = 100000).periodoMi())
        assertNull(s.copy(fim = 90000000).periodoMi())
    }

    @Test fun somenteBatimentosDaXiaomiNaIntersecao() {
        val janela = PeriodoMi(10, 30)
        assertNull(janela.intersecao(PeriodoMi(30, 50)))
        val parte = janela.intersecao(PeriodoMi(20, 50))!!
        assertEquals(PeriodoMi(20, 30), parte)
        val pulso = PulsoMi(parte)
        pulso.incluir("outro", 25, 170)
        pulso.incluir(XIAOMI, 19, 160)
        pulso.incluir(XIAOMI, 30, 150)
        assertTrue(pulso.resumo().startsWith("Sem batimentos"))
        pulso.incluir(XIAOMI, 20, 100)
        pulso.incluir(XIAOMI, 29, 121)
        assertEquals("Média 111 bpm · Pico 121 bpm", pulso.resumo())
    }
}
