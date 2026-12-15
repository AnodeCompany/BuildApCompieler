package app.securetg

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File

data class ChatItem(val id: Long, val title: String, val last: String, val unread: Int)
data class Msg(val id: Long, val text: String, val out: Boolean)

object Tg {
    fun initLogs() {
        try {
            Client.execute(TdApi.SetLogVerbosityLevel().apply { newVerbosityLevel = 0 })
            Client.execute(TdApi.SetLogStream().apply { logStream = TdApi.LogStreamEmpty() })
        } catch (_: Throwable) {}
    }

    fun preview(m: TdApi.Message?): String {
        val c = m?.content ?: return ""
        return if (c is TdApi.MessageText) c.text.text else "[" + c.javaClass.simpleName.removePrefix("Message") + "]"
    }
}

/** One isolated TDLib client per account: own database dir, own encryption key, own proxy. */
class TgAccount(
    private val ctx: Context,
    val acc: Account,
    private val apiId: Int,
    private val apiHash: String
) {
    private val main = Handler(Looper.getMainLooper())
    private fun ui(b: () -> Unit) { main.post { b() } }

    var auth by mutableStateOf("init")
    var error by mutableStateOf<String?>(null)
    val chats = mutableStateListOf<ChatItem>()
    val messages = mutableStateListOf<Msg>()

    private var client: Client? = null
    private var openChatId = 0L
    private var refreshPending = false
    private var removing = false
    private val baseDir = File(ctx.filesDir, "tg/" + acc.id)

    fun start() {
        if (client != null) return
        client = Client.create(Client.ResultHandler { onUpdate(it) }, null, null)
    }

    private fun send(f: TdApi.Function<*>, cb: ((TdApi.Object) -> Unit)? = null) {
        val h: Client.ResultHandler? = if (cb == null) null else Client.ResultHandler { cb(it) }
        client?.send(f, h)
    }

    private fun onUpdate(o: TdApi.Object) {
        when (o) {
            is TdApi.UpdateAuthorizationState -> onAuth(o.authorizationState)
            is TdApi.UpdateNewMessage -> {
                val m = o.message
                if (m.chatId == openChatId) ui { addMessage(Msg(m.id, Tg.preview(m), m.isOutgoing)) }
                scheduleRefresh()
            }
            is TdApi.UpdateMessageSendSucceeded -> {
                val m = o.message
                val old = o.oldMessageId
                if (m.chatId == openChatId) ui {
                    val i = messages.indexOfFirst { it.id == old }
                    if (i >= 0) {
                        messages.removeAt(i)
                        addMessage(Msg(m.id, Tg.preview(m), m.isOutgoing), i)
                    }
                }
            }
            is TdApi.UpdateChatLastMessage -> scheduleRefresh()
            is TdApi.UpdateChatReadInbox -> scheduleRefresh()
            else -> {}
        }
    }

    private fun addMessage(m: Msg, at: Int = 0) {
        if (messages.none { it.id == m.id }) messages.add(at.coerceIn(0, messages.size), m)
    }

    private fun onAuth(s: TdApi.AuthorizationState) {
        when (s) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> sendParams()
            is TdApi.AuthorizationStateWaitPhoneNumber -> ui { auth = "phone" }
            is TdApi.AuthorizationStateWaitCode -> ui { auth = "code" }
            is TdApi.AuthorizationStateWaitPassword -> ui { auth = "password" }
            is TdApi.AuthorizationStateReady -> {
                ui { auth = "ready" }
                send(TdApi.LoadChats().apply { chatList = TdApi.ChatListMain(); limit = 100 }) { scheduleRefresh() }
            }
            is TdApi.AuthorizationStateClosed -> {
                ui { auth = "closed" }
                if (removing) baseDir.deleteRecursively()
            }
            else -> ui { auth = "unsupported"; error = "Этот шаг входа пока не поддерживается: " + s.javaClass.simpleName.removePrefix("AuthorizationState") }
        }
    }

    private fun sendParams() {
        val p = TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = File(baseDir, "db").absolutePath
            filesDirectory = File(baseDir, "files").absolutePath
            databaseEncryptionKey = Base64.decode(acc.dbKey, Base64.NO_WRAP)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = true
            apiId = this@TgAccount.apiId
            apiHash = this@TgAccount.apiHash
            // generic values: do not leak real device model / OS version
            systemLanguageCode = "en"
            deviceModel = "Android"
            systemVersion = "14"
            applicationVersion = "1.0"
        }
        send(p) { r ->
            if (r is TdApi.Error) ui { auth = "error"; error = r.message } else applyProxy()
        }
    }

    /** The phone-number screen is shown only after the proxy has been accepted. */
    private fun applyProxy() {
        val c = acc.proxy ?: return
        val pt: TdApi.ProxyType = if (c.type == "mtproto") {
            TdApi.ProxyTypeMtproto().apply { secret = c.secret }
        } else {
            TdApi.ProxyTypeSocks5().apply { username = c.user; password = c.pass }
        }
        val px = TdApi.Proxy().apply { server = c.host; port = c.port; type = pt }
        send(TdApi.AddProxy().apply { proxy = px; enable = true; comment = "" }) { r ->
            if (r is TdApi.Error) ui { auth = "error"; error = "Прокси: " + r.message }
        }
    }

    private fun req(f: TdApi.Function<*>) {
        ui { error = null }
        send(f) { r -> if (r is TdApi.Error) ui { error = r.message } }
    }

    fun submitPhone(v: String) = req(TdApi.SetAuthenticationPhoneNumber().apply { phoneNumber = v })
    fun submitCode(v: String) = req(TdApi.CheckAuthenticationCode().apply { code = v })
    fun submitPassword(v: String) = req(TdApi.CheckAuthenticationPassword().apply { password = v })

    private fun scheduleRefresh() {
        ui {
            if (refreshPending) return@ui
            refreshPending = true
            main.postDelayed({ refreshPending = false; refreshChats() }, 400)
        }
    }

    private fun refreshChats() {
        send(TdApi.GetChats().apply { chatList = TdApi.ChatListMain(); limit = 100 }) { r ->
            if (r is TdApi.Chats) {
                val ids = r.chatIds
                if (ids.isEmpty()) return@send
                val out = arrayOfNulls<ChatItem>(ids.size)
                var left = ids.size
                ids.forEachIndexed { i, id ->
                    send(TdApi.GetChat().apply { chatId = id }) { c ->
                        synchronized(out) {
                            if (c is TdApi.Chat) out[i] = ChatItem(c.id, c.title, Tg.preview(c.lastMessage), c.unreadCount)
                            left--
                            if (left == 0) {
                                val list = out.filterNotNull()
                                ui { chats.clear(); chats.addAll(list) }
                            }
                        }
                    }
                }
            }
        }
    }

    fun openChat(id: Long) {
        openChatId = id
        messages.clear()
        loadHistory(id, true)
    }

    fun closeChat() { openChatId = 0L; messages.clear() }

    private fun loadHistory(id: Long, retry: Boolean) {
        send(TdApi.GetChatHistory().apply { chatId = id; fromMessageId = 0; offset = 0; limit = 50; onlyLocal = false }) { r ->
            if (r is TdApi.Messages && id == openChatId) {
                val list = r.messages.map { Msg(it.id, Tg.preview(it), it.isOutgoing) }
                if (list.size < 5 && retry) {
                    main.postDelayed({ loadHistory(id, false) }, 800)
                } else {
                    ui { messages.clear(); list.forEach { addMessage(it, messages.size) } }
                }
            }
        }
    }

    fun sendText(chatId: Long, body: String) {
        val ft = TdApi.FormattedText().apply { text = body; entities = emptyArray() }
        val content = TdApi.InputMessageText().apply { text = ft }
        send(TdApi.SendMessage().apply { this.chatId = chatId; inputMessageContent = content }) { r ->
            if (r is TdApi.Error) ui { error = r.message }
        }
    }

    /** Log out on the server, close, and delete every local file of this account. */
    fun remove(onDone: () -> Unit) {
        removing = true
        if (client == null) { baseDir.deleteRecursively(); onDone(); return }
        send(TdApi.LogOut())
        main.postDelayed({
            send(TdApi.Close())
            main.postDelayed({ baseDir.deleteRecursively(); onDone() }, 1500)
        }, 3000)
    }
}
