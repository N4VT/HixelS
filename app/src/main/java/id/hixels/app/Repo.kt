package id.hixels.app

import android.content.Context
import android.os.Build
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest

const val REPO = "https://f-droid.org/repo"

data class App(
    val id: String, val name: Map<*, *>, val summary: Map<*, *>, val desc: Map<*, *>,
    val icon: Map<*, *>, val version: String, val apk: String, val sha256: String, val updated: Long
)

fun Map<*, *>.local(lang: String): String =
    (entries.firstOrNull { "${it.key}".startsWith(lang) }?.value ?: this["en-US"] ?: values.firstOrNull())
        ?.toString() ?: ""

fun App.iconUrl(lang: String): String? {
    val file = (icon.entries.firstOrNull { "${it.key}".startsWith(lang) }?.value
        ?: icon["en-US"] ?: icon.values.firstOrNull()) as? Map<*, *>
    return file?.get("name")?.let { REPO + it }
}

fun download(url: String, target: File, onBytes: (Long) -> Unit = {}) {
    val tmp = File(target.path + ".part")
    val c = URL(url).openConnection().apply { connectTimeout = 20000; readTimeout = 60000 }
    c.getInputStream().use { i -> tmp.outputStream().use { o ->
        val buf = ByteArray(65536); var total = 0L; var shown = 0L
        while (true) {
            val n = i.read(buf); if (n < 0) break
            o.write(buf, 0, n); total += n
            if (total - shown > 262144) { shown = total; onBytes(total) }
        }
    } }
    check(tmp.renameTo(target)) { "rename failed" }
}

private fun JsonReader.value(): Any? = when (peek()) {
    JsonToken.BEGIN_OBJECT -> LinkedHashMap<String, Any?>().also { m ->
        beginObject(); while (hasNext()) m[nextName()] = value(); endObject()
    }
    JsonToken.BEGIN_ARRAY -> ArrayList<Any?>().also { l ->
        beginArray(); while (hasNext()) l.add(value()); endArray()
    }
    JsonToken.BOOLEAN -> nextBoolean()
    JsonToken.NULL -> { nextNull(); null }
    else -> nextString()
}

private fun Any?.map(): Map<*, *> = this as? Map<*, *> ?: emptyMap<Any, Any>()

private fun toApp(id: String, pkg: Map<*, *>): App? {
    val meta = pkg["metadata"].map()
    // Versi stabil terbaru yang cocok dengan Android dan CPU perangkat
    val best = pkg["versions"].map().values.map { it.map() }.filter { v ->
        val m = v["manifest"].map()
        val min = m["usesSdk"].map()["minSdkVersion"]?.toString()?.toIntOrNull() ?: 1
        val abi = m["nativecode"] as? List<*>
        (v["releaseChannels"] as? List<*>).isNullOrEmpty() && min <= Build.VERSION.SDK_INT &&
            (abi == null || abi.any { it in Build.SUPPORTED_ABIS })
    }.maxByOrNull { it["manifest"].map()["versionCode"].toString().toLong() } ?: return null
    val file = best["file"].map()
    return App(
        id, meta["name"].map().slim(), meta["summary"].map().slim(), meta["description"].map().slim(), meta["icon"].map().slim(),
        best["manifest"].map()["versionName"]?.toString() ?: "",
        file["name"].toString(), file["sha256"].toString(),
        meta["lastUpdated"]?.toString()?.toLongOrNull() ?: 0
    )
}

data class Progress(val key: String, val detail: String = "", val fraction: Float? = null)

private val keep = listOf("en", "id", "es", "ja")
private fun Map<*, *>.slim() = filterKeys { k -> keep.any { "$k".startsWith(it) } }.ifEmpty { entries.take(1).associate { it.key to it.value } }

private fun DataOutputStream.str(s: String) { val b = s.toByteArray(); writeInt(b.size); write(b) }
private fun DataInputStream.str() = String(ByteArray(readInt()).also { readFully(it) })
private fun DataOutputStream.text(m: Map<*, *>) { writeInt(m.size); m.forEach { str("${it.key}"); str("${it.value}") } }
private fun DataInputStream.text(): Map<String, String> = List(readInt()) { str() to str() }.toMap()

// Katalog ringkas: dibaca langsung saat aplikasi dibuka
private fun save(file: File, apps: List<App>) {
    val tmp = File(file.path + ".part")
    DataOutputStream(tmp.outputStream().buffered()).use { o ->
        o.writeInt(apps.size)
        apps.forEach { a ->
            o.str(a.id); o.text(a.name); o.text(a.summary); o.text(a.desc)
            o.text(a.icon.mapValues { (it.value as? Map<*, *>)?.get("name") ?: "" })
            o.str(a.version); o.str(a.apk); o.str(a.sha256); o.writeLong(a.updated)
        }
    }
    check(tmp.renameTo(file))
}

private fun read(file: File) = DataInputStream(file.inputStream().buffered()).use { i ->
    List(i.readInt()) {
        App(i.str(), i.text(), i.text(), i.text(), i.text().mapValues { mapOf("name" to it.value) },
            i.str(), i.str(), i.str(), i.readLong())
    }
}

fun loadApps(ctx: Context, refresh: Boolean, progress: (Progress) -> Unit): List<App> {
    val cache = File(ctx.filesDir, "catalog.bin")
    if (!refresh && cache.exists()) runCatching { return read(cache) }
    progress(Progress("download"))
    val size = runCatching {
        JSONObject(URL("$REPO/entry.json").readText()).getJSONObject("index").getLong("size")
    }.getOrDefault(0L)
    val raw = File(ctx.cacheDir, "index-v2.json")
    download("$REPO/index-v2.json", raw) { n ->
        val f = if (size > 0) (n.toFloat() / size).coerceAtMost(1f) else null
        progress(Progress("download", if (f != null) "${(f * 100).toInt()}%" else "${n / 1048576} MB", f))
    }
    val apps = ArrayList<App>()
    JsonReader(raw.reader()).use { r ->
        r.beginObject()
        while (r.hasNext()) {
            if (r.nextName() == "packages") {
                r.beginObject()
                while (r.hasNext()) {
                    val id = r.nextName()
                    toApp(id, r.value().map())?.let(apps::add)
                    if (apps.size % 100 == 0) progress(Progress("process", "${apps.size}"))
                }
                r.endObject()
            } else r.skipValue()
        }
        r.endObject()
    }
    apps.sortByDescending { it.updated }
    progress(Progress("saving"))
    save(cache, apps)
    raw.delete()
    return apps
}

fun fetchApk(ctx: Context, app: App): File {
    val out = File(ctx.cacheDir, "${app.id}.apk")
    download(REPO + app.apk, out)
    val md = MessageDigest.getInstance("SHA-256")
    out.inputStream().use { i ->
        val buf = ByteArray(65536)
        while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
    }
    val hex = md.digest().joinToString("") { "%02x".format(it) }
    if (hex != app.sha256) { out.delete(); error("SHA-256 mismatch") }
    return out
}
