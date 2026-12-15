package com.zardov.grandfather

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/** Напоминания о лекарствах: в заданное время телефон говорит вслух и повторяет, пока не отметят приём. */
object Pills {
    private const val MAX_TIMES = 8
    private const val MAX_ATTEMPTS = 3
    const val REPEAT_MS = 5 * 60 * 1000L

    fun nextTrigger(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now.timeInMillis + 1000) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    private fun pending(context: Context, index: Int, attempt: Int, flags: Int, extras: Intent.() -> Unit = {}): PendingIntent? {
        val i = Intent(context, PillReceiver::class.java).apply(extras)
        return PendingIntent.getBroadcast(context, index * 10 + attempt, i, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun cancelAll(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        for (index in 0 until MAX_TIMES) for (attempt in 0..MAX_ATTEMPTS) {
            val pi = pending(context, index, attempt, PendingIntent.FLAG_NO_CREATE) ?: continue
            am.cancel(pi)
            pi.cancel()
        }
    }

    /** Пересоздаёт все напоминания по текущим настройкам. */
    fun rescheduleAll(context: Context) {
        cancelAll(context)
        for ((index, t) in AppPrefs(context).pillTimeList().withIndex()) {
            val at = nextTrigger(t.first, t.second)
            schedule(context, index, t.first, t.second, at, attempt = 0, scheduled = at)
        }
    }

    fun schedule(context: Context, index: Int, hour: Int, minute: Int, at: Long, attempt: Int, scheduled: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, index, attempt, PendingIntent.FLAG_UPDATE_CURRENT) {
            putExtra("index", index)
            putExtra("hour", hour)
            putExtra("minute", minute)
            putExtra("attempt", attempt)
            putExtra("scheduled", scheduled)
        } ?: return
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        // setAlarmClock работает в режиме сна и не требует особого разрешения на точные будильники.
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
    }

    fun maxAttempts() = MAX_ATTEMPTS
}

class PillReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val index = intent.getIntExtra("index", 0)
        val hour = intent.getIntExtra("hour", 0)
        val minute = intent.getIntExtra("minute", 0)
        val attempt = intent.getIntExtra("attempt", 0)
        val scheduled = intent.getLongExtra("scheduled", 0L)

        // Завтрашнее напоминание ставим сразу, чтобы оно не пропало, даже если что-то пойдёт не так.
        if (attempt == 0) {
            val next = Pills.nextTrigger(hour, minute)
            Pills.schedule(context, index, hour, minute, next, 0, next)
        }

        // Уже отметили приём после назначенного времени — молчим.
        if (LogStore(context, "pills").lastMillis() >= scheduled) return

        if (attempt < Pills.maxAttempts()) {
            Pills.schedule(
                context, index, hour, minute,
                System.currentTimeMillis() + Pills.REPEAT_MS, attempt + 1, scheduled,
            )
        }

        ensureAudible(context)
        val text = AppPrefs(context).pillText +
            (if (attempt > 0) ". Скажите: я выпил таблетку, когда выпьете" else "")

        val pr = goAsync()
        val done = AtomicBoolean(false)
        fun finish() {
            if (done.compareAndSet(false, true)) pr.finish()
        }
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 9000)
        Speaker.get(context).speak(text) { finish() }
    }

    private fun ensureAudible(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val min = (max * 0.6).toInt()
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) < min) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, min, 0)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Pills.rescheduleAll(context)
    }
}
