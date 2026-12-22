package br.com.tiago.treino

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AlimentacaoTest {
    @get:Rule val temporaria = TemporaryFolder()
    private val x = Ingrediente("X", 150.0, listOf("120", "2", "3", "4", "Tr", "10", "-", "10", "2", "NA", "3"))
    private val y = Ingrediente("Y", 50.0, List(11) { "10" })
    private val receita = Prato("Receita", listOf(x, y), 160.0, listOf("Misture"), 2)
    private val plano = mapOf("Almoço" to listOf(receita.porcao()), "Ceia" to listOf(x.porcao()))
    private val d = DiarioAlimentar(planos = mapOf("A" to plano), receitas = listOf(receita))

    @Test fun baseOficial() {
        val lista = File("src/main/assets/taco.tsv").readLines().map { Ingrediente.taco(it) }
        assertEquals(597, lista.size)
        assertEquals("Arroz, integral, cozido", lista.first().nome)
        assertEquals(123.535, calcular(lista.take(1)).first().valor!!, 0.001)
        assertEquals(98.25, calcular(listOf(lista[181])).first().valor!!, 0.001)
        assertEquals(393.823, calcular(listOf(lista[6])).first().valor!!, 0.001)
    }

    @Test fun pesoProntoETracos() {
        val totais = calcular(receita.porcao().ingredientes())
        assertEquals(92.5, totais[0].valor!!, 0.001)
        assertEquals(80.0, receita.porcao().g, 0.001)
        assertTrue(totais[4].traco)
        assertTrue(totais[6].parcial)
        assertEquals(2.5, totais[6].valor!!, 0.001)
        assertNull(calcular(listOf(x))[6].valor)
        assertEquals(115.625, calcular(Porcao(receita, 100.0).ingredientes())[0].valor!!, 0.001)
        assertEquals(10.3, "10,3".pesoValido()!!, 0.0)
        listOf("0", "-1", "NaN", "100001", "1e50").forEach { assertNull(it.pesoValido()) }
    }

    @Test fun refeicoesComHorarioVemAntesDasFaixasSemHorario() {
        val horariosInformados = mapOf("Café da manhã" to "10:00", "Lanche da tarde" to "09:00")
        val faixas = setOf("Almoço", "Café da manhã", "Lanche da tarde", "Ceia")
        assertEquals(
            listOf("Lanche da tarde", "Café da manhã", "Almoço", "Ceia"),
            refeicoesOrdenadas(faixas) { horariosInformados[it].orEmpty() },
        )
    }

    @Test fun comprasEConsumoIndependentes() {
        assertEquals(225.0, d.compras("dia", "A").getValue("X"), 0.001)
        val atualizado = d.registrar("dia", "Almoço", listOf(receita.porcao()))
        assertEquals(150.0, atualizado.compras("dia", "A").getValue("X"), 0.001)
        val editado = atualizado.copy(planos = emptyMap(), receitas = listOf(receita.copy(rendimento = 300.0)))
        assertEquals(receita, editado.consumo.getValue("dia").getValue("Almoço").first().prato)
        assertTrue(editado.registrar("dia", "Almoço", emptyList()).consumo.isEmpty())
    }

    @Test fun treinoDescansoViradaESessaoReal() {
        val hoje = diaIso(500000000L)
        val local = d.copy(dataEscolha = hoje, escolha = "B")
        assertEquals("B", local.vinculo(hoje, Estado(), "A"))
        assertEquals("A", local.vinculo("outro", Estado(), "A"))
        val descanso = Estado(motivos = mapOf(hoje to "Descanso"))
        assertEquals(REPOUSO, d.vinculo(hoje, descanso, "A"))
        assertEquals("B", local.vinculo(hoje, descanso, "A"))
        assertEquals("A", local.removerEscolhaDoDia(hoje).vinculo(hoje, Estado(), "A"))
        assertEquals(REPOUSO, local.removerEscolhaDoDia(hoje).vinculo(hoje, descanso, "A"))
        assertEquals(local, local.removerEscolhaDoDia("outro"))
        val s = Sessao(1, "C", 500000000L)
        val concluido = descanso.copy(sessoes = listOf(s))
        assertEquals("C", local.vinculo(hoje, concluido, "D"))
        assertEquals("D", local.vinculo(hoje, concluido.copy(atual = s.copy(letra = "D")), "A"))
        assertEquals(REPOUSO, local.copy(escolha = REPOUSO).vinculo(hoje, Estado(), "A"))
    }

    @Test fun sessaoAbertaEmOutroDiaNaoBloqueiaEscolha() {
        val ontem = Sessao(1, "C", 500000000L)
        val hoje = diaIso(ontem.inicio + 86_400_000L)
        val e = Estado(atual = ontem)
        assertNull(e.treinoDoDia(hoje))
        assertEquals("C", e.treinoDoDia(diaIso(ontem.inicio)))
        for (opcao in listOf(REPOUSO, "B")) {
            assertEquals(opcao, d.copy(dataEscolha = hoje, escolha = opcao).vinculo(hoje, e, "A"))
        }
    }

    @Test fun apagarAlimentacaoPreservaApenasAEscolhaDoTreinoDeHoje() {
        val hoje = "2026-12-22"
        val raiz = temporaria.newFolder()
        val conta = ArquivosConta(raiz, "treino").apply { preparar(raiz, false) }
        val arquivo = ArquivoAlimentar(conta)
        val escolhaEAlimentacao = d.copy(dataEscolha = hoje, escolha = "B", horas = mapOf("Almoço" to "12:00"))
        arquivo.salvar(escolhaEAlimentacao)
        val semAlimentacao = DiarioAlimentar(dataEscolha = hoje, escolha = "B")
        assertEquals(semAlimentacao, arquivo.apagarDadosAlimentares(hoje))
        assertEquals(semAlimentacao, arquivo.ler())
        assertEquals("B", arquivo.ler().vinculo(hoje, Estado(), "A"))
        assertFalse(File(conta.alimentacao.path + ".tmp").exists())
        assertEquals(DiarioAlimentar(), arquivo.apagarDadosAlimentares("2026-12-23"))
        assertFalse(conta.alimentacao.exists())
    }

    @Test fun recuperacaoPreservaEscolhaLegivelMesmoComCampoAlimentarInvalido() {
        val hoje = "2026-12-22"
        val raiz = temporaria.newFolder()
        val conta = ArquivosConta(raiz, "treino").apply { preparar(raiz, false) }
        val arquivo = ArquivoAlimentar(conta)
        conta.alimentacao.writeText("""{"dataEscolha":"$hoje","escolha":"B","consumo":false}""")
        assertTrue(runCatching { arquivo.ler() }.isFailure)
        assertEquals(DiarioAlimentar(dataEscolha = hoje, escolha = "B"), arquivo.apagarDadosAlimentares(hoje))
        assertEquals("B", arquivo.ler().escolha)
    }

    @Test fun reinicioContasExclusao() {
        val raiz = temporaria.newFolder()
        fun conta(id: String) = ArquivosConta(raiz, id).apply { preparar(raiz, false) }
        val a = conta("um")
        val b = conta("dois")
        ArquivoAlimentar(a).salvar(d)
        assertEquals(d, ArquivoAlimentar(conta("um")).ler())
        assertEquals(DiarioAlimentar(), ArquivoAlimentar(b).ler())
        assertFalse(a.estado.exists())
        a.alimentacao.writeText("{")
        assertTrue(runCatching { ArquivoAlimentar(a).ler() }.isFailure)
        val tmp = File(a.alimentacao.path + ".tmp")
        tmp.writeText("teste")
        ArquivoAlimentar(a).salvar(null)
        assertFalse(tmp.exists())
        assertFalse(a.alimentacao.exists())
        assertEquals(DiarioAlimentar(), ArquivoAlimentar(conta("um")).ler())
    }
}
