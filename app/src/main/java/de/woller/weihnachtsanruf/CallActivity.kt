package de.woller.weihnachtsanruf

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.TextView
import de.woller.weihnachtsanruf.CallService.State

class CallActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { render(); ui.postDelayed(this, 500) }
    }
    private var muted = false
    private var closing = false
    private var proximity: PowerManager.WakeLock? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_call)
        val store = Store(this)
        findViewById<TextView>(R.id.name).text = store.name
        findViewById<TextView>(R.id.sub).text = store.sub
        findViewById<View>(R.id.accept).setOnClickListener { CallService.send(this, CallService.ACCEPT) }
        findViewById<View>(R.id.decline).setOnClickListener { CallService.send(this, CallService.HANGUP) }
        findViewById<View>(R.id.speaker).setOnClickListener { CallService.send(this, CallService.SPEAKER) }
        findViewById<View>(R.id.mute).setOnClickListener { muted = !muted; render() }
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK))
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "weihnachtsanruf:ohr")
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent) {
        if (i.action == CallService.ACCEPT) {
            i.action = null
            CallService.send(this, CallService.ACCEPT)
        }
    }

    override fun onStart() {
        super.onStart()
        CallService.listener = { render() }
        ui.post(tick)
    }

    override fun onStop() {
        ui.removeCallbacks(tick)
        super.onStop()
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        if (proximity?.isHeld == true) proximity?.release()
        if (isFinishing) CallService.listener = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        moveTaskToBack(true) // wie beim Telefon: Zurueck beendet den Anruf nicht
    }

    private fun render() {
        val state = findViewById<TextView>(R.id.state)
        if (CallService.state == State.IDLE) {
            if (closing) return
            closing = true
            state.text = "Anruf beendet"
            if (proximity?.isHeld == true) proximity?.release()
            ui.postDelayed({ finishAndRemoveTask() }, 900)
            return
        }
        val active = CallService.state == State.ACTIVE
        volumeControlStream = if (active) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_RING
        val s = ((SystemClock.elapsedRealtime() - CallService.since) / 1000).toInt()
        state.text = when {
            !active -> "Eingehender Anruf"
            CallService.problem != null -> CallService.problem
            else -> String.format("%02d:%02d", s / 60, s % 60)
        }
        findViewById<View>(R.id.tools).visibility = if (active) View.VISIBLE else View.INVISIBLE
        findViewById<View>(R.id.acceptBox).visibility = if (active) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.declineLabel).text = if (active) "Auflegen" else "Ablehnen"
        toggle(R.id.speaker, CallService.speakerOn)
        toggle(R.id.mute, muted)
        proximity?.let {
            val want = active && !CallService.speakerOn
            if (want && !it.isHeld) it.acquire(20 * 60_000L)
            if (!want && it.isHeld) it.release()
        }
    }

    private fun toggle(id: Int, on: Boolean) {
        val v = findViewById<ImageButton>(id)
        if (v.tag == on) return
        v.tag = on
        v.setBackgroundResource(if (on) R.drawable.circle_on else R.drawable.circle_off)
        v.imageTintList = ColorStateList.valueOf(if (on) Color.parseColor("#101B2B") else Color.WHITE)
        v.isSelected = on
    }
}
