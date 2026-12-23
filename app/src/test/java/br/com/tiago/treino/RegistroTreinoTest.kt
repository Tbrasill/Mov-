package br.com.tiago.treino

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RegistroTreinoTest {
    private fun ex(tecnica: String?, vararg series: String) = Exercicio(nome = "Supino", series = series.toList(), tecnica = tecnica)

    @Test fun achaASerieDaTecnicaPeloTextoDoPlano() {
        val casos = mapOf(
            "Back off" to Tecnica.BACK_OFF, "Muscle round" to Tecnica.MUSCLE_ROUND, "8-12 + drop" to Tecnica.DROP,
            "Método 3/7" to Tecnica.TRES_SETE, "8-12 + rest-pause" to Tecnica.PAUSA,
        )
        casos.forEach { (texto, tecnica) ->
            val e = ex("qualquer", "12-15", "8-12", texto)
            assertNull(tecnicaDaSerie(e, 0))
            assertEquals(tecnica, tecnicaDaSerie(e, 2))
        }
    }

    @Test fun semIndicacaoNoTextoATecnicaValeParaAUltimaSerie() {
        val e = ex("Drop set", "10-12", "10-12")
        assertNull(tecnicaDaSerie(e, 0))
        assertEquals(Tecnica.DROP, tecnicaDaSerie(e, 1))
        assertNull(tecnicaDaSerie(ex("Técnica nova", "10-12"), 0))
    }

    @Test fun etiquetaCobreTodasAsFaixas() {
        assertEquals("6–15 reps", faixaReps(listOf("12-15", "8-12", "6-10", "Back off")))
        assertEquals("8–12 reps", faixaReps(listOf("8-12 + drop", "Método 3/7")))
        assertEquals("15 reps", faixaReps(listOf("15")))
        assertNull(faixaReps(listOf("Muscle round")))
    }

    @Test fun setaNaoAlteraOPesoEIgualCopiaAOutraSerie() {
        val antes = listOf(Anterior(kg = "30", marca = SOBE), Anterior(kg = "32.5", marca = igualA(1)), Anterior(kg = "35", marca = igualA(2)))
        val nada: (Int) -> String? = { null }
        assertEquals("30", pesoBase(0, nada, { antes[it] }))
        assertEquals("30", pesoBase(1, nada, { antes[it] }))
        assertEquals("30", pesoBase(2, nada, { antes[it] }))
        assertEquals("27.5", pesoBase(1, { if (it == 0) "27.5" else null }, { antes[it] }))
    }

    @Test fun iguaisEmCicloNaoTravam() {
        val antes = listOf(Anterior(kg = "30", marca = igualA(2)), Anterior(kg = "32", marca = igualA(1)))
        assertEquals("30", pesoBase(1, { null }, { antes[it] }))
        assertNull(pesoBase(0, { null }, { Anterior() }))
    }

    @Test fun parteEmBrancoRepeteOHistoricoOuNaoEGravada() {
        val antes = listOf(Parte("22.5", "8"))
        assertEquals(antes, partesPreenchidas(Tecnica.DROP, listOf(Parte()), antes))
        assertEquals(listOf(Parte("20", "8")), partesPreenchidas(Tecnica.DROP, listOf(Parte("20", "")), antes))
        assertEquals(emptyList<Parte>(), partesPreenchidas(Tecnica.TRES_SETE, List(4) { Parte() }, emptyList()))
        assertEquals(emptyList<Parte>(), partesPreenchidas(Tecnica.BACK_OFF, listOf(Parte("1", "1")), emptyList()))
    }

    @Test fun removerDropNaoTrocaOHistoricoDosSeguintes() {
        val antes = listOf(Parte("20", "8"), Parte("15", "6"))
        val (resto, refs) = removerParte(listOf(Parte(), Parte(kg = "14")), antes, 0)
        assertEquals(listOf(Parte("14", "6")), partesPreenchidas(Tecnica.DROP, resto, refs))
    }

    @Test fun dropNovoSemHistoricoNaoHerdaODoRemovido() {
        val antes = listOf(Parte("20", "8"))
        val (resto, refs) = removerParte(listOf(Parte(), Parte()), antes, 0)
        assertEquals(emptyList<Parte>(), partesPreenchidas(Tecnica.DROP, resto, refs))
        val (digitado, outras) = removerParte(listOf(Parte(), Parte(reps = "5")), antes, 0)
        assertEquals(listOf(Parte("", "5")), partesPreenchidas(Tecnica.DROP, digitado, outras))
    }

    @Test fun trocarDeMaquinaDescartaOHistoricoReindexado() {
        val azul = listOf(Parte("20", "8"), Parte("15", "6"))
        val preta = listOf(Parte("40", "8"))
        val r = Rascunho(anteriores = listOf(Parte("15", "6")), origem = azul)
        assertEquals(listOf(Parte("15", "6")), r.historico(azul))
        assertEquals(preta, r.historico(preta))
    }

    @Test fun resumoMostraTodosOsDrops() {
        assertEquals("30 kg × 10 → 22,5 kg × 8 → 17,5 kg × 6", resumoPartes(Tecnica.DROP, "30", "10", listOf(Parte("22.5", "8"), Parte("17.5", "6"))))
        assertEquals("20 kg · 10 + 4 reps", resumoPartes(Tecnica.PAUSA, "20", "10", listOf(Parte(reps = "4"))))
    }

    private fun sessao(id: Long, maquina: String, chave: String, kg: String, marca: String? = null) = Sessao(
        id = id, letra = "A", inicio = id, cargas = mapOf(chave to kg), feitos = listOf(chave),
        maquinas = mapOf("Supino" to maquina), ajustes = marca?.let { mapOf(chave to it) }.orEmpty(),
    )

    @Test fun pesoESetaVemDaMesmaSessaoNaMaquinaAtual() {
        val l = listOf(sessao(1, "Azul", "Supino#0", "30", SOBE), sessao(2, "Preta", "Supino#0", "50", DESCE))
        assertEquals(Anterior(kg = "30", marca = SOBE), escolherAnterior(l, "Supino", "Supino#0", "Azul") { "x" })
    }

    @Test fun naoUsaOutraMaquinaQuandoAAtualNaoTemASerie() {
        val l = listOf(sessao(1, "Azul", "Supino#0", "30"), sessao(2, "Preta", "Supino#1", "50", DESCE))
        assertEquals(Anterior(kg = "30"), escolherAnterior(l, "Supino", "Supino#1", "Azul") { "30" })
    }

    @Test fun maquinaNovaAproveitaAUltimaEmQualquerUma() {
        val l = listOf(sessao(1, "Azul", "Supino#0", "30"))
        assertEquals("30", escolherAnterior(l, "Supino", "Supino#0", "Nova") { null }.kg)
    }

    @Test fun backupLevaPartesEAjustesSoQuandoExistem() {
        val simples = Sessao(id = 1, letra = "A", inicio = 2)
        assertFalse("partes" in simples.paraMapa())
        assertFalse("ajustes" in simples.paraMapa())
        val completa = simples.copy(partes = mapOf("Supino#3" to listOf(Parte("22.5", "8"))), ajustes = mapOf("Supino#3" to igualA(3)))
        assertEquals(completa, mapaParaSessao(completa.paraMapa()))
        assertEquals(simples, mapaParaSessao(simples.paraMapa()))
    }

    @Test fun sessaoGravadaPelaVersaoAnteriorContinuaLegivel() {
        val s = Json.decodeFromString(Sessao.serializer(), """{"id":1,"letra":"A","inicio":2,"cargas":{"Supino#0":"30"}}""")
        assertEquals(emptyMap<String, List<Parte>>(), s.partes)
        assertEquals(emptyMap<String, String>(), s.ajustes)
    }
}
