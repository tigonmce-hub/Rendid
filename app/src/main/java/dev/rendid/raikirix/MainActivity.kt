package dev.rendid.raikirix

import android.app.Activity
import android.os.Bundle
import android.content.pm.PackageManager
import android.graphics.Color
import android.widget.*
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val bg = Color.rgb(7,18,33)
    private val panel = Color.rgb(15,34,54)
    private val cyan = Color.rgb(43,190,230)
    private val prefs by lazy { getSharedPreferences("rendid", MODE_PRIVATE) }
    private var pkgName = ""
    private var logText = "Shizuku ainda não verificado."
    private val groups = linkedMapOf(
        "GPU" to listOf("Clock Sustentado","Guarda Térmica","Bloquear Economia","Limpar Memória"),
        "TELA E RENDERIZAÇÃO" to listOf("Hz Máximo","Sem Desfoque","Animações Leves","Interface Vulkan","Tela Inicial"),
        "CPU" to listOf("Pausar Backup","Bloqueio de Alarmes","Pausar Compilação","Bloqueio de Despertar","Pausar Loja"),
        "ÁUDIO" to listOf("Passos Altos","Graves Fortes","Agudos Cristalinos","Clareza de Voz","Volume Extra (+6 dB)","Limitador","Compressão","Som 3D no Fone","Graves Limpos","Volume Automático","Sem Sons do Sistema","Exclusividade de Áudio"),
        "REDE" to listOf("Sem Teste de Conexão","TCP Turbo","Travar no Wi-Fi","Sem Troca de Rede","Internet pro Jogo","Economia Só pro Jogo","Pausar Nuvem","Bluetooth Off no Jogo","NFC Off no Jogo","DNS Rápido","DNS Sem Anúncios","Dados em Repouso no Wi-Fi","Sem Atualização Automática","Sem Wi-Fi Automático","Sem Busca em Segundo Plano"),
        "VISUAL" to listOf("Cores Vivas","Nível de Cor","Anti-Serrilhado 4x","ANGLE Renderer","Modo HD","Cores Reais","Hz Sem Queda","Gráficos Limpos","Cores em Faixas","Bordas Serrilhadas","Menos Travadinhas"),
        "TOQUE E CONTROLES" to listOf("Toque Rápido","Toque Duplo Rápido","Bordas Livres","Navegação Fixa","Rotação Travada","Sem Vibração","Mira DPI","Zero Animação","Velocidade do Ponteiro"),
        "SISTEMA" to listOf("Congelar Sistema da Marca","GPS Off no Jogo","Sem Sobreposições","Sem Ok Google no Jogo","Sem Realce de Vídeo da Marca","Apps de Fundo Restritos","Jogo Offline (IA)","Sensores Só pro Jogo","Sem Freio Térmico no Jogo","Armazenamento Rápido","Limpar Cache Geral","Otimização Noturna")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pkgName = prefs.getString("pkg", "") ?: ""
        window.statusBarColor = bg
        window.navigationBarColor = bg
        Shizuku.addRequestPermissionResultListener { _, result ->
            logText = if (result == PackageManager.PERMISSION_GRANTED) "Permissão Shizuku concedida." else "Permissão Shizuku negada."
            render()
        }
        render()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
    private fun label(s: String, size: Float = 14f, color: Int = Color.WHITE) =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            setPadding(dp(2), dp(5), dp(2), dp(5))
        }
    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        setBackgroundColor(panel)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(7), 0, dp(7)) }
    }
    private fun btn(s: String, action: () -> Unit) =
        Button(this).apply { text = s; setOnClickListener { action() } }
    private fun granted() = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) { false }

    private fun render() {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(20))
            setBackgroundColor(bg)
        }
        body.addView(label("RAIKIRI X", 28f, cyan))
        body.addView(label("GAME OPTIMIZATION • PRO-INSPIRED", 11f, Color.LTGRAY))
        val status = card()
        status.addView(label("SHIZUKU • " + if (granted()) "AUTORIZADO" else "NÃO AUTORIZADO", 16f, cyan))
        status.addView(label(logText, 12f, Color.LTGRAY))
        status.addView(btn("Conectar / autorizar Shizuku") {
            when {
                !Shizuku.pingBinder() -> { logText = "Inicie o serviço Shizuku e tente novamente."; render() }
                granted() -> { logText = shell("id"); render() }
                else -> Shizuku.requestPermission(1)
            }
        })
        body.addView(status)

        val game = card()
        game.addView(label("JOGO SELECIONADO", 16f, cyan))
        val input = EditText(this).apply {
            hint = "Pacote do jogo (ex.: com.dts.freefireth)"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setText(pkgName)
        }
        game.addView(input)
        game.addView(btn("Salvar jogo") {
            pkgName = input.text.toString().trim()
            prefs.edit().putString("pkg", pkgName).apply()
            logText = "Jogo selecionado: $pkgName"
            render()
        })
        body.addView(game)

        val paper = card()
        paper.addView(label("PAPELÃO EXTREMO • OPENGL ES", 18f, cyan))
        paper.addView(label("Protótipo: altera a resolução lógica do Android. Afeta a tela inteira; não injeta OpenGL nem muda texturas internas do jogo.", 12f, Color.LTGRAY))
        paper.addView(btn("Aplicar resolução 75% (Shizuku)") { applyPaper() })
        paper.addView(btn("Restaurar resolução") {
            if (granted()) { logText = shell("wm size reset"); render() }
            else { logText = "Autorize Shizuku primeiro."; render() }
        })
        body.addView(paper)

        val profiles = card()
        profiles.addView(label("PERFIS", 16f, cyan))
        listOf("Extremo", "Equilibrado", "Bateria", "Personalizado").forEach { profile ->
            profiles.addView(btn(profile) {
                prefs.edit().putString("profile", profile).apply()
                logText = "Perfil selecionado: $profile"
                render()
            })
        }
        body.addView(profiles)

        groups.forEach { (name, items) ->
            val section = card()
            section.addView(label(name, 16f, cyan))
            items.forEach { item ->
                val checkbox = CheckBox(this).apply {
                    text = item
                    setTextColor(Color.WHITE)
                    isChecked = prefs.getBoolean("opt_$item", false)
                    setOnCheckedChangeListener { _, checked ->
                        prefs.edit().putBoolean("opt_$item", checked).apply()
                    }
                }
                section.addView(checkbox)
            }
            body.addView(section)
        }
        val history = card()
        history.addView(label("LOG DE AÇÕES", 16f, cyan))
        history.addView(label(logText, 12f, Color.LTGRAY))
        body.addView(history)
        val scroll = ScrollView(this)
        scroll.addView(body)
        setContentView(scroll)
    }

    // Shizuku 13.1.x tornou Shizuku.newProcess privado. A chamada refletiva mantém
    // compatibilidade com a API 13.1.5 enquanto a migração para UserService é feita.
    private fun shell(command: String): String {
        if (!granted()) return "Shizuku não está autorizado."
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val error = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            val exitCode = process.waitFor()
            process.destroy()
            "exit=$exitCode\\n$output\\n$error".trim()
        } catch (e: Exception) {
            "Falha ao executar comando Shizuku: ${e.cause?.message ?: e.message}"
        }
    }

    private fun applyPaper() {
        if (!granted()) {
            logText = "Autorize Shizuku primeiro."
            render()
            return
        }
        val current = shell("wm size")
        val match = Regex("(\\d+)x(\\d+)").find(current)
        if (match == null) {
            logText = "Não identifiquei a resolução atual: $current"
            render()
            return
        }
        val width = (match.groupValues[1].toInt() * 0.75).roundToInt()
        val height = (match.groupValues[2].toInt() * 0.75).roundToInt()
        prefs.edit().putString("original_size", match.value).apply()
        logText = shell("wm size ${width}x${height}")
        render()
    }
}
