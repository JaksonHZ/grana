package dev.grana

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max

enum class Tela { INICIO, EXTRATO, MOVIMENTO, ORCAMENTO, CARTAO, ASSINATURAS, PIX, INVEST, ATIVO, COLETOR }

class Dados(
    val acesso: Boolean,
    /** Mais recente primeiro. */
    val registros: List<Registro>,
    val movimentos: List<Movimento>,
    val ignorados: Map<String, Int>,
    /** Posições importadas da B3, mais antiga primeiro. */
    val posicoes: List<Posicao>,
    /** Movimentação importada da B3, mais antiga primeiro. */
    val lancamentos: List<Lancamento>,
    /** Última cotação baixada de cada código (e do Ibovespa, em [IBOV]). */
    val cotacoes: Map<String, Cotacao>,
    val categorias: Categorias,
    /** Limite por mês de cada categoria que tem um. */
    val orcamentos: Map<Categoria, Double>,
    /** Renda por mês informada na tela de parcelas; 0 quando não informada. */
    val renda: Double,
    /** Alocação alvo do rebalanceamento: classe da B3 → %. */
    val alvos: Map<String, Double>,
    /** CDI diário do último ano. */
    val cdi: List<Indicador>,
    val biometria: Boolean,
)

private val ZONA = ZoneId.systemDefault()
private fun data(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZONA).toLocalDate()
private fun hora(ms: Long) = DateTimeFormatter.ofPattern("HH:mm", BR).format(Instant.ofEpochMilli(ms).atZone(ZONA))
private fun mesDe(ms: Long) = YearMonth.from(data(ms))
private fun nomeMes(m: YearMonth) = DateTimeFormatter.ofPattern("MMMM", BR).format(m)

private fun quandoCurto(ms: Long): String {
    val hoje = LocalDate.now()
    return when (val d = data(ms)) {
        hoje -> hora(ms)
        hoje.minusDays(1) -> "ontem"
        else -> DateTimeFormatter.ofPattern("d MMM", BR).format(d)
    }
}

private fun nomeDia(d: LocalDate): String {
    val hoje = LocalDate.now()
    val base = DateTimeFormatter.ofPattern(if (d.year == hoje.year) "d 'de' MMMM" else "d 'de' MMMM 'de' yyyy", BR).format(d)
    return when (d) {
        hoje -> "Hoje, $base"
        hoje.minusDays(1) -> "Ontem, $base"
        else -> base
    }
}

fun nomeBanco(pacote: String) = BANCOS[pacote] ?: pacote

private fun soma(ms: List<Movimento>, direcao: Direcao, mes: YearMonth) =
    ms.filter { it.direcao == direcao && mesDe(it.quando) == mes }.sumOf { it.valor }

// ---------- Início ----------

@Composable
fun Inicio(d: Dados, oculto: Boolean, alternarOculto: () -> Unit, abrirMovimento: (Movimento) -> Unit, ir: (Tela) -> Unit) {
    val mes = YearMonth.now()
    val gasto = soma(d.movimentos, Direcao.SAIDA, mes)
    val anterior = soma(d.movimentos, Direcao.SAIDA, mes.minusMonths(1))

    Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().background(Cor.Verde).statusBarsPadding()
                .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                buildAnnotatedString { append("grana"); withStyle(SpanStyle(color = Cor.Lima)) { append(".") } },
                Modifier.weight(1f).semantics { heading() },
                style = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Color.White),
            )
            BotaoIcone(
                if (oculto) Icones.olhoFechado else Icones.olho,
                if (oculto) "Mostrar valores" else "Esconder valores",
                Color.White, alternarOculto,
            )
            BotaoIcone(Icones.ajustes, "Ajustes", Color.White) { ir(Tela.COLETOR) }
        }

        if (!d.acesso) Aviso("O Grana não está lendo as notificações", "Toque para liberar o acesso") { ir(Tela.COLETOR) }
        val ultima = d.posicoes.lastOrNull()
        if (ultima != null && YearMonth.from(ultima.data) < mes.minusMonths(1)) Aviso(
            "Hora de atualizar os investimentos", "Importe a posição de ${nomeMes(mes.minusMonths(1))} da B3",
        ) { ir(Tela.INVEST) }
        val subiu = remember(d.movimentos, d.categorias) { assinaturas(d.movimentos, d.categorias).filter { it.subiu } }
        subiu.firstOrNull()?.let { a ->
            Aviso("${a.nome} ficou mais cara", if (oculto) "Toque para ver as assinaturas" else "De ${brl(a.anterior!!)} para ${brl(a.valor)} por mês") {
                ir(Tela.ASSINATURAS)
            }
        }

        Column(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir extrato") { ir(Tela.EXTRATO) }.padding(24.dp),
            verticalArrangement = spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Gastos de ${nomeMes(mes)}", 16, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icone(Icones.seta, Cor.Texto2, 20.dp)
            }
            T(if (oculto) "R$ ••••" else brl(gasto), 30, FontWeight.Bold, fonte = Grotesk)
            if (anterior > 0 && !oculto) {
                val dif = gasto - anterior
                val antes = nomeMes(mes.minusMonths(1))
                if (dif <= 0) T("${brl(-dif)} a menos que em $antes", 14, FontWeight.Medium, Cor.Entrada)
                else T("${brl(dif)} a mais que em $antes", 14, FontWeight.Medium, Cor.Alerta)
            }
            T("Somado das notificações dos seus bancos", 13, cor = Cor.Texto2)
        }

        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
            horizontalArrangement = spacedBy(14.dp),
        ) {
            Atalho(Icones.calculadora, "Pix ou parcelar") { ir(Tela.PIX) }
            Atalho(Icones.lista, "Extrato") { ir(Tela.EXTRATO) }
            Atalho(Icones.pizza, "Orçamento") { ir(Tela.ORCAMENTO) }
            Atalho(Icones.cartao, "Parcelas") { ir(Tela.CARTAO) }
            Atalho(Icones.repetir, "Assinaturas") { ir(Tela.ASSINATURAS) }
            Atalho(Icones.grafico, "Investir") { ir(Tela.INVEST) }
        }

        Divisor()
        ResumoOrcamento(d, oculto) { ir(Tela.ORCAMENTO) }
        ResumoParcelas(d, oculto) { ir(Tela.CARTAO) }
        Divisor()

        Column(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir investimentos") { ir(Tela.INVEST) }.padding(24.dp),
            verticalArrangement = spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Investimentos", 16, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icone(Icones.seta, Cor.Texto2, 20.dp)
            }
            if (ultima == null) T("Importe a posição da B3 uma vez por mês para acompanhar aqui.", 14, cor = Cor.Texto2)
            else {
                val its = itens(ultima, d.cotacoes)
                T(if (oculto) "R$ ••••" else brl(its.sumOf { it.valor }), 24, FontWeight.Bold, fonte = Grotesk)
                T(
                    "Posição da B3 de ${DateTimeFormatter.ofPattern("dd/MM/yyyy", BR).format(ultima.data)}" +
                        if (its.any { it.cotacao != null }) ", com as cotações mais recentes" else "",
                    13, cor = Cor.Texto2,
                )
            }
        }

        Divisor()

        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                T("Últimas movimentações", 16, FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
                if (d.movimentos.isNotEmpty()) T(
                    "Ver tudo", 14, FontWeight.SemiBold, Cor.Verde,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { ir(Tela.EXTRATO) }.padding(12.dp),
                )
            }
            if (d.movimentos.isEmpty()) T(
                "Quando um banco avisar um Pix ou uma compra, ela aparece aqui.", 14, cor = Cor.Texto2,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            d.movimentos.take(5).forEach { LinhaMovimento(it, oculto, quandoCurto(it.quando), d.categorias) { abrirMovimento(it) } }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun Aviso(titulo: String, sub: String, onClick: () -> Unit) =
    Row(
        Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Cor.Nevoa).clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Cor.Verde), contentAlignment = Alignment.Center) {
            Icone(Icones.sino, Cor.Lima, 20.dp)
        }
        Column(verticalArrangement = spacedBy(2.dp)) {
            T(titulo, 14, FontWeight.SemiBold)
            T(sub, 13, cor = Cor.Texto2)
        }
    }

@Composable
private fun Atalho(i: ImageVector, nome: String, onClick: () -> Unit) =
    Column(
        Modifier.width(72.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = spacedBy(8.dp),
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Cor.Nevoa), contentAlignment = Alignment.Center) {
            Icone(i, Cor.Texto)
        }
        T(nome, 13, FontWeight.SemiBold, centro = true)
    }

@Composable
fun LinhaMovimento(m: Movimento, oculto: Boolean, quando: String, cats: Categorias, onClick: () -> Unit) {
    val entrada = m.direcao == Direcao.ENTRADA
    val valor = if (oculto) "••••" else (if (entrada) "+" else "−") + brl(m.valor)
    val detalhe = listOfNotNull(
        if (entrada) m.titulo.takeIf { m.alvo != null && it.isNotBlank() && m.pacote != CARTEIRA } else cats.de(m).nome,
        "${m.parcelas}x".takeIf { m.parcelas > 1 },
        nomeBanco(m.pacote),
        quando,
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Ver movimentação", onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Cor.Nevoa), contentAlignment = Alignment.Center) {
            Icone(if (entrada) Icones.entrada else Icones.saida, if (entrada) Cor.Entrada else Cor.Texto, 20.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
            T(m.alvo ?: m.titulo.ifBlank { nomeBanco(m.pacote) }, 15, FontWeight.SemiBold, linhas = 1)
            T(detalhe, 13, cor = Cor.Texto2, linhas = 1)
        }
        T(valor, 15, FontWeight.SemiBold, if (entrada && !oculto) Cor.Entrada else Cor.Texto, Grotesk)
    }
}

// ---------- Extrato ----------

private enum class Filtro(val nome: String) { TUDO("Tudo"), SAIDAS("Saídas"), ENTRADAS("Entradas") }

@Composable
fun Extrato(d: Dados, oculto: Boolean, abrirMovimento: (Movimento) -> Unit, voltar: () -> Unit) {
    val movs = d.movimentos
    var filtro by rememberSaveable { mutableStateOf(Filtro.TUDO) }
    val porDia = movs
        .filter { filtro == Filtro.TUDO || (filtro == Filtro.ENTRADAS) == (it.direcao == Direcao.ENTRADA) }
        .groupBy { data(it.quando) }
    val mes = YearMonth.now()
    val resumo = if (oculto) "Valores escondidos"
    else "${nomeMes(mes).replaceFirstChar(Char::titlecase)} · saiu ${brl(soma(movs, Direcao.SAIDA, mes))} · entrou ${brl(soma(movs, Direcao.ENTRADA, mes))}"

    LazyColumn(Modifier.fillMaxSize().background(Color.White), contentPadding = WindowInsets.systemBars.asPaddingValues()) {
        item { Topo("Extrato", voltar) }
        item {
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = spacedBy(8.dp)) {
                Filtro.entries.forEach { f -> Chip(f.nome, f == filtro) { filtro = f } }
            }
        }
        item { T(resumo, 13, cor = Cor.Texto2, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp)) }
        porDia.forEach { (dia, ms) ->
            item(key = dia.toString()) {
                T(
                    nomeDia(dia), 13, FontWeight.SemiBold, Cor.Texto2,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp).semantics { heading() },
                )
            }
            items(ms) { Box(Modifier.padding(horizontal = 24.dp)) { LinhaMovimento(it, oculto, hora(it.quando), d.categorias) { abrirMovimento(it) } } }
        }
        if (porDia.isEmpty()) item {
            T("Nada por aqui ainda.", 14, cor = Cor.Texto2, modifier = Modifier.padding(24.dp))
        }
    }
}

@Composable
fun Chip(nome: String, ativo: Boolean, onClick: () -> Unit) =
    Box(
        Modifier.heightIn(min = 48.dp).selectable(ativo, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val forma = RoundedCornerShape(18.dp)
        Box(
            Modifier.height(36.dp).clip(forma)
                .then(if (ativo) Modifier.background(Cor.Texto) else Modifier.border(1.dp, Cor.Linha, forma))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { T(nome, 14, FontWeight.SemiBold, if (ativo) Color.White else Cor.Texto) }
    }

// ---------- Pix ou parcelar ----------

@Composable
fun PixOuParcelar(taxas: Taxas?, voltar: () -> Unit) {
    var preco by rememberSaveable { mutableStateOf("") }
    var desconto by rememberSaveable { mutableStateOf("5") }
    var parcelas by rememberSaveable { mutableStateOf("10") }
    var taxaManual by rememberSaveable { mutableStateOf<String?>(null) }
    val p = numeroBr(preco)
    val d = numeroBr(desconto)
    val n = numeroBr(parcelas)?.toInt()
    // O dinheiro de cada parcela fica guardado até ela vencer: o IR sai pelo prazo médio, (n + 1) / 2 meses.
    val diasMedio = ((n ?: 1) + 1) * 15
    val auto = taxas?.let { taxaLiquidaMes(it.cdi.valor, diasMedio) }
    val taxa = taxaManual ?: auto?.let { "%.2f".format(BR, it) } ?: "0,85"
    val t = numeroBr(taxa)
    val r = if (p != null && p > 0 && d != null && d >= 0 && d < 100 && n != null && n >= 1 && t != null && t >= 0)
        pixOuParcelado(p, d, n, t) else null

    Column(Modifier.fillMaxSize().background(Color.White).systemBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
        Topo(null, voltar)
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp), verticalArrangement = spacedBy(12.dp)) {
            T("Pix ou parcelar?", 24, FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            T("Compara o desconto à vista com parcelar sem juros e deixar o dinheiro rendendo.", 14, cor = Cor.Texto2)
            Campo("Preço", preco, { preco = it }, prefixo = "R$")
            Row(horizontalArrangement = spacedBy(12.dp)) {
                Campo("Desconto no Pix", desconto, { desconto = it }, Modifier.weight(1f), sufixo = "%")
                Campo("Parcelas sem juros", parcelas, { parcelas = it }, Modifier.weight(1f), sufixo = "×", inteiro = true)
            }
            Campo("Seu dinheiro rende ao mês", taxa, { taxaManual = it }, sufixo = "%")
            when {
                taxaManual != null && auto != null -> T(
                    "Voltar para o CDI de hoje", 13, FontWeight.SemiBold, Cor.Verde,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { taxaManual = null }.padding(vertical = 12.dp),
                )
                taxas != null -> T(
                    "100% do CDI de hoje (${"%.2f".format(BR, taxas.cdi.valor)}% ao ano), já sem os " +
                        "${"%.1f".format(BR, aliquotaIr(diasMedio))}% de IR do prazo médio das parcelas.",
                    13, cor = Cor.Texto2,
                )
                else -> T("0,85% é perto de 100% do CDI, já sem o IR. Com internet, o app usa o CDI de hoje.", 13, cor = Cor.Texto2)
            }
            Resultado(r, n ?: 0)
            T(
                "Considera a 1ª parcela em 30 dias e o dinheiro guardado rendendo até cada vencimento. " +
                    "Se você não for investir a diferença, fique com o Pix.",
                12, cor = Cor.Texto2,
            )
        }
    }
}

@Composable
fun Campo(
    rotulo: String,
    valor: String,
    mudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    prefixo: String? = null,
    sufixo: String? = null,
    inteiro: Boolean = false,
) {
    val estilo = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Cor.Texto)
    Column(modifier, verticalArrangement = spacedBy(6.dp)) {
        T(rotulo, 13, FontWeight.SemiBold, Cor.Texto2)
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(Cor.Nevoa).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(6.dp),
        ) {
            if (prefixo != null) BasicText(prefixo, style = estilo)
            BasicTextField(
                valor,
                { novo -> mudar(novo.filter { it.isDigit() || it == ',' || it == '.' }) },
                Modifier.weight(1f).semantics { contentDescription = rotulo },
                textStyle = estilo,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (inteiro) KeyboardType.Number else KeyboardType.Decimal),
                cursorBrush = SolidColor(Cor.Verde),
            )
            if (sufixo != null) BasicText(sufixo, style = estilo)
        }
    }
}

@Composable
private fun Resultado(r: PixOuParcelado?, n: Int) =
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(20.dp)).background(Cor.Verde).padding(20.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = spacedBy(6.dp),
    ) {
        T("RESULTADO", 12, FontWeight.SemiBold, Cor.Lima)
        if (r == null) {
            T("Preencha o preço", 26, FontWeight.Bold, Color.White, Grotesk)
            T("O resultado aparece aqui enquanto você digita.", 14, cor = Cor.SobreVerde)
        } else {
            val e = r.economiaNoPix
            val (titulo, frase) = when {
                abs(e) < 1 -> "Tanto faz" to "A diferença fica abaixo de R$ 1. Escolha o que for mais prático."
                e > 0 -> "Pague no Pix" to "Você economiza ${brl(e)} em dinheiro de hoje."
                else -> "Parcele sem juros" to "Deixando o dinheiro rendendo, você fica com ${brl(-e)} a mais."
            }
            T(titulo, 26, FontWeight.Bold, Color.White, Grotesk)
            T(frase, 14, cor = Cor.SobreVerde)
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(Color(0xFF2F7A62)))
            LinhaResultado("No Pix", brl(r.pix))
            LinhaResultado("$n× de ${brl(r.parcela)}, em dinheiro de hoje", brl(r.valorHoje))
            T(
                "O Pix compensa com desconto a partir de ${"%.2f".format(BR, max(0.0, r.descontoMinimo))}%.",
                13, cor = Cor.SobreVerde, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }

@Composable
fun LinhaResultado(rotulo: String, valor: String) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(12.dp)) {
        T(rotulo, 14, cor = Cor.SobreVerde, modifier = Modifier.weight(1f))
        T(valor, 15, FontWeight.Bold, Color.White, Grotesk)
    }

// ---------- Coletor ----------

@Composable
fun TelaColetor(d: Dados, voltar: () -> Unit, ligarDigital: (Boolean) -> Unit, abrirAcesso: () -> Unit) {
    val naoViraram = d.registros.filter { interpretar(it) == null }.groupingBy { nomeBanco(it.pacote) }.eachCount()
    val fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm", BR)

    LazyColumn(Modifier.fillMaxSize().background(Color.White), contentPadding = WindowInsets.systemBars.asPaddingValues()) {
        item { Topo("Ajustes", voltar) }
        item { Subtitulo("Segurança") }
        item {
            Interruptor(
                "Pedir a digital ao abrir", "Ou a senha do celular. Pede de novo depois de 1 minuto fora do app.",
                d.biometria, ligarDigital,
            )
        }
        item { Subtitulo("Coletor de notificações") }
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = spacedBy(12.dp)) {
                T(
                    if (d.acesso) "Lendo as notificações dos bancos" else "Sem acesso às notificações",
                    16, FontWeight.SemiBold, if (d.acesso) Cor.Entrada else Cor.Alerta,
                )
                T("${d.registros.size} notificações de banco guardadas, ${d.movimentos.size} viraram movimentações.", 14, cor = Cor.Texto2)
                BotaoPrimario(if (d.acesso) "Acesso às notificações" else "Liberar acesso", abrirAcesso)
            }
        }
        if (naoViraram.isNotEmpty()) {
            item { Subtitulo("Notificações que não viraram movimentação") }
            items(naoViraram.toList()) { (banco, n) -> LinhaSimples(banco, "$n") }
        }
        if (d.ignorados.isNotEmpty()) {
            item { Subtitulo("Apps fora da lista que falaram de R$") }
            items(d.ignorados.toList()) { (pacote, n) -> LinhaSimples(pacote, "$n×") }
            item {
                T(
                    "Se algum for banco, adicione o pacote em BANCOS, no Coletor.kt.", 13, cor = Cor.Texto2,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
        }
        item { Subtitulo("Últimas notificações guardadas") }
        items(d.registros.take(50)) { r ->
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = spacedBy(2.dp)) {
                T("${fmt.format(Instant.ofEpochMilli(r.quando).atZone(ZONA))} · ${nomeBanco(r.pacote)}", 12, FontWeight.SemiBold, Cor.Texto2)
                if (r.titulo.isNotBlank()) T(r.titulo, 14, FontWeight.SemiBold)
                T(r.corpo, 13, fonte = FontFamily.Monospace)
            }
        }
    }
}

@Composable
fun Subtitulo(s: String) = T(
    s, 16, FontWeight.SemiBold,
    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp).semantics { heading() },
)

@Composable
private fun LinhaSimples(nome: String, valor: String) =
    Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = spacedBy(12.dp)) {
        T(nome, 14, modifier = Modifier.weight(1f), linhas = 1)
        T(valor, 14, FontWeight.SemiBold, fonte = Grotesk)
    }
