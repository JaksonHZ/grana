package dev.grana

import android.content.SharedPreferences
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.pow

data class Indicador(val valor: Double, val data: LocalDate)

data class Taxas(
    /** Meta da Selic, % ao ano. */
    val selic: Indicador,
    /** CDI anualizado, % ao ano. */
    val cdi: Indicador,
    /** IPCA acumulado em 12 meses, %. */
    val ipca12m: Indicador,
    /** Rendimento da poupança no mês, %. */
    val poupancaMes: Indicador,
    /** Dólar comercial, venda. */
    val dolar: Indicador,
    val baixadoEm: Long,
)

// Séries públicas do Banco Central (SGS). Só baixa: nada do aparelho vai junto.
private val SERIES = listOf(432, 4389, 13522, 195, 1)
private val ITEM = Regex("""\{[^}]*"data":"(\d{2})/(\d{2})/(\d{4})"[^}]*"valor":"(-?[\d.]+)"[^}]*\}""")

/** Todos os itens de uma série, mais antigo primeiro. */
fun serie(json: String): List<Indicador> = ITEM.findAll(json).map {
    val (d, m, a, v) = it.destructured
    Indicador(v.toDouble(), LocalDate.of(a.toInt(), m.toInt(), d.toInt()))
}.sortedBy { it.data }.toList()

/** A resposta da API vem sem ordem garantida: fica o item de data mais recente. */
fun maisRecente(json: String): Indicador? = serie(json).lastOrNull()

/** CDI acumulado desde [desde], em fração, pela série diária (12) do Banco Central. */
fun cdiAcumulado(diario: List<Indicador>, desde: LocalDate): Double =
    diario.filter { it.data >= desde }.fold(1.0) { a, i -> a * (1 + i.valor / 100) } - 1

private fun arquivoCdi(dir: File) = File(dir, "cdi.json")

fun lerCdi(dir: File): List<Indicador> = arquivoCdi(dir).takeIf { it.exists() }?.let { serie(it.readText()) }.orEmpty()

/** O último ano de CDI diário; baixa de novo uma vez por dia. */
fun baixarCdi(dir: File) {
    val f = arquivoCdi(dir)
    if (f.exists() && System.currentTimeMillis() - f.lastModified() < 12 * 3600_000) return
    val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val hoje = LocalDate.now()
    val json = baixarTexto(
        "https://api.bcb.gov.br/dados/serie/bcdata.sgs.12/dados?formato=json&dataInicial=${fmt.format(hoje.minusYears(1).minusDays(7))}&dataFinal=${fmt.format(hoje)}",
    )
    if (serie(json).isNotEmpty()) f.writeText(json)
}

object BancoCentral {
    fun baixar(): Taxas {
        val i = SERIES.map { maisRecente(baixarTexto("https://api.bcb.gov.br/dados/serie/bcdata.sgs.$it/dados/ultimos/5?formato=json")) ?: error("série $it vazia") }
        return Taxas(i[0], i[1], i[2], i[3], i[4], System.currentTimeMillis())
    }
}

/** GET simples; só baixa, não manda nada do aparelho. */
internal fun baixarTexto(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 10_000
    // O Yahoo recusa o agente padrão do Java; o Banco Central aceita qualquer um.
    c.setRequestProperty("User-Agent", "Mozilla/5.0")
    try {
        if (c.responseCode != 200) error("HTTP ${c.responseCode}")
        return c.inputStream.bufferedReader().readText()
    } finally {
        c.disconnect()
    }
}

fun gravarTaxas(p: SharedPreferences, t: Taxas) = p.edit().putString(
    "taxas",
    (listOf(t.selic, t.cdi, t.ipca12m, t.poupancaMes, t.dolar).map { "${it.valor}@${it.data}" } + t.baixadoEm.toString()).joinToString(";"),
).apply()

fun lerTaxas(p: SharedPreferences): Taxas? = runCatching {
    val partes = p.getString("taxas", null)!!.split(';')
    val i = partes.dropLast(1).map { val (v, d) = it.split('@'); Indicador(v.toDouble(), LocalDate.parse(d)) }
    Taxas(i[0], i[1], i[2], i[3], i[4], partes.last().toLong())
}.getOrNull()

// ---------- Imposto de renda ----------
// Regras conferidas em nov/2026: tabela regressiva na renda fixa (a MP 1.303/2025, que mudava isso, caducou).
// LCI, LCA, CRI, CRA e poupança são isentos para pessoa física. IOF só nos primeiros 30 dias, fora do cálculo aqui.

fun aliquotaIr(dias: Int): Double = when {
    dias <= 180 -> 22.5
    dias <= 360 -> 20.0
    dias <= 720 -> 17.5
    else -> 15.0
}

data class Simulacao(val bruto: Double, val aliquota: Double, val ir: Double, val liquido: Double)

/** [valor] aplicado a [pctCdi]% do CDI por [dias] corridos, com o CDI de hoje parado no período. */
fun simular(valor: Double, dias: Int, cdiAno: Double, pctCdi: Double, isento: Boolean): Simulacao {
    val diario = (1 + cdiAno / 100).pow(1 / 252.0) - 1
    val bruto = valor * (1 + diario * pctCdi / 100).pow(dias * 252.0 / 365)
    val aliquota = if (isento) 0.0 else aliquotaIr(dias)
    val ir = (bruto - valor) * aliquota / 100
    return Simulacao(bruto, aliquota, ir, bruto - ir)
}

/** Rendimento líquido ao mês, em %, de 100% do CDI resgatado depois de [dias]. */
fun taxaLiquidaMes(cdiAno: Double, dias: Int) = ((1 + cdiAno / 100).pow(1 / 12.0) - 1) * (1 - aliquotaIr(dias) / 100) * 100
