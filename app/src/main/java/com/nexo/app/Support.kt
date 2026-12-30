package com.nexo.app

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray

/** What the UI and the bubble show. */
object NexoState {
    val status = MutableStateFlow("واجد")
    val heard = MutableStateFlow("")
    val reply = MutableStateFlow("")

    /** The microphone is open right now (the bubble shows sound waves). */
    val listening = MutableStateFlow(false)

    /** A voice session is running (auto reels waits while this is true). */
    val busy = MutableStateFlow(false)

    /** Auto reels is running. */
    val reels = MutableStateFlow(false)
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("nexo_prefs", Context.MODE_PRIVATE)

    var serviceOn: Boolean
        get() = sp.getBoolean("service", false)
        set(v) = sp.edit().putBoolean("service", v).apply()
    var wakeOn: Boolean
        get() = sp.getBoolean("wake", false)
        set(v) = sp.edit().putBoolean("wake", v).apply()

    /** The floating bubble. */
    var bubbleOn: Boolean
        get() = sp.getBoolean("bubble", true)
        set(v) = sp.edit().putBoolean("bubble", v).apply()
    var bubbleX: Int
        get() = sp.getInt("bubble_x", -1)
        set(v) = sp.edit().putInt("bubble_x", v).apply()
    var bubbleY: Int
        get() = sp.getInt("bubble_y", -1)
        set(v) = sp.edit().putInt("bubble_y", v).apply()

    /** 0 = quiet (speaks only questions, info and errors), 1 = speaks every answer. */
    var talkLevel: Int
        get() = sp.getInt("talk", 0)
        set(v) = sp.edit().putInt("talk", v).apply()

    /** Wake word tolerance: 0 strict, 1 normal, 2 loose. */
    var wakeSens: Int
        get() = sp.getInt("wake_sens", 1)
        set(v) = sp.edit().putInt("wake_sens", v).apply()

    /** Longest time (seconds) auto reels stays on one video. */
    var reelsMax: Int
        get() = sp.getInt("reels_max", 30)
        set(v) = sp.edit().putInt("reels_max", v).apply()
}

/** Sentences NEXO did not understand, so the user can teach them later. */
object UnknownLog {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("nexo_unknown", Context.MODE_PRIVATE)

    fun list(ctx: Context): List<String> {
        val raw = sp(ctx).getString("items", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(ctx: Context, l: List<String>) {
        val a = JSONArray()
        for (s in l) a.put(s)
        sp(ctx).edit().putString("items", a.toString()).apply()
    }

    fun add(ctx: Context, text: String) {
        val t = text.trim()
        if (t.length < 2) return
        val l = list(ctx).filterNot { it == t }
        save(ctx, (listOf(t) + l).take(50))
    }

    fun remove(ctx: Context, text: String) = save(ctx, list(ctx).filterNot { it == text })

    fun clear(ctx: Context) = save(ctx, emptyList())
}

/** Light vibration feedback (NEXO is silent for simple commands). */
object Haptics {
    private fun vib(ctx: Context): Vibrator? = try {
        ctx.getSystemService(Vibrator::class.java)
    } catch (e: Exception) {
        null
    }

    /** One short tick: "I am listening". */
    fun tick(ctx: Context) {
        try {
            vib(ctx)?.vibrate(VibrationEffect.createOneShot(25, 90))
        } catch (e: Exception) {
        }
    }

    /** Two tiny pulses: "done". */
    fun done(ctx: Context) {
        try {
            vib(ctx)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 18, 70, 18), -1))
        } catch (e: Exception) {
        }
    }

    /** One long-ish pulse: "something went wrong". */
    fun fail(ctx: Context) {
        try {
            vib(ctx)?.vibrate(VibrationEffect.createOneShot(160, 120))
        } catch (e: Exception) {
        }
    }
}

/** Words that make NEXO ask "are you sure?" before touching a button. */
object Danger {
    private val words = listOf(
        "delete", "remove", "erase", "wipe", "reset", "format", "pay", "buy", "purchase", "order", "send", "transfer",
        "uninstall", "sign out", "log out", "logout",
        "حذف", "مسح", "ازاله", "حيد", "خلص", "دفع", "شراء", "شري", "ارسال", "صيفط", "تحويل", "طلب", "تسجيل خروج", "حذف الحساب",
    ).map { Norm.tokens(it) }

    fun isDanger(label: String): Boolean {
        val lt = Norm.tokens(label)
        if (lt.isEmpty()) return false
        for (w in words) {
            if (w.isEmpty()) continue
            if (w.size == 1) {
                if (lt.any { it == w[0] || (it.length >= 5 && Norm.close(it, w[0])) }) return true
            } else if (lt.windowed(w.size).any { it == w }) {
                return true
            }
        }
        return false
    }
}
