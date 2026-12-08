package dev.grana

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Cores por entidade, validadas para daltonismo (ordem fixa: nunca trocar a cor de uma classe pela posição dela).
val PALETA = listOf(Color(0xFF0F7A5A), Color(0xFF2A78D6), Color(0xFFEB6834), Color(0xFF6250D6), Color(0xFFEDA100), Color(0xFFE87BA4))
val COR_OUTROS = Color(0xFF9AA39E)

fun corClasse(classe: String) = when (normal(classe)) {
    "acoes" -> PALETA[0]
    "tesouro direto" -> PALETA[1]
    "fundo de investimento" -> PALETA[2]
    "etf" -> PALETA[3]
    "renda fixa" -> PALETA[4]
    "bdr" -> PALETA[5]
    else -> COR_OUTROS
}

private val tracejado = PathEffect.dashPathEffect(floatArrayOf(12f, 12f))

/**
 * Linha com área. Toque ou arraste para ler um ponto; sem toque, a leitura é a do último.
 * [referencia] vira uma linha tracejada (o preço médio, por exemplo).
 */
@Composable
fun GraficoLinha(
    pontos: List<Pair<String, Double>>,
    leitura: (String, Double) -> String,
    descricao: String,
    eixo: List<String>,
    referencia: Double? = null,
    fundo: Color = Color.White,
) = Column(verticalArrangement = spacedBy(6.dp)) {
    var sel by remember(pontos) { mutableStateOf<Int?>(null) }
    val i = (sel ?: pontos.lastIndex).coerceIn(0, pontos.lastIndex)
    T(
        leitura(pontos[i].first, pontos[i].second), 13, FontWeight.SemiBold,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Canvas(
        Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = descricao }
            .pointerInput(pontos) { detectTapGestures { sel = indice(it.x, size.width, pontos.size) } }
            .pointerInput(pontos) { detectHorizontalDragGestures { m, _ -> sel = indice(m.position.x, size.width, pontos.size) } },
    ) {
        val vals = pontos.map { it.second } + listOfNotNull(referencia)
        val folga = (vals.max() - vals.min()).takeIf { it > 0 }?.times(0.08) ?: (vals.max() * 0.05 + 1)
        val lo = vals.min() - folga
        val hi = vals.max() + folga
        val margem = 6.dp.toPx()
        val topo = 8.dp.toPx()
        val base = size.height - 1.dp.toPx()
        fun x(k: Int) = margem + (size.width - 2 * margem) * k / (pontos.size - 1).coerceAtLeast(1)
        fun y(v: Double) = (base - (v - lo) / (hi - lo) * (base - topo)).toFloat()

        drawLine(Cor.Linha, Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
        val area = Path().apply {
            moveTo(x(0), base)
            pontos.forEachIndexed { k, p -> lineTo(x(k), y(p.second)) }
            lineTo(x(pontos.lastIndex), base)
            close()
        }
        drawPath(area, Cor.Verde.copy(alpha = 0.10f))
        referencia?.let { drawLine(Cor.Texto2, Offset(0f, y(it)), Offset(size.width, y(it)), 1.dp.toPx(), pathEffect = tracejado) }
        val linha = Path().apply { pontos.forEachIndexed { k, p -> if (k == 0) moveTo(x(k), y(p.second)) else lineTo(x(k), y(p.second)) } }
        drawPath(linha, Cor.Verde, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (sel != null) drawLine(Cor.Texto2.copy(alpha = 0.5f), Offset(x(i), topo), Offset(x(i), base), 1.dp.toPx())
        drawCircle(fundo, 6.dp.toPx(), Offset(x(i), y(pontos[i].second)))
        drawCircle(Cor.Verde, 4.dp.toPx(), Offset(x(i), y(pontos[i].second)))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { eixo.forEach { T(it, 12, cor = Cor.Texto2) } }
}

private fun indice(x: Float, largura: Int, n: Int) = ((x / largura) * (n - 1)).roundToInt().coerceIn(0, n - 1)

/** Rosca com 2 dp de folga entre as fatias; o texto do centro vem por cima. */
@Composable
fun Rosca(fatias: List<Pair<Double, Color>>, centro: String, sub: String, descricao: String) =
    Box(Modifier.size(140.dp).semantics(mergeDescendants = true) { contentDescription = descricao }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val traco = 22.dp.toPx()
            val r = (size.minDimension - traco) / 2
            val total = fatias.sumOf { it.first }.takeIf { it > 0 } ?: return@Canvas
            val folga = Math.toDegrees(2.dp.toPx() / r.toDouble()).toFloat()
            var inicio = -90f
            fatias.forEach { (v, cor) ->
                val angulo = (v / total * 360).toFloat()
                if (angulo > folga) drawArc(
                    cor, inicio, angulo - folga, false, Offset(traco / 2, traco / 2), Size(2 * r, 2 * r), style = Stroke(traco),
                )
                inicio += angulo
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T(centro, 20, FontWeight.Bold, fonte = Grotesk)
            T(sub, 12, cor = Cor.Texto2)
        }
    }

/** Barras com topo arredondado; toque numa barra para ler o valor dela, de novo para voltar à leitura geral. */
@Composable
fun GraficoBarras(barras: List<Pair<String, Double>>, leitura: (Int?) -> String, descricao: String, media: Double?) =
    Column(verticalArrangement = spacedBy(6.dp)) {
        var sel by remember(barras) { mutableStateOf<Int?>(null) }
        T(leitura(sel), 13, FontWeight.SemiBold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Canvas(
            Modifier.fillMaxWidth().height(130.dp).semantics { contentDescription = descricao }
                .pointerInput(barras) {
                    detectTapGestures {
                        val k = (it.x / size.width * barras.size).toInt().coerceIn(0, barras.lastIndex)
                        sel = if (sel == k) null else k
                    }
                },
        ) {
            val fatia = size.width / barras.size
            val largura = fatia * 0.7f
            val maior = barras.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
            val topo = 6.dp.toPx()
            val base = size.height - 1.dp.toPx()
            val raio = CornerRadius(4.dp.toPx())
            drawLine(Cor.Linha, Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
            barras.forEachIndexed { k, (_, v) ->
                if (v <= 0) return@forEachIndexed
                val h = (v / maior * (base - topo)).toFloat()
                val x = fatia * k + (fatia - largura) / 2
                drawPath(
                    Path().apply { addRoundRect(RoundRect(Rect(x, base - h, x + largura, base), raio, raio, CornerRadius.Zero, CornerRadius.Zero)) },
                    if (sel == null || sel == k) Cor.Verde else Cor.Verde.copy(alpha = 0.35f),
                )
            }
            media?.takeIf { it > 0 }?.let {
                val y = (base - it / maior * (base - topo)).toFloat()
                drawLine(Cor.Texto2, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = tracejado)
            }
        }
        Row(Modifier.fillMaxWidth()) { barras.forEach { T(it.first, 11, cor = Cor.Texto2, modifier = Modifier.weight(1f), centro = true) } }
    }
