package com.nexo.app

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Auto reels: moves to the next short video by itself when the current one ends.
 *
 *  - "the video ended" = the picture came back to the first frame (the reel looped),
 *    checked about once a second with a tiny screenshot (never before 4 seconds);
 *  - a still picture (no movement) is skipped after 8 seconds;
 *  - hard limit per video (settings, 30 s by default);
 *  - videos marked "Sponsored" / "إعلان" are skipped at once;
 *  - stops by itself when you leave the short-video app.
 */
object AutoReels {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    val running: Boolean get() = job?.isActive == true

    private val videoApps = setOf(
        "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.google.android.youtube",
        "com.facebook.katana", "com.facebook.lite", "com.snapchat.android", "com.twitter.android", "com.pinterest",
        "com.lemon.lvoverseas", "com.kwai.video", "com.zhiliaoapp.musically.go", "com.instagram.barcelona",
        "app.revanced.android.youtube", "com.vanced.android.youtube",
    )

    fun start(ctx: Context): String {
        if (!Screen.available()) return "فعل إمكانية الوصول ديال NEXO باش نقدر ندوز الريلز"
        if (running) return "ريلز أوتو خدام ديجا"
        val maxMs = Prefs(ctx).reelsMax * 1000L
        NexoState.reels.value = true
        NexoService.instance?.keepAwake(true)
        job = scope.launch {
            try {
                loop(ctx.applicationContext, maxMs)
            } finally {
                NexoState.reels.value = false
                NexoService.instance?.keepAwake(false)
            }
        }
        return "بدا ريلز أوتو"
    }

    fun stop() {
        job?.cancel()
        job = null
        NexoState.reels.value = false
        NexoService.instance?.keepAwake(false)
    }

    /** Move one video by hand while auto reels is on ("الجاي" / "الي قبل"). */
    fun manual(next: Boolean) {
        scope.launch { if (next) Screen.nextVideo() else Screen.prevVideo() }
    }

    private suspend fun waitIdle() {
        while (NexoState.busy.value || NexoState.listening.value) delay(300)
    }

    private suspend fun loop(ctx: Context, maxMs: Long) {
        var awayChecks = 0
        var videos = 0
        while (currentCoroutineContext().isActive) {
            waitIdle()

            // still in a short-video app?
            val pkg = Screen.currentPackage()
            if (pkg != null && pkg !in videoApps && pkg != "com.android.systemui") {
                awayChecks++
                if (awayChecks >= 3) {
                    NexoState.reply.value = "وقفت ريلز أوتو حيت خرجتي من التطبيق"
                    Haptics.done(ctx)
                    return
                }
                delay(1000)
                continue
            }
            awayChecks = 0

            // watch this video
            val t0 = System.currentTimeMillis()
            delay(900)
            val first = Screen.thumb()
            var prev = first
            var diverged = false // the picture moved far away from the first frame
            var anyMotion = false // the picture changed at all (a still photo never does)
            var reason = "time"
            while (currentCoroutineContext().isActive) {
                waitIdle()
                val el = System.currentTimeMillis() - t0
                if (Screen.adVisible()) {
                    reason = "ad"
                    break
                }
                if (el >= maxMs) break
                delay(1000)
                val cur = Screen.thumb()
                if (cur != null && first != null) {
                    val d = Screen.diff(cur, first)
                    if (d > 0.08f) diverged = true
                    val p = prev
                    if (p != null && Screen.diff(cur, p) > 0.004f) anyMotion = true
                    prev = cur
                    val e2 = System.currentTimeMillis() - t0
                    if (e2 >= 4000 && diverged && d < 0.04f) {
                        reason = "loop"
                        break
                    }
                    if (e2 >= 8000 && !anyMotion) {
                        reason = "still"
                        break
                    }
                }
            }
            if (!currentCoroutineContext().isActive) return
            waitIdle()
            Screen.nextVideo()
            videos++
            NexoState.status.value = "ريلز أوتو: $videos ($reason)"
            delay(1200)
        }
    }
}
