package com.nexo.app

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The brain loop: listen -> understand -> (ask / confirm) -> do -> answer (silently when it is a simple command). */
class Engine(private val ctx: Context) {

    val speaker = Speaker(ctx)
    val listener = Listener(ctx)
    val lock = Mutex()
    private val prefs = Prefs(ctx)

    @Volatile
    var active = false
        private set

    private val store = DictStore(ctx)
    private val wakeWords = listOf("نيكسو", "نكسو", "نيكزو", "نكزو", "ناكسو", "نيكصو", "nexo", "nikso", "nekso")

    fun shutdown() {
        speaker.shutdown()
    }

    /** Stop everything NEXO is doing right now (long press on the bubble). */
    fun stopAll() {
        AutoReels.stop()
        listener.cancelCurrent()
        speaker.stop()
    }

    private fun wakeMatch(w: String, t: String): Boolean {
        val a = Norm.text(w)
        if (Norm.close(a, t)) return true
        if (prefs.wakeSens >= 2 && t.length >= 3) {
            val d = Norm.keyDistance(Norm.key(listOf(a)), Norm.key(listOf(t)))
            return d != null && d <= 1
        }
        return false
    }

    fun containsWake(s: String): Boolean {
        val toks = Norm.text(s).split(" ")
        if (prefs.wakeSens <= 0) {
            return toks.any { t -> wakeWords.any { Norm.text(it) == t } }
        }
        return toks.any { t -> wakeWords.any { wakeMatch(it, t) } }
    }

    fun stripWake(s: String): String {
        val toks = Norm.text(s).split(" ").filter { it.isNotEmpty() }
        return toks.filterNot { t -> wakeWords.any { wakeMatch(it, t) } }.joinToString(" ")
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
            NexoState.busy.value = true
            try {
                session(preheard)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Haptics.fail(ctx)
                speaker.say("وقع خطأ، عاود من فضلك")
            } finally {
                active = false
                NexoState.busy.value = false
                NexoState.listening.value = false
                NexoState.status.value = "واجد"
            }
        }
    }

    /** Simple commands end with a tiny vibration; speech only for questions, info and errors. */
    private suspend fun finish(r: Reply) {
        NexoState.reply.value = r.text
        if (r.speak || (prefs.talkLevel == 1 && r.text.isNotEmpty())) {
            if (!r.speak) Haptics.done(ctx)
            speaker.say(r.text)
        } else {
            Haptics.done(ctx)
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
            if (prefs.talkLevel == 1) speaker.say("سمعك")
            listener.listen()
        }
        if (alts.isNullOrEmpty()) {
            NexoState.status.value = "ما سمعتش والو"
            if (prefs.talkLevel == 1) speaker.say("ما سمعتش والو") else Haptics.fail(ctx)
            return
        }
        NexoState.heard.value = alts.first()
        NexoState.status.value = "كنفكر..."

        var (text, cmd) = best(interp, alts)
        var tries = 0
        while (cmd is Cmd.Missing && tries < 2) {
            val more = ask(cmd.question)
            if (more == null) {
                Haptics.fail(ctx)
                speaker.say("ما سمعتش الجواب")
                return
            }
            text = text + " " + stripWake(more)
            cmd = interp.interpret(text)
            tries++
        }

        if (cmd.needsInternet() && !Actions.isOnline(ctx)) {
            Haptics.fail(ctx)
            speaker.say("هاد الأمر كيحتاج الإنترنت، وما كاينش إنترنت دابا")
            return
        }

        when (val c = cmd) {
            is Cmd.Unknown -> {
                UnknownLog.add(ctx, c.heard)
                Haptics.fail(ctx)
                speaker.say("ما فهمتش، عاود من فضلك")
            }
            is Cmd.Missing -> {
                Haptics.fail(ctx)
                speaker.say("ما فهمتش، عاود من فضلك")
            }
            is Cmd.Cancel -> finish(Reply("وخا", false))
            is Cmd.Call -> handleCall(interp, c.query)
            is Cmd.Sms -> handleSms(interp, c.query, whatsapp = false)
            is Cmd.WhatsApp -> handleSms(interp, c.query, whatsapp = true)
            is Cmd.Click -> handleClick(interp, c)
            else -> finish(Actions.run(ctx, c))
        }
    }

    private suspend fun confirm(interp: Interpreter, question: String): Boolean {
        val ans = ask(question) ?: return false
        return interp.yesNo(ans) == true
    }

    /** "ضغط على X": finds the button, asks first when it looks dangerous (delete, pay, send...). */
    private suspend fun handleClick(interp: Interpreter, c: Cmd.Click) {
        if (!Screen.available()) {
            Haptics.fail(ctx)
            speaker.say(Actions.NO_A11Y)
            return
        }
        val hit = Screen.find(c.text)
        if (hit == null) {
            Haptics.fail(ctx)
            speaker.say("ما لقيتش ${c.text} فالشاشة")
            return
        }
        var target = hit
        if (c.danger || Danger.isDanger(hit.label) || Danger.isDanger(c.text)) {
            if (!confirm(interp, "هل أنت متأكد؟ غادي نضغط على ${hit.label}")) {
                speaker.say("وخا، ما ضغطتش")
                return
            }
            // the screen may have changed while we waited
            target = Screen.find(c.text) ?: run {
                speaker.say("الزر ما بقاش كاين")
                return
            }
        }
        if (Screen.click(target)) finish(Reply("تم", false)) else {
            Haptics.fail(ctx)
            speaker.say("ما قدرتش نضغط")
        }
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
