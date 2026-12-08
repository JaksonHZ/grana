package dev.grana

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculadoraTest {
    @Test fun dezVezesContraCincoPorCento() {
        val r = pixOuParcelado(1000.0, 5.0, 10, 0.85)
        assertEquals(950.0, r.pix, 0.001)
        assertEquals(954.79, r.valorHoje, 0.01)
        assertEquals(4.52, r.descontoMinimo, 0.01)
        assertEquals(4.79, r.economiaNoPix, 0.01)
    }

    @Test fun semRendimentoParceladoValeOPreco() =
        assertEquals(1000.0, pixOuParcelado(1000.0, 0.0, 12, 0.0).valorHoje, 0.001)

    @Test fun leNumeroBrasileiro() {
        assertEquals(1299.9, numeroBr("1.299,90")!!, 1e-9)
        assertEquals(0.85, numeroBr("0,85")!!, 1e-9)
        assertEquals(1000.0, numeroBr("1000")!!, 1e-9)
        assertNull(numeroBr("abc"))
    }
}
