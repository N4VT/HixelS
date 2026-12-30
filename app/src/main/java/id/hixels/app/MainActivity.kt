package id.hixels.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Html
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import coil.compose.AsyncImage
import kotlin.math.*
import kotlinx.coroutines.*

private var resumed by mutableIntStateOf(0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(0), navigationBarStyle = SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        setContent { Root() }
    }
    override fun onResume() { super.onResume(); resumed++ }
}

@Composable
fun Modifier.bounce(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) .92f else 1f, spring(dampingRatio = .5f), label = "")
    return graphicsLayer { scaleX = s; scaleY = s }.clickable(source, null, onClick = onClick)
}

@Composable
fun tr(text: String, lang: String): String {
    val out by produceState(text, text, lang) {
        value = text
        if (lang != "en" && text.isNotBlank()) value = try { translate(text, lang) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { text }
    }
    return out
}

@Composable
fun Title(text: String, more: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(16.dp, 20.dp, 16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (more != null) Text("›", Modifier.bounce(more).padding(horizontal = 8.dp), fontSize = 26.sp)
    }
}

@Composable
fun AppRow(a: App, lang: String, modifier: Modifier = Modifier.fillMaxWidth(), open: (App) -> Unit) {
    Row(modifier.bounce { open(a) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(a.icon, null, Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.padding(start = 12.dp)) {
            Text(a.name.local(lang), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val native = a.summary.keys.any { "$it".startsWith(lang) }
            Text(if (native) a.summary.local(lang) else tr(a.summary.local(lang), lang), maxLines = 2,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
}

@Composable
fun AppList(title: String, apps: List<App>, lang: String, open: (App) -> Unit, header: @Composable () -> Unit = {}) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
        item { Title(title); header() }
        if (apps.isEmpty()) item { Text(t("empty", lang), Modifier.padding(16.dp), color = Color.Gray) }
        items(apps, key = { it.id }) { AppRow(it, lang, open = open) }
    }
}

@Composable
fun Chip(text: String, on: Boolean, pick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Text(text, Modifier.bounce(pick).clip(CircleShape).background(if (on) c.primary else c.surfaceVariant)
        .padding(18.dp, 9.dp), style = MaterialTheme.typography.labelLarge)
}

@Composable
fun NavBar(tab: Int, select: (Int) -> Unit, modifier: Modifier) {
    val icons = listOf(Icons.Rounded.Home, Icons.Rounded.VideoLibrary, Icons.Rounded.Settings)
    val c = MaterialTheme.colorScheme
    var drag by remember { mutableStateOf<Float?>(null) }
    val rest by animateFloatAsState(tab.coerceAtMost(2).toFloat(), spring(dampingRatio = .7f), label = "")
    val latest by rememberUpdatedState(tab)
    val pick by rememberUpdatedState(select)
    Row(modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.clip(CircleShape).background(c.surfaceVariant.compositeOver(c.background)).padding(5.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = latest.coerceAtMost(2).toFloat() },
                    onDragEnd = { drag?.let { pick(it.roundToInt()) }; drag = null },
                    onDragCancel = { drag = null }
                ) { _, dx -> drag = ((drag ?: 0f) + dx / 72.dp.toPx()).coerceIn(0f, 2f) }
            }) {
            val grow by animateFloatAsState(if (drag != null) 1.08f else 1f, label = "")
            if (tab < 3) Box(Modifier.offset(x = 72.dp * (drag ?: rest)).size(72.dp, 52.dp)
                .graphicsLayer { scaleX = grow; scaleY = grow }.clip(CircleShape).background(Color(0x22FFFFFF)))
            Row {
                icons.forEachIndexed { i, icon ->
                    Box(Modifier.size(72.dp, 52.dp).bounce { select(i) }, contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = if (tab == i) Color.White else Color.Gray)
                    }
                }
            }
        }
        Box(Modifier.size(62.dp).bounce { select(3) }.clip(CircleShape)
            .background(if (tab == 3) c.primary else c.surfaceVariant.compositeOver(c.background)),
            contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Search, null) }
    }
}

@Composable
fun Root() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(prefs.getString("lang", "id")!!) }
    var style by remember { mutableStateOf(Style.valueOf(prefs.getString("theme", "HIXEL")!!)) }
    var wish by remember { mutableStateOf(prefs.getStringSet("wish", emptySet())!!.toSet()) }
    var apps by remember { mutableStateOf(emptyList<App>()) }
    var progress by remember { mutableStateOf<Progress?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<App?>(null) }
    var page by remember { mutableStateOf("") }
    var chip by remember { mutableStateOf("all") }
    var shelf by remember { mutableStateOf("installed") }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(reload) {
        failed = false
        try { apps = withContext(Dispatchers.IO) { loadApps(ctx, reload > 0) { progress = it } } }
        catch (e: Exception) { failed = true }
        progress = null
    }
    val installed = remember(resumed) {
        ctx.packageManager.getInstalledPackages(0).associate { it.packageName to PackageInfoCompat.getLongVersionCode(it) }
    }
    val open: (App) -> Unit = { selected = it }
    val go: (Int) -> Unit = { tab = it; page = ""; selected = null }
    BackHandler(selected != null || page != "" || tab != 0) {
        if (selected != null) selected = null else if (page != "") page = "" else tab = 0
    }

    AppTheme(style) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            val app = selected
            if (app != null) key(app.id) {
                Detail(app, lang, installed.containsKey(app.id), app.id in wish, {
                    wish = if (app.id in wish) wish - app.id else wish + app.id
                    prefs.edit().putStringSet("wish", wish).apply()
                }) { selected = null }
            } else if (page == "updates") {
                AppList(t("updates", lang), apps.filter { a -> installed[a.id]?.let { it < a.versions[0].code } == true }, lang, open)
            } else if (page != "") {
                AppList(t(page, lang), apps.sortedByDescending { if (page == "new") it.added else it.updated }.take(100), lang, open)
            } else when (tab) {
                0 -> {
                    val cats = remember(apps) { apps.flatMap { it.categories }.distinct().sorted() }
                    val pool = remember(apps, chip) { if (chip == "all") apps else apps.filter { chip in it.categories } }
                    val rec = remember(pool) { pool.filter { it.shots.isNotEmpty() }.shuffled().take(12) }
                    val fresh = remember(pool) { pool.sortedByDescending { it.added }.take(12) }
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
                        Row(Modifier.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))) {
                                Image(painterResource(R.drawable.ic_art), null, Modifier.graphicsLayer { scaleX = 1.4f; scaleY = 1.4f })
                            }
                            Image(painterResource(R.drawable.wordmark), "HixelS", Modifier.padding(start = 10.dp).height(24.dp))
                            Spacer(Modifier.weight(1f))
                            IconButton({ tab = 1; shelf = "installed" }) { Icon(Icons.Rounded.Download, null) }
                            IconButton({ page = "updates" }) { Icon(Icons.Rounded.Notifications, null, tint = Color(0xFFFFD43B)) }
                        }
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { Chip(t("all", lang), chip == "all") { chip = "all" } }
                            item { Chip(t("new", lang), false) { page = "new" } }
                            items(cats) { Chip(tr(it, lang), chip == it) { chip = it } }
                        }
                        if (failed) TextButton({ reload++ }) { Text("${t("failed", lang)} · ${t("retry", lang)}") }
                        listOf(Triple("rec", rec, "upd"), Triple("new", fresh, "new")).forEach { (key, list, target) ->
                            Title(t(key, lang)) { page = target }
                            LazyHorizontalGrid(GridCells.Fixed(2), Modifier.height(164.dp)) {
                                items(list, key = { it.id }) { AppRow(it, lang, Modifier.width(300.dp), open) }
                            }
                        }
                        Box(Modifier.padding(16.dp).fillMaxWidth().height(130.dp).clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF4A22F0), Color(0xFF00C8E8)))).padding(20.dp),
                            contentAlignment = Alignment.CenterStart) {
                            Text(t("banner", lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
                1 -> AppList(t("library", lang),
                    apps.filter { if (shelf == "wish") it.id in wish else installed.containsKey(it.id) }, lang, open) {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("installed", "wish").forEach { Chip(t(it, lang), shelf == it) { shelf = it } }
                    }
                }
                2 -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
                    Title(t("settings", lang))
                    val choices = languages.map { (k, v) -> Triple(v, k == lang) { lang = k; prefs.edit().putString("lang", k).apply() } } +
                        Style.entries.map { s -> Triple(s.label, s == style) { style = s; prefs.edit().putString("theme", s.name).apply() } }
                    choices.forEach { (label, on, pick) ->
                        Row(Modifier.fillMaxWidth().clickable { pick() }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(on, { pick() }); Text(label)
                        }
                    }
                    Button({ reload++; tab = 0 }, Modifier.padding(16.dp)) { Text(t("refresh", lang)) }
                }
                else -> Column {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp),
                        placeholder = { Text(t("search", lang)) }, singleLine = true, shape = CircleShape)
                    val found = remember(apps, query, lang) {
                        apps.filter { it.name.local(lang).contains(query, true) || it.summary.local(lang).contains(query, true) }
                    }
                    AppList(t("search", lang), found, lang, open)
                }
            }
            if (selected == null) NavBar(tab, go, Modifier.align(Alignment.BottomCenter))
        }
        progress?.let { p ->
            AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val f = p.fraction
                    if (f != null) CircularProgressIndicator(progress = { f }, Modifier.size(72.dp))
                    else CircularProgressIndicator(Modifier.size(72.dp))
                    Text("${t(p.key, lang)} ${p.detail}")
                }
            })
        }
    }
}

@Composable
fun Detail(app: App, lang: String, installed: Boolean, starred: Boolean, star: () -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ver by remember { mutableStateOf(app.versions[0]) }
    var busy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var translating by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val original = remember(lang) { Html.fromHtml(app.desc.local(lang).replace("\n", "<br>"), Html.FROM_HTML_MODE_COMPACT).toString() }
    val bg = MaterialTheme.colorScheme.background

    fun install() = scope.launch {
        busy = "0%"; error = ""
        try {
            val size = ver.size
            val file = withContext(Dispatchers.IO) {
                fetchApk(ctx, app, ver) { n -> if (size > 0) busy = "${n * 100 / size}%" }
            }
            ctx.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(FileProvider.getUriForFile(ctx, "id.hixels.app.files", file), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = "${t("failed", lang)}: ${e.message}" }
        busy = ""
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.linearGradient(listOf(Color(0xFF2A1A8F), Color(0xFF007A99))))) {
            if (app.banner != "") AsyncImage(app.banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, bg))))
            IconButton(back, Modifier.padding(8.dp).background(Color(0x66000000), CircleShape)) { Icon(Icons.Rounded.ArrowBack, null, tint = Color.White) }
            IconButton(star, Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color(0x66000000), CircleShape)) {
                Icon(if (starred) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, tint = if (starred) Color(0xFFFFD43B) else Color.White)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(app.icon, null, Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)))
            Column(Modifier.padding(start = 14.dp)) {
                Text(app.name.local(lang), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (app.author != "") Text(app.author, color = MaterialTheme.colorScheme.primary)
                Text(app.id, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                Text(ver.name, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Button({ install() }, Modifier.width(180.dp).height(48.dp), enabled = busy == "") { Text(busy.ifEmpty { t("install", lang) }) }
            val launch = ctx.packageManager.getLaunchIntentForPackage(app.id)
            if (installed && launch != null) TextButton({ ctx.startActivity(launch) }) { Text(t("open", lang)) }
            Spacer(Modifier.weight(1f))
            Text("%.1f MB".format(ver.size / 1048576.0), fontWeight = FontWeight.SemiBold)
        }
        if (error != "") Text(error, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
        if (app.shots.isNotEmpty()) {
            val pager = rememberPagerState { app.shots.size }
            HorizontalPager(pager, Modifier.height(420.dp), contentPadding = PaddingValues(horizontal = 80.dp)) { i ->
                AsyncImage(app.shots[i], null, Modifier.fillMaxSize().graphicsLayer {
                    val s = 1f - .12f * abs(pager.getOffsetDistanceInPages(i)).coerceAtMost(1f)
                    scaleX = s; scaleY = s
                }.clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Fit)
            }
        }
        Row(Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("about", lang), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (lang != "en") {
                Text(t("translate", lang), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelMedium)
                Switch(translating, { translating = it })
            }
        }
        Text(if (translating) tr(original, lang) else original, Modifier.padding(horizontal = 16.dp).animateContentSize(),
            maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, color = Color.LightGray)
        if (!expanded) TextButton({ expanded = true }, Modifier.align(Alignment.CenterHorizontally)) { Text(t("more", lang)) }
        Title(t("versions", lang))
        app.versions.forEach { v ->
            Row(Modifier.fillMaxWidth().clickable(enabled = busy == "") { ver = v }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(v == ver, null, Modifier.padding(8.dp))
                Text(v.name, Modifier.weight(1f))
                Text("%.1f MB".format(v.size / 1048576.0), Modifier.padding(end = 8.dp), color = Color.Gray)
            }
        }
    }
}
