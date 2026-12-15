package app.securetg

import android.content.Context
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

const val MAX_FAILS = 10

sealed class Screen {
    object Accounts : Screen()
    data class Acc(val id: String) : Screen()
    data class Chat(val accId: String, val chatId: Long, val title: String) : Screen()
}

class UiState(val store: Store, private val ctx: Context) {
    var hasPin by mutableStateOf(store.pinHash.isNotEmpty())
    var locked by mutableStateOf(true)
    var screen by mutableStateOf<Screen>(Screen.Accounts)
    var failsLeft by mutableStateOf(MAX_FAILS - store.fails)
    val accounts = mutableStateListOf<Account>().also { it.addAll(store.accounts) }
    private val tg = HashMap<String, TgAccount>()

    fun tgFor(a: Account): TgAccount = tg.getOrPut(a.id) { TgAccount(ctx, a, store.apiId, store.apiHash).also { it.start() } }

    fun setup(apiId: Int, apiHash: String, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        store.apiId = apiId
        store.apiHash = apiHash
        store.pinSalt = Base64.encodeToString(salt, Base64.NO_WRAP)
        store.pinHash = Store.hashPin(pin, salt)
        store.fails = 0
        store.save()
        hasPin = true
        locked = false
    }

    fun tryUnlock(pin: String): Boolean {
        store.fails++
        store.save()
        val h = Store.hashPin(pin, Base64.decode(store.pinSalt, Base64.NO_WRAP))
        if (MessageDigest.isEqual(h.toByteArray(), store.pinHash.toByteArray())) {
            store.fails = 0
            store.save()
            failsLeft = MAX_FAILS
            locked = false
            return true
        }
        failsLeft = MAX_FAILS - store.fails
        if (store.fails >= MAX_FAILS) wipe()
        return false
    }

    fun addAccount(label: String, proxy: ProxyCfg?) {
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val a = Account(UUID.randomUUID().toString(), label, Base64.encodeToString(key, Base64.NO_WRAP), proxy)
        store.accounts.add(a)
        store.save()
        accounts.add(a)
    }

    fun removeAccount(a: Account) {
        screen = Screen.Accounts
        val t = tg.remove(a.id) ?: TgAccount(ctx, a, store.apiId, store.apiHash)
        t.remove {
            store.accounts.removeAll { it.id == a.id }
            store.save()
            accounts.removeAll { it.id == a.id }
        }
    }

    fun wipe() {
        store.wipeAll()
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var st: UiState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // no screenshots, no content in the recent-apps preview
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        Tg.initLogs()
        st = UiState(Store(applicationContext), applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Root(st) }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        st.locked = true
    }
}

@Composable
fun Root(st: UiState) {
    when {
        !st.hasPin -> SetupScreen(st)
        st.locked -> LockScreen(st)
        else -> MainScreen(st)
    }
}

@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) TextButton(onClick = onBack) { Text("←") }
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp))
        actions()
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, kb: KeyboardType = KeyboardType.Text, secret: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = kb),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
fun SetupScreen(st: UiState) {
    var apiId by remember { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("SecureTG", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Первый запуск. api_id и api_hash берутся на my.telegram.org и хранятся только в зашифрованном виде на устройстве.")
        Spacer(Modifier.height(12.dp))
        Field(apiId, { apiId = it }, "api_id", KeyboardType.Number)
        Field(apiHash, { apiHash = it.trim() }, "api_hash")
        Field(pin, { pin = it }, "PIN (минимум 6 цифр)", KeyboardType.NumberPassword, true)
        Field(pin2, { pin2 = it }, "Повторите PIN", KeyboardType.NumberPassword, true)
        err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            val id = apiId.trim().toIntOrNull()
            when {
                id == null || id <= 0 -> err = "Неверный api_id"
                apiHash.length < 20 -> err = "Неверный api_hash"
                pin.length < 6 -> err = "PIN слишком короткий"
                pin != pin2 -> err = "PIN не совпадает"
                else -> st.setup(id, apiHash, pin)
            }
        }) { Text("Продолжить") }
    }
}

@Composable
fun LockScreen(st: UiState) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("SecureTG заблокирован", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Field(pin, { pin = it }, "PIN", KeyboardType.NumberPassword, true)
        err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            if (!st.tryUnlock(pin)) { err = "Неверный PIN. Осталось попыток: " + st.failsLeft; pin = "" }
        }) { Text("Открыть") }
        Spacer(Modifier.height(8.dp))
        Text("После $MAX_FAILS неверных попыток все данные будут стёрты.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun MainScreen(st: UiState) {
    BackHandler(enabled = st.screen !is Screen.Accounts) {
        val s = st.screen
        st.screen = if (s is Screen.Chat) Screen.Acc(s.accId) else Screen.Accounts
    }
    when (val s = st.screen) {
        is Screen.Accounts -> AccountsScreen(st)
        is Screen.Acc -> AccountScreen(st, s.id)
        is Screen.Chat -> ChatScreen(st, s)
    }
}

@Composable
fun AccountsScreen(st: UiState) {
    var adding by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Account?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header("Аккаунты") {
            TextButton(onClick = { st.locked = true }) { Text("Блок") }
            TextButton(onClick = { confirmWipe = true }) { Text("Стереть всё") }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(st.accounts, key = { it.id }) { a ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { st.screen = Screen.Acc(a.id) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.label, style = MaterialTheme.typography.titleMedium)
                            val p = a.proxy
                            Text(if (p == null) "без прокси" else p.type + " " + p.host + ":" + p.port, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { toDelete = a }) { Text("Удалить") }
                    }
                }
            }
        }
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("+ Добавить аккаунт") }
    }
    if (adding) AddAccountDialog(onDismiss = { adding = false }) { label, proxy -> st.addAccount(label, proxy); adding = false }
    toDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить «" + a.label + "»?") },
            text = { Text("Будет выполнен выход из аккаунта на сервере и удалены все локальные данные.") },
            confirmButton = { TextButton(onClick = { st.removeAccount(a); toDelete = null }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Отмена") } }
        )
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Стереть всё?") },
            text = { Text("Все аккаунты, базы, ключи и настройки будут уничтожены без возможности восстановления.") },
            confirmButton = { TextButton(onClick = { st.wipe() }) { Text("Стереть") } },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun AddAccountDialog(onDismiss: () -> Unit, onOk: (String, ProxyCfg?) -> Unit) {
    var label by remember { mutableStateOf("") }
    var ptype by remember { mutableStateOf("none") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый аккаунт") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Field(label, { label = it }, "Название")
                Text("Прокси (свой для каждого аккаунта)", style = MaterialTheme.typography.bodySmall)
                Row {
                    listOf("none" to "Нет", "socks5" to "SOCKS5", "mtproto" to "MTProto").forEach { (k, l) ->
                        TextButton(onClick = { ptype = k }) { Text((if (ptype == k) "● " else "○ ") + l) }
                    }
                }
                if (ptype != "none") {
                    Field(host, { host = it.trim() }, "Хост")
                    Field(port, { port = it }, "Порт", KeyboardType.Number)
                    if (ptype == "socks5") {
                        Field(user, { user = it }, "Логин (необязательно)")
                        Field(pass, { pass = it }, "Пароль (необязательно)", KeyboardType.Password, true)
                    } else {
                        Field(secret, { secret = it.trim() }, "Secret")
                    }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = port.trim().toIntOrNull()
                when {
                    label.isBlank() -> err = "Введите название"
                    ptype != "none" && (host.isBlank() || p == null || p !in 1..65535) -> err = "Неверный хост или порт"
                    ptype == "mtproto" && secret.isBlank() -> err = "Нужен secret"
                    else -> onOk(label.trim(), if (ptype == "none") null else ProxyCfg(ptype, host, p ?: 0, user, pass, secret))
                }
            }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun Prompt(title: String, hint: String, kb: KeyboardType, secret: Boolean, error: String?, onOk: (String) -> Unit) {
    var v by remember(title) { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Field(v, { v = it }, hint, kb, secret)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { onOk(v.trim()) }, modifier = Modifier.fillMaxWidth()) { Text("Далее") }
    }
}

@Composable
fun AccountScreen(st: UiState, id: String) {
    val acc = st.accounts.firstOrNull { it.id == id } ?: return
    val tg = remember(id) { st.tgFor(acc) }
    Column(Modifier.fillMaxSize()) {
        Header(acc.label, onBack = { st.screen = Screen.Accounts })
        when (tg.auth) {
            "phone" -> Prompt("Номер телефона в международном формате", "+79991234567", KeyboardType.Phone, false, tg.error) { tg.submitPhone(it) }
            "code" -> Prompt("Код из Telegram или SMS", "Код", KeyboardType.Number, false, tg.error) { tg.submitCode(it) }
            "password" -> Prompt("Облачный пароль (2FA)", "Пароль", KeyboardType.Password, true, tg.error) { tg.submitPassword(it) }
            "ready" -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                items(tg.chats, key = { it.id }) { c ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { st.screen = Screen.Chat(acc.id, c.id, c.title) }) {
                        Column(Modifier.padding(12.dp)) {
                            Row {
                                Text(c.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                                if (c.unread > 0) Text(c.unread.toString(), color = MaterialTheme.colorScheme.primary)
                            }
                            Text(c.last, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tg.error ?: ("Подключение… (" + tg.auth + ")"), modifier = Modifier.padding(24.dp))
            }
        }
    }
}

@Composable
fun ChatScreen(st: UiState, s: Screen.Chat) {
    val acc = st.accounts.firstOrNull { it.id == s.accId } ?: return
    val tg = remember(s.accId) { st.tgFor(acc) }
    DisposableEffect(s.chatId) {
        tg.openChat(s.chatId)
        onDispose { tg.closeChat() }
    }
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Header(s.title, onBack = { st.screen = Screen.Acc(s.accId) })
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), reverseLayout = true) {
            items(tg.messages, key = { it.id }) { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = if (m.out) Arrangement.End else Arrangement.Start) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (m.out) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) { Text(m.text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) }
                }
            }
        }
        tg.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text("Сообщение") }, maxLines = 4, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = { if (text.isNotBlank()) { tg.sendText(s.chatId, text); text = "" } }) { Text("→") }
        }
    }
}
