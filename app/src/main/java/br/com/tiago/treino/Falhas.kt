package br.com.tiago.treino

import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

internal enum class Falha {
    ABRIR_CONTA, LER_ESTADO, SALVAR_ESTADO, RECUPERAR_BACKUP, ENVIAR_BACKUP,
    ATUALIZAR_PLANO, CONSULTAR_VERSAO, INSTALAR_APK
}

private val registradas = ConcurrentHashMap.newKeySet<Falha>()

internal fun falhaInesperada(erro: Throwable): Boolean = when (erro) {
    is CancellationException -> false
    is FirebaseFirestoreException -> erro.code !in setOf(
        FirebaseFirestoreException.Code.CANCELLED,
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.UNAUTHENTICATED,
        FirebaseFirestoreException.Code.PERMISSION_DENIED,
    )
    else -> true
}

/** Só envia a etapa e o tipo da falha tratada. A mensagem e a causa podem conter dados pessoais. */
internal fun diagnostico(etapa: Falha, erro: Throwable): Exception =
    IllegalStateException("${etapa.name} (${erro.javaClass.simpleName})")

internal fun registrarFalha(etapa: Falha, erro: Throwable) {
    if (!falhaInesperada(erro) || !registradas.add(etapa)) return
    runCatching {
        FirebaseCrashlytics.getInstance().recordException(diagnostico(etapa, erro))
    }.onFailure { registradas.remove(etapa) }
}
