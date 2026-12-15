package com.zardov.grandfather

import android.annotation.SuppressLint
import android.app.Application
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Всё, что приложение делает с телефоном. Каждое действие возвращает фразу для озвучки. */
class Actions(private val app: Application) {

    private val prefs = AppPrefs(app)
    private val audio = app.getSystemService(AudioManager::class.java)
    private var torchOn = false

    // ---------- вспомогательное ----------

    private fun start(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            app.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    private fun plural(n: Int, one: String, few: String, many: String): String {
        val a = n % 100
        val b = n % 10
        return if (a in 11..19) many else when (b) {
            1 -> one
            2, 3, 4 -> few
            else -> many
        }
    }

    private fun hmText(h: Int, m: Int): String =
        if (m == 0) "$h ${plural(h, "час", "часа", "часов")}"
        else "$h ${plural(h, "час", "часа", "часов")} $m ${plural(m, "минута", "минуты", "минут")}"

    private fun durText(sec: Int): String {
        val h = sec / 3600
        val m = sec % 3600 / 60
        val s = sec % 60
        val parts = ArrayList<String>()
        if (h > 0) parts += "$h ${plural(h, "час", "часа", "часов")}"
        if (m > 0) parts += "$m ${plural(m, "минуту", "минуты", "минут")}"
        if (s > 0) parts += "$s ${plural(s, "секунду", "секунды", "секунд")}"
        return parts.joinToString(" ")
    }

    private val months = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )
    private val days = listOf("воскресенье", "понедельник", "вторник", "среда", "четверг", "пятница", "суббота")

    fun dateTimeText(millis: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        val hm = SimpleDateFormat("H:mm", Locale("ru")).format(c.time)
        return "${c.get(Calendar.DAY_OF_MONTH)} ${months[c.get(Calendar.MONTH)]} в $hm"
    }

    // ---------- время, дата, батарея ----------

    fun timeText(): String {
        val c = Calendar.getInstance()
        val h = c.get(Calendar.HOUR_OF_DAY)
        val m = c.get(Calendar.MINUTE)
        return if (m == 0) "Сейчас ровно ${hmText(h, 0)}" else "Сейчас ${hmText(h, m)}"
    }

    fun dateText(): String {
        val c = Calendar.getInstance()
        return "Сегодня ${days[c.get(Calendar.DAY_OF_WEEK) - 1]}, " +
            "${c.get(Calendar.DAY_OF_MONTH)} ${months[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)} года"
    }

    fun batteryText(): String {
        val bm = app.getSystemService(BatteryManager::class.java)
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val st = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = st?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val base = "Заряд $pct ${plural(pct, "процент", "процента", "процентов")}"
        return if (charging) "$base. Телефон заряжается" else base
    }

    // ---------- звук, свет, яркость ----------

    fun volume(delta: Int): String {
        repeat(kotlin.math.abs(delta)) {
            audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (delta > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI,
            )
        }
        return if (delta > 0) "Сделал громче" else "Сделал тише"
    }

    fun volumeMax(): String {
        audio.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            AudioManager.FLAG_SHOW_UI,
        )
        return "Громкость на максимуме"
    }

    fun ringer(silent: Boolean): String {
        audio.ringerMode = if (silent) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
        return if (silent) "Звонок выключен, только вибрация" else "Звук включён"
    }

    fun torch(on: Boolean): String {
        val cam = app.getSystemService(CameraManager::class.java)
        val id = cam.cameraIdList.firstOrNull {
            cam.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "На телефоне нет фонарика"
        cam.setTorchMode(id, on)
        torchOn = on
        return if (on) "Фонарик включён" else "Фонарик выключен"
    }

    fun brightness(delta: Int): String {
        if (!Settings.System.canWrite(app)) {
            start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${app.packageName}")))
            return "Разрешите изменять яркость и нажмите назад"
        }
        val cr = app.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (cur + delta).coerceIn(20, 255))
        return if (delta > 0) "Сделал ярче" else "Сделал темнее"
    }

    fun dnd(on: Boolean): String {
        val nm = app.getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) {
            start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return "Разрешите доступ к режиму не беспокоить и нажмите назад"
        }
        nm.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL,
        )
        return if (on) "Не беспокоить включено" else "Не беспокоить выключено"
    }

    // ---------- будильник, таймер ----------

    fun setAlarm(h: Int, m: Int): String {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Помощник")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (start(i)) "Поставил будильник на ${hmText(h, m)}" else "Не получилось поставить будильник"
    }

    fun alarmIn(seconds: Int): String {
        val c = Calendar.getInstance().apply { add(Calendar.SECOND, seconds) }
        if (c.get(Calendar.SECOND) >= 30) c.add(Calendar.MINUTE, 1)
        val r = setAlarm(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
        return if (r.startsWith("Поставил")) "Разбужу вас через ${durText(seconds)}. $r" else r
    }

    fun setTimer(seconds: Int): String {
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Помощник")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (start(i)) "Таймер на ${durText(seconds)}" else "Не получилось поставить таймер"
    }

    // ---------- приложения ----------

    fun openApp(target: String): Boolean {
        if (target == "camera") return start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        val packages = when (target) {
            "whatsapp" -> listOf("com.whatsapp", "com.whatsapp.w4b")
            "telegram" -> listOf("org.telegram.messenger", "org.telegram.messenger.web")
            "youtube" -> listOf("com.google.android.youtube")
            "gallery" -> listOf("com.sec.android.gallery3d", "com.google.android.apps.photos")
            "settings" -> listOf("com.android.settings")
            else -> emptyList()
        }
        for (p in packages) {
            val i = app.packageManager.getLaunchIntentForPackage(p) ?: continue
            return start(i)
        }
        return false
    }

    fun appTitle(target: String): String = when (target) {
        "camera" -> "камеру"
        "whatsapp" -> "ватсап"
        "telegram" -> "телеграм"
        "youtube" -> "ютуб"
        "gallery" -> "галерею"
        "settings" -> "настройки"
        else -> target
    }

    fun openMusic(): Boolean =
        start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))

    // ---------- звонки ----------

    fun resolveAlias(spoken: String): String {
        for ((k, v) in prefs.aliasMap()) {
            if (CommandParser.nameScore(spoken, k) >= 0.99) return v
        }
        return spoken
    }

    fun dial(number: String) {
        start(Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}")))
    }

    data class Missed(val number: String, val name: String, val time: Long)

    fun missedCalls(): List<Missed> {
        val out = ArrayList<Missed>()
        app.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE),
            "${CallLog.Calls.TYPE} = ?",
            arrayOf(CallLog.Calls.MISSED_TYPE.toString()),
            "${CallLog.Calls.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext() && out.size < 5) {
                val number = c.getString(0).orEmpty()
                val cached = c.getString(1)
                val name = if (!cached.isNullOrBlank()) cached else ContactResolver.nameByNumber(app, number)
                out += Missed(number, name, c.getLong(2))
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    fun hangUp(): String {
        val tc = app.getSystemService(TelecomManager::class.java)
        return if (Build.VERSION.SDK_INT >= 28 && tc.endCall()) "Положил трубку" else "Сейчас нет звонка"
    }

    @Suppress("DEPRECATION")
    fun answerRinging() {
        app.getSystemService(TelecomManager::class.java).acceptRingingCall()
    }

    // ---------- SMS, SOS ----------

    @Suppress("DEPRECATION")
    private fun smsManager(): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) app.getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    fun sendSms(number: String, text: String) {
        val sm = smsManager()
        sm.sendMultipartTextMessage(number, null, sm.divideMessage(text), null, null)
    }

    @SuppressLint("MissingPermission")
    fun locationLink(): String? {
        val lm = app.getSystemService(LocationManager::class.java)
        val best = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull {
                try {
                    lm.getLastKnownLocation(it)
                } catch (e: SecurityException) {
                    null
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
            .maxByOrNull { it.time } ?: return null
        return "https://maps.google.com/?q=${best.latitude},${best.longitude}"
    }

    // ---------- баланс (USSD) ----------

    fun balance(onResult: (String) -> Unit) {
        val tm = app.getSystemService(TelephonyManager::class.java)
        tm.sendUssdRequest(
            prefs.ussd,
            object : TelephonyManager.UssdResponseCallback() {
                override fun onReceiveUssdResponse(telephonyManager: TelephonyManager, request: String, response: CharSequence) {
                    onResult(response.toString())
                }

                override fun onReceiveUssdResponseFailed(telephonyManager: TelephonyManager, request: String, failureCode: Int) {
                    onResult("Не удалось узнать баланс")
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    // ---------- календарь, дни рождения ----------

    fun calendarToday(): String {
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = start + 24L * 3600 * 1000
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, start)
            ContentUris.appendId(it, end)
        }.build()

        val fmt = SimpleDateFormat("H:mm", Locale("ru"))
        val items = ArrayList<String>()
        app.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
            null, null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(0).orEmpty().ifBlank { "событие" }
                items += if (c.getInt(2) == 1) "весь день $title" else "в ${fmt.format(c.getLong(1))} $title"
            }
        }
        return if (items.isEmpty()) "На сегодня ничего не запланировано"
        else "На сегодня ${items.size} ${plural(items.size, "событие", "события", "событий")}: ${items.joinToString(". ")}"
    }

    fun birthdaysToday(): String {
        val now = Calendar.getInstance()
        val month = now.get(Calendar.MONTH) + 1
        val day = now.get(Calendar.DAY_OF_MONTH)
        val names = LinkedHashSet<String>()
        app.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE),
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
            arrayOf(
                ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString(),
            ),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val d = c.getString(1) ?: continue
                val parts = d.removePrefix("--").split('-')
                val (m, dd) = when {
                    d.startsWith("--") && parts.size == 2 -> parts[0] to parts[1]
                    parts.size == 3 -> parts[1] to parts[2]
                    else -> continue
                }
                if (m.toIntOrNull() == month && dd.toIntOrNull() == day) names += name
            }
        }
        return if (names.isEmpty()) "Сегодня ни у кого из контактов нет дня рождения"
        else "Сегодня день рождения: ${names.joinToString(", ")}"
    }
}
