package dev.grana

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.pow

private val CORRETORAS = setOf("br.com.xp.carteira", "br.com.rico.mobile", "us.avenue", "com.binance.dev")

private val DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy", BR)
private val DIA_MES = DateTimeFormatter.ofPattern("d 'de' MMMM", BR)
private val MES = DateTimeFormatter.ofPattern("MMMM", BR)
private val MES_ANO = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", BR)

private fun pct(v: Double) = "%.2f".format(BR, v) + "%"
private fun pct0(v: Double) = "%.0f".format(BR, v) + "%"
private fun aliq(v: Double) = (if (v % 1.0 == 0.0) "%.0f" else "%.1f").format(BR, v) + "%"
private fun sinal(v: Double) = if (v >= 0) "+" else "−"
private fun reaisSinal(v: Double) = sinal(v) + brl(abs(v))
private fun pctSinal(v: Double) = sinal(v) + "%.1f".format(BR, abs(v)) + "%"
private fun corSinal(v: Double) = if (v >= 0) Cor.Entrada else Cor.Alerta
private fun reais(v: Double, oculto: Boolean) = if (oculto) "R$ ••••" else brl(v)
private fun qtd(v: Double) = (if (v % 1.0 == 0.0) "%,.0f" else "%,.2f").format(BR, v)
private fun mesCurto(m: YearMonth) = DateTimeFormatter.ofPattern("MMM", BR).format(m).removeSuffix(".")
private fun quando(ms: Long) = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm", BR).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
private fun diaDe(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
private fun noPregao(ms: Long) = if (diaDe(ms) == LocalDate.now()) "hoje" else "no último pregão"
private fun horaCotacao(ms: Long) =
    if (diaDe(ms) == LocalDate.now()) "hoje, " + DateTimeFormatter.ofPattern("HH:mm", BR).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    else quando(ms)

private fun unidade(classe: String) = when (normal(classe)) {
    "acoes" -> "ações"
    "bdr" -> "BDRs"
    else -> "cotas"
}

private fun selo(i: Item) = i.codigo.take(4).ifEmpty {
    when (normal(i.classe)) {
        "tesouro direto" -> "TD"
        "renda fixa" -> "RF"
        "fundo de investimento" -> "FI"
        else -> i.classe.take(2).uppercase()
    }
}

enum class Aba(val nome: String) { CARTEIRA("Carteira"), PROVENTOS("Proventos"), REBALANCEAR("Rebalancear"), SIMULAR("Simular") }

@Composable
fun Investimentos(
    d: Dados,
    taxas: Taxas?,
    baixando: Boolean,
    erro: String?,
    oculto: Boolean,
    cotando: Boolean,
    avisoImportacao: String?,
    importar: () -> Unit,
    atualizar: () -> Unit,
    abrirAtivo: (String) -> Unit,
    mudarAlvo: (String, Double?) -> Unit,
    voltar: () -> Unit,
) = Column(Modifier.fillMaxSize().background(Color.White).imePadding().verticalScroll(rememberScrollState())) {
    var aba by rememberSaveable { mutableStateOf(Aba.CARTEIRA) }
    Spacer(Modifier.statusBarsPadding())
    Topo("Investimentos", voltar)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = spacedBy(8.dp)) {
        Aba.entries.forEach { a -> Chip(a.nome, a == aba) { aba = a } }
    }
    when (aba) {
        Aba.CARTEIRA -> AbaCarteira(d, oculto, cotando, avisoImportacao, importar, abrirAtivo) { aba = Aba.PROVENTOS }
        Aba.PROVENTOS -> AbaProventos(d, oculto, avisoImportacao, importar, abrirAtivo)
        Aba.REBALANCEAR -> AbaRebalancear(d, mudarAlvo)
        Aba.SIMULAR -> AbaSimular(taxas, baixando, erro, d.registros, atualizar)
    }
    Spacer(Modifier.navigationBarsPadding().height(24.dp))
}

// ---------- Carteira ----------

@Composable
private fun AbaCarteira(
    d: Dados, oculto: Boolean, cotando: Boolean, aviso: String?, importar: () -> Unit, abrirAtivo: (String) -> Unit, verProventos: () -> Unit,
) {
    val ultima = d.posicoes.lastOrNull()
    if (ultima == null) {
        CartaoB3(d, aviso, importar, Modifier.padding(top = 16.dp))
        return
    }
    val its = remember(ultima, d.cotacoes) { itens(ultima, d.cotacoes) }
    val total = its.sumOf { it.valor }
    val varDia = its.sumOf { it.variacaoDia }
    val hora = its.mapNotNull { it.cotacao?.hora }.maxOrNull()

    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = spacedBy(4.dp)) {
        T("Patrimônio na B3", 14, cor = Cor.Texto2)
        T(reais(total, oculto), 34, FontWeight.Bold, fonte = Grotesk)
        if (hora != null && !oculto) T(
            "${reaisSinal(varDia)} ${noPregao(hora)} (${pctSinal(varDia / (total - varDia) * 100)})", 15, FontWeight.SemiBold, corSinal(varDia),
        )
        T(
            when {
                cotando -> "Atualizando as cotações…"
                hora != null -> "Cotações de ${horaCotacao(hora)} · Yahoo Finance, com até 15 min de atraso"
                else -> "Valores da posição de ${DIA.format(ultima.data)}"
            },
            13, cor = Cor.Texto2,
        )
    }

    Evolucao(d.posicoes, oculto)
    Distribuicao(ultima, its, d.cotacoes)
    ContraMercado(its, d)

    val doze = remember(d.lancamentos) { proventos(d.lancamentos).filter { it.data > LocalDate.now().minusYears(1) }.sumOf { it.valor } }
    if (doze > 0) Row(
        Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Cor.Verde).clickable(onClickLabel = "Ver proventos", onClick = verProventos).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
            T("Proventos em 12 meses", 13, cor = Cor.SobreVerde)
            T(reais(doze, oculto), 20, FontWeight.Bold, Color.White, Grotesk)
            if (!oculto) T("Média de ${brl(doze / 12)} por mês", 13, cor = Cor.Lima)
        }
        Icone(Icones.seta, Cor.Lima)
    } else Box(Modifier.height(12.dp))

    Divisor()
    its.groupBy { it.classe }.entries.sortedByDescending { e -> e.value.sumOf { it.valor } }.forEach { (classe, l) ->
        val soma = l.sumOf { it.valor }
        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            T(nomeClasse(classe), 16, FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
            T("${reais(soma, oculto)} · ${pct0(soma / total * 100)}", 13, FontWeight.SemiBold, fonte = Grotesk)
        }
        l.forEach { i -> LinhaItem(i, total, oculto, if (i.codigo.isNotEmpty()) ({ abrirAtivo(i.codigo) }) else null) }
    }
    CartaoB3(d, aviso, importar, Modifier.padding(top = 24.dp))
}

@Composable
private fun Evolucao(posicoes: List<Posicao>, oculto: Boolean) = Column(
    Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Cor.Nevoa).padding(16.dp),
    verticalArrangement = spacedBy(8.dp),
) {
    val ultima = posicoes.last()
    val anterior = posicoes.getOrNull(posicoes.size - 2)
    Row(verticalAlignment = Alignment.CenterVertically) {
        T("Evolução", 15, FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (anterior != null && !oculto) {
            val dif = ultima.total - anterior.total
            T("${reaisSinal(dif)} desde ${DIA_MES.format(anterior.data)}", 13, FontWeight.SemiBold, corSinal(dif))
        }
    }
    if (anterior == null) T("Cada posição importada vira um ponto aqui. Com a do mês que vem, aparece a linha.", 13, cor = Cor.Texto2)
    else GraficoLinha(
        posicoes.map { DIA.format(it.data) to it.total },
        { dia, v -> "$dia: ${reais(v, oculto)}" },
        "Patrimônio de ${DIA.format(posicoes.first().data)} a ${DIA.format(ultima.data)}" +
            if (oculto) "" else ", de ${brl(posicoes.first().total)} para ${brl(ultima.total)}",
        listOf(MES_ANO.format(posicoes.first().data), MES_ANO.format(ultima.data)),
        fundo = Cor.Nevoa,
    )
    T("Pelo valor da B3 em cada posição, contando o que você aplicou e resgatou.", 12, cor = Cor.Texto2)
}

@Composable
private fun Distribuicao(p: Posicao, its: List<Item>, cotacoes: Map<String, Cotacao>) {
    var porInstituicao by rememberSaveable { mutableStateOf(false) }
    val fatias = (if (!porInstituicao) {
        its.groupBy { it.classe }.map { (c, l) -> Triple(nomeClasse(c), l.sumOf { it.valor }, corClasse(c)) }
    } else {
        val v = p.ativos.groupBy { it.instituicao.ifBlank { "Sem instituição" } }
            .mapValues { (_, l) -> l.sumOf { valorAtual(it, cotacoes[it.codigo]) } }
        // Cor pela ordem alfabética, para a mesma corretora manter a cor de um mês para o outro.
        val cor = v.keys.sorted().withIndex().associate { (k, n) -> n to (PALETA.getOrNull(k) ?: COR_OUTROS) }
        v.map { (n, x) -> Triple(n, x, cor.getValue(n)) }
    }).sortedByDescending { it.second }
    val total = fatias.sumOf { it.second }

    Subtitulo("Onde está seu dinheiro")
    Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = spacedBy(8.dp)) {
        Chip("Por classe", !porInstituicao) { porInstituicao = false }
        Chip("Por instituição", porInstituicao) { porInstituicao = true }
    }
    Row(
        Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(20.dp),
    ) {
        val n = fatias.size
        Rosca(
            fatias.map { it.second to it.third }, "$n",
            if (porInstituicao) if (n == 1) "instituição" else "instituições" else if (n == 1) "classe" else "classes",
            fatias.joinToString(", ") { "${it.first}, ${pct0(it.second / total * 100)}" },
        )
        Column(Modifier.weight(1f), verticalArrangement = spacedBy(8.dp)) {
            fatias.forEach { (nome, v, cor) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(cor))
                    T(nome, 13, modifier = Modifier.weight(1f), linhas = 1)
                    T(pct0(v / total * 100), 13, FontWeight.SemiBold, fonte = Grotesk)
                }
            }
        }
    }
}

@Composable
fun Selo(texto: String, tam: Int = 40) = Box(
    Modifier.size(tam.dp).clip(RoundedCornerShape((tam * 0.28).dp)).background(Cor.Nevoa),
    contentAlignment = Alignment.Center,
) { T(texto, if (tam > 44) 13 else 11, FontWeight.Bold, Cor.Verde, Grotesk) }

@Composable
private fun LinhaItem(i: Item, total: Double, oculto: Boolean, abrir: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().then(if (abrir != null) Modifier.clickable(onClickLabel = "Ver ${i.codigo}", onClick = abrir) else Modifier)
        .padding(horizontal = 24.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(12.dp),
) {
    Selo(selo(i))
    Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
        T(i.codigo.ifEmpty { i.produto }, 15, FontWeight.SemiBold, linhas = 2)
        val peso = "%.1f".format(BR, i.valor / total * 100) + "% da carteira"
        T(
            when {
                oculto -> peso
                i.codigo.isNotEmpty() && i.quantidade > 0 -> "${qtd(i.quantidade)} ${unidade(i.classe)} · $peso"
                i.aplicado > 0 -> "Aplicou ${brl(i.aplicado)}"
                else -> (i.instituicoes + peso).joinToString(" · ")
            },
            13, cor = Cor.Texto2, linhas = 1,
        )
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = spacedBy(2.dp)) {
        T(reais(i.valor, oculto), 15, FontWeight.SemiBold, fonte = Grotesk)
        val c = i.cotacao
        if (c != null) T("${pctSinal(c.variacao)} ${noPregao(c.hora)}", 13, FontWeight.Medium, corSinal(c.variacao))
        else if (i.aplicado > 0 && !oculto) T(reaisSinal(i.valor - i.aplicado), 13, FontWeight.Medium, corSinal(i.valor - i.aplicado))
    }
}

@Composable
private fun CartaoB3(d: Dados, aviso: String?, importar: () -> Unit, modifier: Modifier = Modifier) = Column(
    modifier.padding(horizontal = 24.dp).fillMaxWidth().border(1.dp, Cor.Linha, RoundedCornerShape(16.dp)).padding(16.dp),
    verticalArrangement = spacedBy(10.dp),
) {
    val ultima = d.posicoes.lastOrNull()
    T("Dados da B3", 15, FontWeight.SemiBold)
    if (ultima != null || d.lancamentos.isNotEmpty()) T(
        listOf(
            ultima?.let { "Posição de ${DIA.format(it.data)}" } ?: "Nenhuma posição importada",
            d.lancamentos.lastOrNull()?.let { "movimentação até ${DIA.format(it.data)}" } ?: "movimentação ainda não importada",
        ).joinToString(" · "),
        13, cor = Cor.Texto2,
    )
    if (ultima != null && YearMonth.from(ultima.data) < YearMonth.now().minusMonths(1)) T(
        "Já dá para importar a posição de ${MES.format(YearMonth.now().minusMonths(1))}.", 14, FontWeight.SemiBold, Cor.Alerta,
    )
    T(
        "Todo mês, na Área do Investidor da B3, baixe em Excel a Posição (Minhas carteiras › Investimentos) e a " +
            "Movimentação (Extratos › Movimentação). Na primeira vez, peça a Movimentação desde a sua primeira compra. " +
            "Depois escolha os dois arquivos de uma vez.",
        13, cor = Cor.Texto2,
    )
    if (aviso != null) T(aviso, 13, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    BotaoPrimario("Atualizar com a B3", importar)
}

@Composable
private fun ContraMercado(its: List<Item>, d: Dados) {
    var faixa by rememberSaveable { mutableStateOf(Faixa.A1) }
    val desde = LocalDate.now().minusMonths(faixa.meses)
    val linhas = listOfNotNull(
        retornoCarteira(its, desde)?.let { "Suas ações e fundos" to it },
        d.cotacoes[IBOV]?.let { retorno(it, desde) }?.let { "Ibovespa" to it },
        d.cdi.takeIf { it.isNotEmpty() && it.first().data <= desde.plusDays(7) }?.let { "CDI" to cdiAcumulado(it, desde) },
    )
    if (linhas.isEmpty()) return
    val maior = linhas.maxOf { abs(it.second) }.takeIf { it > 0 } ?: 1.0

    Subtitulo("Contra o mercado")
    Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = spacedBy(8.dp)) {
        Faixa.entries.forEach { f -> Chip(mapOf(Faixa.M1 to "1M", Faixa.M6 to "6M", Faixa.A1 to "1A").getValue(f), f == faixa) { faixa = f } }
    }
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = spacedBy(12.dp)) {
        linhas.forEachIndexed { k, (nome, r) ->
            Column(verticalArrangement = spacedBy(4.dp)) {
                Row {
                    T(nome, 14, if (k == 0) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    T(pctSinal(r * 100), 14, FontWeight.SemiBold, corSinal(r), Grotesk)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Cor.Nevoa)) {
                    Box(
                        Modifier.fillMaxWidth((abs(r) / maior).toFloat()).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                            .background(if (k == 0) Cor.Verde else Cor.Texto2),
                    )
                }
            }
        }
        T(
            "Só a variação de preço, sem proventos, como se as ações e fundos de hoje estivessem na carteira o período todo.",
            12, cor = Cor.Texto2,
        )
    }
}

// ---------- Rebalancear ----------

@Composable
private fun AbaRebalancear(d: Dados, mudarAlvo: (String, Double?) -> Unit) {
    val ultima = d.posicoes.lastOrNull()
    if (ultima == null) {
        T("Importe a posição da B3 para definir a alocação.", 14, cor = Cor.Texto2, modifier = Modifier.padding(24.dp))
        return
    }
    val its = remember(ultima, d.cotacoes) { itens(ultima, d.cotacoes) }
    val atual = its.groupBy { it.classe }.mapValues { (_, l) -> l.sumOf { it.valor } }
    val total = atual.values.sum()
    val classes = (atual.keys + d.alvos.keys).distinct().sortedByDescending { atual[it] ?: 0.0 }
    var aporte by rememberSaveable { mutableStateOf("1000") }
    val somaAlvo = d.alvos.values.sum()

    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp), verticalArrangement = spacedBy(12.dp)) {
        T(
            "Diga quanto da carteira você quer em cada classe. O app mostra onde pôr o próximo aporte para chegar perto, sem vender nada.",
            14, cor = Cor.Texto2,
        )
        classes.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(12.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(corClasse(c)))
                Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
                    T(nomeClasse(c), 15, FontWeight.SemiBold)
                    T("Hoje: ${pct0((atual[c] ?: 0.0) / total * 100)}", 13, cor = Cor.Texto2)
                }
                var texto by remember(c) { mutableStateOf(d.alvos[c]?.let { pct0(it).removeSuffix("%") }.orEmpty()) }
                Campo("Alvo", texto, { texto = it; mudarAlvo(c, numeroBr(it)) }, Modifier.width(112.dp), sufixo = "%")
            }
        }
        if (d.alvos.isNotEmpty()) T(
            "Soma dos alvos: ${pct0(somaAlvo)}" + if (abs(somaAlvo - 100) > 0.5) ". O app reparte na proporção, mas o certo é fechar 100%." else "",
            13, if (abs(somaAlvo - 100) > 0.5) FontWeight.SemiBold else FontWeight.Normal, if (abs(somaAlvo - 100) > 0.5) Cor.Alerta else Cor.Texto2,
        )
        Campo("Próximo aporte", aporte, { aporte = it }, prefixo = "R$")
        val v = numeroBr(aporte) ?: 0.0
        if (d.alvos.isNotEmpty() && v > 0) Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Cor.Nevoa).padding(16.dp),
            verticalArrangement = spacedBy(10.dp),
        ) {
            T("Onde pôr ${brl(v)}", 15, FontWeight.SemiBold)
            rebalancear(atual, d.alvos, v).entries.sortedByDescending { it.value }.forEach { (c, x) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(nomeClasse(c), 14, modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = spacedBy(2.dp)) {
                        T(brl(x), 15, FontWeight.SemiBold, fonte = Grotesk)
                        T(
                            "fica em ${pct0(((atual[c] ?: 0.0) + x) / (total + v) * 100)}, alvo ${pct0(d.alvos.getValue(c) / somaAlvo * 100)}",
                            12, cor = Cor.Texto2,
                        )
                    }
                }
            }
        } else if (d.alvos.isEmpty()) T("Preencha o alvo de pelo menos uma classe.", 13, cor = Cor.Texto2)
    }
}

// ---------- Proventos ----------

@Composable
private fun AbaProventos(d: Dados, oculto: Boolean, aviso: String?, importar: () -> Unit, abrirAtivo: (String) -> Unit) {
    if (d.lancamentos.isEmpty()) {
        T(
            "Os proventos vêm do extrato de Movimentação da B3, com cada dividendo, JCP e rendimento que caiu na sua conta.",
            14, cor = Cor.Texto2, modifier = Modifier.padding(24.dp),
        )
        CartaoB3(d, aviso, importar)
        return
    }
    val ps = remember(d.lancamentos) { proventos(d.lancamentos) }
    val hoje = YearMonth.now()
    val meses = remember(ps) { porMes(ps, hoje) }
    val doze = meses.sumOf { it.second }
    val inicio = hoje.minusMonths(11).atDay(1)
    val antes = ps.filter { it.data >= inicio.minusYears(1) && it.data < inicio }.sumOf { it.valor }
    val cobreAntes = d.lancamentos.first().data <= inicio.minusYears(1)

    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp), verticalArrangement = spacedBy(4.dp)) {
        T("Recebido em 12 meses", 14, cor = Cor.Texto2)
        T(reais(doze, oculto), 34, FontWeight.Bold, fonte = Grotesk)
        if (cobreAntes && antes > 0 && !oculto) {
            val v = (doze / antes - 1) * 100
            T("${pctSinal(v)} sobre os 12 meses anteriores", 15, FontWeight.SemiBold, corSinal(v))
        }
    }
    Box(Modifier.padding(horizontal = 24.dp)) {
        GraficoBarras(
            meses.map { mesCurto(it.first) to it.second },
            { i ->
                when {
                    i != null -> "${MES_ANO.format(meses[i].first).replaceFirstChar { it.uppercase() }}: ${reais(meses[i].second, oculto)}"
                    oculto -> "Toque numa barra para ver o mês"
                    else -> "Média de ${brl(doze / 12)} por mês"
                }
            },
            "Proventos por mês nos últimos 12 meses" + if (oculto) "" else ", ${brl(doze)} no total",
            if (oculto) null else doze / 12,
        )
    }

    val porAtivo = ps.filter { it.data >= inicio }.groupBy { it.ativo }.mapValues { (_, l) -> l.sumOf { it.valor } }
        .entries.sortedByDescending { it.value }.take(5)
    if (porAtivo.isNotEmpty()) {
        Subtitulo("Quem mais pagou em 12 meses")
        val maior = porAtivo.first().value
        porAtivo.forEach { (ativo, v) ->
            val codigo = codigoDe(ativo)
            Column(
                Modifier.fillMaxWidth().then(if (codigo.isNotEmpty()) Modifier.clickable(onClickLabel = "Ver $codigo") { abrirAtivo(codigo) } else Modifier)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = spacedBy(6.dp),
            ) {
                Row {
                    T(ativo, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f), linhas = 1)
                    T(reais(v, oculto), 14, FontWeight.SemiBold, fonte = Grotesk)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Cor.Nevoa)) {
                    Box(Modifier.fillMaxWidth((v / maior).toFloat()).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Cor.Verde))
                }
            }
        }
    }

    Subtitulo("Últimos recebimentos")
    if (ps.isEmpty()) T("Nenhum provento na movimentação importada.", 14, cor = Cor.Texto2, modifier = Modifier.padding(horizontal = 24.dp))
    ps.take(8).forEach { p -> LinhaProvento(p, oculto, mostrarAtivo = true) }
    T(
        "Valores como aparecem na Movimentação da B3.", 12, cor = Cor.Texto2,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
    )
}

@Composable
private fun LinhaProvento(p: Provento, oculto: Boolean, mostrarAtivo: Boolean) =
    Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
            T(if (mostrarAtivo) "${p.ativo} · ${p.tipo}" else p.tipo, 15, FontWeight.SemiBold, linhas = 1)
            T(listOf(DIA.format(p.data), p.instituicao).filter { it.isNotBlank() }.joinToString(" · "), 13, cor = Cor.Texto2)
        }
        T(if (oculto) "••••" else "+" + brl(p.valor), 15, FontWeight.SemiBold, Cor.Entrada, Grotesk)
    }

// ---------- Detalhe da ação ----------

private enum class Faixa(val meses: Long, val rotulo: String) { M1(1, "No mês"), M6(6, "Em 6 meses"), A1(12, "Em 1 ano") }

@Composable
fun TelaAtivo(codigo: String, d: Dados, oculto: Boolean, voltar: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState())) {
        val ultima = d.posicoes.lastOrNull()
        val its = remember(ultima, d.cotacoes) { ultima?.let { itens(it, d.cotacoes) }.orEmpty() }
        val item = its.firstOrNull { it.codigo == codigo }
        val cot = d.cotacoes[codigo]
        val custo = remember(d.lancamentos, codigo) { custo(d.lancamentos, codigo) }
        val ps = remember(d.lancamentos, codigo) { proventos(d.lancamentos).filter { it.ativo == codigo } }
        val pmConfere = item != null && custo.quantidade > 0 && abs(custo.quantidade - item.quantidade) < 0.001
        var faixa by rememberSaveable { mutableStateOf(Faixa.A1) }

        Spacer(Modifier.statusBarsPadding())
        Topo(null, voltar)
        Row(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(14.dp)) {
            Selo(codigo.take(4), 52)
            Column(verticalArrangement = spacedBy(2.dp)) {
                T(codigo, 22, FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                val nome = cot?.nome?.ifEmpty { null } ?: item?.nome
                T(listOfNotNull(nome, item?.let { nomeClasse(it.classe) }).joinToString(" · "), 13, cor = Cor.Texto2, linhas = 2)
            }
        }

        if (cot == null) T(
            "Sem cotação agora. Os valores abaixo são os da posição da B3.", 14, cor = Cor.Texto2,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) else {
            // O preço da ação não é dado seu: aparece mesmo com os valores escondidos.
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = spacedBy(4.dp)) {
                T(brl(cot.preco), 34, FontWeight.Bold, fonte = Grotesk)
                T("${reaisSinal(cot.preco - cot.anterior)} (${pctSinal(cot.variacao)}) ${noPregao(cot.hora)}", 15, FontWeight.SemiBold, corSinal(cot.variacao))
            }
            val desde = LocalDate.now().minusMonths(faixa.meses)
            val pontos = cot.historico.filter { it.first >= desde }
            Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (pontos.size >= 2) {
                    val v = (pontos.last().second / pontos.first().second - 1) * 100
                    T("${faixa.rotulo}: ${pctSinal(v)}", 13, FontWeight.SemiBold, corSinal(v), modifier = Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
                Chip("1M", faixa == Faixa.M1) { faixa = Faixa.M1 }
                Chip("6M", faixa == Faixa.M6) { faixa = Faixa.M6 }
                Chip("1A", faixa == Faixa.A1) { faixa = Faixa.A1 }
            }
            if (pontos.size >= 2) Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = spacedBy(6.dp)) {
                val fmt = DateTimeFormatter.ofPattern(if (faixa == Faixa.M1) "d MMM" else "MMM yyyy", BR)
                val pm = custo.medio.takeIf { pmConfere && !oculto }
                GraficoLinha(
                    pontos.map { DIA.format(it.first) to it.second },
                    { dia, v -> "$dia: ${brl(v)}" },
                    "Preço de $codigo de ${DIA.format(pontos.first().first)} a hoje, de ${brl(pontos.first().second)} para ${brl(cot.preco)}" +
                        (pm?.let { ". Seu preço médio: ${brl(it)}" } ?: ""),
                    listOf(fmt.format(pontos.first().first), fmt.format(pontos[pontos.size / 2].first), fmt.format(pontos.last().first)),
                    referencia = pm,
                )
                if (pm != null) T("Linha tracejada: seu preço médio, ${brl(pm)}.", 12, cor = Cor.Texto2)
                T("Cotação de ${horaCotacao(cot.hora)}, com até 15 min de atraso. Toque e arraste no gráfico para ver cada dia.", 12, cor = Cor.Texto2)
            }
        }

        if (item != null) Column(
            Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Cor.Nevoa).padding(16.dp),
            verticalArrangement = spacedBy(14.dp),
        ) {
            T("Sua posição", 16, FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            val lucro = item.valor - custo.total
            val corLucro = if (pmConfere && !oculto) corSinal(lucro) else Cor.Texto
            Par("Quantidade", if (oculto) "••••" else "${qtd(item.quantidade)} ${unidade(item.classe)}", "Valor hoje", reais(item.valor, oculto))
            Par(
                "Preço médio", if (pmConfere) reais(custo.medio, oculto) else "—",
                "Lucro", if (!pmConfere) "—" else if (oculto) "••••" else reaisSinal(lucro),
                corDireita = corLucro,
            )
            Par(
                "Rentabilidade", if (pmConfere && !oculto) pctSinal(lucro / custo.total * 100) else "—",
                if (item.instituicoes.size > 1) "Instituições" else "Instituição", item.instituicoes.joinToString(" e ").ifEmpty { "—" },
                corEsquerda = corLucro,
            )
            if (!pmConfere) T(
                if (d.lancamentos.isEmpty()) "Importe a Movimentação da B3 para ver preço médio e lucro."
                else "A movimentação importada soma ${qtd(custo.quantidade)} e a posição tem ${qtd(item.quantidade)}. " +
                    "Importe a Movimentação desde a primeira compra para calcular o preço médio.",
                13, cor = Cor.Texto2,
            )
            Peso("Peso na carteira", item.valor / its.sumOf { it.valor })
            Peso("Peso em ${nomeClasse(item.classe).lowercase()}", item.valor / its.filter { it.classe == item.classe }.sumOf { it.valor })
        }

        Subtitulo("Proventos")
        val doze = ps.filter { it.data > LocalDate.now().minusYears(1) }.sumOf { it.valor }
        Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = spacedBy(12.dp)) {
            Dado("DY 12 meses", cot?.let { pct(it.dy) } ?: "—", Modifier.weight(1f))
            Dado("Você recebeu em 12 meses", reais(doze, oculto), Modifier.weight(1f))
            Dado("Desde a 1ª compra", reais(ps.sumOf { it.valor }, oculto), Modifier.weight(1f))
        }
        ps.take(8).forEach { LinhaProvento(it, oculto, mostrarAtivo = false) }

        T(
            "Cotação, gráfico e DY vêm do Yahoo Finance, que recebe só o código $codigo, nunca quantidades nem valores. " +
                "Preço médio e proventos recebidos saem da Movimentação da B3, contando desdobramentos e bonificações.",
            13, cor = Cor.Texto2,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp).fillMaxWidth()
                .border(1.dp, Cor.Linha, RoundedCornerShape(16.dp)).padding(16.dp),
        )
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }

@Composable
private fun Dado(rotulo: String, valor: String, modifier: Modifier = Modifier, cor: Color = Cor.Texto) =
    Column(modifier, verticalArrangement = spacedBy(2.dp)) {
        T(rotulo, 13, cor = Cor.Texto2)
        T(valor, 17, FontWeight.SemiBold, cor, Grotesk)
    }

@Composable
private fun Par(r1: String, v1: String, r2: String, v2: String, corEsquerda: Color = Cor.Texto, corDireita: Color = Cor.Texto) =
    Row(horizontalArrangement = spacedBy(12.dp)) {
        Dado(r1, v1, Modifier.weight(1f), corEsquerda)
        Dado(r2, v2, Modifier.weight(1f), corDireita)
    }

@Composable
private fun Peso(rotulo: String, fracao: Double) = Column(verticalArrangement = spacedBy(6.dp)) {
    Row {
        T(rotulo, 13, cor = Cor.Texto2, modifier = Modifier.weight(1f))
        T("%.1f".format(BR, fracao * 100) + "%", 13, FontWeight.SemiBold, fonte = Grotesk)
    }
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Cor.Linha)) {
        Box(Modifier.fillMaxWidth(fracao.toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(PALETA[0]))
    }
}

// ---------- Simular: indicadores, simulador, IR e avisos ----------

@Composable
private fun AbaSimular(taxas: Taxas?, baixando: Boolean, erro: String?, registros: List<Registro>, atualizar: () -> Unit) {
    var valor by rememberSaveable { mutableStateOf("1000") }
    var meses by rememberSaveable { mutableStateOf("12") }
    var pctCdi by rememberSaveable { mutableStateOf("100") }
    var isento by rememberSaveable { mutableStateOf(false) }
    val avisos = registros.filter { it.pacote in CORRETORAS }.take(10)
    val margem = Modifier.padding(horizontal = 24.dp)

    Subtitulo("Indicadores de hoje")
    Column(margem) {
        if (taxas == null) T(
            if (baixando) "Buscando no Banco Central…" else erro ?: "Ainda não baixei os indicadores.",
            14, cor = Cor.Texto2, modifier = Modifier.padding(vertical = 8.dp),
        ) else {
            LinhaIndicador("Selic", "meta do Copom", "${pct(taxas.selic.valor)} ao ano")
            LinhaIndicador("CDI", null, "${pct(taxas.cdi.valor)} ao ano")
            LinhaIndicador("IPCA", "12 meses até ${MES_ANO.format(taxas.ipca12m.data)}", pct(taxas.ipca12m.valor))
            LinhaIndicador("Poupança", null, "${pct(taxas.poupancaMes.valor)} ao mês")
            LinhaIndicador("Dólar", "comercial, venda", brl(taxas.dolar.valor))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(
                listOfNotNull(taxas?.let { "Banco Central · ${quando(it.baixadoEm)}" }, erro.takeIf { taxas != null && it != null })
                    .joinToString("\n"),
                12, cor = Cor.Texto2, modifier = Modifier.weight(1f),
            )
            T(
                if (baixando) "Atualizando…" else "Atualizar", 14, FontWeight.SemiBold, Cor.Verde,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !baixando, role = Role.Button, onClick = atualizar).padding(12.dp),
            )
        }
    }

    Box(Modifier.padding(top = 12.dp)) { Divisor() }
    Subtitulo("Quanto rende")
    Column(margem, verticalArrangement = spacedBy(12.dp)) {
        Campo("Valor", valor, { valor = it }, prefixo = "R$")
        Row(horizontalArrangement = spacedBy(12.dp)) {
            Campo("Prazo", meses, { meses = it }, Modifier.weight(1f), sufixo = "meses", inteiro = true)
            Campo("Rende do CDI", pctCdi, { pctCdi = it }, Modifier.weight(1f), sufixo = "%")
        }
        Row(horizontalArrangement = spacedBy(8.dp)) {
            Chip("CDB, Tesouro", !isento) { isento = false }
            Chip("LCI, LCA", isento) { isento = true }
        }
        ResultadoSimulacao(taxas, numeroBr(valor), numeroBr(meses)?.toInt(), numeroBr(pctCdi), isento)
        T("Considera o CDI de hoje parado até o fim do prazo.", 12, cor = Cor.Texto2)
    }

    Box(Modifier.padding(top = 20.dp)) { Divisor() }
    Subtitulo("Imposto de renda")
    Column(margem, verticalArrangement = spacedBy(6.dp)) {
        T("CDB, Tesouro Direto e debêntures comuns pagam sobre o rendimento, pelo tempo aplicado:", 14, cor = Cor.Texto2)
        LinhaIndicador("Até 180 dias", null, "22,5%")
        LinhaIndicador("De 181 a 360 dias", null, "20%")
        LinhaIndicador("De 361 a 720 dias", null, "17,5%")
        LinhaIndicador("Acima de 720 dias", null, "15%")
        T("LCI, LCA, CRI, CRA e poupança são isentos. Nos primeiros 30 dias ainda há IOF. Regras conferidas em novembro de 2026.", 13, cor = Cor.Texto2)
    }

    Box(Modifier.padding(top = 20.dp)) { Divisor() }
    Subtitulo("Avisos das corretoras")
    if (avisos.isEmpty()) T("Quando a XP, a Rico, a Avenue ou a Binance mandarem uma notificação, ela aparece aqui.", 14, cor = Cor.Texto2, modifier = margem)
    avisos.forEach { r ->
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = spacedBy(2.dp)) {
            T("${quando(r.quando)} · ${nomeBanco(r.pacote)}", 12, FontWeight.SemiBold, Cor.Texto2)
            if (r.titulo.isNotBlank()) T(r.titulo, 14, FontWeight.SemiBold)
            T(r.corpo, 13, linhas = 3)
        }
    }
}

@Composable
private fun LinhaIndicador(nome: String, detalhe: String?, valor: String) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
            T(nome, 15, FontWeight.SemiBold)
            if (detalhe != null) T(detalhe, 13, cor = Cor.Texto2)
        }
        T(valor, 15, FontWeight.SemiBold, fonte = Grotesk)
    }

@Composable
private fun ResultadoSimulacao(taxas: Taxas?, valor: Double?, meses: Int?, pctCdi: Double?, isento: Boolean) =
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(20.dp)).background(Cor.Verde).padding(20.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = spacedBy(6.dp),
    ) {
        if (taxas == null || valor == null || valor <= 0 || meses == null || meses < 1 || pctCdi == null || pctCdi < 0) {
            T("RESULTADO", 12, FontWeight.SemiBold, Cor.Lima)
            T(if (taxas == null) "Falta o CDI de hoje" else "Preencha os campos", 24, FontWeight.Bold, Color.White, Grotesk)
            if (taxas == null) T("Toque em Atualizar com internet.", 14, cor = Cor.SobreVerde)
        } else {
            val hoje = LocalDate.now()
            val dias = ChronoUnit.DAYS.between(hoje, hoje.plusMonths(meses.toLong())).toInt()
            val s = simular(valor, dias, taxas.cdi.valor, pctCdi, isento)
            val poupanca = valor * (1 + taxas.poupancaMes.valor / 100).pow(meses)
            val real = (s.liquido / valor) / (1 + taxas.ipca12m.valor / 100).pow(dias / 365.0) - 1
            T("LÍQUIDO EM $meses ${if (meses == 1) "MÊS" else "MESES"}", 12, FontWeight.SemiBold, Cor.Lima)
            T(brl(s.liquido), 26, FontWeight.Bold, Color.White, Grotesk)
            T("Você ganha ${brl(s.liquido - valor)}.", 14, cor = Cor.SobreVerde)
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(Color(0xFF2F7A62)))
            LinhaResultado("Bruto", brl(s.bruto))
            LinhaResultado(
                if (isento) "Imposto de renda" else "Imposto de renda (${aliq(s.aliquota)})",
                if (isento) "isento" else "−" + brl(s.ir),
            )
            LinhaResultado("Na poupança", brl(poupanca))
            T(
                "Descontando a inflação dos últimos 12 meses, o ganho real fica em ${pct(real * 100)} no período.",
                13, cor = Cor.SobreVerde, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
