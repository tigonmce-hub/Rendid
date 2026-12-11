package dev.rendid.raikirix

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.AlphaAnimation
import android.widget.*
import rikka.shizuku.Shizuku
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
    private lateinit var root: LinearLayout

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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
    private fun shape(color: Int, radius: Int = 18) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun txt(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = shape(panel)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
    }
    private fun actionButton(value: String, color: Int = panel2, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setPadding(dp(15), dp(13), dp(15), dp(13))
        background = shape(color, 14); isClickable = true; isFocusable = true
        setOnClickListener { action() }
    }
    private fun gap(parent: LinearLayout, h: Int = 9) { parent.addView(View(this), LinearLayout.LayoutParams(1, dp(h))) }
    private fun shizukuReady() = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) { false }

    private fun render() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        titleBox.addView(txt("RENDID", 28f, Color.WHITE, true))
        titleBox.addView(txt("GAME SPACE  •  ANDROID", 10f, cyan, true))
        header.addView(titleBox)
        header.addView(txt(if (shizukuReady()) "● SHIZUKU OK" else "● SHIZUKU OFF", 11f, if (shizukuReady()) cyan else Color.YELLOW, true))
        root.addView(header)
        gap(root, 18)

        val games = card()
        games.addView(txt("SEU ESPAÇO DE JOGOS", 11f, cyan, true))
        gap(games, 5)
        games.addView(txt(selectedLabel, 19f, Color.WHITE, true))
        games.addView(txt(if (selectedPackage.isBlank()) "Escolha um jogo instalado para criar um perfil individual." else selectedPackage, 11f, Color.LTGRAY))
        gap(games, 12)
        games.addView(actionButton("＋  ESCOLHER JOGO INSTALADO", purple) { chooseGame() })
        if (selectedPackage.isNotBlank()) {
            gap(games, 8)
            games.addView(actionButton("▶  ABRIR JOGO") { launchSelectedGame() })
        }
        root.addView(games)

        val access = card()
        access.addView(txt("ACESSO DO SISTEMA", 12f, cyan, true))
        gap(access, 4)
        access.addView(txt(if (shizukuReady()) "Shizuku autorizado e pronto." else "Shizuku não conectado ou permissão não ativa.", 13f, Color.WHITE))
        if (!shizukuReady()) {
            gap(access, 10)
            access.addView(actionButton("CONECTAR SHIZUKU") {
                if (!Shizuku.pingBinder()) Toast.makeText(this, "Inicie o serviço Shizuku primeiro.", Toast.LENGTH_LONG).show()
                else Shizuku.requestPermission(1)
            })
        }
        root.addView(access)

        val profiles = card()
        profiles.addView(txt("PERFIS DE DESEMPENHO", 12f, cyan, true))
        gap(profiles, 10)
        listOf("EXTREMO", "EQUILIBRADO", "BATERIA", "PERSONALIZADO").chunked(2).forEach { pair ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { name ->
                val chosen = prefs.getString("profile", "EQUILIBRADO") == name
                line.addView(actionButton(name, if (chosen) purple else panel2) {
                    prefs.edit().putString("profile", name).apply()
                    Toast.makeText(this, "Perfil salvo. Nenhum ajuste foi aplicado.", Toast.LENGTH_SHORT).show()
                    render()
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            }
            profiles.addView(line); gap(profiles, 7)
        }
        profiles.addView(txt("Perfis visuais salvos; ainda não aplicam otimizações ao aparelho.", 11f, Color.LTGRAY))
        root.addView(profiles)

        val paper = card()
        paper.addView(txt("PAPELÃO EXTREMO", 17f, cyan, true))
        gap(paper, 4)
        paper.addView(txt("Textura em blocos estilo Minecraft, sem editar arquivos do jogo. Depende de um componente gráfico do Android e do suporte de cada jogo.", 12f, Color.LTGRAY))
        gap(paper, 8)
        paper.addView(txt("RENDERIZADOR OPENGL ES: ANGLE", 11f, Color.YELLOW, true))
        paper.addView(txt("Seleciona ANGLE somente para o jogo escolhido pelas configurações oficiais do Android. Não altera DPI, resolução nem arquivos do jogo. O resultado depende do suporte do sistema, da GPU e do próprio jogo.", 11f, Color.LTGRAY))
        gap(paper, 10)
        paper.addView(actionButton("ATIVAR ANGLE NESTE JOGO", purple) { setAngleForSelectedGame(true) })
        gap(paper, 7)
        paper.addView(actionButton("RESTAURAR DRIVER PADRÃO") { setAngleForSelectedGame(false) })
        root.addView(paper)

        categories.forEach { (category, items) ->
            val section = card()
            val accent = when (category) {
                "GPU" -> cyan
                "TELA E RENDERIZAÇÃO" -> purple
                "ÁUDIO" -> Color.rgb(255, 180, 95)
                "REDE" -> Color.rgb(100, 220, 160)
                "TOQUE E CONTROLES" -> Color.rgb(255, 130, 180)
                else -> Color.WHITE
            }
            val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            heading.addView(txt(category, 13f, accent, true), LinearLayout.LayoutParams(0, -2, 1f))
            heading.addView(txt(items.size.toString().padStart(2, '0'), 11f, Color.GRAY, true))
            section.addView(heading); gap(section, 8)
            items.forEachIndexed { index, item ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(9), 0, dp(9))
                }
                val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                info.addView(txt(item, 13f, Color.WHITE, true))
                val isAngle = item == "ANGLE Renderer" || item == "Papelão Extremo"
                info.addView(txt(if (isAngle) "Selecionável por jogo via Shizuku" else "Aguardando implementação real e teste", 10f, Color.GRAY))
                row.addView(info)
                row.addView(txt(if (isAngle) "ANGLE" else "BLOQUEADO", 9f, if (isAngle) cyan else Color.GRAY, true))
                section.addView(row)
                if (index < items.lastIndex) section.addView(View(this).apply { setBackgroundColor(Color.rgb(42, 51, 70)) }, LinearLayout.LayoutParams(-1, dp(1)))
            }
            section.startAnimation(AlphaAnimation(0.7f, 1f).apply { duration = 220 })
            root.addView(section)
        }
        root.addView(txt("RENDID  •  SEM ALTERAÇÕES DE DPI OU RESOLUÇÃO", 10f, Color.GRAY, true).apply { gravity = Gravity.CENTER })
    }


    private fun setAngleForSelectedGame(enable: Boolean) {
        if (selectedPackage.isBlank()) {
            Toast.makeText(this, "Escolha um jogo primeiro.", Toast.LENGTH_LONG).show()
            return
        }
        if (!shizukuReady()) {
            Toast.makeText(this, "Conecte e autorize o Shizuku primeiro.", Toast.LENGTH_LONG).show()
            return
        }
        Thread {
            try {
                val pkg = selectedPackage
                require(pkg.matches(Regex("[A-Za-z0-9_.]+"))) { "Pacote inválido" }
                val oldPkgs = shell("settings get global angle_gl_driver_selection_pkgs").trim().takeUnless { it == "null" }.orEmpty()
                val oldValues = shell("settings get global angle_gl_driver_selection_values").trim().takeUnless { it == "null" }.orEmpty()
                val packageList = oldPkgs.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val valueList = oldValues.split(',').map { it.trim() }
                val mapping = linkedMapOf<String, String>()
                packageList.forEachIndexed { index, name ->
                    if (name.matches(Regex("[A-Za-z0-9_.]+"))) {
                        mapping[name] = valueList.getOrNull(index)?.takeIf { it in listOf("angle", "native", "default") } ?: "default"
                    }
                }
                if (enable) mapping[pkg] = "angle" else mapping.remove(pkg)
                if (mapping.isEmpty()) {
                    shell("settings delete global angle_gl_driver_selection_pkgs")
                    shell("settings delete global angle_gl_driver_selection_values")
                } else {
                    val pkgs = mapping.keys.joinToString(",")
                    val values = mapping.values.joinToString(",")
                    shell("settings put global angle_gl_driver_selection_pkgs '$pkgs'")
                    shell("settings put global angle_gl_driver_selection_values '$values'")
                }
                val checkPkgs = shell("settings get global angle_gl_driver_selection_pkgs").trim()
                val checkValues = shell("settings get global angle_gl_driver_selection_values").trim()
                val verified = if (enable) {
                    val p = checkPkgs.split(',')
                    val v = checkValues.split(',')
                    val i = p.indexOf(pkg)
                    i >= 0 && v.getOrNull(i) == "angle"
                } else pkg !in checkPkgs.split(',')
                runOnUiThread {
                    val message = if (!verified) "Android não confirmou ANGLE. O aparelho pode não oferecer suporte."
                    else if (enable) "ANGLE selecionado para $selectedLabel. Feche e abra o jogo para testar."
                    else "Seleção ANGLE removida; regra padrão restaurada."
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Falha ao configurar ANGLE: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun shell(command: String): String {
        val args = Shizuku.UserServiceArgs(ComponentName(this, AngleUserService::class.java))
            .tag("rendid-angle-service")
            .processNameSuffix("rendid_angle")
            .version(2)
            .daemon(false)
        val latch = CountDownLatch(1)
        var remote: IAngleService? = null
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                remote = IAngleService.Stub.asInterface(binder)
                latch.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                remote = null
            }
        }
        try {
            Shizuku.bindUserService(args, connection)
            if (!latch.await(12, TimeUnit.SECONDS)) {
                throw IllegalStateException("Tempo esgotado ao iniciar o serviço Shizuku.")
            }
            return remote?.exec(command) ?: throw IllegalStateException("Serviço Shizuku não conectou.")
        } finally {
            try { Shizuku.unbindUserService(args, connection, true) } catch (_: Exception) { }
        }
    }

    private fun chooseGame() {
        val pm = packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
        if (apps.isEmpty()) {
            Toast.makeText(this, "Nenhum jogo/aplicativo iniciável encontrado.", Toast.LENGTH_LONG).show()
            return
        }
        val names = apps.map { pm.getApplicationLabel(it).toString() }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Escolher jogo instalado").setItems(names) { _, index ->
            val app = apps[index]
            selectedPackage = app.packageName
            selectedLabel = pm.getApplicationLabel(app).toString()
            prefs.edit().putString("selected_game", selectedPackage).putString("selected_game_label", selectedLabel).apply()
            render()
        }.setNegativeButton("Cancelar", null).show()
    }

    private fun launchSelectedGame() {
        val intent = packageManager.getLaunchIntentForPackage(selectedPackage)
        if (intent == null) Toast.makeText(this, "Não foi possível abrir esse jogo.", Toast.LENGTH_LONG).show()
        else startActivity(intent)
    }
}