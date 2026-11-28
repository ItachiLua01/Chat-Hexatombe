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
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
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
        const val ACTION_TEST_MACABRA = "com.hexatombe.lua.TEST_MACABRA"
        const val BROADCAST_DOSSIER_UPDATED = "com.hexatombe.lua.DOSSIER_UPDATED"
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
            ACTION_TEST_MACABRA -> {
                mainHandler.post { showMacabraTextOverlay("OBEDEÇA") }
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

            s.on("macabraText") { args ->
                if (args.isNotEmpty()) {
                    val data = args[0] as? JSONObject
                    val txt = data?.optString("text", "") ?: ""
                    if (txt.isNotEmpty()) {
                        mainHandler.post {
                            showMacabraTextOverlay(txt)
                        }
                    }
                }
            }

            s.on("dossierUpdated") {
                sendBroadcast(Intent(BROADCAST_DOSSIER_UPDATED).setPackage(packageName))
            }

            s.connect()
            socket = s
        } catch (_: Exception) {
        }
    }

    private fun createOverlayLayoutParams(): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        return WindowManager.LayoutParams(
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
    }

    private fun showMacabraTextOverlay(message: String) {
        removeOverlayImmediately()

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#B8000000"))
        }

        val tv = TextView(this).apply {
            text = message
            typeface = ResourcesCompat.getFont(this@HexatombeOverlayService, R.font.macabra)
            setTextColor(Color.parseColor("#FF1E1E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 50f)
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            setShadowLayer(36f, 0f, 0f, Color.parseColor("#FF0000"))
        }

        val tvParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        root.addView(tv, tvParams)

        root.alpha = 0f
        windowManager.addView(root, createOverlayLayoutParams())
        currentOverlay = root

        root.animate().alpha(1f).setDuration(450).start()

        val shakeX = ObjectAnimator.ofFloat(
            tv,
            "translationX",
            0f, -6f, 8f, -8f, 6f, -4f, 5f, 0f
        ).apply {
            duration = 550
            repeatCount = 4
        }
        val shakeY = ObjectAnimator.ofFloat(
            tv,
            "translationY",
            0f, 5f, -6f, 4f, -5f, 4f, 0f
        ).apply {
            duration = 550
            repeatCount = 4
        }
        AnimatorSet().apply {
            playTogether(shakeX, shakeY)
            start()
        }

        mainHandler.postDelayed({
            if (currentOverlay != root) return@postDelayed
            root.animate()
                .alpha(0f)
                .setDuration(700)
                .withEndAction { removeOverlayImmediately() }
                .start()
        }, 3800)
    }

    private fun showBloodMoonOverlay(fromNum: String, toNum: String) {
        removeOverlayImmediately()

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_blood_moon, null)
        val tvCount = view.findViewById<TextView>(R.id.tvMoonCount)

        tvCount.typeface = ResourcesCompat.getFont(this, R.font.macabra)
        tvCount.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        tvCount.setShadowLayer(34f, 0f, 0f, Color.parseColor("#FF0000"))
        tvCount.text = fromNum

        view.alpha = 0.12f
        windowManager.addView(view, createOverlayLayoutParams())
        currentOverlay = view

        view.animate().alpha(1f).setDuration(2000).start()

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
                "Hexatombe",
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
