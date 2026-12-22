package com.c1131g.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.launch

private val dashboardDate = DateTimeFormatter.ofPattern("d MMM yyyy")

@Composable
internal fun DashboardScreen(ownerId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = Crem.colors
    val reminders by ReminderData.items.collectAsState()
    val historyItems by ReminderData.historyItems.collectAsState()
    val occurrences by ReminderData.occurrences.collectAsState()
    val media by MediaData.items.collectAsState()
    val titles = remember(historyItems) { historyItems.associateBy { it.id } }
    var editingNote by remember { mutableStateOf<OccurrenceEntity?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val birthdays = reminders.filter { it.kind == ReminderKind.BIRTHDAY }
        .mapNotNull { item -> item.nextDue()?.let { item to it } }
        .sortedBy { it.second }.take(5)
    val completed = occurrences.filter { it.action == "COMPLETED" }.take(10)
    val discussions = occurrences.filter { it.action == "COMPLETED" && titles[it.reminderId]?.kind == ReminderKind.FRIEND.name }.take(10)
    val watched = media.filter { it.watchedAt != null }.sortedByDescending { it.watchedAt }.take(10)

    val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val thisWeek = occurrences.count { it.action == "COMPLETED" && it.happenedOn()?.let { day -> day >= monday } == true }
    val calls = occurrences.count { it.action == "COMPLETED" && titles[it.reminderId]?.kind == ReminderKind.FRIEND.name }
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile("Done this week", thisWeek, Icons.Outlined.TaskAlt, colors.green, Modifier.weight(1f))
        StatTile("Watched", media.count { it.watchedAt != null }, Icons.Outlined.Movie, colors.accent, Modifier.weight(1f))
        StatTile("Friend calls", calls, Icons.Outlined.Call, colors.accent, Modifier.weight(1f))
    }
    DashboardSection("Upcoming birthdays", Icons.Outlined.Cake, birthdays, "Add a birthday reminder to see it here.") { (item, due) ->
        CellRow {
            Text(item.title, style = CremType.body, color = colors.label)
            Text(due.format(dashboardDate), style = CremType.subhead, color = colors.secondaryLabel)
        }
    }
    DashboardSection("Recent completions", Icons.Outlined.TaskAlt, completed, "Reminders you complete appear here, even after you delete them.") { occurrence ->
        CellRow {
            Text(titles[occurrence.reminderId]?.title ?: "Deleted reminder", style = CremType.body, color = colors.label)
            Text(runCatching { LocalDateTime.parse(occurrence.dueLocal).format(dashboardDate) }.getOrDefault(occurrence.dueLocal),
                style = CremType.subhead, color = colors.secondaryLabel)
        }
    }
    DashboardSection("Watch ratings and reviews", Icons.Outlined.Movie, watched, "Rate a title you've watched to see it here.") { item ->
        CellRow {
            Text(item.title, style = CremType.body, color = colors.label)
            val rating = item.rating ?: 0
            Text("★".repeat(rating) + "☆".repeat(5 - rating), style = CremType.subhead, color = colors.orange,
                modifier = Modifier.semantics { contentDescription = "Rated $rating out of 5" })
            if (item.reviewNote.isNotBlank()) Text(item.reviewNote, style = CremType.footnote, color = colors.secondaryLabel)
        }
    }
    DashboardSection("Friend calls", Icons.Outlined.Call, discussions, "Notes from calls you mark as called appear here.",
        footer = "Tap a call to add or change its note.") { occurrence ->
        CellRow(onClick = { error = null; editingNote = occurrence }) {
            Text(titles[occurrence.reminderId]?.title ?: "Friend", style = CremType.body, color = colors.label)
            Text(occurrence.discussionNote.ifBlank { "No note yet" }, style = CremType.subhead, color = colors.secondaryLabel)
        }
    }
    Spacer(Modifier.height(TabBarInset))

    Leaving(editingNote) { occurrence ->
        DiscussionNoteSheet(
            title = "Call with ${titles[occurrence.reminderId]?.title ?: "your friend"}",
            initial = occurrence.discussionNote,
            confirmText = "Save note",
            error = error,
            onDismiss = { editingNote = null },
            onSave = { note -> scope.launch {
                try {
                    ReminderData.updateDiscussionNote(context, ownerId, occurrence.id, note)
                    editingNote = null
                } catch (failure: Exception) { error = failure.message ?: "Couldn't save the note. Try again." }
            } },
        )
    }
}

/** The day something was done, in the phone's own time zone. */
private fun OccurrenceEntity.happenedOn(): LocalDate? =
    runCatching { Instant.parse(occurredAt).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()

/** One total as a small tile; its number rolls up from zero when the page opens. */
@Composable
private fun StatTile(label: String, value: Int, icon: ImageVector, tint: Color, modifier: Modifier) {
    var shown by remember { mutableIntStateOf(0) }
    val up = value >= shown
    LaunchedEffect(value) { shown = value }
    InsetGroup(modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconTile(icon, tint, 36.dp)
            RollingText("$shown", up, CremType.title2, color = Crem.colors.label)
            Text(label, style = CremType.footnote, color = Crem.colors.secondaryLabel, minLines = 2)
        }
    }
}

@Composable
private fun <T> DashboardSection(title: String, icon: ImageVector, rows: List<T>, empty: String, footer: String? = null, row: @Composable (T) -> Unit) {
    SectionHeader(title)
    InsetGroup {
        if (rows.isEmpty()) EmptyState(icon, empty)
        rows.forEachIndexed { index, item ->
            if (index > 0) CellDivider()
            row(item)
        }
    }
    if (footer != null && rows.isNotEmpty()) SectionFooter(footer)
}

@Composable
internal fun FriendCompletionDialog(friend: ReminderItem, error: String?, onDismiss: () -> Unit, onSave: (String) -> Unit) =
    DiscussionNoteSheet("Called ${friend.title}", "", "Save call", error, onDismiss, onSave)

@Composable
private fun DiscussionNoteSheet(
    title: String,
    initial: String,
    confirmText: String,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var note by remember { mutableStateOf(initial) }
    EditSheet(title = title, confirmText = confirmText, confirmEnabled = true, onDismiss = onDismiss, onConfirm = { onSave(note.trim()) }) {
        SectionHeader("What did you talk about?")
        InsetGroup { TextFieldCell(note, { note = it }, "Discussion note (optional)", singleLine = false) }
        SectionFooter(error ?: "You can add or change this later in Dashboard.", if (error != null) Crem.colors.red else Crem.colors.secondaryLabel)
    }
}
