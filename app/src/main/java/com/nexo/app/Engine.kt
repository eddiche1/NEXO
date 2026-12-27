package com.nexo.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the UI shows. */
object NexoState {
    val status = MutableStateFlow("واجد")
    val heard = MutableStateFlow("")
    val reply = MutableStateFlow("")
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("nexo_prefs", Context.MODE_PRIVATE)
    var serviceOn: Boolean
        get() = sp.getBoolean("service", false)
        set(v) = sp.edit().putBoolean("service", v).apply()
    var wakeOn: Boolean
        get() = sp.getBoolean("wake", false)
        set(v) = sp.edit().putBoolean("wake", v).apply()
}

/** The brain loop: listen -> understand -> (ask / confirm) -> do -> answer by voice. */
class Engine(private val ctx: Context) {

    val speaker = Speaker(ctx)
    val listener = Listener(ctx)
    val lock = Mutex()
    @Volatile
    var active = false
        private set

    private val store = DictStore(ctx)
    private val wakeWords = listOf("نيكسو", "نكسو", "نيكزو", "نكزو", "ناكسو", "نيكصو", "nexo", "nikso", "nekso")

    fun shutdown() {
        speaker.shutdown()
    }

    fun containsWake(s: String): Boolean {
        val toks = Norm.text(s).split(" ")
        return toks.any { t -> wakeWords.any { Norm.close(Norm.text(it), t) } }
    }

    fun stripWake(s: String): String {
        val toks = Norm.text(s).split(" ").filter { it.isNotEmpty() }
        return toks.filterNot { t -> wakeWords.any { Norm.close(Norm.text(it), t) } }.joinToString(" ")
    }

    private fun best(interp: Interpreter, alts: List<String>): Pair<String, Cmd> {
        for (a in alts) {
            val c = interp.interpret(stripWake(a))
            if (c !is Cmd.Unknown) return stripWake(a) to c
        }
        val first = stripWake(alts.first())
        return first to Cmd.Unknown(first)
    }

    private suspend fun ask(question: String): String? {
        speaker.say(question)
        val alts = listener.listen(8000) ?: return null
        return alts.firstOrNull()
    }

    suspend fun runSession(preheard: String? = null) {
        if (active) return
        lock.withLock {
            active = true
            try {
                session(preheard)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                speaker.say("وقع خطأ، عاود من فضلك")
            } finally {
                active = false
                NexoState.status.value = "واجد"
            }
        }
    }

    private suspend fun session(preheard: String?) {
        NexoState.heard.value = ""
        NexoState.status.value = "كنسمعك..."
        val dict = store.load()
        val apps = Apps.load(ctx, dict.filter { it.k == K.APP })
        val interp = Interpreter(dict, apps)

        val alts: List<String>? = if (preheard != null) {
            listOf(preheard)
        } else {
            speaker.say("سمعك")
            listener.listen()
        }
        if (alts.isNullOrEmpty()) {
            NexoState.status.value = "ما سمعتش والو"
            speaker.say("ما سمعتش والو")
            return
        }
        NexoState.heard.value = alts.first()
        NexoState.status.value = "كنفكر..."

        var (text, cmd) = best(interp, alts)
        var tries = 0
        while (cmd is Cmd.Missing && tries < 2) {
            val more = ask(cmd.question)
            if (more == null) {
                speaker.say("ما سمعتش الجواب")
                return
            }
            text = text + " " + stripWake(more)
            cmd = interp.interpret(text)
            tries++
        }

        if (cmd.needsInternet() && !Actions.isOnline(ctx)) {
            speaker.say("هاد الأمر كيحتاج الإنترنت، وما كاينش إنترنت دابا")
            return
        }

        when (val c = cmd) {
            is Cmd.Unknown -> speaker.say("ما فهمتش، عاود من فضلك")
            is Cmd.Missing -> speaker.say("ما فهمتش، عاود من فضلك")
            is Cmd.Cancel -> speaker.say("وخا")
            is Cmd.Call -> handleCall(interp, c.query)
            is Cmd.Sms -> handleSms(interp, c.query, whatsapp = false)
            is Cmd.WhatsApp -> handleSms(interp, c.query, whatsapp = true)
            else -> speaker.say(Actions.run(ctx, c))
        }
    }

    private suspend fun confirm(interp: Interpreter, question: String): Boolean {
        val ans = ask(question) ?: return false
        return interp.yesNo(ans) == true
    }

    private suspend fun handleCall(interp: Interpreter, query: String) {
        val contact = Contacts.find(ctx, query)
        if (contact == null) {
            speaker.say(if (Contacts.hasPermission(ctx)) "ما لقيتش $query فجهات الاتصال" else "خاصني إذن جهات الاتصال، عطيه ليا من التطبيق")
            return
        }
        if (confirm(interp, "نعيط على ${contact.name}؟ قول أيه أو لا")) {
            speaker.say(Actions.call(ctx, contact.number))
        } else {
            speaker.say("وخا، ما عيطتش")
        }
    }

    private suspend fun handleSms(interp: Interpreter, query: String, whatsapp: Boolean) {
        val contact = Contacts.find(ctx, query)
        if (contact == null) {
            speaker.say(if (Contacts.hasPermission(ctx)) "ما لقيتش $query فجهات الاتصال" else "خاصني إذن جهات الاتصال، عطيه ليا من التطبيق")
            return
        }
        val body = ask("شنو نكتب ل ${contact.name}؟") ?: run {
            speaker.say("ما سمعتش الرسالة")
            return
        }
        NexoState.heard.value = body
        val where = if (whatsapp) "فواتساب" else "برسالة نصية"
        if (confirm(interp, "نصيفط ل ${contact.name} $where: $body ؟ قول أيه أو لا")) {
            speaker.say(
                if (whatsapp) Actions.openWhatsApp(ctx, contact.number, body)
                else Actions.sendSms(ctx, contact.number, body),
            )
        } else {
            speaker.say("وخا، ما صيفطتش")
        }
    }
}
