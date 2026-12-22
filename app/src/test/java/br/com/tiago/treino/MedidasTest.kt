package br.com.tiago.treino

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MedidasTest {
    @Test fun dataCalculaAnosCompletos() {
        val hoje = LocalDate.of(2026, 12, 22)
        assertEquals(26, idadeCompleta("22122000", hoje))
        assertEquals(25, idadeCompleta("23122000", hoje))
        assertEquals(26, idadeCompleta("29022000", hoje))
        for (entrada in listOf("31112000", "29022001", "011220", "22122027", "01011800")) {
            assertEquals(null, idadeCompleta(entrada, hoje))
        }
    }

    @Test fun migrarNascimentoSemRecriarIdadeAntiga() {
        val a = conta("a")
        a.gravar(a.medidas, """{"idade":"39","peso":"70","altura":"175"}""")
        val legado = lerMedidas(a)
        assertEquals("", legado.nascimento)
        salvarMedidas(a, legado.copy(peso = "71"))
        assertEquals("39", lerMedidas(a).idade)
        salvarMedidas(a, lerMedidas(a).copy(nascimento = "29022000"))
        val nova = lerMedidas(conta("a"))
        assertEquals("", nova.idade)
        assertEquals("29022000", nova.nascimento)
        assertEquals(Medidas(), lerMedidas(conta("b")))
        salvarMedidas(a, nova.copy(nascimento = ""))
        assertEquals(Medidas(peso = "71", altura = "175"), lerMedidas(a))
    }

    @get:Rule val pasta = TemporaryFolder()

    private fun conta(uid: String) = ArquivosConta(pasta.root, uid).apply {
        preparar(pasta.root, false)
    }

    @Test fun perfilExistenteEIsolamentoPorConta() {
        val a = conta("a")
        a.gravar(a.nome, "Ana")
        assertEquals(Medidas(), lerMedidas(a))
        salvarMedidas(a, Medidas("32", "70.55", "169,5"))
        assertEquals(Medidas("32", "70,55", "169,5"), lerMedidas(conta("a")))
        assertEquals(Medidas(), lerMedidas(conta("b")))
        assertEquals("Ana", a.nome.readText())
    }

    @Test fun limparUmCampoOuRemoverTodos() {
        val a = conta("a")
        salvarMedidas(a, Medidas("34", "72", "171"))
        salvarMedidas(a, lerMedidas(a).copy(peso = ""))
        assertEquals(Medidas("34", "", "171"), lerMedidas(a))
        val tmp = File(a.medidas.parentFile, "medidas.json.tmp")
        tmp.writeText("interrompido")
        salvarMedidas(a, Medidas())
        assertFalse(a.medidas.exists())
        assertFalse(tmp.exists())
    }

    @Test fun validaEntradasAntesDeSubstituirValores() {
        val a = conta("a")
        val original = Medidas(peso = "80")
        salvarMedidas(a, original)
        for (dado in listOf(Medidas("0"), Medidas("25,5"), Medidas("131"), Medidas(peso = "-1"),
            Medidas(peso = "0.0"), Medidas(peso = "1e2"), Medidas(peso = "72,5.1"),
            Medidas(altura = "1,75"), Medidas(altura = "301"))) {
            assertThrows(IllegalArgumentException::class.java) { salvarMedidas(a, dado) }
        }
        assertEquals(original, lerMedidas(a))
        assertTrue(Medidas("25", "74,2", "175").validas)
    }

    @Test fun arquivoIlegivelSoPodeSerDescartadoComConfirmacao() {
        val a = conta("a")
        a.medidas.writeText("{")
        assertTrue(runCatching { lerMedidas(a) }.isFailure)
        assertEquals(null, salvarPerfil(a, "Ana", null))
        assertEquals("Ana", a.nome.readText())
        assertEquals("{", a.medidas.readText())
        assertEquals(null, salvarPerfil(a, "Ana", Medidas()))
        assertFalse(a.medidas.exists())
    }

    @Test fun falhaNoNomePreservaMedidasEAvisaSeSomenteNomeFoiSalvo() {
        val a = conta("a")
        salvarMedidas(a, Medidas("27"))
        val bloqueio = File(a.nome.parentFile, "nome.txt.tmp")
        assertTrue(bloqueio.mkdir())
        assertTrue(salvarPerfil(a, "Ana", Medidas()) != null)
        assertEquals(Medidas("27"), lerMedidas(a))
        assertTrue(bloqueio.delete())
        assertTrue(File(a.medidas.parentFile, "medidas.json.tmp").mkdir())
        assertTrue(salvarPerfil(a, "Ana", Medidas("28"))!!.contains("Nome salvo"))
        assertEquals("Ana", a.nome.readText())
        assertEquals(Medidas("27"), lerMedidas(a))
    }
}
