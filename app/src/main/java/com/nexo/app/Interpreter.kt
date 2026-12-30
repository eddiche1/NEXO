package com.nexo.app

/** What NEXO understood. */
sealed class Cmd {
    data class OpenApp(val app: AppInfo) : Cmd()
    data class Torch(val on: Boolean) : Cmd()
    data class Panel(val kind: String, val wantOn: Boolean?) : Cmd()
    data class Volume(val mode: String, val pct: Int?) : Cmd()
    data class Brightness(val mode: String, val pct: Int?) : Cmd()
    data class Alarm(val h: Int, val m: Int) : Cmd()
    data class Timer(val sec: Int) : Cmd()
    data class Call(val query: String) : Cmd()
    data class Sms(val query: String) : Cmd()
    data class WhatsApp(val query: String) : Cmd()
    data class Info(val what: String) : Cmd()
    data class Global(val what: String) : Cmd()
    data class Web(val q: String, val youtube: Boolean) : Cmd()
    object Camera : Cmd()
    object Cancel : Cmd()

    /** Music keys: PLAY_PAUSE, PLAY, PAUSE, NEXT, PREV. */
    data class Media(val what: String) : Cmd()

    /** Ringer: SILENT, VIBRATE, NORMAL, DND_ON, DND_OFF. */
    data class Ringer(val mode: String) : Cmd()

    /** Tap a button/text on the screen by its label. */
    data class Click(val text: String, val danger: Boolean) : Cmd()
    data class Type(val text: String) : Cmd()

    /** dir = UP/DOWN/LEFT/RIGHT, the direction the CONTENT should move to (DOWN = see what is below). */
    data class Scroll(val dir: String, val swipe: Boolean) : Cmd()
    data class Reels(val on: Boolean) : Cmd()
    object Stop : Cmd()

    /** Something is missing: NEXO asks [question] then re-reads (old sentence + answer). */
    data class Missing(val question: String) : Cmd()
    data class Unknown(val heard: String) : Cmd()
}

fun Cmd.needsInternet(): Boolean = this is Cmd.Web || this is Cmd.WhatsApp
fun Cmd.needsConfirm(): Boolean = this is Cmd.Call || this is Cmd.Sms || this is Cmd.WhatsApp

class Interpreter(dict: List<Word>, private val apps: List<AppInfo>) {

    private class Entry(val toks: List<String>, val word: Word)
    private class Match(val start: Int, val end: Int, val word: Word) {
        fun covers(i: Int) = i in start until end
    }
    private class AppHit(val app: AppInfo, val start: Int, val end: Int)

    private val entries: List<Entry> = dict.mapNotNull { w ->
        val t = Norm.tokens(w.w)
        if (t.isEmpty()) null else Entry(t, w)
    }.sortedByDescending { it.toks.size }

    private val stop = setOf(
        "ل", "ليا", "لي", "على", "في", "ف", "ب", "من", "الى", "شي", "ديال", "ديالي", "ا", "و", "ع", "رساله", "ميساج",
    )

    private fun tokEq(e: String, t: String): Boolean {
        if (Norm.close(e, t)) return true
        return t.length >= 3 && t[0] == 'و' && Norm.close(e, t.substring(1))
    }

    private fun matchAt(toks: List<String>, i: Int, exact: Boolean): Match? {
        for (e in entries) {
            val n = e.toks.size
            if (i + n > toks.size) continue
            var ok = true
            for (j in 0 until n) {
                val same = if (exact) (e.toks[j] == toks[i + j]) else tokEq(e.toks[j], toks[i + j])
                if (!same) {
                    ok = false
                    break
                }
            }
            if (ok) return Match(i, i + n, e.word)
        }
        return null
    }

    /** Left to right, longest phrase first; exact spelling beats tolerant spelling. */
    private fun match(toks: List<String>): List<Match> {
        val res = ArrayList<Match>()
        var i = 0
        while (i < toks.size) {
            val found = matchAt(toks, i, true) ?: matchAt(toks, i, false)
            if (found != null) {
                res.add(found)
                i = found.end
            } else {
                i++
            }
        }
        return res
    }

    /** Exact (tolerant spelling) match of any known spoken name of an app. Longest phrase wins. */
    private fun findAppExact(toks: List<String>): AppHit? {
        var best: AppHit? = null
        for (a in apps) {
            for (nm in a.names) {
                val n = nm.size
                if (n == 0 || n > toks.size) continue
                for (i in 0..toks.size - n) {
                    var ok = true
                    for (j in 0 until n) {
                        if (!tokEq(nm[j], toks[i + j])) {
                            ok = false
                            break
                        }
                    }
                    if (ok) {
                        val b = best
                        val better = b == null ||
                            n > (b.end - b.start) ||
                            (n == (b.end - b.start) && a.label.length < b.app.label.length)
                        if (better) best = AppHit(a, i, i + n)
                        break
                    }
                }
            }
        }
        return best
    }

    /** Sounds-alike match for unknown spellings ("وتساب" ~ WhatsApp), only on words not used by the dictionary. */
    private fun findAppPhonetic(toks: List<String>, free: BooleanArray): AppInfo? {
        var best: AppInfo? = null
        var bestD = 99
        var bestLen = 0
        for (size in 3 downTo 1) {
            for (i in 0..toks.size - size) {
                var allFree = true
                for (j in 0 until size) if (!free[i + j]) allFree = false
                if (!allFree) continue
                val k = Norm.key(toks.subList(i, i + size))
                if (k.length < 3) continue
                for (a in apps) {
                    for (ak in a.keys) {
                        val d = Norm.keyDistance(k, ak) ?: continue
                        if (d < bestD || (d == bestD && size > bestLen)) {
                            best = a
                            bestD = d
                            bestLen = size
                        }
                    }
                }
            }
        }
        return best
    }

    fun yesNo(text: String): Boolean? {
        val ms = match(Norm.tokens(text))
        if (ms.any { it.word.k == K.NO }) return false
        if (ms.any { it.word.k == K.YES }) return true
        return null
    }

    /** "سبعة وعشرين" -> 27, "مية وخمسة وعشرين" -> 125. */
    private fun combine(v: List<Int>): Int? {
        if (v.isEmpty()) return null
        var total = v[0]
        var i = 1
        while (i < v.size) {
            val prev = v[i - 1]
            val n = v[i]
            val tensAfterUnit = prev < 10 && n in 20..90 && n % 10 == 0
            val smallAfterHundred = prev >= 100 && prev % 100 == 0 && n < 100
            if (tensAfterUnit || smallAfterHundred) total += n else break
            i++
        }
        return total
    }

    private val actionable = setOf(
        "FLASH", "WIFI", "BT", "DATA", "VOLUME", "MUTE", "VIBRATE", "BRIGHT", "ALARM", "TIMER", "SMS", "TIME", "DATE",
        "BATTERY", "HOME", "BACK", "LOCK", "RECENTS", "SCREENSHOT", "NOTIF", "SETTINGS", "CAMERA", "YOUTUBE", "MUSIC",
        "AIRPLANE", "HOTSPOT", "GPS", "DND",
    )

    private fun rawWords(text: String, n: Int): List<String>? {
        val raw = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (raw.size == n) raw else null
    }

    private fun toPct(n: Int): Int = if (n <= 15) (n * 100 / 15) else n.coerceAtMost(100)

    fun interpret(text: String): Cmd {
        val toks = Norm.tokens(text)
        if (toks.isEmpty()) return Cmd.Unknown(text)
        val ms = match(toks)
        val consumed = BooleanArray(toks.size)
        for (m in ms) for (k in m.start until m.end) consumed[k] = true

        val verbM = ms.firstOrNull { it.word.k == K.VERB }
        val verb = verbM?.word?.t
        val objM = ms.firstOrNull { it.word.k == K.OBJ && it.word.t in actionable }
        val obj: String = objM?.word?.t ?: ""
        val off = verb == "OFF" || verb == "CLOSE"
        val dir = ms.firstOrNull { it.word.k == K.DIR }?.word?.t
        val reelsWord = ms.any { it.word.k == K.OBJ && (it.word.t == "REELS" || it.word.t == "SHORTS") }
        val autoWord = ms.any { it.word.k == K.OBJ && it.word.t == "AUTO" }

        // numbers (dictionary numbers + spoken digits), in order
        val nums = ArrayList<Pair<Int, Int>>()
        for (m in ms) if (m.word.k == K.NUM) nums.add(m.start to (m.word.t.toIntOrNull() ?: 0))
        for (i in toks.indices) {
            if (!consumed[i] && toks[i].all { it.isDigit() } && toks[i].length <= 4) nums.add(i to toks[i].toInt())
        }
        nums.sortBy { it.first }
        val numVals = nums.map { it.second }
        val unitM = ms.firstOrNull { it.word.k == K.UNIT }
        val unit = unitM?.word?.t
        val dual = unitM != null && Norm.text(unitM.word.w).endsWith("تين")
        val pm = ms.any { it.word.k == K.PM }
        val am = ms.any { it.word.k == K.AM }
        val frac = ms.firstOrNull { it.word.k == K.FRAC }?.word?.t?.toIntOrNull()
        val minus = ms.any { it.word.k == K.MINUS }

        // apps
        val aliasApp = ms.firstOrNull { it.word.k == K.APP }?.let { m -> apps.firstOrNull { it.pkg == m.word.t } }
        val hit = findAppExact(toks)
        val app = aliasApp ?: hit?.app

        // tokens left over (used as contact name / search query)
        fun leftovers(allowVerbs: Boolean): List<String> {
            val out = ArrayList<String>()
            for (i in toks.indices) {
                if (verbM != null && verbM.covers(i)) continue
                if (objM != null && objM.covers(i)) continue
                if (hit != null && i >= hit.start && i < hit.end) continue
                val m = ms.firstOrNull { it.covers(i) }
                if (m != null && !(allowVerbs && m.word.k == K.VERB)) continue
                val t = toks[i]
                if (t.length <= 1 || t in stop) continue
                if (t.all { it.isDigit() }) continue
                out.add(t)
            }
            return out
        }

        // pure cancel
        if (verb == null && obj.isEmpty() && app == null && ms.any { it.word.k == K.NO }) return Cmd.Cancel

        // stop whatever NEXO is doing (auto reels, music)
        if ((verb == "STOP" || verb == "OFF") && obj.isEmpty() && app == null && !reelsWord && !autoWord &&
            leftovers(true).isEmpty()
        ) return Cmd.Stop

        // auto reels:  "ريلز اوتو"  /  "وقف ريلز"
        if (reelsWord && (autoWord || off || verb == "STOP")) return Cmd.Reels(!(off || verb == "STOP"))
        if (reelsWord && autoWord.not() && (verb == "ON" || verb == "DO" || verb == "CONTINUE") && app == null) {
            return Cmd.Reels(true)
        }

        // screen control by voice (needs the accessibility service)
        if (verbM != null && app == null) {
            val prep = setOf("علي", "ع", "في", "ف", "ب", "ل", "لي", "ليا")
            val after = toks.drop(verbM.end).dropWhile { it in prep }
            when (verb) {
                "CLICK" -> {
                    val q = after.filterIndexed { i, _ -> ms.none { m -> m.word.k == K.SKIP && m.covers(verbM.end + i) } }
                    return if (q.isEmpty()) Cmd.Missing("على شنو نضغط؟") else Cmd.Click(q.joinToString(" "), false)
                }
                "DELETE", "PAY", "BUY" -> {
                    val q = after.filterIndexed { i, _ -> ms.none { m -> m.word.k == K.SKIP && m.covers(verbM.end + i) } }
                    if (q.isEmpty()) return Cmd.Missing(if (verb == "DELETE") "شنو بغيتي نمسح؟" else "على أي زر نضغط؟")
                    return Cmd.Click(q.joinToString(" "), true)
                }
                "TYPE" -> {
                    val raw = rawWords(text, toks.size)
                    val words = if (raw != null) raw.drop(verbM.end) else after
                    val clean = words.dropWhile { Norm.text(it) == "ليا" || Norm.text(it) == "لي" }
                    return if (clean.isEmpty()) Cmd.Missing("شنو نكتب؟") else Cmd.Type(clean.joinToString(" "))
                }
                "SCROLL", "SWIPE" -> return Cmd.Scroll(dir ?: "DOWN", verb == "SWIPE")
            }
        }
        if (dir != null && obj.isEmpty() && app == null && (verb == null || verb == "UP" || verb == "DOWN" || verb == "GO")) {
            return Cmd.Scroll(dir, dir == "LEFT" || dir == "RIGHT")
        }

        // WhatsApp message
        if (app != null && app.pkg.contains("whatsapp") && (verb == "SEND" || obj == "SMS")) {
            val q = leftovers(true).joinToString(" ")
            return if (q.isBlank()) Cmd.Missing("لمن نصيفط الرسالة؟") else Cmd.WhatsApp(q)
        }

        // music keys
        if (app == null) {
            when (verb) {
                "NEXT" -> return Cmd.Media("NEXT")
                "PREV" -> return Cmd.Media("PREV")
                "PAUSE" -> return Cmd.Media("PAUSE")
                "PLAY" -> return Cmd.Media(if (obj.isEmpty() || obj == "MUSIC") "PLAY" else "PLAY_PAUSE")
            }
            if (obj == "MUSIC") {
                return when {
                    off -> Cmd.Media("PAUSE")
                    verb == "UP" || verb == "DOWN" -> Cmd.Volume(verb, null)
                    else -> Cmd.Media("PLAY")
                }
            }
        }

        when (obj) {
            "FLASH" -> return Cmd.Torch(!off)
            "WIFI", "BT", "DATA", "AIRPLANE", "HOTSPOT", "GPS" ->
                return Cmd.Panel(obj, if (off) false else if (verb != null) true else null)
            "SETTINGS" -> return Cmd.Panel("SETTINGS", null)
            "MUTE" -> return Cmd.Ringer(if (off) "NORMAL" else "SILENT")
            "VIBRATE" -> return Cmd.Ringer(if (off) "NORMAL" else "VIBRATE")
            "DND" -> return Cmd.Ringer(if (off) "DND_OFF" else "DND_ON")
            "VOLUME" -> {
                val n = combine(numVals)
                if (n != null) return Cmd.Volume("SET", toPct(n))
                return when (verb) {
                    "UP" -> Cmd.Volume("UP", null)
                    "DOWN" -> Cmd.Volume("DOWN", null)
                    "OFF", "CLOSE" -> Cmd.Volume("MUTE", null)
                    else -> Cmd.Missing("شحال بغيتي الصوت؟ قول مثلا خمسين")
                }
            }
            "BRIGHT" -> {
                val n = combine(numVals)
                if (n != null) return Cmd.Brightness("SET", toPct(n))
                return when (verb) {
                    "UP" -> Cmd.Brightness("UP", null)
                    "DOWN" -> Cmd.Brightness("DOWN", null)
                    else -> Cmd.Missing("شحال بغيتي السطوع؟ قول مثلا خمسين")
                }
            }
            "ALARM" -> {
                if (off) return Cmd.Panel("ALARMS", null)
                if (numVals.isEmpty()) return Cmd.Missing("فأي ساعة؟")
                var h = numVals[0]
                var m = 0
                if (numVals.size > 1 && numVals[1] in 0..59) m = numVals[1] else if (frac != null) m = frac
                if (minus && frac != null) {
                    h -= 1
                    if (h < 0) h = 23
                    m = 60 - frac
                }
                if (h !in 0..23) return Cmd.Missing("ما فهمتش الساعة، عاود قولها")
                if (pm && h < 12) h += 12
                if (am && h == 12) h = 0
                return Cmd.Alarm(h, m)
            }
            "TIMER" -> {
                val n = if (dual) 2 else combine(numVals) ?: (if (unit != null && frac != null) 1 else null)
                if (n == null) return Cmd.Missing("شحال من وقت؟")
                val mult = when (unit) {
                    "HOUR" -> 3600
                    "SEC" -> 1
                    else -> 60
                }
                var sec = n * mult
                if (unit == "HOUR" && frac != null) sec += frac * 60
                return Cmd.Timer(sec)
            }
            "SMS" -> {
                val q = leftovers(true).joinToString(" ")
                return if (q.isBlank()) Cmd.Missing("لمن نصيفط الرسالة؟") else Cmd.Sms(q)
            }
            "TIME", "DATE", "BATTERY" -> return Cmd.Info(obj)
            "HOME", "BACK", "LOCK", "RECENTS", "SCREENSHOT", "NOTIF" -> return Cmd.Global(obj)
            "CAMERA" -> return Cmd.Camera
            "YOUTUBE" -> return Cmd.Web(leftovers(false).dropWhile { it == "علي" }.joinToString(" "), true)
        }

        when (verb) {
            "CALL" -> {
                val q = leftovers(true).joinToString(" ")
                return if (q.isBlank()) Cmd.Missing("بمن نتصل؟") else Cmd.Call(q)
            }
            "SEND" -> {
                val q = leftovers(true).joinToString(" ")
                return if (q.isBlank()) Cmd.Missing("لمن نصيفط الرسالة؟") else Cmd.Sms(q)
            }
            "SEARCH" -> {
                val q = leftovers(false).dropWhile { it == "علي" }.joinToString(" ")
                return if (q.isBlank()) Cmd.Missing("على شنو نقلب؟") else Cmd.Web(q, false)
            }
        }

        if (app != null) {
            return if (verb == "CLOSE") Cmd.Global("HOME") else Cmd.OpenApp(app)
        }

        if (verb == null || verb == "OPEN" || verb == "DO" || verb == "ON") {
            val free = BooleanArray(toks.size) { !consumed[it] && toks[it].length > 1 && toks[it] !in stop }
            val a = findAppPhonetic(toks, free)
            if (a != null) return Cmd.OpenApp(a)
        }

        return Cmd.Unknown(text)
    }
}
