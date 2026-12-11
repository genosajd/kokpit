package pl.lawinski.radiolauncher

import android.speech.tts.Voice
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Narzędzie asystenta `assistant_voice`: lista wszystkich głosów (Google w radiu, OpenAI, ElevenLabs – konto i polska biblioteka),
 * bieżący głos i zmiana głosu na polecenie rozmówcy. Zmiana działa od tej samej odpowiedzi (czytanie zaczyna się po niej).
 */
object VoiceTool {

    /** Krótkie opisy głosów OpenAI (wg dokumentacji i odsłuchu). */
    private val OPENAI_INFO = mapOf(
        "coral" to "kobiecy, ciepły, przyjazny",
        "sage" to "kobiecy, spokojny",
        "nova" to "kobiecy, energiczny",
        "shimmer" to "kobiecy, jasny",
        "alloy" to "neutralny",
        "ash" to "męski, rzeczowy",
        "ballad" to "męski, miękki",
        "echo" to "męski",
        "fable" to "męski, jak lektor opowieści",
        "onyx" to "męski, niski",
        "verse" to "męski, ekspresyjny",
    )

    /** opis narzędzia `assistant_voice` dla modelu (definicja w AssistantTools) */
    const val DESCRIPTION =
        "Głos, którym czytasz odpowiedzi. list = wszystkie dostępne głosy z podziałem na dostawców (google = w radiu, darmowe; openai; eleven = głosy na koncie ElevenLabs) oraz który jest teraz ustawiony. " +
            "library = polskie głosy z publicznej biblioteki ElevenLabs, których jeszcze nie ma na koncie. current = bieżący głos. " +
            "set = zmień głos: provider (google / openai / eleven / library) i voice = nazwa albo numer z listy; przy eleven opcjonalnie model: szybki, dokładny albo ekspresyjny (ekspresyjny odgrywa emocje). " +
            "provider=library dodaje głos z biblioteki do konta ElevenLabs właściciela – zanim to zrobisz, zapytaj rozmówcę. " +
            "Zmiana obowiązuje od razu, także dla tej odpowiedzi. Gdy rozmówca pyta, jakie są głosy, opowiedz krótko (dostawcy, ile głosów, kilka przykładów z opisem), nie czytaj całej listy."

    val PROPS: Map<String, Map<String, Any>> = mapOf(
            "action" to mapOf("type" to "string", "enum" to listOf("list", "library", "current", "set")),
            "provider" to mapOf("type" to "string", "description" to "set: google, openai, eleven albo library; inaczej pusty tekst"),
            "voice" to mapOf("type" to "string", "description" to "set: nazwa albo numer głosu z listy; inaczej pusty tekst"),
            "model" to mapOf("type" to "string", "description" to "set z eleven: szybki, dokładny albo ekspresyjny; puste = bez zmiany"),
    )
    val REQUIRED = listOf("action", "provider", "voice", "model")

    fun run(act: MainActivity, input: JSONObject): String = runCatching {
        when (input.optString("action")) {
            "list" -> list(act)
            "library" -> library()
            "current" -> "Teraz: " + current()
            "set" -> set(act, input.optString("provider").trim().lowercase(), input.optString("voice").trim(), input.optString("model").trim().lowercase())
            else -> "Nieznana akcja"
        }
    }.getOrElse { "Błąd: ${it.message}" }

    /** Polskie głosy systemowe (Google w radiu) – czeka na silnik mowy najwyżej 8 s. */
    private fun googleVoices(act: MainActivity): List<Voice> {
        // zaraz po starcie silnika mowy lista głosów bywa jeszcze pusta – wtedy druga próba
        repeat(3) { attempt ->
            var out: List<Voice> = emptyList()
            val done = CountDownLatch(1)
            act.runOnUiThread { Speech.polishVoices(act) { out = it; done.countDown() } }
            done.await(8, TimeUnit.SECONDS)
            if (out.isNotEmpty()) return out
            if (attempt < 2) Thread.sleep(1500)
        }
        return emptyList()
    }

    private fun googleLabel(v: Voice, i: Int) = "Google ${i + 1} (${if (v.isNetworkConnectionRequired) "sieciowy" else "w radiu, bez internetu"}; ${v.name})"

    private fun elevenModelName() = Speech.ELEVEN_MODELS.firstOrNull { it.first == Prefs.elevenModel }?.second ?: Prefs.elevenModel

    fun current(): String = when (Prefs.ttsEngine) {
        Speech.OPENAI -> if (Prefs.openaiKey.isBlank()) "OpenAI wybrane, ale brak klucza – czyta głos Google" else "OpenAI „${Prefs.openaiVoice}” (${OPENAI_INFO[Prefs.openaiVoice] ?: ""})"
        Speech.ELEVEN -> when {
            Prefs.elevenKey.isBlank() -> "ElevenLabs wybrany, ale brak klucza – czyta głos Google"
            Speech.elevenPaused() -> "ElevenLabs „${Prefs.elevenVoiceName}” – limit znaków wyczerpany, chwilowo czyta głos Google"
            else -> "ElevenLabs „${Prefs.elevenVoiceName.ifBlank { "pierwszy z konta" }}”, model ${elevenModelName()}"
        }
        else -> "Google w radiu" + (Prefs.ttsVoice.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: " (domyślny polski)")
    }

    private fun list(act: MainActivity): String = buildString {
        append("Teraz: ").append(current()).append('\n')
        val g = googleVoices(act)
        append("\ngoogle – głosy Google w radiu, darmowe:\n")
        if (g.isEmpty()) append("  (brak polskich głosów)\n") else g.forEachIndexed { i, v -> append("  ").append(i + 1).append(". ").append(googleLabel(v, i)).append('\n') }
        append("\nopenai – płatne według długości tekstu")
        append(if (Prefs.openaiKey.isBlank()) ", NIEDOSTĘPNE: brak klucza OpenAI w Ustawieniach:\n" else ":\n")
        Speech.OPENAI_VOICES.forEachIndexed { i, v -> append("  ").append(i + 1).append(". ").append(v).append(" – ").append(OPENAI_INFO[v] ?: "").append('\n') }
        append("\neleven – głosy na koncie ElevenLabs")
        if (Prefs.elevenKey.isBlank()) append(", NIEDOSTĘPNE: brak klucza ElevenLabs w Ustawieniach\n")
        else {
            append(" (modele: szybki, dokładny, ekspresyjny; teraz ").append(elevenModelName()).append("):\n")
            runCatching { Speech.elevenVoices() }.onSuccess { l ->
                l.forEachIndexed { i, v -> append("  ").append(i + 1).append(". ").append(v.name).append(if (v.info.isNotBlank()) " – ${v.info}" else "").append('\n') }
            }.onFailure { append("  (nie udało się pobrać: ").append(it.message).append(")\n") }
            append("Więcej polskich głosów: action=library.\n")
        }
    }

    private fun library(): String {
        if (Prefs.elevenKey.isBlank()) return "Brak klucza ElevenLabs w Ustawieniach"
        val have = runCatching { Speech.elevenVoices().map { it.name.lowercase() }.toSet() }.getOrDefault(emptySet())
        val l = Speech.elevenLibrary().filter { it.name.lowercase() !in have }.take(40)
        if (l.isEmpty()) return "Biblioteka nie zwróciła polskich głosów"
        return "Polskie głosy z biblioteki ElevenLabs (nie ma ich jeszcze na koncie; „płatny plan” nie zadziała na darmowym koncie):\n" +
            l.mapIndexed { i, v -> "  ${i + 1}. ${v.name} – ${v.info}" }.joinToString("\n")
    }

    /** Dopasowanie po numerze z listy, dokładnej nazwie, potem fragmencie nazwy. */
    private fun <T> pick(items: List<T>, query: String, name: (T) -> String): T? {
        query.toIntOrNull()?.let { n -> return items.getOrNull(n - 1) }
        val q = query.lowercase().removePrefix("google").trim()
        q.toIntOrNull()?.let { n -> return items.getOrNull(n - 1) }
        return items.firstOrNull { name(it).lowercase() == q }
            ?: items.filter { name(it).lowercase().contains(q) }.singleOrNull()
    }

    private fun set(act: MainActivity, provider: String, voice: String, model: String): String {
        if (voice.isBlank() && provider != "eleven") return "Podaj voice – nazwę albo numer głosu z listy"
        return when (provider) {
            "google" -> {
                val g = googleVoices(act)
                val v = pick(g, voice) { it.name } ?: return "Nie ma takiego głosu Google – sprawdź list (numery 1–${g.size})"
                Prefs.ttsEngine = Speech.SYSTEM; act.runOnUiThread { Speech.setSystemVoice(v.name) }
                "Ustawione: " + googleLabel(v, g.indexOf(v))
            }
            "openai" -> {
                if (Prefs.openaiKey.isBlank()) return "Brak klucza OpenAI w Ustawieniach – tych głosów nie da się użyć"
                val v = pick(Speech.OPENAI_VOICES, voice) { it } ?: return "Nie ma takiego głosu OpenAI. Są: " + Speech.OPENAI_VOICES.joinToString()
                Prefs.ttsEngine = Speech.OPENAI; Prefs.openaiVoice = v
                "Ustawione: OpenAI „$v”"
            }
            "eleven" -> {
                if (Prefs.elevenKey.isBlank()) return "Brak klucza ElevenLabs w Ustawieniach"
                val m = if (model.isBlank()) null else Speech.ELEVEN_MODELS.firstOrNull { it.second == model || it.first == model }
                    ?: return "Nieznany model – są: " + Speech.ELEVEN_MODELS.joinToString { it.second }
                val note = if (voice.isBlank()) {
                    if (m == null) return "Podaj voice albo model"
                    "Głos bez zmian: „${Prefs.elevenVoiceName}”"
                } else {
                    val all = Speech.elevenVoices()
                    val v = pick(all, voice) { it.name } ?: return "Nie ma takiego głosu na koncie ElevenLabs – sprawdź list albo library"
                    Prefs.elevenVoice = v.id; Prefs.elevenVoiceName = v.name
                    "Ustawione: ElevenLabs „${v.name}”" + if (v.info.contains("płatny")) " (uwaga: z biblioteki – na darmowym koncie może nie zadziałać, wtedy czyta głos Google)" else ""
                }
                Prefs.ttsEngine = Speech.ELEVEN
                if (m != null) Prefs.elevenModel = m.first
                if (Speech.elevenPaused()) Prefs.elevenPausedUntil = 0
                "$note, model ${elevenModelName()}"
            }
            "library" -> {
                if (Prefs.elevenKey.isBlank()) return "Brak klucza ElevenLabs w Ustawieniach"
                val have = runCatching { Speech.elevenVoices().map { it.name.lowercase() }.toSet() }.getOrDefault(emptySet())
                val l = Speech.elevenLibrary().filter { it.name.lowercase() !in have }.take(40)
                val v = pick(l, voice) { it.name } ?: return "Nie ma takiego głosu w bibliotece – sprawdź library"
                val id = Speech.elevenAdd(v)
                Prefs.ttsEngine = Speech.ELEVEN; Prefs.elevenVoice = id; Prefs.elevenVoiceName = v.name
                if (Speech.elevenPaused()) Prefs.elevenPausedUntil = 0
                "Dodany do konta ElevenLabs i ustawiony: „${v.name}”" + if (!v.free) " (płatny plan – na darmowym koncie czyta wtedy głos Google)" else ""
            }
            else -> "provider musi być: google, openai, eleven albo library"
        }
    }
}
