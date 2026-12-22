package br.com.tiago.treino

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException

internal enum class PaginaPerfil(val titulo: String) {
    PERFIL("Perfil"), DADOS("Dados pessoais"), RELOGIO("Relógio"), BALANCA("Balança"),
    MI("Mi Fitness"), AJUSTES("Configurações")
}

@Composable
private fun MiniDispositivo(relogio: Boolean) {
    Canvas(Modifier.size(74.dp)) {
        val u = size.minDimension / 100f
        fun ret(x: Int, y: Int, w: Int, h: Int, r: Int, cor: Long) {
            drawRoundRect(Color(cor), Offset(x*u, y*u), Size(w*u, h*u), CornerRadius(r*u))
        }
        if (relogio) {
            ret(32,0,36,100,9,0xFF485D53)
            ret(79,34,5,16,2,0xFF66786E)
            ret(19,17,62,66,20,0xFF252622)
            ret(23,21,54,58,17,0xFF10211D)
            val aro = Stroke(4*u, cap = StrokeCap.Round)
            drawCircle(Color(0xFF425647), 20*u, style = aro)
            drawArc(Lima, -90f, 265f, false, Offset(30*u,30*u), Size(40*u,40*u), style = aro)
            listOf(37 to 51, 44 to 51, 48 to 43, 52 to 57, 56 to 51, 63 to 51).zipWithNext { a, b ->
                drawLine(Color.White, Offset(a.first*u, a.second*u), Offset(b.first*u,b.second*u), 2.4f*u, StrokeCap.Round)
            }
        } else {
            ret(11,13,78,78,16,0xFFAAA095)
            ret(11,9,78,78,16,0xFFE7DFD4)
            ret(35,16,30,10,3,0xFF4B504B)
            ret(43,20,14,2,1,0xFFE1E9D7)
            for (x in listOf(28,72)) for (y in listOf(34,69)) {
                drawCircle(Color(0xFFC4BCB2), 9*u, Offset(x*u,y*u))
            }
        }
    }
}

@Composable
private fun resumoIntegracao(): String {
    val arquivos = LocalArquivos.current
    val contexto = LocalContext.current
    val escolhas = remember(arquivos) { arquivos.escolhasMi() }
    if (escolhas.isEmpty()) return "Configurar"
    var ativo by remember { mutableStateOf(false) }
    LifecycleResumeEffect(arquivos) {
        ativo = true
        onPauseOrDispose { ativo = false }
    }
    if (!ativo) return "Mi Fitness"
    val resumo by produceState("Verificando…", arquivos) {
        value = try {
            val permissoes = HealthConnectClient.getOrCreate(contexto).permissionController.getGrantedPermissions()
            val total = escolhas.permitidas(permissoes).size
            when (total) {
                0 -> "Mi Fitness pausado"
                1 -> "Mi Fitness · 1 ativo"
                else -> "Mi Fitness · $total ativos"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "Acesso indisponível"
        }
    }
    return resumo
}

@Composable
internal fun Dispositivos(pagina: PaginaPerfil, ir: (PaginaPerfil) -> Unit) {
    val resumo = if (pagina == PaginaPerfil.BALANCA) "" else resumoIntegracao()
    if (pagina == PaginaPerfil.PERFIL) {
        Text("Integrações", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (destino in listOf(PaginaPerfil.RELOGIO, PaginaPerfil.BALANCA)) {
                val relogio = destino == PaginaPerfil.RELOGIO
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp))
                    .background(Cartao).clickable { ir(destino) }.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally)) { MiniDispositivo(relogio) }
                    Text(destino.titulo, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(if (relogio) resumo else "Planejada", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        return
    }
    val relogio = pagina == PaginaPerfil.RELOGIO
    if (relogio) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cartao)
            .clickable { ir(PaginaPerfil.MI) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniDispositivo(true)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Mi Fitness", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text(resumo.removePrefix("Mi Fitness · "), style = MaterialTheme.typography.bodySmall)
                Text("Configurar ›", color = Lima)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(20.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MiniDispositivo(false)
            Column(Modifier.weight(1f)) {
                Text("Sem balança conectada", fontWeight = FontWeight.Bold)
                TextButton(onClick = { ir(PaginaPerfil.DADOS) }) { Text("Informar peso manualmente") }
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    Text("Integrações ainda indisponíveis", fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    val nomes = if (relogio) listOf("Samsung Health", "Garmin Connect", "Fitbit")
        else listOf("Zepp Life", "Withings", "RENPHO Health", "Huawei Health")
    Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(18.dp))) {
        nomes.forEachIndexed { i, nome ->
            if (i > 0) HorizontalDivider(color = Cartao2)
            Text(nome, Modifier.padding(16.dp), color = Suave)
        }
    }
}
