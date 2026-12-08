package dev.grana

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale

object Cor {
    val Verde = Color(0xFF0F5C45)
    val VerdeEscuro = Color(0xFF0B4A37)
    val Lima = Color(0xFFC6F36B)
    val SobreVerde = Color(0xFFE3EEE8)
    val Texto = Color(0xFF16201B)
    val Texto2 = Color(0xFF5B6660)
    val Nevoa = Color(0xFFF2F3F0)
    val Linha = Color(0xFFE4E7E2)
    val Entrada = Color(0xFF0F7A4F)
    val Alerta = Color(0xFFB54708)
}

// Só Space Grotesk, para números e títulos; o resto usa a fonte do sistema.
val Grotesk = FontFamily(
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold),
)

val BR: Locale = Locale.forLanguageTag("pt-BR")
fun brl(v: Double): String = NumberFormat.getCurrencyInstance(BR).format(v)

/** Ícones de traço desenhados a partir de caminhos SVG (grade 24×24, traço 2). */
object Icones {
    val olho = icone("M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z", "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0")
    val olhoFechado = icone(
        "M3 3l18 18",
        "M10.6 5.1A10 10 0 0 1 12 5c6.5 0 10 7 10 7a17 17 0 0 1-3.2 4.1M6.6 6.6A17 17 0 0 0 2 12s3.5 7 10 7a9.7 9.7 0 0 0 5.4-1.6",
        "M9.9 9.9a3 3 0 0 0 4.2 4.2",
    )
    val ajustes = icone("M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6")
    val calculadora = icone(
        "M6 2h12a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z",
        "M8 6h8M8 11h.01M12 11h.01M16 11h.01M8 15h.01M12 15h.01M16 15h.01M8 19h.01M12 19h.01M16 19h.01",
    )
    val lista = icone("M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01")
    val voltar = icone("M19 12H5M12 19l-7-7 7-7")
    val seta = icone("M9 6l6 6-6 6")
    val entrada = icone("M17 7L7 17M17 17H7V7")
    val saida = icone("M7 17L17 7M7 7h10v10")
    val grafico = icone("M23 6l-9.5 9.5-5-5L1 18", "M17 6h6v6")
    val sino = icone("M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9", "M13.7 21a2 2 0 0 1-3.4 0")
    val cartao = icone("M3 5h18a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M1 10h22")
    val repetir = icone("M17 1l4 4-4 4", "M3 11V9a4 4 0 0 1 4-4h14", "M7 23l-4-4 4-4", "M21 13v2a4 4 0 0 1-4 4H3")
    val pizza = icone("M21.21 15.89A10 10 0 1 1 8 2.83", "M22 12A10 10 0 0 0 12 2v10z")
    val cadeado = icone("M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z", "M7 11V7a5 5 0 0 1 10 0v4")

    private fun icone(vararg caminhos: String) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        caminhos.forEach {
            addPath(
                addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

@Composable
fun T(
    s: String,
    tam: Int = 15,
    peso: FontWeight = FontWeight.Normal,
    cor: Color = Cor.Texto,
    fonte: FontFamily? = null,
    modifier: Modifier = Modifier,
    linhas: Int = Int.MAX_VALUE,
    centro: Boolean = false,
) = BasicText(
    s, modifier,
    style = TextStyle(
        fontSize = tam.sp, fontWeight = peso, color = cor, fontFamily = fonte,
        lineHeight = (tam * 1.35).sp, textAlign = if (centro) TextAlign.Center else TextAlign.Start,
    ),
    maxLines = linhas, overflow = TextOverflow.Ellipsis,
)

@Composable
fun Icone(i: ImageVector, cor: Color, tam: Dp = 24.dp, descricao: String? = null) =
    Image(i, descricao, Modifier.size(tam), colorFilter = ColorFilter.tint(cor))

@Composable
fun BotaoIcone(i: ImageVector, descricao: String, cor: Color, onClick: () -> Unit) =
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icone(i, cor, descricao = descricao) }

@Composable
fun Topo(titulo: String?, voltar: () -> Unit) =
    Row(Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BotaoIcone(Icones.voltar, "Voltar", Cor.Texto, voltar)
        if (titulo != null) T(titulo, 20, FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
    }

@Composable
fun Divisor() = Box(Modifier.fillMaxWidth().height(1.dp).background(Cor.Linha))

@Composable
fun BotaoPrimario(texto: String, onClick: () -> Unit) =
    Box(
        Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(Cor.Verde)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) { T(texto, 15, FontWeight.SemiBold, Color.White) }
