package com.nexo.app

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import android.view.KeyEvent
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Contact(val name: String, val number: String)

/** What NEXO answers: [speak] false = silent (vibration only). */
data class Reply(val text: String, val speak: Boolean)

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

    const val NO_A11Y = "فعل إمكانية الوصول ديال NEXO من الإعدادات"

    private fun ok(text: String = "") = Reply(text, false)
    private fun say(text: String) = Reply(text, true)

    /** Runs a simple command. [Reply.speak] tells whether NEXO should say the text out loud. */
    suspend fun run(ctx: Context, cmd: Cmd): Reply = when (cmd) {
        is Cmd.OpenApp -> openApp(ctx, cmd.app)
        is Cmd.Torch -> torch(ctx, cmd.on)
        is Cmd.Panel -> panel(ctx, cmd)
        is Cmd.Volume -> volume(ctx, cmd)
        is Cmd.Brightness -> brightness(ctx, cmd)
        is Cmd.Alarm -> alarm(ctx, cmd.h, cmd.m)
        is Cmd.Timer -> timer(ctx, cmd.sec)
        is Cmd.Info -> say(info(ctx, cmd.what))
        is Cmd.Global -> global(cmd.what)
        is Cmd.Camera -> if (start(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) ok("حليت الكاميرا") else say("ما قدرتش نحل الكاميرا")
        is Cmd.Web -> web(ctx, cmd)
        is Cmd.Media -> media(ctx, cmd.what)
        is Cmd.Ringer -> ringer(ctx, cmd.mode)
        is Cmd.Type -> if (!Screen.available()) say(NO_A11Y) else if (Screen.typeText(cmd.text)) ok("كتبت") else say("ما لقيتش خانة الكتابة")
        is Cmd.Scroll -> if (!Screen.available()) say(NO_A11Y) else if (Screen.swipe(cmd.dir)) ok("تم") else say("ما قدرتش")
        is Cmd.Reels -> reels(ctx, cmd.on)
        is Cmd.Stop -> {
            if (AutoReels.running) {
                AutoReels.stop()
                ok("وقفت ريلز أوتو")
            } else {
                media(ctx, "PAUSE")
            }
        }
        else -> say("ما فهمتش")
    }

    private fun reels(ctx: Context, on: Boolean): Reply {
        if (!on) {
            AutoReels.stop()
            return ok("وقفت ريلز أوتو")
        }
        val m = AutoReels.start(ctx)
        return if (m == "بدا ريلز أوتو") ok(m) else say(m)
    }

    // ---------- opening apps so that you SEE them ----------

    private suspend fun openApp(ctx: Context, app: AppInfo): Reply {
        // Android only allows opening an app from the background while we have a window on screen.
        NexoService.instance?.ensureAnchor()
        if (!Apps.launch(ctx, app)) return say("ما قدرتش نحل ${app.label}")
        val a = NexoAccessibility.instance ?: return ok("تم")
        delay(1400)
        if (Screen.currentPackage() == app.pkg) return ok("تم")
        // blocked: try again through the accessibility service
        Apps.launch(a, app)
        delay(1400)
        if (Screen.currentPackage() == app.pkg) return ok("تم")
        notifyOpen(ctx, app)
        return say("ما قدرتش نحل ${app.label} بوحدي، ضغط على الإشعار")
    }

    private fun notifyOpen(ctx: Context, app: AppInfo) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("nexo_open", "NEXO open", NotificationManager.IMPORTANCE_HIGH))
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(app.pkg, app.cls)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pi = PendingIntent.getActivity(ctx, 22, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, "nexo_open")
                .setSmallIcon(R.drawable.ic_stat_nexo)
                .setContentTitle("NEXO")
                .setContentText("اضغط باش نحل ${app.label}")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            nm.notify(22, n)
        } catch (e: Exception) {
        }
    }

    private fun torch(ctx: Context, on: Boolean): Reply {
        return try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                val c = cm.getCameraCharacteristics(it)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return say("هاد الهاتف ما فيهش فلاش")
            cm.setTorchMode(id, on)
            ok(if (on) "شعلت الفلاش" else "طفيت الفلاش")
        } catch (e: Exception) {
            say("ما قدرتش نتحكم فالفلاش")
        }
    }

    // ---------- Wi-Fi / Bluetooth / mobile data / airplane / hotspot / location ----------

    private fun panelIntent(kind: String): Intent? = when (kind) {
        "WIFI" -> Intent(Settings.Panel.ACTION_WIFI)
        "DATA" -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        "BT" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        "AIRPLANE" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        "HOTSPOT" -> Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")
        "GPS" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        "ALARMS" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        else -> Intent(Settings.ACTION_SETTINGS)
    }

    private suspend fun panel(ctx: Context, c: Cmd.Panel): Reply {
        if (c.kind == "SETTINGS" || c.kind == "ALARMS") {
            return if (start(ctx, panelIntent(c.kind)!!)) ok("حليت") else say("ما قدرتش نحلها")
        }
        val intent = panelIntent(c.kind) ?: return say("ما قدرتش")
        NexoService.instance?.ensureAnchor()
        if (!start(ctx, intent)) {
            val alt = if (c.kind == "HOTSPOT") Intent(Settings.ACTION_WIRELESS_SETTINGS) else null
            if (alt == null || !start(ctx, alt)) return say("ما قدرتش نحلها")
        }
        if (!Screen.available()) return say("حليت ليك اللوحة، ضغط على الزر. وفعل إمكانية الوصول باش نضغط أنا")
        delay(700)
        if (Screen.flipSwitch(c.kind, c.wantOn)) {
            delay(350)
            NexoAccessibility.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            return ok("تم")
        }
        // second try: the quick-settings tile
        NexoAccessibility.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        delay(400)
        if (Screen.flipTile(c.kind, c.wantOn)) return ok("تم")
        start(ctx, intent)
        return say("حليت ليك اللوحة، ضغط على الزر بيديك")
    }

    // ---------- sound ----------

    private fun volume(ctx: Context, c: Cmd.Volume): Reply {
        return try {
            val am = ctx.getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            when (c.mode) {
                "UP" -> repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }
                "DOWN" -> repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
                "MUTE" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                else -> {
                    val pct = (c.pct ?: 50).coerceIn(0, 100)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, pct * max / 100, AudioManager.FLAG_SHOW_UI)
                }
            }
            ok("تم")
        } catch (e: Exception) {
            say("ما قدرتش نبدل الصوت")
        }
    }

    private fun media(ctx: Context, what: String): Reply {
        if (AutoReels.running && (what == "NEXT" || what == "PREV")) {
            AutoReels.manual(what == "NEXT")
            return ok("تم")
        }
        return try {
            val am = ctx.getSystemService(AudioManager::class.java)
            val code = when (what) {
                "NEXT" -> KeyEvent.KEYCODE_MEDIA_NEXT
                "PREV" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                "PAUSE" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                "PLAY" -> KeyEvent.KEYCODE_MEDIA_PLAY
                else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            }
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            ok("تم")
        } catch (e: Exception) {
            say("ما قدرتش نتحكم فالموسيقى")
        }
    }

    private fun ringer(ctx: Context, mode: String): Reply {
        return try {
            val am = ctx.getSystemService(AudioManager::class.java)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val policy = nm.isNotificationPolicyAccessGranted
            when (mode) {
                "VIBRATE" -> {
                    am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    ok("تم")
                }
                "NORMAL" -> {
                    if (policy && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) {
                        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                    am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    ok("تم")
                }
                "SILENT" -> {
                    if (policy) {
                        am.ringerMode = AudioManager.RINGER_MODE_SILENT
                        ok("تم")
                    } else {
                        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                        start(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        say("درت الاهتزاز. الصامت الكامل كيحتاج إذن عدم الإزعاج، عطيه ليا وعاود")
                    }
                }
                "DND_ON", "DND_OFF" -> {
                    if (!policy) {
                        start(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        say("خاصني إذن عدم الإزعاج، عطيه ليا وعاود")
                    } else {
                        nm.setInterruptionFilter(
                            if (mode == "DND_ON") NotificationManager.INTERRUPTION_FILTER_ALARMS
                            else NotificationManager.INTERRUPTION_FILTER_ALL,
                        )
                        ok("تم")
                    }
                }
                else -> say("ما فهمتش")
            }
        } catch (e: Exception) {
            say("ما قدرتش نبدل وضع الصوت")
        }
    }

    private fun brightness(ctx: Context, c: Cmd.Brightness): Reply {
        if (!Settings.System.canWrite(ctx)) {
            start(
                ctx,
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName)),
            )
            return say("خاصني إذن تعديل الإعدادات، عطيه ليا وعاود الأمر")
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
            ok("تم")
        } catch (e: Exception) {
            say("ما قدرتش نبدل السطوع")
        }
    }

    private fun alarm(ctx: Context, h: Int, m: Int): Reply {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (start(ctx, i)) say("برمجت المنبه على الساعة $h و $m دقيقة") else say("ما قدرتش نبرمج المنبه")
    }

    private fun timer(ctx: Context, sec: Int): Reply {
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, sec)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val mins = sec / 60
        val txt = if (mins >= 1) "$mins دقيقة" else "$sec ثانية"
        return if (start(ctx, i)) say("شغلت المؤقت لمدة $txt") else say("ما قدرتش نشغل المؤقت")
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

    private fun global(what: String): Reply {
        val svc = NexoAccessibility.instance ?: return say(NO_A11Y)
        val action = when (what) {
            "HOME" -> AccessibilityService.GLOBAL_ACTION_HOME
            "BACK" -> AccessibilityService.GLOBAL_ACTION_BACK
            "LOCK" -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            "RECENTS" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "SCREENSHOT" -> AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            else -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        }
        svc.performGlobalAction(action)
        return ok("تم")
    }

    private fun web(ctx: Context, c: Cmd.Web): Reply {
        val q = URLEncoder.encode(c.q, "UTF-8")
        val url = if (c.youtube) {
            if (c.q.isBlank()) "https://www.youtube.com/" else "https://www.youtube.com/results?search_query=$q"
        } else {
            "https://www.google.com/search?q=$q"
        }
        NexoService.instance?.ensureAnchor()
        return if (start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))) ok("تم") else say("ما قدرتش نحل المتصفح")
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
