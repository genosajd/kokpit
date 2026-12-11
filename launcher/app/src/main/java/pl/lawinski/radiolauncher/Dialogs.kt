@file:OptIn(ExperimentalFoundationApi::class)

package pl.lawinski.radiolauncher

import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.StickyNote2
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.NoiseAware
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.outlined.Print
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Pełnoekranowe okno nad launcherem z tytułem i przyciskiem zamknięcia. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, widthFraction: Float = 0.9f, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(widthFraction).fillMaxSize(0.92f)
                .clip(RoundedCornerShape(d(28))).background(LocalTheme.current.block).padding(d(30))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Txt, fontSize = s(34), fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(d(64)).kokpitSurface(d(32))
                        .combinedClickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Close, "Zamknij", tint = Txt, modifier = Modifier.size(d(36))) }
            }
            Spacer(Modifier.height(d(20)))
            content()
        }
    }
}

@Composable
fun AppPickerDialog(title: String, apps: List<AppEntry>, onClose: () -> Unit, onPick: (String) -> Unit) {
    Sheet(title, onClose) {
        LazyVerticalGrid(
            GridCells.Adaptive(d(190)),
            verticalArrangement = Arrangement.spacedBy(d(14)),
            horizontalArrangement = Arrangement.spacedBy(d(14)),
        ) {
            if (title.startsWith("Dodaj") || title.startsWith("Zamień")) {
                item {
                    PickerCell(null, "Wszystkie aplikacje") { onPick(APPS_DRAWER) }
                }
            }
            items(apps, key = { it.key }) { app ->
                PickerCell(app, app.label) { onPick(app.key) }
            }
        }
    }
}

@Composable
private fun PickerCell(app: AppEntry?, label: String, onClick: () -> Unit) {
    Column(
        Modifier.kokpitSurface(d(20))
            .combinedClickable(onClick = onClick).padding(vertical = d(20), horizontal = d(10)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (app != null) Image(app.icon, label, Modifier.size(d(80)))
        else Box(Modifier.size(d(80)).clip(RoundedCornerShape(d(20))).background(Color(0xFF2B3340)))
        Spacer(Modifier.height(d(10)))
        Text(label, color = Txt, fontSize = s(20), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
fun ShortcutMenuDialog(
    onClose: () -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
) {
    Sheet("Skrót", onClose, widthFraction = 0.4f) {
        Column(verticalArrangement = Arrangement.spacedBy(d(14))) {
            MenuRow("Zamień na inną aplikację", onClick = onReplace)
            MenuRow("Usuń skrót", color = Color(0xFFFF6B6B), onClick = onRemove)
            Text("Aby przesunąć skrót, przytrzymaj go i przeciągnij", color = Dim, fontSize = s(20))
        }
    }
}

@Composable
fun MenuRow(title: String, sub: String? = null, color: Color = Txt, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().kokpitSurface(d(18))
            .combinedClickable(onClick = onClick).padding(horizontal = d(26), vertical = d(20))
    ) {
        Text(title, color = color, fontSize = s(26))
        if (sub != null) Text(sub, color = Dim, fontSize = s(20), modifier = Modifier.padding(top = d(4)))
    }
}

@Composable
fun SettingsDialog(
    act: MainActivity,
    apps: List<AppEntry>,
    demo: Boolean,
    onClose: () -> Unit,
    onPicker: (Dlg.Picker) -> Unit,
    onAddress: (Boolean) -> Unit,
    onPlace3: () -> Unit,
    onCameras: () -> Unit,
    onEditLayout: () -> Unit,
    onAiField: (AiField) -> Unit,
    onVoices: () -> Unit,
    onCustom: (CustomField) -> Unit,
    onInstructions: () -> Unit,
    onNotes: () -> Unit,
    onMcp: () -> Unit,
    onDemo: (Boolean) -> Unit,
    onResetShortcuts: () -> Unit,
) {
    val tick = act.resumeTick.intValue
    val navOn = remember(tick) { NavListener.isEnabled(act) }
    val splitOn = remember(tick) { SplitService.instance != null }
    val locOn = remember(tick) { act.locationGranted() }
    var splitLeft by remember { mutableStateOf(Prefs.splitLeft) }
    var splitRight by remember { mutableStateOf(Prefs.splitRight) }
    val live by act.liveCamera
    fun open(action: String) = try {
        act.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
    fun label(key: String) = Apps.find(apps, key)?.label ?: "nie wybrano"
    var aiProvider by remember { mutableStateOf(Prefs.aiProvider) }
    var aiSpeak by remember { mutableStateOf(Prefs.aiSpeak) }
    var hotword by remember { mutableStateOf(Prefs.hotword) }
    var sensorPref by remember { mutableStateOf(Prefs.tuyaSensor) }
    var hotwordSens by remember { mutableStateOf(Prefs.hotwordSens) }
    var micMode by remember { mutableStateOf(Prefs.micMode.coerceIn(0, Hotword.MIC_MODES.size - 1)) }
    var micGain by remember { mutableStateOf(Prefs.micGain) }
    var phrase by remember { mutableStateOf(Prefs.hotwordPhrase) }
    var engine by remember { mutableStateOf(WakeEngine.current()) }
    var porcupineLang by remember { mutableStateOf(Prefs.porcupineLang) }
    var porcupineNote by remember { mutableStateOf("") }
    var phraseDlg by remember { mutableStateOf(false) }
    var editRule by remember { mutableStateOf<Pair<Rule, Boolean>?>(null) }
    editRule?.let { (r, isNew) -> RuleDialog(r, isNew, act) { editRule = null } }
    var backup by remember { mutableStateOf<BackupAction?>(null) }
    backup?.let { BackupConfirm(it, act) { backup = null } }
    var mediaDefault by remember { mutableStateOf(Prefs.mediaDefault) }
    var mediaPick by remember { mutableStateOf(false) }
    if (mediaPick) {
        val players = remember { MediaHub.loadable(act).let { ok -> apps.filter { it.packageName in ok }.distinctBy { it.packageName } } }
        AppPickerDialog(if (players.isEmpty()) "Brak odtwarzaczy, które da się załadować w tle" else "Domyślny odtwarzacz", players, onClose = { mediaPick = false }) { key ->
            val pkg = android.content.ComponentName.unflattenFromString(key)?.packageName.orEmpty()
            Prefs.mediaDefault = pkg; mediaDefault = pkg; MediaHub.defaultChanged(); mediaPick = false
        }
    }
    if (phraseDlg) HotwordPhraseDialog { phraseDlg = false; phrase = Prefs.hotwordPhrase }
    var tokenLimit by remember { mutableStateOf(Prefs.aiTokenLimit) }
    val ttsEngine = Prefs.ttsEngine
    var aiTab by remember { mutableStateOf(Prefs.aiTab.coerceIn(0, AI_TABS.size - 1)) }
    var elevenModel by remember { mutableStateOf(Prefs.elevenModel) }
    var elevenPaused by remember { mutableStateOf(Speech.elevenPaused()) }
    var voicePause by remember { mutableStateOf(Prefs.voicePause.coerceIn(0, 2)) }
    // zużycie znaków ElevenLabs: pobierane przy wejściu w zakładkę „Głos” (null = jeszcze nie ma, tekst = błąd)
    var elevenUsage by remember { mutableStateOf<Speech.ElevenUsage?>(null) }
    var elevenUsageErr by remember { mutableStateOf<String?>(null) }
    var elevenUsageTick by remember { mutableStateOf(0) }
    var group by remember { mutableStateOf(Prefs.settingsGroup.coerceIn(0, SETTINGS_GROUPS.size - 1)) }
    LaunchedEffect(group, aiTab, tick, elevenUsageTick) {
        if (SETTINGS_GROUPS.getOrNull(group)?.first != "Asystent AI" || aiTab != 1 || Prefs.elevenKey.isBlank()) return@LaunchedEffect
        try {
            elevenUsage = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Speech.elevenUsage() }
            elevenUsageErr = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            elevenUsageErr = e.message ?: e.javaClass.simpleName
        }
    }

    Sheet("Ustawienia", onClose, widthFraction = 0.94f) {
        Row(Modifier.fillMaxSize()) {
            // menu grup po lewej; pokrętłem iDrive najpierw wybierasz grupę, potem kafelek
            Column(Modifier.width(d(400)).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(d(10))) {
                SETTINGS_GROUPS.forEachIndexed { i, (title, icon) ->
                    val on = i == group
                    Row(
                        Modifier.fillMaxWidth().kokpitSurface(d(18), fill = on, active = on)
                            .combinedClickable(onClick = { group = i; Prefs.settingsGroup = i })
                            .padding(horizontal = d(22), vertical = d(18)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, tint = if (on) LocalTheme.current.activeText else Accent, modifier = Modifier.size(d(32)))
                        Spacer(Modifier.width(d(16)))
                        Text(title, color = if (on) LocalTheme.current.activeText else Txt, fontSize = s(24), fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("Kokpit F11 0.3.46", color = Dim, fontSize = s(18), modifier = Modifier.padding(start = d(22), top = d(10)))
            }
            Spacer(Modifier.width(d(26)))
            LazyVerticalGrid(
                GridCells.Adaptive(d(440)),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(d(14)),
                horizontalArrangement = Arrangement.spacedBy(d(14)),
            ) {
                when (group) {
                    0 -> {
                items(Themes.all, key = { "theme-" + it.id }) { t ->
                    ThemeTile(t, selected = themeState.value.id == t.id) {
                        themeState.value = t
                        Prefs.theme = t.id
                    }
                }
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(d(14)), modifier = Modifier.padding(top = d(6))) {
                        listOf(false to "Ciemny", true to "Jasny").forEach { (light, label) ->
                            val on = LightMode.on == light
                            Row(
                                Modifier.kokpitSurface(d(18), active = on).combinedClickable(onClick = { LightMode.set(light) })
                                    .padding(horizontal = d(26), vertical = d(16)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(if (light) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, null,
                                    tint = if (on) LocalTheme.current.activeText else Accent, modifier = Modifier.size(d(30)))
                                Spacer(Modifier.width(d(12)))
                                Text("Tryb $label".lowercase().replaceFirstChar { it.uppercase() }, color = if (on) LocalTheme.current.activeText else Txt, fontSize = s(22))
                            }
                        }
                    }
                }
                item {
                    val own = CarPhoto.image.value != null
                    SettingTile(Icons.Outlined.DirectionsCar, "Zdjęcie auta", if (own) "Własne – dotknij, aby wybrać inne" else "Wbudowane – dotknij, aby wgrać własne (najlepiej PNG bez tła)") { act.pickCarPhoto() }
                }
                if (CarPhoto.image.value != null) item { SettingTile(Icons.Outlined.RestartAlt, "Wbudowane zdjęcie auta", "Usuwa własne zdjęcie") { CarPhoto.clear(act) } }
                val c = ThemeCustoms.current()
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text("Dostosuj: ${themeState.value.name}", color = Txt, fontSize = s(24), fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = d(14)))
                }
                fun colorSub(v: Long?) = if (v == null) "Jak w wyglądzie" else "Własny kolor"
                item { SettingTile(Icons.Outlined.AutoAwesome, "Kolor poświaty", colorSub(c.glow) + " – tło, krawędzie, blask pod autem") { onCustom(CustomField.GLOW) } }
                item { SettingTile(Icons.Outlined.Wallpaper, "Kolor tła", colorSub(c.screen)) { onCustom(CustomField.SCREEN) } }
                item { SettingTile(Icons.Outlined.Palette, "Kolor akcentu", colorSub(c.accent) + " – zaznaczenie, przyciski, ikony") { onCustom(CustomField.ACCENT) } }
                item { SettingTile(Icons.Outlined.TextFields, "Krój pisma", Fonts.all.firstOrNull { it.first == c.font }?.second ?: "Domyślny") { onCustom(CustomField.FONT) } }
                item { SettingTile(Icons.Outlined.FormatSize, "Rozmiar pisma", "${(c.fontScale * 100).toInt()} %") { onCustom(CustomField.SIZE) } }
                if (!c.isDefault) item { SettingTile(Icons.Outlined.RestartAlt, "Przywróć wygląd", "Usuwa zmiany dla „${themeState.value.name}”") { ThemeCustoms.set(themeState.value.id, ThemeCustom()) } }
                    }
                    1 -> {
                if (Radio.witstek) item { SettingTile(Icons.Outlined.Bluetooth, "Bluetooth radia", "Parowanie telefonu, lista urządzeń") { openRadioBluetooth(act) } }
                if (Radio.witstek) item { SettingTile(Icons.Outlined.Tune, "Ustawienia radia Witstek", "Dźwięk, system, nawigacja; fabryczne z PIN-em 8888") { openRadioSettings(act) } }
                item {
                    SettingTile(Icons.Outlined.Memory, "Rodzaj radia", Radio.describe()) {
                        Prefs.radioMode = Radio.nextMode(); Backup.restart(act)
                    }
                }
                item { SettingTile(Icons.Outlined.Settings, "Ustawienia Androida", "Wi-Fi, Bluetooth, aplikacje") { open(Settings.ACTION_SETTINGS) } }
                item { SettingTile(Icons.Outlined.Home, "Ekran główny", "Wybierz „Kokpit F11” jako domyślny launcher") { open(Settings.ACTION_HOME_SETTINGS) } }
                if (!locOn) item { SettingTile(Icons.Outlined.MyLocation, "Lokalizacja", "Potrzebna do prędkości i pogody", on = false) { act.requestLocation() } }
                item { SettingTile(Icons.Outlined.Save, "Eksport ustawień", "Zapisz wszystkie ustawienia Kokpitu do pliku JSON") { backup = BackupAction.EXPORT } }
                item { SettingTile(Icons.Outlined.FolderOpen, "Import ustawień", "Wczytaj ustawienia z pliku JSON – zastąpi obecne") { backup = BackupAction.IMPORT } }
                item { SettingTile(Icons.Outlined.RestartAlt, "Przywróć stan początkowy", "Usuwa wszystkie ustawienia, klucze i rozmowę z asystentem") { backup = BackupAction.RESET } }
                    }
                    2 -> {
                item {
                    val n = GridPages.count.intValue
                    SettingTile(Icons.Outlined.ViewWeek, "Strony ekranu: $n", if (n == 1) "Dotknij, aby dodać stronę po prawej (przewijanie w bok)" else "Przewijanie w bok; dotknij, aby zmienić (1–3)") {
                        val next = if (n >= 3) 1 else n + 1
                        GridPages.count.intValue = next
                        Prefs.gridPages = next
                        // bloki z usuniętych stron znikają (można je dodać ponownie w edycji)
                        act.saveLayout(act.layout.value.filter { it.inBounds })
                    }
                }
                item {
                    val n = GridLevels.count.intValue
                    SettingTile(Icons.Outlined.ViewWeek, "Piętra ekranu: $n", if (n == 1) "Dotknij, aby dodać piętro poniżej (przewijanie w dół)" else "Przewijanie w dół; dotknij, aby zmienić (1–3)") {
                        val next = if (n >= 3) 1 else n + 1
                        GridLevels.count.intValue = next
                        Prefs.gridLevels = next
                        // bloki z usuniętych pięter znikają (można je dodać ponownie w edycji)
                        act.saveLayout(act.layout.value.filter { it.inBounds })
                    }
                }
                item {
                    val def = mediaDefault
                    val name = apps.firstOrNull { it.packageName == def }?.label
                    SettingTile(Icons.Outlined.MusicNote, "Domyślny odtwarzacz: ${name ?: "brak"}",
                        if (def.isEmpty()) "Wybierz aplikację, którą blok Multimedia ma załadować po starcie radia"
                        else "Blok Multimedia ładuje go po starcie radia (nie włącza muzyki); dotknij, aby zmienić") { mediaPick = true }
                }
                if (mediaDefault.isNotEmpty()) item {
                    SettingTile(Icons.Outlined.Close, "Bez domyślnego odtwarzacza", "Blok Multimedia pokazuje tylko to, co gra albo grało ostatnio") {
                        Prefs.mediaDefault = ""; mediaDefault = ""; MediaHub.defaultChanged()
                    }
                }
                item { SettingTile(Icons.Outlined.DashboardCustomize, "Edytuj układ bloków", "Przesuwanie, rozmiar, ukrywanie – tylko na postoju") { onEditLayout() } }
                item { SettingTile(Icons.Outlined.RestartAlt, "Przywróć domyślne skróty", "Zastępuje obecne skróty") { onResetShortcuts(); onClose() } }
                    }
                    3 -> {
                item {
                    SettingTile(Icons.Outlined.Navigation, "Podgląd trasy", if (navOn) "Manewry z Map Google i Waze" else "Zezwól na dostęp do powiadomień", on = navOn) {
                        open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    }
                }
                // aplikacja nawigacji bez zgody na powiadomienia: prowadzi, ale blok Nawigacja nic nie dostaje
                NavListener.blockedApps(act).forEach { (pkg, label) ->
                    item {
                        SettingTile(Icons.Outlined.Navigation, "$label: powiadomienia wyłączone",
                            "Bez nich wskazówki nie pokażą się w bloku Nawigacja. Dotknij i włącz powiadomienia tej aplikacji") {
                            NavListener.openAppNotifications(act, pkg)
                        }
                    }
                }
                item {
                    val auto = remember(tick) { NavPopups.canAuto(act) }
                    var hide by remember { mutableStateOf(Prefs.hideNavPopups) }
                    if (auto) SettingTile(Icons.Outlined.Navigation, "Ukryj wyskakujące komunikaty Map",
                        if (hide) "W czasie nawigacji nic nie wyskakuje z góry – manewry są w bloku Nawigacja" else "Mapy w tle pokazują manewry w okienku u góry", on = hide) {
                        hide = !hide; Prefs.hideNavPopups = hide
                        NavPopups.apply(act, NavState.info.value != null)
                    } else SettingTile(Icons.Outlined.Navigation, "Wyskakujące komunikaty Map",
                        "Dotknij i w powiadomieniach Map przy nawigacji wyłącz „Wyświetlaj na ekranie”") { NavPopups.openSettings(act) }
                }
                item {
                    val key = Prefs.googleKey
                    SettingTile(Icons.Outlined.Key, "Klucz Google Maps",
                        if (key.isBlank()) "Nie wpisano – asystent nie szuka miejsc ani nie zna czasu dojazdu" else "Wpisany: …" + key.takeLast(4) + " – asystent szuka miejsc, zna korki i szuka w YouTube",
                        on = key.isNotBlank()) { onAiField(AiField.GOOGLE_KEY) }
                }
                item { SettingTile(Icons.Outlined.Home, "Adres: Dom", Prefs.home.ifBlank { "z Map Google (zapisany Dom)" }) { onAddress(false) } }
                item { SettingTile(Icons.Outlined.Work, "Adres: Praca", Prefs.work.ifBlank { "z Map Google (zapisana Praca)" }) { onAddress(true) } }
                item { SettingTile(Icons.Outlined.Place, "Trzecie miejsce: " + Prefs.place3Name.ifBlank { "wyłączone" }, Prefs.place3Address.ifBlank { "etykieta wyszukana w Mapach Google" }) { onPlace3() } }
                    }
                    4 -> {
                item {
                    SettingTile(Icons.Outlined.VerticalSplit, "Usługa podzielonego ekranu", if (splitOn) "Włączona" else "Włącz „Kokpit F11 – podzielony ekran” w ułatwieniach dostępu", on = splitOn) {
                        open(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    }
                }
                item { SettingTile(Icons.Outlined.VerticalSplit, "Lewa strona", label(splitLeft)) { onPicker(Dlg.Picker("Lewa strona ekranu") { Prefs.splitLeft = it; splitLeft = it }) } }
                item { SettingTile(Icons.Outlined.VerticalSplit, "Prawa strona", label(splitRight)) { onPicker(Dlg.Picker("Prawa strona ekranu") { Prefs.splitRight = it; splitRight = it }) } }
                    }
                    5 -> {
                item { SettingTile(Icons.Outlined.Videocam, "Kamera na żywo", live.ifBlank { "wyłączona" }, on = live.isNotBlank()) { onCameras() } }
                item {
                    SettingTile(Icons.Outlined.Widgets, "Widżet Xiaomi Cam", if (act.cameraWidgetId.intValue != -1) "Ustawiony (gdy obraz na żywo wyłączony)" else "Brak widżetu") {
                        onClose(); act.addCameraWidget()
                    }
                }
                if (act.cameraWidgetId.intValue != -1) item { SettingTile(Icons.Outlined.Delete, "Usuń widżet kamery", "Blok kamery wróci do wyboru") { act.removeCameraWidget() } }
                    }
                    6 -> {
                item {
                    var on by remember { mutableStateOf(Prefs.obd) }
                    val st by Obd.state
                    SettingTile(
                        Icons.Outlined.Speed, "Dane silnika (OBD)",
                        when {
                            !on -> "Obroty, temperatury, doładowanie i usterki z modułu OBD (Bluetooth)"
                            st.connected -> "Połączono z modułem – klocki „Silnik” i „Jazda” w oknie Widżety"
                            else -> st.note.ifEmpty { "Łączę z modułem OBD…" }
                        },
                        on = on,
                    ) {
                        on = !on; Prefs.obd = on
                        // zgoda na Bluetooth (Android 12+) pytana przy włączaniu
                        Thread {
                            if (on && android.os.Build.VERSION.SDK_INT >= 31 && Prefs.obdTcp.isBlank()) act.requestPermissionsBlocking(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT))
                            Obd.sync(act)
                        }.start()
                    }
                }
                if (Prefs.obd) item {
                    // moc chwilowa jest szacowana z krzywej momentu wybranego silnika; dotknięcie wybiera następny
                    var spec by remember { mutableStateOf(Prefs.engineSpec) }
                    val i = Obd.ENGINES.indexOfFirst { "${it.second}/${it.third}" == spec }
                    SettingTile(
                        Icons.Outlined.Speed, "Silnik do wskaźnika mocy",
                        if (spec.isEmpty()) "Moc chwilowa nie jest pokazywana – dotknij, żeby wybrać silnik"
                        else (Obd.ENGINES.getOrNull(i)?.let { "${it.first}: ${it.second} KM, ${it.third} Nm" } ?: spec) + " – dotknij, żeby zmienić; moc to szacunek",
                        on = spec.isNotEmpty(),
                    ) {
                        spec = if (i == Obd.ENGINES.size - 1) "" else Obd.ENGINES[i + 1].let { "${it.second}/${it.third}" }
                        Prefs.engineSpec = spec
                    }
                }
                if (Prefs.obd) item {
                    var on by remember { mutableStateOf(Prefs.obdContext) }
                    SettingTile(
                        Icons.Outlined.SmartToy, "Dane silnika dla asystenta",
                        if (on) "Przy każdym pytaniu asystent dostaje bieżące dane i usterki – sam wspomni, gdy coś jest nie tak"
                        else "Asystent sprawdza dane silnika tylko wtedy, gdy o nie zapytasz",
                        on = on,
                    ) { on = !on; Prefs.obdContext = on }
                }
                item {
                    SettingTile(
                        Icons.Outlined.Speed, "Prędkościomierz: " + if (speedDial.value) "tarczowy" else "cyfrowy",
                        "Jak blok auta pokazuje prędkość – dotknij, aby zmienić", on = speedDial.value,
                    ) { speedDial.value = !speedDial.value; Prefs.speedDial = speedDial.value }
                }
                if (Radio.witstek) {
                    item {
                        SettingTile(Icons.Outlined.Warning, "Ostrzeżenie „Zapnij pasy”", if (beltOn.value) "Gdy kierowca jedzie bez zapiętego pasa" else "Ostrzega zestaw wskaźników BMW", on = beltOn.value) {
                            beltOn.value = !beltOn.value; Prefs.beltWarn = beltOn.value
                        }
                    }
                    item {
                        var rv by remember { mutableStateOf(Prefs.reverseView) }
                        val kokpit = rv == "kokpit"
                        val overlay = android.provider.Settings.canDrawOverlays(act)
                        SettingTile(
                            Icons.Outlined.Videocam, "Widok cofania",
                            if (!kokpit) "Oryginalny (ekran BMW)"
                            else if (!overlay) "Kokpit – włącz „wyświetlanie nad innymi”, inaczej widok się nie otworzy"
                            else "Kokpit: kamera i czujniki; wymaga dzienników radia",
                            on = kokpit,
                        ) {
                            rv = if (kokpit) "" else "kokpit"; Prefs.reverseView = rv
                            if (rv == "kokpit" && act.checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                                act.requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 0)
                        }
                    }
                    item {
                        var mode by remember { mutableStateOf(Prefs.phoneButton) }
                        val kokpit = mode == "kokpit"
                        SettingTile(
                            Icons.Outlined.Phone, "Przycisk telefonu",
                            if (kokpit) "Otwiera Telefon Kokpit (rozmowy przez Bluetooth radia)"
                            else "Otwiera ekran iDrive (rozmowy w BMW)",
                            on = kokpit,
                        ) {
                            mode = if (kokpit) "idrive" else "kokpit"; Prefs.phoneButton = mode
                        }
                    }
                    item {
                        var on by remember { mutableStateOf(Prefs.echo) }
                        SettingTile(
                            Icons.Outlined.NoiseAware, "Usuwanie echa w rozmowie",
                            if (on) "Włączone – rozmówca nie słyszy siebie (program z prawami systemu)"
                            else "Rozmowa jak zwykle (rozmówca może słyszeć echo swojego głosu)",
                            on = on,
                        ) {
                            on = !on; Echo.setEnabled(act, on)
                        }
                    }
                    item {
                        var on by remember { mutableStateOf(Prefs.canLogs) }
                        SettingTile(Icons.Outlined.DataUsage, "Dane auta z dzienników radia",
                            if (on) "Paliwo, bieg, temperatura, telefon → iDrive. Android pyta o zgodę po starcie Kokpitu"
                            else "Bez pytania o zgodę – zostają tylko drzwi i prędkość", on = on) {
                            on = !on; Prefs.canLogs = on; CanSource.logsChanged()
                        }
                    }
                }
                item { SettingTile(Icons.Outlined.PlayCircle, "Pokaz danych auta", if (demo) "Paliwo i drzwi to dane przykładowe" else "Paliwo i drzwi z modułu CAN radia", on = demo) { onDemo(!demo) } }
                    }
                    9 -> {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text("Jeśli warunek jest spełniony, asystent mówi albo robi to, co wpiszesz. Liczby Kokpit sprawdza sam co 30 s, Slack co minutę. Kamera: asystent dostaje zdjęcie w wybranym momencie i odzywa się tylko, gdy jest co zgłosić.",
                        color = Dim, fontSize = s(20), modifier = Modifier.padding(bottom = d(4)))
                }
                items(Rules.list.size) { i ->
                    val r = Rules.list[i]
                    SettingTile(Icons.Outlined.Bolt, r.summary(), if (r.complete()) r.text.replace('\n', ' ').take(90) else "Niepełna – dotknij, aby uzupełnić", on = r.on) { editRule = r to false }
                }
                item { SettingTile(Icons.Outlined.Add, "Dodaj regułę", "Np. paliwo mniej niż 10 l, nowa usterka silnika, nieodebrane połączenie, termin za 15 minut, otwarta furtka na kamerze") { editRule = Rule(id = System.currentTimeMillis()) to true } }
                    }
                    8 -> {
                item {
                    SettingTile(Icons.Outlined.Key, "Tuya Access ID", if (Prefs.tuyaId.isBlank()) "Nie wpisano – platform.tuya.com, projekt „Kokpit F11”" else "Wpisany: …" + Prefs.tuyaId.takeLast(4), on = Prefs.tuyaId.isNotBlank()) {
                        onAiField(AiField.TUYA_ID)
                    }
                }
                item {
                    SettingTile(Icons.Outlined.Key, "Tuya Access Secret", if (Prefs.tuyaSecret.isBlank()) "Nie wpisano" else "Wpisany: …" + Prefs.tuyaSecret.takeLast(4), on = Prefs.tuyaSecret.isNotBlank()) {
                        onAiField(AiField.TUYA_SECRET)
                    }
                }
                item {
                    val sens by Tuya.sensor.collectAsState()
                    val scope = rememberCoroutineScope()
                    SettingTile(Icons.Outlined.Thermostat, "Czujnik temperatury w domu",
                        when {
                            sensorPref == "-" -> "Bez czujnika – temperatura z klimatyzatora. Dotknij, aby zmienić"
                            sens != null -> "${sens!!.name}: ${sens!!.temp ?: "?"} °C. Dotknij, aby zmienić"
                            else -> "Sam wybiera („T & H Sensor”). Dotknij, aby zmienić"
                        }, on = sensorPref != "-") {
                        scope.launch {
                            val ids = listOf("") + Tuya.sensorList().map { it.first } + "-"
                            val cur = if (sensorPref.isBlank()) "" else sensorPref
                            sensorPref = ids[(ids.indexOf(cur).coerceAtLeast(0) + 1) % ids.size]
                            Prefs.tuyaSensor = sensorPref
                            Tuya.sensor.value = null
                            Tuya.refresh()
                        }
                    }
                }
                item {
                    SettingTile(Icons.Outlined.AcUnit, "Klimatyzator", Prefs.tuyaDeviceName.ifBlank { if (Tuya.configured) "Wykryty przy pierwszym odczycie" else "Najpierw klucze Tuya" }) {
                        Tuya.reset()
                    }
                }
                item {
                    val exp = Anycubic.tokenExpires()
                    val date = exp?.let { java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("pl", "PL")).format(java.util.Date(it)) }
                    SettingTile(Icons.Outlined.Print, "Drukarka Anycubic: token",
                        when {
                            Prefs.anycubicToken.isBlank() -> "Nie wpisano – token z Anycubic Slicer Next (blok „Drukarka”)"
                            exp != null && exp < System.currentTimeMillis() -> "Token wygasł $date – wklej nowy"
                            date != null -> "Wpisany, ważny do $date"
                            else -> "Wpisany: …" + Prefs.anycubicToken.takeLast(4)
                        }, on = Prefs.anycubicToken.isNotBlank()) { onAiField(AiField.ANYCUBIC_TOKEN) }
                }
                item {
                    val scope = rememberCoroutineScope()
                    var printers by remember { mutableStateOf<List<Pair<Long, String>>?>(null) }
                    val st by Anycubic.status
                    SettingTile(Icons.Outlined.Print, "Drukarka",
                        st?.name?.let { "$it. Dotknij, aby wybrać inną z konta" } ?: if (Anycubic.configured) "Pierwsza z konta Anycubic" else "Najpierw token") {
                        if (!Anycubic.configured) return@SettingTile
                        scope.launch {
                            val list = printers ?: withContext(Dispatchers.IO) { runCatching { Anycubic.printers() }.getOrDefault(emptyList()) }.also { printers = it }
                            if (list.isEmpty()) return@launch
                            val cur = list.indexOfFirst { it.first.toString() == Prefs.anycubicPrinter }
                            Prefs.anycubicPrinter = list[(cur + 1) % list.size].first.toString()
                            Anycubic.status.value = null
                            withContext(Dispatchers.IO) { Anycubic.refresh(force = true) }
                        }
                    }
                }
                    }
                    7 -> {
                val claude = aiProvider == Assistant.ANTHROPIC
                // zakładki: kafelków asystenta jest dużo, więc są podzielone na cztery grupy
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(d(12))) {
                        AI_TABS.forEachIndexed { i, (title, icon) ->
                            val on = i == aiTab
                            Row(
                                Modifier.kokpitSurface(d(16), fill = on, active = on)
                                    .combinedClickable(onClick = { aiTab = i; Prefs.aiTab = i })
                                    .padding(horizontal = d(22), vertical = d(14)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(icon, null, tint = if (on) LocalTheme.current.activeText else Accent, modifier = Modifier.size(d(28)))
                                Spacer(Modifier.width(d(12)))
                                Text(title, color = if (on) LocalTheme.current.activeText else Txt, fontSize = s(22), fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                            }
                        }
                    }
                }
                when (aiTab) {
                    // ---- Rozmowa: dostawca, klucz, model, instrukcje, limit
                    0 -> {
                item {
                    SettingTile(Icons.Outlined.SmartToy, "Dostawca: " + if (claude) "Anthropic (Claude)" else "OpenAI", "Dotknij, aby zmienić na " + if (claude) "OpenAI" else "Anthropic (Claude)") {
                        aiProvider = if (claude) Assistant.OPENAI else Assistant.ANTHROPIC
                        Prefs.aiProvider = aiProvider
                        Assistant.reset()
                    }
                }
                item {
                    val key = if (claude) Prefs.anthropicKey else Prefs.openaiKey
                    SettingTile(Icons.Outlined.Key, "Klucz API " + if (claude) "Anthropic" else "OpenAI",
                        if (key.isBlank()) (if (claude) "Nie wpisano – console.anthropic.com" else "Nie wpisano – platform.openai.com") else "Wpisany: …" + key.takeLast(4),
                        on = key.isNotBlank()) { onAiField(if (claude) AiField.ANTHROPIC_KEY else AiField.OPENAI_KEY) }
                }
                item {
                    SettingTile(Icons.Outlined.Tune, "Model", if (claude) Prefs.anthropicModel else Prefs.openaiModel) {
                        onAiField(if (claude) AiField.ANTHROPIC_MODEL else AiField.OPENAI_MODEL)
                    }
                }
                item {
                    val own = Prefs.aiInstructions.trim()
                    SettingTile(Icons.Outlined.EditNote, "Instrukcje dla asystenta",
                        if (own.isEmpty()) "Np. jak ma się do Ciebie zwracać, jakim tonem mówić" else own.replace('\n', ' ').take(80)) { onInstructions() }
                }
                item {
                    SettingTile(Icons.Outlined.DataUsage, "Limit rozmowy: ${tokensText(tokenLimit.toLong())} tokenów",
                        "Po przekroczeniu limitu zaczyna się nowa rozmowa, a stara zostaje na liście do odczytu. Teraz: ${tokensText(Assistant.tokens.value)}. Dotknij, aby zmienić") {
                        val all = listOf(50_000, 100_000, 200_000, 500_000, 800_000)
                        tokenLimit = all[(all.indexOf(tokenLimit) + 1) % all.size]; Prefs.aiTokenLimit = tokenLimit
                    }
                }
                item { SettingTile(Icons.Outlined.RestartAlt, "Nowa rozmowa", "Dotychczasowa zostaje na liście rozmów (duże okno asystenta)") { Assistant.reset() } }
                item {
                    val n = Notes.items.size
                    SettingTile(Icons.Outlined.StickyNote2, "Notes asystenta: " + if (n == 0) "pusty" else "$n",
                        if (n == 0) "Powiedz „zapamiętaj, że…” – asystent zapisze to i będzie pamiętał w każdej rozmowie" else Notes.items.last().text.take(80)) { onNotes() }
                }
                    }
                    // ---- Głos: czytanie odpowiedzi, wybór głosu, ElevenLabs
                    1 -> {
                item {
                    SettingTile(Icons.Outlined.RecordVoiceOver, "Czytaj odpowiedzi na głos", if (aiSpeak) "Odpowiedzi czytane po polsku" else "Odpowiedzi tylko na ekranie", on = aiSpeak) {
                        aiSpeak = !aiSpeak; Prefs.aiSpeak = aiSpeak
                    }
                }
                item {
                    val paused = elevenPaused
                    SettingTile(Icons.Outlined.GraphicEq, "Głos: " + when (ttsEngine) {
                        Speech.OPENAI -> "OpenAI (${Prefs.openaiVoice})"
                        Speech.ELEVEN -> "ElevenLabs (${Prefs.elevenVoiceName.ifBlank { "pierwszy z konta" }})"
                        else -> "Google w radiu"
                    }, when {
                        ttsEngine == Speech.ELEVEN && Prefs.elevenKey.isBlank() -> "Brak klucza ElevenLabs – czyta głos Google w radiu"
                        ttsEngine == Speech.ELEVEN && paused -> "Limit ElevenLabs wyczerpany – do " +
                            java.text.SimpleDateFormat("HH:mm", java.util.Locale("pl", "PL")).format(java.util.Date(Prefs.elevenPausedUntil)) + " czyta głos Google w radiu"
                        ttsEngine == Speech.SYSTEM -> "Dotknij, aby wybrać głos Google, OpenAI albo ElevenLabs"
                        else -> "Płatny według długości tekstu. Dotknij, aby wybrać inny"
                    }) { onVoices() }
                }
                item {
                    val key = Prefs.elevenKey
                    SettingTile(Icons.Outlined.Key, "Klucz ElevenLabs",
                        if (key.isBlank()) "Nie wpisano – elevenlabs.io → Developers → API Keys" else "Wpisany: …" + key.takeLast(4),
                        on = key.isNotBlank()) { onAiField(AiField.ELEVEN_KEY) }
                }
                if (Prefs.elevenKey.isNotBlank()) item {
                    val idx = Speech.ELEVEN_MODELS.indexOfFirst { it.first == elevenModel }.coerceAtLeast(0)
                    SettingTile(Icons.Outlined.Tune, "Model ElevenLabs: " + Speech.ELEVEN_MODELS[idx].second,
                        listOf("Najmniejsze opóźnienie – dobry do auta", "Lepsza intonacja, odpowiada wolniej", "Najbardziej żywy, z emocjami (śmiech, westchnienie, szept…), najwolniejszy")[idx] + ". Dotknij, aby zmienić") {
                        elevenModel = Speech.ELEVEN_MODELS[(idx + 1) % Speech.ELEVEN_MODELS.size].first; Prefs.elevenModel = elevenModel
                    }
                }
                if (Prefs.elevenKey.isNotBlank()) item {
                    val u = elevenUsage
                    val err = elevenUsageErr
                    fun n(v: Long) = String.format(java.util.Locale("pl", "PL"), "%,d", v)
                    SettingTile(Icons.Outlined.DataUsage,
                        when {
                            u != null -> "ElevenLabs: zostało ${n((u.limit - u.used).coerceAtLeast(0))} znaków"
                            err != null -> "ElevenLabs: zużycie nieznane"
                            else -> "ElevenLabs: sprawdzam zużycie…"
                        },
                        when {
                            u != null -> "Wykorzystano ${n(u.used)} z ${n(u.limit)}" + (if (u.resetAt > 0) " · odnowienie " +
                                java.text.SimpleDateFormat("d MMMM", java.util.Locale("pl", "PL")).format(java.util.Date(u.resetAt)) else "") + ". Dotknij, aby odświeżyć"
                            err != null && "permission" in err -> "Klucz nie ma uprawnienia „User: Read” – włącz je w elevenlabs.io → API Keys i dotknij tutaj"
                            err != null -> "$err. Dotknij, aby spróbować ponownie"
                            else -> "Liczba znaków w bieżącym okresie rozliczeniowym"
                        }) { elevenUsageTick++ }
                }
                if (elevenPaused) item {
                    SettingTile(Icons.Outlined.RestartAlt, "Spróbuj ElevenLabs ponownie", "Limit mógł się już odnowić albo doładowałeś konto") {
                        Prefs.elevenPausedUntil = 0; elevenPaused = false
                    }
                }
                    }
                    // ---- Hasło i mikrofon
                    2 -> {
                item {
                    val names = listOf("nie czeka", "czeka krótko", "czeka dłużej")
                    SettingTile(Icons.Outlined.Hearing, "Pauza w zdaniu: " + names[voicePause],
                        listOf("Okienko asystenta wysyła pytanie przy pierwszej pauzie", "Po pauzie słucha jeszcze ok. 2,5 s, czy mówisz dalej",
                            "Po pauzie słucha jeszcze ok. 4 s – dla wolniejszej mowy; odpowiedź przychodzi później")[voicePause] + ". Dotknij, aby zmienić") {
                        voicePause = (voicePause + 1) % 3; Prefs.voicePause = voicePause
                    }
                }
                item {
                    val overlay = android.provider.Settings.canDrawOverlays(act)
                    SettingTile(Icons.Outlined.Mic, "Hasło głosowe („OK BMW”)",
                        when {
                            !hotword -> "Wyłączone – nie zużywa mikrofonu ani procesora"
                            !overlay -> "Włączone, ale brak zgody „Wyświetlanie nad innymi” – dotknij"
                            else -> "Słucha w radiu, bez internetu (także przy muzyce); trochę obciąża procesor"
                        }, on = hotword) {
                        if (hotword && !overlay) {
                            runCatching { act.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + act.packageName))) }
                            return@SettingTile
                        }
                        if (hotword) {
                            hotword = false; Prefs.hotword = false; Hotword.sync(act)
                        } else if (!Hotword.hasModel(act)) {
                            android.widget.Toast.makeText(act, "Ta wersja Kokpitu nie ma modelu mowy", android.widget.Toast.LENGTH_LONG).show()
                        } else act.requestMic { ok ->
                            if (ok) {
                                hotword = true; Prefs.hotword = true; Hotword.sync(act)
                                if (!android.provider.Settings.canDrawOverlays(act)) {
                                    android.widget.Toast.makeText(act, "Zezwól Kokpitowi na wyświetlanie nad innymi aplikacjami – inaczej „OK BMW” zadziała tylko na ekranie Kokpitu", android.widget.Toast.LENGTH_LONG).show()
                                    runCatching { act.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + act.packageName))) }
                                }
                            } else android.widget.Toast.makeText(act, "Bez mikrofonu hasło nie zadziała", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }
                if (hotword) item {
                    SettingTile(Icons.Outlined.Memory, "Silnik hasła: " + engine.title, engine.desc + ". Dotknij, aby zmienić") {
                        engine = WakeEngine.entries[(engine.ordinal + 1) % WakeEngine.entries.size]
                        Prefs.hotwordEngine = engine.id
                        Hotword.reload(act)
                    }
                }
                if (hotword && engine == WakeEngine.PORCUPINE) item {
                    val key = Prefs.picovoiceKey
                    SettingTile(Icons.Outlined.Key, "Porcupine: klucz AccessKey",
                        if (key.isBlank()) "Nie wpisano – darmowe konto na console.picovoice.ai" else "Wpisany: …" + key.takeLast(4),
                        on = key.isNotBlank()) { onAiField(AiField.PICOVOICE_KEY) }
                }
                if (hotword && engine == WakeEngine.PORCUPINE) item {
                    val lang = PorcupineSetup.LANGS.firstOrNull { it.first == porcupineLang } ?: PorcupineSetup.LANGS[0]
                    SettingTile(Icons.Outlined.Language, "Porcupine: model " + lang.second.substringBefore(" ("),
                        "Polskiego nie ma; " + lang.second.substringAfter("(", "").removeSuffix(")") + ". Dotknij, aby zmienić") {
                        val i = PorcupineSetup.LANGS.indexOfFirst { it.first == porcupineLang }
                        porcupineLang = PorcupineSetup.LANGS[(i + 1) % PorcupineSetup.LANGS.size].first
                        Prefs.porcupineLang = porcupineLang
                        porcupineNote = ""
                        Hotword.reload(act)
                    }
                }
                if (hotword && engine == WakeEngine.PORCUPINE) item {
                    SettingTile(Icons.Outlined.EditNote, "Porcupine: hasła „" + Prefs.porcupinePhrases + "”",
                        "Pisane w języku modelu, po przecinku. Dotknij, aby zmienić") { onAiField(AiField.PORCUPINE_PHRASES) }
                }
                if (hotword && engine == WakeEngine.PORCUPINE) item {
                    val scope = rememberCoroutineScope()
                    val ready = remember(porcupineNote, porcupineLang) { PorcupineSetup.ready(act) }
                    SettingTile(Icons.Outlined.Download, "Porcupine: przygotuj hasła",
                        porcupineNote.ifEmpty { if (ready) "Gotowe – hasła są w radiu" else "Uczy hasła na serwerze Picovoice (potrzebny internet). Dotknij" },
                        on = ready) {
                        porcupineNote = "Uczę hasła…"
                        scope.launch {
                            porcupineNote = withContext(Dispatchers.IO) { PorcupineSetup.prepare(act) }
                            Hotword.reload(act)
                        }
                    }
                }
                if (hotword) item {
                    val names = listOf("niska – tylko wyraźne „OK BMW”", "średnia", "wysoka – reaguje łatwiej, częściej sam się włącza")
                    SettingTile(Icons.Outlined.Tune, "Czułość hasła: " + names[hotwordSens].substringBefore(" –"),
                        names[hotwordSens].substringAfter("– ", "Dotknij, aby zmienić")) {
                        hotwordSens = (hotwordSens + 1) % 3; Prefs.hotwordSens = hotwordSens
                    }
                }
                if (hotword && (engine == WakeEngine.VOSK || engine == WakeEngine.BOTH)) item {
                    val nt by Hotword.note
                    SettingTile(Icons.Outlined.EditNote, "Hasło: „" + (phrase.ifBlank { "ok bmw" }) + "”",
                        nt.ifEmpty { "Dotknij, aby wpisać własne hasło" }) { phraseDlg = true }
                }
                if (hotword) item {
                    SettingTile(Icons.Outlined.Mic, "Mikrofon: " + Hotword.MIC_MODES[micMode].first,
                        Hotword.MIC_MODES[micMode].second + ". Dotknij, aby zmienić") {
                        micMode = (micMode + 1) % Hotword.MIC_MODES.size; Prefs.micMode = micMode; Hotword.restart()
                    }
                }
                if (hotword) item {
                    SettingTile(Icons.Outlined.GraphicEq, "Wzmocnienie mikrofonu",
                        if (micGain) "Samo podgłaśnia cichy głos (mikrofon daleko)" else "Wyłączone – dźwięk bez zmian", on = micGain) {
                        micGain = !micGain; Prefs.micGain = micGain; Hotword.restart()
                    }
                }
                if (hotword) item {
                    // podgląd na żywo: czy radio słyszy i co rozpoznaje
                    val st by Hotword.status
                    val lv by Hotword.level
                    val gn by Hotword.gain
                    val hd by Hotword.heard
                    val sc by Hotword.score
                    val what = when (engine) {
                        WakeEngine.OWW -> " · wynik hasła ${(sc * 100).toInt()}%"
                        WakeEngine.PORCUPINE -> ""
                        else -> (if (hd.isEmpty()) " · powiedz hasło" else " · słyszę: $hd") +
                            if (engine == WakeEngine.BOTH) " · wynik ${(sc * 100).toInt()}%" else ""
                    }
                    SettingTile(Icons.Outlined.Hearing, "Test mikrofonu: $st",
                        "Głośność ${(lv * 100).toInt()}% · wzmocnienie ×${"%.0f".format(gn)}" + what) {
                        Hotword.restart()
                    }
                }
                    }
                    // ---- Dostępy: Slack i przełączniki tego, z czego asystent może korzystać
                    else -> {
                item {
                    val token = Prefs.slackToken
                    SettingTile(Icons.Outlined.Key, "Slack",
                        if (token.isBlank()) "Nie połączono – wklej User OAuth Token (xoxp-…)" else "Połączono: …" + token.takeLast(4),
                        on = token.isNotBlank()) { onAiField(AiField.SLACK_TOKEN) }
                }
                // YouTube: klient OAuth z projektu Google właściciela i logowanie konta kodem z telefonu
                item {
                    val id = Prefs.ytClientId
                    SettingTile(Icons.Outlined.Key, "YouTube: identyfikator klienta",
                        if (id.isBlank()) "Nie wpisano – potrzebny tylko do logowania konta (playlisty, subskrypcje)" else "Wpisany: " + id.take(8) + "…",
                        on = id.isNotBlank()) { onAiField(AiField.YT_CLIENT_ID) }
                }
                item {
                    val sec = Prefs.ytClientSecret
                    SettingTile(Icons.Outlined.Key, "YouTube: sekret klienta",
                        if (sec.isBlank()) "Nie wpisano" else "Wpisany: …" + sec.takeLast(4),
                        on = sec.isNotBlank()) { onAiField(AiField.YT_CLIENT_SECRET) }
                }
                item {
                    val v by YouTubeApi.version
                    var login by remember { mutableStateOf(false) }
                    val signed = v >= 0 && YouTubeApi.signedIn
                    SettingTile(Icons.Outlined.PlayCircle, "Konto YouTube",
                        when {
                            signed -> "Zalogowane – asystent zna Twoje playlisty, polubione i subskrypcje. Dotknij, aby wylogować"
                            !YouTubeApi.hasClient -> "Najpierw wpisz identyfikator i sekret klienta"
                            else -> "Niezalogowane – dotknij, a Kokpit pokaże kod do wpisania na telefonie"
                        }, on = signed) {
                        if (signed) { YouTubeApi.signOut(); Assistant.reset() } else if (YouTubeApi.hasClient) login = true
                    }
                    if (login) YouTubeLoginDialog { login = false }
                }
                // dostępy: każdy włącza/wyłącza dotknięciem (zmiana zaczyna nową rozmowę)
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text("Dostępy asystenta – dotknij, aby zablokować albo odblokować", color = Dim, fontSize = s(20),
                        modifier = Modifier.padding(top = d(14), bottom = d(4)))
                }
                item {
                    val mcpVersion by Mcp.version
                    val n = remember(mcpVersion) { Mcp.servers().size }
                    SettingTile(Icons.Outlined.Hub, "Serwery MCP: " + if (n == 0) "brak" else "$n",
                        if (n == 0) "Dodatkowe narzędzia dla asystenta z własnego serwera (adres i klucz)" else "Narzędzi: ${remember(mcpVersion) { Mcp.tools().size }}. Dotknij, aby dodać, usunąć albo sprawdzić połączenie") { onMcp() }
                }
                Access.visible.forEach { g ->
                    item {
                        @Suppress("UNUSED_VARIABLE") val v = Access.version.value
                        val on = Access.enabled(g.id)
                        SettingTile(g.icon, g.title, if (on) g.description else "Zablokowane", on = on) { Access.set(g.id, !on) }
                    }
                }
                    }
                }
                    }
                }
            }
        }
    }
}

/** Grupy ustawień w menu po lewej (kolejność = numery w SettingsDialog). */
private val SETTINGS_GROUPS = listOf(
        "Wygląd" to Icons.Outlined.Palette,
        "Radio i system" to Icons.Outlined.Tune,
        "Ekran" to Icons.Outlined.DashboardCustomize,
        "Nawigacja" to Icons.Outlined.Navigation,
        "Podzielony ekran" to Icons.Outlined.VerticalSplit,
        "Kamera" to Icons.Outlined.Videocam,
        "Auto" to Icons.Outlined.DirectionsCar,
        "Asystent AI" to Icons.Outlined.SmartToy,
        "Dom (Smart Life)" to Icons.Outlined.AcUnit,
        "Reguły" to Icons.Outlined.Bolt,
)

/** Kafelek ustawienia: ikona, tytuł, opis; `on` pokazuje stan przełącznika (Wł./Wył.). */
@Composable
fun SettingTile(icon: ImageVector, title: String, sub: String? = null, on: Boolean? = null, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().height(d(170)).kokpitSurface(d(20))
            .combinedClickable(onClick = onClick).padding(horizontal = d(22), vertical = d(18)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Accent, modifier = Modifier.size(d(34)))
            Spacer(Modifier.weight(1f))
            if (on != null) {
                Text(
                    if (on) "WŁ." else "WYŁ.", color = if (on) Color(0xFF031426) else Dim, fontSize = s(16), fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(d(10))).background(if (on) Accent else Color(0x1FFFFFFF))
                        .padding(horizontal = d(10), vertical = d(3)),
                )
            }
        }
        Spacer(Modifier.height(d(12)))
        Text(title, color = Txt, fontSize = s(24), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = Dim, fontSize = s(18), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = d(4)))
    }
}

/** Kafelek wyglądu z małym podglądem: tło ekranu, blok, kafelek i kafelek wybrany pokrętłem. */
@Composable
fun ThemeTile(t: KokpitTheme, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().kokpitSurface(d(20), active = false)
            .then(if (selected) Modifier.border(d(3), Accent, RoundedCornerShape(d(20))) else Modifier)
            .combinedClickable(onClick = onClick).padding(d(14)),
    ) {
        Box(Modifier.fillMaxWidth().height(d(120)).clip(RoundedCornerShape(d(14))).background(t.screen).padding(d(12))) {
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(d(12))).background(t.block).border(1.dp, t.blockEdge, RoundedCornerShape(d(12))).padding(d(12)),
                horizontalArrangement = Arrangement.spacedBy(d(10)),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(d(10))).background(t.surface).then(t.surfaceEdge?.let { Modifier.border(1.dp, it, RoundedCornerShape(d(10))) } ?: Modifier))
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(d(10))).background(t.selected).border(d(3), t.selectedRing, RoundedCornerShape(d(10))))
                Column(Modifier.weight(1.4f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Text("48", color = Txt, fontSize = s(34), fontWeight = FontWeight.Light,
                        style = t.speed?.let { androidx.compose.ui.text.TextStyle(brush = it) } ?: androidx.compose.ui.text.TextStyle.Default)
                    Box(Modifier.padding(top = d(6)).fillMaxWidth().height(d(8)).clip(RoundedCornerShape(d(4))).background(Color(0x14FFFFFF))) {
                        Box(Modifier.fillMaxWidth(0.6f).fillMaxHeight().background(t.fuel))
                    }
                }
            }
        }
        Spacer(Modifier.height(d(10)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.name, color = Txt, fontSize = s(24), fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Outlined.CheckCircle, "Wybrany", tint = Accent, modifier = Modifier.size(d(30)))
        }
        Text(t.description, color = Dim, fontSize = s(18), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Wybór kamery do podglądu na żywo z serwera aplikacji Xiaomi Cam działającej na radiu. */
@Composable
fun CameraPickerDialog(act: MainActivity, onClose: () -> Unit) {
    val cameras by produceState<List<String>?>(null) { value = XiaomiCamServer.camerasWaking(act) ?: emptyList() }
    Sheet("Kamera na żywo", onClose, widthFraction = 0.5f) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(d(14))) {
            when {
                cameras == null -> Text("Szukam kamer w Xiaomi Cam…", color = Dim, fontSize = s(24))
                cameras!!.isEmpty() -> {
                    Text("Nie widzę kamer z Xiaomi Cam. Otwórz Xiaomi Cam, dodaj kamerę i w jej menu włącz „Obraz dla innych aplikacji w tle”, potem wróć tutaj.", color = Dim, fontSize = s(24))
                    MenuRow("Otwórz Xiaomi Cam") { Apps.launch(act, MainActivity.XIAOMI_CAM) }
                }
                else -> cameras!!.forEach { name ->
                    MenuRow(name, if (name == act.liveCamera.value) "wybrana" else null) { act.setLiveCamera(name); onClose() }
                }
            }
            if (act.liveCamera.value.isNotBlank()) {
                MenuRow("Wyłącz obraz na żywo", "Pokaż widżet Xiaomi Cam") { act.setLiveCamera(""); onClose() }
            }
        }
    }
}

@Composable
fun AddressDialog(work: Boolean, onClose: () -> Unit) {
    var text by remember { mutableStateOf(if (work) Prefs.work else Prefs.home) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = CardBg,
        title = { Text(if (work) "Adres pracy" else "Adres domu", color = Txt) },
        text = {
            OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text("ul. Przykładowa 1, Warszawa") })
        },
        confirmButton = {
            TextButton(onClick = {
                if (work) Prefs.work = text.trim() else Prefs.home = text.trim()
                onClose()
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Anuluj") } },
    )
}

/** Co zmienia okienko Dostosuj. */
enum class CustomField(val title: String) {
    GLOW("Kolor poświaty"), SCREEN("Kolor tła"), ACCENT("Kolor akcentu"), FONT("Krój pisma"), SIZE("Rozmiar pisma"),
}

/** Dostosuj bieżący wygląd: kolor (próbki), krój albo rozmiar pisma; zmiana widać od razu. */
@Composable
fun CustomizeDialog(field: CustomField, onClose: () -> Unit) {
    val id = themeState.value.id
    val c = ThemeCustoms.current()
    fun save(n: ThemeCustom) = ThemeCustoms.set(id, n)
    Sheet(field.title + " · " + themeState.value.name, onClose) {
        when (field) {
            CustomField.GLOW, CustomField.SCREEN, CustomField.ACCENT -> {
                val current = when (field) { CustomField.GLOW -> c.glow; CustomField.SCREEN -> c.screen; else -> c.accent }
                val list = if (field == CustomField.SCREEN) Swatches.dark else Swatches.bright
                fun pick(v: Long?) = save(when (field) {
                    CustomField.GLOW -> c.copy(glow = v)
                    CustomField.SCREEN -> c.copy(screen = v)
                    else -> c.copy(accent = v)
                })
                LazyVerticalGrid(GridCells.Adaptive(d(150)), verticalArrangement = Arrangement.spacedBy(d(18)), horizontalArrangement = Arrangement.spacedBy(d(18))) {
                    item {
                        Swatch(null, current == null, "Z wyglądu") { pick(null) }
                    }
                    items(list.size) { i -> Swatch(list[i], current == list[i], null) { pick(list[i]) } }
                }
            }
            CustomField.FONT -> LazyVerticalGrid(GridCells.Adaptive(d(440)), verticalArrangement = Arrangement.spacedBy(d(14)), horizontalArrangement = Arrangement.spacedBy(d(14))) {
                items(Fonts.all.size) { i ->
                    val (key, label) = Fonts.all[i]
                    val on = c.font == key
                    Column(
                        Modifier.fillMaxWidth().kokpitSurface(d(18), active = on).combinedClickable(onClick = { save(c.copy(font = key)) }).padding(d(20)),
                    ) {
                        Text(label, color = if (on) LocalTheme.current.activeText else Txt, fontSize = s(26), fontFamily = Fonts.family(key) ?: androidx.compose.ui.text.font.FontFamily.Default)
                        Text("Zażółć gęślą jaźń 12:45", color = if (on) LocalTheme.current.activeText else Dim, fontSize = s(20), fontFamily = Fonts.family(key) ?: androidx.compose.ui.text.font.FontFamily.Default)
                    }
                }
            }
            CustomField.SIZE -> LazyVerticalGrid(GridCells.Adaptive(d(260)), verticalArrangement = Arrangement.spacedBy(d(14)), horizontalArrangement = Arrangement.spacedBy(d(14))) {
                val sizes = listOf(0.85f, 0.92f, 1f, 1.08f, 1.15f, 1.25f, 1.35f)
                items(sizes.size) { i ->
                    val v = sizes[i]
                    val on = kotlin.math.abs(c.fontScale - v) < 0.01f
                    Box(
                        Modifier.fillMaxWidth().height(d(120)).kokpitSurface(d(18), active = on).combinedClickable(onClick = { save(c.copy(fontScale = v)) }),
                        contentAlignment = Alignment.Center,
                    ) { Text("${(v * 100).toInt()} %", color = if (on) LocalTheme.current.activeText else Txt, fontSize = s(28)) }
                }
            }
        }
    }
}

@Composable
private fun Swatch(color: Long?, selected: Boolean, label: String?, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(d(110)).clip(RoundedCornerShape(d(20)))
            .background(if (color != null) Color(color) else CardHi)
            .border(if (selected) d(5) else 1.dp, if (selected) Txt else Line, RoundedCornerShape(d(20)))
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) Text(label, color = Txt, fontSize = s(20))
        else if (selected) Icon(Icons.Outlined.Check, null, tint = if (Color(color!!).let { it.red + it.green + it.blue } > 1.8f) Color.Black else Color.White, modifier = Modifier.size(d(44)))
    }
}

/** Wybór głosu odpowiedzi: polskie głosy systemowe (Google), głosy OpenAI albo ElevenLabs, z odsłuchem. */
@Composable
fun VoicePickerDialog(act: MainActivity, onClose: () -> Unit) {
    var engine by remember { mutableStateOf(Prefs.ttsEngine) }
    // zakładka na start = dostawca wybranego głosu
    var tab by remember { mutableStateOf(when (Prefs.ttsEngine) { Speech.OPENAI -> 1; Speech.ELEVEN -> 2; else -> 0 }) }
    var sysVoice by remember { mutableStateOf(Prefs.ttsVoice) }
    var oaVoice by remember { mutableStateOf(Prefs.openaiVoice) }
    var voices by remember { mutableStateOf<List<android.speech.tts.Voice>?>(null) }
    LaunchedEffect(Unit) { Speech.polishVoices(act) { voices = it } }
    var elVoice by remember { mutableStateOf(Prefs.elevenVoice) }
    var elVoices by remember { mutableStateOf<List<Speech.ElevenVoice>?>(null) }
    var elErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (Prefs.elevenKey.isBlank()) return@LaunchedEffect
        try {
            elVoices = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Speech.elevenVoices() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            elErr = e.message ?: e.javaClass.simpleName
        }
    }
    // polskie głosy z biblioteki ElevenLabs: pierwsze dotknięcie = próbka, drugie = dodanie do konta i wybór
    var lib by remember { mutableStateOf<List<Speech.LibraryVoice>?>(null) }
    var libMsg by remember { mutableStateOf<String?>(null) }
    var libPick by remember { mutableStateOf("") }
    var libBusy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (Prefs.elevenKey.isBlank()) return@LaunchedEffect
        try {
            lib = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Speech.elevenLibrary() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            libMsg = "nie udało się pobrać biblioteki: " + (e.message ?: e.javaClass.simpleName)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Speech.stop() } }
    Sheet("Głos odpowiedzi", { Speech.stop(); onClose() }) {
        LazyVerticalGrid(
            GridCells.Adaptive(d(380)),
            verticalArrangement = Arrangement.spacedBy(d(14)),
            horizontalArrangement = Arrangement.spacedBy(d(14)),
        ) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(d(12))) {
                    VOICE_TABS.forEachIndexed { i, title ->
                        val on = i == tab
                        Text(title, color = if (on) LocalTheme.current.activeText else Txt, fontSize = s(22), fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, maxLines = 1,
                            modifier = Modifier.kokpitSurface(d(16), fill = on, active = on).combinedClickable(onClick = { tab = i; Speech.stop() })
                                .padding(horizontal = d(22), vertical = d(14)))
                    }
                }
            }
            if (tab == 0) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text("Google w radiu – bezpłatnie; głosy „sieciowe” brzmią naturalniej, ale potrzebują internetu", color = Dim, fontSize = s(20))
            }
            val list = voices
            if (list == null) item { Text("Wczytywanie…", color = Dim, fontSize = s(22)) }
            else if (list.isEmpty()) item { Text("Brak polskich głosów – zainstaluj je w ustawieniach Androida (Zamiana tekstu na mowę)", color = Warn, fontSize = s(20)) }
            else items(list.size) { i ->
                val v = list[i]
                val on = engine == Speech.SYSTEM && (sysVoice == v.name || (sysVoice.isBlank() && i == 0))
                SettingTile(Icons.Outlined.RecordVoiceOver, "Głos ${i + 1}" + if (v.isNetworkConnectionRequired) " · sieciowy" else " · w radiu",
                    v.name, on = on) {
                    engine = Speech.SYSTEM; sysVoice = v.name
                    Prefs.ttsEngine = Speech.SYSTEM; Speech.setSystemVoice(v.name)
                    Speech.previewSystem(act, v)
                }
            }
            }
            if (tab == 1) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text(
                    if (Prefs.openaiKey.isBlank()) "OpenAI – najbardziej ludzkie głosy; najpierw wpisz klucz API OpenAI (dostawcą rozmowy może zostać Claude)"
                    else "OpenAI – najbardziej ludzkie głosy, płatne według długości tekstu (model ${Prefs.openaiTtsModel})",
                    color = Dim, fontSize = s(20),                 )
            }
            items(Speech.OPENAI_VOICES.size) { i ->
                val v = Speech.OPENAI_VOICES[i]
                SettingTile(Icons.Outlined.GraphicEq, "OpenAI: $v", "Dotknij, aby odsłuchać i wybrać", on = engine == Speech.OPENAI && oaVoice == v) {
                    if (Prefs.openaiKey.isBlank()) return@SettingTile
                    engine = Speech.OPENAI; oaVoice = v
                    Prefs.ttsEngine = Speech.OPENAI; Prefs.openaiVoice = v
                    Speech.previewOpenAi(act, v)
                }
            }
            }
            if (tab == 2) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text(
                    when {
                        Prefs.elevenKey.isBlank() -> "ElevenLabs – głosy z Twojego konta (także sklonowane); najpierw wpisz klucz w Ustawienia → Asystent AI → Głos"
                        elErr != null -> "ElevenLabs – nie udało się pobrać głosów: $elErr"
                        elVoices == null -> "ElevenLabs – wczytywanie głosów…"
                        else -> "ElevenLabs – głosy z Twojego konta, płatne według liczby znaków (odsłuch też zużywa znaki)"
                    },
                    color = if (elErr != null) Warn else Dim, fontSize = s(20),                 )
            }
            elVoices?.let { el ->
                items(el.size) { i ->
                    val v = el[i]
                    SettingTile(Icons.Outlined.GraphicEq, "ElevenLabs: ${v.name}", v.info.ifBlank { "Dotknij, aby odsłuchać i wybrać" },
                        on = engine == Speech.ELEVEN && elVoice == v.id) {
                        engine = Speech.ELEVEN; elVoice = v.id
                        Prefs.ttsEngine = Speech.ELEVEN; Prefs.elevenVoice = v.id; Prefs.elevenVoiceName = v.name
                        Speech.previewEleven(act, v.id)
                    }
                }
            }
            }
            if (tab == 3 && Prefs.elevenKey.isBlank()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text("Najpierw wpisz klucz ElevenLabs w Ustawienia → Asystent AI → Głos", color = Dim, fontSize = s(20))
            }
            if (tab == 3 && Prefs.elevenKey.isNotBlank()) {
                // głosy już dodane do konta nie powtarzają się w bibliotece
                val have = elVoices.orEmpty().map { it.name.trim().lowercase() }.toSet()
                val rest = lib.orEmpty().filter { it.name.lowercase() !in have }
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text(
                        libMsg?.let { "Biblioteka ElevenLabs – $it" } ?: when {
                            lib == null -> "Biblioteka ElevenLabs – wczytywanie polskich głosów…"
                            rest.isEmpty() -> "Biblioteka ElevenLabs – brak kolejnych polskich głosów"
                            else -> "Polskie głosy z biblioteki ElevenLabs: dotknij, aby odsłuchać próbkę (bez zużycia znaków); dotknij drugi raz, aby dodać głos do konta i wybrać. Głosy z dopiskiem „płatny plan” nie mówią na darmowym koncie."
                        },
                        color = if (libMsg != null) Warn else Dim, fontSize = s(20),                     )
                }
                items(rest.size) { i ->
                    val v = rest[i]
                    val picked = libPick == v.id
                    SettingTile(Icons.Outlined.GraphicEq, v.name, if (picked) (if (libBusy) "Dodaję do konta…" else "Dotknij ponownie, aby dodać do konta i wybrać") else v.info, on = picked) {
                        if (libBusy) return@SettingTile
                        if (!picked) { libPick = v.id; libMsg = null; Speech.previewUrl(v.preview); return@SettingTile }
                        libBusy = true
                        scope.launch {
                            try {
                                val (id, list) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Speech.elevenAdd(v).let { it to Speech.elevenVoices() } }
                                elVoices = list
                                engine = Speech.ELEVEN; elVoice = id
                                Prefs.ttsEngine = Speech.ELEVEN; Prefs.elevenVoice = id; Prefs.elevenVoiceName = v.name
                                libPick = ""; tab = 2
                                Speech.previewEleven(act, id)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                libMsg = "nie udało się dodać „${v.name}”: " + (e.message ?: e.javaClass.simpleName)
                            }
                            libBusy = false
                        }
                    }
                }
            }
        }
    }
}

/** Notes asystenta: podgląd tego, co zapamiętał, usuwanie pojedynczych zapisków albo wszystkich. */
@Composable
fun NotesDialog(onClose: () -> Unit) {
    val items = Notes.items
    var confirm by remember { mutableStateOf(false) }
    val act = MainActivity.live
    Sheet("Notes asystenta", onClose) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d(14))) {
            Text(
                if (items.isEmpty()) "Notes jest pusty. Powiedz asystentowi „zapamiętaj, że…”, a zapisze to tutaj i będzie pamiętał w każdej rozmowie."
                else "Asystent ma te zapiski w każdej rozmowie. Dotknij kosza, żeby usunąć jeden.",
                color = Dim, fontSize = s(20), modifier = Modifier.weight(1f),
            )
            if (items.isNotEmpty()) Box(Modifier.height(d(64)).kokpitSurface(d(16)).combinedClickable(onClick = {
                if (confirm) { Notes.clear(); confirm = false } else confirm = true
            }).padding(horizontal = d(20)), contentAlignment = Alignment.Center) {
                Text(if (confirm) "Na pewno usunąć wszystko?" else "Wyczyść notes", color = if (confirm) Accent else Txt, fontSize = s(20))
            }
        }
        // plik w pamięci radia: jedna notatka w wierszu – można go przejrzeć, poprawić w edytorze i wczytać z powrotem
        Row(Modifier.padding(top = d(12)), horizontalArrangement = Arrangement.spacedBy(d(14))) {
            if (items.isNotEmpty()) Box(Modifier.height(d(64)).kokpitSurface(d(16)).combinedClickable(onClick = { act?.saveTextFile("kokpit-notes.txt", Notes.exportText()) }).padding(horizontal = d(20)), contentAlignment = Alignment.Center) {
                Text("Zapisz do pliku", color = Txt, fontSize = s(20))
            }
            Box(Modifier.height(d(64)).kokpitSurface(d(16)).combinedClickable(onClick = {
                act?.openTextFile { text ->
                    val n = Notes.importText(text)
                    android.widget.Toast.makeText(act, if (n < 0) "Plik jest pusty – notes bez zmian" else "Wczytano notatek: $n (zastąpiły poprzednie)", android.widget.Toast.LENGTH_LONG).show()
                }
            }).padding(horizontal = d(20)), contentAlignment = Alignment.Center) {
                Text("Wczytaj z pliku", color = Txt, fontSize = s(20))
            }
        }
        Spacer(Modifier.height(d(16)))
        androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(d(10)), modifier = Modifier.fillMaxSize()) {
            items(items.size) { i ->
                val n = items[i]
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d(10))) {
                    Column(Modifier.weight(1f).kokpitSurface(d(16)).padding(horizontal = d(18), vertical = d(12))) {
                        Text("${i + 1}. ${n.text}", color = Txt, fontSize = s(22))
                        Text(java.text.SimpleDateFormat("d.MM.yyyy HH:mm", java.util.Locale("pl", "PL")).format(java.util.Date(n.time)), color = Dim, fontSize = s(16))
                    }
                    Box(Modifier.size(d(64)).kokpitSurface(d(16)).combinedClickable(onClick = { Notes.removeAt(i); confirm = false }), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Delete, "Usuń zapisek", tint = Txt, modifier = Modifier.size(d(32)))
                    }
                }
            }
        }
    }
}

/** Własne instrukcje dla asystenta – dopisywane do promptu systemowego przy każdej rozmowie. */
@Composable
fun InstructionsDialog(onClose: () -> Unit) {
    var text by remember { mutableStateOf(Prefs.aiInstructions) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = CardBg,
        title = { Text("Instrukcje dla asystenta", color = Txt) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(d(12))) {
                OutlinedTextField(
                    text, { text = it }, minLines = 4, maxLines = 8,
                    modifier = Modifier.width(d(1100)),
                    placeholder = { Text("Np.: Zwracaj się do mnie po imieniu: … Mów krótko i z humorem. „Praca Gabi” to praca …") },
                )
                Text("Asystent stosuje to w każdej rozmowie (Claude i OpenAI). Zapis zaczyna nową rozmowę.", color = Dim, fontSize = s(18))
                val act = MainActivity.live
                if (act != null) Row(horizontalArrangement = Arrangement.spacedBy(d(10))) {
                    TextButton(onClick = { act.saveTextFile("kokpit-instrukcje.txt", text.trim()) }, enabled = text.isNotBlank()) { Text("Eksport do pliku") }
                    // wczytany tekst trafia do pola – obowiązuje dopiero po „Zapisz”
                    TextButton(onClick = { act.openTextFile { text = it.trim() } }) { Text("Import z pliku") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Prefs.aiInstructions = text.trim()
                Assistant.reset()
                onClose()
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Anuluj") } },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    )
}

/** Własne hasło wywołujące asystenta zamiast „OK BMW”. */
@Composable
fun HotwordPhraseDialog(onClose: () -> Unit) {
    var text by remember { mutableStateOf(Prefs.hotwordPhrase) }
    fun save() {
        Prefs.hotwordPhrase = text.trim()
        Hotword.restart()
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = CardBg,
        title = { Text("Hasło wywołujące asystenta", color = Txt) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(d(12))) {
                OutlinedTextField(
                    text, { text = it }, singleLine = true,
                    modifier = Modifier.width(d(1100)),
                    placeholder = { Text("ok bmw, okej bmw, hej bmw") },
                    // klawiatura zasłania przyciski okna – „gotowe” na klawiaturze też zapisuje
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
                )
                Text(
                    "Pisz zwykłymi polskimi słowami, tak jak się mówi – np. „hej kokpit” albo „halo auto”. Kilka haseł oddziel przecinkiem. " +
                        "Najpewniej działają dwa słowa; jedno krótkie słowo będzie się włączać samo przy rozmowie. " +
                        "Puste pole = „OK BMW”. Po zapisaniu sprawdź w kafelku „Test mikrofonu”, czy radio rozpoznaje hasło.",
                    color = Dim, fontSize = s(18),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { save() }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Anuluj") } },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    )
}

/** Zakładki okna „Głos odpowiedzi”. */
private val VOICE_TABS = listOf("Google (w radiu)", "OpenAI", "ElevenLabs – moje", "ElevenLabs – polskie z biblioteki")

/** Zakładki w Ustawienia → Asystent AI. */
private val AI_TABS = listOf(
    "Rozmowa" to Icons.Outlined.SmartToy,
    "Głos" to Icons.Outlined.RecordVoiceOver,
    "Hasło i mikrofon" to Icons.Outlined.Mic,
    "Dostępy" to Icons.Outlined.Key,
)

/** Pola asystenta wpisywane w okienku. */
enum class AiField(val title: String, val hint: String, val secret: Boolean) {
    ANTHROPIC_KEY("Klucz API Anthropic", "sk-ant-…", true),
    OPENAI_KEY("Klucz API OpenAI", "sk-…", true),
    ANTHROPIC_MODEL("Model Claude", Assistant.DEFAULT_CLAUDE_MODEL, false),
    OPENAI_MODEL("Model OpenAI", Assistant.DEFAULT_OPENAI_MODEL, false),
    TUYA_ID("Tuya Access ID", "z projektu na platform.tuya.com", false),
    TUYA_SECRET("Tuya Access Secret", "z projektu na platform.tuya.com", true),
    SLACK_TOKEN("Slack: User OAuth Token", "xoxp-…", true),
    GOOGLE_KEY("Klucz Google Maps Platform", "AIza…", true),
    ELEVEN_KEY("Klucz API ElevenLabs", "sk_…", true),
    YT_CLIENT_ID("YouTube: identyfikator klienta OAuth", "….apps.googleusercontent.com", false),
    YT_CLIENT_SECRET("YouTube: sekret klienta OAuth", "GOCSPX-…", true),
    ANYCUBIC_TOKEN("Token Anycubic (Slicer Next)", "eyJ…", true),
    PICOVOICE_KEY("Klucz Picovoice (AccessKey)", "z console.picovoice.ai", true),
    PORCUPINE_PHRASES("Hasła Porcupine", "Hey BMW, Okay BMW", false),
}

/** Wpisanie klucza API albo nazwy modelu asystenta; puste pole modelu = domyślny. */
@Composable
fun AiFieldDialog(field: AiField, onClose: () -> Unit) {
    var text by remember {
        mutableStateOf(
            when (field) {
                AiField.ANTHROPIC_KEY -> Prefs.anthropicKey
                AiField.OPENAI_KEY -> Prefs.openaiKey
                AiField.ANTHROPIC_MODEL -> Prefs.anthropicModel
                AiField.OPENAI_MODEL -> Prefs.openaiModel
                AiField.TUYA_ID -> Prefs.tuyaId
                AiField.TUYA_SECRET -> Prefs.tuyaSecret
                AiField.SLACK_TOKEN -> Prefs.slackToken
                AiField.GOOGLE_KEY -> Prefs.googleKey
                AiField.ELEVEN_KEY -> Prefs.elevenKey
                AiField.YT_CLIENT_ID -> Prefs.ytClientId
                AiField.YT_CLIENT_SECRET -> Prefs.ytClientSecret
                AiField.ANYCUBIC_TOKEN -> Prefs.anycubicToken
                AiField.PICOVOICE_KEY -> Prefs.picovoiceKey
                AiField.PORCUPINE_PHRASES -> Prefs.porcupinePhrases
            }
        )
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = CardBg,
        title = { Text(field.title, color = Txt) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(d(14))) {
                OutlinedTextField(
                    text, { text = if (field == AiField.PORCUPINE_PHRASES) it else it.trim() }, singleLine = true, placeholder = { Text(field.hint) },
                    // bez podpowiedzi klawiatury: klucz nie trafi do słownika
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = if (field.secret) androidx.compose.ui.text.input.KeyboardType.Password else androidx.compose.ui.text.input.KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                    ),
                    visualTransformation = if (field.secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                )
                Text(
                    when {
                        field == AiField.TUYA_ID || field == AiField.TUYA_SECRET -> "Projekt „Kokpit F11” → Overview → Authorization Key. Zostaje tylko w radiu."
                        field == AiField.SLACK_TOKEN -> "api.slack.com/apps → Kokpit F11 → OAuth & Permissions → User OAuth Token. Zostaje tylko w radiu."
                        field == AiField.GOOGLE_KEY -> "console.cloud.google.com → projekt z włączonymi „Places API (New)”, „Routes API” i – do YouTube – „YouTube Data API v3” → Dane logowania → klucz API. Zostaje tylko w radiu; płatne według zużycia ponad darmowy limit Google."
                        field == AiField.YT_CLIENT_ID || field == AiField.YT_CLIENT_SECRET -> "console.cloud.google.com → projekt → Platforma uwierzytelniania Google → Klienty → klient typu „TV i urządzenia z ograniczoną możliwością wpisywania”. Zostaje tylko w radiu."
                        field == AiField.PICOVOICE_KEY -> "console.picovoice.ai → zaloguj się (darmowe konto) → AccessKey. Zostaje tylko w radiu. Potem w Ustawieniach „Porcupine: przygotuj hasła”."
                        field == AiField.PORCUPINE_PHRASES -> "Hasła w języku modelu Porcupine (niemiecki: „Hey BMW”, „Okay BMW”), po przecinku. Po zmianie dotknij „Porcupine: przygotuj hasła”."
                        field == AiField.ANYCUBIC_TOKEN -> "Token z programu Anycubic Slicer Next na komputerze (zalogowane konto Anycubic), ważny ok. 90 dni. Logowanie e-mailem i hasłem Anycubic zablokowało. Zostaje tylko w radiu."
                        field == AiField.ELEVEN_KEY -> "elevenlabs.io → Developers → API Keys. Klucz potrzebuje dostępu do zamiany tekstu na mowę i do listy głosów. Zostaje tylko w radiu; płatne według liczby znaków."
                        field.secret -> "Klucz zostaje tylko w radiu. Za zapytania płacisz u dostawcy według zużycia."
                        else -> "Puste pole = model domyślny (${field.hint})."
                    },
                    color = Dim, fontSize = s(18),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (field) {
                    AiField.ANTHROPIC_KEY -> Prefs.anthropicKey = text
                    AiField.OPENAI_KEY -> Prefs.openaiKey = text
                    AiField.ANTHROPIC_MODEL -> Prefs.anthropicModel = text
                    AiField.OPENAI_MODEL -> Prefs.openaiModel = text
                    AiField.TUYA_ID -> { Prefs.tuyaId = text; Tuya.reset() }
                    AiField.TUYA_SECRET -> { Prefs.tuyaSecret = text; Tuya.reset() }
                    AiField.SLACK_TOKEN -> { Prefs.slackToken = text; Slack.reset() }
                    AiField.GOOGLE_KEY -> Prefs.googleKey = text
                    AiField.ELEVEN_KEY -> { Prefs.elevenKey = text; Prefs.elevenPausedUntil = 0 }
                    AiField.YT_CLIENT_ID -> { if (text != Prefs.ytClientId) YouTubeApi.signOut(); Prefs.ytClientId = text }
                    AiField.YT_CLIENT_SECRET -> Prefs.ytClientSecret = text
                    AiField.ANYCUBIC_TOKEN -> { Prefs.anycubicToken = text; Anycubic.reset() }
                    AiField.PICOVOICE_KEY -> Prefs.picovoiceKey = text
                    AiField.PORCUPINE_PHRASES -> Prefs.porcupinePhrases = text.trim().ifBlank { "Hey BMW, Okay BMW" }
                }
                Assistant.reset()
                onClose()
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Anuluj") } },
    )
}

/**
 * Trzecie miejsce w bloku Nawigacja. Nazwa jest też etykietą szukaną w Mapach Google;
 * adres (opcjonalny) daje od razu nawigację. Pusta nazwa chowa przycisk.
 */
@Composable
fun Place3Dialog(onClose: () -> Unit) {
    var name by remember { mutableStateOf(Prefs.place3Name) }
    var address by remember { mutableStateOf(Prefs.place3Address) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = CardBg,
        title = { Text("Trzecie miejsce", color = Txt) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(d(14))) {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nazwa (etykieta w Mapach Google)") }, placeholder = { Text("Praca Gabi") })
                OutlinedTextField(address, { address = it }, singleLine = true, label = { Text("Adres (opcjonalnie)") }, placeholder = { Text("puste = szukaj etykiety w Mapach") })
                Text("Bez adresu Kokpit wyszuka nazwę w Mapach Google – etykieta z Twojego konta pojawi się jako wynik, wtedy „Trasa”. Pusta nazwa chowa przycisk.", color = Dim, fontSize = s(18))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Prefs.place3Name = name.trim()
                Prefs.place3Address = address.trim()
                onClose()
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Anuluj") } },
    )
}

/** Widżet do klocka „Widżet”: lista dostawców widżetów z zainstalowanych aplikacji. */
private class WidgetChoice(val provider: android.content.ComponentName, val label: String, val app: String, val icon: androidx.compose.ui.graphics.ImageBitmap?)

@Composable
fun WidgetPickerDialog(act: MainActivity, onClose: () -> Unit, onPick: (android.content.ComponentName) -> Unit) {
    val list by produceState<List<WidgetChoice>?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val pm = act.packageManager
            val dpi = act.resources.displayMetrics.densityDpi
            act.widgetManager.installedProviders.mapNotNull { info ->
                try {
                    val app = pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
                    val icon = (info.loadIcon(act, dpi) ?: pm.getApplicationIcon(info.provider.packageName))
                        .toBitmap(96, 96).asImageBitmap()
                    WidgetChoice(info.provider, info.loadLabel(pm) ?: app, app, icon)
                } catch (_: Exception) {
                    null
                }
            }.sortedWith(compareBy({ it.app.lowercase() }, { it.label.lowercase() }))
        }
    }
    Sheet("Wybierz widżet", onClose) {
        when {
            list == null -> Text("Wczytywanie…", color = Dim, fontSize = s(22))
            list!!.isEmpty() -> Text("Żadna aplikacja nie ma widżetów", color = Dim, fontSize = s(22))
            else -> LazyVerticalGrid(
                GridCells.Adaptive(d(260)),
                verticalArrangement = Arrangement.spacedBy(d(14)),
                horizontalArrangement = Arrangement.spacedBy(d(14)),
            ) {
                items(list!!, key = { it.provider.flattenToString() }) { w ->
                    Column(
                        Modifier.kokpitSurface(d(20))
                            .combinedClickable(onClick = { onPick(w.provider) }).padding(vertical = d(20), horizontal = d(12)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (w.icon != null) Image(w.icon, w.label, Modifier.size(d(80)))
                        Spacer(Modifier.height(d(10)))
                        Text(w.label, color = Txt, fontSize = s(20), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Text(w.app, color = Dim, fontSize = s(17), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
