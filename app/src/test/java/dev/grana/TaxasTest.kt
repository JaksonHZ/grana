package dev.grana

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TaxasTest {
    @Test fun pegaODiaMaisRecenteMesmoForaDeOrdem() {
        val i = maisRecente("""[{"data":"05/11/2026","valor":"13.65"},{"data":"04/11/2026","valor":"13.60"}]""")!!
        assertEquals(13.65, i.valor, 1e-9)
        assertEquals(LocalDate.of(2026, 11, 5), i.data)
    }

    @Test fun aceitaSerieComDataFim() =
        assertEquals(0.1695, maisRecente("""[{"data":"04/11/2026","dataFim":"04/12/2026","valor":"0.1696"},{"data":"05/11/2026","dataFim":"05/12/2026","valor":"0.1695"}]""")!!.valor, 1e-9)

    @Test fun serieVaziaDaNull() = assertNull(maisRecente("[]"))

    @Test fun tabelaRegressiva() {
        assertEquals(22.5, aliquotaIr(180), 0.0)
        assertEquals(20.0, aliquotaIr(181), 0.0)
        assertEquals(20.0, aliquotaIr(360), 0.0)
        assertEquals(17.5, aliquotaIr(361), 0.0)
        assertEquals(17.5, aliquotaIr(720), 0.0)
        assertEquals(15.0, aliquotaIr(721), 0.0)
    }

    @Test fun cdbDeUmAnoA100PorCentoDoCdi() {
        val s = simular(1000.0, 365, 13.65, 100.0, isento = false)
        assertEquals(1136.50, s.bruto, 0.01)
        assertEquals(17.5, s.aliquota, 0.0)
        assertEquals(1112.61, s.liquido, 0.01)
    }

    @Test fun lciNaoPagaIr() = assertEquals(0.0, simular(1000.0, 365, 13.65, 90.0, isento = true).ir, 0.0)

    @Test fun taxaLiquidaPorMes() = assertEquals(0.8576, taxaLiquidaMes(13.65, 300), 0.001)
}
