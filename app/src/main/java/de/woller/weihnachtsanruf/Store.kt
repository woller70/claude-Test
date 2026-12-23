package de.woller.weihnachtsanruf

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/** Gespeicherte Einstellungen. */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("anruf", Context.MODE_PRIVATE)

    private fun str(k: String, v: String) = p.edit().putString(k, v).apply()
    private fun bool(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()

    var name: String
        get() = p.getString("name", null)?.takeIf { it.isNotBlank() } ?: "Weihnachtsmann"
        set(v) = str("name", v.trim())
    var sub: String
        get() = p.getString("sub", null) ?: "Nordpol"
        set(v) = str("sub", v.trim())
    var message: String
        get() = p.getString("message", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_TEXT
        set(v) = str("message", v)
    var voice: String
        get() = p.getString("voice", null) ?: ""
        set(v) = str("voice", v)
    var pitch: Int
        get() = p.getInt("pitch", 25)
        set(v) = p.edit().putInt("pitch", v).apply()
    var rate: Int
        get() = p.getInt("rate", 40)
        set(v) = p.edit().putInt("rate", v).apply()
    var speaker: Boolean
        get() = p.getBoolean("speaker", false)
        set(v) = bool("speaker", v)
    var loud: Boolean
        get() = p.getBoolean("loud", false)
        set(v) = bool("loud", v)
    /** Geplanter Zeitpunkt in Millisekunden, 0 = nichts geplant. */
    var at: Long
        get() = p.getLong("at", 0L)
        set(v) = p.edit().putLong("at", v).apply()

    fun applyVoice(tts: TextToSpeech): Boolean {
        val ok = tts.setLanguage(Locale.GERMANY) >= TextToSpeech.LANG_AVAILABLE
        germanVoices(tts).firstOrNull { it.name == voice }?.let { tts.voice = it }
        tts.setPitch(0.4f + pitch / 100f * 1.2f)
        tts.setSpeechRate(0.5f + rate / 100f)
        return ok
    }

    companion object {
        const val DEFAULT_TEXT = "Ho ho ho! Hier spricht der Weihnachtsmann, direkt vom Nordpol!\n" +
            "Hörst du mich gut?\n[Pause]\n" +
            "Wie schön! Meine Wichtel packen gerade die letzten Geschenke ein, und Rudolph ist schon ganz aufgeregt.\n" +
            "Sag mal, warst du dieses Jahr auch brav?\n[Pause 4]\n" +
            "Das habe ich mir gedacht! Jetzt muss ich aber los, der Schlitten wartet.\n" +
            "Ich wünsche dir frohe Weihnachten! Ho ho ho!"

        fun germanVoices(tts: TextToSpeech): List<Voice> = try {
            tts.voices.orEmpty().filter {
                it.locale.language == "de" && !it.isNetworkConnectionRequired &&
                    !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }.sortedBy { it.name }
        } catch (e: Exception) {
            emptyList()
        }

        private val PAUSE = Regex("\\[\\s*pause\\s*(\\d+)?\\s*]", RegexOption.IGNORE_CASE)

        /** Zerlegt den Text in Sprechstücke (String) und Pausen (Long, Millisekunden). */
        fun parts(text: String): List<Any> {
            val out = mutableListOf<Any>()
            fun say(s: String) = s.split(Regex("\\n+|(?<=[.!?])\\s+")).map { it.trim() }
                .filter { t -> t.any { it.isLetterOrDigit() } }
                .forEach { out.addAll(it.chunked(3500)) }
            var pos = 0
            for (m in PAUSE.findAll(text)) {
                say(text.substring(pos, m.range.first))
                out.add((m.groupValues[1].toLongOrNull() ?: 3L).coerceIn(1L, 30L) * 1000L)
                pos = m.range.last + 1
            }
            say(text.substring(pos))
            return out
        }
    }
}
