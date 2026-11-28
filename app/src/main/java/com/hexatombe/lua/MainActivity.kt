package com.hexatombe.lua

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var etServerUrl: EditText
    private lateinit var etRoom: EditText
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etServerUrl = findViewById(R.id.etServerUrl)
        etRoom = findViewById(R.id.etRoom)
        tvStatus = findViewById(R.id.tvStatus)

        val prefs = getSharedPreferences("hexatombe_prefs", MODE_PRIVATE)
        etServerUrl.setText(prefs.getString("server_url", ""))
        etRoom.setText(prefs.getString("room", "intencao"))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }

        findViewById<Button>(R.id.btnOverlayPerm).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Permissão de overlay já concedida!", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnStartService).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(
                    this,
                    "Conceda a permissão 'Exibir sobre outros apps' primeiro.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val url = etServerUrl.text.toString().trim()
            val room = etRoom.text.toString().trim().ifEmpty { "intencao" }

            if (url.isEmpty()) {
                Toast.makeText(this, "Informe a URL do servidor no Render.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.edit()
                .putString("server_url", url)
                .putString("room", room)
                .apply()

            val intent = Intent(this, HexatombeOverlayService::class.java).apply {
                action = HexatombeOverlayService.ACTION_START
                putExtra(HexatombeOverlayService.EXTRA_SERVER_URL, url)
                putExtra(HexatombeOverlayService.EXTRA_ROOM, room)
            }
            ContextCompat.startForegroundService(this, intent)
            tvStatus.text = "Vínculo em segundo plano: ATIVO ($room)"
        }

        findViewById<Button>(R.id.btnStopService).setOnClickListener {
            stopService(Intent(this, HexatombeOverlayService::class.java))
            tvStatus.text = "Vínculo em segundo plano: INATIVO"
        }

        findViewById<Button>(R.id.btnTestOverlay).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(
                    this,
                    "Conceda a permissão 'Exibir sobre outros apps' primeiro.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val intent = Intent(this, HexatombeOverlayService::class.java).apply {
                action = HexatombeOverlayService.ACTION_TEST_OVERLAY
            }
            ContextCompat.startForegroundService(this, intent)
        }
    }
}
