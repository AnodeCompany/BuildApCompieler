package app.gemmachat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

object Api {
    /** Стримит ответ модели; onDelta вызывается на каждый кусок текста. Отмена корпутины рвёт соединение. */
    suspend fun stream(p: Provider, model: String, history: List<Msg>, onDelta: suspend (String) -> Unit) =
        withContext(Dispatchers.IO) {
            val base = p.baseUrl.trim().trimEnd('/')
            val (url, body, headers) = when (p.type) {
                ApiType.GEMINI -> Triple(
                    "$base/models/$model:streamGenerateContent?alt=sse",
                    geminiBody(history),
                    mapOf("x-goog-api-key" to p.apiKey.trim()),
                )
                ApiType.OPENAI -> Triple(
                    if (base.endsWith("/chat/completions")) base else "$base/chat/completions",
                    openAiBody(model, history),
                    if (p.apiKey.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer ${p.apiKey.trim()}"),
                )
            }
            val conn = URL(url).openConnection() as HttpURLConnection
            val job = coroutineContext[Job]
            val handle = job?.invokeOnCompletion { if (it != null) conn.disconnect() }
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 20_000
                conn.readTimeout = 120_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Accept", "text/event-stream")
                headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = (conn.errorStream ?: conn.inputStream)?.bufferedReader()?.readText().orEmpty()
                    throw RuntimeException(errorText(code, err))
                }
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { r ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = r.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val piece = if (p.type == ApiType.GEMINI) geminiDelta(chunk) else openAiDelta(chunk)
                        if (piece.isNotEmpty()) onDelta(piece)
                    }
                }
            } finally {
                handle?.dispose()
                conn.disconnect()
            }
        }

    private fun usable(h: List<Msg>): List<Msg> {
        val l = h.filter { !it.error && it.text.isNotBlank() }
        return l.dropWhile { it.role != "user" }
    }

    private fun geminiBody(h: List<Msg>): String {
        // Gemma не поддерживает system-инструкции, поэтому шлём только user/model.
        val arr = JSONArray()
        usable(h).forEach {
            arr.put(JSONObject().put("role", it.role)
                .put("parts", JSONArray().put(JSONObject().put("text", it.text))))
        }
        return JSONObject().put("contents", arr).toString()
    }

    private fun openAiBody(model: String, h: List<Msg>): String {
        val arr = JSONArray()
        usable(h).forEach {
            arr.put(JSONObject().put("role", if (it.role == "model") "assistant" else "user").put("content", it.text))
        }
        return JSONObject().put("model", model).put("messages", arr).put("stream", true).toString()
    }

    private fun geminiDelta(o: JSONObject): String {
        val c = o.optJSONArray("candidates")?.optJSONObject(0) ?: return ""
        val parts = c.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (!part.optBoolean("thought")) sb.append(part.optString("text"))
        }
        return sb.toString()
    }

    private fun openAiDelta(o: JSONObject): String {
        val ch = o.optJSONArray("choices")?.optJSONObject(0) ?: return ""
        return ch.optJSONObject("delta")?.optString("content", "").orEmpty().let { if (it == "null") "" else it }
    }

    private fun errorText(code: Int, raw: String): String {
        val msg = runCatching {
            val j = JSONObject(raw)
            j.optJSONObject("error")?.optString("message")
                ?: j.optJSONArray("error")?.optJSONObject(0)?.optJSONObject("error")?.optString("message")
        }.getOrNull()
        val hint = when (code) {
            400 -> "Неверный запрос или модель"
            401, 403 -> "Неверный или не разрешённый API-ключ"
            404 -> "Модель или адрес не найдены"
            429 -> "Превышен лимит запросов, подожди немного"
            else -> "Ошибка сервера"
        }
        return "$hint (HTTP $code)" + if (!msg.isNullOrBlank()) ":\n$msg" else ""
    }
}
