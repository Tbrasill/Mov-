package br.com.tiago.treino

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PlanoDiarioTest {
    private val refeicao = RefeicaoDiaria(0, "07:10", listOf(303, 20, 30, 11),
        listOf(ItemDiario("Bebida", 125, "ml"), ItemDiario("Fruta", 2, "unidades")))
    private val plano = PlanoDiario("Teste", 2200, listOf(refeicao, refeicao.copy(faixa = 4, hora = "18:10")), temNotas = true)

    @Test fun totaisENotasSeparadas() {
        val carregado = Json.decodeFromString<PlanoDiario>(Json.encodeToString(plano))
        assertEquals(606, carregado.kcal)
        val pratos = carregado.cardapio()
        val totais = calcular(pratos.values.flatten().flatMap { it.ingredientes() })
        assertEquals(40.0, totais[1].valor!!, 0.001)
        assertNull(totais[6].valor)
        val d = DiarioAlimentar().registrar("hoje", horarios[0], pratos.getValue(horarios[0]))
        val texto = Json.encodeToString(d)
        assertFalse(texto.contains("temNotas"))
        assertEquals(d, Json.decodeFromString<DiarioAlimentar>(texto))
        assertEquals(listOf("Bebida · 125 ml", "Fruta · 2 unidades"), carregado.compras(d.consumo.getValue("hoje")))
        assertTrue(pratos.getValue(horarios[0]).first().descricao()!!.contains("125 ml"))
    }

    @Test fun rejeitaHorariosInvalidosEDuplicatas() {
        assertTrue(runCatching { refeicao.copy(hora = "24:00") }.isFailure)
        assertTrue(runCatching { plano.copy(refeicoes = listOf(refeicao, refeicao)) }.isFailure)
        assertTrue(runCatching { refeicao.copy(macros = emptyList()) }.isFailure)
    }
}
