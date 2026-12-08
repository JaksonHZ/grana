package dev.grana

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class CarteiraTest {
    private fun l(dia: Int, entrada: Boolean, tipo: String, qtd: Double, preco: Double = 0.0, valor: Double = qtd * preco, produto: String = "PETR4 - PETROBRAS") =
        Lancamento(LocalDate.of(2026, 3, dia), entrada, tipo, produto, "XP", qtd, preco, valor)

    @Test fun precoMedioComVendaEDesdobro() {
        val ls = listOf(
            l(1, true, "Transferência - Liquidação", 100.0, 10.0),
            l(2, true, "Transferência - Liquidação", 100.0, 20.0),
            l(3, false, "Transferência - Liquidação", 50.0, 30.0), // venda não muda o médio
            l(4, true, "Desdobro", 150.0),
            l(5, true, "Transferência", 300.0), // troca de corretora: não é compra
            l(5, true, "Transferência - Liquidação", 999.0, 1.0, produto = "VALE3 - VALE"),
        )
        val c = custo(ls, "PETR4")
        assertEquals(300.0, c.quantidade, 1e-9)
        assertEquals(7.5, c.medio, 1e-9)
    }

    @Test fun compraEVendaNoMesmoDiaContamNaOrdemCerta() {
        // A B3 lista do mais recente para o mais antigo: a venda pode vir antes da compra do mesmo dia.
        val ls = listOf(l(1, false, "Transferência - Liquidação", 10.0, 12.0), l(1, true, "Transferência - Liquidação", 10.0, 10.0))
        assertEquals(0.0, custo(ls, "PETR4").quantidade, 1e-9)
    }

    @Test fun proventosSoCreditosDeDividendoJcpERendimento() {
        val ls = listOf(
            l(10, true, "Dividendo", 100.0, 0.5),
            l(11, true, "Juros Sobre Capital Próprio", 100.0, 0.3),
            l(12, true, "Rendimento", 10.0, 1.0, produto = "Fundo XPTO"),
            l(13, true, "Transferência - Liquidação", 10.0, 30.0),
            l(14, false, "Dividendo", 100.0, 0.5),
        )
        val ps = proventos(ls)
        assertEquals(listOf("Fundo XPTO", "PETR4", "PETR4"), ps.map { it.ativo })
        assertEquals(90.0, ps.sumOf { it.valor }, 1e-9)
        val meses = porMes(ps, YearMonth.of(2026, 4), 3)
        assertEquals(listOf(YearMonth.of(2026, 2), YearMonth.of(2026, 3), YearMonth.of(2026, 4)), meses.map { it.first })
        assertEquals(listOf(0.0, 90.0, 0.0), meses.map { it.second })
    }

    @Test fun mesmaAcaoEmDuasCorretorasViraUmItemComCotacao() {
        val p = Posicao(
            LocalDate.of(2026, 11, 12),
            listOf(
                Ativo("Acoes", "PETR4 - PETROBRAS", "XP", 400.0, "PETR4", 10.0),
                Ativo("Acoes", "PETR4 - PETROBRAS", "Rico", 200.0, "PETR4", 5.0),
                Ativo("Tesouro Direto", "Tesouro Selic 2029", "XP", 1000.0, aplicado = 900.0),
                Ativo("Tesouro Direto", "Tesouro Selic 2029", "Rico", 500.0, aplicado = 450.0),
            ),
        )
        val cot = Cotacao("Petrobras", 44.0, 40.0, 0, emptyList(), 0.0)
        val its = itens(p, mapOf("PETR4" to cot))
        assertEquals(3, its.size)
        val petr = its.first { it.codigo == "PETR4" }
        assertEquals(660.0, petr.valor, 1e-9)
        assertEquals(60.0, petr.variacaoDia, 1e-9)
        assertEquals(listOf("XP", "Rico"), petr.instituicoes)
        // Sem código, cada linha da B3 continua separada.
        assertEquals(listOf(1000.0, 500.0), its.filter { it.codigo.isEmpty() }.map { it.valor })
    }
}

class CotacoesTest {
    private val sp = ZoneId.of("America/Sao_Paulo")
    private fun s(d: LocalDate, h: Int = 18) = d.atTime(h, 0).atZone(sp).toEpochSecond()

    @Test fun leCotacaoVariacaoEProventosDoYahoo() {
        val hoje = LocalDate.of(2026, 11, 12)
        val dias = listOf(hoje.minusDays(2), hoje.minusDays(1), hoje)
        val json = """{"chart":{"result":[{"meta":{"currency":"BRL","symbol":"PETR4.SA","regularMarketPrice":44.7,
            "regularMarketTime":${s(hoje, 16)},"longName":"Petrobras","chartPreviousClose":30.0},
            "timestamp":[${dias.joinToString { s(it, 13).toString() }}],
            "events":{"dividends":{"a":{"amount":1.5,"date":${s(hoje.minusDays(100))}},"b":{"amount":9.0,"date":${s(hoje.minusDays(400))}}}},
            "indicators":{"quote":[{"close":[43.0,null,44.5]}]}}],"error":null}}"""
        val c = lerYahoo(json)!!
        assertEquals("Petrobras", c.nome)
        assertEquals(43.0, c.anterior, 1e-9) // o dia sem fechamento (null) fica de fora
        assertEquals(1.5, c.proventos12m, 1e-9)
        assertEquals(listOf(hoje.minusDays(2) to 43.0, hoje to 44.7), c.historico)
    }

    @Test fun respostaDeErroNaoViraCotacao() {
        assertEquals(null, lerYahoo("""{"chart":{"result":null,"error":{"code":"Not Found"}}}"""))
    }
}
