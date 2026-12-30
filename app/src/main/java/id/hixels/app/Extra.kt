@file:OptIn(ExperimentalMaterial3Api::class)
package id.hixels.app

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import coil.compose.AsyncImage
import kotlin.math.*
import kotlinx.coroutines.*
import org.json.JSONObject

private fun l(lang: String, id: String, en: String) = if (lang == "id") id else en
private val grad = Brush.linearGradient(listOf(Color(0xFF5B2CF0), Color(0xFF00B8E0)))

@Composable
fun Shelf(title: String, list: List<App>, lang: String, open: (App) -> Unit, more: () -> Unit) {
    Column {
        Title(title, more)
        LazyHorizontalGrid(GridCells.Fixed(2), Modifier.height(164.dp)) {
            items(list, key = { it.id }) { AppRow(it, lang, Modifier.width(300.dp), open) }
        }
    }
}

@Composable
fun Categories(cats: List<String>, chip: String, lang: String, newest: () -> Unit, pick: (String) -> Unit) {
    var sheet by remember { mutableStateOf(false) }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Chip("▦", false) { sheet = true } }
        item { Chip(t("all", lang), chip == "all") { pick("all") } }
        item { Chip("✨ " + t("new", lang), false, newest) }
        items(cats) { c -> Chip(tr(c, lang), chip == c) { pick(c) } }
    }
    if (sheet) ModalBottomSheet({ sheet = false }) {
        LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(listOf("all") + cats) { c ->
                val hue = (c.hashCode() and 0xffff) % 360f
                Box(Modifier.height(72.dp).bounce { pick(c); sheet = false }.clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color.hsv(hue, .7f, .65f), Color.hsv((hue + 45) % 360, .7f, .45f))))
                    .padding(14.dp), contentAlignment = Alignment.BottomStart) {
                    Text(if (c == "all") t("all", lang) else tr(c, lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private var meme: Pair<String, String>? = null

@Composable
fun MemeBanner(lang: String) {
    var next by remember { mutableIntStateOf(0) }
    val shown by produceState(meme, next) {
        if (meme == null || next > 0) runCatching {
            withContext(Dispatchers.IO) {
                val j = JSONObject(java.net.URL("https://meme-api.com/gimme/ProgrammerHumor").readText())
                if (!j.getBoolean("nsfw") && !j.getBoolean("spoiler")) meme = j.getString("url") to j.getString("title")
            }
        }
        value = meme
    }
    Box(Modifier.padding(16.dp).fillMaxWidth().height(220.dp).bounce { next++ }.clip(RoundedCornerShape(24.dp)).background(grad)) {
        shown?.let { AsyncImage(it.first, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        Text(shown?.let { "${it.second} · r/ProgrammerHumor" } ?: t("banner", lang),
            Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0x99000000)).padding(12.dp),
            color = Color.White, maxLines = 2, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun Gallery(shots: List<String>) {
    if (shots.isEmpty()) return
    var zoom by remember { mutableStateOf<String?>(null) }
    val state = rememberLazyListState()
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(shots) { i, url ->
            var ratio by remember { mutableFloatStateOf(.5f) }
            val w = if (ratio > 1) 320.dp else 380.dp * ratio
            AsyncImage(url, null, Modifier.size(w, w / ratio).graphicsLayer {
                val info = state.layoutInfo
                val item = info.visibleItemsInfo.firstOrNull { it.index == i }
                val far = if (item == null) 1f else
                    (abs(item.offset + item.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f) / item.size).coerceAtMost(1f)
                scaleX = 1f - .08f * far; scaleY = scaleX
            }.clip(RoundedCornerShape(18.dp)).clickable { zoom = url },
                onSuccess = { val d = it.result.drawable; ratio = d.intrinsicWidth.toFloat() / d.intrinsicHeight.coerceAtLeast(1) })
        }
    }
    zoom?.let { url ->
        Dialog({ zoom = null }, DialogProperties(usePlatformDefaultWidth = false)) {
            var s by remember { mutableFloatStateOf(1f) }
            var x by remember { mutableFloatStateOf(0f) }
            var y by remember { mutableFloatStateOf(0f) }
            AsyncImage(url, null, Modifier.fillMaxSize().background(Color.Black).clickable { zoom = null }.pointerInput(Unit) {
                detectTransformGestures { _, pan, z, _ ->
                    s = (s * z).coerceIn(1f, 5f)
                    x = if (s == 1f) 0f else x + pan.x; y = if (s == 1f) 0f else y + pan.y
                }
            }.graphicsLayer { scaleX = s; scaleY = s; translationX = x; translationY = y })
        }
    }
}

@Composable
fun AntiCard(anti: List<String>, lang: String) {
    if (anti.isEmpty()) return
    Column(Modifier.padding(16.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x33FFB020)).padding(16.dp)) {
        Text("⚠ Anti-Features", color = Color(0xFFFFC24B), fontWeight = FontWeight.Bold)
        anti.forEach { Text("• " + tr(it.replace(Regex("(?<=[a-z])(?=[A-Z])"), " "), lang)) }
    }
}

@Composable
fun Confirm(kind: String, id: String, anti: List<String>, lang: String, close: () -> Unit, install: () -> Unit) {
    val ctx = LocalContext.current
    val down = kind == "down"
    AlertDialog(close,
        title = { Text(if (down) "Downgrade" else "⚠ Anti-Features") },
        text = { Text(if (down) l(lang, "Android menolak menimpa dengan versi lama. Uninstall dulu (data aplikasi terhapus), lalu tekan Pasang lagi.",
            "Android blocks downgrades. Uninstall first (app data is erased), then press Install again.") else anti.joinToString()) },
        confirmButton = {
            TextButton({
                if (down) { close(); ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$id"))) } else install()
            }) { Text(if (down) "Uninstall" else t("install", lang)) }
        },
        dismissButton = { TextButton(close) { Text("✕") } })
}

@Composable
fun Changelog(a: App, lang: String, close: () -> Unit, go: () -> Unit) {
    ModalBottomSheet(close) {
        Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
            Text("${a.name.local(lang)} ${a.versions[0].name}", style = MaterialTheme.typography.titleLarge)
            val notes = a.versions[0].notes
            Text(if (notes == "") l(lang, "Pengembang tidak menulis catatan perubahan.", "No release notes.") else tr(notes, lang),
                Modifier.padding(vertical = 16.dp))
            Button(go, Modifier.fillMaxWidth()) { Text("Update") }
        }
    }
}

@Composable
fun LoadingPanel(p: Progress, lang: String) {
    val spin by rememberInfiniteTransition(label = "").animateFloat(0f, 360f,
        infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "")
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.width(280.dp).clip(RoundedCornerShape(32.dp)).background(Color(0xFF27272A)).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Canvas(Modifier.size(84.dp)) {
                val path = Path()
                val end = ((p.fraction ?: .8f) * 360).toInt().coerceAtLeast(20)
                for (deg in 0..end) {
                    val a = Math.toRadians((deg + spin).toDouble())
                    val r = size.minDimension / 2 - 8.dp.toPx() + 3.dp.toPx() * sin(a * 10).toFloat()
                    val x = center.x + r * cos(a).toFloat(); val y = center.y + r * sin(a).toFloat()
                    if (deg == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Color(0xFF557CFF), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            }
            Text("${t(p.key, lang)} ${p.detail}", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Item(icon: ImageVector, tint: Color, title: String, sub: String = "", click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (sub != "") Text(sub, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Text("›", color = Color.Gray, fontSize = 22.sp)
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(16.dp, 6.dp).fillMaxWidth()
    .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant).animateContentSize(), content = content)

@Composable
fun Settings(lang: String, style: Style, hide: Boolean, setLang: (String) -> Unit, setStyle: (Style) -> Unit,
             setHide: (Boolean) -> Unit, refresh: () -> Unit) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf("") }
    fun toggle(k: String) { open = if (open == k) "" else k }
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
        Title(t("settings", lang))
        Box(Modifier.padding(16.dp, 6.dp).fillMaxWidth().height(300.dp).clip(RoundedCornerShape(28.dp))) {
            Image(painterResource(R.drawable.credit), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC101014)))))
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                Text("HixelS $version", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                Text("By Navt · @navt.ooh", color = Color.White)
                Text("Art: tuanzioo", style = MaterialTheme.typography.labelSmall, color = Color.LightGray)
            }
        }
        Card {
            Item(Icons.Rounded.Palette, Color(0xFFFF7A45), l(lang, "Tema", "Theme"), style.label) { toggle("theme") }
            if (open == "theme") Style.entries.forEach { s -> Chip(s.label, s == style) { setStyle(s) } }
            Item(Icons.Rounded.Language, Color(0xFFFF5C9A), l(lang, "Bahasa", "Language"), languages[lang]!!) { toggle("lang") }
            if (open == "lang") languages.forEach { (k, v) -> Chip(v, k == lang) { setLang(k) } }
        }
        Card {
            Item(Icons.Rounded.Shield, Color(0xFFFFC24B), l(lang, "Sembunyikan Anti-Features", "Hide Anti-Features"),
                if (hide) "ON" else "OFF") { setHide(!hide) }
            Item(Icons.Rounded.Refresh, Color(0xFF3D9BFF), t("refresh", lang), click = refresh)
        }
        Card {
            Item(Icons.Rounded.History, Color(0xFF2FCB86), l(lang, "Log pembaruan HixelS", "HixelS changelog")) { toggle("log") }
            if (open == "log") Text("0.4: galeri sesuai rasio + zoom, filter pencarian, Anti-Features, catatan update, meme, build rilis.\n" +
                "0.3: UI baru, koleksi, wishlist.\n0.2: ikon baru, loading, terjemahan online.\n0.1: versi pertama.", Modifier.padding(16.dp))
        }
    }
}

@Composable
fun SearchPage(apps: List<App>, lang: String, open: (App) -> Unit) {
    var q by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    var license by remember { mutableStateOf("") }
    var small by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf(false) }
    val cats = remember(apps) { apps.flatMap { it.categories }.distinct().sorted() }
    val found = remember(apps, q, cat, license, small, recent, lang) {
        val since = System.currentTimeMillis() - 30L * 86400000
        apps.filter {
            (cat == "" || cat in it.categories) && it.license.startsWith(license) &&
                (!small || it.versions[0].size < 20L * 1048576) && (!recent || it.updated > since) &&
                (it.name.local(lang).contains(q, true) || it.summary.local(lang).contains(q, true))
        }
    }
    Column {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(16.dp, 12.dp),
            placeholder = { Text(t("search", lang)) }, singleLine = true, shape = CircleShape)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("< 20 MB", small) { small = !small } }
            item { Chip(l(lang, "30 hari terakhir", "Last 30 days"), recent) { recent = !recent } }
            items(listOf("GPL", "Apache", "MIT")) { Chip(it, license == it) { license = if (license == it) "" else it } }
        }
        LazyRow(contentPadding = PaddingValues(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats) { c -> Chip(tr(c, lang), cat == c) { cat = if (cat == c) "" else c } }
        }
        AppList("${found.size}", found, lang, open)
    }
}
