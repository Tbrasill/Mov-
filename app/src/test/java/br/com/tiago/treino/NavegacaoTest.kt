package br.com.tiago.treino

import br.com.tiago.treino.PaginaComida.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavegacaoTest {
    @Test fun detalheRetornaParaCadaOrigem() {
        for (origem in listOf(Tela.Home, Tela.Calendario, Tela.Ver("B"))) {
            assertEquals(origem, Tela.Detalhe(1, origem).destinoAoVoltar())
        }
    }

    @Test fun evolucaoDuranteTreinoPreservaAOrigemDaSessao() {
        val ficha = Tela.Ver("B")
        val sessao = Tela.Sessao("B", ficha)
        val evolucao = Tela.Evolucao("Remada", sessao)
        assertEquals(sessao, evolucao.destinoAoVoltar())
        assertEquals(ficha, evolucao.destinoAoVoltar().destinoAoVoltar())
        assertEquals(Tela.Calendario, Tela.Sessao("B", Tela.Calendario).destinoAoVoltar())
        assertEquals(Tela.Home, Tela.Sessao("B").destinoAoVoltar())
    }

    @Test fun orientacoesEvolucaoERaizesTemRetornoPrevisivel() {
        assertEquals(Tela.Progresso, Tela.Info(Tela.Progresso).destinoAoVoltar())
        assertEquals(Tela.Home, Tela.Info().destinoAoVoltar())
        assertEquals(Tela.Progresso, Tela.Evolucao("Remada", Tela.Progresso).destinoAoVoltar())
        assertEquals(Tela.Home, Tela.Calendario.destinoAoVoltar())
    }

    @Test fun refeicaoDoGuiaVoltaAoPontoDeEntrada() {
        val guia = NavegacaoAlimentar().abrirAba(GUIA)
        val direto = guia.entrar(CONSULTAR)
        val porPlano = guia.entrar(PREVISAO).entrar(CONSULTAR)
        assertEquals(GUIA, direto.aba)
        assertEquals(GUIA, direto.voltar()?.pagina)
        assertEquals(PREVISAO, porPlano.voltar()?.pagina)
    }

    @Test fun salvarOuCancelarReceitaNaoVoltaParaEditorDesnecessariamente() {
        val receitas = NavegacaoAlimentar().abrirAba(RECEITAS)
        val criada = receitas.entrar(RECEITA).substituir(PREPARO)
        assertEquals(RECEITAS, criada.voltar()?.pagina)
        assertEquals(PREPARO, criada.entrar(RECEITA).voltar()?.pagina)
        assertEquals(PREPARO, criada.entrar(USAR).substituir(PLANO).voltar()?.pagina)
    }

    @Test fun diarioEAbasVoltamSemReabrirPilhaDeOutraAba() {
        val diario = NavegacaoAlimentar().entrar(DIARIO).entrar(COMER)
        assertEquals(DIARIO, diario.voltar()?.pagina)
        val compras = diario.abrirAba(COMPRAS)
        assertEquals(HOJE, compras.voltar()?.pagina)
        assertNull(compras.voltar()?.voltar())
    }
}
