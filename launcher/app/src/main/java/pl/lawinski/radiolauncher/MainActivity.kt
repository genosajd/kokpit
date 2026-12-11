package pl.lawinski.radiolauncher

import android.Manifest
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    lateinit var widgetHost: AppWidgetHost
    lateinit var widgetManager: AppWidgetManager
    lateinit var location: LocationRepo

    /** Lista aplikacji; odświeżana po instalacji lub usunięciu aplikacji. */
    val apps = mutableStateOf<List<AppEntry>>(emptyList())
    val cameraWidgetId = mutableIntStateOf(-1)
    /** widżety klocków „Widżet”: numer klocka (Slot.n) → id widżetu */
    val blockWidgets = androidx.compose.runtime.mutableStateMapOf<Int, Int>()
    /** urządzenia w blokach „Urządzenie Tuya”: numer bloku → id */
    val tuyaBlockDevices = androidx.compose.runtime.mutableStateMapOf<Int, String>()

    fun setTuyaBlockDevice(n: Int, id: String) {
        Prefs.setTuyaBlockDevice(n, id)
        tuyaBlockDevices[n] = id
    }
    val liveCamera = mutableStateOf("")
    val layout = mutableStateOf(LayoutStore.DEFAULT)

    /** Zwiększany po naciśnięciu "home", żeby UI zamknęło otwarte okna. */
    val homePressed = mutableIntStateOf(0)

    /** Zwiększany przy każdym powrocie na ekran, żeby odświeżyć stan uprawnień i usług. */
    val resumeTick = mutableIntStateOf(0)

    /** Launcher na ekranie: tylko wtedy działa podgląd kamery na żywo i model 3D. */
    val visible = mutableStateOf(false)

    /** Prośba o otwarcie okna Telefon (przycisk telefonu w trybie „Telefon Kokpit”). */
    val showPhone = mutableIntStateOf(0)

    /** Otwiera ekran główny i okno Telefon (klawiatura). */
    fun requestPhone() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        // otwarte przyciskiem z kierownicy: pierwszy ulubiony od razu zaznaczony (drugie naciśnięcie dzwoni)
        Phone.favIndex.intValue = if (Phone.favourites().isEmpty()) -1 else 0
        showPhone.intValue++
    }

    private var pendingWidgetId = -1
    /** numer klocka „Widżet”, do którego trafi dodawany widżet; -1 = klocek kamery */
    private var pendingBlock = -1

    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) configureWidget(pendingWidgetId) else dropPending()
    }
    private val pickLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val id = r.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (r.resultCode == RESULT_OK && id != -1) {
            pendingWidgetId = id
            configureWidget(id)
        } else dropPending()
    }
    private val configureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) saveWidget(pendingWidgetId) else dropPending()
    }
    /** eksport / import ustawień (Backup.kt) przez systemowy wybór pliku */
    private var exportSecrets = false
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) Backup.write(this, uri, exportSecrets)
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Backup.read(this, uri)
    }

    /** własne zdjęcie auta do bloku Auto (CarPhoto) */
    private val carPhotoLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Thread {
            val err = CarPhoto.set(this, uri)
            runOnUiThread {
                android.widget.Toast.makeText(this, if (err == null) "Zdjęcie auta zmienione" else "Nie wczytano – $err", android.widget.Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    fun pickCarPhoto() {
        try {
            carPhotoLauncher.launch(arrayOf("image/*"))
        } catch (_: Exception) {
            android.widget.Toast.makeText(this, "W radiu nie ma aplikacji do wyboru plików", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** zwykły plik tekstowy (instrukcje dla asystenta): zapis podanego tekstu i odczyt do [onTextFile] */
    private var textToSave = ""
    private var onTextFile: ((String) -> Unit)? = null
    private val saveTextLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) try {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(textToSave.toByteArray()) }
            android.widget.Toast.makeText(this, "Zapisano do pliku", android.widget.Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Nie udało się zapisać pliku: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    private val openTextLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val b = contentResolver.openInputStream(uri)!!.use { it.readNBytes(100_001) }
            if (b.size > 100_000) throw IllegalArgumentException("plik jest za duży")
            if (b.any { it == 0.toByte() }) throw IllegalArgumentException("to nie jest plik tekstowy")
            onTextFile?.invoke(String(b))
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Nie wczytano – ${e.message}", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun saveTextFile(name: String, text: String) {
        textToSave = text
        try {
            saveTextLauncher.launch(name)
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Radio nie ma aplikacji do wyboru miejsca zapisu pliku", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun openTextFile(onText: (String) -> Unit) {
        onTextFile = onText
        try {
            openTextLauncher.launch(arrayOf("text/*", "application/octet-stream"))
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Radio nie ma aplikacji do wyboru pliku", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun exportSettings(withSecrets: Boolean) {
        exportSecrets = withSecrets
        try {
            exportLauncher.launch(Backup.FILE_NAME)
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Radio nie ma aplikacji do wyboru miejsca zapisu pliku", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun importSettings() {
        try {
            importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Radio nie ma aplikacji do wyboru pliku", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Mowa → tekst (Google) dla asystenta. */
    private var onSpeech: ((String) -> Unit)? = null
    private val speechLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == RESULT_OK && !text.isNullOrBlank()) onSpeech?.invoke(text)
        onSpeech = null
    }

    /** Okienko rozpoznawania mowy; false, gdy radio go nie ma. */
    fun listen(onText: (String) -> Unit): Boolean {
        val i = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Powiedz, o co chcesz zapytać")
        return try {
            onSpeech = onText
            speechLauncher.launch(i)
            true
        } catch (_: Exception) {
            onSpeech = null
            false
        }
    }

    /** Tekst → mowa: odpowiedzi asystenta czytane na głos (Speech.kt). */
    fun speak(text: String) = Speech.speak(this, text)

    fun stopSpeaking() = Speech.stop()

    private var onMic: ((Boolean) -> Unit)? = null
    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        onMic?.invoke(ok)
        onMic = null
    }

    /** Zgoda na mikrofon (hasło „OK BMW”). */
    fun requestMic(then: (Boolean) -> Unit) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return then(true)
        onMic = then
        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private var onPerms: ((Boolean) -> Unit)? = null
    private val permsLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        onPerms?.invoke(r.values.all { it })
        onPerms = null
    }

    /** Zgoda pytana z wątku narzędzia asystenta: okienko Androida na ekranie, czeka na odpowiedź (maks. 60 s). */
    fun requestPermissionsBlocking(perms: Array<String>): Boolean {
        if (perms.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) return true
        val latch = java.util.concurrent.CountDownLatch(1)
        var ok = false
        runOnUiThread {
            onPerms = { ok = it; latch.countDown() }
            runCatching { permsLauncher.launch(perms) }.onFailure { latch.countDown() }
        }
        latch.await(60, java.util.concurrent.TimeUnit.SECONDS)
        return ok
    }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        location.start()
    }

    private val packagesChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = reloadApps()
    }

    /**
     * Testy przez ADB: `am broadcast -a pl.lawinski.radiolauncher.TEST --es ask "pytanie"` (pytanie do asystenta)
     * albo `--es places '{"action":"search",…}'` (samo narzędzie, wynik w logu KokpitTest). Odbiornik wymaga
     * uprawnienia DUMP, które ma powłoka ADB, a zwykłe aplikacje nie – inna aplikacja tego nie wywoła.
     */
    private val testHook = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            intent.getStringExtra("ask")?.takeIf { it.isNotBlank() }?.let { Assistant.send(this@MainActivity, it) }
            // telefon bez kierownicy: --es phone key (przycisk telefonu) | next | prev (następny / poprzedni)
            when (intent.getStringExtra("phone")) {
                "key" -> if (!Phone.phoneKeyInCall(this@MainActivity) && !Phone.phoneKeyInWindow(this@MainActivity)) requestPhone()
                "next" -> Phone.wheel(1)
                "prev" -> Phone.wheel(-1)
            }
            intent.getStringExtra("youtube")?.let { q ->
                Thread {
                    val out = try { Assistant.testTool(this@MainActivity, "play_youtube", org.json.JSONObject().put("query", q)) } catch (e: Exception) { "błąd: $e" }
                    out.lines().forEach { android.util.Log.i("KokpitTest", it) }
                }.start()
            }
            intent.getStringExtra("media")?.let { json ->
                Thread {
                    val out = try { Assistant.testTool(this@MainActivity, "media_control", org.json.JSONObject(json)) } catch (e: Exception) { "błąd: $e" }
                    out.lines().forEach { android.util.Log.i("KokpitTest", it) }
                }.start()
            }
            intent.getStringExtra("yt")?.let { json ->
                Thread {
                    val out = try { Assistant.testTool(this@MainActivity, "youtube", org.json.JSONObject(json)) } catch (e: Exception) { "błąd: $e" }
                    out.lines().forEach { android.util.Log.i("KokpitTest", it) }
                }.start()
            }
            intent.getStringExtra("cam")?.let { CamProbe.grab(this@MainActivity, it) }
            // klatki z kamer dekoderem programowym (jak w radiu przy nagraniach 2,5K): --es softframe 1 / 0
            intent.getStringExtra("softframe")?.let { SoftFrame.force = it == "1"; android.util.Log.i("KokpitTest", "softframe: ${SoftFrame.force}") }
            // symulator OBD: --es obdtcp 10.0.2.2:35000 (włącza odczyt), --es obdtcp "" = z powrotem Bluetooth; --es obdstate 1 = stan do logu
            intent.getStringExtra("obdtcp")?.let { v -> Prefs.obdTcp = v.trim(); if (v.isNotBlank()) Prefs.obd = true; Obd.sync(applicationContext); android.util.Log.i("KokpitTest", "obd: adres „${v.trim()}”, odczyt ${if (Prefs.obd) "włączony" else "wyłączony"}") }
            intent.getStringExtra("obdstate")?.let { (Obd.contextLine() + Obd.report()).lines().forEach { l -> android.util.Log.i("KokpitTest", "obd: $l") } }
            intent.getStringExtra("obd")?.let { ObdProbe.run(applicationContext, it, intent.getStringExtra("obdname") ?: "V-LINK") }
            // serwer MCP bez przepisywania klucza na ekranie: --es mcp '{"name":"…","url":"https://…/mcp","token":"…"}'
            intent.getStringExtra("mcp")?.let { v ->
                Thread {
                    val o = runCatching { org.json.JSONObject(v) }.getOrDefault(org.json.JSONObject())
                    val problem = Mcp.add(o.optString("name"), o.optString("url"), o.optString("token"))
                    if (problem != null) android.util.Log.i("KokpitTest", "mcp: $problem")
                    else Mcp.refresh().forEach { (name, status) -> android.util.Log.i("KokpitTest", "mcp $name: $status") }
                }.start()
            }
            // dowolne narzędzie asystenta: --es tool nazwa --es input '{"action":"list",…}'
            // silnik hasła głosowego: --es hotword_engine vosk|oww|both|porcupine
            intent.getStringExtra("hotword_engine")?.let { v ->
                Prefs.hotwordEngine = v.trim()
                Hotword.reload(this@MainActivity)
                android.util.Log.i("KokpitTest", "hasło: silnik ${WakeEngine.current().title}")
            }
            // token Anycubic bez przepisywania na ekranie: --es anycubic "$(cat plik)"
            intent.getStringExtra("anycubic")?.let { v ->
                Prefs.anycubicToken = v.trim()
                Anycubic.reset()
                android.util.Log.i("KokpitTest", "anycubic: token wpisany (${v.trim().length} znaków)")
            }
            intent.getStringExtra("tool")?.let { name ->
                val input = runCatching { org.json.JSONObject(intent.getStringExtra("input") ?: "{}") }.getOrDefault(org.json.JSONObject())
                Thread { Assistant.testTool(this@MainActivity, name, input).lines().forEach { android.util.Log.i("KokpitTest", it) } }.start()
            }
            intent.getStringExtra("reverse")?.let { v ->
                // "on" / "off" albo osiem stopni czujników po przecinku (przód L→P, tył L→P; 10 = brak)
                Reverse.test = true
                val sens = v.split(",").mapNotNull { it.trim().toIntOrNull() }.takeIf { it.size == 8 } ?: Reverse.state.value.sensors
                runOnUiThread { Reverse.set(this@MainActivity, v != "off", sens); if (v != "off") ReverseActivity.open(this@MainActivity) }
            }
            intent.getStringExtra("calendar")?.let { json ->
                Thread {
                    val out = try { Assistant.testTool(this@MainActivity, "calendar", org.json.JSONObject(json)) } catch (e: Exception) { "błąd: $e" }
                    out.lines().forEach { android.util.Log.i("KokpitTest", it) }
                }.start()
            }
            intent.getStringExtra("places")?.let { json ->
                Thread {
                    val out = try { Places.run(this@MainActivity, org.json.JSONObject(json)) } catch (e: Exception) { "błąd: $e" }
                    out.lines().forEach { android.util.Log.i("KokpitTest", it) }
                }.start()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Notes.init()
        Pics.init(this)
        Echo.init(this)
        Obd.sync(this)
        // listy narzędzi serwerów MCP odświeżane w tle (asystent ma od razu zapamiętane)
        Thread { runCatching { if (Mcp.servers().isNotEmpty()) Mcp.refresh() } }.start()
        Assistant.init(this)
        live = this
        widgetManager = AppWidgetManager.getInstance(this)
        widgetHost = AppWidgetHost(this, WIDGET_HOST_ID)
        location = LocationRepo(this)
        cameraWidgetId.intValue = Prefs.cameraWidgetId
        liveCamera.value = Prefs.liveCamera
        removeOldCarModel()
        CanSource.start(this)
        CarPhoto.load(this)
        Rules.start()
        // po nagłym końcu nawigacji / procesu: przywróć wyskakujące powiadomienia
        NavPopups.apply(this, NavState.info.value != null)
        GridGeom.init(this)
        layout.value = LayoutStore.decode(Prefs.layout)
        hasSavedLayout.value = Prefs.layoutSaved.isNotBlank()
        layout.value.filter { it.id == BlockId.WIDGET }.forEach { blockWidgets[it.n] = Prefs.blockWidgetId(it.n) }
        (0..20).forEach { n -> Prefs.tuyaBlockDevice(n).takeIf { it.isNotBlank() }?.let { tuyaBlockDevices[n] = it } }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        reloadApps()
        ContextCompat.registerReceiver(this, packagesChanged, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, testHook, IntentFilter("pl.lawinski.radiolauncher.TEST"),
            Manifest.permission.DUMP, null, ContextCompat.RECEIVER_EXPORTED)
        Phone.install(this)

        setContent { LauncherScreen(this) }
        handleVoiceIntent(intent)

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            widgetHost.startListening()
        } catch (_: Exception) {
        }
        location.start()
        visible.value = true
        Hotword.sync(this)
        Echo.sync(this)
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
    }

    override fun onStop() {
        super.onStop()
        visible.value = false
        try {
            widgetHost.stopListening()
        } catch (_: Exception) {
        }
        location.stop()
    }

    override fun onDestroy() {
        if (live === this) live = null
        unregisterReceiver(packagesChanged)
        unregisterReceiver(testHook)
        Speech.shutdown()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePressed.intValue++
        handleVoiceIntent(intent)
    }

    /** Przycisk głosowy / ASSIST / VOICE_COMMAND: od razu słuchamy pytania do asystenta. */
    private fun handleVoiceIntent(intent: Intent?) {
        val a = intent?.action ?: return
        if (a == Intent.ACTION_VOICE_COMMAND || a == Intent.ACTION_ASSIST || a == "android.intent.action.VOICE_ASSIST") startVoiceAssistant()
    }

    /** Okienko asystenta (VoiceActivity) – słucha od razu. */
    fun startVoiceAssistant() {
        stopSpeaking()
        VoiceActivity.start(this)
    }

    /** Klawisze asystenta/wyszukiwania (np. z kierownicy), gdy Kokpit jest na ekranie. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val voiceKeys = setOf(android.view.KeyEvent.KEYCODE_VOICE_ASSIST, android.view.KeyEvent.KEYCODE_ASSIST, android.view.KeyEvent.KEYCODE_SEARCH)
        if (event.keyCode in voiceKeys) {
            if (event.action == android.view.KeyEvent.ACTION_UP) startVoiceAssistant()
            return true
        }
        if (Phone.takesMediaKey(event.keyCode)) return true // okno telefonu: nie zmieniaj utworu
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Ekran główny nie ma dokąd wrócić")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        homePressed.intValue++
    }

    /** Ikony aplikacji dekodują się w tle, żeby start ekranu głównego nie czekał na nie. */
    fun reloadApps() {
        lifecycleScope.launch {
            val list = withContext(Dispatchers.Default) { Apps.load(this@MainActivity) }
            if (!Prefs.hasShortcuts && list.isNotEmpty()) Prefs.shortcuts = Apps.defaultShortcuts(list)
            apps.value = list
        }
    }

    /** Model 3D auta usunięty w 0.3.13 – sprzątanie pliku .glb skopiowanego przez starsze wersje. */
    private fun removeOldCarModel() {
        val path = Prefs.carModel
        if (path.isNotBlank()) runCatching { java.io.File(path).delete() }
        runCatching { java.io.File(filesDir, "car.glb").delete() }
        Prefs.carModel = ""
    }

    /** Czy jest zapisany układ (przycisk „Przywróć zapisany”). */
    val hasSavedLayout = mutableStateOf(false)

    /** Zapisuje bieżący układ (z liczbą stron) do późniejszego przywrócenia. */
    fun storeLayout() {
        Prefs.layoutSaved = "${GridPages.count.intValue},${GridLevels.count.intValue}|" + LayoutStore.encode(layout.value)
        hasSavedLayout.value = true
    }

    /** Numery klocków „Widżet” z zapisanego układu – ich widżetów nie usuwamy. */
    private fun savedWidgetBlocks(): Set<Int> {
        val saved = Prefs.layoutSaved
        if (!saved.contains('|')) return emptySet()
        return saved.substringAfter('|').split(';').filter { it.startsWith("WIDGET") }
            .mapNotNull { it.substringBefore(':').substringAfter('#', "0").toIntOrNull() }.toSet()
    }

    /** Przywraca zapisany układ; false = nic nie zapisano. */
    fun restoreLayout(): Boolean {
        val saved = Prefs.layoutSaved
        if (saved.isBlank()) return false
        // "strony|układ" (starszy zapis) albo "strony,piętra|układ"
        val head = saved.substringBefore('|').split(',')
        val pages = head[0].toIntOrNull()?.coerceIn(1, 3) ?: return false
        val levels = head.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 3) ?: 1
        GridPages.count.intValue = pages
        Prefs.gridPages = pages
        GridLevels.count.intValue = levels
        Prefs.gridLevels = levels
        saveLayout(LayoutStore.decode(saved.substringAfter('|')))
        return true
    }

    fun saveLayout(slots: List<Slot>) {
        // ukryty klocek „Widżet” zwalnia swój widżet; ponowne dodanie zaczyna od wyboru
        // (widżety z zapisanego układu zostają – wrócą przy przywróceniu)
        val savedKeys = savedWidgetBlocks()
        val kept = slots.filter { it.id == BlockId.WIDGET }.map { it.n }.toSet() + savedKeys
        layout.value.filter { it.id == BlockId.WIDGET && it.n !in kept }.forEach { removeBlockWidget(it.n) }
        layout.value = slots
        Prefs.layout = LayoutStore.encode(slots)
    }

    fun setLiveCamera(name: String) {
        Prefs.liveCamera = name
        liveCamera.value = name
    }

    fun locationGranted(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun requestLocation() =
        permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))

    // ---------- widżet kamery ----------

    /** Dodaje widżet: najpierw Xiaomi Cam, jeśli jest zainstalowana, inaczej systemowa lista widżetów. */
    fun addCameraWidget() {
        val id = widgetHost.allocateAppWidgetId()
        pendingWidgetId = id
        pendingBlock = -1
        val provider = widgetManager.installedProviders.firstOrNull { it.provider.packageName == XIAOMI_CAM }?.provider
        if (provider == null) {
            pickLauncher.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            return
        }
        if (widgetManager.bindAppWidgetIdIfAllowed(id, provider)) {
            configureWidget(id)
        } else {
            bindLauncher.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            )
        }
    }

    /** Widżet wybrany z listy Kokpitu do klocka „Widżet” nr [n]. */
    fun addBlockWidget(n: Int, provider: android.content.ComponentName) {
        val id = widgetHost.allocateAppWidgetId()
        pendingWidgetId = id
        pendingBlock = n
        if (widgetManager.bindAppWidgetIdIfAllowed(id, provider)) {
            configureWidget(id)
        } else {
            bindLauncher.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            )
        }
    }

    /** Usuwa widżet klocka nr [n] (klocek ukryty w edycji układu). */
    fun removeBlockWidget(n: Int) {
        val id = Prefs.blockWidgetId(n)
        if (id != -1) widgetHost.deleteAppWidgetId(id)
        Prefs.setBlockWidgetId(n, -1)
        blockWidgets.remove(n)
    }

    fun removeCameraWidget() {
        val id = Prefs.cameraWidgetId
        if (id != -1) widgetHost.deleteAppWidgetId(id)
        Prefs.cameraWidgetId = -1
        cameraWidgetId.intValue = -1
    }

    private fun configureWidget(id: Int) {
        val info = widgetManager.getAppWidgetInfo(id)
        if (info?.configure != null) {
            try {
                configureLauncher.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                        .setComponent(info.configure)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                )
                return
            } catch (_: Exception) {
                // konfiguracja niedostępna dla obcej aplikacji: zapisujemy widżet bez niej
            }
        }
        saveWidget(id)
    }

    private fun saveWidget(id: Int) {
        if (pendingBlock != -1) {
            val n = pendingBlock
            val old = Prefs.blockWidgetId(n)
            if (old != -1 && old != id) widgetHost.deleteAppWidgetId(old)
            Prefs.setBlockWidgetId(n, id)
            blockWidgets[n] = id
            pendingWidgetId = -1
            return
        }
        val old = Prefs.cameraWidgetId
        if (old != -1 && old != id) widgetHost.deleteAppWidgetId(old)
        Prefs.cameraWidgetId = id
        cameraWidgetId.intValue = id
        pendingWidgetId = -1
    }

    private fun dropPending() {
        if (pendingWidgetId != -1) widgetHost.deleteAppWidgetId(pendingWidgetId)
        pendingWidgetId = -1
    }

    companion object {
        const val WIDGET_HOST_ID = 1027

        /** działający ekran Kokpitu – okienko asystenta (VoiceActivity) wykonuje przez niego narzędzia */
        @Volatile
        var live: MainActivity? = null
        const val XIAOMI_CAM = "pl.lawinski.xiaomicam"
    }
}
