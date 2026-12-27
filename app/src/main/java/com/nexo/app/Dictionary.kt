package com.nexo.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One dictionary entry: a spoken word/phrase [w], its kind [k] and its meaning in robot language [t]. */
data class Word(val w: String, val k: String, val t: String)

object K {
    const val VERB = "verb"
    const val OBJ = "obj"
    const val APP = "app"
    const val NUM = "num"
    const val UNIT = "unit"
    const val YES = "yes"
    const val NO = "no"
    const val PM = "pm"
    const val AM = "am"
    const val FRAC = "frac"
    const val MINUS = "minus"
}

/** Tokens the user can pick from when adding a word (token -> Arabic description). */
object Tokens {
    val verbs = listOf(
        "DO" to "دير (فعل عام)",
        "OPEN" to "حل / فتح",
        "CLOSE" to "سد / غلق",
        "ON" to "شعل / شغل",
        "OFF" to "طفي / وقف",
        "CALL" to "عيط / اتصل",
        "SEND" to "صيفط / كتب",
        "UP" to "طلع / زيد",
        "DOWN" to "هبط / نقص",
        "SET" to "ضبط / حط",
        "SHOW" to "قول / شنو",
        "SEARCH" to "قلب / ابحث",
    )
    val objs = listOf(
        "FLASH" to "الفلاش (الضو)",
        "WIFI" to "الواي فاي",
        "BT" to "البلوتوث",
        "DATA" to "الداتا",
        "VOLUME" to "الصوت",
        "MUTE" to "كتم الصوت",
        "BRIGHT" to "سطوع الشاشة",
        "ALARM" to "المنبه",
        "TIMER" to "المؤقت",
        "SMS" to "رسالة",
        "TIME" to "الوقت",
        "DATE" to "التاريخ",
        "BATTERY" to "البطارية",
        "HOME" to "الشاشة الرئيسية",
        "BACK" to "رجوع",
        "LOCK" to "قفل الشاشة",
        "RECENTS" to "التطبيقات الأخيرة",
        "SCREENSHOT" to "لقطة شاشة",
        "NOTIF" to "الإشعارات",
        "SETTINGS" to "الإعدادات",
        "CAMERA" to "الكاميرا",
        "YOUTUBE" to "يوتيوب",
    )
}

object Defaults {
    private val out = ArrayList<Word>()

    private fun add(kind: String, token: String, vararg words: String) {
        for (w in words) out.add(Word(w, kind, token))
    }

    fun list(): List<Word> {
        if (out.isNotEmpty()) return out.toList()

        // ----- verbs -----
        add(K.VERB, "DO", "دير", "ديرلي", "دير لي", "دير ليا", "ديرها", "قاد", "قادلي", "نفد")
        add(K.VERB, "OPEN", "حل", "حلل", "حلي", "افتح", "فتح", "دخل", "دخلني")
        add(K.VERB, "CLOSE", "سد", "سدلي", "اغلق", "غلق", "سكر", "سكرلي")
        add(K.VERB, "ON", "شعل", "شعلي", "شغل", "شغلي", "ولع", "ولعي", "فعل")
        add(K.VERB, "OFF", "طفي", "اطفي", "طفى", "وقف", "وقفي", "عطل")
        add(K.VERB, "CALL", "عيط", "عيطلي", "عيط ل", "اتصل", "كلم", "كلملي")
        add(K.VERB, "SEND", "صيفط", "صيفطلي", "ارسل", "بعث", "بعت", "كتب", "كتبلي")
        add(K.VERB, "UP", "طلع", "طلعي", "زيد", "زيدي", "علي", "كبر", "ارفع")
        add(K.VERB, "DOWN", "هبط", "هبطي", "نقص", "نقصي", "صغر", "خفض", "قلل")
        add(K.VERB, "SET", "ضبط", "ظبط", "حط", "حطلي", "خلي", "برمج")
        add(K.VERB, "SHOW", "قول", "قولي", "شنو", "اش", "آش", "شحال", "كم", "عطيني", "خبرني")
        add(K.VERB, "SEARCH", "قلب", "ابحث", "بحث", "دور", "قلبلي")

        // ----- objects -----
        add(K.OBJ, "FLASH", "فلاش", "ضو", "لامبه", "لامب", "مصباح", "كشاف", "ضوء الهاتف", "ضو الهاتف", "ضوء", "تورش")
        add(K.OBJ, "WIFI", "واي فاي", "وايفاي", "ويفي", "واي", "wifi", "شبكه")
        add(K.OBJ, "BT", "بلوتوث", "بلوتوس", "بلوتوت", "بلوتووث", "bluetooth")
        add(K.OBJ, "DATA", "داتا", "بيانات الهاتف", "انترنيت الهاتف", "data")
        add(K.OBJ, "VOLUME", "صوت", "فوليوم", "فولوم", "volume", "مستوى الصوت")
        add(K.OBJ, "MUTE", "صامت", "صمت", "اسكت", "سكت", "كتم", "ميوت", "بدون صوت")
        add(K.OBJ, "BRIGHT", "سطوع", "ضوء الشاشه", "ضو الشاشه", "لمعان", "اضاءه", "برايتنس")
        add(K.OBJ, "ALARM", "منبه", "ريفيي", "ريفيل", "ريفاي", "ايقظني", "فيقني", "فيقيني", "alarm")
        add(K.OBJ, "TIMER", "مؤقت", "تايمر", "عداد", "كرونو", "كرونومتر", "timer")
        add(K.OBJ, "SMS", "رساله", "ميساج", "مساج", "sms", "اس ام اس")
        add(K.OBJ, "TIME", "وقت", "شحال فالساعه", "شحال الساعه", "شحال ف الساعه", "الساعه شحال", "كم الساعه", "شحال دابا")
        add(K.OBJ, "DATE", "تاريخ", "شنو نهار", "اش نهار", "شنو اليوم", "اش اليوم", "نهار", "اي يوم")
        add(K.OBJ, "BATTERY", "بطاريه", "باتري", "شحن", "شارج", "battery")
        add(K.OBJ, "HOME", "رئيسيه", "الشاشه الرئيسيه", "هوم", "home", "للبدايه")
        add(K.OBJ, "BACK", "رجع", "ارجع", "رجوع", "للخلف", "خلف", "back")
        add(K.OBJ, "LOCK", "قفل الشاشه", "قفل الهاتف", "اقفل الشاشه", "طفي الشاشه", "نعس الشاشه", "نعس الهاتف", "lock")
        add(K.OBJ, "RECENTS", "التطبيقات الاخيره", "التطبيقات المفتوحه", "ريسنت", "recents")
        add(K.OBJ, "SCREENSHOT", "سكرين شوت", "سكرينشوت", "لقطه الشاشه", "صور الشاشه", "كابتور", "screenshot")
        add(K.OBJ, "NOTIF", "اشعارات", "نوتيفيكيشن", "notifications", "الاشعارات")
        add(K.OBJ, "SETTINGS", "اعدادات", "باراميتر", "سيتينغ", "سيتنجز", "settings")
        add(K.OBJ, "CAMERA", "كاميرا", "كاميره", "camera")
        add(K.OBJ, "YOUTUBE", "يوتيوب", "يوتوب", "youtube")

        // ----- numbers (Darija) -----
        val nums = mapOf(
            "واحد" to 1, "وحد" to 1, "وحده" to 1, "جوج" to 2, "اتنين" to 2, "تلاته" to 3, "ثلاثه" to 3, "تلات" to 3,
            "ربعه" to 4, "اربعه" to 4, "خمسه" to 5, "خمس" to 5, "سته" to 6, "ست" to 6, "سبعه" to 7, "سبع" to 7,
            "تمنيه" to 8, "ثمانيه" to 8, "تمانيه" to 8, "تسعود" to 9, "تسعه" to 9, "تسع" to 9, "عشره" to 10, "عشر" to 10,
            "حداش" to 11, "احدعش" to 11, "طناش" to 12, "اطناش" to 12, "تلطاش" to 13, "ربعطاش" to 14, "خمسطاش" to 15,
            "سطاش" to 16, "سبعطاش" to 17, "تمنطاش" to 18, "تسعطاش" to 19,
            "عشرين" to 20, "تلاتين" to 30, "ثلاثين" to 30, "ربعين" to 40, "اربعين" to 40, "خمسين" to 50, "ستين" to 60,
            "سبعين" to 70, "تمانين" to 80, "ثمانين" to 80, "تسعين" to 90, "ميه" to 100, "مايه" to 100,
        )
        for ((w, v) in nums) add(K.NUM, v.toString(), w)

        // ----- units / time words -----
        add(K.UNIT, "MIN", "دقيقه", "دقايق", "دقائق", "دقيقتين", "minute", "minutes")
        add(K.UNIT, "HOUR", "ساعه", "ساعات", "ساعتين", "hour", "hours")
        add(K.UNIT, "SEC", "ثانيه", "ثواني", "ثانيتين", "second", "seconds")
        add(K.PM, "PM", "العشيه", "عشيه", "المسا", "مساء", "الليل", "ليل", "بعد الظهر", "الزوال")
        add(K.AM, "AM", "الصباح", "صباح", "الفجر", "سباح")
        add(K.FRAC, "30", "نص", "نصف")
        add(K.FRAC, "15", "ربع")
        add(K.FRAC, "20", "تلت", "ثلث")
        add(K.MINUS, "MINUS", "الا", "إلا")

        // ----- yes / no -----
        add(K.YES, "YES", "ايه", "اه", "نعم", "واه", "وخا", "ايوا", "اكيد", "صافي", "yes")
        add(K.NO, "NO", "لا", "لالا", "ماشي", "الغي", "الغيه", "خلاص", "no", "مبغيتش")
        return out.toList()
    }
}

/** Stores the dictionary (JSON) in SharedPreferences. New default words are merged in when the app updates. */
class DictStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("nexo_dict", Context.MODE_PRIVATE)

    companion object {
        const val DICT_VERSION = 1
    }

    fun load(): List<Word> {
        val raw = sp.getString("words", null)
        val saved = raw?.let { parse(it) }
        if (saved == null) {
            val d = Defaults.list()
            save(d)
            return d
        }
        if (sp.getInt("ver", 0) < DICT_VERSION) {
            val have = saved.map { it.w + "|" + it.k }.toHashSet()
            val merged = saved + Defaults.list().filter { (it.w + "|" + it.k) !in have }
            save(merged)
            return merged
        }
        return saved
    }

    fun save(list: List<Word>) {
        val arr = JSONArray()
        for (w in list) {
            val o = JSONObject()
            o.put("w", w.w)
            o.put("k", w.k)
            o.put("t", w.t)
            arr.put(o)
        }
        sp.edit().putString("words", arr.toString()).putInt("ver", DICT_VERSION).apply()
    }

    fun reset(): List<Word> {
        val d = Defaults.list()
        save(d)
        return d
    }

    private fun parse(s: String): List<Word>? = try {
        val arr = JSONArray(s)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Word(o.getString("w"), o.getString("k"), o.getString("t"))
        }
    } catch (e: Exception) {
        null
    }
}
