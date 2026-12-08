package dev.grana

import kotlin.math.abs

const val CARTEIRA = "com.google.android.apps.walletnfcrel"

/** Uma notificação de banco gravada pelo [Coletor]. */
data class Registro(val pacote: String, val quando: Long, val titulo: String, val corpo: String)

enum class Direcao { SAIDA, ENTRADA }

data class Movimento(
    val quando: Long,
    val pacote: String,
    val valor: Double,
    val direcao: Direcao,
    val titulo: String,
    /** Loja ou pessoa, quando o texto deixa claro. */
    val alvo: String?,
    /** Compra parcelada no cartão; [valor] é sempre o total. */
    val parcelas: Int = 1,
)

// ponytail: regras genéricas para qualquer banco. Quando houver exemplos reais, entram regras por banco.
private val VALOR = Regex("""R\$\s?(\d{1,3}(?:\.\d{3})*,\d{2})""")
private val NAO_CONTA = Regex("""fatura|agendad|ofert|empréstimo|cancelad|recusad|negad|não autorizad|não aprovad""", RegexOption.IGNORE_CASE)
private val ENTRADA = Regex("""receb|caiu|depósito|depositad|estorn|reembols|cashback""", RegexOption.IGNORE_CASE)
private val SAIDA = Regex("""compr|pag(ou|amento|o\b)|envi(ou|ad)|transfer|débito|debitad|saque|aprovad""", RegexOption.IGNORE_CASE)
private val ALVO = Regex("""\b(?:em|para|de|no|na)\s+([^\n.,;!]+)""", RegexOption.IGNORE_CASE)
private val PARCELA_DE = Regex("""\b(\d{1,2})\s?x\s?(?:de\s)?R\$\s?(\d{1,3}(?:\.\d{3})*,\d{2})""", RegexOption.IGNORE_CASE)
private val PARCELAS = Regex("""\b(\d{1,2})\s?(?:x|vezes|parcelas)\b""", RegexOption.IGNORE_CASE)
private val FRASE_PARCELAS = Regex("""\s*(?:parcelad[oa]\s+)?(?:em\s+)?\d{1,2}\s?(?:x|vezes|parcelas)\b(?:\s?(?:de\s)?R\$\s?[\d.]+,\d{2})?""", RegexOption.IGNORE_CASE)
private val CAUDA = Regex("""\s+(?:para o cartão|com o cartão|no cartão|no crédito|no débito|com final|final \d|às \d|em \d{2}/).*$""", RegexOption.IGNORE_CASE)

fun interpretar(r: Registro): Movimento? {
    val tudo = "${r.titulo}\n${r.corpo}"
    if (NAO_CONTA.containsMatchIn(tudo)) return null
    val v = VALOR.find(tudo) ?: return null
    var valor = reais(v.groupValues[1])
    val parcelaDe = PARCELA_DE.find(tudo)
    val parcelas = (parcelaDe ?: PARCELAS.find(tudo))?.groupValues?.get(1)?.toInt()?.takeIf { it in 2..48 } ?: 1
    // "3x de R$ 50,00" sem o total no texto: o total é a parcela vezes o número de parcelas.
    if (parcelaDe != null && parcelas > 1 && v.range.first >= parcelaDe.range.first) valor = reais(parcelaDe.groupValues[2]) * parcelas
    val direcao = when {
        r.pacote == CARTEIRA -> Direcao.SAIDA
        ENTRADA.containsMatchIn(tudo) -> Direcao.ENTRADA
        SAIDA.containsMatchIn(tudo) -> Direcao.SAIDA
        else -> return null
    }
    val alvo = if (r.pacote == CARTEIRA) r.titulo.ifBlank { null }
    else ALVO.find(tudo.substring(v.range.last + 1).replace(FRASE_PARCELAS, ""))?.groupValues?.get(1)
        ?.replace(CAUDA, "")?.trim()?.takeIf { it.length in 2..40 }?.let(::semCaixaAlta)
    return Movimento(r.quando, r.pacote, valor, direcao, r.titulo, alvo, parcelas)
}

private fun reais(s: String) = s.replace(".", "").replace(',', '.').toDouble()

private fun semCaixaAlta(s: String) =
    if (s != s.uppercase()) s
    else s.lowercase().split(' ').joinToString(" ") { it.replaceFirstChar(Char::titlecase) }

/** Mais recente primeiro. Uma compra por aproximação avisa no Google Wallet e no banco: conta uma vez só. */
fun movimentos(registros: List<Registro>): List<Movimento> {
    val ms = registros.mapNotNull(::interpretar)
    // ponytail: comparação de todos contra todos, ok para alguns milhares de movimentos.
    return ms.filterNot { m ->
        m.pacote == CARTEIRA && ms.any { it.pacote != CARTEIRA && it.valor == m.valor && abs(it.quando - m.quando) <= 5 * 60_000 }
    }.sortedByDescending { it.quando }
}
