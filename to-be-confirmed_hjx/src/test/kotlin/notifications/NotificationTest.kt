package notifications

import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpHeaders
import io.ktor.server.application.install
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.pebble.Pebble
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.pebbletemplates.pebble.loader.ClasspathLoader
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `events filter shows only events and stays selected`() = testApplication {
        val file = folder.resolve("notices.tsv")
        Files.writeString(file, "classes\tRoom change\tNew room\nevents\tCareers fair\tBook a place\tcareers\t2026-12-08T16:00+00:00\n")
        environment { config = MapApplicationConfig() }
        application {
            install(Pebble) { loader(ClasspathLoader().apply { prefix = "templates" }) }
            routing { notificationRoutes(file) }
        }

        val all = client.get("/notifications").bodyAsText()
        assertTrue("Room change" in all)
        assertTrue("Careers fair" in all)

        val events = client.get("/notifications?category=events")
        val page = events.bodyAsText()
        assertEquals(HttpStatusCode.OK, events.status)
        assertTrue("Careers fair" in page)
        assertFalse("Room change" in page)
        assertTrue("name=\"category\" value=\"events\" aria-pressed=\"true\"" in page)
        assertTrue("Events · 1 notice" in page)

        val empty = client.get("/notifications?category=announcements")
        assertEquals(HttpStatusCode.OK, empty.status)
        assertTrue("No notifications in this category." in empty.bodyAsText())

        val invalid = client.get("/notifications?category=other")
        assertEquals(HttpStatusCode.BadRequest, invalid.status)

        Files.delete(file)
        val unavailable = client.get("/notifications")
        assertEquals(HttpStatusCode.ServiceUnavailable, unavailable.status)
        assertTrue("Could not load notifications." in unavailable.bodyAsText())
    }

    @Test
    fun `booking closes at the deadline and open filter excludes closed events`() = testApplication {
        val file = folder.resolve("bookings.tsv")
        Files.writeString(file, "events\tSummer fair\tBrowse stalls\tsummer-fair\t2026-07-01T11:01Z\n" +
            "events\tOld event\tRegistration ended\told-event\t2026-07-01T11:00Z\n" +
            "events\tPublic drop-in\tCome along\thttps://example.com/drop-in\n")
        val clock = Clock.fixed(Instant.parse("2026-07-01T11:00:00Z"), ZoneOffset.UTC)
        environment { config = MapApplicationConfig() }
        application {
            install(Pebble) { loader(ClasspathLoader().apply { prefix = "templates" }) }
            routing { notificationRoutes(file, clock) }
        }

        val feed = client.get("/notifications?category=events").bodyAsText()
        assertTrue("Open for booking" in feed)
        assertTrue("Booking closed" in feed)
        assertTrue("1 July 2026 at 12:01 BST" in feed)
        assertTrue("/notifications/events/summer-fair/booking" in feed)
        assertFalse("/notifications/events/old-event/booking" in feed)
        assertTrue("href=\"https://example.com/drop-in\"" in feed)

        val openOnly = client.get("/notifications?category=open-events").bodyAsText()
        assertTrue("Summer fair" in openOnly)
        assertFalse("Old event" in openOnly)
        assertFalse("Public drop-in" in openOnly)

        val booking = client.get("/notifications/events/summer-fair/booking")
        assertEquals(HttpStatusCode.OK, booking.status)
        assertTrue("No reservation is made." in booking.bodyAsText())
        assertEquals(HttpStatusCode.Gone, client.get("/notifications/events/old-event/booking").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/notifications/events/missing/booking").status)
    }

    @Test
    fun `dismissed notice can be opened from history and restored`() = testApplication {
        val file = folder.resolve("history.tsv")
        Files.writeString(file, "room-change\tclasses\tWorkshop moved\tNew room 2.14\tPrevious room 1.08.\n")
        environment { config = MapApplicationConfig() }
        application {
            install(Pebble) { loader(ClasspathLoader().apply { prefix = "templates" }) }
            routing { notificationRoutes(file) }
        }
        val browser = createClient {
            install(HttpCookies)
            followRedirects = false
        }
        val detailPath = "/notifications/notices/room-change"
        assertTrue("No notices in history yet." in browser.get("/notifications/history").bodyAsText())
        assertTrue("Previous room 1.08." in browser.get(detailPath).bodyAsText())
        assertEquals(HttpStatusCode.NotFound, browser.get("/notifications/notices/missing").status)

        val dismissed = browser.post("$detailPath/dismiss")
        assertEquals(HttpStatusCode.SeeOther, dismissed.status)
        assertEquals("/notifications/history", dismissed.headers[HttpHeaders.Location])
        assertTrue("Workshop moved" in browser.get("/notifications/history").bodyAsText())
        assertFalse("Workshop moved" in browser.get("/notifications?category=classes").bodyAsText())
        assertTrue("Workshop moved" in client.get("/notifications").bodyAsText())
        assertTrue("Restore to notifications" in browser.get(detailPath).bodyAsText())

        assertEquals(HttpStatusCode.SeeOther, browser.post("$detailPath/restore").status)
        assertTrue("Workshop moved" in browser.get("/notifications").bodyAsText())
        assertTrue("No notices in history yet." in browser.get("/notifications/history").bodyAsText())
    }
}
