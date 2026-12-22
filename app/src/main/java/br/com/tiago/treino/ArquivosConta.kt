package br.com.tiago.treino

import java.io.File
import java.security.MessageDigest

/** Cada conta usa um diretório privado, inclusive quando o UID contém separadores. */
class ArquivosConta(raiz: File, uid: String) {
    private val chave = MessageDigest.getInstance("SHA-256")
        .digest(uid.toByteArray()).joinToString("") { "%02x".format(it) }
    private val pasta = File(raiz, "contas/$chave")
    val estado = File(pasta, "estado.json")
    val plano = File(pasta, "plano_remoto.json")
    val foto = File(pasta, "perfil.jpg")
    val nome = File(pasta, "nome.txt")
    val medidas = File(pasta, "medidas.json")
    val alimentacao = File(pasta, "alimentacao.json")
    val miFitness = File(pasta, "mi-fitness.ativo")

    init {
        require(uid.isNotBlank())
    }

    /** Movimentos no mesmo volume podem ser retomados após interrupção, sem sobrescrever o destino. */
    fun preparar(legado: File, proprietario: Boolean, nomeAnterior: String? = null) = synchronized(ArquivosConta::class.java) {
        check(pasta.isDirectory || pasta.mkdirs())
        if (!proprietario) return@synchronized
        val marcador = File(pasta.parentFile, "dono-legado")
        if (!marcador.exists()) gravar(marcador, chave)
        if (marcador.readText() != chave) return@synchronized
        for (destino in listOf(estado, plano, foto)) {
            val origem = File(legado, destino.name)
            if (origem.exists() && !destino.exists()) {
                check(origem.renameTo(destino))
            }
        }
        if (!nomeAnterior.isNullOrBlank() && !nome.exists()) gravar(nome, nomeAnterior)
    }

    fun preservarEstadoInvalido() {
        val copia = File(pasta, "estado-invalido-${java.util.UUID.randomUUID()}.json")
        check(estado.renameTo(copia))
    }

    fun gravar(destino: File, texto: String) {
        val temporario = File(destino.parentFile, destino.name + ".tmp")
        temporario.writeText(texto)
        check(temporario.renameTo(destino))
    }
}
