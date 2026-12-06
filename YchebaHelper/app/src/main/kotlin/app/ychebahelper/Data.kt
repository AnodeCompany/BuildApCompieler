package app.ychebahelper

import android.content.Context
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class Book(val id: String, val title: String, val subject: String, val asset: String, val emoji: String, val color: Long)

val BOOKS = listOf(
    Book("rus", "Русский язык", "Русский язык", "books/russian.pdf", "✍️", 0xFFE4572E),
    Book("alg", "Алгебра", "Алгебра", "books/algebra.pdf", "📐", 0xFF3F6FE0),
    Book("bio", "Биология", "Биология", "books/biology.pdf", "🧬", 0xFF2E9E5B),
    Book("chem", "Химия", "Химия", "books/chemistry.pdf", "⚗️", 0xFF8E44AD),
    Book("eng", "Английский язык", "Английский язык", "books/english.pdf", "🇬🇧", 0xFFD9822B)
)

fun bookById(id: String?): Book? = BOOKS.firstOrNull { it.id == id }
fun bookFor(subject: String): Book? = BOOKS.firstOrNull {
    it.subject.equals(subject.trim(), true) || (it.id == "eng" && subject.trim().equals("Иностранный язык", true))
}

data class Hw(
    val id: Long, val date: LocalDate, val subject: String, val text: String,
    val bookId: String?, val page: Int?, val done: Boolean
)

data class Note(val id: Long, val date: LocalDate?, val title: String, val body: String)

val SLOTS = listOf(
    "08:30" to "09:10", "09:20" to "10:00", "10:15" to "10:55",
    "11:10" to "11:50", "12:05" to "12:45", "13:00" to "13:40", "13:55" to "14:35", "14:45" to "15:25"
)

private val DEFAULT_WEEK: Map<Int, List<String>> = mapOf(
    1 to listOf("Русский язык", "Алгебра", "Литература", "Химия", "Музыка", "Английский язык"),
    2 to listOf("Геометрия", "Физика", "История", "Биология", "Английский язык", "Физическая культура"),
    3 to listOf("Алгебра", "Русский язык", "География", "Литература", "Химия"),
    4 to listOf("Физика", "Геометрия", "Биология", "История", "Английский язык", "Музыка"),
    5 to listOf("Русский язык", "Алгебра", "География", "Физическая культура", "Литература"),
    6 to emptyList()
)

/** Всё хранится на устройстве (SharedPreferences), без интернета и аккаунтов. */
class AppState(ctx: Context) {
    private val sp = ctx.getSharedPreferences("ychebahelper", Context.MODE_PRIVATE)
    val hw = mutableStateListOf<Hw>()
    val notes = mutableStateListOf<Note>()
    val schedule = mutableStateMapOf<Int, List<String>>()
    var theme by mutableIntStateOf(2) // 0 светлая, 1 тёмная, 2 системная
    private var seq = 0L

    init {
        theme = sp.getInt("theme", 2)
        runCatching {
            val a = JSONArray(sp.getString("hw", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                hw += Hw(
                    o.getLong("id"), LocalDate.parse(o.getString("date")), o.getString("subject"), o.getString("text"),
                    o.optString("book").ifBlank { null }, if (o.has("page")) o.getInt("page") else null, o.optBoolean("done")
                )
            }
        }
        runCatching {
            val a = JSONArray(sp.getString("notes", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                notes += Note(o.getLong("id"), o.optString("date").ifBlank { null }?.let { LocalDate.parse(it) }, o.getString("title"), o.getString("body"))
            }
        }
        val saved = sp.getString("schedule", null)
        if (saved != null) runCatching {
            val o = JSONObject(saved)
            for (d in 1..6) {
                val a = o.optJSONArray(d.toString()) ?: JSONArray()
                schedule[d] = (0 until a.length()).map { a.getString(it) }
            }
        }
        if (schedule.isEmpty()) schedule.putAll(DEFAULT_WEEK)
    }

    fun newId(): Long { seq++; return System.currentTimeMillis() * 1000 + seq % 1000 }

    fun changeTheme(t: Int) { theme = t; sp.edit().putInt("theme", t).apply() }

    private fun saveHw() {
        val a = JSONArray()
        hw.forEach { h ->
            a.put(JSONObject().put("id", h.id).put("date", h.date.toString()).put("subject", h.subject).put("text", h.text)
                .apply { h.bookId?.let { put("book", it) }; h.page?.let { put("page", it) } }.put("done", h.done))
        }
        sp.edit().putString("hw", a.toString()).apply()
    }

    private fun saveNotes() {
        val a = JSONArray()
        notes.forEach { n ->
            a.put(JSONObject().put("id", n.id).put("date", n.date?.toString() ?: "").put("title", n.title).put("body", n.body))
        }
        sp.edit().putString("notes", a.toString()).apply()
    }

    fun saveHw(h: Hw) {
        val i = hw.indexOfFirst { it.id == h.id }
        if (i >= 0) hw[i] = h else hw.add(h)
        saveHw()
    }
    fun toggleHw(id: Long) {
        val i = hw.indexOfFirst { it.id == id }
        if (i >= 0) { hw[i] = hw[i].copy(done = !hw[i].done); saveHw() }
    }
    fun deleteHw(id: Long) { hw.removeAll { it.id == id }; saveHw() }

    fun saveNote(n: Note) {
        val i = notes.indexOfFirst { it.id == n.id }
        if (i >= 0) notes[i] = n else notes.add(n)
        saveNotes()
    }
    fun deleteNote(id: Long) { notes.removeAll { it.id == id }; saveNotes() }

    fun lessons(d: LocalDate): List<String> = schedule[d.dayOfWeek.value] ?: emptyList()
    fun setLessons(dow: Int, list: List<String>) {
        schedule[dow] = list
        val o = JSONObject()
        for (d in 1..6) o.put(d.toString(), JSONArray(schedule[d] ?: emptyList<String>()))
        sp.edit().putString("schedule", o.toString()).apply()
    }

    fun subjects(): List<String> =
        (schedule.values.flatten() + BOOKS.map { it.subject } + hw.map { it.subject }).distinct().sorted()

    // последняя открытая страница файла и сдвиг нумерации (номер в файле − номер на печатной странице)
    fun lastPage(bookId: String): Int = sp.getInt("page_$bookId", 0)
    fun setLastPage(bookId: String, p: Int) { sp.edit().putInt("page_$bookId", p).apply() }
    fun offset(bookId: String): Int = sp.getInt("off_$bookId", 0)
    fun setOffset(bookId: String, o: Int) { sp.edit().putInt("off_$bookId", o).apply() }
}

private val MONTHS = listOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря")
private val DOW_SHORT = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
private val DOW_FULL = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

fun LocalDate.ruDow() = DOW_SHORT[dayOfWeek.value - 1]
fun LocalDate.ruLong() = "$dayOfMonth ${MONTHS[monthValue - 1]}"
fun LocalDate.ruTitle(): String {
    val t = LocalDate.now()
    return when (this) {
        t -> "Сегодня, ${ruLong()}"
        t.plusDays(1) -> "Завтра, ${ruLong()}"
        t.minusDays(1) -> "Вчера, ${ruLong()}"
        else -> "${DOW_FULL[dayOfWeek.value - 1]}, ${ruLong()}"
    }
}
fun dowName(d: Int) = DOW_SHORT[d - 1].replaceFirstChar { it.uppercase() }
