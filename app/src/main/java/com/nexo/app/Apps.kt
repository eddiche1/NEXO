package com.nexo.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** A launchable app plus every spoken name we know for it (already tokenised). */
data class AppInfo(
    val label: String,
    val pkg: String,
    val cls: String,
    val names: List<List<String>>,
    val keys: List<String>,
)

object Apps {

    /** latin hints (matched against label+package, lowercase) -> Arabic spoken names */
    private val seeded: List<Pair<List<String>, List<String>>> = listOf(
        listOf("whatsapp") to listOf("واتساب", "واتس اب", "وتساب", "واتس", "واتساپ"),
        listOf("instagram") to listOf("انستغرام", "انستا", "انستجرام", "انستاغرام", "انستقرام"),
        listOf("com.facebook.katana", "com.facebook.lite") to listOf("فيسبوك", "فايسبوك", "فيس بوك", "فيس"),
        listOf("messenger", "com.facebook.orca") to listOf("ماسنجر", "ميسنجر", "مسنجر"),
        listOf("com.google.android.youtube") to listOf("يوتيوب", "يوتوب"),
        listOf("tiktok", "musically") to listOf("تيك توك", "تيكتوك"),
        listOf("snapchat") to listOf("سناب شات", "سناب", "سنابشات"),
        listOf("telegram") to listOf("تلغرام", "تليجرام", "تيليجرام", "تلجرام"),
        listOf("com.android.chrome") to listOf("كروم", "جوجل كروم"),
        listOf("com.google.android.gm") to listOf("جيميل", "جي ميل"),
        listOf("com.google.android.apps.maps") to listOf("خرائط", "ماب", "جوجل ماب", "خرائط جوجل"),
        listOf("camera") to listOf("كاميرا"),
        listOf("gallery", "photos") to listOf("المعرض", "كاليري", "غاليري", "الصور", "صور"),
        listOf("dialer", "com.android.contacts") to listOf("الهاتف", "هاتف", "تيليفون", "الاتصال"),
        listOf("com.google.android.apps.messaging", "com.android.mms") to listOf("الرسائل", "ميساجات", "رسائل"),
        listOf("calculator") to listOf("الحاسبه", "كالكولاتريس", "الله حاسبه", "حاسبه"),
        listOf("com.android.vending") to listOf("بلاي ستور", "متجر بلاي", "المتجر", "بلاي"),
        listOf("spotify") to listOf("سبوتيفاي", "سبوتفاي"),
        listOf("netflix") to listOf("نتفليكس", "نيتفليكس"),
        listOf("discord") to listOf("ديسكورد", "ديسكرود"),
        listOf("steam") to listOf("ستيم"),
        listOf("openai", "chatgpt") to listOf("شات جي بي تي", "شات جيبيتي", "تشات جي بي تي"),
        listOf("bard", "gemini") to listOf("جيميني", "جمناي", "جيمناي"),
        listOf("twitter") to listOf("تويتر"),
        listOf("music") to listOf("الموسيقى", "ميوزيك", "اغاني"),
        listOf("filemanager", "documentsui", "files") to listOf("الملفات", "مدير الملفات"),
        listOf("notes", "keep") to listOf("الملاحظات", "نوت"),
        listOf("browser") to listOf("المتصفح", "ميبراوزر"),
        listOf("kick") to listOf("كيك"),
        listOf("freefire") to listOf("فري فاير", "فرى فاير"),
        listOf("authenticator") to listOf("اوثنتيكاتور", "المصادقه"),
        listOf("com.xiaomi.market", "mipicks", "getapps") to listOf("جيت ابس", "متجر شاومي"),
        listOf("com.miui.securitycenter", "security") to listOf("الامان", "سيكيوريتي"),
    )

    /** Dictionary apps carry either a package name or an English app name ("WhatsApp", "CapCut"). */
    private fun aliasMatches(t: String, label: String, pkg: String): Boolean {
        if (t == pkg) return true
        if (t.contains('.')) return false
        val tl = t.lowercase()
        val ll = label.lowercase()
        val pl = pkg.lowercase()
        if (ll == tl || pl.endsWith(".$tl")) return true
        if (tl == "google") return false
        return tl.length >= 6 && (ll.contains(tl) || pl.contains(tl))
    }

    fun load(ctx: Context, userAliases: List<Word>): List<AppInfo> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val res = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val seen = HashSet<String>()
        val list = ArrayList<AppInfo>()
        for (ri in res) {
            val ai = ri.activityInfo ?: continue
            if (ai.packageName == ctx.packageName) continue
            if (!seen.add(ai.packageName)) continue
            val label = ri.loadLabel(pm).toString()
            val hay = (label + " " + ai.packageName).lowercase()
            val names = LinkedHashSet<String>()
            names.add(label)
            for ((hints, arabic) in seeded) {
                if (hints.any { hay.contains(it) }) names.addAll(arabic)
            }
            for (a in userAliases) if (a.k == K.APP && aliasMatches(a.t, label, ai.packageName)) names.add(a.w)
            val tokenised = names.map { Norm.tokens(it) }.filter { it.isNotEmpty() }
            val keys = tokenised.map { Norm.key(it) }.filter { it.length >= 2 }
            list.add(AppInfo(label, ai.packageName, ai.name, tokenised, keys))
        }
        return list
    }

    fun launch(ctx: Context, a: AppInfo): Boolean {
        return try {
            val i = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(a.pkg, a.cls)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            ctx.startActivity(i)
            true
        } catch (e: Exception) {
            false
        }
    }
}
