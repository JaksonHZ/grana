package dev.grana

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    // Muda a cada volta ao app, para reler as notificações que chegaram nesse meio tempo.
    private var versao by mutableIntStateOf(0)
    private var taxas by mutableStateOf<Taxas?>(null)
    private var baixando by mutableStateOf(false)
    private var erroTaxas by mutableStateOf<String?>(null)
    private var avisoImportacao by mutableStateOf<String?>(null)
    private var cotando by mutableStateOf(false)
    private var bloqueado by mutableStateOf(false)
    private var pedindoDigital = false
    private var saiuEm = 0L
    private lateinit var prefs: SharedPreferences
    private val escolherPlanilhas = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) importar(uris)
    }
    private val pedirNotificacoes = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        prefs = prefs(this)
        taxas = lerTaxas(prefs)
        bloqueado = prefs.getBoolean("biometria", false)
        // Uma vez só: sem a permissão, o lembrete do mês e o aviso de orçamento ficam calados.
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("pediuNotificacoes", false)) {
            prefs.edit().putBoolean("pediuNotificacoes", true).apply()
            pedirNotificacoes.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // `adb shell am start -n dev.grana/.MainActivity --es tela pix` abre direto numa tela.
        val inicial = Tela.entries.find { it.name.equals(intent.getStringExtra("tela"), ignoreCase = true) } ?: Tela.INICIO

        setContent {
            var tela by rememberSaveable { mutableStateOf(inicial) }
            var ativo by rememberSaveable { mutableStateOf("") }
            var movimento by rememberSaveable { mutableStateOf("") }
            var veioDe by rememberSaveable { mutableStateOf(Tela.INICIO) }
            // Relida a cada volta: o olho do widget muda a mesma preferência.
            var oculto by remember(versao) { mutableStateOf(prefs.getBoolean("oculto", false)) }
            val dados = remember(versao) { lerDados() }
            val voltar = {
                tela = when (tela) {
                    Tela.ATIVO -> Tela.INVEST
                    Tela.MOVIMENTO -> veioDe
                    else -> Tela.INICIO
                }
            }
            val abrirMovimento = { m: Movimento -> movimento = chave(m); veioDe = tela; tela = Tela.MOVIMENTO }
            fun mudou() { versao++ }
            BackHandler(tela != Tela.INICIO, voltar)
            // Só busca cotação quando a carteira está na tela: fora dela, o app não fala com o Yahoo.
            LaunchedEffect(tela, dados.posicoes.lastOrNull()) { if (tela == Tela.INVEST) atualizarCotacoes(dados) }

            val view = LocalView.current
            SideEffect { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = tela != Tela.INICIO }

            if (bloqueado) {
                Bloqueio(::pedirDigital)
                return@setContent
            }
            when (tela) {
                Tela.INICIO -> Inicio(dados, oculto, {
                    oculto = !oculto
                    prefs.edit().putBoolean("oculto", oculto).apply()
                }, abrirMovimento) { tela = it }
                Tela.EXTRATO -> Extrato(dados, oculto, abrirMovimento, voltar)
                Tela.MOVIMENTO -> dados.movimentos.find { chave(it) == movimento }?.let { m ->
                    TelaMovimento(m, dados.categorias.de(m), oculto, { c -> gravarCategorias(prefs, dados.categorias.com(m, c)); mudou() }, voltar)
                } ?: LaunchedEffect(Unit) { tela = veioDe }
                Tela.ORCAMENTO -> Orcamento(dados, oculto, { c, v -> gravarOrcamento(prefs, c, v); mudou() }, abrirMovimento, voltar)
                Tela.CARTAO -> TelaCartao(dados, oculto, { prefs.edit().putFloat("renda", (it ?: 0.0).toFloat()).apply(); mudou() }, abrirMovimento, voltar)
                Tela.ASSINATURAS -> TelaAssinaturas(dados, oculto, voltar)
                Tela.PIX -> PixOuParcelar(taxas, voltar)
                Tela.INVEST -> Investimentos(
                    dados, taxas, baixando, erroTaxas, oculto, cotando, avisoImportacao,
                    importar = { escolherPlanilhas.launch(arrayOf(XLSX, "application/vnd.ms-excel", "application/octet-stream")) },
                    atualizar = ::atualizarTaxas,
                    abrirAtivo = { ativo = it; tela = Tela.ATIVO },
                    mudarAlvo = { c, v -> gravarAlvo(prefs, c, v); mudou() },
                    voltar = voltar,
                )
                Tela.ATIVO -> TelaAtivo(ativo, dados, oculto, voltar)
                Tela.COLETOR -> TelaColetor(dados, voltar, ::ligarDigital) {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Volta depois de mais de 1 minuto fora: pede a digital de novo.
        if (prefs.getBoolean("biometria", false) && saiuEm > 0 && System.currentTimeMillis() - saiuEm > 60_000) bloqueado = true
    }

    override fun onStop() {
        super.onStop()
        saiuEm = System.currentTimeMillis()
        runCatching { atualizarPainel(this) }
    }

    override fun onResume() {
        super.onResume()
        if (bloqueado) pedirDigital()
        versao++
        val t = taxas
        if (t == null || System.currentTimeMillis() - t.baixadoEm > 6 * 3600_000) atualizarTaxas()
    }

    private fun atualizarTaxas() {
        if (baixando) return
        baixando = true
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { runCatching { BancoCentral.baixar() } }
                .onSuccess { taxas = it; erroTaxas = null; gravarTaxas(prefs, it) }
                .onFailure { erroTaxas = "Sem conexão com o Banco Central agora."; Log.w("Grana", "falha ao baixar as taxas", it) }
            baixando = false
        }
    }

    private fun atualizarCotacoes(d: Dados) {
        val codigos = cotaveis(d.posicoes.lastOrNull()).takeIf { it.isNotEmpty() }?.plus(IBOV).orEmpty()
        val pasta = pastaCotacoes(filesDir)
        if (cotando || codigos.isEmpty() || !cotacoesVelhas(pasta, codigos)) return
        cotando = true
        lifecycleScope.launch {
            val falhas = withContext(Dispatchers.IO) {
                runCatching { baixarCdi(filesDir) }.onFailure { Log.w("Grana", "falha ao baixar o CDI diário", it) }
                baixarCotacoes(pasta, codigos)
            }
            if (falhas.isNotEmpty()) Log.w("Grana", "sem cotação para ${falhas.size} de ${codigos.size} códigos")
            cotando = false
            versao++
        }
    }

    private fun pedirDigital() {
        if (pedindoDigital) return
        pedindoDigital = true
        autenticar(this, "Desbloquear o Grana", { bloqueado = false; pedindoDigital = false }) { pedindoDigital = false }
    }

    /** Liga só depois de uma autenticação que deu certo, para ninguém se trancar fora do app. */
    private fun ligarDigital(ligar: Boolean) {
        if (!ligar) {
            prefs.edit().putBoolean("biometria", false).apply()
            versao++
            return
        }
        autenticar(this, "Confirmar a digital", { prefs.edit().putBoolean("biometria", true).apply(); versao++ }) {}
    }

    /** Posição e Movimentação podem vir juntas: cada arquivo é reconhecido pelas colunas. */
    private fun importar(uris: List<Uri>) {
        avisoImportacao = "Lendo ${if (uris.size == 1) "o arquivo" else "os arquivos"}…"
        lifecycleScope.launch {
            avisoImportacao = withContext(Dispatchers.IO) { uris.joinToString("\n") { importar(it) } }
            versao++
        }
    }

    private fun importar(uri: Uri): String = runCatching {
        val nome = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        val abas = contentResolver.openInputStream(uri)!!.use { lerXlsx(it.readBytes()) }
        val dia = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val lancamentos = movimentacaoB3(abas)
        if (lancamentos != null) {
            gravarLancamentos(filesDir, lancamentos)
            return@runCatching if (lancamentos.isEmpty()) "A movimentação veio vazia." else
                "Importei ${lancamentos.size} lançamentos da movimentação, de ${dia.format(lancamentos.minOf { it.data })} " +
                    "a ${dia.format(lancamentos.maxOf { it.data })}."
        }
        val leitura = ativosB3(abas)
        // Só nomes de abas e colunas, sem valores: dá para mandar para quem for ajustar o importador.
        Log.i("Grana", "colunas da B3: " + leitura.cabecalhos.entries.joinToString(" | ") { (aba, c) -> "$aba: ${c.filter { it.isNotBlank() }}" })
        if (leitura.ativos.isEmpty()) {
            "Não reconheci ${nome ?: "esse arquivo"}. Abas e colunas encontradas: " + leitura.cabecalhos.entries.joinToString(" | ") { (aba, c) ->
                "$aba: ${c.filter { it.isNotBlank() }.joinToString(", ")}"
            }
        } else {
            val p = Posicao(dataDoArquivo(nome) ?: LocalDate.now(), leitura.ativos)
            gravarPosicao(filesDir, p)
            "Importei ${p.ativos.size} ativos da posição de ${dia.format(p.data)}."
        }
    }.getOrElse { "Não consegui ler esse arquivo: ${it.message}" }

    private var cotacoesLidas = emptyMap<String, Cotacao>()
    private var cotacoesDe = -1L

    /** As cotações só mudam quando o download grava; o resto da tela relê a cada tecla dos campos de ajuste. */
    private fun cotacoes(): Map<String, Cotacao> {
        val pasta = pastaCotacoes(filesDir)
        val marca = pasta.listFiles().orEmpty().sumOf { it.lastModified() }
        if (marca != cotacoesDe) {
            cotacoesLidas = lerCotacoes(pasta)
            cotacoesDe = marca
        }
        return cotacoesLidas
    }

    // ponytail: relê os arquivos inteiros na thread principal; trocar por banco local quando passarem de alguns MB.
    private fun lerDados(): Dados {
        val acesso = getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(this, Coletor::class.java))
        val lido = lerColetor(filesDir)
        return Dados(
            acesso, lido.registros, movimentos(lido.registros), lido.ignorados,
            lerPosicoes(filesDir), lerLancamentos(filesDir), cotacoes(),
            lerCategorias(prefs), lerOrcamentos(prefs), prefs.getFloat("renda", 0f).toDouble(), lerAlvos(prefs), lerCdi(filesDir),
            prefs.getBoolean("biometria", false),
        )
    }
}

private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
