package app.ychebahelper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

private val Blue = Color(0xFF2F6FE4)
private val Grad = Brush.horizontalGradient(listOf(Color(0xFF3F6FE0), Color(0xFF2AB7A9)))

data class HwDraft(val id: Long?, val date: LocalDate, val subject: String, val text: String, val bookId: String?, val page: String, val done: Boolean)
data class NoteDraft(val id: Long?, val date: LocalDate?, val title: String, val body: String)

@Composable
fun App() {
    val ctx = LocalContext.current
    val st = remember { AppState(ctx.applicationContext) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var reader by remember { mutableStateOf<Pair<String, Int>?>(null) } // bookId -> индекс страницы в файле
    var hwDraft by remember { mutableStateOf<HwDraft?>(null) }
    var noteDraft by remember { mutableStateOf<NoteDraft?>(null) }
    val dark = when (st.theme) { 0 -> false; 1 -> true; else -> isSystemInDarkTheme() }

    fun openBook(bookId: String, printedPage: Int?) {
        val idx = if (printedPage == null) st.lastPage(bookId) else (printedPage + st.offset(bookId) - 1).coerceAtLeast(0)
        reader = bookId to idx
    }

    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(primary = Color(0xFF8AB4FF))
        else lightColorScheme(primary = Blue, background = Color(0xFFF5F7FB), surface = Color.White)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val r = reader
            val book = bookById(r?.first)
            if (r != null && book != null) {
                BackHandler { reader = null }
                ReaderScreen(
                    book, r.second, st.offset(book.id),
                    onClose = { reader = null },
                    onIdx = { st.setLastPage(book.id, it) },
                    onOffset = { st.setOffset(book.id, it) },
                    onAddHw = { p -> hwDraft = HwDraft(null, LocalDate.now().plusDays(1), book.subject, "", book.id, p.toString(), false) }
                )
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar {
                            listOf("День" to "🏠", "Задания" to "✅", "Заметки" to "📝", "Учебники" to "📚", "Уроки" to "🗓️")
                                .forEachIndexed { i, (t, e) ->
                                    NavigationBarItem(
                                        selected = tab == i, onClick = { tab = i },
                                        icon = { Text(e, fontSize = 22.sp) },
                                        label = { Text(t, fontSize = 11.sp, maxLines = 1) }
                                    )
                                }
                        }
                    }
                ) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize()) {
                        when (tab) {
                            0 -> DayScreen(st,
                                onAddHw = { d -> hwDraft = HwDraft(null, d, "", "", null, "", false) },
                                onAddNote = { d -> noteDraft = NoteDraft(null, d, "", "") },
                                onEditHw = { hwDraft = it.toDraft() },
                                onEditNote = { noteDraft = NoteDraft(it.id, it.date, it.title, it.body) },
                                onOpenBook = ::openBook)
                            1 -> TasksScreen(st,
                                onAdd = { hwDraft = HwDraft(null, LocalDate.now().plusDays(1), "", "", null, "", false) },
                                onEdit = { hwDraft = it.toDraft() }, onOpenBook = ::openBook)
                            2 -> NotesScreen(st,
                                onAdd = { noteDraft = NoteDraft(null, null, "", "") },
                                onEdit = { noteDraft = NoteDraft(it.id, it.date, it.title, it.body) })
                            3 -> BooksScreen(st, onOpen = { openBook(it, null) })
                            else -> ScheduleScreen(st)
                        }
                    }
                }
            }
            hwDraft?.let { d ->
                HwDialog(d, st.subjects(), onSave = { h -> st.saveHw(h); hwDraft = null },
                    onDelete = { id -> st.deleteHw(id); hwDraft = null }, onDismiss = { hwDraft = null }, newId = st::newId)
            }
            noteDraft?.let { d ->
                NoteDialog(d, onSave = { n -> st.saveNote(n); noteDraft = null },
                    onDelete = { id -> st.deleteNote(id); noteDraft = null }, onDismiss = { noteDraft = null }, newId = st::newId)
            }
        }
    }
}

private fun Hw.toDraft() = HwDraft(id, date, subject, text, bookId, page?.toString() ?: "", done)

// ---------- общие элементы ----------

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), RoundedCornerShape(20.dp),
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), CardDefaults.cardElevation(2.dp)
    ) { Column(Modifier.padding(16.dp), content = content) }

@Composable
fun Title(t: String, trailing: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 8.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing()
    }

@Composable
fun SectionLabel(t: String) = Text(t, Modifier.padding(20.dp, 14.dp, 16.dp, 4.dp), color = MaterialTheme.colorScheme.primary,
    fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun Fab(onClick: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.padding(20.dp).size(60.dp).background(Grad, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Add, "Добавить", tint = Color.White, modifier = Modifier.size(30.dp))
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val s = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                s.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("Выбрать") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    ) { DatePicker(s) }
}

@Composable
fun DayChips(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val today = remember { LocalDate.now() }
    val days = remember { (-7..60).map { today.plusDays(it.toLong()) } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = 4)
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(days) { d ->
            val sel = d == selected
            val fg = if (sel) Color.White else MaterialTheme.colorScheme.onSurface
            Column(
                Modifier.size(56.dp).background(
                    if (sel) Grad else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)), CircleShape
                ).clickable { onSelect(d) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text("${d.dayOfMonth}", fontSize = 18.sp, color = fg, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                Text(d.ruDow(), fontSize = 11.sp, color = fg)
            }
        }
    }
}

@Composable
fun HwCard(h: Hw, onToggle: () -> Unit, onClick: () -> Unit, onOpenBook: (String, Int?) -> Unit) {
    val overdue = !h.done && h.date < LocalDate.now()
    CardBox(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(h.subject, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                    color = if (h.done) Color.Gray else MaterialTheme.colorScheme.onSurface)
                if (h.text.isNotBlank()) Text(h.text, color = Color.Gray, maxLines = 4, overflow = TextOverflow.Ellipsis)
                if (overdue) Text("Просрочено · ${h.date.ruLong()}", color = Color(0xFFD64545), fontSize = 13.sp)
                val b = bookById(h.bookId)
                if (b != null) TextButton({ onOpenBook(b.id, h.page) }, contentPadding = PaddingValues(0.dp)) {
                    Text("📖 ${b.title}" + (h.page?.let { ", стр. $it" } ?: ""))
                }
            }
            Checkbox(h.done, { onToggle() })
        }
    }
}

// ---------- День ----------

@Composable
fun DayScreen(
    st: AppState, onAddHw: (LocalDate) -> Unit, onAddNote: (LocalDate) -> Unit,
    onEditHw: (Hw) -> Unit, onEditNote: (Note) -> Unit, onOpenBook: (String, Int?) -> Unit
) {
    var sel by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var picker by remember { mutableStateOf(false) }
    var themeMenu by remember { mutableStateOf(false) }
    val day = LocalDate.parse(sel)
    val lessons = st.lessons(day)
    val hws = st.hw.filter { it.date == day }
    val notes = st.notes.filter { it.date == day }
    val hwSubjects = hws.map { it.subject.lowercase() }.toSet()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Title(day.ruTitle()) {
                IconButton({ picker = true }) { Icon(Icons.Default.DateRange, "Календарь") }
                Box {
                    IconButton({ themeMenu = true }) { Icon(Icons.Default.Settings, "Тема") }
                    DropdownMenu(themeMenu, { themeMenu = false }) {
                        listOf("Светлая тема", "Тёмная тема", "Как в системе").forEachIndexed { i, t ->
                            DropdownMenuItem({ Text(if (st.theme == i) "✓ $t" else t) }, { st.changeTheme(i); themeMenu = false })
                        }
                    }
                }
            }
        }
        item { DayChips(day) { sel = it.toString() } }
        item {
            Row(Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip({ onAddHw(day) }, { Text("+ Задание") })
                AssistChip({ onAddNote(day) }, { Text("+ Заметка") })
            }
        }
        item { SectionLabel("УРОКИ") }
        if (lessons.isEmpty()) item { Text("В этот день уроков нет — отдыхай 🎉", Modifier.padding(20.dp, 4.dp), color = Color.Gray) }
        items(lessons.size) { i ->
            val s = lessons[i]
            val slot = SLOTS.getOrNull(i)
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(60.dp)) {
                        Text(slot?.first ?: "–", fontWeight = FontWeight.Bold)
                        Text(slot?.second ?: "", color = Color.Gray, fontSize = 13.sp)
                    }
                    Text(s, Modifier.weight(1f), fontSize = 17.sp)
                    if (s.lowercase() in hwSubjects) Text("ДЗ", color = Blue, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
                    bookFor(s)?.let { b -> TextButton({ onOpenBook(b.id, null) }) { Text("📖") } }
                }
            }
        }
        item { SectionLabel("ЗАДАНИЯ НА ЭТОТ ДЕНЬ") }
        if (hws.isEmpty()) item { Text("Заданий нет", Modifier.padding(20.dp, 4.dp), color = Color.Gray) }
        items(hws, key = { it.id }) { h -> HwCard(h, { st.toggleHw(h.id) }, { onEditHw(h) }, onOpenBook) }
        item { SectionLabel("ЗАМЕТКИ") }
        if (notes.isEmpty()) item { Text("Заметок нет", Modifier.padding(20.dp, 4.dp), color = Color.Gray) }
        items(notes, key = { it.id }) { n -> NoteCard(n) { onEditNote(n) } }
    }
    if (picker) DatePickDialog(day, { sel = it.toString() }, { picker = false })
}

// ---------- Задания ----------

@Composable
fun TasksScreen(st: AppState, onAdd: () -> Unit, onEdit: (Hw) -> Unit, onOpenBook: (String, Int?) -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 активные, 1 выполненные, 2 все
    val list = st.hw.filter { mode == 2 || (mode == 0) != it.done }.sortedWith(compareBy({ it.date }, { it.id }))
        .let { if (mode == 1) it.reversed() else it }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item { Title("Задания") }
            item {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Активные", "Выполненные", "Все").forEachIndexed { i, t -> FilterChip(mode == i, { mode = i }, { Text(t) }) }
                }
            }
            if (list.isEmpty()) item {
                Text(if (mode == 0) "Все задания сделаны 🎉\nНажми «+», чтобы добавить новое." else "Пока пусто",
                    Modifier.padding(24.dp), color = Color.Gray)
            }
            list.groupBy { it.date }.forEach { (d, g) ->
                item(key = "h$d") { SectionLabel(d.ruTitle().uppercase()) }
                items(g, key = { it.id }) { h -> HwCard(h, { st.toggleHw(h.id) }, { onEdit(h) }, onOpenBook) }
            }
        }
        Fab(onAdd, Modifier.align(Alignment.BottomEnd))
    }
}

// ---------- Заметки ----------

@Composable
fun NoteCard(n: Note, onClick: () -> Unit) = CardBox(Modifier.clickable(onClick = onClick)) {
    if (n.date != null) Text(n.date.ruTitle(), color = Blue, fontSize = 13.sp)
    if (n.title.isNotBlank()) Text(n.title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    if (n.body.isNotBlank()) Text(n.body, color = Color.Gray, maxLines = 6, overflow = TextOverflow.Ellipsis)
}

@Composable
fun NotesScreen(st: AppState, onAdd: () -> Unit, onEdit: (Note) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val list = st.notes.filter { q.isBlank() || it.title.contains(q, true) || it.body.contains(q, true) }
        .sortedWith(compareByDescending<Note> { it.date ?: LocalDate.MIN }.thenByDescending { it.id })
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item { Title("Заметки") }
            item {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
                    placeholder = { Text("Поиск по заметкам") }, leadingIcon = { Icon(Icons.Default.Search, null) })
            }
            if (list.isEmpty()) item { Text("Заметок пока нет. Нажми «+».", Modifier.padding(24.dp), color = Color.Gray) }
            items(list, key = { it.id }) { n -> NoteCard(n) { onEdit(n) } }
        }
        Fab(onAdd, Modifier.align(Alignment.BottomEnd))
    }
}

// ---------- Учебники ----------

@Composable
fun BooksScreen(st: AppState, onOpen: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Title("Учебники · 8 класс") }
        items(BOOKS, key = { it.id }) { b ->
            val last = st.lastPage(b.id)
            val printed = last + 1 - st.offset(b.id)
            CardBox(Modifier.clickable { onOpen(b.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).background(Color(b.color).copy(alpha = .18f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Text(b.emoji, fontSize = 32.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (last > 0) "Продолжить: " + (if (printed >= 1) "стр. $printed" else "файл, стр. ${last + 1}") else "Открыть учебник",
                            color = Color.Gray)
                    }
                    Icon(Icons.Default.KeyboardArrowRight, null, tint = Color.Gray)
                }
            }
        }
        item {
            Text("Внутри учебника: листай кнопками или касанием краёв страницы, двойное касание или щипок — увеличить, " +
                "«Перейти» — к нужной странице, «+ ДЗ» — записать задание с этой страницей.",
                Modifier.padding(20.dp), color = Color.Gray, fontSize = 13.sp)
        }
    }
}

// ---------- Расписание ----------

@Composable
fun ScheduleScreen(st: AppState) {
    var dow by rememberSaveable { mutableIntStateOf(minOf(LocalDate.now().dayOfWeek.value, 6)) }
    var dialog by remember { mutableStateOf<Pair<Int, String>?>(null) } // индекс (-1 = новый) и текст
    val lessons = st.schedule[dow] ?: emptyList()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item { Title("Расписание уроков") }
            item {
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..6).forEach { d -> FilterChip(dow == d, { dow = d }, { Text(dowName(d)) }) }
                }
            }
            if (lessons.isEmpty()) item { Text("Уроков нет. Нажми «+», чтобы добавить.", Modifier.padding(24.dp), color = Color.Gray) }
            items(lessons.size) { i ->
                CardBox(Modifier.clickable { dialog = i to lessons[i] }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(28.dp), fontWeight = FontWeight.Bold, color = Blue)
                        Column(Modifier.weight(1f)) {
                            Text(lessons[i], fontSize = 17.sp)
                            SLOTS.getOrNull(i)?.let { Text("${it.first}–${it.second}", color = Color.Gray, fontSize = 13.sp) }
                        }
                        IconButton({ if (i > 0) st.setLessons(dow, lessons.toMutableList().also { it.add(i - 1, it.removeAt(i)) }) }, enabled = i > 0) {
                            Icon(Icons.Default.KeyboardArrowUp, "Выше")
                        }
                        IconButton({ st.setLessons(dow, lessons.toMutableList().also { it.removeAt(i) }) }) { Icon(Icons.Default.Delete, "Удалить") }
                    }
                }
            }
        }
        Fab({ dialog = -1 to "" }, Modifier.align(Alignment.BottomEnd))
    }
    dialog?.let { (i, init) ->
        var t by remember { mutableStateOf(init) }
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(if (i < 0) "Новый урок" else "Изменить урок") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(t, { t = it }, label = { Text("Предмет") }, singleLine = true)
                    SubjectChips(st.subjects()) { t = it }
                }
            },
            confirmButton = {
                TextButton({
                    if (t.isNotBlank()) st.setLessons(dow, lessons.toMutableList().also { if (i < 0) it.add(t.trim()) else it[i] = t.trim() })
                    dialog = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton({ dialog = null }) { Text("Отмена") } }
        )
    }
}

@Composable
fun SubjectChips(subjects: List<String>, onPick: (String) -> Unit) =
    LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(subjects) { s -> SuggestionChip({ onPick(s) }, { Text(s) }) }
    }

// ---------- Диалоги ----------

@Composable
fun HwDialog(d: HwDraft, subjects: List<String>, onSave: (Hw) -> Unit, onDelete: (Long) -> Unit, onDismiss: () -> Unit, newId: () -> Long) {
    var date by remember { mutableStateOf(d.date) }
    var subject by remember { mutableStateOf(d.subject) }
    var text by remember { mutableStateOf(d.text) }
    var bookId by remember { mutableStateOf(d.bookId) }
    var page by remember { mutableStateOf(d.page) }
    var picker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (d.id == null) "Новое задание" else "Задание") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedButton({ picker = true }, Modifier.fillMaxWidth()) { Text("📅 На ${date.ruTitle()}") }
                OutlinedTextField(subject, {
                    subject = it
                    if (bookId == null) bookFor(it)?.let { b -> bookId = b.id }
                }, label = { Text("Предмет") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SubjectChips(subjects) { s -> subject = s; bookFor(s)?.let { bookId = it.id } }
                OutlinedTextField(text, { text = it }, label = { Text("Что задали") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Text("Учебник (необязательно)", Modifier.padding(top = 12.dp), fontSize = 13.sp, color = Color.Gray)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { FilterChip(bookId == null, { bookId = null }, { Text("Без учебника") }) }
                    items(BOOKS) { b -> FilterChip(bookId == b.id, { bookId = b.id }, { Text(b.title) }) }
                }
                if (bookId != null) OutlinedTextField(page, { page = it.filter(Char::isDigit).take(4) }, label = { Text("Страница") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.padding(top = 4.dp))
                if (d.id != null) TextButton({ onDelete(d.id) }) { Text("Удалить задание", color = Color(0xFFD64545)) }
            }
        },
        confirmButton = {
            TextButton({
                if (subject.isNotBlank()) onSave(Hw(d.id ?: newId(), date, subject.trim(), text.trim(), bookId, page.toIntOrNull().takeIf { bookId != null }, d.done))
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
    if (picker) DatePickDialog(date, { date = it }, { picker = false })
}

@Composable
fun NoteDialog(d: NoteDraft, onSave: (Note) -> Unit, onDelete: (Long) -> Unit, onDismiss: () -> Unit, newId: () -> Long) {
    var date by remember { mutableStateOf(d.date) }
    var title by remember { mutableStateOf(d.title) }
    var body by remember { mutableStateOf(d.body) }
    var picker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (d.id == null) "Новая заметка" else "Заметка") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, label = { Text("Заголовок") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it }, label = { Text("Текст") }, minLines = 4, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ picker = true }, Modifier.weight(1f)) { Text(date?.let { "📅 ${it.ruTitle()}" } ?: "📅 Без даты") }
                    if (date != null) TextButton({ date = null }) { Text("Сбросить") }
                }
                if (d.id != null) TextButton({ onDelete(d.id) }) { Text("Удалить заметку", color = Color(0xFFD64545)) }
            }
        },
        confirmButton = {
            TextButton({
                if (title.isNotBlank() || body.isNotBlank()) onSave(Note(d.id ?: newId(), date, title.trim(), body.trim()))
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
    if (picker) DatePickDialog(date ?: LocalDate.now(), { date = it }, { picker = false })
}
