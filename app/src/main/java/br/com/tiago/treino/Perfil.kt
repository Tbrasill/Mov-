package br.com.tiago.treino

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Perfil local: nome e foto escolhidos no app; sem eles, valem o nome e a foto da conta Google. */
object Perfil {
    var versao by mutableIntStateOf(0)

    fun nome(arquivos: ArquivosConta, padrao: String?): String =
        arquivos.nome.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
            ?: padrao?.takeIf { it.isNotBlank() } ?: "Aluno"

    /** Recorta o centro em quadrado, reduz para até 512 px e guarda. */
    fun salvarFoto(c: Context, arquivos: ArquivosConta, uri: Uri): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var amostra = 1
        while (bounds.outWidth / amostra > 1024 && bounds.outHeight / amostra > 1024) amostra *= 2
        val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = amostra }) } ?: return false
        val lado = minOf(bmp.width, bmp.height)
        val quad = Bitmap.createBitmap(bmp, (bmp.width - lado) / 2, (bmp.height - lado) / 2, lado, lado)
        val fim = Bitmap.createScaledBitmap(quad, minOf(lado, 512), minOf(lado, 512), true)
        arquivos.foto.outputStream().use { fim.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        versao++
        true
    }.getOrDefault(false)

    fun removerFoto(arquivos: ArquivosConta) { arquivos.foto.delete(); versao++ }
}

/** Foto redonda: a escolhida no app, senão a do Google, senão a inicial do nome. */
@Composable
fun Avatar(tamanho: Dp, modifier: Modifier = Modifier, aoTocar: (() -> Unit)? = null) {
    val arquivos = LocalArquivos.current
    val u by rememberUsuario()
    val v = Perfil.versao
    val bmp = remember(v) { arquivos.foto.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }
    val nome = Perfil.nome(arquivos, u?.displayName)
    Box(modifier.size(tamanho).clip(CircleShape).then(if (aoTocar != null) Modifier.clickable { aoTocar() } else Modifier).background(Cartao2), contentAlignment = Alignment.Center) {
        val google = u?.photoUrl?.toString()
        when {
            bmp != null -> Image(bmp.asImageBitmap(), "Foto de perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            google != null -> AsyncImage(google.replace("=s96-c", "=s400-c"), "Foto de perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> Image(painterResource(R.drawable.malu_avatar), "Malu", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun DadosPessoaisTela(voltar: () -> Unit) {
    val c = LocalContext.current
    val arquivos = LocalArquivos.current
    val u by rememberUsuario()
    val v = Perfil.versao
    val escopo = rememberCoroutineScope()
    val nomeInicial = remember(arquivos) { Perfil.nome(arquivos, u?.displayName) }
    var nome by remember(arquivos) { mutableStateOf(nomeInicial) }
    val leitura by produceState<Result<Medidas>?>(null, arquivos) {
        value = withContext(Dispatchers.IO) { runCatching { lerMedidas(arquivos) } }
    }
    var medidas by remember(arquivos, leitura) { mutableStateOf(leitura?.getOrNull() ?: Medidas()) }
    var salvando by remember(arquivos) { mutableStateOf(false) }
    var erro by remember(arquivos) { mutableStateOf<String?>(null) }
    var descartar by remember(arquivos) { mutableStateOf(false) }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) Perfil.salvarFoto(c, arquivos, uri) }
    val temFotoLocal = remember(v) { arquivos.foto.exists() }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        androidx.activity.compose.BackHandler(enabled = salvando) {}
        Topo("Dados pessoais", { if (!salvando) voltar() })
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(120.dp) { escolher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            Spacer(Modifier.height(10.dp))
            Text("Trocar foto", color = Lima, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { escolher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            if (temFotoLocal) Text("Usar a foto do Google", color = Suave, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).clickable { Perfil.removerFoto(arquivos) })
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = nome, onValueChange = { nome = it.take(30) }, label = { Text("Nome") }, singleLine = true, enabled = !salvando, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Text("Dados opcionais, salvos só neste aparelho. A data calcula a idade e substitui a idade anterior ao salvar. Para apagar, deixe o campo vazio e salve.",
            color = Suave, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
        when {
            leitura == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            leitura?.isFailure == true -> {
                Text("Não foi possível ler as medidas. Você pode salvar o nome mesmo assim.",
                    color = MaterialTheme.colorScheme.error)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = descartar, onCheckedChange = { descartar = it }, enabled = !salvando)
                    Text("Excluir medidas ilegíveis ao salvar")
                }
            }
            else -> {
                val nascimento = medidas.nascimento
                val idade = idadeCompleta(nascimento)
                val erroData = medidas.erroNascimento
                OutlinedTextField(
                    value = nascimento,
                    onValueChange = { texto ->
                        val numeros = texto.filter { it in '0'..'9' }
                        if (numeros.length <= 8) medidas = medidas.copy(nascimento = numeros)
                    },
                    enabled = !salvando, singleLine = true,
                    label = { Text("Data de nascimento") },
                    placeholder = { Text("DD/MM/AAAA") },
                    visualTransformation = mascaraNascimento,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    isError = nascimento.length == 8 && erroData != null,
                    supportingText = {
                        Text(when {
                            idade != null -> if (idade == 1) "1 ano" else "$idade anos"
                            nascimento.length == 8 && erroData != null -> erroData
                            nascimento.isNotEmpty() -> "Complete os 8 dígitos da data."
                            else -> "DD/MM/AAAA"
                        })
                    }
                )
                if (nascimento.isEmpty() && medidas.idade.isNotEmpty()) {
                    Text("Idade informada anteriormente · ${medidas.idade} anos", fontSize = 13.sp)
                    TextButton(enabled = !salvando, onClick = { medidas = medidas.copy(idade = "") }) {
                        Text("Remover idade anterior")
                    }
                }
                CampoFisico("Peso", "kg", medidas.peso, medidas.erroPeso, !salvando) {
                    medidas = medidas.copy(peso = it)
                }
                CampoFisico("Altura", "cm", medidas.altura, medidas.erroAltura, !salvando, acao = ImeAction.Done) {
                    medidas = medidas.copy(altura = it)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                enabled = !salvando && leitura != null && medidas.validas,
                onClick = {
                    salvando = true
                    erro = null
                    val gravarMedidas = leitura?.isSuccess == true || descartar
                    escopo.launch {
                        erro = withContext(Dispatchers.IO) {
                            salvarPerfil(arquivos, nome, medidas.takeIf { gravarMedidas })
                        }
                        Perfil.versao++
                        salvando = false
                        if (erro == null) voltar()
                    }
                },
            ) { Text(if (salvando) "Salvando…" else "Salvar", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun CampoFisico(
    titulo: String,
    unidade: String,
    valor: String,
    erro: String?,
    habilitado: Boolean,
    teclado: KeyboardType = KeyboardType.Decimal,
    acao: ImeAction = ImeAction.Next,
    alterar: (String) -> Unit,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = { alterar(it.trim()) },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        enabled = habilitado,
        label = { Text(titulo) },
        suffix = { Text(unidade) },
        singleLine = true,
        isError = erro != null,
        supportingText = if (erro == null) null else ({ Text(erro) }),
        keyboardOptions = KeyboardOptions(keyboardType = teclado, imeAction = acao),
    )
}

private val mascaraNascimento = VisualTransformation { entrada ->
    val data = entrada.text.let { listOf(it.take(2), it.drop(2).take(2), it.drop(4)).filter(String::isNotEmpty).joinToString("/") }
    TransformedText(AnnotatedString(data), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = offset + listOf(2, 4).count { offset > it }
        override fun transformedToOriginal(offset: Int) = offset - listOf(2, 5).count { offset > it }
    })
}
