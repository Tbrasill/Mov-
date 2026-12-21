package br.com.tiago.treino

import android.content.Context
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Timer (regressivo) e cronômetro (progressivo) do descanso. Vive fora das telas, então continua rodando ao navegar. */
object Cronometro {
    enum class Modo { Parado, Regressivo, Progressivo }

    var modo by mutableStateOf(Modo.Parado); private set
    var pausado by mutableStateOf(false); private set
    var terminou by mutableStateOf(false); private set
    var agora by mutableLongStateOf(SystemClock.elapsedRealtime()); private set
    private var alvo = 0L
    private var inicio = 0L
    private var guardado = 0L

    val segundos: Long
        get() = when (modo) {
            Modo.Regressivo -> ((if (pausado) guardado else alvo - agora).coerceAtLeast(0) + 999) / 1000
            Modo.Progressivo -> (if (pausado) guardado else agora - inicio).coerceAtLeast(0) / 1000
            Modo.Parado -> 0
        }

    fun regressivo(seg: Int) {
        agora = SystemClock.elapsedRealtime(); alvo = agora + seg * 1000L
        pausado = false; terminou = false; modo = Modo.Regressivo
    }

    fun progressivo() {
        agora = SystemClock.elapsedRealtime(); inicio = agora
        pausado = false; terminou = false; modo = Modo.Progressivo
    }

    fun pausar() {
        if (modo == Modo.Parado || pausado) return
        agora = SystemClock.elapsedRealtime()
        guardado = if (modo == Modo.Regressivo) alvo - agora else agora - inicio
        pausado = true
    }

    fun retomar() {
        if (modo == Modo.Parado || !pausado) return
        agora = SystemClock.elapsedRealtime()
        if (modo == Modo.Regressivo) alvo = agora + guardado else inicio = agora - guardado
        pausado = false
    }

    fun mais(seg: Int) {
        if (modo != Modo.Regressivo) return
        if (pausado) guardado += seg * 1000L else alvo += seg * 1000L
        terminou = false
    }

    fun parar() { modo = Modo.Parado; pausado = false; terminou = false }

    /** Atualiza o relógio; devolve true no instante em que o timer chega a zero. */
    fun tique(): Boolean {
        agora = SystemClock.elapsedRealtime()
        if (modo == Modo.Regressivo && !pausado && !terminou && alvo - agora <= 0) { terminou = true; return true }
        return false
    }
}

private fun vibrar(ctx: Context) {
    runCatching {
        val v = ctx.getSystemService(Vibrator::class.java)
        v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 300), -1))
    }
}

private fun mmss(s: Long) = "%d:%02d".format(s / 60, s % 60)

/** Barra no pé da tela enquanto o timer ou o cronômetro está ligado. */
@Composable
fun CronometroBarra() {
    val ctx = LocalContext.current
    if (Cronometro.modo == Cronometro.Modo.Parado) return
    LaunchedEffect(Cronometro.modo, Cronometro.pausado) {
        while (Cronometro.modo != Cronometro.Modo.Parado && !Cronometro.pausado) {
            if (Cronometro.tique()) vibrar(ctx)
            delay(200)
        }
    }
    val regressivo = Cronometro.modo == Cronometro.Modo.Regressivo
    val fim = Cronometro.terminou
    Surface(color = if (fim) Lima else Cartao2, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(Icons.Default.Timer, null, tint = if (fim) SobreAcento else Lima)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(mmss(Cronometro.segundos), fontWeight = FontWeight.Bold, fontSize = 24.sp, color = if (fim) SobreAcento else Texto)
                Text(if (fim) "Descanso concluído" else if (regressivo) "Timer" else "Cronômetro", fontSize = 11.sp, color = if (fim) SobreAcento else Suave)
            }
            if (regressivo) TextButton(onClick = { Cronometro.mais(30) }) { Text("+30 s", color = if (fim) SobreAcento else Lima) }
            TextButton(onClick = { if (Cronometro.pausado) Cronometro.retomar() else Cronometro.pausar() }) {
                Text(if (Cronometro.pausado) "Retomar" else "Pausar", color = if (fim) SobreAcento else Texto)
            }
            TextButton(onClick = { Cronometro.parar() }) { Text("Parar", color = if (fim) SobreAcento else Suave) }
        }
    }
}

/** Escolha rápida do tempo de descanso (ou cronômetro livre). */
@Composable
fun CronometroDialogo(fechar: () -> Unit) {
    var min by remember { mutableStateOf("") }
    var seg by remember { mutableStateOf("") }
    fun iniciar(s: Int) { Cronometro.regressivo(s); fechar() }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Timer e cronômetro") },
        text = {
            Column {
                Text("Timer", color = Suave, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                listOf(listOf(30, 60, 90, 120), listOf(150, 180, 240, 300)).forEach { linha ->
                    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        linha.forEach { s ->
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Cartao2).clickable { iniciar(s) }.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(mmss(s.toLong()), fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(min, { min = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("min") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(seg, { seg = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("seg") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    TextButton(onClick = { val t = (min.toIntOrNull() ?: 0) * 60 + (seg.toIntOrNull() ?: 0); if (t > 0) iniciar(t) }) { Text("Iniciar") }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Lima).clickable { Cronometro.progressivo(); fechar() }.padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Cronômetro (contar para cima)", color = SobreAcento, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = fechar) { Text("Fechar") } },
    )
}
