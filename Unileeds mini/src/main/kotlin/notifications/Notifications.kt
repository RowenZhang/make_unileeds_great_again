package notifications

import java.nio.file.Files
import java.nio.file.Path
import java.net.URI
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

val categories = mapOf(
    "all" to "All",
    "classes" to "Classes",
    "events" to "Events",
    "announcements" to "University Announcements"
)

private val leeds = ZoneId.of("Europe/London")
private val deadlineFormat = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' HH:mm z", Locale.UK)
private val noticeIdPattern = Regex("[a-z0-9-]{1,40}")

data class EventBooking(val id: String, val deadline: OffsetDateTime) {
    val deadlineLabel: String get() = deadline.atZoneSameInstant(leeds).format(deadlineFormat)
    val link: String get() = "/notifications/events/$id/booking"

    fun isOpen(now: Instant): Boolean = now.isBefore(deadline.toInstant())
}

data class Notice(
    val id: String,
    val category: String,
    val title: String,
    val message: String,
    val detail: String,
    val booking: EventBooking? = null,
    val sourceUrl: String = ""
) {
    val categoryLabel: String get() = categories.getValue(category)
}

// Each row starts with ID, category, title, summary and details.
// Public events also have a source URL. Demo events have a booking deadline.
fun readNotices(path: Path): List<Notice> {
    val notices = Files.readAllLines(path).filter { it.isNotBlank() }.map { line ->
        val columns = line.split('\t').map { it.trim() }
        val fields = if (columns[0] in categories && columns.getOrNull(1) !in categories) {
            addDetailsToOldRow(columns)
        } else {
            columns
        }
        require(fields.size in 5..6 && fields.none { it.isEmpty() }) { "Invalid notice row" }
        val (id, category, title, message, detail) = fields
        require(noticeIdPattern.matches(id)) { "Invalid notice ID" }
        require(category in categories && category != "all") { "Invalid notice category" }
        if (category != "events") {
            require(fields.size == 5) { "Unexpected event information" }
            return@map Notice(id, category, title, message, detail)
        }
        require(fields.size == 6) { "Missing event information" }
        val eventInfo = fields[5]
        if (eventInfo.startsWith("https://")) {
            val url = URI.create(eventInfo)
            require(url.scheme == "https" && url.host != null && url.userInfo == null) { "Invalid event source" }
            return@map Notice(id, category, title, message, detail, sourceUrl = eventInfo)
        }
        val deadline = try {
            OffsetDateTime.parse(eventInfo)
        } catch (error: DateTimeParseException) {
            throw IllegalArgumentException("Invalid booking deadline", error)
        }
        Notice(id, category, title, message, detail, EventBooking(id, deadline))
    }
    require(notices.map { it.id }.distinct().size == notices.size) { "Duplicate notice ID" }
    return notices
}

private fun addDetailsToOldRow(columns: List<String>): List<String> {
    require(columns.size in 3..5) { "Invalid notice row" }
    val (category, title, message) = columns
    val id = if (category == "events" && columns.size == 5) {
        columns[3]
    } else {
        val titlePart = title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(28)
        "$category-$titlePart"
    }
    val fields = listOf(id, category, title, message, message)
    return if (category == "events") fields + columns.last() else fields
}

fun filterNotices(notices: List<Notice>, category: String): List<Notice> {
    if (category == "all") return notices
    return notices.filter { it.category == category }
}
