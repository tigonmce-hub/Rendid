package dev.rendid.raikirix

import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.provider.Settings
import android.net.Uri
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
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
    private fun shape(c: Int, r: Int = 18) = GradientDrawable().apply {
        setColor(c); cornerRadius = dp(r).toFloat()
        setStroke(dp(1), Color.argb(115, 35, 155, 255))
    }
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
    private var activeCategory: String = "fps"
    private val referenceImageCache = HashMap<String, Bitmap>()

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

    private data class HomeCategory(val id: String, val label: String, val sectionIds: Set<String>, val icon: String)

    private fun renderHome(root: LinearLayout) {
        val status = card()
        status.addView(text(if (ready()) "● SHIZUKU CONECTADO" else "● SHIZUKU NÃO AUTORIZADO", 12f, if (ready()) cyan else Color.YELLOW, true))
        status.addView(text(if (Shizuku.pingBinder()) "Serviço detectado • pronto para funções compatíveis" else "Inicie o Shizuku para liberar as ações compatíveis.", 10f, Color.LTGRAY))
        gap(status, 7)
        status.addView(button(if (ready()) "ATUALIZAR CONEXÃO" else "CONECTAR SHIZUKU", purple) {
            if (!Shizuku.pingBinder()) {
                val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                if (launch != null) startActivity(launch) else Toast.makeText(this, "Instale e inicie o Shizuku.", Toast.LENGTH_LONG).show()
            } else if (!ready()) {
                try { Shizuku.requestPermission(1) } catch (e: Exception) { Toast.makeText(this, e.message ?: "Erro", Toast.LENGTH_LONG).show() }
            } else Toast.makeText(this, "Shizuku autorizado.", Toast.LENGTH_SHORT).show()
        })
        root.addView(status)

        val categories = listOf(
            HomeCategory("fps", "FPS", setOf("fps", "presets", "yt-fps-locker"), "⚡"),
            HomeCategory("display", "TELA", setOf("display"), "▣"),
            HomeCategory("render", "RENDER", setOf("gpu", "yt-chipopt", "yt-hardwaretweak"), "◈"),
            HomeCategory("cpu", "CPU", setOf("cpu", "yt-boost", "yt-gamingtweak", "yt-fast-mode"), "⌁"),
            HomeCategory("ram", "RAM", setOf("ram", "yt-ram-plus", "yt-zram-mex"), "▤"),
            HomeCategory("touch", "TOUCH", setOf("touch", "yt-aim", "yt-touch-ios"), "✣"),
            HomeCategory("network", "REDE", setOf("network", "yt-nrspeed", "yt-pb-latency"), "⌁"),
            HomeCategory("settings", "CONFIG.", setOf("settings", "system", "brand", "setedit", "brevent", "hayate"), "⚙"),
            HomeCategory("others", "OUTROS", setOf("debloat", "manual", "supreme", "apps", "top7", "modular", "youtubers", "darkenergy", "debloat-app", "tools", "yt-disable-limit", "yt-game-dashboard", "yt-gaming-script", "yt-gmsdoze", "yt-limited-performance", "yt-brevent-modules", "yt-qboost", "yt-strike-boost", "yt-system-tweaks", "yt-therdogs"), "✦")
        )

        val navShell = card()
        navShell.addView(text("ESCOLHA UMA SESSÃO", 11f, cyan, true))
        gap(navShell, 7)
        val navScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val navRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        categories.forEach { category ->
            val selected = activeCategory == category.id
            val tab = button(category.icon + "  " + category.label, if (selected) Color.rgb(0, 105, 210) else panel2) {
                activeCategory = category.id
                render()
            }
            val lp = LinearLayout.LayoutParams(-2, dp(44)).apply { rightMargin = dp(7) }
            navRow.addView(tab, lp)
            if (selected) tab.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(0, 130, 255), Color.rgb(28, 65, 160))).apply { cornerRadius = dp(14).toFloat(); setStroke(dp(2), Color.rgb(90, 205, 255)) }
        }
        navScroll.addView(navRow)
        navShell.addView(navScroll)
        root.addView(navShell)

        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(8), dp(4), dp(12)) }
        brand.addView(text("RENDID", 32f, Color.WHITE, true))
        brand.addView(text("PERFORMANCE CENTER  /  CENTRAL DE MÓDULOS", 10f, cyan, true))
        root.addView(brand)
        animateIn(brand, 0)

        val selectedCategory = categories.firstOrNull { it.id == activeCategory } ?: categories.first()
        val sections = loadSections()
        val matching = ArrayList<JSONObject>()
        for (i in 0 until sections.length()) {
            val section = sections.getJSONObject(i)
            if (selectedCategory.sectionIds.contains(section.optString("id"))) matching.add(section)
        }

        val hero = card()
        hero.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(4, 32, 78), Color.rgb(10, 19, 48), Color.rgb(20, 35, 76))).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), Color.rgb(30, 145, 255)) }
        hero.addView(text(selectedCategory.icon + "  " + selectedCategory.label, 24f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        hero.addView(text("SESSÃO DE " + selectedCategory.label, 12f, cyan, true).apply { gravity = Gravity.CENTER })
        hero.addView(text("Os módulos ficam nesta sessão. As opções aparecem logo abaixo, cada uma com sua própria explicação, tutorial e visual animado.", 11f, Color.rgb(185, 215, 255)).apply { gravity = Gravity.CENTER })
        root.addView(hero)
        animateIn(hero, 0)

        if (matching.isEmpty()) {
            root.addView(text("Nenhum módulo cadastrado nesta sessão.", 12f, Color.LTGRAY))
        }
        matching.forEachIndexed { index, section ->
            val module = card()
            module.addView(text("MÓDULO  " + (index + 1).toString().padStart(2, '0'), 10f, cyan, true))
            module.addView(text(section.optString("title", "Módulo"), 17f, Color.WHITE, true))
            module.addView(text(section.optString("description", "Módulo da biblioteca original."), 11f, Color.LTGRAY))
            gap(module, 7)
            val items = section.optJSONArray("items")
            val folders = section.optJSONArray("folders")
            module.addView(text((items?.length() ?: 0).toString() + " opções • " + (folders?.length() ?: 0) + " subpastas", 10f, cyan, true))
            gap(module, 8)
            module.addView(button("ABRIR DETALHES DO MÓDULO  →", panel2) {
                pageSectionId = section.optString("id"); pageItemIndex = -1; render()
            })
            root.addView(module)
            animateIn(module, index)

            if (items != null && items.length() > 0) {
                root.addView(text("OPÇÕES DESTE MÓDULO", 11f, cyan, true))
                for (itemIndex in 0 until items.length()) {
                    val item = items.getJSONObject(itemIndex)
                    val option = card()
                    val name = item.optString("name", "Opção")
                    val kind = when {
                        name.contains("FPS", true) -> "⚡ FPS"
                        name.contains("Vulkan", true) || name.contains("GPU", true) || section.optString("id") == "gpu" -> "◈ RENDER"
                        section.optString("id") == "display" || name.contains("refresh", true) -> "▣ TELA"
                        section.optString("id") == "cpu" -> "⌁ CPU"
                        section.optString("id") == "ram" -> "▤ RAM"
                        section.optString("id") == "touch" -> "✣ TOUCH"
                        else -> selectedCategory.icon + " " + selectedCategory.label
                    }
                    option.addView(text(kind, 10f, cyan, true))
                    option.addView(text(name, 14f, Color.WHITE, true))
                    option.addView(text(item.optString("description", "Ver detalhes desta opção."), 10f, Color.LTGRAY))
                    gap(option, 7)
                    val preview = text(when {
                        name.contains("FPS", true) -> "60  →  90  →  120  →  144 FPS"
                        section.optString("id") == "display" -> "60 Hz  →  90 Hz  →  120 Hz"
                        section.optString("id") == "gpu" -> "GPU  •  OPENGL  •  VULKAN"
                        section.optString("id") == "cpu" -> "CPU  •  CLOCK  •  SCHEDULER"
                        section.optString("id") == "ram" -> "RAM  •  ZRAM  •  MEMÓRIA"
                        else -> "ANIMAÇÃO E EXPLICAÇÃO INDIVIDUAL"
                    }, 12f, Color.WHITE, true).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(11), dp(8), dp(11)); background = shape(Color.rgb(7, 34, 75), 12) }
                    option.addView(preview)
                    addReferenceImage(option, section.optString("id"))
                    val visual = AnimatedModuleVisual(this, section.optString("id"), name)
                    option.addView(visual, LinearLayout.LayoutParams(-1, dp(142)).apply { topMargin = dp(8); bottomMargin = dp(8) })
                    val pulse = ValueAnimator.ofFloat(.78f, 1f, .78f).apply {
                        duration = 1700L; repeatCount = ValueAnimator.INFINITE
                        addUpdateListener { a -> preview.alpha = a.animatedValue as Float }
                    }
                    pulse.start(); option.tag = pulse
                    gap(option, 7)
                    option.addView(button("ABRIR OPÇÃO  →", if (itemIndex % 2 == 0) purple else panel2) {
                        pageSectionId = section.optString("id"); pageItemIndex = itemIndex; render()
                    })
                    root.addView(option)
                    animateIn(option, itemIndex + index)
                }
            }
            if (folders != null && folders.length() > 0) {
                val folderButton = button("VER " + folders.length() + " SUBPASTAS / MÓDULOS", panel2) {
                    pageSectionId = section.optString("id"); pageItemIndex = -1; render()
                }
                root.addView(folderButton)
                animateIn(folderButton, index)
            }
        }
        val footer = card()
        footer.addView(text("AÇÕES PROTEGIDAS", 12f, cyan, true))
        footer.addView(text("Cada opção só executa ações compatíveis e verificadas. Animações e valores ilustrativos são demonstrações visuais, não medições reais nem promessa de desbloqueio de FPS.", 10f, Color.LTGRAY))
        root.addView(footer)
    }

    private fun renderSectionPage(root: LinearLayout) {
        val section = findSection(pageSectionId ?: "") ?: run { pageSectionId = null; render(); return }
        root.addView(button("← VOLTAR À CENTRAL", panel2) { pageSectionId = null; pageItemIndex = -1; render() })
        gap(root, 10)
        root.addView(text(section.optString("title", "Módulo"), 25f, Color.WHITE, true))
        root.addView(text("MÓDULO INDIVIDUAL • PASTA ORIGINAL", 10f, cyan, true))
        gap(root, 10)
        val banner = card()
        banner.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(7, 38, 90), Color.rgb(15, 22, 48))).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), Color.rgb(35, 145, 255)) }
        banner.addView(text("✦  " + section.optString("title", "OTIMIZAÇÃO").uppercase(), 15f, Color.WHITE, true))
        banner.addView(text("Entre em cada opção para ver explicação, tutorial passo a passo, requisitos, compatibilidade e animação individual.", 11f, Color.rgb(170, 210, 255)))
        root.addView(banner); animateIn(banner, 0)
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

    private fun addAnimatedShowcase(root: LinearLayout, section: JSONObject, item: JSONObject) {
        val hero = card()
        hero.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(8, 35, 82), Color.rgb(11, 18, 43), Color.rgb(18, 30, 67))).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), Color.rgb(38, 155, 255)) }
        val icon = when { section.optString("id") == "fps" || item.optString("name").contains("FPS", true) -> "⚡"; section.optString("id") == "gpu" -> "🎮"; section.optString("id") == "cpu" -> "🧠"; section.optString("id") == "ram" -> "💾"; section.optString("id") == "touch" -> "👆"; section.optString("id") == "network" -> "📶"; section.optString("id") == "system" || section.optString("id") == "brand" -> "⚙️"; else -> "🛠️" }
        hero.addView(text(icon, 38f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        hero.addView(text("VISUALIZAÇÃO DO MÓDULO", 11f, cyan, true).apply { gravity = Gravity.CENTER })
        val metricKind = when (section.optString("id")) { "fps" -> "FPS"; "display" -> "Hz"; "cpu" -> "GHz"; "gpu" -> "% GPU"; "ram" -> "% RAM"; "network" -> "ms"; "touch" -> "ms"; else -> "NÍVEL" }
        val values = when (section.optString("id")) { "cpu" -> intArrayOf(1, 2, 3, 4, 3, 2, 1); "gpu", "ram" -> intArrayOf(20, 40, 60, 80, 60, 40, 20); "network", "touch" -> intArrayOf(8, 16, 24, 32, 24, 16, 8); else -> intArrayOf(60, 90, 120, 144, 120, 90, 60) }
        val metric = text(values.first().toString() + " " + metricKind, 34f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        gap(hero, 8); hero.addView(metric)
        hero.addView(text("ANIMAÇÃO DEMONSTRATIVA • NÃO É MEDIÇÃO REAL", 9f, Color.rgb(125, 195, 255), true).apply { gravity = Gravity.CENTER })
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 144; progress = 60; progressTintList = android.content.res.ColorStateList.valueOf(cyan); progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(35, 57, 91)) }
        gap(hero, 10); hero.addView(bar, LinearLayout.LayoutParams(-1, dp(7)))
        gap(hero, 8); hero.addView(text(item.optString("name", section.optString("title")), 12f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        root.addView(hero); hero.alpha = 0f; hero.scaleX = .94f; hero.scaleY = .94f
        hero.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(480).setInterpolator(AccelerateDecelerateInterpolator()).start()
        val anim = ValueAnimator.ofInt(*values).apply { duration = 3200L; repeatCount = ValueAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator(); addUpdateListener { a -> val value = a.animatedValue as Int; metric.text = value.toString() + " " + metricKind; bar.progress = value.coerceAtMost(144) } }
        anim.start(); hero.tag = anim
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
        addAnimatedShowcase(root, section, item)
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

        when (item.optString("action")) {
            "refresh_max" -> {
                val actions = card()
                actions.addView(text("CONTROLE DE TELA", 12f, cyan, true))
                actions.addView(button("SOLICITAR TAXA MÁXIMA", purple) { setMaxHz(true) })
                gap(actions, 6)
                actions.addView(button("RESTAURAR TAXA ANTERIOR", panel2) { setMaxHz(false) })
                root.addView(actions)
            }
            "paper_mode" -> {
                val actions = card()
                actions.addView(text("PERFIL POR JOGO", 12f, cyan, true))
                actions.addView(button("APLICAR PAPELÃO", purple) { setPaperMode(true) })
                gap(actions, 6)
                actions.addView(button("RESTAURAR RESOLUÇÃO", panel2) { setPaperMode(false) })
                root.addView(actions)
            }
            "game_mode" -> {
                val actions = card()
                actions.addView(text("MODO DE JOGO", 12f, cyan, true))
                actions.addView(button("APLICAR PERFORMANCE", purple) { setGameMode("performance") })
                gap(actions, 6)
                actions.addView(button("VOLTAR AO PADRÃO", panel2) { setGameMode("standard") })
                root.addView(actions)
            }
            "angle" -> {
                val actions = card()
                actions.addView(text("DRIVER GRÁFICO", 12f, cyan, true))
                actions.addView(button("ALTERNAR ANGLE PARA ESTE JOGO", purple) { setAngle(!prefs.getBoolean("angle_" + selectedPackage, false)) })
                root.addView(actions)
            }
        }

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


    private fun addReferenceImage(container: LinearLayout, sectionId: String) {
        val url = when (sectionId) {
            "fps", "display", "yt-fps-locker" -> "https://godotawesome.com/assets/images/articles/godot-44-performance-optimization-60fps.png"
            "gpu", "yt-chipopt" -> "https://in-exstatic-vivofs.vivo.com/bCy1HLzT9bUXp6Mb/IN-IQOO/threadResource/20251016/720b522b68e34e599278fdc41d3afe66_w1024_h1024.png"
            "cpu", "ram", "system" -> "https://aidaskins.com/cdn/shop/products/aida64-skin-neon-blue-hud-1920x1080-636084_1194x673.png?v=1693103907"
            else -> "https://p3-ofp.static.pub/ShareResource/tablets/tablets-brand/0509/0509-feature/popup/06-gaming-01.jpg"
        }
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = shape(Color.rgb(5,25,55), 14)
            clipToOutline = true
            contentDescription = "Imagem ilustrativa da sessão " + sectionId
        }
        container.addView(image, LinearLayout.LayoutParams(-1, dp(112)).apply { topMargin = dp(8) })
        synchronized(referenceImageCache) {
            val cached = referenceImageCache[url]
            if (cached != null) { image.setImageBitmap(cached); return }
        }
        Thread {
            try {
                val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 7000
                connection.readTimeout = 7000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "RENDID-Android")
                connection.connect()
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                connection.disconnect()
                if (bitmap != null) {
                    synchronized(referenceImageCache) { referenceImageCache[url] = bitmap }
                    runOnUiThread { if (image.isAttachedToWindow) image.setImageBitmap(bitmap) }
                }
            } catch (_: Exception) { }
        }.start()
    }

    private inner class AnimatedModuleVisual(context: android.content.Context, private val sectionId: String, private val itemName: String) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var phase = 0f
        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2600L
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
        }
        init { animator.start(); setLayerType(View.LAYER_TYPE_SOFTWARE, null) }
        override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(0f, 0f, w, h, intArrayOf(Color.rgb(5,20,48), Color.rgb(8,48,100), Color.rgb(12,22,55)), null, android.graphics.Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(RectF(0f,0f,w,h), dp(16).toFloat(), dp(16).toFloat(), bgPaint)
            val cx = w * .28f; val cy = h * .5f; val radius = h * .34f
            paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(3).toFloat()
            paint.color = Color.rgb(25,75,125); canvas.drawCircle(cx,cy,radius,paint)
            paint.color = Color.rgb(30,190,255); paint.strokeCap = Paint.Cap.ROUND
            val sweep = 210f + 130f * phase
            canvas.drawArc(RectF(cx-radius,cy-radius,cx+radius,cy+radius), -90f, sweep, false, paint)
            paint.color = Color.argb(65,60,215,255); paint.strokeWidth = dp(9).toFloat()
            canvas.drawArc(RectF(cx-radius,cy-radius,cx+radius,cy+radius), -90f, sweep, false, paint)
            paint.style = Paint.Style.FILL; paint.color = Color.WHITE; paint.textAlign = Paint.Align.CENTER; paint.textSize = dp(19).toFloat(); paint.typeface = Typeface.DEFAULT_BOLD
            val centerText = when(sectionId) {
                "fps","display" -> listOf("60","90","120","144")[(phase*4).toInt().coerceIn(0,3)]
                "gpu" -> "GPU"; "cpu" -> "CPU"; "ram" -> "RAM"; "network" -> "PING"; "touch" -> "TOUCH"; else -> "BOOST"
            }
            canvas.drawText(centerText,cx,cy+dp(6),paint)
            paint.textAlign = Paint.Align.LEFT; paint.textSize = dp(9).toFloat(); paint.color = Color.rgb(130,210,255)
            canvas.drawText("ANIMAÇÃO • DEMONSTRAÇÃO", w*.53f, h*.25f, paint)
            val labels = when(sectionId) {
                "fps","display" -> arrayOf("FRAME RATE","REFRESH","FRAME TIME")
                "gpu" -> arrayOf("RENDER","VULKAN / GL","GPU LOAD")
                "cpu" -> arrayOf("CLOCK","NÚCLEOS","SCHEDULER")
                "ram" -> arrayOf("MEMÓRIA","ZRAM","CACHE")
                "network" -> arrayOf("LATÊNCIA","REDE","ESTABILIDADE")
                "touch" -> arrayOf("RESPOSTA","TOQUE","ENTRADA")
                else -> arrayOf("MÓDULO","COMPATIBILIDADE","CONTROLE")
            }
            val left = w*.53f; val right = w*.94f; val barW = right-left
            for (i in 0..2) {
                val y = h*.39f + i*h*.19f
                paint.color = Color.rgb(155,190,220); paint.textSize = dp(8).toFloat(); paint.typeface = Typeface.DEFAULT
                canvas.drawText(labels[i],left,y,paint)
                paint.color = Color.rgb(20,55,95)
                canvas.drawRoundRect(RectF(left,y+dp(5),right,y+dp(10)),dp(5).toFloat(),dp(5).toFloat(),paint)
                paint.color = Color.rgb(35,185,255)
                val fraction = (.35f + .6f * ((phase + i*.23f)%1f)).coerceIn(.1f,1f)
                canvas.drawRoundRect(RectF(left,y+dp(5),left+barW*fraction,y+dp(10)),dp(5).toFloat(),dp(5).toFloat(),paint)
            }
            paint.color = Color.argb((100+100*phase).toInt().coerceIn(0,200),65,190,255)
            canvas.drawCircle(w*.94f,h*.12f,dp(3).toFloat(),paint)
        }
    }

}