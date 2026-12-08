package dev.grana

import org.junit.Assert.assertEquals
import org.junit.Test

class DecidirTest {
    @Test fun bancoConhecidoGravaTudo() =
        assertEquals(Decisao.GRAVAR, decidir("com.nu.production", "Compra aprovada"))

    @Test fun outroAppComDinheiroGuardaSoPacote() =
        assertEquals(Decisao.SO_PACOTE, decidir("com.whatsapp", "me passa R$ 20"))

    @Test fun outroAppSemDinheiroIgnora() =
        assertEquals(Decisao.IGNORAR, decidir("com.whatsapp", "bom dia"))
}
