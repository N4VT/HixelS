package id.hixels.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

private val memory = ConcurrentHashMap<String, String>()
private val limit = Semaphore(4)

private fun fetch(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 6000; c.readTimeout = 8000
    c.setRequestProperty("User-Agent", "Mozilla/5.0")
    check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
    return c.inputStream.bufferedReader().use { it.readText() }
}

// Dua endpoint Google tidak resmi; yang kedua sebagai cadangan
private fun request(text: String, target: String): String {
    val q = URLEncoder.encode(text, "UTF-8")
    return try {
        val p = JSONArray(fetch("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$target&dt=t&q=$q")).getJSONArray(0)
        (0 until p.length()).joinToString("") { p.getJSONArray(it).getString(0) }
    } catch (e: Exception) {
        JSONArray(fetch("https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl=$target&q=$q")).getJSONArray(0).getString(0)
    }
}

suspend fun translate(text: String, target: String): String = withContext(Dispatchers.IO) {
    memory["$target|$text"] ?: run {
        if (text.length < 200) limit.withPermit { request(text, target).also { memory["$target|$text"] = it } } else {
        val chunks = mutableListOf("")
        text.split("\n").forEach { line ->
            if (chunks.last().length + line.length > 1200) chunks.add(line)
            else chunks[chunks.lastIndex] = if (chunks.last().isEmpty()) line else chunks.last() + "\n" + line
        }
        chunks.joinToString("\n") { request(it, target) }.also { memory["$target|$text"] = it }
        }
    }
}
