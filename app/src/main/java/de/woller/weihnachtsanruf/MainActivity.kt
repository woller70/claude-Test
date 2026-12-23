package de.woller.weihnachtsanruf

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var store: Store
    private val cal: Calendar = Calendar.getInstance()
    private var tts: TextToSpeech? = null
    private var ttsOk = false
    private var ttsChecked = false
    private var voices = listOf<String>()

    private fun <T : View> v(id: Int): T = findViewById(id)
    private fun fmt(p: String, t: Long) = SimpleDateFormat(p, Locale.GERMANY).format(Date(t))

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        store = Store(this)
        v<EditText>(R.id.name).setText(store.name)
        v<EditText>(R.id.sub).setText(store.sub)
        v<EditText>(R.id.message).setText(store.message)
        v<SeekBar>(R.id.pitch).progress = store.pitch
        v<SeekBar>(R.id.rate).progress = store.rate
        v<Switch>(R.id.speaker).isChecked = store.speaker
        v<Switch>(R.id.loud).isChecked = store.loud

        val saved = b?.getLong("cal") ?: store.at
        if (saved > System.currentTimeMillis()) cal.timeInMillis = saved
        else {
            // Vorschlag: Heiligabend 17 Uhr, sonst in einer Stunde
            cal.set(cal.get(Calendar.YEAR), Calendar.DECEMBER, 24, 17, 0, 0)
            if (cal.timeInMillis < System.currentTimeMillis()) cal.timeInMillis = System.currentTimeMillis() + 3_600_000
        }
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)

        v<Button>(R.id.date).setOnClickListener {
            DatePickerDialog(this, { _, y, m, d -> cal.set(y, m, d); refresh() },
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
        v<Button>(R.id.time).setOnClickListener {
            TimePickerDialog(this, { _, h, m -> cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, m); refresh() },
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }
        v<Button>(R.id.plan).setOnClickListener {
            save()
            if (cal.timeInMillis <= System.currentTimeMillis()) toast("Der Zeitpunkt liegt in der Vergangenheit.")
            else if (allowed()) { Alarm.plan(this, cal.timeInMillis); toast("Anruf ist geplant.") }
            refresh()
        }
        v<Button>(R.id.cancel).setOnClickListener { Alarm.cancel(this); refresh() }
        v<Button>(R.id.test).setOnClickListener {
            save()
            if (allowed()) { Alarm.test(this); toast("Sperre jetzt das Handy, es klingelt gleich.") }
        }
        v<Button>(R.id.listen).setOnClickListener {
            save()
            val t = tts
            if (t == null || !ttsOk) toast("Die Sprachausgabe ist noch nicht bereit.")
            else if (t.isSpeaking) t.stop()
            else {
                store.applyVoice(t)
                t.speak("Ho ho ho! Hier spricht der Weihnachtsmann, direkt vom Nordpol!", TextToSpeech.QUEUE_FLUSH, null, "probe")
            }
        }
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onStart() {
        super.onStart()
        tts = TextToSpeech(this) { status -> runOnUiThread { onTts(status) } }
    }

    private fun onTts(status: Int) {
        val t = tts ?: return
        ttsChecked = true
        ttsOk = status == TextToSpeech.SUCCESS && store.applyVoice(t)
        val list = if (ttsOk) Store.germanVoices(t) else emptyList()
        voices = listOf("") + list.map { it.name }
        val labels = listOf("Standardstimme") + list.mapIndexed { i, _ -> "Stimme ${i + 1}" }
        v<Spinner>(R.id.voice).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
            setSelection(voices.indexOf(store.voice).coerceAtLeast(0))
        }
        refresh()
    }

    override fun onResume() { super.onResume(); refresh() }
    override fun onPause() { save(); super.onPause() }
    override fun onStop() { tts?.shutdown(); tts = null; ttsOk = false; ttsChecked = false; super.onStop() }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putLong("cal", cal.timeInMillis)
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) = refresh()

    private fun save() {
        store.name = v<EditText>(R.id.name).text.toString()
        store.sub = v<EditText>(R.id.sub).text.toString()
        store.message = v<EditText>(R.id.message).text.toString()
        store.pitch = v<SeekBar>(R.id.pitch).progress
        store.rate = v<SeekBar>(R.id.rate).progress
        store.speaker = v<Switch>(R.id.speaker).isChecked
        store.loud = v<Switch>(R.id.loud).isChecked
        voices.getOrNull(v<Spinner>(R.id.voice).selectedItemPosition)?.let { store.voice = it }
    }

    /** Was noch fehlt: Text für den Knopf und die passende Einstellungsseite. */
    private fun missing(): Pair<String, Intent>? {
        val nm = getSystemService(NotificationManager::class.java)
        val pkg = Uri.parse("package:$packageName")
        if (!nm.areNotificationsEnabled()) return "Benachrichtigungen erlauben" to
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) return "Anruf im Vollbild erlauben" to
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
        if (Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager::class.java).canScheduleExactAlarms())
            return "Wecker erlauben" to Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
        return null
    }

    private fun allowed(): Boolean {
        val m = missing() ?: return true
        toast("Bitte zuerst oben: ${m.first}")
        return false
    }

    private fun refresh() {
        v<Button>(R.id.date).text = fmt("EEE, d. MMM yyyy", cal.timeInMillis)
        v<Button>(R.id.time).text = fmt("HH:mm", cal.timeInMillis) + " Uhr"
        val at = store.at
        val planned = at > System.currentTimeMillis()
        v<TextView>(R.id.status).text =
            if (planned) "Geplant: ${fmt("EEEE, d. MMMM, HH:mm", at)} Uhr" else "Noch kein Anruf geplant."
        v<View>(R.id.cancel).visibility = if (planned) View.VISIBLE else View.GONE
        val fix = missing()
            ?: if (ttsChecked && !ttsOk) "Deutsche Stimme installieren" to Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA) else null
        v<Button>(R.id.fix).apply {
            visibility = if (fix == null) View.GONE else View.VISIBLE
            text = fix?.first
            setOnClickListener {
                try { startActivity(fix!!.second) } catch (e: Exception) {
                    toast("Bitte in den Handy-Einstellungen öffnen: ${fix?.first}")
                }
            }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
