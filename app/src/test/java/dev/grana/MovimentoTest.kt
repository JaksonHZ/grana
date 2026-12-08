package dev.grana

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Textos inventados no formato provável dos bancos; trocar por exemplos reais quando o coletor juntar alguns.
class MovimentoTest {
    private fun ler(pacote: String, titulo: String, corpo: String, quando: Long = 0) =
        interpretar(Registro(pacote, quando, titulo, corpo))

    @Test fun compraNoCartao() {
        val m = ler("com.nu.production", "Compra aprovada", "Compra de R$ 48,90 APROVADA em IFOOD *RESTAURANTE para o cartão com final 1234.")!!
        assertEquals(48.90, m.valor, 0.001)
        assertEquals(Direcao.SAIDA, m.direcao)
        assertEquals("Ifood *restaurante", m.alvo)
    }

    @Test fun pixRecebido() {
        val m = ler("com.itau", "Pix recebido", "Você recebeu um Pix de R$ 1.150,00 de MARIA SILVA.")!!
        assertEquals(1150.0, m.valor, 0.001)
        assertEquals(Direcao.ENTRADA, m.direcao)
        assertEquals("Maria Silva", m.alvo)
    }

    @Test fun pixEnviado() {
        val m = ler("com.itau", "Pix enviado", "Pix enviado: R$ 85,00 para JOAO P SILVA. Saldo disponível R$ 900,00")!!
        assertEquals(85.0, m.valor, 0.001)
        assertEquals(Direcao.SAIDA, m.direcao)
        assertEquals("Joao P Silva", m.alvo)
    }

    @Test fun compraRecusadaNaoConta() =
        assertNull(ler("com.nu.production", "Compra recusada", "Compra de R$ 300,00 em LOJA X não aprovada."))

    @Test fun avisoSemValorNaoConta() =
        assertNull(ler("com.nu.production", "Novidade", "Conheça o novo cartão."))

    @Test fun carteiraUsaOTituloComoLoja() {
        val m = ler(CARTEIRA, "Padaria Pão Quente", "R$ 18,50 com Visa •••• 1234")!!
        assertEquals(Direcao.SAIDA, m.direcao)
        assertEquals("Padaria Pão Quente", m.alvo)
    }

    @Test fun mesmaCompraNaCarteiraENoBancoContaUmaVez() {
        val banco = Registro("com.nu.production", 1_000_000, "Compra aprovada", "Compra de R$ 18,50 APROVADA em PADARIA PAO QUENTE")
        val carteira = Registro(CARTEIRA, 1_060_000, "Padaria Pão Quente", "R$ 18,50 com Visa •••• 1234")
        val ms = movimentos(listOf(banco, carteira))
        assertEquals(1, ms.size)
        assertEquals("com.nu.production", ms[0].pacote)
    }
}
