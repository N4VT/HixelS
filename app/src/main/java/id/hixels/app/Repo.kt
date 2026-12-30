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

data class Ver(val name: String, val code: Long, val apk: String, val sha256: String, val size: Long, val notes: String, val anti: List<String>)
data class App(
    val id: String, val name: Map<*, *>, val summary: Map<*, *>, val desc: Map<*, *>,
    val icon: String, val banner: String, val shots: List<String>, val author: String,
    val categories: List<String>, val added: Long, val updated: Long, val versions: List<Ver>, val license: String
)

fun Map<*, *>.local(lang: String): String =
    (entries.firstOrNull { "${it.key}".startsWith(lang) }?.value ?: this["en-US"] ?: values.firstOrNull())
        ?.toString() ?: ""

private fun Any?.localized(): Any? = map().let { it["en-US"] ?: it.values.firstOrNull() }
private fun Any?.path() = map()["name"]?.let { REPO + it } ?: ""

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

private fun Any?.long() = this?.toString()?.toLongOrNull() ?: 0L

private fun toApp(id: String, pkg: Map<*, *>): App? {
    val meta = pkg["metadata"].map()
    val versions = pkg["versions"].map().values.map { it.map() }.filter { v ->
        val m = v["manifest"].map()
        val abi = m["nativecode"] as? List<*>
        (v["releaseChannels"] as? List<*>).isNullOrEmpty() &&
            m["usesSdk"].map()["minSdkVersion"].long() <= Build.VERSION.SDK_INT &&
            (abi == null || abi.any { it in Build.SUPPORTED_ABIS })
    }.map { v ->
        val m = v["manifest"].map(); val f = v["file"].map()
        Ver("${m["versionName"]}", m["versionCode"].long(), "${f["name"]}", "${f["sha256"]}", f["size"].long(), v["whatsNew"].localized()?.toString() ?: "", v["antiFeatures"].map().keys.map { "$it" })
    }.sortedByDescending { it.code }.take(5)
    if (versions.isEmpty()) return null
    val shots = meta["screenshots"].map()["phone"].localized() as? List<*>
    return App(
        id, meta["name"].map().slim(), meta["summary"].map().slim(), meta["description"].map().slim(),
        meta["icon"].localized().path(), meta["featureGraphic"].localized().path(),
        shots?.take(6)?.map { it.path() } ?: emptyList(), meta["authorName"]?.toString() ?: "",
        (meta["categories"] as? List<*>)?.map { "$it" } ?: emptyList(),
        meta["added"].long(), meta["lastUpdated"].long(), versions, meta["license"]?.toString() ?: ""
    )
}

data class Progress(val key: String, val detail: String = "", val fraction: Float? = null)

private val keep = listOf("en", "id", "es", "ja")
private fun Map<*, *>.slim() = filterKeys { k -> keep.any { "$k".startsWith(it) } }.ifEmpty { entries.take(1).associate { it.key to it.value } }

private fun DataOutputStream.str(s: String) { val b = s.toByteArray(); writeInt(b.size); write(b) }
private fun DataInputStream.str() = String(ByteArray(readInt()).also { readFully(it) })
private fun DataOutputStream.text(m: Map<*, *>) { writeInt(m.size); m.forEach { str("${it.key}"); str("${it.value}") } }
private fun DataInputStream.text(): Map<String, String> = List(readInt()) { str() to str() }.toMap()

private fun <T> DataOutputStream.list(l: List<T>, f: DataOutputStream.(T) -> Unit) { writeInt(l.size); l.forEach { f(it) } }
private fun <T> DataInputStream.list(f: DataInputStream.() -> T): List<T> = List(readInt()) { f() }

// Katalog ringkas: dibaca langsung saat aplikasi dibuka
private fun save(file: File, apps: List<App>) {
    val tmp = File(file.path + ".part")
    DataOutputStream(tmp.outputStream().buffered()).use { o ->
        o.list(apps) { a ->
            str(a.id); text(a.name); text(a.summary); text(a.desc); str(a.icon); str(a.banner)
            list(a.shots) { str(it) }; str(a.author); list(a.categories) { str(it) }
            writeLong(a.added); writeLong(a.updated)
            list(a.versions) { str(it.name); writeLong(it.code); str(it.apk); str(it.sha256); writeLong(it.size); str(it.notes); list(it.anti) { s -> str(s) } }
            str(a.license)
        }
    }
    check(tmp.renameTo(file))
}

private fun read(file: File) = DataInputStream(file.inputStream().buffered()).use { i ->
    i.list {
        App(str(), text(), text(), text(), str(), str(), list { str() }, str(), list { str() },
            readLong(), readLong(), list { Ver(str(), readLong(), str(), str(), readLong(), str(), list { str() }) }, str())
    }
}

fun loadApps(ctx: Context, refresh: Boolean, progress: (Progress) -> Unit): List<App> {
    val cache = File(ctx.filesDir, "catalog3.bin")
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

fun fetchApk(ctx: Context, app: App, v: Ver, onBytes: (Long) -> Unit): File {
    val out = File(ctx.cacheDir, "${app.id}.apk")
    download(REPO + v.apk, out, onBytes)
    val md = MessageDigest.getInstance("SHA-256")
    out.inputStream().use { i ->
        val buf = ByteArray(65536)
        while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
    }
    val hex = md.digest().joinToString("") { "%02x".format(it) }
    if (hex != v.sha256) { out.delete(); error("SHA-256 mismatch") }
    return out
}
