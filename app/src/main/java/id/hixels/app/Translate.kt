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

// Endpoint web Google Translate (tidak resmi), tanpa unduhan model
private fun request(text: String, target: String): String {
    val c = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$target&dt=t")
        .openConnection() as HttpURLConnection
    c.connectTimeout = 10000; c.readTimeout = 15000; c.doOutput = true
    c.outputStream.use { it.write(("q=" + URLEncoder.encode(text, "UTF-8")).toByteArray()) }
    val parts = JSONArray(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray(0)
    return (0 until parts.length()).joinToString("") { parts.getJSONArray(it).getString(0) }
}

suspend fun translate(text: String, target: String): String = withContext(Dispatchers.IO) {
    memory["$target|$text"] ?: limit.withPermit {
        val chunks = mutableListOf("")
        text.split("\n").forEach { line ->
            if (chunks.last().length + line.length > 3000) chunks.add(line)
            else chunks[chunks.lastIndex] = if (chunks.last().isEmpty()) line else chunks.last() + "\n" + line
        }
        chunks.joinToString("\n") { request(it, target) }.also { memory["$target|$text"] = it }
    }
}
