package de.woller.weihnachtsanruf

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.io.File

/** Klingelt, "nimmt ab" und liest den Text vor. Die Anzeige liegt in CallActivity. */
class CallService : Service() {

    enum class State { IDLE, RINGING, ACTIVE }

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var audio: AudioManager
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wake: PowerManager.WakeLock? = null
    private var tts: TextToSpeech? = null
    private var player: MediaPlayer? = null
    private val items = mutableListOf<Any>()
    private var waiting = 0
    private var prepared = false
    private var sound: File? = null
    private val voiceAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var wantSpeak = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        audio = getSystemService(AudioManager::class.java)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_RING, "Eingehender Anruf", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
        nm.createNotificationChannel(
            NotificationChannel(CH_INFO, "Laufende und verpasste Anrufe", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            RING -> {
                show(if (state == State.ACTIVE) ongoing() else incoming())
                if (state == State.IDLE) ring()
            }
            ACCEPT -> if (state == State.RINGING) accept() else if (state == State.IDLE) stopSelf()
            HANGUP -> end(false)
            SPEAKER -> { speakerOn = !speakerOn; route(); listener?.invoke() }
            else -> if (state == State.IDLE) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun show(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ID, n)
    }

    // ---- Klingeln ----

    private fun ring() {
        state = State.RINGING
        speakerOn = store.speaker
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "weihnachtsanruf:call").apply { acquire(20 * 60_000L) }

        val attrs = AudioAttributes.Builder()
            .setUsage(if (store.loud) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        // Der im Handy eingestellte Klingelton
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE)
        if (store.loud || audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) try {
            // "Kein Klingelton" (uri == null) wird wie bei echten Anrufen respektiert, ausser bei "auch lautlos".
            val use = uri ?: if (store.loud) RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) else null
            ringtone = use?.let { RingtoneManager.getRingtone(this, it) }?.apply {
                audioAttributes = attrs
                isLooping = true
                play()
            }
            Log.i(TAG, "ringtone uri=$use playing=${ringtone?.isPlaying}")
        } catch (e: Exception) {
            Log.e(TAG, "ringtone", e)
        }
        if (store.loud || audio.ringerMode != AudioManager.RINGER_MODE_SILENT) {
            @Suppress("DEPRECATION")
            vibrator = (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).also {
                it.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 1000, 1000), 0), attrs)
            }
        }
        ui.postDelayed({ if (state == State.RINGING) end(true) }, 45_000)

        tts = TextToSpeech(applicationContext) { status -> ui.post { onTts(status) } }
        listener?.invoke()
    }

    private fun stopRinging() {
        ringtone?.stop(); ringtone = null
        vibrator?.cancel(); vibrator = null
    }

    // ---- Gespräch ----

    private fun accept() {
        stopRinging()
        state = State.ACTIVE
        since = android.os.SystemClock.elapsedRealtime()
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        route()
        show(ongoing())
        listener?.invoke()
        ui.postDelayed({ wantSpeak = true; speak() }, 900)
    }

    private fun onTts(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            Log.e(TAG, "tts init failed $status")
            problem = "Keine Sprachausgabe gefunden"
            listener?.invoke()
            return
        }
        if (!store.applyVoice(t)) problem = "Deutsche Stimme fehlt"
        t.setAudioAttributes(voiceAttrs)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = finished(id, true)
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = finished(id, false)
        })
        Log.i(TAG, "tts ready problem=$problem")
        prepare(t)
    }

    /** Schon beim Klingeln alles in Dateien sprechen lassen, damit spaeter nichts abgeschnitten wird. */
    private fun prepare(t: TextToSpeech) {
        val dir = File(cacheDir, "tts").apply { deleteRecursively(); mkdirs() }
        items.clear()
        items += LEAD
        Store.parts(store.message).forEachIndexed { i, part ->
            if (part is Long) items += part
            else {
                if (items.last() is File) items += GAP
                items += File(dir, "f$i.wav")
            }
        }
        items += TAIL
        val texts = Store.parts(store.message)
        waiting = texts.count { it is String }
        if (waiting == 0) { fallback("kein Text"); return }
        texts.forEachIndexed { i, part ->
            if (part is String && t.synthesizeToFile(part, null, File(dir, "f$i.wav"), "f$i") != TextToSpeech.SUCCESS)
                finished("f$i", false)
        }
    }

    /** Kommt aus einem Hintergrund-Thread der Sprachausgabe. */
    private fun finished(id: String?, ok: Boolean) {
        if (id == LAST) { ui.postDelayed({ end(false) }, 1500); return }
        if (id?.startsWith("f") != true) return
        ui.post {
            if (tts == null || prepared) return@post
            if (!ok) { fallback("Fehler bei $id"); return@post }
            if (--waiting > 0) return@post
            val out = File(cacheDir, "anruf.wav")
            try {
                Log.i(TAG, "text prepared ms=${Wav.join(items, out)}")
                sound = out
                prepared = true
                speak()
            } catch (e: Exception) {
                fallback(e.toString())
            }
        }
    }

    private fun fallback(why: String) {
        Log.w(TAG, "live speech: $why")
        sound = null
        prepared = true
        tts?.stop()
        speak()
    }

    private fun speak() {
        if (!prepared || !wantSpeak || state != State.ACTIVE) return
        wantSpeak = false
        val f = sound
        if (f == null) { speakLive(); return }
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(voiceAttrs)
                setDataSource(f.path)
                setOnCompletionListener { Log.i(TAG, "playback done"); ui.postDelayed({ end(false) }, 800) }
                setOnErrorListener { _, what, extra -> Log.e(TAG, "player $what $extra"); end(false); true }
                prepare()
                start()
            }
            Log.i(TAG, "playback start")
        } catch (e: Exception) {
            Log.e(TAG, "player", e)
            player?.release(); player = null
            speakLive()
        }
    }

    /** Reserve, falls die Sprachausgabe keine Dateien schreiben kann. */
    private fun speakLive() {
        val t = tts ?: return
        Store.parts(store.message).forEachIndexed { i, part ->
            if (part is Long) t.playSilentUtterance(part, TextToSpeech.QUEUE_ADD, "p$i")
            else t.speak(part as String, TextToSpeech.QUEUE_ADD, null, "s$i")
        }
        t.playSilentUtterance(300, TextToSpeech.QUEUE_ADD, LAST)
    }

    @Suppress("DEPRECATION")
    private fun route() {
        if (state != State.ACTIVE) return
        if (audio.mode != AudioManager.MODE_IN_COMMUNICATION) audio.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= 31) {
            if (speakerOn) audio.availableCommunicationDevices
                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                ?.let { audio.setCommunicationDevice(it) }
            else audio.clearCommunicationDevice()
        } else audio.isSpeakerphoneOn = speakerOn
    }

    private fun end(missed: Boolean) {
        if (state == State.IDLE) { stopSelf(); return }
        val wasActive = state == State.ACTIVE
        stopRinging()
        ui.removeCallbacksAndMessages(null)
        tts?.stop(); tts?.shutdown(); tts = null
        player?.release(); player = null
        if (wasActive) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice() else audio.isSpeakerphoneOn = false
            audio.mode = AudioManager.MODE_NORMAL
        }
        state = State.IDLE
        problem = null
        listener?.invoke()
        if (wake?.isHeld == true) wake?.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (missed) getSystemService(NotificationManager::class.java).notify(
            ID + 1, Notification.Builder(this, CH_INFO).setSmallIcon(R.drawable.ic_call)
                .setContentTitle("Verpasster Anruf").setContentText(store.name).setAutoCancel(true).build())
        stopSelf()
    }

    override fun onDestroy() {
        if (state != State.IDLE) end(false)
        super.onDestroy()
    }

    // ---- Benachrichtigungen ----

    private fun activity(action: String?, code: Int) = PendingIntent.getActivity(
        this, code, Intent(this, CallActivity::class.java).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun hangup() = PendingIntent.getService(
        this, 3, Intent(this, CallService::class.java).setAction(HANGUP), PendingIntent.FLAG_IMMUTABLE)

    private fun base(channel: String) = Notification.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_call)
        .setContentTitle(store.name)
        .setCategory(Notification.CATEGORY_CALL)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .setOngoing(true)

    private fun person(): Person {
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        getDrawable(R.drawable.santa)!!.apply { setBounds(0, 0, 192, 192); draw(Canvas(b)) }
        return Person.Builder().setName(store.name).setImportant(true).setIcon(Icon.createWithBitmap(b)).build()
    }

    private fun incoming(): Notification {
        val full = activity(null, 1)
        val answer = activity(ACCEPT, 2)
        val b = base(CH_RING).setContentText("Eingehender Anruf")
            .setContentIntent(full).setFullScreenIntent(full, true)
        if (Build.VERSION.SDK_INT >= 31) b.setStyle(Notification.CallStyle.forIncomingCall(person(), hangup(), answer))
        else b.addAction(action("Ablehnen", hangup())).addAction(action("Annehmen", answer))
        return b.build()
    }

    private fun ongoing(): Notification {
        val b = base(CH_INFO).setContentText("Laufender Anruf").setContentIntent(activity(null, 1))
        if (Build.VERSION.SDK_INT >= 31) b.setStyle(Notification.CallStyle.forOngoingCall(person(), hangup()))
        else b.addAction(action("Auflegen", hangup()))
        return b.build()
    }

    private fun action(label: String, pi: PendingIntent) =
        Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_call), label, pi).build()

    companion object {
        const val TAG = "Weihnachtsanruf"
        const val RING = "RING"
        const val ACCEPT = "ACCEPT"
        const val HANGUP = "HANGUP"
        const val SPEAKER = "SPEAKER"
        private const val LAST = "last"
        private const val LEAD = 600L // Stille vorweg, bis der Hoerer wirklich an ist
        private const val GAP = 250L
        private const val TAIL = 500L
        private const val ID = 24
        private const val CH_RING = "ring"
        private const val CH_INFO = "info"

        // Service und Anzeige laufen im selben Prozess auf dem Main-Thread.
        var state = State.IDLE; private set
        var speakerOn = false; private set
        var since = 0L; private set
        var problem: String? = null; private set
        var listener: (() -> Unit)? = null

        fun send(ctx: Context, action: String) {
            ctx.startService(Intent(ctx, CallService::class.java).setAction(action))
        }
    }
}
