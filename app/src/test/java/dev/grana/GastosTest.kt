package dev.grana

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

// Textos inventados no formato provável dos bancos.
class GastosTest {
    private fun ms(d: LocalDate) = d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun saida(alvo: String?, valor: Double, dia: LocalDate, titulo: String = "Compra aprovada", parcelas: Int = 1) =
        Movimento(ms(dia), "com.nu.production", valor, Direcao.SAIDA, titulo, alvo, parcelas)

    @Test fun categoriaPorPalavraChave() {
        val d = LocalDate.of(2026, 11, 1)
        assertEquals(Categoria.ALIMENTACAO, categoriaPadrao(saida("Ifood *restaurante", 48.9, d)))
        assertEquals(Categoria.ASSINATURAS, categoriaPadrao(saida("Amazon Prime", 19.9, d)))
        assertEquals(Categoria.COMPRAS, categoriaPadrao(saida("Amazon Marketplace", 199.0, d)))
        assertEquals(Categoria.COMPRAS, categoriaPadrao(saida("Mercado Livre", 80.0, d)))
        assertEquals(Categoria.MERCADO, categoriaPadrao(saida("Supermercado Bom Preço", 230.0, d)))
        assertEquals(Categoria.SAUDE, categoriaPadrao(saida("Drogaria São Paulo", 35.0, d)))
        assertEquals(Categoria.PESSOAS, categoriaPadrao(saida("Joao P Silva", 85.0, d, "Pix enviado")))
        assertEquals(Categoria.OUTROS, categoriaPadrao(saida("Loja Qualquer", 10.0, d)))
    }

    @Test fun categoriaCorrigidaValeParaAMesmaLoja() {
        val d = LocalDate.of(2026, 11, 1)
        val a = saida("Loja Qualquer", 10.0, d)
        val b = saida("LOJA QUALQUER", 20.0, d.plusDays(3))
        val semLoja = saida(null, 5.0, d)
        val c = Categorias().com(a, Categoria.LAZER).com(semLoja, Categoria.CASA)
        assertEquals(Categoria.LAZER, c.de(b))
        assertEquals(Categoria.CASA, c.de(semLoja))
        assertEquals(Categoria.OUTROS, c.de(saida(null, 5.0, d.plusDays(1))))
    }

    @Test fun assinaturaMensalEAumentoDePreco() {
        val hoje = LocalDate.of(2026, 11, 20)
        val l = listOf(
            saida("Streaming X", 39.9, LocalDate.of(2026, 9, 10)),
            saida("Streaming X", 39.9, LocalDate.of(2026, 10, 10)),
            saida("Streaming X", 44.9, LocalDate.of(2026, 11, 10)),
            saida("Padaria", 12.0, LocalDate.of(2026, 11, 2)),
            saida("Padaria", 15.0, LocalDate.of(2026, 11, 5)), // repete, mas não de mês em mês
            saida("Spotify", 21.9, LocalDate.of(2026, 11, 1)), // uma cobrança, mas é assinatura conhecida
            saida("Academia", 99.0, LocalDate.of(2026, 7, 1)),
            saida("Academia", 99.0, LocalDate.of(2026, 8, 1)), // parou há mais de 40 dias
        )
        val a = assinaturas(l, Categorias(), hoje)
        assertEquals(listOf("Streaming X", "Spotify"), a.map { it.nome })
        assertTrue(a[0].subiu)
        assertEquals(LocalDate.of(2026, 12, 10), a[0].proxima)
    }

    @Test fun parcelasDosProximosMeses() {
        val l = listOf(
            saida("Loja A", 1200.0, LocalDate.of(2026, 11, 5), parcelas = 10),
            saida("Loja B", 300.0, LocalDate.of(2026, 10, 20), parcelas = 3),
            saida("Loja C", 50.0, LocalDate.of(2026, 11, 6)),
        )
        val ps = parcelamentos(l)
        assertEquals(2, ps.size)
        val meses = comprometido(ps, YearMonth.of(2026, 12), 3)
        // Loja B: nov, dez, jan. Loja A: dez a set.
        assertEquals(listOf(220.0, 220.0, 120.0), meses.map { it.second })
        assertEquals(2, ps.first { it.m.alvo == "Loja B" }.pagasAte(YearMonth.of(2026, 12)))
    }

    @Test fun leCompraParceladaNaNotificacao() {
        fun ler(corpo: String) = interpretar(Registro("com.nu.production", 0, "Compra aprovada", corpo))!!
        val a = ler("Compra de R$ 1.200,00 em 10x APROVADA em MAGAZINE LUIZA para o cartão final 1234.")
        assertEquals(10, a.parcelas)
        assertEquals(1200.0, a.valor, 1e-9)
        assertEquals("Magazine Luiza", a.alvo)
        val b = ler("Compra parcelada em 3x de R$ 50,00 aprovada na LOJA Y.")
        assertEquals(3, b.parcelas)
        assertEquals(150.0, b.valor, 1e-9)
        assertEquals("Loja Y", b.alvo)
        assertEquals(1, ler("Compra de R$ 48,90 APROVADA em IFOOD para o cartão com final 1234.").parcelas)
    }

    @Test fun rebalancearSoPoeOndeFalta() {
        val r = rebalancear(mapOf("Acoes" to 60.0, "Tesouro Direto" to 40.0), mapOf("Acoes" to 50.0, "Tesouro Direto" to 50.0), 20.0)
        assertEquals(0.0, r.getValue("Acoes"), 1e-9)
        assertEquals(20.0, r.getValue("Tesouro Direto"), 1e-9)
        // Aporte que não fecha a diferença vai para quem está mais longe, na proporção.
        val s = rebalancear(mapOf("A" to 100.0, "B" to 0.0, "C" to 0.0), mapOf("A" to 50.0, "B" to 25.0, "C" to 25.0), 10.0)
        assertEquals(10.0, s.values.sum(), 1e-9)
        assertEquals(s.getValue("B"), s.getValue("C"), 1e-9)
    }

    @Test fun cdiAcumuladoEVariacaoDaCarteira() {
        val d = LocalDate.of(2026, 1, 1)
        val cdi = listOf(Indicador(0.05, d.minusDays(1)), Indicador(0.05, d), Indicador(0.05, d.plusDays(1)))
        assertEquals(1.0005 * 1.0005 - 1, cdiAcumulado(cdi, d), 1e-12)

        val hist = listOf(d to 10.0, d.plusDays(1) to 11.0)
        val sobe = Cotacao("", 12.0, 11.0, 0, hist, 0.0) // +20%
        val cai = Cotacao("", 9.0, 10.0, 0, hist, 0.0) // -10%
        val p = Posicao(d, listOf(Ativo("Acoes", "A", "", 0.0, "AAAA3", 10.0), Ativo("Acoes", "B", "", 0.0, "BBBB3", 10.0)))
        val its = itens(p, mapOf("AAAA3" to sobe, "BBBB3" to cai))
        // Pesos de hoje: 120 e 90.
        assertEquals((120 * 0.2 + 90 * -0.1) / 210, retornoCarteira(its, d)!!, 1e-12)
    }
}
