package demo.diary

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.random.Random
import kotlin.math.floor

data class Lesson(val subject: String, val start: String, val end: String)
data class Grade(val date: LocalDate, val subject: String, val value: Int, val kind: String)
data class Homework(val id: Int, val date: LocalDate, val subject: String, val text: String)

/** Все данные ВЫМЫШЛЕНЫ и генерируются на устройстве по расписанию. */
object DemoData {
    private val times = listOf(
        "08:30" to "09:10", "09:20" to "10:00", "10:15" to "10:55",
        "11:10" to "11:50", "12:05" to "12:45", "13:00" to "13:40"
    )
    private val week: Map<DayOfWeek, List<String>> = mapOf(
        DayOfWeek.MONDAY to listOf("Русский язык", "Алгебра", "Литература", "Химия", "Музыка", "Иностранный язык"),
        DayOfWeek.TUESDAY to listOf("Геометрия", "Физика", "История", "Биология", "Иностранный язык", "Физическая культура"),
        DayOfWeek.WEDNESDAY to listOf("Алгебра", "Русский язык", "География", "Литература", "Практикум по русскому языку", "Химия"),
        DayOfWeek.THURSDAY to listOf("Физика", "Геометрия", "Биология", "История", "Иностранный язык", "Музыка"),
        DayOfWeek.FRIDAY to listOf("Русский язык", "Алгебра", "География", "Физическая культура", "Литература", "Практикум по русскому языку")
    )
    private val kinds = listOf("Ответ на уроке", "Домашняя работа", "Самостоятельная работа", "Практическая работа")

    fun lessons(d: LocalDate): List<Lesson> =
        (week[d.dayOfWeek] ?: emptyList()).mapIndexed { i, s -> Lesson(s, times[i].first, times[i].second) }

    val subjects: List<String> by lazy { week.values.flatten().distinct().sorted() }

    val grades: List<Grade> by lazy {
        val today = LocalDate.now()
        var d = today.minusDays(40)
        val out = mutableListOf<Grade>()
        while (!d.isAfter(today)) {
            week[d.dayOfWeek]?.forEach { s ->
                val r = Random(d.toEpochDay() * 31 + s.hashCode())
                if (r.nextInt(100) < 30) out += Grade(d, s, 5, kinds[r.nextInt(kinds.size)])
            }
            d = d.plusDays(1)
        }
        out.sortedByDescending { it.date }
    }

    val homework: List<Homework> by lazy {
        val today = LocalDate.now()
        var id = 0
        val out = mutableListOf<Homework>()
        for (off in -4..14) {
            val d = today.plusDays(off.toLong())
            week[d.dayOfWeek]?.forEach { s ->
                val r = Random(d.toEpochDay() * 17 + s.hashCode())
                if (r.nextInt(100) < 60) {
                    val p = 10 + r.nextInt(40)
                    val t = when (s) {
                        "Алгебра", "Геометрия" -> "П.${p % 20 + 1}, № ${p * 3}"
                        "Музыка", "Иностранный язык" -> "Стр. $p"
                        "География", "История", "Биология" -> "§${p % 30 + 1}"
                        else -> "§${p % 20 + 1}, упр. ${p * 3}"
                    }
                    out += Homework(id++, d, s, t)
                }
            }
        }
        out
    }

    fun average(subject: String? = null): Double {
        val g = grades.filter { subject == null || it.subject == subject }
        return if (g.isEmpty()) 0.0 else g.map { it.value }.average()
    }

    fun forecast(avg: Double): Int = floor(avg + 0.5).toInt()
}

fun LocalDate.ruDow() = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("ru")).lowercase()
fun LocalDate.ruLong(): String =
    "$dayOfMonth ${month.getDisplayName(TextStyle.FULL, Locale("ru")).let { it.dropLast(1) + "я" }}"
fun Double.fmt(): String = String.format(Locale("ru"), "%.1f", this)
