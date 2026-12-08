package dev.grana

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Apps de banco cujas notificações são gravadas inteiras. Se um pacote estiver errado
// ou faltando, ele aparece na tela como "ignorado com R$": é só copiar o nome para cá.
val BANCOS = mapOf(
    "com.nu.production" to "Nubank",
    "com.itau" to "Itaú",
    "com.itau.pers" to "Itaú Personnalité",
    "com.bradesco" to "Bradesco",
    "br.com.bb.android" to "Banco do Brasil",
    "br.com.gabba.Caixa" to "Caixa",
    "com.santander.app" to "Santander",
    "br.com.intermedium" to "Inter",
    "com.c6bank.app" to "C6",
    "com.picpay" to "PicPay",
    "com.mercadopago.wallet" to "Mercado Pago",
    "br.com.neon" to "Neon",
    "br.com.xp.carteira" to "XP",
    "br.com.rico.mobile" to "Rico",
    "us.avenue" to "Avenue",
    "com.binance.dev" to "Binance",
    CARTEIRA to "Google Wallet",
)

enum class Decisao { GRAVAR, SO_PACOTE, IGNORAR }

/** Banco conhecido: grava tudo. Outro app falando de dinheiro: guarda só o nome do pacote, nunca o texto. */
fun decidir(pacote: String, texto: String): Decisao = when {
    pacote in BANCOS -> Decisao.GRAVAR
    "R$" in texto -> Decisao.SO_PACOTE
    else -> Decisao.IGNORAR
}

fun arquivoLog(dir: File) = File(dir, "notificacoes.jsonl")

/** Notificações de banco (mais recente primeiro) e, dos outros apps que falaram de R$, só quantas vezes. */
class Lido(val registros: List<Registro>, val ignorados: Map<String, Int>)

fun lerColetor(dir: File): Lido {
    val linhas = arquivoLog(dir).takeIf { it.exists() }?.readLines().orEmpty()
        .mapNotNull { runCatching { JSONObject(it) }.getOrNull() }
    val (ignorados, gravados) = linhas.partition { it.optBoolean("ignorado") }
    // O coletor regrava as notificações abertas quando reinicia: distinct() tira as repetidas.
    val registros = gravados.filterNot { it.optBoolean("resumoDeGrupo") }.map(::registro).distinct().asReversed()
    return Lido(registros, ignorados.groupingBy { it.getString("pacote") }.eachCount())
}

private fun registro(j: JSONObject) = Registro(
    j.getString("pacote"), j.getLong("quando"), j.optString("titulo"),
    j.optString("textoGrande").ifEmpty { j.optString("texto") },
)

class Coletor : NotificationListenerService() {
    // A mesma notificação chega de novo a cada atualização; só grava quando o texto muda.
    // ponytail: cresce sem limite enquanto o serviço vive, trocar por LRU se virar problema.
    private val ultimoTexto = HashMap<String, String>()

    override fun onListenerConnected() {
        activeNotifications?.forEach { onNotificationPosted(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // O serviço fica sempre vivo, então é ele quem lembra do começo do mês (alarme o HyperOS costuma matar).
        runCatching { lembreteDoMes(this) }
        if (sbn.packageName == packageName) return
        val e = sbn.notification.extras
        val campos = linkedMapOf(
            "titulo" to e.getCharSequence(Notification.EXTRA_TITLE),
            "texto" to e.getCharSequence(Notification.EXTRA_TEXT),
            "textoGrande" to e.getCharSequence(Notification.EXTRA_BIG_TEXT),
            "subtexto" to e.getCharSequence(Notification.EXTRA_SUB_TEXT),
        ).mapValues { it.value?.toString() }
        val linhas = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }
        val tudo = (campos.values + linhas.orEmpty()).filterNotNull().joinToString("\n")

        val decisao = decidir(sbn.packageName, tudo)
        if (decisao == Decisao.IGNORAR) return
        if (ultimoTexto.put(sbn.key, tudo) == tudo) return

        val json = JSONObject().put("pacote", sbn.packageName).put("quando", sbn.postTime)
        if (decisao == Decisao.GRAVAR) {
            campos.forEach { (k, v) -> if (v != null) json.put(k, v) }
            linhas?.let { json.put("linhas", JSONArray(it)) }
            json.put("categoria", sbn.notification.category)
            json.put("resumoDeGrupo", (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0)
        } else {
            json.put("ignorado", true)
        }
        synchronized(Coletor::class.java) { arquivoLog(filesDir).appendText("$json\n") }
        if (decisao == Decisao.GRAVAR) runCatching {
            conferirOrcamento(this, registro(json))
            atualizarPainel(this)
        }
    }
}
