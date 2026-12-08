package dev.grana

import android.content.SharedPreferences
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val ZONA = ZoneId.systemDefault()
fun diaDoMovimento(m: Movimento): LocalDate = Instant.ofEpochMilli(m.quando).atZone(ZONA).toLocalDate()

// ---------- Categorias ----------

enum class Categoria(val nome: String) {
    ALIMENTACAO("Alimentação"), MERCADO("Mercado"), TRANSPORTE("Transporte"), CASA("Casa e contas"), SAUDE("Saúde"),
    EDUCACAO("Educação"), LAZER("Lazer"), ASSINATURAS("Assinaturas"), COMPRAS("Compras"), PESSOAS("Pix para pessoas"), OUTROS("Outros"),
}

// Ordem importa: "amazon prime" é assinatura antes de "amazon" ser compra; "mercado livre" é compra antes de "mercado".
// ponytail: palavras-chave genéricas; o que errar, você corrige uma vez e o app aprende pela loja.
private val PALAVRAS = listOf(
    Categoria.ASSINATURAS to "netflix|spotify|disney|hbo|prime video|amazon prime|youtube premium|apple\\.com|icloud|google one|deezer|globoplay|paramount|openai|chatgpt|claude\\.ai|anthropic",
    Categoria.COMPRAS to "amazon|mercado ?livre|shopee|magalu|magazine luiza|americanas|aliexpress|shein|renner|riachuelo|c&a|zara|centauro|netshoes|kabum",
    Categoria.ALIMENTACAO to "ifood|rappi|restaurante|lanchonete|padaria|pizzaria|burger|mcdonald|mc donald|outback|subway|cafeteria|starbucks|\\b99food",
    Categoria.MERCADO to "supermercado|mercado|atacadao|atacadista|assai|carrefour|pao de acucar|hortifruti|sams club|oba ",
    Categoria.TRANSPORTE to "uber|\\b99\\b|99app|99pop|posto|shell|ipiranga|br mania|estacionamento|sem parar|conectcar|veloe|metro|cptm|bilhete unico",
    Categoria.CASA to "enel|light s|sabesp|cemig|copel|comgas|celesc|claro|vivo|aluguel|condominio|internet|energia|agua e esgoto",
    Categoria.SAUDE to "farmacia|drogasil|droga ?raia|pague menos|panvel|drogaria|hospital|clinica|laboratorio|medic|odonto|dentist|unimed|amil|sulamerica|hapvida|psicolog",
    Categoria.EDUCACAO to "escola|colegio|faculdade|universidade|curso|udemy|alura|livraria",
    Categoria.LAZER to "cinema|ingresso|steam|playstation|xbox|nintendo|teatro|sympla|eventim",
).map { (c, p) -> c to Regex(p) }

/** Só saídas têm categoria. */
fun categoriaPadrao(m: Movimento): Categoria {
    val texto = normal("${m.alvo.orEmpty()} ${m.titulo}")
    PALAVRAS.firstOrNull { (_, r) -> r.containsMatchIn(texto) }?.let { return it.first }
    return if ("pix" in texto && m.alvo != null) Categoria.PESSOAS else Categoria.OUTROS
}

fun chave(m: Movimento) = "${m.quando}|${m.pacote}|${m.valor}"

/** O que você corrigiu: por loja (vale para as próximas) ou, sem loja, só aquela movimentação. */
data class Categorias(val porAlvo: Map<String, Categoria> = emptyMap(), val porMovimento: Map<String, Categoria> = emptyMap()) {
    fun de(m: Movimento): Categoria =
        porMovimento[chave(m)] ?: m.alvo?.let { porAlvo[normal(it)] } ?: categoriaPadrao(m)

    fun com(m: Movimento, c: Categoria) =
        if (m.alvo != null) copy(porAlvo = porAlvo + (normal(m.alvo) to c), porMovimento = porMovimento - chave(m))
        else copy(porMovimento = porMovimento + (chave(m) to c))
}

fun lerCategorias(p: SharedPreferences): Categorias = runCatching {
    val o = JSONObject(p.getString("categorias", null)!!)
    fun mapa(nome: String) = o.optJSONObject(nome)?.let { j ->
        j.keys().asSequence().mapNotNull { k -> runCatching { k to Categoria.valueOf(j.getString(k)) }.getOrNull() }.toMap()
    }.orEmpty()
    Categorias(mapa("alvo"), mapa("mov"))
}.getOrDefault(Categorias())

fun gravarCategorias(p: SharedPreferences, c: Categorias) = p.edit().putString(
    "categorias",
    JSONObject()
        .put("alvo", JSONObject(c.porAlvo.mapValues { it.value.name }))
        .put("mov", JSONObject(c.porMovimento.mapValues { it.value.name }))
        .toString(),
).apply()

fun lerOrcamentos(p: SharedPreferences): Map<Categoria, Double> =
    Categoria.entries.mapNotNull { c -> p.getFloat("orcamento.${c.name}", 0f).takeIf { it > 0 }?.let { c to it.toDouble() } }.toMap()

fun gravarOrcamento(p: SharedPreferences, c: Categoria, v: Double?) =
    p.edit().apply { if (v == null || v <= 0) remove("orcamento.${c.name}") else putFloat("orcamento.${c.name}", v.toFloat()) }.apply()

fun gastosPorCategoria(ms: List<Movimento>, cats: Categorias, mes: YearMonth): Map<Categoria, Double> =
    ms.filter { it.direcao == Direcao.SAIDA && YearMonth.from(diaDoMovimento(it)) == mes }
        .groupBy { cats.de(it) }.mapValues { (_, l) -> l.sumOf { it.valor } }

// ---------- Assinaturas ----------

data class Assinatura(val nome: String, val valor: Double, val anterior: Double?, val ultima: LocalDate, val cobrancas: Int) {
    val proxima: LocalDate get() = ultima.plusMonths(1)
    val subiu get() = anterior != null && valor > anterior * 1.01
}

/**
 * Mesma loja cobrando todo mês (intervalos de 26 a 35 dias) com valor parecido; ou algo que já é da categoria
 * Assinaturas, mesmo com uma cobrança só. Some quando passa de 40 dias sem cobrar.
 */
fun assinaturas(ms: List<Movimento>, cats: Categorias, hoje: LocalDate = LocalDate.now()): List<Assinatura> =
    ms.filter { it.direcao == Direcao.SAIDA && it.alvo != null && it.parcelas == 1 }
        .groupBy { normal(it.alvo!!) }.values.mapNotNull { l ->
            val c = l.sortedBy { it.quando }
            val dias = c.map(::diaDoMovimento)
            val ultima = dias.last()
            if (ChronoUnit.DAYS.between(ultima, hoje) > 40) return@mapNotNull null
            val mensal = c.size >= 2 &&
                dias.zipWithNext().all { (a, b) -> ChronoUnit.DAYS.between(a, b) in 26..35 } &&
                c.maxOf { it.valor } <= c.minOf { it.valor } * 1.3
            if (!mensal && cats.de(c.last()) != Categoria.ASSINATURAS) return@mapNotNull null
            Assinatura(c.last().alvo!!, c.last().valor, c.getOrNull(c.size - 2)?.valor, ultima, c.size)
        }.sortedByDescending { it.valor }

// ---------- Parcelas no cartão ----------

data class Parcelamento(val m: Movimento, val parcela: Double, val primeira: YearMonth) {
    val ultima: YearMonth get() = primeira.plusMonths(m.parcelas - 1L)
    fun valorEm(mes: YearMonth) = if (mes >= primeira && mes <= ultima) parcela else 0.0
    /** Quantas já entraram em fatura até [mes], contando ele. */
    fun pagasAte(mes: YearMonth) = (ChronoUnit.MONTHS.between(primeira, mes) + 1).toInt().coerceIn(0, m.parcelas)
}

/** A primeira parcela cai na fatura do mês seguinte à compra (aproximado: depende do fechamento do cartão). */
fun parcelamentos(ms: List<Movimento>): List<Parcelamento> =
    ms.filter { it.direcao == Direcao.SAIDA && it.parcelas > 1 }
        .map { Parcelamento(it, it.valor / it.parcelas, YearMonth.from(diaDoMovimento(it)).plusMonths(1)) }

/** Soma das parcelas em cada um dos [n] meses a partir de [de]. */
fun comprometido(ps: List<Parcelamento>, de: YearMonth, n: Int = 6): List<Pair<YearMonth, Double>> =
    (0 until n).map { de.plusMonths(it.toLong()) }.map { m -> m to ps.sumOf { it.valorEm(m) } }
