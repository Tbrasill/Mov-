package br.com.tiago.treino

import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FalhasTest {
    @Test fun excluiConteudoOriginalDoRelatorio() {
        val original = Exception("relato privado", Exception("pessoa@example.test"))
        val relatorio = diagnostico(Falha.LER_ESTADO, original)
        assertEquals("LER_ESTADO (Exception)", relatorio.message)
        assertNull(relatorio.cause)
        assertFalse(relatorio.stackTraceToString().contains("relato privado"))
    }

    @Test fun ignoraCancelamentos() {
        assertFalse(falhaInesperada(CancellationException()))
    }
}
