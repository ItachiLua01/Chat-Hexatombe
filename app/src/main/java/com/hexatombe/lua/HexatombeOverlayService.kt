package com.hexatombe.lua

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject

class HexatombeOverlayService : Service() {

    companion object {
        const val ACTION_START = "com.hexatombe.lua.START"
        const val ACTION_TEST_OVERLAY = "com.hexatombe.lua.TEST"
        const val EXTRA_SERVER_URL = "server_url"
        const val EXTRA_ROOM = "room"
        private const val CHANNEL_ID = "hexatombe_lua_channel"
        private const val NOTIF_ID = 666
    }

    private var socket: Socket? = null
    private lateinit var windowManager: WindowManager
    private var currentOverlay: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startAsForeground("Aguardando conexão...")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TEST_OVERLAY -> {
                mainHandler.post { showBloodMoonOverlay("6", "5") }
            }
            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_SERVER_URL) ?: ""
                val room = intent.getStringExtra(EXTRA_ROOM) ?: "intencao"
                if (url.isNotEmpty()) {
                    startAsForeground("Conectado à sala: $room")
                    connectSocket(url, room)
                }
            }
        }
        return START_STICKY
    }

    private fun connectSocket(serverUrl: String, room: String) {
        socket?.disconnect()
        socket?.off()

        try {
            val opts = IO.Options().apply {
                path = "/api/socketio"
                extraHeaders = mapOf("room" to listOf(room))
                reconnection = true
            }

            val s = IO.socket(serverUrl, opts)

            s.on("bloodMoon") { args ->
                if (args.isNotEmpty()) {
                    val data = args[0] as? JSONObject
                    val fromVal = data?.optString("from", "6") ?: "6"
                    val toVal = data?.optString("to", "5") ?: "5"
                    mainHandler.post {
                        showBloodMoonOverlay(fromVal, toVal)
                    }
                }
            }

            s.connect()
            socket = s
        } catch (_: Exception) {
        }
    }

    private fun showBloodMoonOverlay(fromNum: String, toNum: String) {
        removeOverlayImmediately()

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_blood_moon, null)
        val tvCount = view.findViewById<TextView>(R.id.tvMoonCount)

        tvCount.typeface = ResourcesCompat.getFont(this, R.font.macabra)
        tvCount.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        tvCount.setShadowLayer(34f, 0f, 0f, Color.parseColor("#FF0000"))
        tvCount.text = fromNum

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        view.alpha = 0.12f
        windowManager.addView(view, params)
        currentOverlay = view

        // 1. Sobe suavemente de opacidade baixa (12%) até 100%
        view.animate().alpha(1f).setDuration(2000).start()

        // 2. Tremor intenso no número antigo
        val shakeX = ObjectAnimator.ofFloat(
            tvCount,
            "translationX",
            0f, -10f, 12f, -14f, 10f, -8f, 12f, -6f, 8f, 0f
        ).apply {
            duration = 600
            repeatCount = 2
        }
        val shakeY = ObjectAnimator.ofFloat(
            tvCount,
            "translationY",
            0f, 8f, -10f, 6f, -12f, 10f, -6f, 8f, -4f, 0f
        ).apply {
            duration = 600
            repeatCount = 2
        }

        AnimatorSet().apply {
            playTogether(shakeX, shakeY)
            start()
        }

        // 3. Transmutação para o novo número após ~1.8s
        mainHandler.postDelayed({
            if (currentOverlay != view) return@postDelayed

            val flashOut = ObjectAnimator.ofFloat(tvCount, "alpha", 1f, 0.1f).setDuration(140)
            val scaleUpX = ObjectAnimator.ofFloat(tvCount, "scaleX", 1f, 1.38f).setDuration(160)
            val scaleUpY = ObjectAnimator.ofFloat(tvCount, "scaleY", 1f, 1.38f).setDuration(160)

            AnimatorSet().apply {
                playTogether(flashOut, scaleUpX, scaleUpY)
                start()
            }

            mainHandler.postDelayed({
                if (currentOverlay != view) return@postDelayed
                tvCount.text = toNum
                tvCount.setShadowLayer(42f, 0f, 0f, Color.parseColor("#FF2424"))

                val flashIn = ObjectAnimator.ofFloat(tvCount, "alpha", 0.1f, 1f).setDuration(260)
                val settleX = ObjectAnimator.ofFloat(tvCount, "scaleX", 1.38f, 1f).setDuration(350)
                val settleY = ObjectAnimator.ofFloat(tvCount, "scaleY", 1.38f, 1f).setDuration(350)

                AnimatorSet().apply {
                    playTogether(flashIn, settleX, settleY)
                    start()
                }
            }, 150)
        }, 1800)

        // 4. Desaparecer suavemente até sumir
        mainHandler.postDelayed({
            if (currentOverlay != view) return@postDelayed
            view.animate()
                .alpha(0f)
                .setDuration(1100)
                .withEndAction { removeOverlayImmediately() }
                .start()
        }, 4000)
    }

    private fun removeOverlayImmediately() {
        currentOverlay?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
            currentOverlay = null
        }
    }

    private fun startAsForeground(text: String) {
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Hexatombe")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Hexatombe Lua de Sangue",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        removeOverlayImmediately()
        socket?.disconnect()
        socket?.off()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
