package br.com.tiago.treino

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArquivosContaTest {
    @get:Rule val temporaria = TemporaryFolder()

    @Test fun legadoSoMigraUmaVezParaTitular() {
        val raiz = temporaria.newFolder()
        val legado = temporaria.newFolder()
        val titular = ArquivosConta(raiz, "aluno-A")
        val outra = ArquivosConta(raiz, "../aluno-B")
        File(legado, "estado.json").writeText("histórico")
        File(legado, "plano_remoto.json").writeText("plano")
        File(legado, "perfil.jpg").writeText("foto")
        outra.preparar(legado, false, "Nome")
        assertFalse(outra.estado.exists())
        assertFalse(outra.nome.exists())
        titular.preparar(legado, true, "Nome")
        assertEquals("histórico", titular.estado.readText())
        assertEquals("plano", titular.plano.readText())
        assertEquals("foto", titular.foto.readText())
        assertEquals("Nome", titular.nome.readText())
        titular.gravar(titular.estado, "novo histórico")
        val reaberta = ArquivosConta(raiz, "aluno-A")
        reaberta.preparar(legado, true)
        assertEquals("novo histórico", reaberta.estado.readText())
        assertNotEquals(titular.estado.parentFile, outra.estado.parentFile)
        outra.preparar(legado, true, "Nome")
        assertFalse(outra.nome.exists())
        assertFalse(outra.foto.exists())
    }

    @Test fun conflitoPreservaAmbasAsCopias() {
        val legado = temporaria.newFolder()
        val conta = ArquivosConta(temporaria.newFolder(), "aluno-A")
        conta.preparar(legado, true)
        conta.gravar(conta.estado, "atual")
        val anterior = File(legado, "estado.json")
        anterior.writeText("anterior")
        conta.preparar(legado, true)
        assertEquals("anterior", anterior.readText())
        assertEquals("atual", conta.estado.readText())
    }

    @Test fun preservaEstadoIlegivelAntesDeRecuperarBackup() {
        val conta = ArquivosConta(temporaria.newFolder(), "aluno-A")
        conta.preparar(temporaria.newFolder(), true)
        conta.gravar(conta.estado, "incompleto")
        conta.preservarEstadoInvalido()
        assertFalse(conta.estado.exists())
        assertEquals("incompleto", conta.estado.parentFile!!.listFiles()!!.single().readText())
    }
}
