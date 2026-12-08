package dev.grana

import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.text.Normalizer
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class Ativo(
    val classe: String,
    val produto: String,
    val instituicao: String,
    val valor: Double,
    /** Código de negociação (PETR4); vazio no Tesouro, em renda fixa e em fundo sem negociação na bolsa. */
    val codigo: String = "",
    val quantidade: Double = 0.0,
    /** Quanto foi aplicado, quando a B3 informa (Tesouro Direto). */
    val aplicado: Double = 0.0,
)

data class Posicao(val data: LocalDate, val ativos: List<Ativo>) {
    val total get() = ativos.sumOf { it.valor }
}

/** [cabecalhos]: aba → linha de cabeçalho (ou a 1ª linha), para mostrar quando o arquivo não for reconhecido. */
data class LeituraB3(val ativos: List<Ativo>, val cabecalhos: Map<String, List<String>>)

// ---------- .xlsx sem biblioteca: é um zip de XMLs ----------

private val fabrica = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; isExpandEntityReferences = false }

private fun todos(e: Element, nome: String): List<Element> {
    val l = e.getElementsByTagNameNS("*", nome)
    return (0 until l.length).map { l.item(it) as Element }
}

private fun filhos(e: Element, nome: String) =
    (0 until e.childNodes.length).map { e.childNodes.item(it) }.filterIsInstance<Element>().filter { it.localName == nome }

private fun atributo(e: Element, local: String): String? =
    (0 until e.attributes.length).map { e.attributes.item(it) }
        .firstOrNull { (it.localName ?: it.nodeName.substringAfter(':')) == local }?.nodeValue

private fun coluna(ref: String) = ref.takeWhile { it.isLetter() }.fold(0) { n, c -> n * 26 + (c.uppercaseChar() - 'A' + 1) } - 1

/** Abas de um .xlsx, na ordem do arquivo; cada uma como linhas de células em texto. */
fun lerXlsx(bytes: ByteArray): Map<String, List<List<String>>> {
    val arquivos = HashMap<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
        generateSequence { z.nextEntry }.forEach { arquivos[it.name] = z.readBytes() }
    }
    fun xml(nome: String) = arquivos[nome]?.let { fabrica.newDocumentBuilder().parse(ByteArrayInputStream(it)).documentElement }

    val textos = xml("xl/sharedStrings.xml")?.let { sst ->
        filhos(sst, "si").map { si -> todos(si, "t").joinToString("") { it.textContent } }
    }.orEmpty()
    val alvos = xml("xl/_rels/workbook.xml.rels")?.let { r ->
        todos(r, "Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
    }.orEmpty()
    val livro = xml("xl/workbook.xml") ?: error("não é uma planilha .xlsx")

    return todos(livro, "sheet").associate { aba ->
        val alvo = alvos[atributo(aba, "id")].orEmpty()
        val caminho = if (alvo.startsWith("/")) alvo.drop(1) else "xl/$alvo"
        aba.getAttribute("name") to (xml(caminho)?.let { linhas(it, textos) }.orEmpty())
    }
}

private fun linhas(planilha: Element, textos: List<String>) = todos(planilha, "row").map { linha ->
    val celulas = sortedMapOf<Int, String>()
    filhos(linha, "c").forEachIndexed { i, c ->
        val v = filhos(c, "v").firstOrNull()?.textContent
        celulas[c.getAttribute("r").takeIf { it.isNotEmpty() }?.let(::coluna) ?: i] = when (c.getAttribute("t")) {
            "s" -> v?.toIntOrNull()?.let { textos.getOrNull(it) }
            "inlineStr" -> todos(c, "t").joinToString("") { it.textContent }
            else -> v
        }.orEmpty()
    }
    (0..(celulas.keys.maxOrNull() ?: -1)).map { celulas[it].orEmpty() }
}

// ---------- Posição da B3 ----------

internal fun normal(s: String) =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim().replace(Regex("\\s+"), " ")

// Renda fixa traz o valor "na curva" (o que rendeu até hoje) e o de mercado (MTM): fica o da curva.
private val COLUNAS_DE_VALOR = listOf<(String) -> Boolean>(
    { it == "valor atualizado" },
    { it == "valor atualizado curva" },
    { it.startsWith("valor atualizado") },
    { it == "valor liquido" },
    { it == "valor bruto" },
    { it == "valor" },
)

fun valorCelula(s: String): Double? {
    val t = s.replace("R$", "").replace(" ", "").replace(" ", "").trim()
    return if (',' in t) numeroBr(t) else t.toDoubleOrNull()
}

/** A B3 escreve o produto como "PETR4 - PETROLEO BRASILEIRO S.A. PETROBRAS"; o F do fracionário some. */
fun codigoDe(produto: String): String =
    Regex("""^([A-Z]{4}\d{1,2})F?\b""").find(produto.trim())?.groupValues?.get(1).orEmpty()

/** "12/11/2026" ou o número de série do Excel. */
fun dataCelula(s: String): LocalDate? {
    val t = s.trim()
    Regex("""^(\d{2})/(\d{2})/(\d{4})$""").find(t)?.let { m ->
        val (d, mes, a) = m.destructured
        return runCatching { LocalDate.of(a.toInt(), mes.toInt(), d.toInt()) }.getOrNull()
    }
    return t.toDoubleOrNull()?.takeIf { it > 1 }?.let { LocalDate.of(1899, 12, 30).plusDays(it.toLong()) }
}

/** Cada aba com uma coluna "Produto" é uma classe de ativo (Ações, Tesouro Direto, Renda Fixa…). */
fun ativosB3(abas: Map<String, List<List<String>>>): LeituraB3 {
    val ativos = mutableListOf<Ativo>()
    val cabecalhos = linkedMapOf<String, List<String>>()
    abas.forEach { (aba, linhas) ->
        val i = linhas.indexOfFirst { l -> l.any { normal(it) == "produto" } }
        cabecalhos[aba] = linhas.getOrNull(maxOf(i, 0)).orEmpty()
        if (i < 0) return@forEach
        val cab = linhas[i].map(::normal)
        val produto = cab.indexOf("produto")
        val instituicao = cab.indexOf("instituicao")
        val codigo = cab.indexOf("codigo de negociacao")
        val quantidade = cab.indexOf("quantidade")
        val aplicado = cab.indexOf("valor aplicado")
        val valor = COLUNAS_DE_VALOR.firstNotNullOfOrNull { p -> cab.indexOfFirst(p).takeIf { it >= 0 } } ?: return@forEach
        linhas.drop(i + 1).forEach { l ->
            val nome = l.getOrNull(produto).orEmpty().trim()
            val v = l.getOrNull(valor)?.let(::valorCelula)
            if (nome.isNotEmpty() && !normal(nome).startsWith("total") && v != null && v > 0)
                ativos += Ativo(
                    aba.trim(), nome, l.getOrNull(instituicao).orEmpty().trim(), v,
                    codigo = l.getOrNull(codigo)?.let(::codigoDe)?.ifEmpty { null } ?: codigoDe(nome),
                    quantidade = l.getOrNull(quantidade)?.let(::valorCelula) ?: 0.0,
                    aplicado = l.getOrNull(aplicado)?.let(::valorCelula) ?: 0.0,
                )
        }
    }
    return LeituraB3(ativos, cabecalhos)
}

/** A B3 põe a data no nome do arquivo baixado (posicao-2026-10-31-….xlsx). */
fun dataDoArquivo(nome: String?): LocalDate? =
    nome?.let { Regex("""(\d{4})-(\d{2})-(\d{2})""").find(it) }
        ?.let { m -> runCatching { LocalDate.parse(m.value) }.getOrNull() }

// ---------- Guardar no aparelho ----------

private fun arquivoPosicoes(dir: File) = File(dir, "posicoes.jsonl")

/** Mais antiga primeiro. */
fun lerPosicoes(dir: File): List<Posicao> =
    arquivoPosicoes(dir).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { linha ->
        runCatching {
            val j = JSONObject(linha)
            val a = j.getJSONArray("ativos")
            Posicao(LocalDate.parse(j.getString("data")), (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Ativo(
                    o.getString("classe"), o.getString("produto"), o.getString("instituicao"), o.getDouble("valor"),
                    o.optString("codigo"), o.optDouble("quantidade", 0.0), o.optDouble("aplicado", 0.0),
                )
            })
        }.getOrNull()
    }.sortedBy { it.data }

/** Importar de novo o mesmo dia substitui a posição daquele dia. */
fun gravarPosicao(dir: File, p: Posicao) {
    val todas = (lerPosicoes(dir).filter { it.data != p.data } + p).sortedBy { it.data }
    arquivoPosicoes(dir).writeText(todas.joinToString("") { pos ->
        JSONObject().put("data", pos.data.toString()).put("ativos", JSONArray(pos.ativos.map {
            JSONObject().put("classe", it.classe).put("produto", it.produto).put("instituicao", it.instituicao).put("valor", it.valor)
                .put("codigo", it.codigo).put("quantidade", it.quantidade).put("aplicado", it.aplicado)
        })).toString() + "\n"
    })
}

// ---------- Movimentação da B3: compras, vendas, proventos e eventos ----------

data class Lancamento(
    val data: LocalDate,
    /** Crédito na conta (compra, provento, desdobro); débito é venda ou saída. */
    val entrada: Boolean,
    /** Como a B3 escreve: "Transferência - Liquidação", "Dividendo", "Juros Sobre Capital Próprio"… */
    val tipo: String,
    val produto: String,
    val instituicao: String,
    val quantidade: Double,
    val preco: Double,
    val valor: Double,
) {
    val codigo get() = codigoDe(produto)
}

/** null quando as abas não são de um extrato de Movimentação. */
fun movimentacaoB3(abas: Map<String, List<List<String>>>): List<Lancamento>? {
    for (linhas in abas.values) {
        val i = linhas.indexOfFirst { l -> l.any { normal(it) == "movimentacao" } && l.any { normal(it) == "entrada/saida" } }
        if (i < 0) continue
        val cab = linhas[i].map(::normal)
        val es = cab.indexOf("entrada/saida")
        val data = cab.indexOf("data")
        val tipo = cab.indexOf("movimentacao")
        val produto = cab.indexOf("produto")
        val instituicao = cab.indexOf("instituicao")
        val quantidade = cab.indexOf("quantidade")
        val preco = cab.indexOf("preco unitario")
        val valor = cab.indexOf("valor da operacao")
        return linhas.drop(i + 1).mapNotNull { l ->
            Lancamento(
                l.getOrNull(data)?.let(::dataCelula) ?: return@mapNotNull null,
                normal(l.getOrNull(es).orEmpty()).startsWith("credito"),
                l.getOrNull(tipo).orEmpty().trim(),
                l.getOrNull(produto).orEmpty().trim(),
                l.getOrNull(instituicao).orEmpty().trim(),
                l.getOrNull(quantidade)?.let(::valorCelula) ?: 0.0,
                l.getOrNull(preco)?.let(::valorCelula) ?: 0.0,
                l.getOrNull(valor)?.let(::valorCelula) ?: 0.0,
            )
        }
    }
    return null
}

private fun arquivoLancamentos(dir: File) = File(dir, "movimentacao.jsonl")

/** Mais antigo primeiro. */
fun lerLancamentos(dir: File): List<Lancamento> =
    arquivoLancamentos(dir).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { linha ->
        runCatching {
            val o = JSONObject(linha)
            Lancamento(
                LocalDate.parse(o.getString("data")), o.getBoolean("entrada"), o.getString("tipo"), o.getString("produto"),
                o.getString("instituicao"), o.getDouble("quantidade"), o.getDouble("preco"), o.getDouble("valor"),
            )
        }.getOrNull()
    }

/**
 * Os extratos se sobrepõem de um mês para o outro: o período do arquivo novo substitui o que havia nessas datas.
 * Linhas iguais no mesmo arquivo são mantidas (duas compras iguais no mesmo dia existem).
 */
fun gravarLancamentos(dir: File, novos: List<Lancamento>) {
    if (novos.isEmpty()) return
    val ini = novos.minOf { it.data }
    val fim = novos.maxOf { it.data }
    val todos = (lerLancamentos(dir).filter { it.data < ini || it.data > fim } + novos).sortedBy { it.data }
    arquivoLancamentos(dir).writeText(todos.joinToString("") {
        JSONObject().put("data", it.data.toString()).put("entrada", it.entrada).put("tipo", it.tipo).put("produto", it.produto)
            .put("instituicao", it.instituicao).put("quantidade", it.quantidade).put("preco", it.preco).put("valor", it.valor)
            .toString() + "\n"
    })
}
