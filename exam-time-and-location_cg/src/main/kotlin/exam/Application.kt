package exam

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.http.content.*
import io.ktor.server.pebble.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.pebbletemplates.pebble.loader.ClasspathLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Path
import java.time.DateTimeException
import java.time.format.DateTimeFormatter
import java.util.Locale

fun main(args: Array<String>) = io.ktor.server.netty.EngineMain.main(args)

fun Application.module() {
    examModule(Path.of(System.getenv("EXAM_CSV") ?: "data/exams.csv"))
}

fun Application.examModule(csvPath: Path) {
    install(Pebble) { loader(ClasspathLoader().apply { prefix = "templates" }); autoEscaping(true) }
    routing {
        get("/") { call.respondRedirect("/exam") }
        staticResources("/exam/static", "static")
        get("/exam") {
            call.response.header(HttpHeaders.CacheControl, "no-store")
            val query = call.request.queryParameters["q"]?.trim().orEmpty()
            var status = HttpStatusCode.OK
            var error: String? = null
            var entries = emptyList<ExamEntry>()
            try {
                entries = withContext(Dispatchers.IO) { readExams(csvPath) }
            } catch (_: IOException) {
                status = HttpStatusCode.ServiceUnavailable
                error = "We couldn't load the exam schedule. Please try again later."
                log.warn("Exam CSV file could not be read")
            } catch (_: IllegalArgumentException) {
                status = HttpStatusCode.ServiceUnavailable
                error = "We couldn't load the exam schedule. Please try again later."
                log.warn("Exam CSV file contains invalid data")
            } catch (_: DateTimeException) {
                status = HttpStatusCode.ServiceUnavailable
                error = "We couldn't load the exam schedule. Please try again later."
                log.warn("Exam CSV file contains invalid dates or times")
            }
            val allExams = sortedExams(entries)
            val visibleExams = filterExams(allExams, query)
            val cards = visibleExams.map { exam ->
                mapOf(
                    "code" to exam.moduleCode,
                    "name" to exam.moduleName,
                    "isoDate" to exam.date.toString(),
                    "dayNumber" to exam.date.dayOfMonth.toString().padStart(2, '0'),
                    "monthYear" to exam.date.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK)).uppercase(Locale.UK),
                    "weekday" to exam.date.format(DateTimeFormatter.ofPattern("EEE", Locale.UK)),
                    "start" to exam.startTime.toString(),
                    "end" to exam.endTime.toString(),
                    "building" to exam.building,
                    "room" to exam.room,
                    "seat" to exam.seatNumber,
                    "type" to exam.examType
                )
            }
            val shortDateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)
            val range = if (allExams.isEmpty()) "" else
                "${allExams.first().date.format(shortDateFormat)} to ${allExams.last().date.format(shortDateFormat)}"
            val model = mapOf(
                "exams" to cards, "count" to visibleExams.size, "total" to allExams.size,
                "query" to query, "hasQuery" to query.isNotEmpty(),
                "error" to (error ?: ""), "range" to range
            )
            call.respond(status, PebbleContent("exam.peb", model))
        }
    }
}
