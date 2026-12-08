package dev.grana

import kotlin.math.pow

/** "1.299,90", "0,85" ou "1000" → número; null quando não é número. */
fun numeroBr(s: String): Double? {
    val t = s.trim()
    return (if (',' in t) t.replace(".", "").replace(',', '.') else t).toDoubleOrNull()
}

data class PixOuParcelado(val pix: Double, val parcela: Double, val valorHoje: Double, val descontoMinimo: Double) {
    /** Positivo: o Pix sai mais barato, em dinheiro de hoje. */
    val economiaNoPix get() = valorHoje - pix
}

/** Parcelas mensais iguais, a 1ª em 30 dias, com o dinheiro rendendo [taxaMesPct] até cada vencimento. */
fun pixOuParcelado(preco: Double, descontoPct: Double, parcelas: Int, taxaMesPct: Double): PixOuParcelado {
    val i = taxaMesPct / 100
    val parcela = preco / parcelas
    val hoje = if (i > 0) parcela * (1 - (1 + i).pow(-parcelas)) / i else preco
    return PixOuParcelado(preco * (1 - descontoPct / 100), parcela, hoje, (1 - hoje / preco) * 100)
}
