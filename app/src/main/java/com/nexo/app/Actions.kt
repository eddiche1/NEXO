package com.nexo.app

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Contact(val name: String, val number: String)

object Contacts {
    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Best contact for a spoken name (tolerant to spelling and sounds-alike), or null. */
    fun find(ctx: Context, query: String): Contact? {
        val digits = query.filter { it.isDigit() }
        if (digits.length >= 8) return Contact(digits, digits)
        if (!hasPermission(ctx)) return null

        val base = Norm.tokens(query)
        if (base.isEmpty()) return null
        val variants = ArrayList<List<String>>()
        variants.add(base)
        val stripped = base.map { if (it.length > 3 && it.startsWith("ل")) it.substring(1) else it }
        if (stripped != base) variants.add(stripped)

        var best: Contact? = null
        var bestScore = Int.MAX_VALUE
        val cur = ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            null, null, null,
        ) ?: return null
        cur.use {
            while (it.moveToNext()) {
                val name = it.getString(0) ?: continue
                val number = it.getString(1) ?: continue
                val nt = Norm.tokens(name)
                if (nt.isEmpty()) continue
                val nk = Norm.key(nt)
                for (v in variants) {
                    var score = Int.MAX_VALUE
                    if (v.all { q -> nt.any { n -> Norm.close(q, n) } }) {
                        score = 0
                    } else {
                        val qk = Norm.key(v)
                        val d = Norm.keyDistance(qk, nk)
                        if (d != null) score = 1 + d
                        else if (qk.length >= 3 && nk.startsWith(qk)) score = 2
                    }
                    if (score != Int.MAX_VALUE) {
                        val total = score * 100 + nt.size
                        if (total < bestScore) {
                            bestScore = total
                            best = Contact(name, number)
                        }
                    }
                }
            }
        }
        return best
    }
}

object Actions {

    fun has(ctx: Context, perm: String) =
        ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

    fun isOnline(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun start(ctx: Context, i: Intent): Boolean {
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Runs a simple command and returns the sentence NEXO says. */
    fun run(ctx: Context, cmd: Cmd): String = when (cmd) {
        is Cmd.OpenApp -> if (Apps.launch(ctx, cmd.app)) "تم، حليت ${cmd.app.label}" else "ما قدرتش نحل ${cmd.app.label}"
        is Cmd.Torch -> torch(ctx, cmd.on)
        is Cmd.Panel -> panel(ctx, cmd)
        is Cmd.Volume -> volume(ctx, cmd)
        is Cmd.Brightness -> brightness(ctx, cmd)
        is Cmd.Alarm -> alarm(ctx, cmd.h, cmd.m)
        is Cmd.Timer -> timer(ctx, cmd.sec)
        is Cmd.Info -> info(ctx, cmd.what)
        is Cmd.Global -> global(cmd.what)
        is Cmd.Camera -> if (start(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) "تم، حليت الكاميرا" else "ما قدرتش نحل الكاميرا"
        is Cmd.Web -> web(ctx, cmd)
        else -> "ما فهمتش"
    }

    private fun torch(ctx: Context, on: Boolean): String {
        return try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                val c = cm.getCameraCharacteristics(it)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return "هاد الهاتف ما فيهش فلاش"
            cm.setTorchMode(id, on)
            if (on) "شعلت الفلاش" else "طفيت الفلاش"
        } catch (e: Exception) {
            "ما قدرتش نتحكم فالفلاش"
        }
    }

    private fun panel(ctx: Context, c: Cmd.Panel): String {
        val (intent, say) = when (c.kind) {
            "WIFI" -> Intent(Settings.Panel.ACTION_WIFI) to "حليت ليك لوحة الواي فاي، ضغط على الزر"
            "DATA" -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) to "حليت ليك لوحة الإنترنت، ضغط على الزر"
            "BT" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS) to "حليت ليك إعدادات البلوتوث، ضغط على الزر"
            "ALARMS" -> Intent(AlarmClock.ACTION_SHOW_ALARMS) to "حليت ليك المنبهات"
            else -> Intent(Settings.ACTION_SETTINGS) to "حليت الإعدادات"
        }
        return if (start(ctx, intent)) say else "ما قدرتش نحلها"
    }

    private fun volume(ctx: Context, c: Cmd.Volume): String {
        return try {
            val am = ctx.getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            when (c.mode) {
                "UP" -> {
                    repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }
                    "طلعت الصوت"
                }
                "DOWN" -> {
                    repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
                    "هبطت الصوت"
                }
                "MUTE" -> {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                    "كتمت الصوت"
                }
                else -> {
                    val pct = (c.pct ?: 50).coerceIn(0, 100)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, pct * max / 100, AudioManager.FLAG_SHOW_UI)
                    "درت الصوت على $pct فالمية"
                }
            }
        } catch (e: Exception) {
            "ما قدرتش نبدل الصوت"
        }
    }

    private fun brightness(ctx: Context, c: Cmd.Brightness): String {
        if (!Settings.System.canWrite(ctx)) {
            start(
                ctx,
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName)),
            )
            return "خاصني إذن تعديل الإعدادات، عطيه ليا وعاود الأمر"
        }
        return try {
            val r = ctx.contentResolver
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            val cur = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128)
            val v = when (c.mode) {
                "UP" -> cur + 50
                "DOWN" -> cur - 50
                else -> (c.pct ?: 50).coerceIn(0, 100) * 255 / 100
            }.coerceIn(5, 255)
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, v)
            "بدلت سطوع الشاشة"
        } catch (e: Exception) {
            "ما قدرتش نبدل السطوع"
        }
    }

    private fun alarm(ctx: Context, h: Int, m: Int): String {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (start(ctx, i)) "برمجت المنبه على الساعة $h و $m دقيقة" else "ما قدرتش نبرمج المنبه"
    }

    private fun timer(ctx: Context, sec: Int): String {
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, sec)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val mins = sec / 60
        val say = if (mins >= 1) "$mins دقيقة" else "$sec ثانية"
        return if (start(ctx, i)) "شغلت المؤقت لمدة $say" else "ما قدرتش نشغل المؤقت"
    }

    private fun info(ctx: Context, what: String): String {
        return when (what) {
            "TIME" -> "الساعة دابا " + SimpleDateFormat("H 'و' m", Locale.US).format(Date()) + " دقيقة"
            "DATE" -> "اليوم هو " + SimpleDateFormat("EEEE d MMMM yyyy", Locale("ar")).format(Date())
            else -> {
                val bm = ctx.getSystemService(BatteryManager::class.java)
                val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                val st = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val status = st?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                "البطارية فيها $level فالمية" + if (charging) "، والهاتف كيشحن" else ""
            }
        }
    }

    private fun global(what: String): String {
        val svc = NexoAccessibility.instance ?: return "خاصك تفعل خدمة إمكانية الوصول ديال NEXO من الإعدادات"
        val action = when (what) {
            "HOME" -> AccessibilityService.GLOBAL_ACTION_HOME
            "BACK" -> AccessibilityService.GLOBAL_ACTION_BACK
            "LOCK" -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            "RECENTS" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "SCREENSHOT" -> AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            else -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        }
        svc.performGlobalAction(action)
        return when (what) {
            "HOME" -> "رجعت للرئيسية"
            "BACK" -> "رجعت"
            "LOCK" -> "قفلت الشاشة"
            "RECENTS" -> "حليت التطبيقات الأخيرة"
            "SCREENSHOT" -> "صورت الشاشة"
            else -> "حليت الإشعارات"
        }
    }

    private fun web(ctx: Context, c: Cmd.Web): String {
        val q = URLEncoder.encode(c.q, "UTF-8")
        val url = if (c.youtube) {
            if (c.q.isBlank()) "https://www.youtube.com/" else "https://www.youtube.com/results?search_query=$q"
        } else {
            "https://www.google.com/search?q=$q"
        }
        return if (start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))) {
            if (c.youtube) "حليت يوتيوب" else "قلبت ليك على ${c.q}"
        } else {
            "ما قدرتش نحل المتصفح"
        }
    }

    // ---------- calls / messages (the engine asks for confirmation before calling these) ----------

    fun call(ctx: Context, number: String): String {
        if (!has(ctx, Manifest.permission.CALL_PHONE)) return "خاصني إذن المكالمات، عطيه ليا من التطبيق"
        return if (start(ctx, Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number))))) "كنعيط ليه" else "ما قدرتش نعيط"
    }

    fun sendSms(ctx: Context, number: String, text: String): String {
        if (!has(ctx, Manifest.permission.SEND_SMS)) return "خاصني إذن الرسائل، عطيه ليا من التطبيق"
        return try {
            @Suppress("DEPRECATION")
            val sm = if (android.os.Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            val parts = sm.divideMessage(text)
            sm.sendMultipartTextMessage(number, null, parts, null, null)
            "صيفطت الرسالة"
        } catch (e: Exception) {
            "ما قدرتش نصيفط الرسالة"
        }
    }

    private fun waNumber(n: String): String {
        var d = n.filter { it.isDigit() }
        if (n.trim().startsWith("00")) d = d.removePrefix("00")
        if (d.startsWith("0") && d.length == 10) d = "212" + d.substring(1)
        return d
    }

    fun openWhatsApp(ctx: Context, number: String, text: String): String {
        val uri = Uri.parse("https://wa.me/" + waNumber(number) + "?text=" + URLEncoder.encode(text, "UTF-8"))
        return if (start(ctx, Intent(Intent.ACTION_VIEW, uri))) {
            "حليت ليك المحادثة والرسالة واجدة، ضغط على إرسال"
        } else {
            "ما قدرتش نحل واتساب"
        }
    }
}
