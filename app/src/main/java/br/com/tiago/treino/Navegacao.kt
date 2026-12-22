package br.com.tiago.treino

sealed interface Tela {
    data object Alimentacao : Tela
    data object Home : Tela
    data class Sessao(val letra: String, val origem: Tela = Home) : Tela
    data class Ver(val letra: String) : Tela
    data object Calendario : Tela
    data object Progresso : Tela
    data class Detalhe(val id: Long, val origem: Tela) : Tela
    data class Evolucao(val nome: String, val origem: Tela) : Tela
    data class Info(val origem: Tela? = null) : Tela
    data object Perfil : Tela
}

internal fun Tela.destinoAoVoltar(): Tela = when (this) {
    is Tela.Sessao -> origem
    is Tela.Detalhe -> origem
    is Tela.Evolucao -> origem
    is Tela.Info -> origem ?: Tela.Home
    else -> Tela.Home
}

internal enum class PaginaComida(val titulo: String) {
    HOJE("Alimentação"), GUIA("Guia alimentar"), RECEITAS("Receitas"), COMPRAS("Compras"),
    PLANOS("Meus planos"), PLANO("Editar plano"), EDITAR("Planejar refeição"),
    PREVISAO("Dieta prevista"), CONSULTAR("Refeição prevista"), DIARIO("Refeições de hoje"),
    COMER("Registrar refeição"), RECEITA("Minha receita"), PREPARO("Preparo"), USAR("Usar no plano"),
    PRIVACIDADE("Dados e fontes"), NOTAS("Suplementação e medicação"),
}

internal val abasAlimentacao = listOf(PaginaComida.HOJE, PaginaComida.GUIA, PaginaComida.RECEITAS, PaginaComida.COMPRAS)

internal class NavegacaoAlimentar private constructor(private val caminho: List<PaginaComida>) {
    constructor() : this(listOf(PaginaComida.HOJE))

    val pagina: PaginaComida get() = caminho.last()
    val aba: PaginaComida get() = caminho.firstOrNull { it != PaginaComida.HOJE && it in abasAlimentacao } ?: PaginaComida.HOJE

    fun entrar(destino: PaginaComida) = NavegacaoAlimentar(caminho + destino)
    fun substituir(destino: PaginaComida) = NavegacaoAlimentar(caminho.dropLast(1) + destino)
    fun voltar(): NavegacaoAlimentar? = caminho.dropLast(1).takeIf { it.isNotEmpty() }?.let(::NavegacaoAlimentar)
    fun abrirAba(aba: PaginaComida) = if (aba == PaginaComida.HOJE) NavegacaoAlimentar() else NavegacaoAlimentar().entrar(aba)
}
