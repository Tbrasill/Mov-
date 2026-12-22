package br.com.tiago.treino

import java.io.File
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val inteiro = Regex("[0-9]{1,3}")
private val formatoNascimento = DateTimeFormatter.ofPattern("ddMMuuuu").withResolverStyle(ResolverStyle.STRICT)

internal fun idadeCompleta(nascimento: String, hoje: LocalDate = LocalDate.now()): Int? {
    if (!Regex("[0-9]{8}").matches(nascimento)) return null
    val data = runCatching { LocalDate.parse(nascimento, formatoNascimento) }.getOrNull() ?: return null
    if (data > hoje) return null
    return Period.between(data, hoje).years.takeIf { it in 1..130 }
}
private val decimal = Regex("[0-9]{1,3}([.,][0-9]{1,2})?")

private fun String.valorDecimal(): Double? =
    takeIf { decimal.matches(it) }?.replace(',', '.')?.toDoubleOrNull()

@Serializable
internal data class Medidas(
    // Compatibilidade com o cadastro até 0.5.2. Não inferir uma data pela idade.
    val idade: String = "",
    val peso: String = "",
    val altura: String = "",
    val nascimento: String = "",
) {
    val erroNascimento: String?
        get() = if (nascimento.isEmpty() || idadeCompleta(nascimento) != null) null
            else "Use DD/MM/AAAA e confira se a idade está entre 1 e 130 anos."

    val erroIdade: String?
        get() = if (idade.isEmpty() || (inteiro.matches(idade) && idade.toInt() in 1..130)) null
        else "Informe de 1 a 130 anos completos."

    val erroPeso: String?
        get() = if (peso.isEmpty() || (peso.valorDecimal() ?: 0.0) > 0) null
        else "Informe o peso em kg, por exemplo, 72,5."

    val erroAltura: String?
        get() = if (altura.isEmpty() || (altura.valorDecimal() ?: 0.0) in 30.0..300.0) null
        else "Informe de 30 a 300 cm, por exemplo, 175."

    val validas: Boolean
        get() = erroNascimento == null && (nascimento.isNotEmpty() || erroIdade == null) && erroPeso == null && erroAltura == null
}

internal fun lerMedidas(arquivos: ArquivosConta): Medidas {
    if (!arquivos.medidas.exists()) return Medidas()
    return Json.decodeFromString<Medidas>(arquivos.medidas.readText())
}

/** Nulo preserva o arquivo ilegível. Medidas vazias confirmam a remoção. */
internal fun salvarPerfil(arquivos: ArquivosConta, nome: String, medidas: Medidas?): String? {
    if (medidas?.validas == false) return "Confira as medidas."
    if (runCatching { arquivos.gravar(arquivos.nome, nome.trim()) }.isFailure) {
        return "Não foi possível salvar o perfil. Tente novamente."
    }
    if (medidas != null && runCatching { salvarMedidas(arquivos, medidas) }.isFailure) {
        return "Nome salvo. Não foi possível salvar as medidas. Tente novamente."
    }
    return null
}

internal fun salvarMedidas(arquivos: ArquivosConta, medidas: Medidas) {
    require(medidas.validas)
    val arquivo = arquivos.medidas
    if (medidas == Medidas()) {
        val temporario = File(arquivo.parentFile, arquivo.name + ".tmp")
        check(!temporario.exists() || temporario.delete())
        check(!arquivo.exists() || arquivo.delete())
        return
    }
    val dados = medidas.copy(
        idade = if (medidas.nascimento.isEmpty()) medidas.idade.toIntOrNull()?.toString().orEmpty() else "",
        peso = medidas.peso.replace('.', ','),
        altura = medidas.altura.replace('.', ','),
    )
    arquivos.gravar(arquivo, Json.encodeToString(Medidas.serializer(), dados))
}
