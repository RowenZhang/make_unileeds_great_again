package notifications

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.http.content.staticResources
import io.ktor.server.pebble.Pebble
import io.ktor.server.pebble.PebbleContent
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.pebbletemplates.pebble.loader.ClasspathLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Path
import java.time.Clock
import java.time.Instant

private const val historyCookie = "unileeds-notification-history"

fun main(args: Array<String>) = io.ktor.server.netty.EngineMain.main(args)

fun Application.module() {
    val dataPath = Path.of(System.getenv("NOTIFICATIONS_FILE") ?: "data/notices.tsv")
    install(Pebble) {
        loader(ClasspathLoader().apply { prefix = "templates" })
        autoEscaping(true)
    }
    routing {
        get("/") { call.respondRedirect("/notifications") }
        notificationRoutes(dataPath)
    }
}

fun Route.notificationRoutes(dataPath: Path, clock: Clock = Clock.systemUTC()) {
    staticResources("/notifications/assets", "notifications/assets")
    val filters = categories + ("open-events" to "Demo events open for booking")

    get("/notifications") {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        val category = call.request.queryParameters["category"] ?: "all"
        val now = clock.instant()
        var status = HttpStatusCode.OK
        var error = ""
        var notices = emptyList<Notice>()

        if (category !in filters) {
            status = HttpStatusCode.BadRequest
            error = "Choose one of the categories below."
        } else {
            val allNotices = loadNotices(dataPath)
            if (allNotices == null) {
                status = HttpStatusCode.ServiceUnavailable
                error = "Could not load notifications. Try again later."
            } else {
                val hidden = call.dismissedIds()
                val current = allNotices.filter { it.id !in hidden }
                notices = if (category == "open-events") {
                    current.filter { it.booking?.isOpen(now) == true }
                } else {
                    filterNotices(current, category)
                }
            }
        }

        val model = mapOf(
            "categories" to filters.map { (value, label) -> mapOf("value" to value, "label" to label) },
            "selected" to (if (category in filters) category else "all"),
            "selectedLabel" to (filters[category] ?: filters.getValue("all")),
            "error" to error,
            "notices" to notices.map { it.view(now) },
            "count" to notices.size
        )
        call.respond(status, PebbleContent("notifications/feed.peb", model))
    }

    get("/notifications/history") {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        val notices = loadNotices(dataPath)
        val byId = notices.orEmpty().associateBy { it.id }
        val history = call.dismissedIds().mapNotNull { byId[it] }
        val model = mapOf("notices" to history, "empty" to history.isEmpty(), "unavailable" to (notices == null))
        val status = if (notices == null) HttpStatusCode.ServiceUnavailable else HttpStatusCode.OK
        call.respond(status, PebbleContent("notifications/history.peb", model))
    }

    get("/notifications/notices/{id}") {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        val notice = call.findNotice(dataPath) ?: return@get
        val model = mapOf(
            "notice" to notice,
            "item" to notice.view(clock.instant()),
            "dismissed" to (notice.id in call.dismissedIds())
        )
        call.respond(PebbleContent("notifications/detail.peb", model))
    }

    post("/notifications/notices/{id}/dismiss") {
        val notice = call.findNotice(dataPath) ?: return@post
        val history = listOf(notice.id) + (call.dismissedIds() - notice.id)
        call.saveHistory(history, "/notifications/history")
    }

    post("/notifications/notices/{id}/restore") {
        val notice = call.findNotice(dataPath) ?: return@post
        call.saveHistory(call.dismissedIds() - notice.id, "/notifications")
    }

    get("/notifications/events/{id}/booking") {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        val notices = loadNotices(dataPath)
        if (notices == null) {
            call.respond(HttpStatusCode.ServiceUnavailable, "Could not load notifications. Try again later.")
            return@get
        }
        val id = call.parameters["id"]
        val notice = notices.firstOrNull { it.booking?.id == id }
        val booking = notice?.booking
        if (booking == null) {
            call.respond(HttpStatusCode.NotFound, "Event not found.")
            return@get
        }
        val open = booking.isOpen(clock.instant())
        val model = mapOf("notice" to notice, "bookingOpen" to open, "booking" to booking)
        call.respond(if (open) HttpStatusCode.OK else HttpStatusCode.Gone, PebbleContent("notifications/booking.peb", model))
    }
}

private fun Notice.view(now: Instant) = mapOf(
    "notice" to this,
    "hasBooking" to (booking != null),
    "bookingOpen" to (booking?.isOpen(now) == true)
)

private fun ApplicationCall.dismissedIds(): List<String> = request.cookies[historyCookie].orEmpty()
    .split(',').filter { it.isNotEmpty() }.distinct()

private suspend fun ApplicationCall.saveHistory(ids: List<String>, nextPage: String) {
    response.cookies.append(
        historyCookie, ids.joinToString(","), maxAge = 60 * 60 * 24 * 30,
        path = "/notifications", httpOnly = true, extensions = mapOf("SameSite" to "Strict")
    )
    response.header(HttpHeaders.CacheControl, "no-store")
    response.header(HttpHeaders.Location, nextPage)
    respond(HttpStatusCode.SeeOther)
}

private suspend fun ApplicationCall.findNotice(path: Path): Notice? {
    val notices = loadNotices(path)
    if (notices == null) {
        respond(HttpStatusCode.ServiceUnavailable, "Could not load notifications. Try again later.")
        return null
    }
    val notice = notices.firstOrNull { it.id == parameters["id"] }
    if (notice == null) respond(HttpStatusCode.NotFound, "Notification not found.")
    return notice
}

private suspend fun loadNotices(path: Path): List<Notice>? {
    return try {
        withContext(Dispatchers.IO) { readNotices(path) }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
