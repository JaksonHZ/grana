package dev.grana

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("grana", Context.MODE_PRIVATE)

/** Alocação alvo do rebalanceamento: classe da B3 → %. */
fun lerAlvos(p: SharedPreferences): Map<String, Double> =
    p.all.filterKeys { it.startsWith("alvo.") }.mapNotNull { (k, v) -> (v as? Float)?.let { k.removePrefix("alvo.") to it.toDouble() } }.toMap()

fun gravarAlvo(p: SharedPreferences, classe: String, pct: Double?) =
    p.edit().apply { if (pct == null || pct <= 0) remove("alvo.$classe") else putFloat("alvo.$classe", pct.toFloat()) }.apply()

private const val CANAL = "lembretes"

/** Na tela bloqueada aparece só "Grana": valores ficam para quando o celular está desbloqueado. */
fun notificar(ctx: Context, id: Int, titulo: String, texto: String, tela: Tela) {
    if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val nm = ctx.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(CANAL, "Lembretes e orçamento", NotificationManager.IMPORTANCE_DEFAULT))
    val abrir = PendingIntent.getActivity(
        ctx, id,
        Intent(ctx, MainActivity::class.java).putExtra("tela", tela.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val publica = Notification.Builder(ctx, CANAL).setSmallIcon(R.drawable.ic_notificacao).setContentTitle("Grana")
        .setContentText("Toque para ver no app").build()
    nm.notify(
        id,
        Notification.Builder(ctx, CANAL).setSmallIcon(R.drawable.ic_notificacao).setColor(0xFF0F5C45.toInt())
            .setContentTitle(titulo).setContentText(texto).setStyle(Notification.BigTextStyle().bigText(texto))
            .setContentIntent(abrir).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publica).build(),
    )
}

/** Uma vez por mês, a partir das 9h do dia 1: o resumo do mês que passou e o lembrete de importar a B3. */
fun lembreteDoMes(ctx: Context, agora: LocalDateTime = LocalDateTime.now()) {
    val p = prefs(ctx)
    val mes = YearMonth.from(agora)
    val ultimo = p.getString("lembrete", null)
    if (ultimo == mes.toString() || agora.hour < 9) return
    p.edit().putString("lembrete", mes.toString()).apply()
    if (ultimo == null) return // primeira vez: começa a lembrar no mês que vem

    val passado = mes.minusMonths(1)
    val ms = movimentos(lerColetor(ctx.filesDir).registros)
    fun gasto(m: YearMonth) = ms.filter { it.direcao == Direcao.SAIDA && YearMonth.from(diaDoMovimento(it)) == m }.sumOf { it.valor }
    val nome = DateTimeFormatter.ofPattern("MMMM", BR).format(passado)
    val g = gasto(passado)
    val antes = gasto(passado.minusMonths(1))
    val texto = buildString {
        if (g > 0) {
            append("Você gastou ${brl(g)} em $nome")
            if (antes > 0) append(if (g <= antes) ", ${brl(antes - g)} a menos que no mês anterior" else ", ${brl(g - antes)} a mais que no mês anterior")
            append(". ")
        }
        append("Já dá para importar a posição e a movimentação de $nome da B3.")
    }
    notificar(ctx, 1, "Resumo de $nome", texto, Tela.INVEST)
}

/** Avisa uma vez por mês e categoria, na compra que passa do limite. */
fun conferirOrcamento(ctx: Context, novo: Registro) {
    val m = interpretar(novo)?.takeIf { it.direcao == Direcao.SAIDA } ?: return
    val p = prefs(ctx)
    val cats = lerCategorias(p)
    val cat = cats.de(m)
    val limite = lerOrcamentos(p)[cat] ?: return
    val mes = YearMonth.from(diaDoMovimento(m))
    val chave = "alerta.$mes.${cat.name}"
    if (p.getBoolean(chave, false)) return
    val gasto = gastosPorCategoria(movimentos(lerColetor(ctx.filesDir).registros), cats, mes)[cat] ?: 0.0
    if (gasto <= limite) return
    p.edit().putBoolean(chave, true).apply()
    notificar(
        ctx, 100 + cat.ordinal, "Passou do limite de ${cat.nome}",
        "Você já gastou ${brl(gasto)} em ${cat.nome} este mês; o limite é ${brl(limite)}.", Tela.ORCAMENTO,
    )
}
