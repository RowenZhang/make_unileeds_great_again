package campus.hub

import campus.found.lostFoundModule
import campus.found.Items
import exam.examModule
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.http.content.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.pebbletemplates.pebble.PebbleEngine
import io.pebbletemplates.pebble.loader.ClasspathLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import notifications.notificationRoutes
import timetable.readTimetable
import timetable.timetableModule
import java.io.StringWriter
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val templates = PebbleEngine.Builder()
    .loader(ClasspathLoader().apply { prefix = "templates/" })
    .autoEscaping(true).build()

suspend fun ApplicationCall.page(template: String, model: Map<String, Any?> = emptyMap(),
                                 status: HttpStatusCode = HttpStatusCode.OK) {
    val section = request.path().trim('/').substringBefore('/').ifEmpty { "home" }
    val html = StringWriter()
    templates.getTemplate(template).evaluate(html, model + ("section" to section))
    respondText(html.toString(), ContentType.Text.Html.withCharset(Charsets.UTF_8), status)
}

private val london = ZoneId.of("Europe/London")
private val dateLabel = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.UK)
private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

private fun nextSession(path: Path, now: ZonedDateTime): Map<String, Any?> {
    val rows = readTimetable(path)
    val next = rows.asSequence().filter { it.date.atTime(it.startTime).atZone(london) >= now }
        .minWithOrNull(compareBy({ it.date }, { it.startTime }, { it.moduleCode }))
    val updated = Files.getLastModifiedTime(path).toInstant().atZone(london)
        .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK))
    return mapOf("next" to next, "sessionDate" to next?.date?.format(shortDate),
        "sourceDate" to updated, "sampleDate" to rows.maxOfOrNull { it.date }?.toString())
}

fun Application.campus(clock: Clock = Clock.system(london)) {
    val timetablePath = Path.of(System.getenv("TIMETABLE_CSV") ?: "data/timetable.csv")
    val noticePath = Path.of(System.getenv("NOTIFICATIONS_FILE") ?: "data/notices.tsv")
    timetableModule(timetablePath, clock)
    examModule(Path.of(System.getenv("EXAM_CSV") ?: "data/exams.csv"))
    lostFoundModule(Path.of(System.getenv("LOST_FOUND_DATA") ?: "data/items"))
    routing {
        staticResources("/hub", "hub")
        notificationRoutes(noticePath, clock)
        get("/") {
            val now = clock.instant().atZone(london)
            val view = try {
                withContext(Dispatchers.IO) { nextSession(timetablePath, now) }
            } catch (_: IOException) {
                mapOf("sessionError" to true)
            } catch (_: IllegalArgumentException) {
                mapOf("sessionError" to true)
            } catch (_: DateTimeException) {
                mapOf("sessionError" to true)
            }
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.page("home.peb", view + ("today" to now.format(dateLabel)))
        }
        get("/planner") { call.page("planner.peb") }
    }
}

fun main(args: Array<String>) {
    if (args.contentEquals(arrayOf("--load-examples"))) {
        val path = Path.of(System.getenv("LOST_FOUND_DATA") ?: "data/items")
        println(if (Items(path).importExamples()) "Examples added." else "Already imported.")
        return
    }
    val port = (System.getenv("PORT") ?: "8850").toInt()
    embeddedServer(CIO, host = "127.0.0.1", port = port) { campus() }.start(wait = true)
}
