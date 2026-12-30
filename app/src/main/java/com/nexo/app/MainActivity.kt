package com.nexo.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Bg = Color(0xFF070814)
private val Card = Color(0xFF12132A)
private val Accent = Color(0xFF8B5CF6)
private val Accent2 = Color(0xFF38BDF8)
private val Good = Color(0xFF4ADE9A)
private val Dim = Color(0xB3FFFFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
        )
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    secondary = Accent2,
                    background = Bg,
                    surface = Card,
                ),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    NexoApp()
                }
            }
        }
    }
}

// ---------------------------------------------------------------- helpers

private fun has(ctx: Context, p: String) =
    ContextCompat.checkSelfPermission(ctx, p) == android.content.pm.PackageManager.PERMISSION_GRANTED

private fun a11yOn(ctx: Context): Boolean {
    val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return s.contains(ctx.packageName)
}

private fun policyOn(ctx: Context): Boolean =
    ctx.getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted

/** Xiaomi / HyperOS page where "Display pop-up windows while running in the background" lives. */
private fun openXiaomiPopup(ctx: Context) {
    try {
        val i = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", ctx.packageName)
        ctx.startActivity(i)
    } catch (e: Exception) {
        openSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true)
    }
}

private fun runtimePerms(): Array<String> {
    val l = arrayListOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.SEND_SMS,
    )
    if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
    return l.toTypedArray()
}

private fun startNexo(ctx: Context, action: String?) {
    val i = Intent(ctx, NexoService::class.java)
    if (action != null) i.action = action
    ContextCompat.startForegroundService(ctx, i)
}

private fun openSettings(ctx: Context, action: String, withPkg: Boolean) {
    try {
        val i = if (withPkg) Intent(action, Uri.parse("package:" + ctx.packageName)) else Intent(action)
        ctx.startActivity(i)
    } catch (e: Exception) {
        Toast.makeText(ctx, "ما قدرتش نحل الإعدادات", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun NexoApp() {
    var tab by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }

    Column(Modifier.fillMaxSize().background(Bg).systemBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> HomeTab(tick)
                1 -> SettingsTab(tick)
                2 -> DictTab()
                else -> HelpTab()
            }
        }
        NavigationBar(containerColor = Card) {
            val names = listOf("الرئيسية" to "🤖", "الإعدادات" to "⚙️", "القاموس" to "📖", "مساعدة" to "❓")
            names.forEachIndexed { i, (label, emoji) ->
                NavigationBarItem(
                    selected = tab == i,
                    onClick = { tab = i },
                    icon = { Text(emoji, fontSize = 20.sp) },
                    label = { Text(label) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Home

@Composable
private fun SetupRow(title: String, ok: Boolean, button: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (ok) "✅" else "⚠️", fontSize = 18.sp)
        Spacer(Modifier.size(8.dp))
        Text(title, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (!ok) {
            OutlinedButton(onClick = onClick) { Text(button, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun HomeTab(tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Prefs(ctx) }
    val status by NexoState.status.collectAsStateWithLifecycle()
    val heard by NexoState.heard.collectAsStateWithLifecycle()
    val reply by NexoState.reply.collectAsStateWithLifecycle()
    var serviceOn by remember { mutableStateOf(prefs.serviceOn) }
    var wakeOn by remember { mutableStateOf(prefs.wakeOn) }
    var local by remember { mutableIntStateOf(0) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { local++ }

    // read on every recomposition that depends on tick/local
    val allRuntime = remember(tick, local) { runtimePerms().all { has(ctx, it) } }
    val micOk = remember(tick, local) { has(ctx, Manifest.permission.RECORD_AUDIO) }
    val writeOk = remember(tick, local) { Settings.System.canWrite(ctx) }
    val overlayOk = remember(tick, local) { Settings.canDrawOverlays(ctx) }
    val a11yOk = remember(tick, local) { a11yOn(ctx) }
    val policyOk = remember(tick, local) { policyOn(ctx) }

    // keep the service running if the user turned it on earlier
    LaunchedEffect(micOk) {
        if (micOk && prefs.serviceOn) {
            try {
                startNexo(ctx, null)
            } catch (e: Exception) {
            }
        }
    }

    // ----- update state -----
    var updMsg by remember { mutableStateOf("") }
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var progress by remember { mutableIntStateOf(-1) }

    fun check() {
        scope.launch {
            updMsg = "كنقلب على تحديث..."
            val r = Updater.latest()
            if (r == null) {
                release = null
                updMsg = "ما قدرتش نتصل (تأكد من الإنترنت)"
            } else if (r.code > BuildConfig.VERSION_CODE) {
                release = r
                updMsg = "كاين تحديث جديد: ${r.tag}"
            } else {
                release = null
                updMsg = "عندك آخر نسخة ✅"
            }
        }
    }
    LaunchedEffect(Unit) { check() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.nexo_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp)),
        )

        // talk button + what NEXO heard / said
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(Accent)
                    .clickable {
                        if (!micOk) {
                            permLauncher.launch(runtimePerms())
                        } else {
                            prefs.serviceOn = true
                            serviceOn = true
                            try {
                                startNexo(ctx, NexoService.ACTION_LISTEN)
                            } catch (e: Exception) {
                                Toast.makeText(ctx, "ما قدرتش نبدا الخدمة", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Text("🎙️", fontSize = 40.sp) }
            Spacer(Modifier.height(8.dp))
            Text(status, color = Accent2, fontWeight = FontWeight.Bold)
            if (heard.isNotBlank()) Text("سمعت: $heard", color = Dim, fontSize = 13.sp)
            if (reply.isNotBlank()) Text("NEXO: $reply", color = Color.White, fontSize = 14.sp)
        }

        // switches
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الخدمة الدائمة (أيقونة فالإشعارات)", color = Color.White, fontSize = 14.sp)
                    Text("ضرورية لضغطتين على زر رفع الصوت", color = Dim, fontSize = 12.sp)
                }
                Switch(checked = serviceOn, onCheckedChange = { on ->
                    if (on && !micOk) {
                        permLauncher.launch(runtimePerms())
                    } else {
                        serviceOn = on
                        prefs.serviceOn = on
                        if (on) {
                            try {
                                startNexo(ctx, null)
                            } catch (e: Exception) {
                            }
                        } else {
                            if (wakeOn) {
                                wakeOn = false
                                prefs.wakeOn = false
                            }
                            ctx.stopService(Intent(ctx, NexoService::class.java))
                        }
                    }
                })
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("النداء بالسمية: «نيكسو»", color = Color.White, fontSize = 14.sp)
                    Text("تجريبي، كياكل البطارية لأنو كيسمع طول الوقت", color = Dim, fontSize = 12.sp)
                }
                Switch(checked = wakeOn, onCheckedChange = { on ->
                    if (on && !micOk) {
                        permLauncher.launch(runtimePerms())
                    } else {
                        wakeOn = on
                        prefs.wakeOn = on
                        if (on) {
                            serviceOn = true
                            prefs.serviceOn = true
                        }
                        try {
                            startNexo(ctx, if (on) NexoService.ACTION_WAKE_ON else NexoService.ACTION_WAKE_OFF)
                        } catch (e: Exception) {
                        }
                    }
                })
            }
        }

        // setup checklist
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(16.dp)) {
            Text("الإعداد", color = Color.White, fontWeight = FontWeight.Bold)
            SetupRow("الأذونات (ميكرو، إشعارات، جهات الاتصال، مكالمات، رسائل)", allRuntime, "عطي") {
                permLauncher.launch(runtimePerms())
            }
            SetupRow("تعديل إعدادات النظام (السطوع)", writeOk, "عطي") {
                openSettings(ctx, Settings.ACTION_MANAGE_WRITE_SETTINGS, true)
            }
            SetupRow("الظهور فوق التطبيقات (باش يحل التطبيقات من الخلفية)", overlayOk, "عطي") {
                openSettings(ctx, Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true)
            }
            SetupRow("إمكانية الوصول (الضغط على الشاشة، ريلز أوتو، رجوع، قفل...)", a11yOk, "فعل") {
                openSettings(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS, false)
            }
            SetupRow("عدم الإزعاج (باش يخدم الصامت الكامل)", policyOk, "عطي") {
                openSettings(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, false)
            }
            TextButton(onClick = { openXiaomiPopup(ctx) }) {
                Text("Xiaomi: سمح بالنوافذ المنبثقة فالخلفية (باش تبان التطبيقات)", fontSize = 12.sp)
            }
            if (!a11yOk) {
                Text(
                    "إلى ما قدرتيش تفعلها: ادخل لمعلومات التطبيق NEXO، ضغط على ⋮ فوق وسمح بـ «الإعدادات المقيدة»، من بعد رجع وفعلها.",
                    color = Dim, fontSize = 12.sp,
                )
                TextButton(onClick = { openSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true) }) {
                    Text("فتح معلومات التطبيق")
                }
            }
        }

        // update card
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(16.dp)) {
            Text("التحديث (النسخة ${BuildConfig.VERSION_NAME})", color = Color.White, fontWeight = FontWeight.Bold)
            if (updMsg.isNotBlank()) Text(updMsg, color = Dim, fontSize = 13.sp)
            if (progress in 0..99) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { check() }) { Text("بحث عن تحديث") }
                val r = release
                if (r != null) {
                    Button(onClick = {
                        scope.launch {
                            progress = 0
                            val f = Updater.download(ctx, r.apkUrl) { p -> progress = p }
                            progress = -1
                            if (f == null) {
                                updMsg = "فشل التحميل، عاود"
                            } else if (!Updater.install(ctx, f)) {
                                updMsg = "سمح لـ NEXO بتثبيت التطبيقات، ورجع وعاود الضغط"
                            }
                        }
                    }) { Text("حمّل وركّب") }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ---------------------------------------------------------------- Dictionary

private fun describe(w: Word): String = when (w.k) {
    K.VERB -> "فعل ← " + (Tokens.verbs.firstOrNull { it.first == w.t }?.second ?: w.t)
    K.OBJ -> "شيء ← " + (Tokens.objs.firstOrNull { it.first == w.t }?.second ?: w.t)
    K.APP -> "تطبيق ← " + w.t
    K.NUM -> "رقم ← " + w.t
    K.UNIT -> "وحدة ← " + w.t
    K.YES -> "نعم"
    K.NO -> "لا"
    K.PM -> "مساء"
    K.AM -> "صباح"
    K.FRAC -> "جزء ← " + w.t
    K.MINUS -> "إلا (ناقص)"
    K.DIR -> "اتجاه ← " + (Tokens.dirs.firstOrNull { it.first == w.t }?.second ?: w.t)
    K.SKIP -> "كلمة كنتجاهلها"
    else -> w.k + " ← " + w.t
}

@Composable
private fun DictTab() {
    val ctx = LocalContext.current
    val store = remember { DictStore(ctx) }
    var words by remember { mutableStateOf(store.load()) }
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }

    val shown = remember(words, query) {
        if (query.isBlank()) words else {
            val q = Norm.text(query)
            words.filter { Norm.text(it.w).contains(q) || describe(it).contains(query) }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("قاموس NEXO (${words.size} كلمة)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("قلب فالكلمات") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            Button(onClick = { showAdd = true }) { Text("➕ زيد كلمة") }
            OutlinedButton(onClick = { showImport = true }) { Text("📥 استيراد") }
            OutlinedButton(onClick = { confirmReset = true }) { Text("رجّع الافتراضي") }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown) { w ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(w.w, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(describe(w), color = Dim, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        words = words - w
                        store.save(words)
                    }) { Text("حذف", color = Color(0xFFFF8A80)) }
                }
            }
        }
    }

    if (showAdd) {
        AddWordDialog(
            onAdd = { nw ->
                words = words + nw
                store.save(words)
                showAdd = false
            },
            onDismiss = { showAdd = false },
        )
    }
    if (showImport) {
        var pasted by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("استيراد كلمات") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("لصق أسطر بهاد الشكل (كل سطر كلمة):\nكلمة|النوع|الرمز\nمثال: قادلي|verb|DO", color = Dim, fontSize = 12.sp)
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pasted.isNotBlank(),
                    onClick = {
                        val (added, skipped) = store.importText(pasted)
                        words = store.load()
                        Toast.makeText(ctx, "تزادو $added كلمة، وتجاهلت $skipped سطر", Toast.LENGTH_LONG).show()
                        showImport = false
                    },
                ) { Text("استورد") }
            },
            dismissButton = { TextButton(onClick = { showImport = false }) { Text("إلغاء") } },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("ترجيع القاموس؟") },
            text = { Text("غادي تتمسح الكلمات لي زدتي، ويرجع القاموس الافتراضي.") },
            confirmButton = {
                TextButton(onClick = {
                    words = store.reset()
                    confirmReset = false
                }) { Text("ايه، رجّع") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("لا") } },
        )
    }
}

@Composable
private fun AddWordDialog(onAdd: (Word) -> Unit, onDismiss: () -> Unit, initial: String = "") {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    var kind by remember { mutableStateOf(K.VERB) }
    var token by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { Apps.load(ctx, emptyList()).sortedBy { it.label.lowercase() } }
    }

    val options: List<Pair<String, String>> = when (kind) {
        K.VERB -> Tokens.verbs
        K.OBJ -> Tokens.objs
        else -> apps.map { it.pkg to it.label }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("زيد كلمة جديدة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("الكلمة (كيما كتنطقها)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((k, label) in listOf(K.VERB to "فعل", K.OBJ to "شيء", K.APP to "تطبيق")) {
                        val sel = kind == k
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) Accent else Card)
                                .clickable {
                                    kind = k
                                    token = ""
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) { Text(label, color = Color.White, fontSize = 13.sp) }
                    }
                }
                Text("المعنى:", color = Dim, fontSize = 12.sp)
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(options) { (tk, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { token = tk }
                                .background(if (token == tk) Accent.copy(alpha = 0.35f) else Color.Transparent)
                                .padding(8.dp),
                        ) { Text(label, color = Color.White, fontSize = 13.sp) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank() && token.isNotBlank(),
                onClick = { onAdd(Word(text.trim(), kind, token)) },
            ) { Text("زيد") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

// ---------------------------------------------------------------- Settings

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Accent else Color(0xFF2A2447))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(label, color = Color.White, fontSize = 13.sp) }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun SettingsTab(tick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val store = remember { DictStore(ctx) }
    var bubbleOn by remember { mutableStateOf(prefs.bubbleOn) }
    var talk by remember { mutableIntStateOf(prefs.talkLevel) }
    var sens by remember { mutableIntStateOf(prefs.wakeSens) }
    var reelsMax by remember { mutableIntStateOf(prefs.reelsMax) }
    var unknown by remember(tick) { mutableStateOf(UnknownLog.list(ctx)) }
    var teach by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("الإعدادات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)

        Section("الأيقونة العائمة") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("وريها فوق كل التطبيقات", color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = bubbleOn, onCheckedChange = { on ->
                    if (on && !Settings.canDrawOverlays(ctx)) {
                        Toast.makeText(ctx, "عطي إذن «الظهور فوق التطبيقات» أولا", Toast.LENGTH_LONG).show()
                        openSettings(ctx, Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true)
                        return@Switch
                    }
                    if (!has(ctx, Manifest.permission.RECORD_AUDIO)) {
                        Toast.makeText(ctx, "عطي إذن الميكروفون من الرئيسية أولا", Toast.LENGTH_LONG).show()
                        return@Switch
                    }
                    bubbleOn = on
                    prefs.bubbleOn = on
                    if (on) prefs.serviceOn = true
                    try {
                        startNexo(ctx, if (on) NexoService.ACTION_BUBBLE_ON else NexoService.ACTION_BUBBLE_OFF)
                    } catch (e: Exception) {
                    }
                })
            }
            Text("ضغطة = كيسمعك. ضغطة طويلة = وقف كلشي. جرها لأي بلاصة.", color = Dim, fontSize = 12.sp)
        }

        Section("واش NEXO يهضر؟") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("صامت (غير للأسئلة)", talk == 0) {
                    talk = 0
                    prefs.talkLevel = 0
                }
                Chip("يهضر ديما", talk == 1) {
                    talk = 1
                    prefs.talkLevel = 1
                }
            }
            Text("فالوضع الصامت كتحس غير باهتزاز خفيف ملي كيتنفذ الأمر.", color = Dim, fontSize = 12.sp)
        }

        Section("حساسية نداء «نيكسو»") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((i, l) in listOf("صارمة", "عادية", "مرنة").withIndex()) {
                    Chip(l, sens == i) {
                        sens = i
                        prefs.wakeSens = i
                    }
                }
            }
        }

        Section("ريلز أوتو: أقصى وقت للفيديو") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (sec in listOf(15, 30, 45, 60)) {
                    Chip("$sec ث", reelsMax == sec) {
                        reelsMax = sec
                        prefs.reelsMax = sec
                    }
                }
            }
        }

        Section("جمل ما فهمتهاش (${unknown.size})") {
            if (unknown.isEmpty()) {
                Text("ما كاين والو. كل شي تفهم 👌", color = Dim, fontSize = 13.sp)
            } else {
                for (u in unknown) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(u, color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
                        TextButton(onClick = { teach = u }) { Text("علّمني") }
                    }
                }
                TextButton(onClick = {
                    UnknownLog.clear(ctx)
                    unknown = emptyList()
                }) { Text("مسح اللائحة", color = Color(0xFFFF8A80)) }
            }
        }
    }

    val t = teach
    if (t != null) {
        AddWordDialog(
            initial = t,
            onAdd = { nw ->
                store.save(store.load() + nw)
                UnknownLog.remove(ctx, t)
                unknown = UnknownLog.list(ctx)
                teach = null
                Toast.makeText(ctx, "تعلمت: ${nw.w}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { teach = null },
        )
    }
}

// ---------------------------------------------------------------- Help

@Composable
private fun HelpTab() {
    val tips = listOf(
        "كيفاش نهضر مع NEXO" to "ضغط على الأيقونة العائمة (اللوغو)، أو ضغطتين بسرعة على رفع الصوت، أو ضغط على الإشعار، أو الميكرو فالتطبيق، أو قول «نيكسو» (إلى فعلتي النداء). ملي كيسمعك كتحس باهتزاز خفيف وكتدور موجات حول الأيقونة.",
        "الأيقونة العائمة" to "جرها لأي بلاصة. كتولي 60% شفافة بعد 10 ثواني. ضغطة طويلة عليها = وقف كلشي (ريلز أوتو، الكلام).",
        "أوامر بلا كلام" to "الأوامر البسيطة (فلاش، صوت، موسيقى، رجوع...) كتتنفذ بلا ما NEXO يهضر، غير اهتزاز خفيف. كيهضر غير فالأسئلة والمعلومات والأخطاء. تقدر تبدل هادشي من الإعدادات.",
        "أمثلة" to "• حل واتساب (كيبان قدامك)\n• شعل الفلاش / طفي الفلاش\n• طلع الصوت / الصوت خمسين\n• بلاي / بوزي / الجاي / الي قبل\n• صامت / اهتزاز / طفي الصامت / لا تزعج\n• شعل الويفي / طفي البلوتوث / شعل الهوتسبوت\n• فيقني على سبعة ونص\n• المؤقت عشر دقايق\n• عيط لفلان / كتب رسالة لفلان\n• شحال فالساعة؟ / شحال فالبطارية؟\n• رجع / الرئيسية / قفل الشاشة / سكرين شوت\n• قلب على الطقس فمراكش (كيحتاج إنترنت)",
        "التحكم فالشاشة" to "• ضغط على [اسم الزر]  مثال: ضغط على بحث\n• سكرول لتحت / سكرول لفوق / سحب يمين\n• اكتب [النص]  (فالخانة المفتوحة)\nالأزرار الخطيرة (حذف، دفع، شراء، إرسال...) كيسولك «هل أنت متأكد؟» قبل.",
        "ريلز أوتو" to "حل إنستغرام (ولا تيك توك، يوتيوب شورتس، فيسبوك ريلز) ومن بعد قول «ريلز اوتو». كيدوز للريل الجاي وحدو ملي يسالي الفيديو (كيكتشف الإعادة)، وبحد أقصى 30 ثانية للفيديو، وكيتخطى الإعلانات. «وقف» أو ضغطة طويلة على الأيقونة باش توقفو. «الجاي» و«الي قبل» كيخدمو بيديك.",
        "أوامر كتحتاج إنترنت" to "البحث، يوتيوب، وواتساب. إلى ما كانش إنترنت كيقول ليك.",
        "الواي فاي والبلوتوث والداتا" to "كيحل اللوحة وكيضغط على الزر بوحدو (كيحتاج إمكانية الوصول). إلى ما لقاش الزر كيحل ليك اللوحة وانت تضغط.",
        "هواتف Xiaomi" to "فإعدادات التطبيق، خليه «بدون قيود» فالبطارية وفعل «Autostart»، وسمح بـ «Display pop-up windows while running in the background». كاين زر لهادشي فالرئيسية.",
        "بعد كل تحديث" to "إلى ما خدمتش ميزة جديدة (الضغط على الشاشة، ريلز أوتو): ادخل لإمكانية الوصول، طفي NEXO وشعلو مرة وحدة.",
        "القاموس" to "من تبويب القاموس زيد أي كلمة دارجة وعطيها معنى، أو استورد لائحة. مثلا: «قادلي» = دير. الجمل اللي ما فهمهاش كتلقاها فالإعدادات، وتقدر تعلمها.",
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for ((t, b) in tips) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(14.dp)) {
                Text(t, color = Accent2, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(b, color = Color.White, fontSize = 13.sp)
            }
        }
    }
}
