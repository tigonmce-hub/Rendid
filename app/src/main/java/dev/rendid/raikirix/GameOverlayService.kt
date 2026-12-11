package dev.rendid.raikirix

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class GameOverlayService : Service() {
    private lateinit var wm: WindowManager
    private var panel: LinearLayout? = null
    private val channel = "rendid_game_panel"

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotification()
        showPanel()
    }

    private fun createNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(channel, "Painel de jogo Rendid", NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val open = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), flags)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channel) else Notification.Builder(this)
        builder.setSmallIcon(android.R.drawable.ic_menu_manage).setContentTitle("Rendid • Painel de jogo").setContentText("Painel flutuante ativo").setContentIntent(open).setOngoing(true)
        startForeground(41, builder.build())
    }

    private fun showPanel() {
        if (panel != null) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 14)
            background = GradientDrawable().apply { setColor(Color.argb(235, 16, 24, 43)); cornerRadius = 28f; setStroke(2, Color.rgb(60, 215, 235)) }
        }
        root.addView(TextView(this).apply { text = "RENDID • GAME SPACE"; textSize = 13f; setTextColor(Color.WHITE); setPadding(4, 2, 4, 10) })
        root.addView(TextView(this).apply {
            text = "ABRIR CONTROLES"; textSize = 12f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setPadding(16, 12, 16, 12)
            background = GradientDrawable().apply { setColor(Color.rgb(125, 80, 225)); cornerRadius = 18f }
            setOnClickListener { startActivity(Intent(this@GameOverlayService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        })
        root.addView(TextView(this).apply { text = "FECHAR PAINEL"; textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.LTGRAY); setPadding(12, 10, 12, 2); setOnClickListener { stopSelf() } })
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        params.gravity = Gravity.TOP or Gravity.END; params.x = 18; params.y = 180
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        root.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; true }
                MotionEvent.ACTION_MOVE -> { params.x = startX - (e.rawX - downX).toInt(); params.y = startY + (e.rawY - downY).toInt(); try { wm.updateViewLayout(root, params) } catch (_: Exception) { }; true }
                else -> false
            }
        }
        panel = root
        wm.addView(root, params)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { panel?.let { try { wm.removeView(it) } catch (_: Exception) { } }; panel = null; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}