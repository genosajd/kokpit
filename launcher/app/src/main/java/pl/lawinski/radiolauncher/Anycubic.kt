package pl.lawinski.radiolauncher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/*
 * Drukarka 3D Anycubic (Kobra S1) przez chmurę Anycubic – działa z auta, bez sieci domowej.
 * API jest nieoficjalne (odtworzone przez społeczność: hass-anycubic_cloud, anycubic-cloud-client,
 * notatki w dane_radia/anycubic_cloud_research.md). Logowanie tylko tokenem z Anycubic Slicer Next
 * (ok. 90 dni), wymienianym na token sesji. Stan: odpytywanie co minutę (bez MQTT – połączenie MQTT
 * wyrzucałoby sesję slicera / aplikacji w telefonie). Polecenia: sendOrder 2 pauza, 3 wznów, 4 stop.
 * Kamera: sendOrder 1001 daje dane do kanału Agora (AnycubicCamera.kt).
 */
object Anycubic {
    private const val TAG = "KokpitDrukarka"
    private const val DEAD_MSG = "Token Anycubic przestał działać – zaloguj się w Anycubic Slicer Next i wklej nowy token (Ustawienia → Dom)"
    private const val RETRY_MIN_MS = 60_000L
    private const val RETRY_MAX_MS = 30 * 60_000L
    private const val API = "https://cloud-universe.anycubic.com/p/p/workbench/api"
    private const val VERSION = "V3.0.0"

    class Job(
        val id: Long, val file: String, val progress: Int, val remainMin: Int?, val printMin: Int?,
        val layer: Int?, val layers: Int?, val paused: Boolean, val status: Int, val ended: Boolean, val img: String,
    ) {
        /** zadanie jeszcze trwa (drukuje, pauza, pobieranie, sprawdzanie, nagrzewanie) */
        val active get() = !ended && status in setOf(1, 4, 5, 6)
    }

    class Status(
        val printerId: Long, val name: String, val online: Boolean, val job: Job?,
        val nozzle: Double?, val bed: Double?, val nozzleTarget: Double?, val bedTarget: Double?, val time: Long,
    )

    class Camera(val appId: String, val channel: String, val token: String, val uid: Int, val printerUid: Int, val key: String, val salt: ByteArray)

    val status = mutableStateOf<Status?>(null)
    val error = mutableStateOf<String?>(null)
    val busy = mutableStateOf(false)
    /** polecenie w toku (pauza / wznów / stop) – przyciski przygaszone do potwierdzenia */
    val pending = mutableStateOf<String?>(null)
    val thumb = mutableStateOf<Bitmap?>(null)
    private var thumbUrl = ""
    private var lastExchange = 0L
    /** token ze slicera, którego chmura nie przyjęła – nie próbujemy go ponownie, dopóki właściciel nie wklei nowego albo nie odświeży ręcznie */
    private var deadToken = ""
    /** nieudane odczyty z rzędu i najbliższa dozwolona próba (odstęp rośnie: 1, 2, 4… do 30 min) */
    private var failures = 0
    private var nextTry = 0L

    val configured get() = Prefs.anycubicToken.isNotBlank() && BuildConfig.ANYCUBIC_APP_ID.isNotBlank()

    fun reset() {
        Prefs.anycubicUser = ""
        deadToken = ""
        failures = 0
        nextTry = 0
        status.value = null
        error.value = null
        thumb.value = null
        thumbUrl = ""
    }

    /** data ważności tokenu ze slicera (pole exp tokenu JWT), ms; null = nie do odczytania */
    fun tokenExpires(): Long? = try {
        val part = Prefs.anycubicToken.split('.')[1]
        JSONObject(String(Base64.decode(part, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))).optLong("exp").takeIf { it > 0 }?.times(1000)
    } catch (e: Exception) {
        null
    }

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private class Rejected(msg: String) : Exception(msg)

    /** Chmura nie przyjęła tokenu ze slicera – bez nowego tokenu kolejne próby nic nie dadzą. */
    private class TokenDead(msg: String) : Exception(msg)

    /** Jedno zapytanie z podpisem; zwraca całą odpowiedź (pole code, msg, data). */
    private fun call(method: String, path: String, body: JSONObject? = null, token: String? = Prefs.anycubicUser): JSONObject {
        val ts = System.currentTimeMillis().toString()
        val nonce = UUID.randomUUID().toString()
        val id = BuildConfig.ANYCUBIC_APP_ID
        val c = URL(API + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("Xx-Device-Type", "pcf")
        c.setRequestProperty("Xx-Is-Cn", "1")
        c.setRequestProperty("Xx-Nonce", nonce)
        c.setRequestProperty("Xx-Timestamp", ts)
        c.setRequestProperty("Xx-Version", VERSION)
        c.setRequestProperty("Xx-Signature", md5(id + ts + VERSION + BuildConfig.ANYCUBIC_APP_SECRET + nonce + id))
        c.setRequestProperty("XX-LANGUAGE", "US")
        c.setRequestProperty("Content-Type", "application/json")
        if (!token.isNullOrBlank()) c.setRequestProperty("XX-Token", token)
        try {
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val text = (if (c.responseCode < 400) c.inputStream else c.errorStream ?: c.inputStream).bufferedReader().use { it.readText() }
            return JSONObject(text)
        } finally {
            c.disconnect()
        }
    }

    /** Token ze slicera → token sesji. Chmura przyjmuje najwyżej jedną wymianę na kilka sekund. */
    @Synchronized
    private fun exchange(): String {
        if (!configured) throw Exception("Wpisz token z Anycubic Slicer Next (Ustawienia → Dom)")
        if (Prefs.anycubicToken == deadToken) throw TokenDead(DEAD_MSG)
        val wait = lastExchange + 6_000 - System.currentTimeMillis()
        if (wait > 0) Thread.sleep(wait)
        repeat(2) { attempt ->
            lastExchange = System.currentTimeMillis()
            val r = call("POST", "/v3/public/loginWithAccessToken", JSONObject().put("device_type", "pcf").put("access_token", Prefs.anycubicToken), token = null)
            val user = r.optJSONObject("data")?.optString("token").orEmpty()
            if (user.isNotBlank()) {
                Prefs.anycubicUser = user
                return user
            }
            val msg = r.optString("msg")
            // „请求过于频繁” = za często, to nie zły token
            if (attempt == 0 && (msg.contains("频繁") || r.optInt("code", -1) == 0 && msg.isBlank())) Thread.sleep(8_000) else {
                // chmura odpowiedziała, ale tokenu nie przyjęła – zapamiętujemy, żeby nie logować się co chwilę tym samym tokenem
                deadToken = Prefs.anycubicToken
                Log.w(TAG, "token ze slicera odrzucony (${msg.ifBlank { "bez opisu" }}) – czekam na nowy token albo ręczne odświeżenie")
                throw TokenDead(if (msg.contains("not exist", true)) "Anycubic nie przyjął tokenu – wklej go jeszcze raz ze Slicer Next (Ustawienia → Dom)" else DEAD_MSG)
            }
        }
        throw Exception("Anycubic: za dużo prób logowania, spróbuję później")
    }

    /** Zapytanie z tokenem sesji; gdy chmura go odrzuci – jedna ponowna wymiana i powtórka. Zwraca pole data. */
    private fun api(method: String, path: String, body: JSONObject? = null): Any? {
        if (Prefs.anycubicUser.isBlank()) exchange()
        var r = call(method, path, body)
        if (rejected(r)) {
            Log.i(TAG, "token sesji odrzucony (${r.optString("msg")}) – loguję ponownie")
            exchange()
            r = call(method, path, body)
        }
        if (r.optInt("code", -1) == 1007) throw Exception("Drukarki nie ma na koncie Anycubic (tryb LAN usuwa ją z chmury – dodaj ją ponownie w aplikacji Anycubic)")
        if (r.optInt("code", -1) != 1) throw Exception("Anycubic: ${r.optString("msg").ifBlank { "błąd" }}")
        return r.opt("data")
    }

    private fun rejected(r: JSONObject): Boolean {
        if (r.optInt("code", -1) == 1) return false
        val msg = r.optString("msg").lowercase()
        return msg.contains("login") || msg.contains("token") || msg.contains("expired") || msg.contains("登录")
    }

    // chmura podaje liczby raz jako liczby, raz jako tekst
    private fun JSONObject.num(key: String): Double? = when (val v = opt(key)) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    private fun JSONObject.int(key: String) = num(key)?.toInt()

    private fun JSONObject.obj(key: String): JSONObject? = when (val v = opt(key)) {
        is JSONObject -> v
        is String -> try { JSONObject(v) } catch (e: Exception) { null }
        else -> null
    }

    /** Drukarki na koncie: numer → nazwa. */
    fun printers(): List<Pair<Long, String>> {
        val list = api("GET", "/work/printer/getPrinters") as? JSONArray ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val p = list.optJSONObject(i) ?: return@mapNotNull null
            val id = p.num("id")?.toLong() ?: return@mapNotNull null
            id to p.optString("name").ifBlank { "Drukarka $id" }
        }
    }

    private fun printerId(): Long {
        Prefs.anycubicPrinter.toLongOrNull()?.let { return it }
        val first = printers().firstOrNull() ?: throw Exception("Na koncie Anycubic nie ma drukarki")
        Prefs.anycubicPrinter = first.first.toString()
        return first.first
    }

    /**
     * Pełny odczyt stanu (3 zapytania). Poza wątkiem UI.
     * Po błędzie kolejne odczyty co coraz dłuższy czas; [force] (przycisk odświeżenia, zmiana drukarki) próbuje od razu, także z odrzuconym tokenem.
     */
    fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (force) { deadToken = ""; nextTry = 0 }
        if (now < nextTry) return
        try {
            val id = printerId()
            val info = api("GET", "/v2/printer/info?id=$id") as? JSONObject ?: JSONObject()
            val param = info.obj("parameter") ?: JSONObject()
            val jobs = api("GET", "/work/project/getProjects?page=1&limit=20") as? JSONArray ?: JSONArray()
            var job: Job? = null
            for (i in 0 until jobs.length()) {
                val j = jobs.optJSONObject(i) ?: continue
                if (j.num("printer_id")?.toLong() != id) continue
                val set = j.obj("settings") ?: JSONObject()
                job = Job(
                    id = j.num("id")?.toLong() ?: 0, file = j.optString("gcode_name").ifBlank { j.optString("name") },
                    progress = (j.int("progress") ?: set.int("progress") ?: 0).coerceIn(0, 100),
                    remainMin = j.int("remain_time") ?: set.int("remain_time"), printMin = j.int("print_time") ?: set.int("print_time"),
                    layer = set.int("curr_layer"), layers = set.int("total_layers"),
                    paused = (j.int("pause") ?: 0) != 0, status = j.int("print_status") ?: 0,
                    ended = (j.num("end_time") ?: 0.0) > 0, img = j.optString("img"),
                )
                break
            }
            var nozzleTarget: Double? = null
            var bedTarget: Double? = null
            if (job?.active == true) try {
                val detail = api("GET", "/v2/project/info?id=${job.id}") as? JSONObject
                val temp = detail?.obj("temp")
                nozzleTarget = temp?.num("target_nozzle_temp")
                bedTarget = temp?.num("target_hotbed_temp")
            } catch (e: Exception) {
                Log.w(TAG, "szczegóły wydruku: ${e.message}")
            }
            status.value = Status(
                printerId = id, name = info.optString("name").ifBlank { "Drukarka" }, online = info.int("device_status") == 1, job = job,
                nozzle = param.num("curr_nozzle_temp"), bed = param.num("curr_hotbed_temp"),
                nozzleTarget = nozzleTarget, bedTarget = bedTarget, time = System.currentTimeMillis(),
            )
            error.value = null
            failures = 0
            nextTry = 0
            job?.img?.let { loadThumb(it) }
        } catch (e: Exception) {
            failures++
            nextTry = System.currentTimeMillis() + if (e is TokenDead) RETRY_MAX_MS else minOf(RETRY_MIN_MS shl (failures - 1).coerceAtMost(5), RETRY_MAX_MS)
            Log.w(TAG, "odczyt: ${e.message} (następna próba za ${(nextTry - System.currentTimeMillis()) / 60_000} min)")
            error.value = e.message ?: "nie udało się odczytać drukarki"
        }
    }

    private fun loadThumb(url: String) {
        if (url == thumbUrl || !url.startsWith("https://")) return
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            val bmp = c.inputStream.use { BitmapFactory.decodeStream(it) }
            c.disconnect()
            thumb.value = bmp
            thumbUrl = url
        } catch (e: Exception) {
            Log.w(TAG, "miniatura: ${e.message}")
        }
    }

    enum class Order(val code: Int, val label: String) { PAUSE(2, "pauza"), RESUME(3, "wznowienie"), STOP(4, "zatrzymanie") }

    /**
     * Wysyła polecenie i czeka, aż drukarka je wykona (chmura odpowiada „OK” także wtedy, gdy drukarka
     * polecenie zignoruje). Zwraca opis wyniku. Poza wątkiem UI.
     */
    suspend fun order(order: Order): String {
        val st = status.value ?: run { refresh(); status.value } ?: return error.value ?: "Brak połączenia z drukarką"
        val job = st.job?.takeIf { it.active } ?: return "Drukarka nic teraz nie drukuje"
        if (!st.online) return "Drukarka jest offline"
        pending.value = order.label
        try {
            val r = api("POST", "/work/operation/sendOrder", JSONObject()
                .put("order_id", order.code).put("printer_id", st.printerId).put("project_id", job.id)
                .put("data", JSONObject.NULL).put("ams_info", JSONObject.NULL).put("settings", JSONObject.NULL))
            Log.i(TAG, "polecenie ${order.label}: $r")
            val until = System.currentTimeMillis() + 45_000
            while (System.currentTimeMillis() < until) {
                delay(5_000)
                refresh()
                val j = status.value?.job
                val done = when (order) {
                    Order.PAUSE -> j?.paused == true
                    Order.RESUME -> j != null && !j.paused && j.status == 1
                    Order.STOP -> j == null || j.id != job.id || !j.active
                }
                if (done) return "Gotowe: ${order.label} wydruku ${job.file}"
            }
            return "Chmura przyjęła polecenie (${order.label}), ale drukarka jeszcze go nie potwierdziła"
        } catch (e: Exception) {
            return e.message ?: "Nie udało się wysłać polecenia"
        } finally {
            pending.value = null
        }
    }

    /**
     * Dane do podglądu z kamery (kanał Agora, ważne ok. godziny). Kamera należy do ostatniej sesji, która
     * o nią poprosiła – gdy chmura nie poda danych, kamerę trzyma aplikacja w telefonie albo slicer;
     * wtedy jedno ponowne logowanie i powtórka (tak robi integracja Home Assistant).
     */
    fun camera(): Camera {
        val id = printerId()
        repeat(2) { attempt ->
            val data = api("POST", "/work/operation/sendOrder", JSONObject()
                .put("order_id", "1001").put("printer_id", id).put("shengwang_rtc_support", true)) as? JSONObject
            val sw = data?.optJSONObject("shengwang")
            if (sw != null && sw.optString("rtc_token").isNotBlank()) {
                val salt = Base64.decode(sw.optString("encryption_kdf_salt"), Base64.DEFAULT)
                return Camera(
                    appId = sw.optString("appid"), channel = sw.optString("channel"), token = sw.optString("rtc_token"),
                    uid = sw.num("client_uid")?.toLong()?.toInt() ?: 0, printerUid = sw.num("uid")?.toLong()?.toInt() ?: 0,
                    key = sw.optString("encryption_key"), salt = salt,
                )
            }
            if (data?.has("token") == true) throw Exception("To konto dostaje obraz przez AWS Kinesis – Kokpit tego jeszcze nie obsługuje")
            Log.i(TAG, "kamera bez danych (próba ${attempt + 1}): $data")
            if (attempt == 0) exchange()
        }
        throw Exception("Kamerę drukarki trzyma teraz aplikacja Anycubic albo slicer – zamknij tam podgląd i spróbuj ponownie")
    }

    // ---------- narzędzie asystenta „printer” ----------

    fun report(st: Status): String = buildString {
        append(st.name).append(if (st.online) " (w sieci)" else " (offline)")
        val j = st.job
        if (j == null || !j.active) {
            append(": nic nie drukuje")
            if (j != null) append("; ostatni wydruk ${j.file} – ").append(statusText(j))
        } else {
            append(": ").append(statusText(j)).append(" ${j.file}, ${j.progress} %")
            j.remainMin?.let { append(", zostało ").append(minutes(it)) }
            if (j.layer != null && j.layers != null) append(", warstwa ${j.layer} z ${j.layers}")
        }
        st.nozzle?.let { append("; dysza ${it.toInt()} °C") }
        st.nozzleTarget?.let { append(" (cel ${it.toInt()})") }
        st.bed?.let { append(", stół ${it.toInt()} °C") }
        st.bedTarget?.let { append(" (cel ${it.toInt()})") }
    }

    fun statusText(j: Job) = when {
        j.status == 1 && j.paused -> "pauza"
        j.status == 1 -> "drukuje"
        j.status == 2 -> "zakończony"
        j.status == 3 -> "przerwany"
        j.status == 4 -> "pobiera plik"
        j.status == 5 -> "sprawdza"
        j.status == 6 -> "nagrzewa"
        else -> "stan ${j.status}"
    }

    fun minutes(m: Int) = if (m >= 60) "${m / 60} godz. ${m % 60} min" else "$m min"

    suspend fun run(input: JSONObject): String {
        if (!configured) return "Drukarka nie jest połączona (Ustawienia → Dom: token Anycubic)"
        return when (input.optString("action")) {
            "status" -> {
                refresh()
                status.value?.let { report(it) } ?: (error.value ?: "Brak danych z drukarki")
            }
            "pause" -> order(Order.PAUSE)
            "resume" -> order(Order.RESUME)
            "stop" -> order(Order.STOP)
            else -> "Nieznana akcja"
        }
    }
}
