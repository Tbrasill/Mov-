package br.com.tiago.treino

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val inteiro = Regex("[0-9]{1,3}")
private val decimal = Regex("[0-9]{1,3}([.,][0-9]{1,2})?")

private fun String.valorDecimal(): Double? =
    takeIf { decimal.matches(it) }?.replace(',', '.')?.toDoubleOrNull()

@Serializable
internal data class Medidas(
    val idade: String = "",
    val peso: String = "",
    val altura: String = "",
) {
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
        get() = erroIdade == null && erroPeso == null && erroAltura == null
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
        idade = medidas.idade.toIntOrNull()?.toString().orEmpty(),
        peso = medidas.peso.replace('.', ','),
        altura = medidas.altura.replace('.', ','),
    )
    arquivos.gravar(arquivo, Json.encodeToString(Medidas.serializer(), dados))
}
