package id.hixels.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Html
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Root() }
    }
}

@Composable
fun Root() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(prefs.getString("lang", "id")!!) }
    var style by remember { mutableStateOf(Style.valueOf(prefs.getString("style", "YOU")!!)) }
    var apps by remember { mutableStateOf(emptyList<App>()) }
    var status by remember { mutableStateOf("loading") }
    var progress by remember { mutableStateOf<Progress?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<App?>(null) }
    var settings by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        status = "loading"
        status = try {
            apps = withContext(Dispatchers.IO) { loadApps(ctx, reload > 0) { progress = it } }; ""
        } catch (e: Exception) { "failed" }
        progress = null
    }
    BackHandler(selected != null || settings) { selected = null; settings = false }

    AppTheme(style) {
        Column(Modifier.safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.wordmark), "HixelS", Modifier.height(30.dp))
                Spacer(Modifier.weight(1f))
                TextButton({ settings = !settings; selected = null }) { Text(t(if (settings) "back" else "settings", lang)) }
            }
            val app = selected
            if (settings) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    languages.forEach { (code, label) ->
                        Choice(label, code == lang) { lang = code; prefs.edit().putString("lang", code).apply() }
                    }
                    HorizontalDivider()
                    Style.entries.forEach { s ->
                        Choice(s.label, s == style) { style = s; prefs.edit().putString("style", s.name).apply() }
                    }
                    Button({ reload++; settings = false }, enabled = status != "loading") { Text(t("refresh", lang)) }
                }
            } else if (app != null) {
                key(app.id, lang) { Detail(app, lang, style) { selected = null } }
            } else {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(t("search", lang)) }, singleLine = true)
                if (status == "failed") Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("failed", lang)); TextButton({ reload++ }) { Text(t("retry", lang)) }
                }
                val shown = remember(apps, query, lang) {
                    apps.filter { it.name.local(lang).contains(query, true) || it.summary.local(lang).contains(query, true) }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.id }) { a ->
                        Panel(style, Modifier.clickable { selected = a }) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AsyncImage(a.iconUrl(lang), null, Modifier.size(48.dp))
                                Column {
                                    Text(a.name.local(lang), style = MaterialTheme.typography.titleMedium)
                                    val source = a.summary.local(lang)
                                    val summary by produceState(source, a.id, lang, source) {
                                        value = source
                                        if (source.isNotBlank() && lang != "en" && a.summary.keys.none { "$it".startsWith(lang) })
                                            value = try { translate(source, lang) }
                                                catch (e: CancellationException) { throw e }
                                                catch (e: Exception) { source }
                                    }
                                    Text(summary, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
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
fun Choice(label: String, on: Boolean, pick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = pick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(on, pick); Text(label)
    }
}

@Composable
fun Detail(app: App, lang: String, style: Style, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val original = remember { Html.fromHtml(app.desc.local(lang).replace("\n", "<br>"), Html.FROM_HTML_MODE_COMPACT).toString() }
    // Terjemahan hanya jika deskripsi resmi dalam bahasa pilihan tidak ada
    val native = app.desc.keys.any { "$it".startsWith(lang) }
    var translated by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun run(block: suspend () -> Unit) = scope.launch {
        busy = true; error = ""
        try { block() } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = "${t("failed", lang)}: ${e.message}" }
        busy = false
    }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(back) { Text(t("back", lang)) }
        Text(app.name.local(lang), style = MaterialTheme.typography.headlineMedium)
        Text("${app.version}  (${app.id})")
        Button(enabled = !busy, onClick = {
            run {
                val file = withContext(Dispatchers.IO) { fetchApk(ctx, app) }
                val uri = FileProvider.getUriForFile(ctx, "id.hixels.app.files", file)
                ctx.startActivity(Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        }) { Text(t("install", lang)) }
        if (!native && lang != "en") OutlinedButton(enabled = !busy, onClick = {
            if (translated != null) translated = null
            else run { translated = translate(original, lang) }
        }) { Text(t(if (translated == null) "translate" else "original", lang)) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotEmpty()) Text(error)
        Panel(style) { Text(translated ?: original, Modifier.padding(16.dp)) }
    }
}
