package com.nexo.app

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
    const val DIR = "dir"
    const val SKIP = "skip"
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
        "PLAY" to "شغل الموسيقى (بلاي)",
        "PAUSE" to "بوز / وقف مؤقتا",
        "NEXT" to "الجاي / الموالي",
        "PREV" to "الي قبل / السابق",
        "CLICK" to "ضغط على (زر)",
        "TYPE" to "اكتب (فالحقل)",
        "READ" to "قرا",
        "SCROLL" to "سكرول",
        "SAVE" to "حفض / سجل",
        "GO" to "سير / ديني",
        "DELETE" to "امسح / حيد (خطير)",
        "PAY" to "خلص / ادفع (خطير)",
        "BUY" to "شري (خطير)",
        "REPLY" to "جاوب / رد",
        "ACCEPT" to "قبل المكالمة",
        "REJECT" to "رفض",
        "COPY" to "نسخ",
        "PASTE" to "لصق",
        "STOP" to "قف / بركا",
        "CONTINUE" to "كمل",
        "SWIPE" to "سحب",
        "CHANGE" to "بدل",
        "SHARE" to "شارك",
        "FOLLOW" to "تبع",
    )
    val objs = listOf(
        "FLASH" to "الفلاش (الضو)",
        "WIFI" to "الواي فاي",
        "BT" to "البلوتوث",
        "DATA" to "الداتا",
        "VOLUME" to "الصوت",
        "MUTE" to "الصامت",
        "VIBRATE" to "الاهتزاز",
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
        "MUSIC" to "الموسيقى",
        "REELS" to "ريلز",
        "SHORTS" to "شورتس",
        "AUTO" to "أوتوماتيك",
        "AIRPLANE" to "وضع الطيارة",
        "HOTSPOT" to "الهوتسبوت",
        "GPS" to "الموقع GPS",
        "DND" to "عدم الإزعاج",
        "SCREEN" to "الشاشة / الصفحة",
        "LOCATION" to "موقع / مكان",
        "CONTACT" to "جهة اتصال / رقم",
        "RINGTONE" to "نغمة",
        "SPEAKER" to "مكبر الصوت",
        "KEYBOARD" to "الكلافيي",
        "PASSWORD" to "كلمة السر",
        "SEARCHBOX" to "خانة البحث",
        "CLIPBOARD" to "الحافظة",
        "DIRECTIONS" to "الطريق",
        "PHOTO" to "صورة",
        "VIDEO" to "فيديو",
        "ROUTINE" to "روتين",
    )
    val dirs = listOf(
        "UP" to "فوق", "DOWN" to "تحت", "LEFT" to "يسار", "RIGHT" to "يمين", "FIRST" to "البداية", "LAST" to "النهاية",
    )
    val verbSet = verbs.map { it.first }.toSet()
    val objSet = objs.map { it.first }.toSet()
    val dirSet = dirs.map { it.first }.toSet()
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
        add(K.VERB, "UP", "طلع", "طلعي", "زيد", "زيدي", "كبر", "ارفع")
        add(K.VERB, "DOWN", "هبط", "هبطي", "نقص", "نقصي", "صغر", "خفض", "قلل")
        add(K.VERB, "SET", "ضبط", "ظبط", "حط", "حطلي", "خلي", "برمج")
        add(K.VERB, "SHOW", "قول", "قولي", "شنو", "اش", "آش", "شحال", "كم", "عطيني", "خبرني")
        add(K.VERB, "SEARCH", "قلب", "ابحث", "بحث", "دور", "قلبلي")

        add(K.VERB, "NEXT", "الجاي", "اللي بعد", "الي بعد", "لي بعد", "الموالي", "التالي", "ديوز")
        add(K.VERB, "PREV", "الي قبل", "اللي قبل", "لي قبل", "السابق", "اليقبل")
        add(K.VERB, "PLAY", "بلاي", "لانسي", "اعزف")
        add(K.VERB, "PAUSE", "بوزي", "بوز")
        add(K.VERB, "STOP", "قف", "بركا", "كفى", "صافي وقف")
        add(K.VERB, "CLICK", "ضغط", "اضغط", "كليكي", "كليك")
        add(K.VERB, "TYPE", "اكتب", "كتب لي", "كتبلي", "طابي")
        add(K.VERB, "SCROLL", "سكرول", "نزل الصفحه")
        add(K.OBJ, "MUSIC", "موسيقى", "الموسيقى", "اغنيه", "اغاني", "ميزيكا", "مزيكا")
        add(K.OBJ, "GPS", "جي بي اس", "gps", "موقع الهاتف", "اللوكاليزاسيون", "لوكاليزاسيون")
        add(K.OBJ, "REELS", "ريلز", "ريل", "reels")
        add(K.OBJ, "SHORTS", "شورتس", "شورت", "shorts")
        add(K.OBJ, "AUTO", "اوتو", "اوتوماتيك", "تلقائي", "اوتوماتيكيا", "auto")
        add(K.OBJ, "VIBRATE", "اهتزاز", "فيبراسيون", "فيبرور")
        add(K.OBJ, "AIRPLANE", "وضع الطيارة", "وضع الطيران", "الطيارة", "طيارة")
        add(K.OBJ, "HOTSPOT", "هوتسبوت", "هوت سبوت", "مشاركة النت", "مشاركه الانترنت")
        add(K.OBJ, "DND", "لا تزعج", "عدم الازعاج", "نو ديستورب")
        add(K.DIR, "UP", "فوق", "لفوق", "للاعلى", "الاعلى")
        add(K.DIR, "DOWN", "تحت", "لتحت", "للاسفل", "الاسفل")
        add(K.DIR, "LEFT", "يسار", "ليسر", "اليسار")
        add(K.DIR, "RIGHT", "يمين", "ليمن", "اليمين")

        // ----- objects -----
        add(K.OBJ, "FLASH", "فلاش", "ضو", "لامبه", "لامب", "مصباح", "كشاف", "ضوء الهاتف", "ضو الهاتف", "ضوء", "تورش")
        add(K.OBJ, "WIFI", "واي فاي", "وايفاي", "ويفي", "واي", "wifi", "شبكه")
        add(K.OBJ, "BT", "بلوتوث", "بلوتوس", "بلوتوت", "بلوتووث", "bluetooth")
        add(K.OBJ, "DATA", "داتا", "بيانات الهاتف", "انترنيت الهاتف", "data")
        add(K.OBJ, "VOLUME", "صوت", "فوليوم", "فولوم", "volume", "مستوى الصوت")
        add(K.OBJ, "MUTE", "صامت", "صمت", "اسكت", "سكت", "كتم", "ميوت", "بدون صوت", "سايلنت")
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

/** Reads dictionary text lines "word|kind|token" (as produced by an AI helper) into [Word]s. Pure Kotlin. */
object DictImport {
    private val kinds = setOf(
        K.VERB, K.OBJ, K.APP, K.NUM, K.UNIT, K.YES, K.NO, K.PM, K.AM, K.FRAC, K.MINUS, K.DIR, K.SKIP,
    )
    private val fracMap = mapOf("HALF" to "30", "QUARTER" to "15", "THIRD" to "20")
    private val units = setOf("MIN", "HOUR", "SEC")

    class Result(val words: List<Word>, val skipped: Int)

    fun parse(text: String): Result {
        val out = ArrayList<Word>()
        val seen = HashSet<String>()
        var skipped = 0
        for (raw in text.lines()) {
            val ln = raw.trim()
            if (ln.isEmpty()) continue
            val p = ln.split("|").map { it.trim() }
            if (p.size != 3 || p[0].isEmpty()) {
                skipped++
                continue
            }
            val w = p[0]
            val k = p[1].lowercase()
            var t = p[2]
            if (k !in kinds) {
                skipped++
                continue
            }
            val ok = when (k) {
                K.VERB -> t in Tokens.verbSet
                K.OBJ -> t in Tokens.objSet
                K.DIR -> t in Tokens.dirSet
                K.NUM -> t.isNotEmpty() && t.all { it.isDigit() }
                K.UNIT -> t in units
                K.FRAC -> {
                    t = fracMap[t] ?: t
                    t.all { it.isDigit() } && t.isNotEmpty()
                }
                K.APP -> t.isNotEmpty()
                else -> true
            }
            if (!ok || Norm.tokens(w).isEmpty()) {
                skipped++
                continue
            }
            if (k == K.YES) t = "YES"
            if (k == K.NO) t = "NO"
            if (k == K.PM) t = "PM"
            if (k == K.AM) t = "AM"
            if (k == K.MINUS) t = "MINUS"
            if (k == K.SKIP) t = "SKIP"
            if (seen.add(Norm.text(w) + "|" + k)) out.add(Word(w, k, t))
        }
        return Result(out, skipped)
    }
}
