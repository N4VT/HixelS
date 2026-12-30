package id.hixels.app

import android.content.Context
import android.os.Build
import android.util.JsonReader
import android.util.JsonToken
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

fun download(url: String, target: File) {
    val tmp = File(target.path + ".part")
    val c = URL(url).openConnection().apply { connectTimeout = 20000; readTimeout = 60000 }
    c.getInputStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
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
        id, meta["name"].map(), meta["summary"].map(), meta["description"].map(), meta["icon"].map(),
        best["manifest"].map()["versionName"]?.toString() ?: "",
        file["name"].toString(), file["sha256"].toString(),
        meta["lastUpdated"]?.toString()?.toLongOrNull() ?: 0
    )
}

fun loadApps(ctx: Context, refresh: Boolean): List<App> {
    val cache = File(ctx.filesDir, "index-v2.json")
    if (refresh || !cache.exists()) download("$REPO/index-v2.json", cache)
    val apps = ArrayList<App>()
    JsonReader(cache.reader()).use { r ->
        r.beginObject()
        while (r.hasNext()) {
            if (r.nextName() == "packages") {
                r.beginObject()
                while (r.hasNext()) {
                    val id = r.nextName()
                    toApp(id, r.value().map())?.let(apps::add)
                }
                r.endObject()
            } else r.skipValue()
        }
        r.endObject()
    }
    return apps.sortedByDescending { it.updated }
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
