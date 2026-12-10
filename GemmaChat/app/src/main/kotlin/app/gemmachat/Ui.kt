package app.gemmachat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// ───────────── логотип ─────────────

@Composable
fun AiMark(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f))
            .background(Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFF2979FF)))),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.58f)) {
            val c = center; val r = this.size.minDimension / 2
            val p = Path().apply {
                moveTo(c.x, c.y - r)
                quadraticBezierTo(c.x, c.y, c.x + r, c.y)
                quadraticBezierTo(c.x, c.y, c.x, c.y + r)
                quadraticBezierTo(c.x, c.y, c.x - r, c.y)
                quadraticBezierTo(c.x, c.y, c.x, c.y - r)
                close()
            }
            drawPath(p, Color.White)
        }
    }
}

// ───────────── корневой экран ─────────────

private sealed interface Dlg
private data class ProviderDlg(val provider: Provider?) : Dlg
private data class RenameDlg(val chat: Chat) : Dlg
private data class DeleteDlg(val chat: Chat) : Dlg

@Composable
fun App(vm: ChatViewModel) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var dlg by remember { mutableStateOf<Dlg?>(null) }

    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }

    // ViewModel просит ввести ключ (например, при первой отправке)
    val needKey = vm.needKeyFor
    LaunchedEffect(needKey) {
        if (needKey != null) {
            dlg = ProviderDlg(vm.providers.firstOrNull { it.id == needKey })
            vm.needKeyFor = null
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            DrawerContent(
                vm = vm,
                onClose = { scope.launch { drawer.close() } },
                onRename = { dlg = RenameDlg(it) },
                onDelete = { dlg = DeleteDlg(it) },
            )
        },
    ) {
        ChatScreen(
            vm = vm,
            onMenu = { scope.launch { drawer.open() } },
            onAddApi = { dlg = ProviderDlg(null) },
            onEditApi = { dlg = ProviderDlg(it) },
        )
    }

    when (val d = dlg) {
        is ProviderDlg -> ProviderDialog(
            initial = d.provider,
            canDelete = vm.providers.size > 1,
            onSave = { vm.saveProvider(it); dlg = null },
            onDelete = { d.provider?.let { p -> vm.deleteProvider(p.id) }; dlg = null },
            onDismiss = { dlg = null },
        )
        is RenameDlg -> RenameDialog(d.chat.title, { vm.rename(d.chat.id, it); dlg = null }, { dlg = null })
        is DeleteDlg -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text("Удалить чат?") },
            text = { Text("«${d.chat.title.ifBlank { "Новый чат" }}» будет удалён без возможности восстановления.") },
            confirmButton = { TextButton(onClick = { vm.delete(d.chat.id); dlg = null }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { dlg = null }) { Text("Отмена") } },
        )
        null -> {}
    }
}

// ───────────── меню чатов ─────────────

@Composable
private fun DrawerContent(vm: ChatViewModel, onClose: () -> Unit, onRename: (Chat) -> Unit, onDelete: (Chat) -> Unit) {
    ModalDrawerSheet {
        Row(Modifier.padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AiMark(36.dp)
            Spacer(Modifier.width(12.dp))
            Text("Gemma Chat", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = { vm.newChat(); onClose() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Новый чат")
        }
        Text(
            "Чаты", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 28.dp, top = 12.dp, bottom = 4.dp),
        )
        if (vm.chats.isEmpty()) {
            Text(
                "Пока пусто — начни первый разговор", color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
            )
        }
        LazyColumn(Modifier.weight(1f)) {
            items(vm.chats, key = { it.id }) { c ->
                NavigationDrawerItem(
                    label = { Text(c.title.ifBlank { "Новый чат" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    selected = c.id == vm.currentId,
                    onClick = { vm.open(c.id); onClose() },
                    badge = {
                        Row {
                            IconButton(onClick = { onRename(c) }, Modifier.size(36.dp)) { Icon(Icons.Default.Edit, "Переименовать", Modifier.size(18.dp)) }
                            IconButton(onClick = { onDelete(c) }, Modifier.size(36.dp)) { Icon(Icons.Default.Delete, "Удалить", Modifier.size(18.dp)) }
                        }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

// ───────────── экран чата ─────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreen(vm: ChatViewModel, onMenu: () -> Unit, onAddApi: () -> Unit, onEditApi: (Provider) -> Unit) {
    val chat = vm.current
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, "Меню") } },
                title = {
                    Column {
                        Text(
                            chat?.title?.ifBlank { null } ?: "Новый чат",
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        )
                        ModelPicker(vm, onAddApi, onEditApi)
                    }
                },
                actions = { IconButton(onClick = onAddApi) { Icon(Icons.Default.Add, "Добавить API и модель") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Box(Modifier.weight(1f)) {
                if (chat == null || chat.messages.isEmpty()) {
                    EmptyState(
                        modelName = vm.sel.model,
                        needsKey = vm.currentProvider?.let { it.type == ApiType.GEMINI && it.apiKey.isBlank() } == true,
                        onPrompt = { vm.send(it) },
                        onSetKey = { vm.currentProvider?.let(onEditApi) },
                    )
                } else {
                    MessageList(chat, vm.generating, vm::regenerate)
                }
            }
            InputBar(
                generating = vm.generating,
                onSend = { vm.send(it) },
                onStop = vm::stop,
                modifier = Modifier.navigationBarsPadding().imePadding(),
            )
        }
    }
}

@Composable
private fun ModelPicker(vm: ChatViewModel, onAddApi: () -> Unit, onEditApi: (Provider) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clickable { open = true }, verticalAlignment = Alignment.CenterVertically) {
            Text(vm.sel.model, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
            Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            vm.providers.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.name, fontWeight = FontWeight.Bold) },
                    trailingIcon = { Icon(Icons.Default.Settings, "Настройки API", Modifier.size(18.dp)) },
                    onClick = { open = false; onEditApi(p) },
                )
                p.models.forEach { m ->
                    val selected = vm.sel.providerId == p.id && vm.sel.model == m
                    DropdownMenuItem(
                        text = { Text(m, color = if (selected) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                        trailingIcon = { if (selected) Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                        onClick = { open = false; vm.select(ModelSel(p.id, m)) },
                    )
                }
            }
            DropdownMenuItem(
                text = { Text("Добавить API / модель") },
                leadingIcon = { Icon(Icons.Default.Add, null) },
                onClick = { open = false; onAddApi() },
            )
        }
    }
}

@Composable
private fun EmptyState(modelName: String, needsKey: Boolean, onPrompt: (String) -> Unit, onSetKey: () -> Unit) {
    val prompts = listOf(
        "Объясни простыми словами, как работает ИИ",
        "Придумай идею pet-проекта на Kotlin",
        "Составь план тренировок на неделю",
        "Помоги написать вежливое письмо",
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        AiMark(72.dp)
        Spacer(Modifier.height(16.dp))
        Text("Чем помочь?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(modelName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        if (needsKey) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Нужен API-ключ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        "Для Gemma вставь ключ из Google AI Studio — он хранится только на этом устройстве.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                    Button(onClick = onSetKey) { Text("Ввести ключ") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        prompts.forEach {
            OutlinedButton(onClick = { onPrompt(it) }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(it, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

// ───────────── сообщения ─────────────

private suspend fun LazyListState.toBottom() {
    val n = layoutInfo.totalItemsCount
    if (n > 0) { scrollToItem(n - 1); scrollBy(1_000_000f) }
}

@Composable
private fun MessageList(chat: Chat, generating: Boolean, onRegenerate: () -> Unit) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var follow by remember { mutableStateOf(true) }
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) follow = false // пользователь листает вверх
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(listState) { snapshotFlow { !listState.canScrollForward }.collect { if (it) follow = true } }

    val msgs = chat.messages
    val lastLen = msgs.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(chat.id, msgs.size) { follow = true; listState.toBottom() }
    LaunchedEffect(lastLen) { if (follow && generating) listState.scrollBy(1_000_000f) }

    Box(Modifier.fillMaxSize().nestedScroll(connection)) {
        LazyColumn(
            state = listState, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(msgs, key = { it.id }) { m ->
                MessageItem(m, isLast = m.id == msgs.last().id, generating = generating, onRegenerate = onRegenerate)
            }
        }
        AnimatedVisibility(
            visible = !follow && listState.canScrollForward,
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
        ) {
            SmallFloatingActionButton(onClick = { follow = true; scope.launch { listState.toBottom() } }) {
                Icon(Icons.Default.KeyboardArrowDown, "Вниз")
            }
        }
    }
}

@Composable
private fun MessageItem(m: Msg, isLast: Boolean, generating: Boolean, onRegenerate: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    if (m.role == "user") {
        val maxW = (LocalConfiguration.current.screenWidthDp * 0.85f).dp
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(color = cs.primaryContainer, shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp), modifier = Modifier.widthIn(max = maxW)) {
                SelectionContainer {
                    Text(m.text, color = cs.onPrimaryContainer, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
        return
    }
    val clip = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth()) {
        AiMark(28.dp, Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            when {
                m.error -> Surface(color = cs.errorContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(m.text, color = cs.onErrorContainer, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
                m.text.isEmpty() -> TypingDots()
                else -> SelectionContainer { Markdown(m.text) }
            }
            if (!(isLast && generating) && (m.text.isNotEmpty())) {
                Row {
                    if (!m.error) TextButton(onClick = { clip.setText(AnnotatedString(m.text)) }) { Text("Копировать") }
                    if (isLast) TextButton(onClick = onRegenerate) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Повторить")
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(
                0.25f, 1f,
                infiniteRepeatable(tween(600), RepeatMode.Reverse, StartOffset(i * 150)),
                label = "d$i",
            )
            Box(Modifier.size(8.dp).alpha(a).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

// ───────────── ввод ─────────────

@Composable
private fun InputBar(generating: Boolean, onSend: (String) -> Boolean, onStop: () -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        TextField(
            value = text, onValueChange = { text = it },
            placeholder = { Text("Сообщение") },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(26.dp),
            maxLines = 6,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                focusedContainerColor = cs.surfaceContainerHigh, unfocusedContainerColor = cs.surfaceContainerHigh,
            ),
        )
        Spacer(Modifier.width(8.dp))
        if (generating) {
            FilledIconButton(onClick = onStop, modifier = Modifier.padding(bottom = 8.dp)) {
                Box(Modifier.size(14.dp).background(cs.onPrimary, RoundedCornerShape(3.dp)))
            }
        } else {
            FilledIconButton(
                onClick = { if (onSend(text)) text = "" },
                enabled = text.isNotBlank(),
                modifier = Modifier.padding(bottom = 8.dp),
            ) { Icon(Icons.AutoMirrored.Filled.Send, "Отправить") }
        }
    }
}

// ───────────── диалоги ─────────────

@Composable
private fun ProviderDialog(initial: Provider?, canDelete: Boolean, onSave: (Provider) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: ApiType.GEMINI) }
    var url by remember { mutableStateOf(initial?.baseUrl ?: ApiType.GEMINI.defaultUrl) }
    var key by remember { mutableStateOf(initial?.apiKey ?: "") }
    var models by remember { mutableStateOf(initial?.models?.joinToString(", ") ?: "gemma-3-27b-it") }
    var show by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var avail by remember { mutableStateOf<List<String>?>(null) }
    var loadingList by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val list = models.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val ok = name.isNotBlank() && url.isNotBlank() && list.isNotEmpty() && (type == ApiType.OPENAI || key.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Добавить API" else "Настройки API") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApiType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { if (url.isBlank() || url == type.defaultUrl) url = t.defaultUrl; type = t },
                            label = { Text(t.label) },
                        )
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it }, label = { Text("Адрес API") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    key, { key = it }, label = { Text("API-ключ") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) "Скрыть" else "Показать") } },
                )
                OutlinedTextField(
                    models, { models = it }, label = { Text("Название модели") }, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Можно несколько через запятую") },
                )
                OutlinedButton(
                    enabled = ok && !testing,
                    onClick = {
                        testing = true; result = null
                        val draft = Provider("t", name.trim(), type, url.trim(), key.trim(), list)
                        scope.launch { result = Api.test(draft, list.first()); testing = false }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (testing) "Проверяю…" else "Проверить подключение") }
                OutlinedButton(
                    enabled = url.isNotBlank() && (type == ApiType.OPENAI || key.isNotBlank()) && !loadingList,
                    onClick = {
                        loadingList = true; result = null
                        val draft = Provider("t", name.trim(), type, url.trim(), key.trim(), list.ifEmpty { listOf("x") })
                        scope.launch {
                            try { avail = Api.listModels(draft) } catch (e: Exception) { result = "✖ " + (e.message ?: e.javaClass.simpleName) }
                            loadingList = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (loadingList) "Загружаю…" else "Список доступных моделей") }
                avail?.let { l ->
                    Text(
                        if (l.isEmpty()) "Моделей не найдено" else "Нажми на модель, чтобы подставить:",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    l.take(80).forEach { m ->
                        Text(
                            m, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().clickable { models = m; result = null }.padding(vertical = 6.dp),
                        )
                    }
                }
                result?.let {
                    Text(
                        it, style = MaterialTheme.typography.bodySmall,
                        color = if (it.startsWith("✅")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ok,
                onClick = { onSave(Provider(initial?.id ?: newId(), name.trim(), type, url.trim(), key.trim(), list)) },
            ) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (initial != null && canDelete) TextButton(onClick = onDelete) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

@Composable
private fun RenameDialog(current: String, onOk: (String) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переименовать чат") },
        text = { OutlinedTextField(t, { t = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(enabled = t.isNotBlank(), onClick = { onOk(t) }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
