package app.gemmachat

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ChatStore(app)
    private val cfg = Config(app)

    var chats by mutableStateOf<List<Chat>>(emptyList()); private set
    var currentId by mutableStateOf<String?>(null); private set
    var providers by mutableStateOf(cfg.loadProviders()); private set
    var sel by mutableStateOf(cfg.loadSel(providers)); private set
    var generating by mutableStateOf(false); private set
    var loaded by mutableStateOf(false); private set
    /** id провайдера, для которого нужно ввести ключ (UI откроет диалог). */
    var needKeyFor by mutableStateOf<String?>(null)

    private var job: Job? = null

    init {
        viewModelScope.launch {
            chats = withContext(Dispatchers.IO) { store.loadAll() }
            loaded = true
        }
    }

    val current: Chat? get() = chats.firstOrNull { it.id == currentId }
    val currentProvider: Provider? get() = providers.firstOrNull { it.id == sel.providerId }

    // ---------- чаты ----------
    fun newChat() { stop(); currentId = null }
    fun open(id: String) { if (id != currentId) { stop(); currentId = id } }

    fun delete(id: String) {
        if (id == currentId) { stop(); currentId = null }
        chats = chats.filterNot { it.id == id }
        viewModelScope.launch(Dispatchers.IO) { store.delete(id) }
    }

    fun rename(id: String, title: String) {
        val t = title.trim().ifEmpty { return }
        update(id) { it.copy(title = t) }?.let { persist(it) }
    }

    // ---------- API и модели ----------
    fun saveProvider(p: Provider) {
        val isNew = providers.none { it.id == p.id }
        providers = if (isNew) providers + p else providers.map { if (it.id == p.id) p else it }
        cfg.saveProviders(providers)
        // новый API выбираем сразу; у изменённого — если выбранная модель пропала
        if (isNew || (sel.providerId == p.id && sel.model !in p.models)) select(ModelSel(p.id, p.models.first()))
    }

    fun deleteProvider(id: String) {
        if (providers.size <= 1) return
        providers = providers.filterNot { it.id == id }
        cfg.saveProviders(providers)
        if (sel.providerId == id) select(ModelSel(providers.first().id, providers.first().models.first()))
    }

    fun select(s: ModelSel) { sel = s; cfg.saveSel(s) }

    // ---------- отправка ----------
    /** @return true, если сообщение принято (поле ввода можно очищать). */
    fun send(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || generating) return false
        val p = currentProvider ?: return false
        if (p.type == ApiType.GEMINI && p.apiKey.isBlank()) { needKeyFor = p.id; return false }

        val now = System.currentTimeMillis()
        val id = currentId ?: newId().also { nid ->
            chats = listOf(Chat(nid, "", now, now, emptyList())) + chats
            currentId = nid
        }
        update(id) {
            it.copy(
                title = it.title.ifBlank { t.replace('\n', ' ').take(40) },
                updated = now,
                messages = it.messages + Msg(newId(), "user", t, now),
            )
        }
        chats = chats.sortedByDescending { it.updated }
        run(id)
        return true
    }

    fun regenerate() {
        val c = current ?: return
        if (generating) return
        val last = c.messages.lastOrNull() ?: return
        val p = currentProvider ?: return
        if (p.type == ApiType.GEMINI && p.apiKey.isBlank()) { needKeyFor = p.id; return }
        if (last.role == "model") update(c.id) { it.copy(messages = it.messages.dropLast(1)) }
        run(c.id)
    }

    fun stop() { job?.cancel() }

    private fun run(chatId: String) {
        val p = currentProvider ?: return
        val model = sel.model
        val history = chats.first { it.id == chatId }.messages
        val aid = newId()
        update(chatId) { it.copy(messages = it.messages + Msg(aid, "model", "", System.currentTimeMillis())) }
        generating = true

        job = viewModelScope.launch {
            val sb = StringBuilder()
            var last = 0L
            var err: String? = null
            try {
                Api.stream(p, model, history, onThought = {
                    if (sb.isEmpty()) withContext(Dispatchers.Main.immediate) { setMsg(chatId, aid, "💭 Модель думает…", false) }
                }) { d ->
                    sb.append(d)
                    val t = SystemClock.uptimeMillis()
                    if (last == 0L || t - last >= 50) { // троттлинг UI; состояние пишем только из главного потока
                        last = t
                        val snap = sb.toString()
                        withContext(Dispatchers.Main.immediate) { setMsg(chatId, aid, snap, false) }
                    }
                }
            } catch (e: Exception) {
                if (isActive) err = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            }
            val text = sb.toString()
            when {
                err != null && text.isBlank() -> setMsg(chatId, aid, err, true)
                err != null -> setMsg(chatId, aid, "$text\n\n⚠ $err", false)
                text.isBlank() -> update(chatId) { it.copy(messages = it.messages.filterNot { m -> m.id == aid }) }
                else -> setMsg(chatId, aid, text, false)
            }
            generating = false
            chats.firstOrNull { it.id == chatId }?.let { persist(it) }
        }
    }

    // ---------- helpers ----------
    private fun setMsg(chatId: String, msgId: String, text: String, error: Boolean) {
        update(chatId) { c -> c.copy(messages = c.messages.map { if (it.id == msgId) it.copy(text = text, error = error) else it }) }
    }

    private fun update(id: String, f: (Chat) -> Chat): Chat? {
        var out: Chat? = null
        chats = chats.map { if (it.id == id) f(it).also { c -> out = c } else it }
        return out
    }

    private fun persist(c: Chat) { viewModelScope.launch(Dispatchers.IO) { store.save(c) } }
}
