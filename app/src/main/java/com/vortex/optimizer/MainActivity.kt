package com.vortex.optimizer

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import rikka.shizuku.Shizuku

class MainActivity : Activity() {

    private var shellService: IShellService? = null
    private lateinit var txtStatus: TextView
    private lateinit var txtHzInfo: TextView
    private lateinit var txtLog: TextView
    private lateinit var btnAuth: Button
    private lateinit var gameSpinner: Spinner

    private val appPackages = mutableListOf<String>()
    private val appLabels = mutableListOf<String>()
    private var maxHz = 60f

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell_service")
            .debuggable(false)
            .version(1)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            shellService = IShellService.Stub.asInterface(binder)
            runOnUiThread {
                updateStatusUI()
                log("✅ Serviço Shizuku conectado e pronto!")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            runOnUiThread {
                updateStatusUI()
                log("⚠️ Serviço Shizuku desconectado.")
            }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread {
            checkAndBind()
            updateStatusUI()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        runOnUiThread { updateStatusUI() }
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == 1001) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                log("✅ Permissão do Shizuku concedida!")
                checkAndBind()
            } else {
                log("❌ Permissão do Shizuku negada.")
            }
            updateStatusUI()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#0A0E17")
        window.navigationBarColor = Color.parseColor("#0A0E17")

        detectRefreshRates()
        buildUI()
        loadInstalledGames()

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)

        checkAndBind()
        updateStatusUI()
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        try {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        } catch (_: Throwable) {
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun cardDrawable(bgHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun buttonDrawable(bgHex: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(12).toFloat()
        }
    }

    private fun detectRefreshRates() {
        @Suppress("DEPRECATION")
        val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay
        val modes = disp?.supportedModes ?: emptyArray()
        maxHz = modes.maxOfOrNull { it.refreshRate } ?: 60f
    }

    private fun getCurrentHzText(): String {
        @Suppress("DEPRECATION")
        val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay
        val cur = disp?.mode?.refreshRate?.toInt() ?: 60
        return "Tela atual: ${cur}Hz  •  Máximo real: ${maxHz.toInt()}Hz"
    }

    private fun buildUI() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0A0E17"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(28))
        }

        // Cabeçalho
        val title = TextView(this).apply {
            text = "⚡ VORTEX BOOST PRO"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
        }
        val subtitle = TextView(this).apply {
            text = "Desbloqueio de Hz + Turbo FPS sem Root (via Shizuku)"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(2), 0, dp(14))
        }
        root.addView(title)
        root.addView(subtitle)

        // Card Status Shizuku + Tela
        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable("#131B2E", "#1E293B")
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        txtStatus = TextView(this).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        txtHzInfo = TextView(this).apply {
            text = getCurrentHzText()
            textSize = 13f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, dp(4), 0, dp(10))
        }
        btnAuth = createBtn("Conectar / Autorizar Shizuku", "#0284C7", Color.WHITE) {
            requestShizukuPermission()
        }
        statusCard.addView(txtStatus)
        statusCard.addView(txtHzInfo)
        statusCard.addView(btnAuth)
        root.addView(statusCard, marginBottom(14))

        // Seção 1: Taxa de Atualização (Hz)
        val hzCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable("#131B2E", "#00E5FF")
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        hzCard.addView(sectionTitle("1. DESBLOQUEAR TAXA DE ATUALIZAÇÃO (Hz)"))
        hzCard.addView(createBtn("🚀 Cravar no Máximo (${maxHz.toInt()}Hz Constante)", "#00B4D8", Color.BLACK) {
            val hz = maxHz.toInt().toString()
            runBatch(
                "Travando tela em ${hz}Hz",
                listOf(
                    "settings put system peak_refresh_rate $hz",
                    "settings put system min_refresh_rate $hz",
                    "settings put secure user_refresh_rate $hz"
                )
            )
            txtHzInfo.postDelayed({ txtHzInfo.text = getCurrentHzText() }, 500)
        })
        hzCard.addView(spacer(8))
        hzCard.addView(createBtn("🔋 Modo 60Hz (Economizar Bateria)", "#334155", Color.WHITE) {
            runBatch(
                "Definindo tela para 60Hz",
                listOf(
                    "settings put system peak_refresh_rate 60",
                    "settings put system min_refresh_rate 60"
                )
            )
            txtHzInfo.postDelayed({ txtHzInfo.text = getCurrentHzText() }, 500)
        })
        root.addView(hzCard, marginBottom(14))

        // Seção 2: Game Booster & FPS
        val gameCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable("#131B2E", "#00FF9D")
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        gameCard.addView(sectionTitle("2. TURBO FPS & OTIMIZADOR DE JOGO"))

        gameSpinner = Spinner(this).apply {
            background = buttonDrawable("#1E293B")
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        gameCard.addView(gameSpinner, marginBottom(10))

        gameCard.addView(createBtn("🎮 Otimizar Jogo Selecionado (FPS + ART)", "#10B981", Color.BLACK) {
            val idx = gameSpinner.selectedItemPosition
            if (idx in appPackages.indices) {
                val pkg = appPackages[idx]
                val label = appLabels[idx]
                runBatch(
                    "Otimizando $label",
                    listOf(
                        "cmd game mode performance $pkg",
                        "am set-standby-bucket $pkg active",
                        "cmd package compile -m speed-profile -f $pkg"
                    )
                )
            } else {
                log("⚠️ Nenhum aplicativo selecionado.")
            }
        })
        gameCard.addView(spacer(8))
        gameCard.addView(createBtn("🔥 Modo Turbo Global (CPU + Animações 0.5x + RAM)", "#F59E0B", Color.BLACK) {
            runBatch(
                "Ativando Turbo Global",
                listOf(
                    "cmd power set-fixed-performance-mode-enabled true",
                    "settings put global window_animation_scale 0.5",
                    "settings put global transition_animation_scale 0.5",
                    "settings put global animator_duration_scale 0.5",
                    "settings put global cached_apps_freezer enabled",
                    "am kill-all",
                    "pm trim-caches 999999999999"
                )
            )
        })
        gameCard.addView(spacer(8))
        gameCard.addView(createBtn("🧹 Limpeza Extrema (Animação 0x + Matar Processos)", "#8B5CF6", Color.WHITE) {
            runBatch(
                "Aplicando Limpeza Extrema",
                listOf(
                    "settings put global window_animation_scale 0",
                    "settings put global transition_animation_scale 0",
                    "settings put global animator_duration_scale 0",
                    "am kill-all",
                    "pm trim-caches 999999999999"
                )
            )
        })
        root.addView(gameCard, marginBottom(14))

        // Seção 3: Segurança / Desfazer
        val resetCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable("#1F1219", "#F43F5E")
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        resetCard.addView(sectionTitle("3. SEGURANÇA (ESTILO VOID ADB)"))
        resetCard.addView(createBtn("↩️ Restaurar Tudo ao Padrão de Fábrica", "#E11D48", Color.WHITE) {
            val cmds = mutableListOf(
                "cmd power set-fixed-performance-mode-enabled false",
                "settings put global window_animation_scale 1.0",
                "settings put global transition_animation_scale 1.0",
                "settings put global animator_duration_scale 1.0",
                "settings delete system min_refresh_rate",
                "settings delete system peak_refresh_rate",
                "settings delete secure user_refresh_rate"
            )
            val idx = gameSpinner.selectedItemPosition
            if (idx in appPackages.indices) {
                cmds.add("cmd game mode standard ${appPackages[idx]}")
            }
            runBatch("Restaurando configurações padrão", cmds)
            txtHzInfo.postDelayed({ txtHzInfo.text = getCurrentHzText() }, 500)
        })
        root.addView(resetCard, marginBottom(14))

        // Terminal de Logs
        val logTitle = TextView(this).apply {
            text = "CONSOLE DE EXECUÇÃO:"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(6))
        }
        txtLog = TextView(this).apply {
            text = "Aguardando comando...\n"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#A7F3D0"))
            background = cardDrawable("#05080F", "#1E293B")
            setPadding(dp(12), dp(12), dp(12), dp(12))
            minLines = 5
        }
        root.addView(logTitle)
        root.addView(txtLog)

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun sectionTitle(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(0, 0, 0, dp(10))
        }
    }

    private fun createBtn(label: String, bgHex: String, txtColor: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(txtColor)
            background = buttonDrawable(bgHex)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { onClick() }
        }
    }

    private fun spacer(heightDp: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(heightDp)
            )
        }
    }

    private fun marginBottom(bottomDp: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, 0, 0, dp(bottomDp))
        }
    }

    private fun loadInstalledGames() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = packageManager.queryIntentActivities(intent, 0)
        val items = infos
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName }
            .sortedBy { it.second.lowercase() }

        appPackages.clear()
        appLabels.clear()
        for ((pkg, label) in items) {
            appPackages.add(pkg)
            appLabels.add("$label ($pkg)")
        }

        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, appLabels)
        gameSpinner.adapter = adapter
    }

    private fun checkAndBind() {
        if (!Shizuku.pingBinder()) return
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            if (shellService == null) {
                try {
                    Shizuku.bindUserService(userServiceArgs, serviceConnection)
                } catch (e: Throwable) {
                    log("⚠️ Erro ao conectar serviço: ${e.message}")
                }
            }
        }
    }

    private fun requestShizukuPermission() {
        if (!Shizuku.pingBinder()) {
            log("❌ Shizuku não está ativo! Abra o app Shizuku e inicie ele primeiro.")
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            checkAndBind()
        } else {
            Shizuku.requestPermission(1001)
        }
    }

    private fun updateStatusUI() {
        val running = Shizuku.pingBinder()
        val granted = running && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        val bound = shellService != null

        when {
            !running -> {
                txtStatus.text = "🔴 Shizuku desligado (inicie o app Shizuku)"
                txtStatus.setTextColor(Color.parseColor("#FB7185"))
                btnAuth.visibility = View.VISIBLE
            }
            !granted -> {
                txtStatus.text = "🟡 Shizuku ativo, falta autorizar"
                txtStatus.setTextColor(Color.parseColor("#FBBF24"))
                btnAuth.visibility = View.VISIBLE
            }
            !bound -> {
                txtStatus.text = "🟡 Conectando ao serviço..."
                txtStatus.setTextColor(Color.parseColor("#FBBF24"))
                btnAuth.visibility = View.VISIBLE
            }
            else -> {
                txtStatus.text = "🟢 Shizuku Conectado (Modo Shell Ativo)"
                txtStatus.setTextColor(Color.parseColor("#34D399"))
                btnAuth.visibility = View.GONE
            }
        }
    }

    private fun runBatch(title: String, commands: List<String>) {
        val svc = shellService
        if (svc == null) {
            log("⚠️ Conecte e autorize o Shizuku antes de otimizar!")
            requestShizukuPermission()
            return
        }
        log("▶ $title...")
        Thread {
            for (cmd in commands) {
                val res = try {
                    svc.exec(cmd)
                } catch (e: Throwable) {
                    "ERRO: ${e.message}"
                }
                runOnUiThread {
                    log("  $ $cmd\n    → $res")
                }
            }
            runOnUiThread { log("✔️ Finalizado: $title\n") }
        }.start()
    }

    private fun log(msg: String) {
        txtLog.append("$msg\n")
    }
}
