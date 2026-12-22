package br.com.tiago.treino

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtualizacaoTest {
    @Test fun limitaPartesAntesDeConverterParaInt() {
        val hash = "f".repeat(64)
        assertTrue(metadadosValidos(6, 1, hash))
        assertTrue(metadadosValidos(6, 256, hash))
        assertFalse(metadadosValidos(6, 0, hash))
        assertFalse(metadadosValidos(6, 257, hash))
        assertFalse(metadadosValidos(6, Long.MAX_VALUE, hash))
        assertFalse(metadadosValidos(6, 1, "x".repeat(64)))
        assertFalse(metadadosValidos(Long.MAX_VALUE, 1, hash))
    }
}
