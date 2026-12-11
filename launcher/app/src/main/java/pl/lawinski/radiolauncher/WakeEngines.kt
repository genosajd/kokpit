package pl.lawinski.radiolauncher

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.picovoice.porcupine.Porcupine
import android.content.Context
import android.util.Log
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.nio.FloatBuffer
import java.security.MessageDigest

/*
 * Silniki hasła do wyboru w Ustawieniach (Prefs.hotwordEngine). Każdy dostaje ten sam strumień z mikrofonu
 * (16 kHz, po automatycznym wzmocnieniu) z pętli HotwordService.listen.
 *  - Vosk: rozpoznawanie słów z gramatyką – łapie własne hasła z Ustawień, ale myli się przy mowie z głośników.
 *  - openWakeWord: mały model nauczony tylko hasła „ok / okej / hej BMW” (hotword/ w repo, assets/oww/).
 *  - Oba naraz: hasło liczy się, gdy w ciągu 2,5 s usłyszą je oba (openWakeWord z niższym progiem).
 *  - Porcupine (Picovoice): klucz z console.picovoice.ai; polskiego modelu nie ma – domyślnie niemiecki
 *    („BMW” = be-em-we), hasła uczone z tekstu przez serwer Picovoice i zapisywane w files/porcupine/.
 */
enum class WakeEngine(val id: String, val title: String, val desc: String) {
    VOSK("vosk", "Vosk", "Rozpoznaje słowa – działa z własnym hasłem, ale przy mowie z głośników czasem się myli"),
    OWW("oww", "openWakeWord", "Model nauczony tylko „ok / okej / hej BMW” – mniej pomyłek przy YouTube i muzyce"),
    BOTH("both", "Vosk + openWakeWord", "Hasło musi usłyszeć oba – najmniej pomyłek, ale czasem trzeba powtórzyć"),
    PORCUPINE("porcupine", "Porcupine (Picovoice)", "Wymaga klucza Picovoice; model niemiecki – „Hey BMW”, „Okay BMW”");

    companion object {
        fun current() = entries.firstOrNull { it.id == Prefs.hotwordEngine } ?: VOSK
    }
}

/** Jeden detektor hasła na strumieniu 16 kHz. */
internal interface WakeDetector : AutoCloseable {
    /** Zwraca true, gdy w tym fragmencie padło hasło. */
    fun feed(buf: ShortArray, n: Int): Boolean
}

/** Vosk z gramatyką haseł (dotychczasowa logika z Hotword.isWake). */
internal class VoskDetector(model: Model) : WakeDetector {
    private val recognizer = Recognizer(model, 16000f, Hotword.grammar()).apply { setWords(true) }
    private val tail = Hotword.tailSize()
    private var prev = emptyList<Hotword.Word>()
    private var prevAt = 0L

    override fun feed(buf: ShortArray, n: Int): Boolean {
        if (!recognizer.acceptWaveForm(buf, n)) return false
        val words = Hotword.words(recognizer.result)
        if (words.isEmpty()) return false
        Hotword.heard.value = words.joinToString(" ") { it.word + " " + (it.conf * 100).toInt() + "%" }
        Log.d(TAG, "słyszę: ${Hotword.heard.value}")
        // ostatnie słowo poprzedniego wyniku liczy się tylko chwilę
        val p = if (System.currentTimeMillis() - prevAt < 2500) prev else emptyList()
        return if (Hotword.isWake(p, words)) {
            prev = emptyList()
            true
        } else {
            prev = (p + words).takeLast(tail); prevAt = System.currentTimeMillis()
            false
        }
    }

    override fun close() = recognizer.close()

    companion object { private const val TAG = "KokpitHotword" }
}

/**
 * openWakeWord: co 80 ms (1280 próbek) melspektrogram ostatnich 1760 próbek → 8 ramek, z ostatnich 76 ramek
 * cecha mowy (96 liczb), a model hasła patrzy na ostatnie 16 cech (~2 s). Tak samo jak w bibliotece
 * openwakeword (AudioFeatures._streaming_features), na której był uczony.
 */
internal class OwwDetector(ctx: Context, private val threshold: Float, private val need: Int = STEPS) : WakeDetector {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(1); setInterOpNumThreads(1) }
    private val mel = env.createSession(ctx.assets.open("oww/melspectrogram.onnx").readBytes(), opts)
    private val emb = env.createSession(ctx.assets.open("oww/embedding_model.onnx").readBytes(), opts)
    private val word = env.createSession(ctx.assets.open(MODEL).readBytes(), opts)
    private val raw = FloatArray(RAW)
    private var rawFill = 0
    private val pending = ShortArray(CHUNK)
    private var pendingN = 0
    private val melBuf = ArrayDeque<FloatArray>()
    private val feats = ArrayDeque<FloatArray>()
    private var lastFire = 0L
    /** ile kolejnych kroków (po 80 ms) wynik był ponad progiem – pojedyncze „mignięcia” to zwykle pomyłki */
    private var above = 0
    /** najwyższy wynik w ostatniej chwili – do „Testu mikrofonu” */
    var lastScore = 0f
        private set

    init {
        repeat(76) { melBuf.addLast(FloatArray(32) { 1f }) }
    }

    override fun feed(buf: ShortArray, n: Int): Boolean {
        var fired = false
        var i = 0
        while (i < n) {
            val take = minOf(CHUNK - pendingN, n - i)
            System.arraycopy(buf, i, pending, pendingN, take)
            pendingN += take
            i += take
            if (pendingN == CHUNK) {
                pendingN = 0
                if (step()) fired = true
            }
        }
        return fired
    }

    private fun step(): Boolean {
        // przesuń bufor surowych próbek i dopisz nowe 1280
        System.arraycopy(raw, CHUNK, raw, 0, RAW - CHUNK)
        for (k in 0 until CHUNK) raw[RAW - CHUNK + k] = pending[k].toFloat()
        rawFill = minOf(RAW, rawFill + CHUNK)
        if (rawFill < RAW) return false
        val frames = run(mel, "input", raw, longArrayOf(1, RAW.toLong()))
        for (f in 0 until frames.size / 32) {
            melBuf.addLast(FloatArray(32) { frames[f * 32 + it] / 10f + 2f })
        }
        while (melBuf.size > 76) melBuf.removeFirst()
        val win = FloatArray(76 * 32)
        melBuf.forEachIndexed { r, row -> System.arraycopy(row, 0, win, r * 32, 32) }
        feats.addLast(run(emb, "input_1", win, longArrayOf(1, 76, 32, 1)))
        while (feats.size > 16) feats.removeFirst()
        if (feats.size < 16) return false
        val x = FloatArray(16 * 96)
        feats.forEachIndexed { r, row -> System.arraycopy(row, 0, x, r * 96, 96) }
        val score = run(word, "input", x, longArrayOf(1, 16, 96))[0]
        lastScore = score
        Hotword.score.floatValue = maxOf(score, Hotword.score.floatValue * 0.9f)
        above = if (score >= threshold) above + 1 else 0
        val now = System.currentTimeMillis()
        if (above >= need && now - lastFire > 2000) {
            lastFire = now
            Log.i(TAG, "openWakeWord: hasło (wynik ${"%.2f".format(score)})")
            return true
        }
        return false
    }

    private fun run(s: OrtSession, name: String, data: FloatArray, shape: LongArray): FloatArray =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape).use { t ->
            s.run(mapOf(name to t)).use { r ->
                val fb = (r[0] as OnnxTensor).floatBuffer
                FloatArray(fb.remaining()).also { fb.get(it) }
            }
        }

    override fun close() {
        runCatching { mel.close() }
        runCatching { emb.close() }
        runCatching { word.close() }
        runCatching { opts.close() }
    }

    companion object {
        private const val TAG = "KokpitHotword"
        const val MODEL = "oww/ok_bmw.onnx"
        private const val CHUNK = 1280
        private const val RAW = CHUNK + 480

        /** ile kolejnych kroków ponad progiem (z testu na nagraniu radia: hotword/eval_radio.py) */
        const val STEPS = 2
        /** progi dla czułości niska / średnia / wysoka (test na godzinie Polskiego Radia, model z klonami głosów, 11.12) */
        val THRESHOLDS = floatArrayOf(0.9f, 0.7f, 0.5f)
        /** w trybie „oba naraz” openWakeWord tylko potwierdza – niższy próg */
        val CONFIRM = floatArrayOf(0.4f, 0.3f, 0.2f)
    }
}

/** Vosk i openWakeWord naraz: hasło, gdy oba usłyszą je w ciągu 2,5 s. */
internal class BothDetector(private val vosk: WakeDetector, private val oww: WakeDetector) : WakeDetector {
    private var voskAt = 0L
    private var owwAt = 0L

    override fun feed(buf: ShortArray, n: Int): Boolean {
        val now = System.currentTimeMillis()
        if (oww.feed(buf, n)) owwAt = now
        if (vosk.feed(buf, n)) voskAt = now
        if (voskAt > 0 && owwAt > 0 && kotlin.math.abs(voskAt - owwAt) <= 2500) {
            voskAt = 0; owwAt = 0
            return true
        }
        if (voskAt > 0 && now - voskAt > 2500) voskAt = 0
        if (owwAt > 0 && now - owwAt > 2500) owwAt = 0
        return false
    }

    override fun close() {
        vosk.close()
        oww.close()
    }
}

/** Porcupine: ramki po 512 próbek; hasła z plików .ppn wyuczonych przez [PorcupineSetup]. */
internal class PorcupineDetector(ctx: Context) : WakeDetector {
    private val engine: Porcupine
    private val frame: ShortArray
    private var fill = 0

    init {
        val files = PorcupineSetup.keywordFiles(ctx)
        if (files.isEmpty()) throw IllegalStateException("najpierw przygotuj hasła Porcupine w Ustawieniach")
        val sens = PorcupineSetup.SENSITIVITY[Prefs.hotwordSens.coerceIn(0, 2)]
        engine = Porcupine.Builder()
            .setAccessKey(Prefs.picovoiceKey)
            .setModelPath(PorcupineSetup.modelFile(ctx).path)
            .setKeywordPaths(files.map { it.path }.toTypedArray())
            .setSensitivities(FloatArray(files.size) { sens })
            .build(ctx)
        frame = ShortArray(engine.frameLength)
    }

    override fun feed(buf: ShortArray, n: Int): Boolean {
        var fired = false
        var i = 0
        while (i < n) {
            val take = minOf(frame.size - fill, n - i)
            System.arraycopy(buf, i, frame, fill, take)
            fill += take
            i += take
            if (fill == frame.size) {
                fill = 0
                if (engine.process(frame) >= 0) fired = true
            }
        }
        return fired
    }

    override fun close() = engine.delete()
}

/** Przygotowanie haseł Porcupine: model języka z assets i pliki .ppn uczone z tekstu (wymaga internetu i klucza). */
object PorcupineSetup {
    val LANGS = listOf("de" to "niemiecki („BMW” = be-em-we)", "en" to "angielski („BMW” = bi-em-dablju)")
    val SENSITIVITY = floatArrayOf(0.35f, 0.5f, 0.7f)

    fun phrases() = Prefs.porcupinePhrases.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun dir(ctx: Context) = File(ctx.filesDir, "porcupine").also { it.mkdirs() }

    private fun keywordFile(ctx: Context, lang: String, phrase: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest("$lang|${phrase.lowercase()}".toByteArray())
            .take(6).joinToString("") { "%02x".format(it) }
        return File(dir(ctx), "${lang}_$h.ppn")
    }

    /** Model języka: niemiecki z assets, angielski wbudowany w bibliotekę (wtedy też kopiujemy z res/raw). */
    fun modelFile(ctx: Context): File {
        val lang = Prefs.porcupineLang
        val f = File(dir(ctx), "params_$lang.pv")
        if (!f.exists()) {
            if (lang == "de") ctx.assets.open("porcupine_params_de.pv").use { i -> f.outputStream().use { i.copyTo(it) } }
            else {
                val id = ctx.resources.getIdentifier("porcupine_params", "raw", ctx.packageName)
                ctx.resources.openRawResource(id).use { i -> f.outputStream().use { i.copyTo(it) } }
            }
        }
        return f
    }

    /** Gotowe pliki haseł dla bieżącego języka i listy haseł. */
    fun keywordFiles(ctx: Context) = phrases().map { keywordFile(ctx, Prefs.porcupineLang, it) }.filter { it.exists() }

    fun ready(ctx: Context) = Prefs.picovoiceKey.isNotBlank() && phrases().isNotEmpty() &&
        keywordFiles(ctx).size == phrases().size

    /** Uczy brakujące hasła przez serwer Picovoice. Poza wątkiem UI. Zwraca opis wyniku. */
    fun prepare(ctx: Context): String {
        if (Prefs.picovoiceKey.isBlank()) return "Wpisz najpierw klucz Picovoice (AccessKey)"
        val list = phrases()
        if (list.isEmpty()) return "Wpisz hasło"
        val errors = ArrayList<String>()
        for (p in list) {
            val f = keywordFile(ctx, Prefs.porcupineLang, p)
            if (f.exists()) continue
            try {
                Porcupine.trainWakeWordFromPhrase(Prefs.picovoiceKey, f.path, Prefs.porcupineLang, p)
            } catch (e: Exception) {
                Log.w("KokpitHotword", "Porcupine: $p", e)
                f.delete()
                errors += "„$p”: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return if (errors.isEmpty()) "Gotowe: " + list.joinToString(", ") { "„$it”" } else "Nie udało się: " + errors.joinToString("; ")
    }
}
