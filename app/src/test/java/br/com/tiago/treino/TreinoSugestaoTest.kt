package br.com.tiago.treino

import org.junit.Assert.assertEquals
import org.junit.Test

class TreinoSugestaoTest {
    @Test fun sugerePullSePushAFoiConcluidoComIndiceAtrasado() {
        val pushA = Sessao(id = 1, letra = "A", inicio = 86_400_000, microciclo = 2)
        val estado = Estado(proximo = 0, microciclo = 2, sessoes = listOf(pushA))
        assertEquals("B", estado.treinoSugerido())
    }

    @Test fun ignoraTreinosConcluidosEmOutroMicrociclo() {
        val pushA = Sessao(id = 1, letra = "A", inicio = 86_400_000, microciclo = 1)
        val estado = Estado(proximo = 0, microciclo = 2, sessoes = listOf(pushA))
        assertEquals("A", estado.treinoSugerido())
    }

    @Test fun preservaAOrdemConfiguradaAoContornarTreinoConcluido() {
        val finalizado = Sessao(id = 1, letra = "D", inicio = 86_400_000)
        val estado = Estado(sequencia = listOf("B", "A", "D"), proximo = 2, sessoes = listOf(finalizado))
        assertEquals("B", estado.treinoSugerido())
    }
}
