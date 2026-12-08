package dev.grana

import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.stream.Collectors

data class Cotacao(
    val nome: String,
    val preco: Double,
    /** Fechamento do pregão anterior. */
    val anterior: Double,
    /** Hora da cotação, em ms. */
    val hora: Long,
    /** Fechamento de cada dia do último ano, mais antigo primeiro; o último é o preço de agora. */
    val historico: List<Pair<LocalDate, Double>>,
    /** Proventos por ação pagos nos últimos 12 meses. */
    val proventos12m: Double,
) {
    val variacao get() = if (anterior > 0) (preco / anterior - 1) * 100 else 0.0
    val dy get() = if (preco > 0) proventos12m / preco * 100 else 0.0
}

private val SP = ZoneId.of("America/Sao_Paulo")
private fun dia(segundos: Long) = Instant.ofEpochSecond(segundos).atZone(SP).toLocalDate()

/** Resposta de query1.finance.yahoo.com/v8/finance/chart; null se não vier cotação. */
fun lerYahoo(json: String): Cotacao? = runCatching {
    val r = JSONObject(json).getJSONObject("chart").getJSONArray("result").getJSONObject(0)
    val m = r.getJSONObject("meta")
    val preco = m.getDouble("regularMarketPrice")
    val agora = m.getLong("regularMarketTime")
    val hoje = dia(agora)
    val ts = r.optJSONArray("timestamp")
    val fechamentos = r.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).optJSONArray("close")
    val dias = (0 until (ts?.length() ?: 0)).mapNotNull { i ->
        if (fechamentos == null || fechamentos.isNull(i)) null else dia(ts!!.getLong(i)) to fechamentos.getDouble(i)
    }
    val anterior = dias.lastOrNull { it.first < hoje }?.second ?: m.optDouble("chartPreviousClose", preco)
    val proventos = r.optJSONObject("events")?.optJSONObject("dividends")
    val desde = agora - 365L * 86_400
    Cotacao(
        nome = m.optString("longName").ifEmpty { m.optString("shortName") }.trim(),
        preco = preco,
        anterior = anterior,
        hora = agora * 1000,
        historico = dias.filter { it.first < hoje } + (hoje to preco),
        proventos12m = proventos?.let { d -> d.keys().asSequence().map { d.getJSONObject(it) } }.orEmpty()
            .filter { it.getLong("date") >= desde }.sumOf { it.getDouble("amount") },
    )
}.getOrNull()

/** Só os códigos negociados na bolsa: ações, BDRs, ETFs e fundos listados. */
fun cotaveis(p: Posicao?): Set<String> =
    p?.ativos.orEmpty().filter { normal(it.classe) in setOf("acoes", "bdr", "etf", "fundo de investimento") }
        .map { it.codigo }.filter { it.isNotEmpty() }.toSet()

// Cache em filesDir/cotacoes/<CÓDIGO>.json com a resposta crua; a idade é a do arquivo.
fun pastaCotacoes(filesDir: File) = File(filesDir, "cotacoes")

fun lerCotacoes(pasta: File): Map<String, Cotacao> =
    pasta.listFiles().orEmpty().mapNotNull { f -> lerYahoo(f.readText())?.let { f.nameWithoutExtension to it } }.toMap()

fun cotacoesVelhas(pasta: File, codigos: Set<String>, minutos: Int = 15): Boolean {
    val limite = System.currentTimeMillis() - minutos * 60_000L
    return codigos.any { File(pasta, "$it.json").let { f -> !f.exists() || f.lastModified() < limite } }
}

/** O Ibovespa entra junto, para comparar a carteira com o mercado. */
const val IBOV = "IBOV"
private fun simbolo(c: String) = if (c == IBOV) "%5EBVSP" else "$c.SA"

/** O Yahoo recebe só o código (PETR4), nunca quantidade nem valor. Devolve os códigos que falharam. */
fun baixarCotacoes(pasta: File, codigos: Set<String>): List<String> {
    pasta.mkdirs()
    return codigos.parallelStream().filter { c ->
        runCatching {
            val json = baixarTexto("https://query1.finance.yahoo.com/v8/finance/chart/${simbolo(c)}?range=1y&interval=1d&events=div")
            lerYahoo(json) ?: error("sem cotação")
            File(pasta, "$c.json").writeText(json)
        }.isFailure
    }.collect(Collectors.toList())
}
