package com.hexatombe.lua

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var loginContainer: ScrollView
    private lateinit var mainTabsRoot: FrameLayout
    private lateinit var bottomNav: BottomNavigationView

    private lateinit var tabArquivo: ScrollView
    private lateinit var tabRecursos: ScrollView
    private lateinit var tabRituais: ScrollView
    private lateinit var tabLua: ScrollView

    private lateinit var etServerUrl: EditText
    private lateinit var etRoom: EditText
    private lateinit var tvStatus: TextView

    // Dossiê
    private lateinit var tvDossierCharName: TextView
    private lateinit var tvDossierStory: TextView
    private lateinit var llPhotosContainer: LinearLayout
    private lateinit var llAudiosContainer: LinearLayout
    private var mediaPlayer: MediaPlayer? = null

    // Recursos
    private lateinit var tvTotalSpaces: TextView
    private lateinit var tvWaterCount: TextView
    private lateinit var tvFoodCount: TextView
    private lateinit var tvScrapCount: TextView
    private lateinit var tvSurvivalStatus: TextView
    private var water = 1
    private var food = 1
    private var scrap = 0
    private var daysWithoutWater = 0
    private var daysWithoutFood = 0
    private var fortitudeFails = 0
    private var pvPenalty = 0
    private var pePenalty = 0

    // Rituais
    private lateinit var ritualCircleView: RitualCircleView
    private lateinit var tvSelectedRitual: TextView
    private lateinit var llRitualsList: LinearLayout
    private val allRituals = mutableListOf<JSONObject>()

    private var currentTabId: Int = R.id.nav_arquivo
    private var currentUser: String = ""
    private var currentServer: String = ""

    private val dossierReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (currentUser.isNotEmpty() && currentServer.isNotEmpty()) {
                fetchDossierFromServer()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        title = "Hexatombe"

        loginContainer = findViewById(R.id.loginContainer)
        mainTabsRoot = findViewById(R.id.mainTabsRoot)
        bottomNav = findViewById(R.id.bottomNav)

        tabArquivo = findViewById(R.id.tabArquivo)
        tabRecursos = findViewById(R.id.tabRecursos)
        tabRituais = findViewById(R.id.tabRituais)
        tabLua = findViewById(R.id.tabLua)

        etServerUrl = findViewById(R.id.etServerUrl)
        etRoom = findViewById(R.id.etRoom)
        tvStatus = findViewById(R.id.tvStatus)

        tvDossierCharName = findViewById(R.id.tvDossierCharName)
        tvDossierStory = findViewById(R.id.tvDossierStory)
        llPhotosContainer = findViewById(R.id.llPhotosContainer)
        llAudiosContainer = findViewById(R.id.llAudiosContainer)

        tvTotalSpaces = findViewById(R.id.tvTotalSpaces)
        tvWaterCount = findViewById(R.id.tvWaterCount)
        tvFoodCount = findViewById(R.id.tvFoodCount)
        tvScrapCount = findViewById(R.id.tvScrapCount)
        tvSurvivalStatus = findViewById(R.id.tvSurvivalStatus)

        ritualCircleView = findViewById(R.id.ritualCircleView)
        tvSelectedRitual = findViewById(R.id.tvSelectedRitual)
        llRitualsList = findViewById(R.id.llRitualsList)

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

        setupLogin()
        setupTabs()
        setupResources()
        setupRituals()
        setupLuaControls()

        val prefs = getSharedPreferences("hexatombe_prefs", MODE_PRIVATE)
        currentServer = prefs.getString("server_url", "") ?: ""
        currentUser = prefs.getString("logged_user", "") ?: ""

        findViewById<EditText>(R.id.etLoginServer).setText(currentServer)

        if (currentUser.isNotEmpty() && currentServer.isNotEmpty()) {
            enterMainApp(prefs.getString("room", "intencao") ?: "intencao")
            fetchDossierFromServer()
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(HexatombeOverlayService.BROADCAST_DOSSIER_UPDATED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(dossierReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(dossierReceiver, filter)
        }
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(dossierReceiver)
        } catch (_: Exception) {
        }
        mediaPlayer?.release()
        mediaPlayer = null
    }

    private fun setupLogin() {
        val etSrv = findViewById<EditText>(R.id.etLoginServer)
        val etUsr = findViewById<EditText>(R.id.etLoginUser)
        val etPwd = findViewById<EditText>(R.id.etLoginPass)

        findViewById<Button>(R.id.btnPlayerLogin).setOnClickListener {
            val url = etSrv.text.toString().trim().trimEnd('/')
            val user = etUsr.text.toString().trim()
            val pass = etPwd.text.toString()

            if (url.isEmpty() || user.isEmpty()) {
                Toast.makeText(this, "Preencha servidor e usuário.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            thread {
                try {
                    val conn = (URL("$url/api/players").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Content-Type", "application/json")
                        doOutput = true
                    }
                    val body = JSONObject().apply {
                        put("action", "login")
                        put("username", user)
                        put("password", pass)
                    }
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }

                    if (conn.responseCode == 200) {
                        val resp = conn.inputStream.bufferedReader().readText()
                        val playerJson = JSONObject(resp).getJSONObject("player")
                        val room = playerJson.optString("room", user)

                        getSharedPreferences("hexatombe_prefs", MODE_PRIVATE).edit()
                            .putString("server_url", url)
                            .putString("logged_user", user)
                            .putString("room", room)
                            .apply()

                        currentServer = url
                        currentUser = user

                        runOnUiThread {
                            enterMainApp(room)
                            applyPlayerJson(playerJson)
                        }
                    } else {
                        runOnUiThread {
                            Toast.makeText(this, "Usuário ou senha inválidos.", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        Toast.makeText(this, "Erro ao conectar no servidor.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        findViewById<Button>(R.id.btnRefreshDossier).setOnClickListener {
            fetchDossierFromServer()
        }

        findViewById<Button>(R.id.btnLogoutPlayer).setOnClickListener {
            getSharedPreferences("hexatombe_prefs", MODE_PRIVATE).edit()
                .remove("logged_user")
                .apply()
            currentUser = ""
            mainTabsRoot.visibility = View.GONE
            bottomNav.visibility = View.GONE
            loginContainer.visibility = View.VISIBLE
        }
    }

    private fun enterMainApp(room: String) {
        loginContainer.visibility = View.GONE
        mainTabsRoot.visibility = View.VISIBLE
        bottomNav.visibility = View.VISIBLE
        etServerUrl.setText(currentServer)
        etRoom.setText(room)
        switchTab(R.id.nav_arquivo)
    }

    private fun setupTabs() {
        bottomNav.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.nav_lua && currentTabId != R.id.nav_lua) {
                promptLunaPassword()
                return@setOnItemSelectedListener false
            }
            switchTab(item.itemId)
            true
        }
    }

    private fun switchTab(tabId: Int) {
        currentTabId = tabId
        tabArquivo.visibility = if (tabId == R.id.nav_arquivo) View.VISIBLE else View.GONE
        tabRecursos.visibility = if (tabId == R.id.nav_recursos) View.VISIBLE else View.GONE
        tabRituais.visibility = if (tabId == R.id.nav_rituais) View.VISIBLE else View.GONE
        tabLua.visibility = if (tabId == R.id.nav_lua) View.VISIBLE else View.GONE
    }

    private fun promptLunaPassword() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etUser = EditText(this).apply { hint = "Usuário" }
        val etPass = EditText(this).apply {
            hint = "Senha"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        layout.addView(etUser)
        layout.addView(etPass)

        AlertDialog.Builder(this)
            .setTitle("Acesso Restrito")
            .setView(layout)
            .setPositiveButton("Entrar") { _, _ ->
                if (etUser.text.toString().trim() == "Luna" &&
                    etPass.text.toString() == "BanhoDeSangue"
                ) {
                    switchTab(R.id.nav_lua)
                    bottomNav.menu.findItem(R.id.nav_lua).isChecked = true
                } else {
                    Toast.makeText(this, "Acesso negado.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun fetchDossierFromServer() {
        if (currentServer.isEmpty() || currentUser.isEmpty()) return
        thread {
            try {
                val raw = URL("$currentServer/api/players?username=$currentUser").readText()
                val playerJson = JSONObject(raw).getJSONObject("player")
                runOnUiThread { applyPlayerJson(playerJson) }
            } catch (_: Exception) {
            }
        }
    }

    private fun applyPlayerJson(p: JSONObject) {
        tvDossierCharName.text = p.optString("characterName", currentUser)
        val censored = p.optBoolean("storyCensored", false)
        tvDossierStory.text = if (censored) {
            "[REGISTRO CENSURADO PELA ORDEM]"
        } else {
            p.optString("story", "Sem registros.")
        }

        // Fotos
        llPhotosContainer.removeAllViews()
        val photos = p.optJSONArray("photos") ?: JSONArray()
        for (i in 0 until photos.length()) {
            val ph = photos.getJSONObject(i)
            val title = ph.optString("title", "Foto")
            val rawUrl = ph.optString("url", "")
            val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "$currentServer$rawUrl"
            val blurred = ph.optBoolean("blurred", false)

            val card = FrameLayout(this).apply {
                setBackgroundColor(Color.parseColor("#1D0A0A"))
                setPadding(16, 16, 16, 16)
            }
            val iv = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    420
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            if (blurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                iv.setRenderEffect(
                    RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP)
                )
            }
            card.addView(iv)

            if (blurred) {
                val veil = TextView(this).apply {
                    text = "$title — [IMAGEM CENSURADA]"
                    setTextColor(Color.parseColor("#FF6B6B"))
                    setBackgroundColor(Color.parseColor("#CC0A0000"))
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        420
                    )
                }
                card.addView(veil)
            }

            llPhotosContainer.addView(card)

            thread {
                try {
                    val bmp = BitmapFactory.decodeStream(URL(fullUrl).openStream())
                    runOnUiThread { iv.setImageBitmap(bmp) }
                } catch (_: Exception) {
                }
            }
        }

        // Áudios
        llAudiosContainer.removeAllViews()
        val audios = p.optJSONArray("audios") ?: JSONArray()
        for (i in 0 until audios.length()) {
            val au = audios.getJSONObject(i)
            val title = au.optString("title", "Áudio")
            val rawUrl = au.optString("url", "")
            val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "$currentServer$rawUrl"
            val locked = au.optBoolean("locked", false)

            val btn = Button(this).apply {
                text = if (locked) "🔒 $title (Bloqueado pelo Mestre)" else "▶ Reproduzir: $title"
                isEnabled = !locked
                setBackgroundColor(Color.parseColor(if (locked) "#261212" else "#7A1111"))
                setTextColor(Color.WHITE)
                setOnClickListener {
                    try {
                        mediaPlayer?.release()
                        mediaPlayer = MediaPlayer().apply {
                            setDataSource(fullUrl)
                            prepareAsync()
                            setOnPreparedListener { start() }
                        }
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "Erro ao tocar áudio.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            llAudiosContainer.addView(btn)
        }

        // Recursos
        p.optJSONObject("resources")?.let { r ->
            water = r.optInt("water", 1)
            food = r.optInt("food", 1)
            scrap = r.optInt("scrap", 0)
            daysWithoutWater = r.optInt("daysWithoutWater", 0)
            daysWithoutFood = r.optInt("daysWithoutFood", 0)
            fortitudeFails = r.optInt("fortitudeFails", 0)
            pvPenalty = r.optInt("pvPenalty", 0)
            pePenalty = r.optInt("pePenalty", 0)
            refreshResourcesUI()
        }
    }

    private fun setupResources() {
        findViewById<Button>(R.id.btnWaterMinus).setOnClickListener {
            if (water > 0) water--
            saveAndRefreshResources()
        }
        findViewById<Button>(R.id.btnWaterPlus).setOnClickListener {
            water++
            saveAndRefreshResources()
        }
        findViewById<Button>(R.id.btnFoodMinus).setOnClickListener {
            if (food > 0) food--
            saveAndRefreshResources()
        }
        findViewById<Button>(R.id.btnFoodPlus).setOnClickListener {
            food++
            saveAndRefreshResources()
        }
        findViewById<Button>(R.id.btnScrapMinus).setOnClickListener {
            if (scrap > 0) scrap--
            saveAndRefreshResources()
        }
        findViewById<Button>(R.id.btnScrapPlus).setOnClickListener {
            scrap++
            saveAndRefreshResources()
        }

        findViewById<Button>(R.id.btnEndDayConsume).setOnClickListener {
            if (water > 0) {
                water--
                daysWithoutWater = 0
            } else {
                daysWithoutWater++
                pvPenalty += 10
            }
            if (food > 0) {
                food--
                daysWithoutFood = 0
            } else {
                daysWithoutFood++
                pePenalty += 10
            }
            saveAndRefreshResources()
        }

        findViewById<Button>(R.id.btnEndDayStarve).setOnClickListener {
            daysWithoutWater++
            daysWithoutFood++
            pvPenalty += 10
            pePenalty += 10
            saveAndRefreshResources()
        }

        findViewById<Button>(R.id.btnFailFortitude).setOnClickListener {
            fortitudeFails = (fortitudeFails + 1).coerceAtMost(4)
            saveAndRefreshResources()
        }

        findViewById<Button>(R.id.btnRecoverDay).setOnClickListener {
            if (pvPenalty == 0 && pePenalty == 0 && daysWithoutWater == 0 && daysWithoutFood == 0 && fortitudeFails == 0) {
                Toast.makeText(this, "Nenhuma penalidade para recuperar.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            var recoveredAny = false
            if (pvPenalty > 0) {
                if (water > 0) {
                    water--
                    pvPenalty = (pvPenalty - 10).coerceAtLeast(0)
                    if (pvPenalty == 0) daysWithoutWater = 0
                    recoveredAny = true
                } else {
                    Toast.makeText(this, "Precisa de 1 Água extra para recuperar PV.", Toast.LENGTH_SHORT).show()
                }
            }
            if (pePenalty > 0) {
                if (food > 0) {
                    food--
                    pePenalty = (pePenalty - 10).coerceAtLeast(0)
                    if (pePenalty == 0) daysWithoutFood = 0
                    recoveredAny = true
                } else {
                    Toast.makeText(this, "Precisa de 1 Comida extra para recuperar PD.", Toast.LENGTH_SHORT).show()
                }
            }
            if (pvPenalty == 0 && pePenalty == 0) {
                daysWithoutWater = 0
                daysWithoutFood = 0
                fortitudeFails = 0
            } else if (recoveredAny) {
                Toast.makeText(this, "Recuperação aplicada!", Toast.LENGTH_SHORT).show()
            }
            saveAndRefreshResources()
        }

        refreshResourcesUI()
    }

    private fun saveAndRefreshResources() {
        refreshResourcesUI()
        if (currentServer.isEmpty() || currentUser.isEmpty()) return
        thread {
            try {
                val conn = (URL("$currentServer/api/players").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                val resObj = JSONObject().apply {
                    put("water", water)
                    put("food", food)
                    put("scrap", scrap)
                    put("daysWithoutWater", daysWithoutWater)
                    put("daysWithoutFood", daysWithoutFood)
                    put("fortitudeFails", fortitudeFails)
                    put("pvPenalty", pvPenalty)
                    put("pePenalty", pePenalty)
                }
                val body = JSONObject().apply {
                    put("action", "resources")
                    put("username", currentUser)
                    put("resources", resObj)
                }
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                conn.responseCode
            } catch (_: Exception) {
            }
        }
    }

    private fun refreshResourcesUI() {
        tvWaterCount.text = water.toString()
        tvFoodCount.text = food.toString()
        tvScrapCount.text = scrap.toString()
        tvTotalSpaces.text = "Espaços ocupados: ${water + food + scrap} (Categoria 0)"

        val lines = mutableListOf<String>()
        if (pvPenalty > 0) {
            lines.add("• PV Máximos reduzidos em -$pvPenalty (consuma 1 água extra no fim do dia seguinte para recuperar).")
        }
        if (pePenalty > 0) {
            lines.add("• PD Máximos reduzidos em -$pePenalty (consuma 1 comida extra no fim do dia seguinte para recuperar).")
        }
        if (daysWithoutWater > 1 || daysWithoutFood > 1) {
            val dt = 15 + fortitudeFails
            lines.add("• AVISO: Mais de 1 dia sem água/comida! Role Fortitude nos dados físicos (DT $dt).")
        }
        val cond = when (fortitudeFails) {
            1 -> "Condição: FRACO (-1 dado em Agilidade, Força e Vigor)."
            2 -> "Condição: DEBILITADO (-2 dados em Agilidade, Força e Vigor)."
            3 -> "Condição: INCONSCIENTE."
            4 -> "Condição: MORTO."
            else -> "Condição física: Normal."
        }
        lines.add(cond)
        tvSurvivalStatus.text = lines.joinToString("\n")
    }

    private fun setupRituals() {
        findViewById<Button>(R.id.btnElemSangue).setOnClickListener {
            ritualCircleView.element = RitualElement.SANGUE
            tvSelectedRitual.text = "Elemento: Sangue"
        }
        findViewById<Button>(R.id.btnElemConhecimento).setOnClickListener {
            ritualCircleView.element = RitualElement.CONHECIMENTO
            tvSelectedRitual.text = "Elemento: Conhecimento"
        }
        findViewById<Button>(R.id.btnElemMorte).setOnClickListener {
            ritualCircleView.element = RitualElement.MORTE
            tvSelectedRitual.text = "Elemento: Morte"
        }
        findViewById<Button>(R.id.btnElemEnergia).setOnClickListener {
            ritualCircleView.element = RitualElement.ENERGIA
            tvSelectedRitual.text = "Elemento: Energia"
        }
        findViewById<Button>(R.id.btnElemMedo).setOnClickListener {
            ritualCircleView.element = RitualElement.MEDO
            tvSelectedRitual.text = "Elemento: Medo"
        }

        findViewById<Button>(R.id.btnAddRound).setOnClickListener {
            ritualCircleView.rounds = (ritualCircleView.rounds + 1).coerceAtMost(3)
        }
        findViewById<Button>(R.id.btnResetRound).setOnClickListener {
            ritualCircleView.rounds = 0
        }

        try {
            val raw = assets.open("rituals.json").bufferedReader().readText()
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                allRituals.add(arr.getJSONObject(i))
            }
        } catch (_: Exception) {
        }

        renderRituals("")
        findViewById<EditText>(R.id.etSearchRitual).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderRituals(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun renderRituals(filter: String) {
        llRitualsList.removeAllViews()
        val q = filter.trim().lowercase()
        for (r in allRituals) {
            val name = r.optString("name")
            val elem = r.optString("element")
            val desc = r.optString("description")
            if (q.isNotEmpty() && !name.lowercase().contains(q) && !elem.lowercase().contains(q)) {
                continue
            }

            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_dark)
                setPadding(20, 16, 20, 16)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 14
                layoutParams = lp
                setOnClickListener {
                    ritualCircleView.element = when (elem) {
                        "Conhecimento" -> RitualElement.CONHECIMENTO
                        "Morte" -> RitualElement.MORTE
                        "Energia" -> RitualElement.ENERGIA
                        "Medo" -> RitualElement.MEDO
                        else -> RitualElement.SANGUE
                    }
                    ritualCircleView.ritualName = name
                    ritualCircleView.rounds = 0
                    tvSelectedRitual.text = "$name · [$elem]"
                    Toast.makeText(this@MainActivity, "$name ($elem) carregado!", Toast.LENGTH_SHORT).show()
                }
            }
            val tvTitle = TextView(this).apply {
                text = "$name · [$elem]"
                setTextColor(Color.parseColor("#FF6B6B"))
                textSize = 15f
            }
            val tvDesc = TextView(this).apply {
                text = desc
                setTextColor(Color.parseColor("#E0D0D0"))
                textSize = 12f
            }
            box.addView(tvTitle)
            box.addView(tvDesc)
            llRitualsList.addView(box)
        }
    }

    private fun setupLuaControls() {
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
                Toast.makeText(this, "Conceda a permissão 'Exibir sobre outros apps' primeiro.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            val url = etServerUrl.text.toString().trim()
            val room = etRoom.text.toString().trim().ifEmpty { "intencao" }
            if (url.isEmpty()) {
                Toast.makeText(this, "Informe a URL do servidor.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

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
                Toast.makeText(this, "Conceda a permissão de overlay primeiro.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val intent = Intent(this, HexatombeOverlayService::class.java).apply {
                action = HexatombeOverlayService.ACTION_TEST_OVERLAY
            }
            ContextCompat.startForegroundService(this, intent)
        }

        findViewById<Button>(R.id.btnTestMacabra).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Conceda a permissão de overlay primeiro.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val intent = Intent(this, HexatombeOverlayService::class.java).apply {
                action = HexatombeOverlayService.ACTION_TEST_MACABRA
            }
            ContextCompat.startForegroundService(this, intent)
        }
    }
}
