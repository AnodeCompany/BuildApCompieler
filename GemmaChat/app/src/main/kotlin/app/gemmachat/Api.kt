package app.gemmachat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.coroutines.coroutineContext

object Api {
    private class Variant(val url: String, val headers: Map<String, String>)

    /** Способы передачи ключа. Для Gemini пробуем несколько: новые ключи «AQ.…» иногда принимаются не через заголовок. */
    private fun variants(p: Provider, url: String): List<Variant> {
        val key = p.apiKey.trim()
        return when (p.type) {
            ApiType.GEMINI -> listOf(
                Variant(url, mapOf("x-goog-api-key" to key)),
                Variant(url + (if ('?' in url) "&" else "?") + "key=" + URLEncoder.encode(key, "UTF-8"), emptyMap()),
                Variant(url, mapOf("Authorization" to "Bearer $key")),
            )
            ApiType.OPENAI -> listOf(Variant(url, if (key.isEmpty()) emptyMap() else mapOf("Authorization" to "Bearer $key")))
        }
    }

    /** Стримит ответ модели; onDelta вызывается на каждый кусок текста. Отмена корпутины рвёт соединение. */
    /** Повторяет запрос при временных ошибках сервера (429/500/502/503/504), пока ответ не начал приходить. */
    suspend fun stream(p: Provider, model: String, history: List<Msg>, onThought: suspend () -> Unit = {}, onDelta: suspend (String) -> Unit) {
        var emitted = false
        var attempt = 0
        while (true) {
            try {
                streamOnce(p, model, history, onThought) { emitted = true; onDelta(it) }
                return
            } catch (e: RuntimeException) {
                val transient = Regex("\\(HTTP (429|500|502|503|504)\\)").containsMatchIn(e.message.orEmpty())
                if (emitted || !transient || attempt >= 4) throw e
                attempt++
                onThought()
                kotlinx.coroutines.delay(1500L * attempt)
            }
        }
    }

    private suspend fun streamOnce(p: Provider, model: String, history: List<Msg>, onThought: suspend () -> Unit, onDelta: suspend (String) -> Unit) =
        withContext(Dispatchers.IO) {
            val base = p.baseUrl.trim().trimEnd('/')
            val (url, body) = when (p.type) {
                ApiType.GEMINI -> "$base/models/$model:streamGenerateContent?alt=sse" to geminiBody(history)
                ApiType.OPENAI -> (if (base.endsWith("/chat/completions")) base else "$base/chat/completions") to openAiBody(model, history)
            }
            val cur = java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>(null)
            val handle = coroutineContext[Job]?.invokeOnCompletion { if (it != null) cur.get()?.disconnect() }
            var got = false
            var why = ""
            try {
                val vs = variants(p, url)
                var conn: HttpURLConnection? = null
                for ((i, v) in vs.withIndex()) {
                    val c = URL(v.url).openConnection() as HttpURLConnection
                    cur.set(c)
                    c.requestMethod = "POST"
                    c.connectTimeout = 20_000
                    c.readTimeout = 120_000
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.setRequestProperty("Accept", "text/event-stream")
                    v.headers.forEach { (k, value) -> c.setRequestProperty(k, value) }
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    val code = c.responseCode
                    if (code in 200..299) { conn = c; break }
                    val err = (c.errorStream ?: c.inputStream)?.bufferedReader()?.readText().orEmpty()
                    c.disconnect()
                    if ((code == 401 || code == 403) && i < vs.lastIndex) continue // пробуем другой способ авторизации
                    throw RuntimeException(errorText(code, err))
                }
                val ok = conn ?: throw RuntimeException("Не удалось авторизоваться")
                BufferedReader(InputStreamReader(ok.inputStream, Charsets.UTF_8)).use { r ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = r.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        if (p.type == ApiType.GEMINI) {
                            if (geminiHasThought(chunk)) onThought()
                            val piece = geminiDelta(chunk)
                            if (piece.isNotEmpty()) { got = true; onDelta(piece) }
                            geminiWhy(chunk).takeIf { it.isNotEmpty() }?.let { why = it }
                        } else {
                            val piece = openAiDelta(chunk)
                            if (piece.isNotEmpty()) { got = true; onDelta(piece) }
                        }
                    }
                }
                if (!got) throw RuntimeException("Модель не вернула текст" + if (why.isNotEmpty()) " (причина: $why)" else ". Попробуй другую модель или переформулируй.")
            } catch (e: IOException) {
                throw RuntimeException(friendly(e, p.baseUrl), e)
            } finally {
                handle?.dispose()
                cur.get()?.disconnect()
            }
        }

    /** Проверка подключения: короткий настоящий запрос к модели. Никогда не бросает исключений. */
    suspend fun test(p: Provider, model: String): String {
        val sb = StringBuilder()
        return try {
            stream(p, model, listOf(Msg("t", "user", "Ответь одним словом: ок", 0))) { sb.append(it) }
            if (sb.isBlank()) "⚠ Сервер ответил, но текста нет. Проверь название модели."
            else "✅ Работает. Ответ модели: " + sb.toString().trim().take(80)
        } catch (e: Exception) {
            "✖ " + (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Список моделей, доступных по этому ключу (для Gemini — только с generateContent). */
    suspend fun listModels(p: Provider): List<String> = withContext(Dispatchers.IO) {
        val base = p.baseUrl.trim().trimEnd('/')
        val url = if (p.type == ApiType.GEMINI) "$base/models?pageSize=200" else "$base/models"
        try {
            val vs = variants(p, url)
            for ((i, v) in vs.withIndex()) {
                val c = URL(v.url).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 20_000
                    c.readTimeout = 30_000
                    v.headers.forEach { (k, value) -> c.setRequestProperty(k, value) }
                    val code = c.responseCode
                    if (code in 200..299) {
                        val j = JSONObject(c.inputStream.bufferedReader().readText())
                        val out = ArrayList<String>()
                        if (p.type == ApiType.GEMINI) {
                            val a = j.optJSONArray("models") ?: JSONArray()
                            for (k in 0 until a.length()) {
                                val m = a.getJSONObject(k)
                                val methods = m.optJSONArray("supportedGenerationMethods")
                                var gen = methods == null
                                if (methods != null) for (q in 0 until methods.length()) if (methods.getString(q) == "generateContent") gen = true
                                if (gen) out += m.getString("name").removePrefix("models/")
                            }
                        } else {
                            val a = j.optJSONArray("data") ?: JSONArray()
                            for (k in 0 until a.length()) out += a.getJSONObject(k).getString("id")
                        }
                        return@withContext out.sortedWith(compareBy({ !it.startsWith("gemma") }, { it }))
                    }
                    val err = (c.errorStream ?: c.inputStream)?.bufferedReader()?.readText().orEmpty()
                    if ((code == 401 || code == 403) && i < vs.lastIndex) continue
                    throw RuntimeException(errorText(code, err))
                } finally { c.disconnect() }
            }
            emptyList()
        } catch (e: IOException) {
            throw RuntimeException(friendly(e, p.baseUrl), e)
        }
    }

    private fun friendly(e: IOException, baseUrl: String): String {
        val host = runCatching { URL(baseUrl.trim()).host }.getOrDefault(baseUrl)
        return when (e) {
            is UnknownHostException ->
                "Не удаётся найти адрес $host. Проверь интернет (Wi-Fi/мобильные данные) и приватный DNS. " +
                "Если сервис недоступен в твоём регионе — включи VPN или впиши адрес своего прокси в настройках API."
            is SocketTimeoutException, is ConnectException ->
                "Нет ответа от $host (таймаут). Проверь интернет; если сайт заблокирован в твоей сети — включи VPN или укажи прокси-адрес в настройках API."
            is SSLException ->
                "Ошибка защищённого соединения с $host: ${e.message}. Проверь дату и время на телефоне, отключи VPN/прокси с подменой сертификата."
            else -> "Сетевая ошибка: ${e.message ?: e.javaClass.simpleName}"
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

    private fun geminiHasThought(o: JSONObject): Boolean {
        val parts = o.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return false
        for (i in 0 until parts.length()) if (parts.getJSONObject(i).optBoolean("thought")) return true
        return false
    }

    private fun geminiWhy(o: JSONObject): String {
        val b = o.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
        if (b.isNotEmpty()) return b
        val f = o.optJSONArray("candidates")?.optJSONObject(0)?.optString("finishReason").orEmpty()
        return if (f == "STOP") "" else f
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
            400 -> "Неверный запрос, модель или регион не поддерживается"
            401, 403 -> "Ключ не принят (проверь, что он скопирован целиком и API включён)"
            404 -> "Модель или адрес не найдены — проверь название модели"
            429 -> "Превышен лимит запросов, подожди немного"
            else -> "Ошибка сервера"
        }
        return "$hint (HTTP $code)" + if (!msg.isNullOrBlank()) ":\n$msg" else ""
    }
}
