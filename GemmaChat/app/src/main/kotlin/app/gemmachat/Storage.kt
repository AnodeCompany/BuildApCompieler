package app.gemmachat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Каждый чат — отдельный JSON-файл: запись одного чата не трогает остальные. */
class ChatStore(ctx: Context) {
    private val dir = File(ctx.filesDir, "chats").apply { mkdirs() }

    fun loadAll(): List<Chat> =
        (dir.listFiles { f -> f.extension == "json" } ?: emptyArray())
            .mapNotNull { runCatching { parse(JSONObject(it.readText())) }.getOrNull() }
            .sortedByDescending { it.updated }

    fun save(c: Chat) {
        val tmp = File(dir, "${c.id}.tmp")
        tmp.writeText(toJson(c).toString())
        tmp.renameTo(File(dir, "${c.id}.json")) // атомарная замена
    }

    fun delete(id: String) { File(dir, "$id.json").delete() }

    private fun toJson(c: Chat) = JSONObject().apply {
        put("id", c.id); put("title", c.title); put("created", c.created); put("updated", c.updated)
        put("messages", JSONArray().also { a ->
            c.messages.forEach { m ->
                a.put(JSONObject().put("id", m.id).put("role", m.role).put("text", m.text)
                    .put("ts", m.ts).put("error", m.error))
            }
        })
    }

    private fun parse(o: JSONObject): Chat {
        val a = o.getJSONArray("messages")
        val msgs = (0 until a.length()).map {
            val m = a.getJSONObject(it)
            Msg(m.getString("id"), m.getString("role"), m.getString("text"), m.getLong("ts"), m.optBoolean("error"))
        }
        return Chat(o.getString("id"), o.optString("title"), o.getLong("created"), o.getLong("updated"), msgs)
    }
}

/** Настройки: список API и выбранная модель. */
class Config(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    fun loadProviders(): List<Provider> {
        val s = prefs.getString("providers", null) ?: return listOf(defaultProvider())
        return runCatching {
            val a = JSONArray(s)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                val ms = o.getJSONArray("models")
                Provider(
                    o.getString("id"), o.getString("name"),
                    runCatching { ApiType.valueOf(o.getString("type")) }.getOrDefault(ApiType.OPENAI),
                    o.getString("baseUrl"), o.getString("apiKey"),
                    (0 until ms.length()).map { i -> ms.getString(i) },
                )
            }.ifEmpty { listOf(defaultProvider()) }
        }.getOrElse { listOf(defaultProvider()) }
    }

    fun saveProviders(list: List<Provider>) {
        val a = JSONArray()
        list.forEach { p ->
            a.put(JSONObject().put("id", p.id).put("name", p.name).put("type", p.type.name)
                .put("baseUrl", p.baseUrl).put("apiKey", p.apiKey).put("models", JSONArray(p.models)))
        }
        prefs.edit().putString("providers", a.toString()).apply()
    }

    fun loadSel(providers: List<Provider>): ModelSel {
        val pid = prefs.getString("selProvider", null)
        val model = prefs.getString("selModel", null)
        val p = providers.firstOrNull { it.id == pid }
        if (p != null && model != null && model in p.models) return ModelSel(p.id, model)
        val f = providers.first()
        return ModelSel(f.id, f.models.first())
    }

    fun saveSel(s: ModelSel) {
        prefs.edit().putString("selProvider", s.providerId).putString("selModel", s.model).apply()
    }
}
