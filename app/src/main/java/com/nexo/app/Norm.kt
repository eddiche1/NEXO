package com.nexo.app

import kotlin.math.min

/** Text normalisation + fuzzy / phonetic matching helpers (Arabic, Darija, Arabizi, Latin). */
object Norm {

    /** Lowercase, remove diacritics, unify letter variants, digits to ASCII, everything else -> space. */
    fun text(s: String): String {
        val sb = StringBuilder()
        for (c0 in s.lowercase()) {
            var c = c0
            if (c in '\u064B'..'\u065F' || c == '\u0640' || c == '\u0670') continue
            when (c) {
                'أ', 'إ', 'آ', 'ٱ' -> c = 'ا'
                'ى' -> c = 'ي'
                'ی' -> c = 'ي'
                'ة' -> c = 'ه'
                'ؤ' -> c = 'و'
                'ئ' -> c = 'ي'
                'ڤ' -> c = 'ف'
                'پ' -> c = 'ب'
                'گ' -> c = 'ك'
                'ک' -> c = 'ك'
                'چ' -> c = 'ش'
            }
            if (c in '\u0660'..'\u0669') c = '0' + (c - '\u0660')
            if (c in '\u06F0'..'\u06F9') c = '0' + (c - '\u06F0')
            if (c.isLetterOrDigit()) sb.append(c) else sb.append(' ')
        }
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }

    private val prefixes3 = listOf("بال", "فال", "وال", "كال")

    /** Normalised tokens; strips the article "ال" and glued prepositions (بال/فال/وال/لل). */
    fun tokens(s: String): List<String> {
        val t = text(s)
        if (t.isEmpty()) return emptyList()
        return t.split(" ").filter { it.isNotEmpty() }.map { stripArticle(it) }
    }

    fun stripArticle(tok: String): String {
        var t = tok
        if (t.length > 5) {
            for (p in prefixes3) {
                if (t.startsWith(p)) {
                    t = t.substring(3)
                    return t
                }
            }
            if (t.startsWith("لل")) return t.substring(2)
        }
        if (t.length >= 4 && t.startsWith("ال")) t = t.substring(2)
        return t
    }

    fun dist(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }

    /** Tolerant equality used to absorb speech-recognition spelling noise. */
    fun close(a: String, b: String): Boolean {
        if (a == b) return true
        val m = maxOf(a.length, b.length)
        if (m < 4) return false
        if (a.isEmpty() || b.isEmpty()) return false
        if (minOf(a.length, b.length) < 4) return false
        val d = dist(a, b)
        return when {
            m <= 5 -> d <= 1 && a[0] == b[0]
            m <= 7 -> d <= 1
            else -> d <= 2
        }
    }

    // ---------- phonetic key: "WhatsApp" ~ "واتساب", "Instagram" ~ "انستغرام" ----------

    private fun arabicClass(c: Char): String = when (c) {
        'ب' -> "B"
        'ت', 'ط' -> "T"
        'ث', 'س', 'ص', 'ز', 'ظ', 'ذ' -> "S"
        'ج' -> "J"
        'ش' -> "X"
        'ح', 'ه', 'ع' -> "H"
        'خ', 'ك', 'ق' -> "K"
        'غ' -> "G"
        'ر' -> "R"
        'د', 'ض' -> "D"
        'ف' -> "F"
        'ل' -> "L"
        'م' -> "M"
        'ن' -> "N"
        else -> ""
    }

    private fun latinClass(c: Char): String = when (c) {
        'b', 'p' -> "B"
        't' -> "T"
        's', 'z' -> "S"
        'k', 'q' -> "K"
        'g' -> "G"
        'j' -> "J"
        'd' -> "D"
        'f', 'v' -> "F"
        'l' -> "L"
        'm' -> "M"
        'n' -> "N"
        'r' -> "R"
        'h' -> "H"
        'x' -> "KS"
        else -> ""
    }

    /** Consonant skeleton of a single normalised token. */
    fun keyToken(t: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < t.length) {
            val c = t[i]
            val nx = if (i + 1 < t.length) t[i + 1] else ' '
            val out: String
            if (c in 'a'..'z') {
                if (c == 's' && nx == 'h') { out = "X"; i++ }
                else if (c == 'c' && nx == 'h') { out = "X"; i++ }
                else if (c == 't' && nx == 'h') { out = "T"; i++ }
                else if (c == 'k' && nx == 'h') { out = "K"; i++ }
                else if (c == 'p' && nx == 'h') { out = "F"; i++ }
                else if (c == 'c') { out = if (nx == 'e' || nx == 'i' || nx == 'y') "S" else "K" }
                else out = latinClass(c)
            } else if (c in '0'..'9') {
                out = c.toString()
            } else {
                out = arabicClass(c)
            }
            for (ch in out) {
                if (sb.isEmpty() || sb[sb.length - 1] != ch) sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    fun key(tokens: List<String>): String {
        val sb = StringBuilder()
        for (t in tokens) sb.append(keyToken(t))
        return sb.toString()
    }

    /** Distance between two phonetic keys; null if they are too short/different to trust. */
    fun keyDistance(a: String, b: String): Int? {
        if (a.length < 2 || b.length < 2) return null
        if (a == b) return 0
        val m = maxOf(a.length, b.length)
        if (m <= 3) return null
        val d = dist(a, b)
        val lim = if (m >= 7) 2 else 1
        return if (d <= lim) d else null
    }
}
