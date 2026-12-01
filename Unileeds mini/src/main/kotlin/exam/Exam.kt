package exam

import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

data class ExamEntry(
    val moduleCode: String,
    val moduleName: String,
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val building: String,
    val room: String,
    val seatNumber: String,
    val examType: String
)

private const val HEADER = "moduleCode,moduleName,examDate,startTime,endTime,building,room,seatNumber,examType"
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)

fun parseDate(value: String): LocalDate {
    require(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value))
    return LocalDate.parse(value).also { require(it.year in 1..9999) }
}

/** Deliberately small CSV format: nine non-empty, unquoted fields per line. */
fun readExams(path: Path): List<ExamEntry> {
    val lines = Files.readAllLines(path)
    require(lines.isNotEmpty() && lines.first().removePrefix("\uFEFF") == HEADER) { "Invalid CSV header" }
    return lines.drop(1).filter { it.isNotBlank() }.map { line ->
        require('"' !in line) { "Quoted CSV fields are not supported" }
        val fields = line.split(',').map(String::trim)
        require(fields.size == 9 && fields.all { it.isNotEmpty() }) { "Invalid CSV fields" }
        val start = LocalTime.parse(fields[3], timeFormat)
        val end = LocalTime.parse(fields[4], timeFormat)
        require(end > start) { "Exam must end after its start" }
        ExamEntry(
            moduleCode = fields[0],
            moduleName = fields[1],
            date = parseDate(fields[2]),
            startTime = start,
            endTime = end,
            building = fields[5],
            room = fields[6],
            seatNumber = fields[7],
            examType = fields[8]
        )
    }
}

/** Default order: soonest exam first, then by start time and module code. */
fun sortedExams(entries: List<ExamEntry>): List<ExamEntry> =
    entries.sortedWith(compareBy({ it.date }, { it.startTime }, { it.endTime }, { it.moduleCode }))

/** Case-insensitive filter on module code, module name or exam building. */
fun filterExams(entries: List<ExamEntry>, query: String): List<ExamEntry> {
    val needle = query.trim()
    if (needle.isEmpty()) return entries
    return entries.filter {
        it.moduleCode.contains(needle, ignoreCase = true) ||
            it.moduleName.contains(needle, ignoreCase = true) ||
            it.building.contains(needle, ignoreCase = true)
    }
}
