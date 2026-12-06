package demo.diary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border as fBorder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

private val Blue = Color(0xFF1A6BDB)
private const val APP_NAME = "Школьный дневник"
private val Grad = Brush.horizontalGradient(listOf(Color(0xFF0B63CE), Color(0xFF2EB6F5)))

@Composable
fun App() {
    var theme by rememberSaveable { mutableIntStateOf(2) } // 0 светлая, 1 тёмная, 2 системная
    var onlyHw by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val done = remember { mutableStateListOf<Int>() }
    val extra = remember { mutableStateListOf<Homework>() }
    var stage by rememberSaveable { mutableIntStateOf(0) }
    val dark = when (theme) { 0 -> false; 1 -> true; else -> androidx.compose.foundation.isSystemInDarkTheme() }

    BackHandler(settings) { settings = false }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Blue) else lightColorScheme(primary = Blue, background = Color(0xFFF7F9FC), surface = Color.White)) {
        if (stage == 0) Splash { stage = 1 } else if (stage == 1) PinScreen { stage = 2 } else Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar {
                    listOf(
                        "Лента" to Icons.Default.Notifications, "Расписание" to Icons.Default.DateRange,
                        "Задания" to Icons.Default.Edit, "Оценки" to Icons.Default.Star, "Профиль" to Icons.Default.Person
                    ).forEachIndexed { i, (t, ic) ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i; settings = false },
                            icon = { Icon(ic, t) }, label = { Text(t, fontSize = 10.sp, maxLines = 1) })
                    }
                }
            }
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                Text(
                    "ДЕМОНСТРАЦИОННАЯ ВЕРСИЯ · данные вымышлены",
                    Modifier.fillMaxWidth().background(Color(0xFFFFE08A)).padding(6.dp),
                    color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                when {
                    settings -> SettingsScreen(theme, { theme = it }, onlyHw, { onlyHw = it }) { settings = false }
                    tab == 0 -> FeedScreen()
                    tab == 1 -> ScheduleScreen(onlyHw)
                    tab == 2 -> TasksScreen(done, extra)
                    tab == 3 -> GradesScreen()
                    else -> ProfileScreen { settings = true }
                }
            }
        }
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), RoundedCornerShape(24.dp),
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        CardDefaults.cardElevation(3.dp)) {
        Column(Modifier.padding(16.dp), content = content)
    }

@Composable
fun GradeBox(v: String) = Box(
    Modifier.size(48.dp).fBorder(1.dp, Blue.copy(alpha = .4f), RoundedCornerShape(12.dp)),
    contentAlignment = Alignment.Center
) { Text(v, fontSize = 22.sp, fontWeight = FontWeight.Bold) }

@Composable
fun Title(t: String) = Text(t, fontSize = 24.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(16.dp))

@Composable
fun DayChips(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val days = remember { (0..13).map { LocalDate.now().plusDays(it.toLong() - 3) } }
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(days) { d ->
            val sel = d == selected
            Column(
                Modifier.size(58.dp).background(if (sel) Grad else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)), CircleShape)
                    .clickable { onSelect(d) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text("${d.dayOfMonth}", fontSize = 18.sp, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface)
                Text(d.ruDow(), fontSize = 11.sp, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun FeedScreen() {
    data class Item(val date: LocalDate, val sort: Int, val kind: String, val title: String, val sub: String, val grade: Int?)
    val today = LocalDate.now()
    val items = remember {
        (DemoData.grades.mapIndexed { i, g -> Item(g.date, i, "оценки", g.subject, g.kind, g.value) } +
            DemoData.homework.filter { it.date <= today }.map { Item(it.date, it.id, "домашние задания", it.subject, it.text, null) })
            .sortedByDescending { it.date }
    }
    LazyColumn {
        item { Title("Лента") }
        items.groupBy { it.date }.forEach { (d, list) ->
            item { Text(if (d == today) "Сегодня, ${d.ruLong()}" else d.ruLong(), Modifier.padding(16.dp, 12.dp), color = Color.Gray) }
            items(list) { it ->
                CardBox {
                    Text(it.kind, color = Color.Gray, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        it.grade?.let { GradeBox("$it"); Spacer(Modifier.width(12.dp)) }
                        Column { Text(it.title, fontSize = 18.sp, fontWeight = FontWeight.Medium); Text(it.sub, color = Color.Gray) }
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduleScreen(onlyHw: Boolean) {
    var sel by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day = LocalDate.parse(sel)
    val hwSubjects = DemoData.homework.filter { it.date == day }.map { it.subject }.toSet()
    val lessons = DemoData.lessons(day).filter { !onlyHw || it.subject in hwSubjects }
    Column {
        Title("Расписание")
        DayChips(day) { sel = it.toString() }
        Spacer(Modifier.height(12.dp))
        if (lessons.isEmpty()) Text("Сегодня событий нет", Modifier.padding(32.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        LazyColumn { items(lessons.size) { i ->
            val l = lessons[i]
            CardBox { Row {
                Column(Modifier.width(64.dp)) { Text(l.start, fontWeight = FontWeight.Bold); Text(l.end, color = Color.Gray) }
                Text(l.subject, fontSize = 18.sp)
            } }
        } }
    }
}

@Composable
fun TasksScreen(done: MutableList<Int>, extra: MutableList<Homework>) {
    var sel by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var dialog by remember { mutableStateOf(false) }
    var subj by remember { mutableStateOf("") }
    var txt by remember { mutableStateOf("") }
    val day = LocalDate.parse(sel)
    val list = (DemoData.homework + extra).filter { it.date == day }
    Box(Modifier.fillMaxSize()) {
        Column {
            Title("Задания")
            DayChips(day) { sel = it.toString() }
            Spacer(Modifier.height(12.dp))
            LazyColumn { items(list) { h ->
                val ok = h.id in done
                CardBox(Modifier.clickable { if (ok) done.remove(h.id) else done.add(h.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.subject, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                            Text(h.text, color = Color.Gray)
                        }
                        Icon(Icons.Default.CheckCircle, null, tint = if (ok) Blue else Color.LightGray)
                    }
                }
            } }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(20.dp).size(64.dp).background(Grad, CircleShape)
            .clickable { dialog = true }, contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text("Новое задание") },
        text = { Column {
            OutlinedTextField(subj, { subj = it }, label = { Text("Предмет") }, singleLine = true)
            OutlinedTextField(txt, { txt = it }, label = { Text("Задание") })
        } },
        confirmButton = { TextButton({
            if (subj.isNotBlank()) extra.add(Homework(1000 + extra.size, day, subj, txt))
            subj = ""; txt = ""; dialog = false
        }) { Text("Добавить") } },
        dismissButton = { TextButton({ dialog = false }) { Text("Отмена") } }
    )
}

@Composable
fun Splash(next: () -> Unit) {
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1200); next() }
    Box(Modifier.fillMaxSize().background(Color(0xFFF7F9FC)), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Edit, null, Modifier.size(96.dp), tint = Blue)
        Text(APP_NAME, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp), fontSize = 22.sp, color = Color.Black)
    }
}

@Composable
fun PinScreen(onOk: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    fun press(c: Char) { val n = pin + c; pin = n; if (n.length == 4) onOk() }
    Column(Modifier.fillMaxSize().background(Color(0xFFF7F9FC)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(80.dp))
        Icon(Icons.Default.AccountCircle, null, Modifier.size(96.dp), tint = Color.Black)
        Text("Ученик", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        Spacer(Modifier.weight(1f))
        Text("Введите код", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            repeat(4) { i -> Box(Modifier.size(16.dp).background(if (i < pin.length) Blue else Color(0xFF9AA5BD), CircleShape)) }
        }
        Spacer(Modifier.weight(1f))
        listOf("123", "456", "789").forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                row.forEach { c -> TextButton({ press(c) }, Modifier.size(88.dp)) { Text("$c", fontSize = 38.sp, color = Blue) } }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            TextButton({ onOk() }, Modifier.size(88.dp)) { Text("Выйти", color = Blue) }
            TextButton({ press('0') }, Modifier.size(88.dp)) { Text("0", fontSize = 38.sp, color = Blue) }
            IconButton({ pin = pin.dropLast(1) }, Modifier.size(88.dp)) { Icon(Icons.Default.Clear, null, tint = Blue) }
        }
        Spacer(Modifier.height(16.dp))
        Text("Демо: подойдёт любой код", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun GradesScreen() {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 оценки, 1 статистика, 2 итоговые
    Column {
        Title("Оценки")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("По дате", "Статистика", "Итоговые").forEachIndexed { i, t ->
                FilterChip(mode == i, { mode = i }, { Text(t) })
            }
        }
        LazyColumn {
            when (mode) {
                0 -> DemoData.grades.groupBy { it.date }.forEach { (d, g) ->
                    item { Text(d.ruLong(), Modifier.padding(16.dp, 12.dp), color = Color.Gray) }
                    item { CardBox { g.forEach { x ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            GradeBox("${x.value}"); Spacer(Modifier.width(12.dp))
                            Column { Text(x.subject, fontSize = 17.sp, fontWeight = FontWeight.Medium); Text(x.kind, color = Color.Gray) }
                        }
                    } } }
                }
                1 -> {
                    item { CardBox { Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(DemoData.average().fmt(), fontSize = 40.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        Column { Text("Все предметы", fontWeight = FontWeight.Medium); Text("средний балл", color = Color.Gray) }
                    } } }
                    item { CardBox { DemoData.subjects.filter { s -> DemoData.grades.any { it.subject == s } }
                        .sortedByDescending { DemoData.average(it) }.forEach { s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            Text(s, Modifier.weight(1f)); Text(DemoData.average(s).fmt())
                        }
                    } } }
                }
                else -> item { CardBox {
                    var q by rememberSaveable { mutableIntStateOf(1) }
                    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1 чт.", "2 чт.", "3 чт.", "4 чт.", "Год").forEachIndexed { i, t ->
                            FilterChip(q == i, { q = i }, { Text(t, fontSize = 12.sp) })
                        }
                    }
                    Text(if (q == 1) "Сейчас показан прогноз итоговой оценки" else "Нет данных за этот период", color = Color.Gray)
                    if (q == 1) DemoData.subjects.forEach { s ->
                        val has = DemoData.grades.any { it.subject == s }
                        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            GradeBox(if (has) "${DemoData.forecast(DemoData.average(s))}" else "–")
                            Spacer(Modifier.width(12.dp)); Text(s, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                } }
            }
        }
    }
}

@Composable
fun ProfileScreen(openSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(110.dp).background(Blue.copy(alpha = .15f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Person, null, Modifier.size(64.dp), tint = Blue)
        }
        Text("Ученик", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        Text("8 «В» класс", color = Color.Gray)
        Spacer(Modifier.height(24.dp))
        listOf("Питание" to {}, "Настройки" to openSettings, "Помощь и поддержка" to {}, "Выбор региона" to {}, "Мой профиль" to {}, "О приложении" to {})
            .forEach { (t, a) ->
                Card(Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { a() }, RoundedCornerShape(18.dp)) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t, Modifier.weight(1f), fontSize = 17.sp); Icon(Icons.Default.KeyboardArrowRight, null, tint = Color.Gray)
                    }
                }
            }
    }
}

@Composable
fun SettingsScreen(theme: Int, setTheme: (Int) -> Unit, onlyHw: Boolean, setOnlyHw: (Boolean) -> Unit, back: () -> Unit) {
    var hwMode by rememberSaveable { mutableIntStateOf(0) }
    var gradeMode by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.Default.ArrowBack, null) }
            Text("Настройки", fontSize = 24.sp, fontWeight = FontWeight.Medium)
        }
        CardBox { Text("Оформление", fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Светлая", "Тёмная", "Системная").forEachIndexed { i, t -> FilterChip(theme == i, { setTheme(i) }, { Text(t) }) }
            } }
        CardBox { Text("Домашнее задание", fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(hwMode == 0, { hwMode = 0 }); Text("По дням"); Spacer(Modifier.width(12.dp))
                RadioButton(hwMode == 1, { hwMode = 1 }); Text("По неделям")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Показывать предметы только с домашним заданием", Modifier.weight(1f)); Switch(onlyHw, setOnlyHw)
            } }
        CardBox { Text("Оценки", fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(gradeMode == 0, { gradeMode = 0 }); Text("По дате"); Spacer(Modifier.width(12.dp))
                RadioButton(gradeMode == 1, { gradeMode = 1 }); Text("По предметам")
            } }
    }
}
