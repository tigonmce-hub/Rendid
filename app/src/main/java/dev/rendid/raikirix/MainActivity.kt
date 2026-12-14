package dev.rendid.raikirix

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.provider.Settings
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.widget.*
import rikka.shizuku.Shizuku
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("rendid", MODE_PRIVATE) }
    private val bg = Color.rgb(8, 12, 24)
    private val panel = Color.rgb(18, 25, 43)
    private val panel2 = Color.rgb(27, 37, 61)
    private val cyan = Color.rgb(60, 215, 235)
    private val purple = Color.rgb(157, 112, 255)
    private var selectedPackage = ""
    private var selectedLabel = "Nenhum jogo selecionado"
    @Volatile private var userService: IAngleService? = null
    private var userServiceLatch: CountDownLatch? = null
    private var serviceBinding = false
    private val userServiceLock = Object()
    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(this, AngleUserService::class.java))
            .tag("rendid-shell-service").processNameSuffix("rendid_shell").version(5).daemon(true)
    }
    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            synchronized(userServiceLock) {
                userService = binder?.let { IAngleService.Stub.asInterface(it) }
                serviceBinding = false
                userServiceLatch?.countDown()
            }
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(userServiceLock) {
                userService = null
                serviceBinding = false
                userServiceLatch?.countDown()
            }
        }
    }

    private data class Opt(val id: String, val name: String, val detail: String, val perGame: Boolean = false)
    private val opts = listOf(
        Opt("anim_half", "Animações Leves", "Define as três escalas de animação do Android em 0,5x."),
        Opt("anim_zero", "Zero Animação", "Desativa as três escalas de animação do Android."),
        Opt("blur", "Sem Desfoque", "Ativa a preferência Android para desabilitar blur, se a ROM respeitar a chave."),
        Opt("haptic", "Sem Vibração", "Desativa o feedback tátil do sistema."),
        Opt("sounds", "Sem Sons do Sistema", "Desativa os sons de toque e interface."),
        Opt("rotation", "Rotação Travada", "Desliga a rotação automática mantendo a orientação atual."),
        Opt("dns", "DNS Rápido", "Configura DNS privado global Cloudflare: one.one.one.one."),
        Opt("dns_family", "DNS Sem Anúncios", "Configura DNS privado global Cloudflare Family."),
        Opt("gps", "GPS Off no Jogo", "Bloqueia localização aproximada e precisa somente para o jogo escolhido.", true),
        Opt("background", "Apps de Fundo Restritos", "Restringe execução em segundo plano somente para o pacote escolhido.", true)
    )

    private val categories = linkedMapOf(
        "GPU" to listOf("Clock Sustentado", "Guarda Térmica", "Bloquear Economia", "Limpar Memória"),
        "TELA E RENDERIZAÇÃO" to listOf("Hz Máximo", "Sem Desfoque", "Animações Leves", "Interface Vulkan", "Papelão Extremo"),
        "CPU" to listOf("Pausar Backup", "Bloqueio de Alarmes", "Pausar Compilação", "Bloqueio de Despertar", "Pausar Loja"),
        "ÁUDIO" to listOf("Passos Altos", "Graves Fortes", "Agudos Cristalinos", "Clareza de Voz", "Volume Extra (+6 dB)", "Limitador", "Compressão", "Som 3D no Fone", "Graves Limpos", "Volume Automático", "Sem Sons do Sistema", "Exclusividade de Áudio"),
        "REDE" to listOf("Sem Teste de Conexão", "TCP Turbo", "Travar no Wi-Fi", "Sem Troca de Rede", "Internet pro Jogo", "Economia Só pro Jogo", "Pausar Nuvem", "Bluetooth Off no Jogo", "NFC Off no Jogo", "DNS Rápido", "DNS Sem Anúncios", "Dados em Repouso no Wi-Fi", "Sem Atualização Automática", "Sem Wi-Fi Automático", "Sem Busca em Segundo Plano"),
        "VISUAL" to listOf("Cores Vivas", "Nível de Cor", "Anti-Serrilhado 4x", "ANGLE Renderer", "Modo HD", "Cores Reais", "Hz Sem Queda", "Gráficos Limpos", "Cores em Faixas", "Bordas Serrilhadas", "Menos Travadinhas"),
        "TOQUE E CONTROLES" to listOf("Toque Rápido", "Toque Duplo Rápido", "Bordas Livres", "Navegação Fixa", "Rotação Travada", "Sem Vibração", "Mira DPI", "Zero Animação", "Velocidade do Ponteiro"),
        "SISTEMA" to listOf("Congelar Sistema da Marca", "GPS Off no Jogo", "Sem Sobreposições", "Sem Ok Google no Jogo", "Sem Realce de Vídeo da Marca", "Apps de Fundo Restritos", "Jogo Offline (IA)", "Sensores Só pro Jogo", "Sem Freio Térmico no Jogo", "Armazenamento Rápido", "Limpar Cache Geral", "Otimização Noturna")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedPackage = prefs.getString("selected_game", "") ?: ""
        selectedLabel = prefs.getString("selected_game_label", "Nenhum jogo selecionado") ?: "Nenhum jogo selecionado"
        window.statusBarColor = bg
        window.navigationBarColor = bg
        Shizuku.addRequestPermissionResultListener { _, _ -> render() }
        render()
    }

    private fun profilePrefKey() = if (selectedPackage.isBlank()) "profile_default" else "profile_" + selectedPackage

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
    private fun shape(c: Int, r: Int = 18) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = shape(panel)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
    }
    private fun button(s: String, color: Int = panel2, action: () -> Unit) = TextView(this).apply {
        text = s; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setPadding(dp(14), dp(13), dp(14), dp(13)); background = shape(color, 14); isClickable = true
        setOnClickListener { action() }
    }
    private fun gap(v: LinearLayout, h: Int = 9) { v.addView(View(this), LinearLayout.LayoutParams(1, dp(h))) }
    private fun ready() = try { Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED } catch (_: Exception) { false }

    private var pageSectionId: String? = null
    private var pageItemIndex: Int = -1

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.addView(root)
        setContentView(scroll)
        root.alpha = 0f
        root.translationY = dp(12).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(280).start()

        if (!prefs.getBoolean("onboarding_complete", false)) {
            renderWelcome(root)
        } else if (pageItemIndex >= 0 && pageSectionId != null) {
            renderItemPage(root)
        } else if (pageSectionId != null) {
            renderSectionPage(root)
        } else {
            renderHome(root)
        }
    }

    private fun renderWelcome(root: LinearLayout) {
        root.addView(text("RENDID", 34f, Color.WHITE, true))
        root.addView(text("ANDROID PERFORMANCE CENTER", 10f, cyan, true))
        gap(root, 18)
        val hero = card()
        hero.addView(text("BEM-VINDO AO RENDID", 22f, Color.WHITE, true))
        gap(hero, 6)
        hero.addView(text("Uma central de desempenho organizada por módulos. Cada pasta do pacote original terá sua própria área, explicação, tutorial e arquivos separados.", 13f, Color.LTGRAY))
        gap(hero, 16)
        hero.addView(text("PASSO 1 • INICIE O SHIZUKU", 12f, cyan, true))
        hero.addView(text(if (Shizuku.pingBinder()) "Shizuku está em execução." else "Abra o Shizuku e inicie o serviço por depuração sem fio ou ADB.", 11f, Color.LTGRAY))
        gap(hero, 8)
        hero.addView(button("ABRIR SHIZUKU", purple) {
            val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (launch != null) startActivity(launch) else Toast.makeText(this, "Instale o Shizuku oficial primeiro.", Toast.LENGTH_LONG).show()
        })
        gap(hero, 14)
        hero.addView(text("PASSO 2 • AUTORIZE O RENDID", 12f, cyan, true))
        hero.addView(text(if (ready()) "Permissão concedida." else "Com o Shizuku iniciado, toque no botão para conceder acesso.", 11f, Color.LTGRAY))
        gap(hero, 8)
        hero.addView(button("SOLICITAR PERMISSÃO SHIZUKU", panel2) {
            if (Shizuku.pingBinder()) {
                try { Shizuku.requestPermission(1) } catch (e: Exception) {
                    Toast.makeText(this, e.message ?: "Falha ao solicitar permissão.", Toast.LENGTH_LONG).show()
                }
            } else Toast.makeText(this, "Inicie o Shizuku primeiro.", Toast.LENGTH_LONG).show()
        })
        gap(hero, 14)
        hero.addView(text("PASSO 3 • IDENTIFIQUE O DISPOSITIVO", 12f, cyan, true))
        val d = DeviceDiagnostics.collect(this)
        hero.addView(text(d.manufacturer + " " + d.model + " • " + d.soc + "\nAndroid " + d.android + " • RAM " + d.ramGb + "\nGPU: " + d.glRenderer, 11f, Color.LTGRAY))
        gap(hero, 16)
        hero.addView(button("ENTRAR NA CENTRAL RENDID", purple) {
            prefs.edit().putBoolean("onboarding_complete", true).apply()
            render()
        })
        root.addView(hero)
        val safety = card()
        safety.addView(text("SEM ROOT • SEM PROMESSAS FALSAS", 12f, cyan, true))
        safety.addView(text("O app identifica o que o dispositivo suporta. Não promete overclock, FPS desbloqueado ou remoção de proteção térmica. Ajustes não compatíveis ficam bloqueados.", 11f, Color.LTGRAY))
        root.addView(safety)
    }

    private fun renderHome(root: LinearLayout) {
        root.addView(text("RENDID", 30f, Color.WHITE, true))
        root.addView(text("PERFORMANCE CENTER  /  MÓDULOS", 10f, cyan, true))
        gap(root, 12)

        val status = card()
        status.addView(text(if (ready()) "● SHIZUKU CONECTADO" else "● SHIZUKU NÃO AUTORIZADO", 13f, if (ready()) cyan else Color.YELLOW, true))
        status.addView(text("Conexão: " + (if (Shizuku.pingBinder()) "serviço detectado" else "serviço não detectado") + "\nJogo selecionado: " + selectedLabel, 11f, Color.LTGRAY))
        gap(status, 8)
        status.addView(button(if (ready()) "ATUALIZAR CONEXÃO" else "CONECTAR / AUTORIZAR", purple) {
            if (!Shizuku.pingBinder()) {
                val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                if (launch != null) startActivity(launch) else Toast.makeText(this, "Instale e inicie o Shizuku.", Toast.LENGTH_LONG).show()
            } else if (!ready()) {
                try { Shizuku.requestPermission(1) } catch (e: Exception) { Toast.makeText(this, e.message ?: "Erro", Toast.LENGTH_LONG).show() }
            } else Toast.makeText(this, "Shizuku autorizado.", Toast.LENGTH_SHORT).show()
        })
        root.addView(status)

        val game = card()
        game.addView(text("JOGO ALVO", 12f, cyan, true))
        game.addView(text(selectedLabel, 18f, Color.WHITE, true))
        game.addView(text(if (selectedPackage.isBlank()) "Escolha um aplicativo para liberar funções por jogo." else selectedPackage, 10f, Color.LTGRAY))
        gap(game, 8)
        game.addView(button("ESCOLHER JOGO / APLICATIVO", panel2) { chooseGame() })
        if (selectedPackage.isNotBlank()) {
            gap(game, 6)
            game.addView(button("ABRIR JOGO", panel2) { launchSelected() })
        }
        root.addView(game)

        val device = DeviceDiagnostics.collect(this)
        val diagnostic = card()
        diagnostic.addView(text("DIAGNÓSTICO DO DISPOSITIVO", 13f, cyan, true))
        diagnostic.addView(text(device.manufacturer + " " + device.model + "  •  " + device.soc, 14f, Color.WHITE, true))
        diagnostic.addView(text("Android " + device.android + " (API " + device.sdk + ") • RAM " + device.ramGb + "\nGPU: " + device.glRenderer + "\n" + device.glVersion + "\n" + device.vulkan + "\nTela: " + device.maxHz + " • Térmica: " + device.thermal, 11f, Color.LTGRAY))
        gap(diagnostic, 8)
        diagnostic.addView(button("EXECUTAR TESTE DE COMPATIBILIDADE", panel2) { runHardwareTests() })
        root.addView(diagnostic)

        val quick = card()
        quick.addView(text("ATALHOS DO DISPOSITIVO", 13f, cyan, true))
        quick.addView(text("Ações verificáveis que não dependem de scripts importados.", 10f, Color.LTGRAY))
        gap(quick, 7)
        quick.addView(button("GAME MODE • PERFORMANCE", purple) { setGameMode("performance") })
        gap(quick, 5)
        quick.addView(button("GAME MODE • PADRÃO / RESTAURAR", panel2) { setGameMode("standard") })
        gap(quick, 5)
        quick.addView(button("PAPELÃO EXTREMO • DOWNSCALE SUPORTADO", panel2) { setPaperMode(true) })
        gap(quick, 5)
        quick.addView(button("RESTAURAR DOWNSCALE", panel2) { setPaperMode(false) })
        gap(quick, 5)
        quick.addView(button("ANGLE PARA O JOGO SELECIONADO", panel2) {
            setAngle(!prefs.getBoolean("angle_" + selectedPackage, false))
        })
        gap(quick, 5)
        quick.addView(button("SOLICITAR TAXA MÁXIMA DA TELA", panel2) { setMaxHz(true) })
        gap(quick, 5)
        quick.addView(button("RESTAURAR TAXA DA TELA", panel2) { setMaxHz(false) })
        root.addView(quick)

        val heading = card()
        heading.addView(text("BIBLIOTECA DE OTIMIZAÇÃO", 17f, Color.WHITE, true))
        heading.addView(text("Cada pasta abaixo abre uma página própria. Dentro dela ficam as subpastas, arquivos, explicação e tutorial de uso.", 11f, Color.LTGRAY))
        gap(heading, 6)
        heading.addView(text("276 arquivos catalogados • 78 scripts • 67 documentos • 41 APKs • 8 bibliotecas nativas • imagens, vídeos e configurações", 10f, cyan, true))
        root.addView(heading)

        val sections = loadSections()
        for (index in 0 until sections.length()) {
            val section = sections.getJSONObject(index)
            val tile = card()
            val title = section.optString("title", "Módulo")
            tile.addView(text(title.uppercase(), 13f, Color.WHITE, true))
            tile.addView(text(section.optString("description", "Módulo da pasta original."), 10f, Color.LTGRAY))
            gap(tile, 7)
            val count = section.optInt("count", section.optJSONArray("items")?.length() ?: 0)
            tile.addView(text(count.toString() + " itens • " + section.optString("status", "revisão de compatibilidade"), 10f, cyan, true))
            gap(tile, 7)
            tile.addView(button("ABRIR MÓDULO  →", if (index % 3 == 0) purple else panel2) {
                pageSectionId = section.optString("id")
                pageItemIndex = -1
                render()
            })
            root.addView(tile)
            animateIn(tile, index)
        }

        val footer = card()
        footer.addView(text("RESTAURAÇÃO E SEGURANÇA", 13f, cyan, true))
        footer.addView(text("As opções antigas genéricas não aparecem mais aqui. A biblioteca importada é referência; cada comando só poderá virar ação depois de auditoria, compatibilidade, backup e confirmação do resultado.", 11f, Color.LTGRAY))
        gap(footer, 7)
        footer.addView(button("RESTAURAR AJUSTES SUPORTADOS", Color.rgb(110, 45, 55)) { confirmRestore() })
        root.addView(footer)
    }

    private fun renderSectionPage(root: LinearLayout) {
        val section = findSection(pageSectionId ?: "") ?: run { pageSectionId = null; render(); return }
        root.addView(button("← VOLTAR À CENTRAL", panel2) { pageSectionId = null; pageItemIndex = -1; render() })
        gap(root, 10)
        root.addView(text(section.optString("title", "Módulo"), 25f, Color.WHITE, true))
        root.addView(text("MÓDULO INDIVIDUAL • PASTA ORIGINAL", 10f, cyan, true))
        gap(root, 10)

        val overview = card()
        overview.addView(text("O QUE ESTA PASTA FAZ", 13f, cyan, true))
        overview.addView(text(section.optString("description", "Conteúdo importado da pasta original."), 12f, Color.LTGRAY))
        gap(overview, 10)
        overview.addView(text("TUTORIAL DE USO", 13f, cyan, true))
        overview.addView(text(section.optString("tutorial", "Leia os arquivos e confira os requisitos antes de aplicar qualquer ajuste."), 11f, Color.LTGRAY))
        gap(overview, 10)
        overview.addView(text("COMPATIBILIDADE", 12f, Color.YELLOW, true))
        overview.addView(text(section.optString("compatibility", "A compatibilidade depende de fabricante, modelo, versão Android, kernel e permissões. Itens não verificados não serão executados."), 11f, Color.LTGRAY))
        root.addView(overview)

        val folders = section.optJSONArray("folders")
        if (folders != null && folders.length() > 0) {
            root.addView(text("SUBPASTAS DESTE MÓDULO", 14f, Color.WHITE, true))
            for (i in 0 until folders.length()) {
                val folder = folders.getJSONObject(i)
                val sub = card()
                sub.addView(text(folder.optString("name", "Subpasta"), 13f, Color.WHITE, true))
                sub.addView(text(folder.optString("description", "Submódulo da pasta original."), 10f, Color.LTGRAY))
                gap(sub, 6)
                sub.addView(button("ABRIR SUBPASTA  →", panel2) {
                    showSubfolderDialog(folder, section)
                })
                root.addView(sub)
                animateIn(sub, i)
            }
        }

        val items = section.optJSONArray("items")
        if (items != null && items.length() > 0) {
            root.addView(text("ARQUIVOS E OPÇÕES DESTA PASTA", 14f, Color.WHITE, true))
            for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                val fileCard = card()
                fileCard.addView(text(item.optString("name", "Arquivo"), 13f, Color.WHITE, true))
                fileCard.addView(text(item.optString("type", "Referência") + " • " + item.optString("status", "análise necessária"), 10f, cyan))
                fileCard.addView(text(item.optString("description", "Arquivo da pasta original."), 10f, Color.LTGRAY))
                gap(fileCard, 6)
                fileCard.addView(button("VER EXPLICAÇÃO E TUTORIAL", panel2) {
                    pageItemIndex = i
                    render()
                })
                root.addView(fileCard)
                animateIn(fileCard, i)
            }
        }
    }

    private fun renderItemPage(root: LinearLayout) {
        val section = findSection(pageSectionId ?: "") ?: run { pageSectionId = null; pageItemIndex = -1; render(); return }
        val items = section.optJSONArray("items") ?: run { pageItemIndex = -1; render(); return }
        if (pageItemIndex !in 0 until items.length()) { pageItemIndex = -1; render(); return }
        val item = items.getJSONObject(pageItemIndex)
        root.addView(button("← VOLTAR AO MÓDULO", panel2) { pageItemIndex = -1; render() })
        gap(root, 10)
        root.addView(text(item.optString("name", "Opção"), 24f, Color.WHITE, true))
        root.addView(text(item.optString("type", "ARQUIVO ORIGINAL").uppercase(), 10f, cyan, true))
        gap(root, 10)

        val explain = card()
        explain.addView(text("O QUE É", 13f, cyan, true))
        explain.addView(text(item.optString("description", "Item importado do arquivo original."), 12f, Color.LTGRAY))
        gap(explain, 10)
        explain.addView(text("COMO USAR", 13f, cyan, true))
        explain.addView(text(item.optString("tutorial", section.optString("tutorial", "Confira a compatibilidade antes de qualquer alteração.")), 11f, Color.LTGRAY))
        gap(explain, 10)
        explain.addView(text("REQUISITOS E RISCOS", 13f, Color.YELLOW, true))
        explain.addView(text(item.optString("requirements", "Pode depender de Shizuku, ADB, root, versão do Android ou suporte específico do fabricante. Não execute sem revisar o conteúdo."), 11f, Color.LTGRAY))
        gap(explain, 10)
        explain.addView(text("STATUS NO RENDID", 13f, cyan, true))
        explain.addView(text(item.optString("status", "Somente referência; não executável."), 11f, Color.LTGRAY))
        root.addView(explain)

        val source = item.optString("source", "")
        if (source.isNotBlank()) {
            val sourceCard = card()
            sourceCard.addView(text("CONTEÚDO / REFERÊNCIA ORIGINAL", 13f, cyan, true))
            val body = text(source, 10f, Color.LTGRAY)
            body.setTextIsSelectable(true)
            sourceCard.addView(body)
            root.addView(sourceCard)
        }
        val warning = card()
        warning.addView(text("IMPORTANTE", 12f, Color.YELLOW, true))
        warning.addView(text("O RENDID não executa automaticamente comandos de terceiros. Um arquivo pode conter chaves inexistentes, comandos exclusivos de uma marca, operações que exigem root ou alterações que podem causar instabilidade. Só será convertido em botão depois de ser auditado e testado.", 11f, Color.LTGRAY))
        root.addView(warning)
    }

    private fun showSubfolderDialog(folder: JSONObject, section: JSONObject) {
        val names = folder.optJSONArray("items")
        val message = StringBuilder()
        message.append(folder.optString("description", "Subpasta da coleção original.")).append("\n\n")
        message.append("TUTORIAL\n").append(folder.optString("tutorial", section.optString("tutorial"))).append("\n\n")
        if (names != null) {
            message.append("ARQUIVOS / ITENS\n")
            for (i in 0 until names.length()) message.append("• ").append(names.optString(i)).append("\n")
        }
        AlertDialog.Builder(this).setTitle(folder.optString("name", "Subpasta"))
            .setMessage(message.toString()).setPositiveButton("ENTENDI", null).show()
    }

    private fun loadSections(): org.json.JSONArray {
        val raw = assets.open("library/catalog.json").bufferedReader().use { it.readText() }
        return JSONObject(raw).getJSONArray("sections")
    }

    private fun findSection(id: String): JSONObject? {
        val sections = loadSections()
        for (i in 0 until sections.length()) {
            val item = sections.getJSONObject(i)
            if (item.optString("id") == id) return item
        }
        return null
    }

    private fun animateIn(view: View, index: Int) {
        view.alpha = 0f
        view.translationY = dp(14).toFloat()
        view.animate().alpha(1f).translationY(0f).setStartDelay((index.coerceAtMost(8) * 28).toLong()).setDuration(240).start()
    }

    private fun addToggle(parent: LinearLayout, opt: Opt) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        info.addView(text(opt.name, 13f, Color.WHITE, true))
        info.addView(text((if (opt.perGame) "Por jogo • " else "Sistema • ") + opt.detail, 10f, Color.LTGRAY))
        row.addView(info)
        val sw = Switch(this)
        sw.isChecked = prefs.getBoolean("enabled_" + opt.id, false)
        sw.isEnabled = ready() && (!opt.perGame || selectedPackage.isNotBlank())
        sw.setOnCheckedChangeListener { _, checked ->
            sw.isEnabled = false
            execute(opt, checked) { ok, msg ->
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                if (!ok) sw.isChecked = !checked
                render()
            }
        }
        row.addView(sw)
        parent.addView(row)
        parent.addView(View(this).apply { setBackgroundColor(Color.rgb(42, 51, 70)) }, LinearLayout.LayoutParams(-1, dp(1)))
    }

    private fun execute(opt: Opt, on: Boolean, done: (Boolean, String) -> Unit) {
        if (!ready()) { done(false, "Shizuku não autorizado."); return }
        if (opt.perGame && selectedPackage.isBlank()) { done(false, "Escolha um jogo."); return }
        Thread {
            try {
                when (opt.id) {
                    "anim_half" -> {
                        if (on) {
                            restoreSettings("global", listOf("animator_duration_scale", "transition_animation_scale", "window_animation_scale"), keep = true)
                            setSettings("global", mapOf("animator_duration_scale" to "0.5", "transition_animation_scale" to "0.5", "window_animation_scale" to "0.5"))
                            prefs.edit().putBoolean("enabled_anim_zero", false).apply()
                        } else restoreSettings("global", listOf("animator_duration_scale", "transition_animation_scale", "window_animation_scale"))
                    }
                    "anim_zero" -> {
                        if (on) {
                            setSettings("global", mapOf("animator_duration_scale" to "0", "transition_animation_scale" to "0", "window_animation_scale" to "0"))
                            prefs.edit().putBoolean("enabled_anim_half", false).apply()
                        } else restoreSettings("global", listOf("animator_duration_scale", "transition_animation_scale", "window_animation_scale"))
                    }
                    "blur" -> if (on) setSettings("global", mapOf("disable_window_blurs" to "1")) else restoreSettings("global", listOf("disable_window_blurs"))
                    "haptic" -> if (on) setSettings("system", mapOf("haptic_feedback_enabled" to "0")) else restoreSettings("system", listOf("haptic_feedback_enabled"))
                    "sounds" -> if (on) setSettings("system", mapOf("sound_effects_enabled" to "0")) else restoreSettings("system", listOf("sound_effects_enabled"))
                    "rotation" -> if (on) setSettings("system", mapOf("accelerometer_rotation" to "0")) else restoreSettings("system", listOf("accelerometer_rotation"))
                    "dns" -> {
                        if (on) {
                            setSettings("global", mapOf("private_dns_mode" to "hostname", "private_dns_specifier" to "one.one.one.one"))
                            prefs.edit().putBoolean("enabled_dns_family", false).apply()
                        } else restoreSettings("global", listOf("private_dns_mode", "private_dns_specifier"))
                    }
                    "dns_family" -> {
                        if (on) {
                            setSettings("global", mapOf("private_dns_mode" to "hostname", "private_dns_specifier" to "family.cloudflare-dns.com"))
                            prefs.edit().putBoolean("enabled_dns", false).apply()
                        } else restoreSettings("global", listOf("private_dns_mode", "private_dns_specifier"))
                    }
                    "gps" -> if (on) setOps(listOf("FINE_LOCATION", "COARSE_LOCATION"), "ignore") else restoreOps(listOf("FINE_LOCATION", "COARSE_LOCATION"))
                    "background" -> if (on) setOps(listOf("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"), "ignore") else restoreOps(listOf("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"))
                }
                prefs.edit().putBoolean("enabled_" + opt.id, on).commit()
                runOnUiThread { done(true, opt.name + if (on) ": ativado e verificado." else ": valor anterior restaurado.") }
            } catch (e: Exception) {
                runOnUiThread { done(false, opt.name + ": erro — " + (e.message ?: "falha desconhecida")) }
            }
        }.start()
    }

    private fun setSettings(ns: String, values: Map<String, String>) {
        values.forEach { (key, value) ->
            val sk = "snapshot_" + ns + "_" + key
            if (!prefs.contains(sk)) {
                val old = shell("settings get " + ns + " " + key).trim()
                prefs.edit().putString(sk, if (old == "null") "__NULL__" else old).commit()
            }
            shell("settings put " + ns + " " + key + " '" + value.replace("'", "") + "'")
            val actual = shell("settings get " + ns + " " + key).trim()
            if (actual != value) throw IllegalStateException(key + " não confirmou; retorno: " + actual)
        }
    }

    private fun restoreSettings(ns: String, keys: List<String>, keep: Boolean = false) {
        keys.forEach { key ->
            val sk = "snapshot_" + ns + "_" + key
            if (prefs.contains(sk)) {
                val old = prefs.getString(sk, "__NULL__") ?: "__NULL__"
                if (old == "__NULL__") shell("settings delete " + ns + " " + key)
                else shell("settings put " + ns + " " + key + " '" + old.replace("'", "") + "'")
                if (!keep) prefs.edit().remove(sk).commit()
            }
        }
    }

    private fun safePkg(): String {
        require(selectedPackage.matches(Regex("[A-Za-z0-9_.]+"))) { "Pacote inválido." }
        return selectedPackage
    }

    private fun setOps(ops: List<String>, mode: String) {
        val pkg = safePkg()
        ops.forEach { op ->
            val sk = "snapshot_op_" + pkg + "_" + op
            if (!prefs.contains(sk)) {
                val out = shell("cmd appops get " + pkg + " " + op)
                val match = Regex("(?i)" + op + ":\\s*(allow|ignore|deny|default|foreground|errored)").find(out)
                prefs.edit().putString(sk, match?.groupValues?.get(1)?.lowercase() ?: "default").commit()
            }
            shell("cmd appops set " + pkg + " " + op + " " + mode)
            val check = shell("cmd appops get " + pkg + " " + op)
            if (!check.contains(op + ": " + mode, true)) throw IllegalStateException("Android não confirmou AppOp " + op + ": " + check.trim())
        }
    }

    private fun restoreOps(ops: List<String>) {
        val pkg = safePkg()
        ops.forEach { op ->
            val sk = "snapshot_op_" + pkg + "_" + op
            if (prefs.contains(sk)) {
                val mode = prefs.getString(sk, "default") ?: "default"
                shell("cmd appops set " + pkg + " " + op + " " + mode)
                prefs.edit().remove(sk).commit()
            }
        }
    }



    private fun runHardwareTests() {
        if (!ready()) { Toast.makeText(this, "Conecte e autorize Shizuku primeiro.", Toast.LENGTH_LONG).show(); return }
        Thread {
            val results = ArrayList<String>()
            fun probe(label: String, command: String, expected: (String) -> Boolean) {
                try {
                    val out = shell(command).trim()
                    results.add(label + ": " + if (expected(out)) "OK — " + out.take(160) else "NÃO CONFIRMADO — " + out.take(160))
                } catch (e: Exception) {
                    results.add(label + ": FALHOU — " + (e.message ?: "erro"))
                }
            }
            probe("Game Mode", "cmd game list-modes " + safePkg(), { !it.contains("Unknown", true) && !it.contains("Error", true) })
            probe("Intervenção Papelão", "device_config get game_overlay " + safePkg(), { it != "null" })
            probe("ANGLE por pacote", "settings get global angle_gl_driver_selection_pkgs", { it != "null" })
            probe("Driver ANGLE", "settings get global angle_gl_driver_selection_values", { it != "null" })
            probe("GPU clock legível", "cat /sys/class/kgsl/kgsl-3d0/gpuclk 2>/dev/null; cat /sys/class/devfreq/*gpu*/cur_freq 2>/dev/null; cat /sys/class/devfreq/*mali*/cur_freq 2>/dev/null", { it.isNotBlank() })
            probe("CPU clock legível", "cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq 2>/dev/null; cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null", { it.isNotBlank() })
            probe("Game package instalado", "pm path " + safePkg(), { it.startsWith("package:") })
            val summary = results.joinToString("\\n\\n")
            runOnUiThread {
                AlertDialog.Builder(this).setTitle("Teste de recursos • " + selectedLabel)
                    .setMessage(summary + "\\n\\nLeitura de clock é somente monitoramento. Não altera frequência nem remove limites térmicos.")
                    .setPositiveButton("OK", null).show()
            }
        }.start()
    }

    private fun applyGameDownscaleBlocking(performanceFactor: String, batteryFactor: String) {
        val pkg = safePkg()
        val key = "game_overlay_previous_" + pkg
        if (!prefs.contains(key)) {
            val old = shell("device_config get game_overlay " + pkg).trim()
            prefs.edit().putString(key, if (old == "null") "__NULL__" else old).commit()
        }
        val config = "mode=2,downscaleFactor=" + performanceFactor + ":mode=3,downscaleFactor=" + batteryFactor
        shell("device_config put game_overlay " + pkg + " '" + config + "'")
        val actual = shell("device_config get game_overlay " + pkg).trim()
        if (!actual.contains("downscaleFactor=" + performanceFactor) || !actual.contains("downscaleFactor=" + batteryFactor)) {
            throw IllegalStateException("Game Overlay não confirmou os dois modos: " + actual)
        }
    }

    private fun restoreGameDownscaleBlocking() {
        val pkg = safePkg()
        val key = "game_overlay_previous_" + pkg
        if (!prefs.contains(key)) return
        val old = prefs.getString(key, "__NULL__") ?: "__NULL__"
        if (old == "__NULL__") shell("device_config delete game_overlay " + pkg)
        else shell("device_config put game_overlay " + pkg + " '" + old.replace("'", "") + "'")
        prefs.edit().remove(key).commit()
    }

    private fun setGameMode(mode: String) {
        if (selectedPackage.isBlank()) { Toast.makeText(this, "Escolha um jogo instalado primeiro.", Toast.LENGTH_LONG).show(); return }
        if (!ready()) { Toast.makeText(this, "Conecte o Shizuku primeiro.", Toast.LENGTH_LONG).show(); return }
        Thread {
            try {
                val pkg = safePkg()
                val out = shell("cmd game mode " + mode + " " + pkg)
                if (out.contains("Error", true) || out.contains("Unknown", true)) throw IllegalStateException(out)
                runOnUiThread { Toast.makeText(this, "Game Mode " + mode + " enviado para " + selectedLabel + ". Reinicie o jogo.", Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Game Mode: " + (e.message ?: "falha"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun setPaperMode(on: Boolean) {
        if (selectedPackage.isBlank()) { Toast.makeText(this, "Escolha um jogo primeiro.", Toast.LENGTH_LONG).show(); return }
        if (!ready()) { Toast.makeText(this, "Conecte o Shizuku primeiro.", Toast.LENGTH_LONG).show(); return }
        Thread {
            try {
                val pkg = safePkg()
                val key = "game_overlay_previous_" + pkg
                if (on) {
                    applyGameDownscaleBlocking("0.7", "0.85")
                    val gameMode = shell("cmd game mode performance " + pkg)
                    if (gameMode.contains("Error", true) || gameMode.contains("Unknown", true)) throw IllegalStateException(gameMode)
                    prefs.edit().putBoolean("paper_" + pkg, true).commit()
                    runOnUiThread { Toast.makeText(this, "Papelão configurado: 70% no modo Performance e 85% no modo Bateria. Feche e reabra o jogo. O efeito depende do suporte Game Mode da ROM.", Toast.LENGTH_LONG).show() }
                } else {
                    restoreGameDownscaleBlocking()
                    shell("cmd game mode standard " + pkg)
                    prefs.edit().putBoolean("paper_" + pkg, false).commit()
                    runOnUiThread { Toast.makeText(this, "Configuração de Papelão restaurada. Reinicie o jogo.", Toast.LENGTH_LONG).show() }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Papelão: " + (e.message ?: "falha"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun setMaxHz(on: Boolean) {
        if (!ready()) { Toast.makeText(this, "Conecte o Shizuku primeiro.", Toast.LENGTH_LONG).show(); return }
        Thread {
            try {
                val max = if (android.os.Build.VERSION.SDK_INT >= 23) windowManager.defaultDisplay.supportedModes.maxOfOrNull { it.refreshRate } ?: 60f else 60f
                if (on) {
                    setSettings("system", mapOf("peak_refresh_rate" to max.toString(), "min_refresh_rate" to max.toString()))
                    runOnUiThread { Toast.makeText(this, "Solicitado " + max.toInt() + " Hz. O Android/OEM ainda pode limitar a taxa real.", Toast.LENGTH_LONG).show() }
                } else {
                    restoreSettings("system", listOf("peak_refresh_rate", "min_refresh_rate"))
                    runOnUiThread { Toast.makeText(this, "Taxa de atualização anterior restaurada.", Toast.LENGTH_LONG).show() }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Hz máximo: " + (e.message ?: "falha"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun setStretch(on: Boolean) {
        if (!ready()) { Toast.makeText(this, "Conecte o Shizuku primeiro.", Toast.LENGTH_LONG).show(); return }
        Thread {
            try {
                val key = "display_size_before_stretch"
                if (on) {
                    if (!prefs.contains(key)) {
                        val current = shell("wm size").trim()
                        val override = Regex("Override size: (\\d+x\\d+)").find(current)?.groupValues?.get(1)
                        prefs.edit().putString(key, override ?: "__RESET__").commit()
                    }
                    val sizeText = shell("wm size").trim()
                    val physical = Regex("Physical size: (\\d+)x(\\d+)").find(sizeText)
                        ?: throw IllegalStateException("Não consegui ler a resolução física.")
                    val height = physical.groupValues[2].toInt()
                    val width = (height * 4f / 3f).toInt()
                    shell("wm size " + width + "x" + height)
                    val verify = shell("wm size")
                    if (!verify.contains(width.toString() + "x" + height)) throw IllegalStateException("O Android não confirmou o novo tamanho: " + verify)
                    runOnUiThread { Toast.makeText(this, "Proporção lógica 4:3 aplicada. É uma alteração global temporária; use Restaurar para voltar.", Toast.LENGTH_LONG).show() }
                } else {
                    val previous = prefs.getString(key, "__RESET__") ?: "__RESET__"
                    if (previous == "__RESET__") shell("wm size reset") else shell("wm size " + previous)
                    prefs.edit().remove(key).commit()
                    runOnUiThread { Toast.makeText(this, "Tamanho original da tela restaurado.", Toast.LENGTH_LONG).show() }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Tela esticada: " + (e.message ?: "falha"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun applyProfile(name: String) {
        if (!ready()) { Toast.makeText(this, "Conecte o Shizuku primeiro.", Toast.LENGTH_LONG).show(); return }
        if (name == "PERSONALIZADO") {
            prefs.edit().putString(profilePrefKey(), name).apply()
            Toast.makeText(this, "Personalizado: configure os controles individualmente.", Toast.LENGTH_LONG).show()
            render(); return
        }
        val selected = when (name) {
            "EXTREMO" -> listOf("anim_half", "blur")
            "EQUILIBRADO" -> listOf("anim_half")
            else -> listOf("anim_half", "background")
        }
        if (selectedPackage.isBlank()) {
            Toast.makeText(this, "Escolha um jogo para aplicar o perfil por pacote.", Toast.LENGTH_LONG).show(); return
        }
        Thread {
            try {
                selected.forEach { id ->
                    val opt = opts.first { it.id == id }
                    applyBlocking(opt)
                    prefs.edit().putBoolean("enabled_" + id, true).commit()
                }
                val pkg = safePkg()
                when (name) {
                    "EXTREMO" -> {
                        applyGameDownscaleBlocking("0.7", "0.85")
                        val maxHz = windowManager.defaultDisplay.supportedModes.maxOfOrNull { it.refreshRate } ?: 60f
                        setSettings("system", mapOf("peak_refresh_rate" to maxHz.toString(), "min_refresh_rate" to maxHz.toString()))
                        val out = shell("cmd game mode performance " + pkg)
                        if (out.contains("Error", true) || out.contains("Unknown", true)) throw IllegalStateException(out)
                    }
                    "BATERIA" -> {
                        applyGameDownscaleBlocking("0.7", "0.85")
                        val out = shell("cmd game mode battery " + pkg)
                        if (out.contains("Error", true) || out.contains("Unknown", true)) throw IllegalStateException(out)
                    }
                    else -> {
                        restoreGameDownscaleBlocking()
                        val out = shell("cmd game mode standard " + pkg)
                        if (out.contains("Error", true) || out.contains("Unknown", true)) throw IllegalStateException(out)
                    }
                }
                prefs.edit().putString(profilePrefKey(), name).commit()
                runOnUiThread { Toast.makeText(this, "Perfil " + name + " aplicado.", Toast.LENGTH_LONG).show(); render() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Perfil incompleto: " + (e.message ?: "erro"), Toast.LENGTH_LONG).show(); render() }
            }
        }.start()
    }

    private fun applyBlocking(opt: Opt) {
        when (opt.id) {
            "anim_half" -> setSettings("global", mapOf("animator_duration_scale" to "0.5", "transition_animation_scale" to "0.5", "window_animation_scale" to "0.5"))
            "blur" -> setSettings("global", mapOf("disable_window_blurs" to "1"))
            "background" -> setOps(listOf("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"), "ignore")
        }
    }

    private fun setAngle(on: Boolean) {
        if (selectedPackage.isBlank()) { Toast.makeText(this, "Escolha um jogo primeiro.", Toast.LENGTH_LONG).show(); return }
        if (!ready()) { Toast.makeText(this, "Conecte o Shizuku primeiro.", Toast.LENGTH_LONG).show(); return }
        Thread {
            try {
                val pkg = safePkg()
                val oldP = shell("settings get global angle_gl_driver_selection_pkgs").trim().takeUnless { it == "null" }.orEmpty()
                val oldV = shell("settings get global angle_gl_driver_selection_values").trim().takeUnless { it == "null" }.orEmpty()
                val map = linkedMapOf<String, String>()
                val ps = oldP.split(',').filter { it.isNotBlank() }
                val vs = oldV.split(',')
                ps.forEachIndexed { i, p -> if (p.matches(Regex("[A-Za-z0-9_.]+"))) map[p] = vs.getOrNull(i) ?: "default" }
                val snap = "angle_previous_" + pkg
                if (on && !prefs.contains(snap)) prefs.edit().putString(snap, map[pkg] ?: "__ABSENT__").commit()
                if (on) map[pkg] = "angle" else {
                    val prev = prefs.getString(snap, "__ABSENT__") ?: "__ABSENT__"
                    if (prev == "__ABSENT__") map.remove(pkg) else map[pkg] = prev
                }
                if (map.isEmpty()) {
                    shell("settings delete global angle_gl_driver_selection_pkgs")
                    shell("settings delete global angle_gl_driver_selection_values")
                } else {
                    shell("settings put global angle_gl_driver_selection_pkgs '" + map.keys.joinToString(",") + "'")
                    shell("settings put global angle_gl_driver_selection_values '" + map.values.joinToString(",") + "'")
                }
                val chkP = shell("settings get global angle_gl_driver_selection_pkgs").trim().split(',')
                val chkV = shell("settings get global angle_gl_driver_selection_values").trim().split(',')
                val ix = chkP.indexOf(pkg)
                if (on && (ix < 0 || chkV.getOrNull(ix) != "angle")) throw IllegalStateException("Android não confirmou ANGLE.")
                if (!on) prefs.edit().remove(snap).apply()
                prefs.edit().putBoolean("angle_" + pkg, on).apply()
                runOnUiThread { Toast.makeText(this, if (on) "ANGLE selecionado. Feche e abra o jogo para testar." else "Driver anterior restaurado.", Toast.LENGTH_LONG).show(); render() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "ANGLE: " + (e.message ?: "erro"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun confirmRestore() {
        AlertDialog.Builder(this).setTitle("Restaurar configurações?")
            .setMessage("O Rendid restaura os valores guardados antes das alterações.")
            .setNegativeButton("Cancelar", null).setPositiveButton("RESTAURAR") { _, _ -> restoreAll() }.show()
    }

    private fun restoreAll() {
        if (!ready()) { Toast.makeText(this, "Conecte o Shizuku para restaurar.", Toast.LENGTH_LONG).show(); return }
        Thread {
            try {
                restoreSettings("global", listOf("animator_duration_scale", "transition_animation_scale", "window_animation_scale", "disable_window_blurs", "private_dns_mode", "private_dns_specifier"))
                restoreSettings("system", listOf("haptic_feedback_enabled", "sound_effects_enabled", "accelerometer_rotation", "peak_refresh_rate", "min_refresh_rate"))
                if (selectedPackage.isNotBlank()) {
                    restoreOps(listOf("FINE_LOCATION", "COARSE_LOCATION", "RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"))
                    val gameConfigKey = "game_overlay_previous_" + safePkg()
                    if (prefs.contains(gameConfigKey)) {
                        val oldConfig = prefs.getString(gameConfigKey, "__NULL__") ?: "__NULL__"
                        if (oldConfig == "__NULL__") shell("device_config delete game_overlay " + safePkg())
                        else shell("device_config put game_overlay " + safePkg() + " '" + oldConfig.replace("'", "") + "'")
                        shell("cmd game mode standard " + safePkg())
                        prefs.edit().remove(gameConfigKey).putBoolean("paper_" + selectedPackage, false).commit()
                    }
                    val wasOn = prefs.getBoolean("angle_" + selectedPackage, false)
                    if (wasOn) setAngle(false)
                }
                if (prefs.contains("display_size_before_stretch")) {
                    val previousSize = prefs.getString("display_size_before_stretch", "__RESET__") ?: "__RESET__"
                    if (previousSize == "__RESET__") shell("wm size reset") else shell("wm size " + previousSize)
                    prefs.edit().remove("display_size_before_stretch").commit()
                }
                opts.forEach { prefs.edit().putBoolean("enabled_" + it.id, false).apply() }
                runOnUiThread { Toast.makeText(this, "Valores anteriores restaurados onde havia cópia salva.", Toast.LENGTH_LONG).show(); render() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Restauração falhou: " + (e.message ?: "erro"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    @Synchronized
    private fun shell(command: String): String {
        check(ready()) { "Shizuku não está autorizado ou desconectou." }
        require(command.isNotBlank() && command.length <= 4096) { "Comando inválido ou muito longo." }

        var remote: IAngleService? = null
        var lastError: String? = null

        // Só repete a etapa de conexão. Nunca repete automaticamente um comando
        // que já começou a executar, para evitar aplicar duas vezes uma alteração.
        repeat(3) { attempt ->
            synchronized(userServiceLock) {
                val current = userService
                if (current != null && current.asBinder().isBinderAlive) {
                    remote = current
                } else {
                    userService = null
                    val latch = userServiceLatch ?: CountDownLatch(1).also { userServiceLatch = it }
                    if (!serviceBinding) {
                        serviceBinding = true
                        try {
                            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
                        } catch (e: Exception) {
                            serviceBinding = false
                            userServiceLatch = null
                            lastError = e.message ?: "Não foi possível solicitar o vínculo ao Shizuku."
                        }
                    }
                    if (remote == null && lastError == null) {
                        // Aguarda fora do lock; o callback precisa adquirir o mesmo lock.
                    }
                }
            }

            if (remote != null) return@repeat
            if (lastError != null) {
                if (attempt == 2) throw IllegalStateException(lastError)
                lastError = null
            } else {
                val latch = synchronized(userServiceLock) { userServiceLatch }
                    ?: throw IllegalStateException("Falha interna ao preparar a conexão Shizuku.")
                if (!latch.await(20, TimeUnit.SECONDS)) {
                    synchronized(userServiceLock) {
                        if (userServiceLatch === latch) userServiceLatch = null
                        serviceBinding = false
                    }
                    lastError = "Tempo esgotado aguardando o serviço Shizuku (tentativa ${attempt + 1}/3)."
                } else {
                    synchronized(userServiceLock) {
                        userServiceLatch = null
                        val connected = userService
                        if (connected != null && connected.asBinder().isBinderAlive) remote = connected
                        else {
                            serviceBinding = false
                            lastError = "O serviço Shizuku caiu durante a conexão."
                        }
                    }
                }
            }
            if (remote != null) return@repeat
        }

        val service = remote ?: throw IllegalStateException(
            (lastError ?: "Shizuku não conseguiu manter o serviço conectado.") +
                " Abra o Shizuku, confirme 'Em execução' e autorize o Rendid novamente."
        )
        if (!service.asBinder().isBinderAlive) {
            synchronized(userServiceLock) { userService = null; serviceBinding = false }
            throw IllegalStateException("A conexão caiu antes do comando. Tente novamente.")
        }
        return try {
            service.exec(command)
        } catch (e: Exception) {
            synchronized(userServiceLock) {
                userService = null
                serviceBinding = false
                userServiceLatch = null
            }
            throw IllegalStateException(
                "O serviço Shizuku caiu durante a execução; o comando não foi repetido automaticamente. " +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    override fun onDestroy() {
        try { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, false) } catch (_: Exception) { }
        synchronized(userServiceLock) {
            userService = null
            userServiceLatch = null
            serviceBinding = false
        }
        super.onDestroy()
    }

    private fun chooseGame() {
        val pm = packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
        if (apps.isEmpty()) { Toast.makeText(this, "Nenhum aplicativo iniciável encontrado.", Toast.LENGTH_LONG).show(); return }
        AlertDialog.Builder(this).setTitle("Escolher jogo instalado")
            .setItems(apps.map { pm.getApplicationLabel(it).toString() }.toTypedArray()) { _, i ->
                selectedPackage = apps[i].packageName
                selectedLabel = pm.getApplicationLabel(apps[i]).toString()
                prefs.edit().putString("selected_game", selectedPackage).putString("selected_game_label", selectedLabel).apply()
                render()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun launchSelected() {
        val intent = packageManager.getLaunchIntentForPackage(selectedPackage)
        if (intent == null) Toast.makeText(this, "Não foi possível abrir o jogo.", Toast.LENGTH_LONG).show()
        else startActivity(intent)
    }
}