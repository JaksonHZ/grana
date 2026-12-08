package dev.grana

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private const val OLHO = "dev.grana.OLHO"

/** Widget da tela inicial: gastos do mês e patrimônio, com o mesmo olho do app. */
class Painel : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = atualizarPainel(ctx)

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != OLHO) return super.onReceive(ctx, intent)
        val p = prefs(ctx)
        p.edit().putBoolean("oculto", !p.getBoolean("oculto", false)).apply()
        atualizarPainel(ctx)
    }
}

fun atualizarPainel(ctx: Context) {
    val mgr = AppWidgetManager.getInstance(ctx)
    val ids = mgr.getAppWidgetIds(ComponentName(ctx, Painel::class.java))
    if (ids.isEmpty()) return
    val oculto = prefs(ctx).getBoolean("oculto", false)
    val mes = YearMonth.now()
    val gasto = movimentos(lerColetor(ctx.filesDir).registros)
        .filter { it.direcao == Direcao.SAIDA && YearMonth.from(diaDoMovimento(it)) == mes }.sumOf { it.valor }
    val patrimonio = lerPosicoes(ctx.filesDir).lastOrNull()?.let { p -> itens(p, lerCotacoes(pastaCotacoes(ctx.filesDir))).sumOf { it.valor } }
    fun reais(v: Double) = if (oculto) "R$ ••••" else brl(v)

    val v = RemoteViews(ctx.packageName, R.layout.painel)
    v.setTextViewText(R.id.rotulo_gasto, "Gastos de ${DateTimeFormatter.ofPattern("MMMM", BR).format(mes)}")
    v.setTextViewText(R.id.gasto, reais(gasto))
    v.setTextViewText(R.id.patrimonio, patrimonio?.let(::reais) ?: "Importe a posição da B3")
    v.setImageViewResource(R.id.olho, if (oculto) R.drawable.ic_olho_fechado else R.drawable.ic_olho)
    v.setContentDescription(R.id.olho, if (oculto) "Mostrar valores" else "Esconder valores")
    v.setOnClickPendingIntent(
        R.id.olho, PendingIntent.getBroadcast(ctx, 0, Intent(ctx, Painel::class.java).setAction(OLHO), PendingIntent.FLAG_IMMUTABLE),
    )
    v.setOnClickPendingIntent(
        R.id.painel, PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
    )
    mgr.updateAppWidget(ids, v)
}
