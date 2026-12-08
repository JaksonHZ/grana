package dev.grana

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val MES = DateTimeFormatter.ofPattern("MMMM", BR)
private val MES_ANO = DateTimeFormatter.ofPattern("MMM 'de' yyyy", BR)
private fun reais(v: Double, oculto: Boolean) = if (oculto) "R$ ••••" else brl(v)
private fun pct0(v: Double) = "%.0f".format(BR, v) + "%"
private fun mesCurto(m: YearMonth) = DateTimeFormatter.ofPattern("MMM", BR).format(m).removeSuffix(".")
private fun numeroCampo(v: Double) = if (v % 1.0 == 0.0) "%.0f".format(v) else "%.2f".format(BR, v)

/** Tela rolável com a barra de status e o botão de voltar. */
@Composable
private fun Pagina(titulo: String?, voltar: () -> Unit, conteudo: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().background(Color.White).imePadding().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.statusBarsPadding())
        Topo(titulo, voltar)
        conteudo()
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }

@Composable
fun Interruptor(titulo: String, sub: String, ligado: Boolean, mudar: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(ligado, role = Role.Switch, onValueChange = mudar).padding(horizontal = 24.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(16.dp),
) {
    Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
        T(titulo, 15, FontWeight.SemiBold)
        T(sub, 13, cor = Cor.Texto2)
    }
    Box(
        Modifier.size(52.dp, 32.dp).clip(RoundedCornerShape(16.dp)).background(if (ligado) Cor.Verde else Cor.Linha).padding(4.dp),
        contentAlignment = if (ligado) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White)) }
}

/** Gasto da categoria contra o limite; sem limite, a barra é relativa à maior categoria do mês. */
@Composable
fun BarraCategoria(nome: String, gasto: Double, limite: Double?, maior: Double, oculto: Boolean) =
    Column(verticalArrangement = spacedBy(6.dp)) {
        val passou = limite != null && gasto > limite
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(nome, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            T(
                when {
                    oculto -> "••••"
                    limite != null -> "${brl(gasto)} de ${brl(limite)}"
                    else -> brl(gasto)
                },
                13, FontWeight.SemiBold, if (passou) Cor.Alerta else Cor.Texto, Grotesk,
            )
        }
        val fracao = (if (limite != null) gasto / limite else gasto / maior.coerceAtLeast(0.01)).coerceIn(0.0, 1.0)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Cor.Nevoa)) {
            Box(Modifier.fillMaxWidth(fracao.toFloat()).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (passou) Cor.Alerta else Cor.Verde))
        }
        if (passou && !oculto) T("Passou ${brl(gasto - limite!!)} do limite", 12, FontWeight.Medium, Cor.Alerta)
    }

// ---------- Resumos na tela inicial ----------

@Composable
fun ResumoOrcamento(d: Dados, oculto: Boolean, abrir: () -> Unit) = Column(
    Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir orçamento", onClick = abrir).padding(24.dp),
    verticalArrangement = spacedBy(12.dp),
) {
    val mes = YearMonth.now()
    val gastos = gastosPorCategoria(d.movimentos, d.categorias, mes)
    Row(verticalAlignment = Alignment.CenterVertically) {
        T("Orçamento de ${MES.format(mes)}", 16, FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icone(Icones.seta, Cor.Texto2, 20.dp)
    }
    if (gastos.isEmpty() && d.orcamentos.isEmpty()) T("Os gastos do mês aparecem aqui separados por categoria.", 14, cor = Cor.Texto2)
    else {
        val linhas = if (d.orcamentos.isNotEmpty()) d.orcamentos.keys.sortedByDescending { (gastos[it] ?: 0.0) / d.orcamentos.getValue(it) }.take(3)
        else gastos.entries.sortedByDescending { it.value }.take(3).map { it.key }
        val maior = gastos.values.maxOrNull() ?: 1.0
        linhas.forEach { c -> BarraCategoria(c.nome, gastos[c] ?: 0.0, d.orcamentos[c], maior, oculto) }
        if (d.orcamentos.isEmpty()) T("Toque para definir um limite por categoria e ser avisado quando passar.", 13, cor = Cor.Texto2)
    }
}

@Composable
fun ResumoParcelas(d: Dados, oculto: Boolean, abrir: () -> Unit) {
    val prox = YearMonth.now().plusMonths(1)
    val valor = remember(d.movimentos) { parcelamentos(d.movimentos).sumOf { it.valorEm(prox) } }
    if (valor <= 0) return
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir parcelas", onClick = abrir).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
            T("Parcelas na fatura de ${MES.format(prox)}", 14, cor = Cor.Texto2)
            T(reais(valor, oculto), 20, FontWeight.Bold, fonte = Grotesk)
            if (d.renda > 0 && !oculto) T("${pct0(valor / d.renda * 100)} da sua renda", 13, cor = Cor.Texto2)
        }
        Icone(Icones.seta, Cor.Texto2, 20.dp)
    }
}

// ---------- Orçamento ----------

@Composable
fun Orcamento(d: Dados, oculto: Boolean, mudarLimite: (Categoria, Double?) -> Unit, abrirMovimento: (Movimento) -> Unit, voltar: () -> Unit) =
    Pagina("Orçamento", voltar) {
        var mes by rememberSaveable { mutableStateOf(YearMonth.now()) }
        var aberta by rememberSaveable { mutableStateOf<Categoria?>(null) }
        val gastos = gastosPorCategoria(d.movimentos, d.categorias, mes)
        val maior = gastos.values.maxOrNull() ?: 1.0

        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BotaoIcone(Icones.voltar, "Mês anterior", Cor.Texto) { mes = mes.minusMonths(1) }
            T(MES_ANO.format(mes).replaceFirstChar { it.uppercase() }, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f), centro = true)
            if (mes < YearMonth.now()) BotaoIcone(Icones.seta, "Próximo mês", Cor.Texto) { mes = mes.plusMonths(1) }
            else Spacer(Modifier.size(48.dp))
        }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = spacedBy(4.dp)) {
            T(reais(gastos.values.sum(), oculto), 30, FontWeight.Bold, fonte = Grotesk)
            val orcado = d.orcamentos.values.sum()
            if (orcado > 0 && !oculto) T("de ${brl(orcado)} planejados nas categorias com limite", 14, cor = Cor.Texto2)
            T("Toque numa categoria para ver as compras e definir o limite do mês.", 13, cor = Cor.Texto2)
        }
        Categoria.entries.sortedByDescending { gastos[it] ?: 0.0 }.forEach { c ->
            Column(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.fillMaxWidth().clickable(onClickLabel = if (aberta == c) "Fechar" else "Abrir ${c.nome}") { aberta = if (aberta == c) null else c }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                ) { BarraCategoria(c.nome, gastos[c] ?: 0.0, d.orcamentos[c], maior, oculto) }
                if (aberta == c) Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = spacedBy(4.dp)) {
                    var texto by remember(c) { mutableStateOf(d.orcamentos[c]?.let(::numeroCampo).orEmpty()) }
                    Campo("Limite por mês", texto, { texto = it; mudarLimite(c, numeroBr(it)) }, prefixo = "R$")
                    d.movimentos.filter { it.direcao == Direcao.SAIDA && YearMonth.from(diaDoMovimento(it)) == mes && d.categorias.de(it) == c }
                        .forEach { m -> LinhaMovimento(m, oculto, DateTimeFormatter.ofPattern("d MMM", BR).format(diaDoMovimento(m)), d.categorias) { abrirMovimento(m) } }
                }
            }
        }
    }

// ---------- Uma movimentação ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaMovimento(m: Movimento, atual: Categoria, oculto: Boolean, escolher: (Categoria) -> Unit, voltar: () -> Unit) = Pagina(null, voltar) {
    val saida = m.direcao == Direcao.SAIDA
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = spacedBy(6.dp)) {
        T(m.alvo ?: m.titulo.ifBlank { nomeBanco(m.pacote) }, 22, FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        T(if (oculto) "R$ ••••" else (if (saida) "−" else "+") + brl(m.valor), 30, FontWeight.Bold, if (saida || oculto) Cor.Texto else Cor.Entrada, Grotesk)
        T(
            listOfNotNull(
                DateTimeFormatter.ofPattern("d 'de' MMMM 'às' HH:mm", BR).format(Instant.ofEpochMilli(m.quando).atZone(ZoneId.systemDefault())),
                nomeBanco(m.pacote),
                if (m.parcelas > 1 && !oculto) "em ${m.parcelas}x de ${brl(m.valor / m.parcelas)}" else null,
            ).joinToString(" · "),
            13, cor = Cor.Texto2,
        )
        if (m.alvo != null && m.titulo.isNotBlank()) T(m.titulo, 14, cor = Cor.Texto2)
    }
    if (saida) {
        Subtitulo("Categoria")
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = spacedBy(8.dp)) {
            Categoria.entries.forEach { c -> Chip(c.nome, c == atual) { escolher(c) } }
        }
        T(
            if (m.alvo != null) "Vale para esta e as próximas compras em ${m.alvo}." else "Vale só para esta movimentação.",
            13, cor = Cor.Texto2, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        )
    }
}

// ---------- Parcelas no cartão ----------

@Composable
fun TelaCartao(d: Dados, oculto: Boolean, mudarRenda: (Double?) -> Unit, abrirMovimento: (Movimento) -> Unit, voltar: () -> Unit) =
    Pagina("Parcelas no cartão", voltar) {
        val ps = remember(d.movimentos) { parcelamentos(d.movimentos) }
        val hoje = YearMonth.now()
        val meses = comprometido(ps, hoje.plusMonths(1))
        var renda by rememberSaveable { mutableStateOf(if (d.renda > 0) numeroCampo(d.renda) else "") }
        fun daRenda(v: Double) = if (d.renda > 0 && !oculto) " · ${pct0(v / d.renda * 100)} da renda" else ""

        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = spacedBy(4.dp)) {
            T("Já comprometido na fatura de ${MES.format(meses.first().first)}", 14, cor = Cor.Texto2)
            T(reais(meses.first().second, oculto), 30, FontWeight.Bold, fonte = Grotesk)
            if (d.renda > 0 && !oculto) T("${pct0(meses.first().second / d.renda * 100)} da sua renda", 15, FontWeight.SemiBold, Cor.Texto2)
        }
        if (ps.isEmpty()) T(
            "Quando um banco avisar uma compra parcelada (\"em 10x\"), as parcelas dos próximos meses aparecem aqui.",
            14, cor = Cor.Texto2, modifier = Modifier.padding(horizontal = 24.dp),
        ) else Box(Modifier.padding(horizontal = 24.dp)) {
            GraficoBarras(
                meses.map { mesCurto(it.first) to it.second },
                { i ->
                    if (i == null) "Próximos 6 meses: ${reais(meses.sumOf { it.second }, oculto)}"
                    else "${MES_ANO.format(meses[i].first).replaceFirstChar { it.uppercase() }}: ${reais(meses[i].second, oculto)}${daRenda(meses[i].second)}"
                },
                "Parcelas por mês nos próximos 6 meses" + if (oculto) "" else ": " + meses.joinToString { "${mesCurto(it.first)} ${brl(it.second)}" },
                null,
            )
        }

        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp), verticalArrangement = spacedBy(6.dp)) {
            Campo("Sua renda por mês", renda, { renda = it; mudarRenda(numeroBr(it)) }, prefixo = "R$")
            T("Só para mostrar quanto da renda as parcelas já ocupam. Fica no celular.", 12, cor = Cor.Texto2)
        }

        val ativos = ps.filter { it.ultima >= hoje }.sortedBy { it.ultima }
        if (ativos.isNotEmpty()) {
            Subtitulo("Parcelamentos em andamento")
            ativos.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = "Ver compra") { abrirMovimento(p.m) }.padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
                        T(p.m.alvo ?: p.m.titulo.ifBlank { nomeBanco(p.m.pacote) }, 15, FontWeight.SemiBold, linhas = 1)
                        T("${p.pagasAte(hoje)} de ${p.m.parcelas} na fatura · até ${MES_ANO.format(p.ultima)}", 13, cor = Cor.Texto2)
                    }
                    T(reais(p.parcela, oculto) + if (oculto) "" else "/mês", 15, FontWeight.SemiBold, fonte = Grotesk)
                }
            }
        }
        T(
            "A primeira parcela entra na fatura do mês seguinte à compra; o mês exato depende do fechamento do seu cartão.",
            12, cor = Cor.Texto2, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
        )
    }

// ---------- Assinaturas ----------

@Composable
fun TelaAssinaturas(d: Dados, oculto: Boolean, voltar: () -> Unit) = Pagina("Assinaturas", voltar) {
    val lista = remember(d.movimentos, d.categorias) { assinaturas(d.movimentos, d.categorias) }
    val mensal = lista.sumOf { it.valor }
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = spacedBy(4.dp)) {
        T("Por mês", 14, cor = Cor.Texto2)
        T(reais(mensal, oculto), 30, FontWeight.Bold, fonte = Grotesk)
        if (lista.isNotEmpty() && !oculto) T("${lista.size} ${if (lista.size == 1) "assinatura" else "assinaturas"} · ${brl(mensal * 12)} por ano", 14, cor = Cor.Texto2)
    }
    if (lista.isEmpty()) T(
        "Cobranças que se repetem todo mês na mesma loja aparecem aqui. Netflix, Spotify e parecidos entram já na primeira cobrança.",
        14, cor = Cor.Texto2, modifier = Modifier.padding(horizontal = 24.dp),
    )
    lista.forEach { a ->
        Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Cor.Nevoa), contentAlignment = Alignment.Center) { Icone(Icones.repetir, Cor.Texto, 20.dp) }
            Column(Modifier.weight(1f), verticalArrangement = spacedBy(2.dp)) {
                T(a.nome, 15, FontWeight.SemiBold, linhas = 1)
                if (a.subiu && !oculto) T("Subiu de ${brl(a.anterior!!)} para ${brl(a.valor)}", 13, FontWeight.Medium, Cor.Alerta)
                else T(
                    "Próxima por volta de ${DateTimeFormatter.ofPattern("d 'de' MMMM", BR).format(a.proxima)}" +
                        if (a.cobrancas > 1) " · ${a.cobrancas} cobranças" else "",
                    13, cor = Cor.Texto2,
                )
            }
            T(reais(a.valor, oculto), 15, FontWeight.SemiBold, fonte = Grotesk)
        }
    }
    T(
        "Uma assinatura sai da lista depois de 40 dias sem cobrança.", 12, cor = Cor.Texto2,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
    )
}
