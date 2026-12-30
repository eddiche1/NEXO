package com.nexo.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** A button/text found on the screen. */
class ScreenHit(val node: AccessibilityNodeInfo, val label: String)

/** Everything NEXO does on other apps' screens, through the accessibility service. */
object Screen {

    private fun svc(): NexoAccessibility? = NexoAccessibility.instance

    fun available() = svc() != null

    /** Package of the app in front (null when unknown). */
    fun currentPackage(): String? = try {
        svc()?.rootInActiveWindow?.packageName?.toString()
    } catch (e: Exception) {
        null
    }

    private fun roots(): List<AccessibilityNodeInfo> {
        val s = svc() ?: return emptyList()
        val out = ArrayList<AccessibilityNodeInfo>()
        try {
            for (w in s.windows) {
                val r = w.root
                if (r != null) out.add(r)
            }
        } catch (e: Exception) {
        }
        if (out.isEmpty()) {
            try {
                s.rootInActiveWindow?.let { out.add(it) }
            } catch (e: Exception) {
            }
        }
        return out
    }

    private fun labelOf(n: AccessibilityNodeInfo): String {
        val t = n.text?.toString()
        if (!t.isNullOrBlank()) return t
        val d = n.contentDescription?.toString()
        if (!d.isNullOrBlank()) return d
        return ""
    }

    /** Visit nodes breadth-first (bounded, so a huge screen never freezes NEXO). */
    private inline fun walk(root: AccessibilityNodeInfo, limit: Int = 1500, visit: (AccessibilityNodeInfo) -> Unit) {
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(root)
        var count = 0
        while (q.isNotEmpty() && count < limit) {
            val n = q.removeFirst()
            count++
            visit(n)
            for (i in 0 until n.childCount) {
                val c = try {
                    n.getChild(i)
                } catch (e: Exception) {
                    null
                }
                if (c != null) q.add(c)
            }
        }
    }

    // ------------------------------------------------------------ finding buttons by spoken name

    /** Arabic/Darija word -> the English words apps usually show on that button. */
    private val synonyms: Map<String, List<String>> = mapOf(
        "ارسال" to listOf("send"), "صيفط" to listOf("send"),
        "قلب" to listOf("search"),
        "دخول" to listOf("login", "log", "sign"), "تسجيل" to listOf("register", "sign", "record"),
        "اعجاب" to listOf("like"), "لايك" to listOf("like"),
        "تعليق" to listOf("comment"), "كومنتار" to listOf("comment"),
        "مشاركه" to listOf("share"), "شارك" to listOf("share"),
        "متابعه" to listOf("follow"), "تبع" to listOf("follow"),
        "حفظ" to listOf("save"), "حفض" to listOf("save"),
        "الغاء" to listOf("cancel"), "موافق" to listOf("ok", "okay"), "حذف" to listOf("delete", "remove"),
        "رجوع" to listOf("back"), "اغلاق" to listOf("close"), "التالي" to listOf("next"), "تخطي" to listOf("skip"),
        "اعدادات" to listOf("settings"), "رئيسيه" to listOf("home"), "شخصي" to listOf("profile"),
        "رسايل" to listOf("messages", "message"), "رسائل" to listOf("messages", "message"),
        "كاميرا" to listOf("camera"), "اضافه" to listOf("add"), "زيد" to listOf("add"),
        "تحميل" to listOf("download"), "نسخ" to listOf("copy"), "لصق" to listOf("paste"),
        "تشغيل" to listOf("play"), "ايقاف" to listOf("stop", "pause"), "سماح" to listOf("allow"), "رفض" to listOf("deny"),
        "قبول" to listOf("accept"), "تاكيد" to listOf("confirm"), "تم" to listOf("done"),
        "قصه" to listOf("story"), "ريلز" to listOf("reels"), "بحث" to listOf("search", "explore"),
    )

    private fun tokenMatches(q: String, label: List<String>): Boolean {
        if (label.any { Norm.close(q, it) || it == q }) return true
        val syn = synonyms[q] ?: return false
        return label.any { lt -> syn.any { s -> lt == s || lt.startsWith(s) } }
    }

    private fun clickableUp(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = n
        var hops = 0
        while (cur != null && hops < 6) {
            if (cur.isClickable && cur.isEnabled) return cur
            cur = cur.parent
            hops++
        }
        return null
    }

    /** Best node whose text / description contains the spoken words (tightest match wins). */
    fun find(query: String): ScreenHit? {
        val qt = Norm.tokens(query).filter { it.isNotEmpty() }
        if (qt.isEmpty()) return null
        var best: ScreenHit? = null
        var bestScore = Int.MAX_VALUE
        for (r in roots()) {
            walk(r) { n ->
                val label = labelOf(n)
                if (label.isNotBlank() && n.isVisibleToUser) {
                    val lt = Norm.tokens(label.lowercase())
                    if (lt.isNotEmpty() && qt.all { q -> tokenMatches(q, lt) }) {
                        val target = clickableUp(n)
                        if (target != null) {
                            val score = (lt.size - qt.size) * 10 + (if (n.isClickable) 0 else 3)
                            if (score < bestScore) {
                                bestScore = score
                                best = ScreenHit(target, label)
                            }
                        }
                    }
                }
            }
        }
        return best
    }

    fun click(hit: ScreenHit): Boolean {
        return try {
            hit.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (e: Exception) {
            false
        }
    }

    // ------------------------------------------------------------ typing

    fun typeText(text: String): Boolean {
        for (r in roots()) {
            var target: AccessibilityNodeInfo? = try {
                r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (e: Exception) {
                null
            }
            if (target == null) {
                walk(r) { n -> if (target == null && n.isEditable && n.isVisibleToUser) target = n }
            }
            val t = target ?: continue
            val cur = if (t.isShowingHintText) "" else (t.text?.toString() ?: "")
            val newText = if (cur.isEmpty()) text else "$cur $text"
            val args = Bundle()
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
            if (t.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true
        }
        return false
    }

    // ------------------------------------------------------------ gestures

    private fun size(): Pair<Int, Int> {
        val m = svc()?.resources?.displayMetrics ?: return 1080 to 2400
        return m.widthPixels to m.heightPixels
    }

    suspend fun gesture(path: Path, durationMs: Long): Boolean {
        val s = svc() ?: return false
        return suspendCancellableCoroutine { cont ->
            val g = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
                .build()
            val ok = s.dispatchGesture(
                g,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null,
            )
            if (!ok && cont.isActive) cont.resume(false)
        }
    }

    /** Move the CONTENT: DOWN = reveal what is below (finger goes up), UP = reveal what is above. */
    suspend fun swipe(dir: String, fast: Boolean = false): Boolean {
        val (w, h) = size()
        val p = Path()
        val cx = w / 2f
        val cy = h / 2f
        when (dir) {
            "DOWN" -> {
                p.moveTo(cx, h * 0.72f)
                p.lineTo(cx, h * 0.28f)
            }
            "UP" -> {
                p.moveTo(cx, h * 0.28f)
                p.lineTo(cx, h * 0.72f)
            }
            "LEFT" -> {
                p.moveTo(w * 0.25f, cy)
                p.lineTo(w * 0.75f, cy)
            }
            "RIGHT" -> {
                p.moveTo(w * 0.75f, cy)
                p.lineTo(w * 0.25f, cy)
            }
            else -> return false
        }
        return gesture(p, if (fast) 180 else 320)
    }

    /** Next short video: finger swipes up. */
    suspend fun nextVideo(): Boolean {
        val (w, h) = size()
        val p = Path()
        p.moveTo(w / 2f, h * 0.78f)
        p.lineTo(w / 2f, h * 0.22f)
        return gesture(p, 230)
    }

    /** Previous short video: finger swipes down. */
    suspend fun prevVideo(): Boolean {
        val (w, h) = size()
        val p = Path()
        p.moveTo(w / 2f, h * 0.25f)
        p.lineTo(w / 2f, h * 0.75f)
        return gesture(p, 230)
    }

    // ------------------------------------------------------------ ads

    private val adWords = listOf(
        "sponsored", "sponsorise", "sponsorisé", "publicité", "paid partnership", "promoted", "advertisement",
        "ممول", "إعلان", "اعلان", "مُموَّل", "ممولة",
    )

    /** True when a "Sponsored" / "إعلان" label is visible (auto reels skips these). */
    fun adVisible(): Boolean {
        for (r in roots()) {
            var found = false
            walk(r, 700) { n ->
                if (!found && n.isVisibleToUser) {
                    val l = labelOf(n).lowercase().trim()
                    if (l.isNotEmpty() && l.length <= 40) {
                        if (l == "ad" || l == "ads" || adWords.any { l == it || l.startsWith("$it ") || l.contains(" $it") }) found = true
                    }
                }
            }
            if (found) return true
        }
        return false
    }

    // ------------------------------------------------------------ screenshots (reels loop detection)

    private const val W = 24
    private const val H = 40

    /** Tiny grey picture of the video area, to compare frames. */
    suspend fun thumb(): FloatArray? {
        val s = svc() ?: return null
        return suspendCancellableCoroutine { cont ->
            try {
                s.takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    s.mainExecutor,
                    object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                            var out: FloatArray? = null
                            try {
                                val hb = result.hardwareBuffer
                                val hw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                                if (hw != null) {
                                    val soft = hw.copy(Bitmap.Config.ARGB_8888, false)
                                    hw.recycle()
                                    if (soft != null) {
                                        val x = (soft.width * 0.05f).toInt()
                                        val y = (soft.height * 0.12f).toInt()
                                        val cw = (soft.width * 0.90f).toInt()
                                        val ch = (soft.height * 0.60f).toInt()
                                        val crop = Bitmap.createBitmap(soft, x, y, cw, ch)
                                        val small = Bitmap.createScaledBitmap(crop, W, H, true)
                                        val px = IntArray(W * H)
                                        small.getPixels(px, 0, W, 0, 0, W, H)
                                        out = FloatArray(W * H) { i ->
                                            val c = px[i]
                                            val r = (c shr 16) and 0xFF
                                            val g = (c shr 8) and 0xFF
                                            val b = c and 0xFF
                                            (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                                        }
                                        small.recycle()
                                        crop.recycle()
                                        soft.recycle()
                                    }
                                }
                                hb.close()
                            } catch (e: Exception) {
                            }
                            if (cont.isActive) cont.resume(out)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    /** Mean absolute difference between two thumbs, 0 (same) .. 1 (opposite). */
    fun diff(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 1f
        var s = 0f
        for (i in a.indices) s += kotlin.math.abs(a[i] - b[i])
        return s / a.size
    }

    // ------------------------------------------------------------ Wi-Fi / Bluetooth / Data switches

    private val keywords: Map<String, List<String>> = mapOf(
        "WIFI" to listOf("wi-fi", "wifi", "واي فاي", "واي-فاي", "wlan"),
        "BT" to listOf("bluetooth", "بلوتوث", "بلوتوث"),
        "DATA" to listOf("mobile data", "cellular data", "بيانات الجوال", "بيانات الهاتف", "بيانات الجوّال", "mobile network"),
        "AIRPLANE" to listOf("airplane", "flight mode", "وضع الطيران", "طيران"),
        "HOTSPOT" to listOf("hotspot", "نقطة اتصال", "نقطة الاتصال", "هوت سبوت", "portable"),
        "GPS" to listOf("location", "الموقع", "gps"),
    )

    private fun subtreeText(n: AccessibilityNodeInfo, depth: Int = 0, sb: StringBuilder = StringBuilder()): String {
        val l = labelOf(n)
        if (l.isNotBlank()) sb.append(l.lowercase()).append(' ')
        if (depth < 3) {
            for (i in 0 until minOf(n.childCount, 8)) {
                val c = try {
                    n.getChild(i)
                } catch (e: Exception) {
                    null
                } ?: continue
                subtreeText(c, depth + 1, sb)
            }
        }
        return sb.toString()
    }

    /**
     * Looks for the on/off switch of [kind] on screen and presses it.
     * Returns true if the switch is now in the wanted state, false when nothing was found.
     * [want]: true = on, false = off, null = flip.
     */
    suspend fun flipSwitch(kind: String, want: Boolean?, waitMs: Long = 3500): Boolean {
        val keys = keywords[kind] ?: return false
        val end = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < end) {
            for (r in roots()) {
                var found: AccessibilityNodeInfo? = null
                walk(r, 1200) { n ->
                    if (found == null && n.isCheckable && n.isVisibleToUser) {
                        var cur: AccessibilityNodeInfo? = n
                        var hops = 0
                        while (cur != null && hops < 4 && found == null) {
                            val t = subtreeText(cur)
                            if (keys.any { t.contains(it) }) found = n
                            cur = cur.parent
                            hops++
                        }
                    }
                }
                val sw = found
                if (sw != null) {
                    if (want != null && sw.isChecked == want) return true
                    val target = if (sw.isClickable) sw else clickableUp(sw)
                    if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                }
            }
            delay(300)
        }
        return false
    }

    /** Fallback: the quick-settings tile (opened with the system "quick settings" action). */
    suspend fun flipTile(kind: String, want: Boolean?): Boolean {
        val keys = keywords[kind] ?: return false
        val s = svc() ?: return false
        s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
        delay(900)
        val end = System.currentTimeMillis() + 2500
        var done = false
        while (!done && System.currentTimeMillis() < end) {
            for (r in roots()) {
                var tile: AccessibilityNodeInfo? = null
                walk(r, 1200) { n ->
                    if (tile == null && n.isVisibleToUser) {
                        val d = (n.contentDescription?.toString() ?: n.text?.toString() ?: "").lowercase()
                        if (d.isNotEmpty() && keys.any { d.contains(it) } && (n.isClickable || n.isCheckable)) tile = n
                    }
                }
                val t = tile
                if (t != null) {
                    val st = (t.stateDescription?.toString() ?: "").lowercase()
                    val isOn = if (t.isCheckable) t.isChecked else (st.contains("on") || st.contains("مفعل") || st.contains("شغال"))
                    val known = t.isCheckable || st.isNotEmpty()
                    if (!(want != null && known && isOn == want)) t.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    done = true
                    break
                }
            }
            if (!done) delay(300)
        }
        delay(300)
        s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        return done
    }

    /** Pixel rectangle helper kept for debugging overlays. */
    fun bounds(n: AccessibilityNodeInfo): Rect {
        val r = Rect()
        n.getBoundsInScreen(r)
        return r
    }
}
