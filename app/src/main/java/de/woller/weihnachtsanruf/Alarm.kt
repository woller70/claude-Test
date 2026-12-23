package de.woller.weihnachtsanruf

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

object Alarm {
    private const val PLAN = 1
    private const val TEST = 2

    private fun pending(ctx: Context, code: Int) = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, AlarmReceiver::class.java).putExtra("plan", code == PLAN),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun set(ctx: Context, at: Long, code: Int) {
        val show = PendingIntent.getActivity(
            ctx, 9, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        ctx.getSystemService(AlarmManager::class.java)
            .setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending(ctx, code))
    }

    fun plan(ctx: Context, at: Long) {
        set(ctx, at, PLAN)
        Store(ctx).at = at
    }

    fun test(ctx: Context) = set(ctx, System.currentTimeMillis() + 10_000, TEST)

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx, PLAN))
        Store(ctx).at = 0
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.getBooleanExtra("plan", false)) Store(ctx).at = 0
        ctx.startForegroundService(Intent(ctx, CallService::class.java).setAction(CallService.RING))
    }
}

/** Android vergisst Wecker beim Neustart, deshalb neu setzen. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val at = Store(ctx).at
        if (at > System.currentTimeMillis()) Alarm.plan(ctx, at) else if (at != 0L) Store(ctx).at = 0
    }
}
