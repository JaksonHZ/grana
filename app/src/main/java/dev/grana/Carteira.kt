package dev.grana

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.min

fun nomeClasse(c: String) = when (normal(c)) {
    "acoes" -> "Ações"
    "fundo de investimento" -> "Fundos"
    "renda fixa" -> "Renda fixa"
    else -> c.trim()
}

/** Pela cotação de agora quando há; senão, o valor da posição da B3. */
fun valorAtual(a: Ativo, c: Cotacao?) = if (c != null && a.quantidade > 0) a.quantidade * c.preco else a.valor

/** Um ativo da carteira; a mesma ação em duas corretoras vira um item só. */
class Item(val classe: String, val ativos: List<Ativo>, val cotacao: Cotacao?) {
    val codigo = ativos.first().codigo
    val produto = ativos.first().produto
    val quantidade = ativos.sumOf { it.quantidade }
    val valor = ativos.sumOf { valorAtual(it, cotacao) }
    val variacaoDia = if (cotacao != null) quantidade * (cotacao.preco - cotacao.anterior) else 0.0
    val aplicado = ativos.sumOf { it.aplicado }
    val instituicoes = ativos.map { it.instituicao }.filter { it.isNotBlank() }.distinct()
    /** "PETROLEO BRASILEIRO S.A. PETROBRAS", sem o código na frente. */
    val nome = cotacao?.nome?.ifEmpty { null } ?: produto.substringAfter(" - ").trim()
}

/** Maior valor primeiro. */
fun itens(p: Posicao, cotacoes: Map<String, Cotacao>): List<Item> =
    p.ativos.withIndex().groupBy { (i, a) -> a.classe to a.codigo.ifEmpty { "#$i" } }
        .map { (chave, l) -> Item(chave.first, l.map { it.value }, cotacoes[l.first().value.codigo]) }
        .sortedByDescending { it.valor }

// ---------- Preço médio ----------

data class Custo(val quantidade: Double, val total: Double) {
    val medio get() = if (quantidade > 0) total / quantidade else 0.0
}

/**
 * Preço médio pela Movimentação: compras somam custo; vendas tiram custo na proporção; desdobro e bonificação
 * só aumentam a quantidade.
 * ponytail: ignora grupamento, frações, subscrição e o custo atribuído da bonificação; a tela confere a quantidade
 * daqui com a da posição e avisa quando não bate.
 */
fun custo(lancamentos: List<Lancamento>, codigo: String): Custo {
    var q = 0.0
    var total = 0.0
    lancamentos.filter { it.codigo == codigo }.sortedWith(compareBy({ it.data }, { !it.entrada })).forEach { l ->
        val tipo = normal(l.tipo)
        when {
            "liquidacao" in tipo || tipo == "compra" || tipo == "venda" ->
                if (l.entrada) {
                    q += l.quantidade
                    total += if (l.valor > 0) l.valor else l.quantidade * l.preco
                } else if (q > 0) {
                    val sai = min(l.quantidade, q)
                    total -= total / q * sai
                    q -= sai
                }
            tipo == "desdobro" || tipo.startsWith("bonificacao") -> if (l.entrada) q += l.quantidade
        }
    }
    return Custo(q, total)
}

// ---------- Proventos ----------

data class Provento(val data: LocalDate, val ativo: String, val tipo: String, val valor: Double, val instituicao: String)

private val TIPOS_PROVENTO = setOf("dividendo", "juros sobre capital proprio", "rendimento")

/** Mais recente primeiro. [Provento.ativo] é o código ou, sem código, o nome do produto. */
fun proventos(lancamentos: List<Lancamento>): List<Provento> =
    lancamentos.filter { it.entrada && it.valor > 0 && normal(it.tipo) in TIPOS_PROVENTO }
        .map { Provento(it.data, it.codigo.ifEmpty { it.produto }, it.tipo, it.valor, it.instituicao) }
        .sortedByDescending { it.data }

/** Soma por mês dos [n] meses até [ate], mais antigo primeiro. */
fun porMes(ps: List<Provento>, ate: YearMonth, n: Int = 12): List<Pair<YearMonth, Double>> =
    (n - 1 downTo 0).map { ate.minusMonths(it.toLong()) }.map { m -> m to ps.filter { YearMonth.from(it.data) == m }.sumOf { it.valor } }

// ---------- Rebalanceamento ----------

/**
 * Quanto pôr em cada classe do [alvo] (em %) para chegar o mais perto dele sem vender nada: o aporte vai para
 * as classes abaixo do alvo, na proporção do que falta em cada uma.
 */
fun rebalancear(atual: Map<String, Double>, alvo: Map<String, Double>, aporte: Double): Map<String, Double> {
    val soma = alvo.values.sum().takeIf { it > 0 } ?: return emptyMap()
    val novo = atual.values.sum() + aporte
    val falta = alvo.mapValues { (c, p) -> maxOf(0.0, novo * p / soma - (atual[c] ?: 0.0)) }
    val totalFalta = falta.values.sum()
    return if (totalFalta <= 0) alvo.mapValues { (_, p) -> aporte * p / soma } else falta.mapValues { it.value / totalFalta * aporte }
}

// ---------- Contra o mercado ----------

/** Variação do preço desde [desde] (o primeiro pregão a partir dessa data), em fração. */
fun retorno(c: Cotacao, desde: LocalDate): Double? =
    c.historico.firstOrNull { it.first >= desde }?.second?.takeIf { it > 0 }?.let { c.preco / it - 1 }

/** A carteira de renda variável de hoje, com o peso de hoje, como se estivesse igual o período todo. */
fun retornoCarteira(its: List<Item>, desde: LocalDate): Double? {
    val com = its.mapNotNull { i -> i.cotacao?.let { retorno(it, desde) }?.let { i.valor to it } }
    val peso = com.sumOf { it.first }.takeIf { it > 0 } ?: return null
    return com.sumOf { (v, r) -> v * r } / peso
}
