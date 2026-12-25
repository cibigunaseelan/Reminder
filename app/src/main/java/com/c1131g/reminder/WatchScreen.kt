package com.c1131g.reminder

import android.app.TimePickerDialog
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlin.random.Random
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

private fun MediaEntity.tags(): List<String> = JSONArray(tagsJson).let { array -> (0 until array.length()).map(array::getString) }

private fun typeLabel(type: String) = if (type == "SERIES") "Series" else "Movie"

private val typeNames = listOf("All", "Movies", "Series")

private enum class Picker { TYPE, GENRE }

private val presetGenres = listOf(
    "Action", "Adventure", "Animation", "Anime", "Comedy", "Crime", "Documentary",
    "Drama", "Family", "Fantasy", "Horror", "Romance", "Sci-Fi", "Thriller",
)

/** A four-digit tag is a release year; every other tag works as a genre. */
private fun isYear(tag: String) = tag.length == 4 && tag.all(Char::isDigit)

private fun genresOf(items: List<MediaEntity>): List<String> =
    items.flatMap { it.tags() }.filterNot(::isYear).distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

/** The message sent when a title is shared: what it is, then your rating and review if you gave them. */
internal fun shareText(title: String, type: String, tags: List<String>, rating: Int?, review: String): String = listOfNotNull(
    title,
    (listOf(typeLabel(type)) + tags).joinToString(" · "),
    rating?.let { "My rating: " + "★".repeat(it) + "☆".repeat(5 - it) },
    review.ifBlank { null },
).joinToString("\n")

@Composable
internal fun WatchScreen(
    ownerId: String,
    onEnsurePermissions: () -> Unit,
    modifier: Modifier = Modifier,
    addRequests: Int = 0,
    importRequests: Int = 0,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    list: LazyListState = rememberLazyListState(),
    header: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = Crem.colors
    val library by MediaData.items.collectAsState()
    val todaySuggestion by MediaData.suggestion.collectAsState()
    var query by remember { mutableStateOf("") }
    var typeIndex by remember { mutableIntStateOf(0) }
    var showWatched by remember { mutableStateOf(false) }
    var genre by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var viewingId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<MediaEntity?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf<MediaEntity?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    fun show(text: String, isError: Boolean = false) { message = text; messageIsError = isError }
    val seenAddRequests = remember { addRequests }
    val seenImportRequests = remember { importRequests }
    LaunchedEffect(addRequests) { if (addRequests > seenAddRequests) { editing = null; editorOpen = true } }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            show("Importing CSV…")
            try {
                val summary = withContext(Dispatchers.IO) {
                    val csv = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                        val value = StringBuilder()
                        val buffer = CharArray(4096)
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            value.append(buffer, 0, count)
                            require(value.length <= 2_000_000) { "That file is over 2 MB. Choose a smaller CSV." }
                        }
                        value.toString()
                    } ?: error("Couldn't open that file. Choose it again.")
                    MediaData.importCsv(context, ownerId, csv)
                }
                show("Added ${summary.added}; skipped ${summary.duplicates} duplicates" +
                    if (summary.errors.isEmpty()) "." else "; ${summary.errors.size} rows need fixing. ${summary.errors.take(2).joinToString(" ")}",
                    isError = summary.errors.isNotEmpty())
                if (summary.added > 0) onEnsurePermissions()
            } catch (error: Exception) {
                show(error.message ?: "Couldn't import this CSV. Check it has type and title columns.", isError = true)
            }
        }
    }
    LaunchedEffect(importRequests) {
        if (importRequests > seenImportRequests) importer.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel"))
    }
    val ofType = library.filter { typeIndex == 0 || it.mediaType == if (typeIndex == 1) "MOVIE" else "SERIES" }
    val genres = remember(ofType) { genresOf(ofType) }
    // A genre that the chosen type doesn't have stops filtering instead of hiding everything.
    val activeGenre = genre?.takeIf { it in genres }
    val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    // Every word must appear in the title, the type or a tag, so "horror 1983" narrows the list.
    val matches = ofType.filter { media ->
        val tags = media.tags()
        val text = "${media.title} ${typeLabel(media.mediaType)} ${tags.joinToString(" ")}".lowercase()
        words.all { it in text } && (activeGenre == null || tags.any { it.equals(activeGenre, ignoreCase = true) })
    }
    val (watched, toWatch) = matches.partition { it.watchedAt != null }
    val shown = if (showWatched) watched.sortedByDescending { it.watchedAt } else toWatch
    val otherCount = if (showWatched) toWatch.size else watched.size
    val pickLabel = if (suggestionType(LocalDate.now()) == "MOVIE") "Today's movie" else "Today's series"

    Leaving(picker) { open -> when (open) {
        Picker.TYPE -> PickerSheet("Type", typeNames.map { it to null }, typeNames[typeIndex], { picker = null }) { typeIndex = typeNames.indexOf(it) }
        Picker.GENRE -> PickerSheet(
            "Genre",
            listOf("All genres" to null) + genres.map { name -> name to ofType.count { m -> m.tags().any { it.equals(name, ignoreCase = true) } } },
            activeGenre ?: "All genres", { picker = null },
        ) { genre = it.takeUnless { name -> name == "All genres" } }
    } }

    // Results stay still while you type; a title you mark watched fades and the rest close the gap.
    val moving = words.isEmpty()
    LazyColumn(modifier = modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = TabBarInset)) {
        item(key = "filters") {
            Column {
                header()
                Spacer(Modifier.height(8.dp))
                SearchBar(query) { query = it }
                Spacer(Modifier.height(12.dp))
                SegmentedControl(
                    listOf("To watch · ${toWatch.size}", "Watched · ${watched.size}"),
                    if (showWatched) 1 else 0, { showWatched = it == 1 },
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterButton("Type", typeNames[typeIndex], typeIndex != 0, Modifier.weight(1f)) { picker = Picker.TYPE }
                    FilterButton("Genre", activeGenre ?: "All", activeGenre != null, Modifier.weight(1f)) { picker = Picker.GENRE }
                }
                message?.let { SectionFooter(it, if (messageIsError) colors.red else colors.secondaryLabel) }
            }
        }
        // The pick belongs to the unwatched list; while searching or filtering by genre, results come first.
        if (!showWatched && words.isEmpty() && activeGenre == null && library.isNotEmpty()) item(key = "pick") {
            PickCard(
                modifier = rowMotion(moving),
                label = pickLabel,
                pick = todaySuggestion?.item,
                onWatched = { todaySuggestion?.item?.let { reviewing = it } },
                onOpen = { viewingId = todaySuggestion?.item?.id },
                onClear = { MediaData.clearSuggestion(context, ownerId); message = null },
                titles = library.filter { it.watchedAt == null && it.mediaType == suggestionType(LocalDate.now()) }.map { it.title },
                onSpin = { another ->
                    val chosen = MediaData.suggestToday(context, ownerId, another = another)
                    val kind = suggestionType(LocalDate.now()).lowercase()
                    // The reel says what was picked, so a message here would give it away.
                    if (chosen != null) message = null
                    else if (another) show("No other unwatched $kind to pick. Add one first.", isError = true)
                    else show("Add an unwatched $kind first.", isError = true)
                    onEnsurePermissions()
                    chosen
                },
            )
        }
        if (library.isEmpty()) item(key = "empty") {
            Column {
                Spacer(Modifier.height(16.dp))
                InsetGroup {
                    EmptyState(Icons.Outlined.Movie, "Your list is empty. Add something you want to watch.")
                    CellDivider()
                    ActionCell("Add title") { editing = null; editorOpen = true }
                }
                SectionFooter("Add titles one by one, or use the import button at the top for a CSV with type and title columns.")
            }
        } else if (shown.isEmpty()) item(key = "none") {
            Column {
                Spacer(Modifier.height(16.dp))
                InsetGroup {
                    EmptyState(Icons.Outlined.Movie, if (showWatched) "Nothing watched here yet." else "Nothing to watch here.")
                    if (otherCount > 0) {
                        CellDivider()
                        ActionCell("See $otherCount in ${if (showWatched) "To watch" else "Watched"}") { showWatched = !showWatched }
                    }
                }
            }
        } else {
            item(key = "gap") { Spacer(Modifier.height(16.dp)) }
            itemsIndexed(shown, key = { _, media -> media.id }) { index, media ->
                Column(rowMotion(moving).insetGroupItem(index, shown.size)) {
                    if (index > 0) CellDivider(startInset = 52.dp)
                    CellRow(
                        onClick = { viewingId = media.id },
                        leading = {
                            CompletionCircle(
                                checked = media.watchedAt != null, enabled = true,
                                description = if (media.watchedAt == null) "Mark ${media.title} watched" else "Edit review of ${media.title}",
                                onToggle = { reviewing = media },
                            )
                        },
                    ) {
                        Text(media.title, style = CremType.body, color = colors.label)
                        val tags = remember(media.tagsJson) { media.tags() }
                        Text(
                            (listOf(typeLabel(media.mediaType)) + tags + listOfNotNull(media.rating?.let { "★ $it" })).joinToString(" · "),
                            style = CremType.subhead, color = colors.secondaryLabel,
                        )
                        if (media.reviewNote.isNotBlank()) {
                            Text(media.reviewNote, style = CremType.footnote, color = colors.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    Leaving(library.firstOrNull { it.id == viewingId }) { media ->
        TitleSheet(
            media,
            onDismiss = { viewingId = null },
            onReview = { viewingId = null; reviewing = media },
            onEdit = { viewingId = null; editing = media; editorOpen = true },
            onShare = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, shareText(media.title, media.mediaType, media.tags(), media.rating, media.reviewNote))
                context.startActivity(Intent.createChooser(send, "Share ${media.title}"))
            },
        )
    }

    WhileOpen(editorOpen) { MediaEditor(editing, genresOf(library),
        onDismiss = { editorOpen = false },
        onSave = { type, title, tags ->
            val previous = editing
            scope.launch {
                try {
                    MediaData.save(context, ownerId, previous?.id, type, title, tags)
                    show("Saved $title.")
                    editorOpen = false
                    onEnsurePermissions()
                } catch (error: Exception) { show(error.message ?: "Couldn't save this title. Try again.", isError = true) }
            }
        },
        onDelete = { media ->
            scope.launch {
                try {
                    MediaData.delete(context, ownerId, media.id)
                    editorOpen = false
                    message = null
                    snackbar.offerUndo("Deleted ${media.title}") {
                        MediaData.save(context, ownerId, media.id, media.mediaType, media.title, media.tags())
                    }
                } catch (error: Exception) { show(error.message ?: "Couldn't delete this title. Try again.", isError = true) }
            }
        }) }
    Leaving(reviewing) { item -> MediaReviewSheet(item,
        onDismiss = { reviewing = null },
        onSave = { rating, note ->
            scope.launch {
                try {
                    MediaData.markWatched(context, ownerId, item.id, rating, note)
                    reviewing = null
                    show("Review saved.")
                } catch (error: Exception) { show(error.message ?: "Couldn't save the review. Try again.", isError = true) }
            }
        }) }
}

/** Today's pick as a hero card: the one thing to watch tonight, with one clear action. */
@Composable
private fun PickCard(
    modifier: Modifier, label: String, pick: MediaEntity?, onWatched: () -> Unit, onOpen: () -> Unit,
    onClear: () -> Unit, titles: List<String>, onSpin: suspend (another: Boolean) -> MediaEntity?,
) {
    val colors = Crem.colors
    val scope = rememberCoroutineScope()
    var spinning by remember { mutableStateOf(false) }
    // Set once the pick is known and saved, so leaving during the spin loses nothing.
    var reel by remember { mutableStateOf<List<String>?>(null) }
    var landed by remember { mutableIntStateOf(0) }
    fun spin(another: Boolean) {
        if (spinning) return
        spinning = true
        scope.launch {
            try { reel = onSpin(another)?.let { reelTitles(titles, it.title, Random.Default) } }
            finally { spinning = reel != null }
        }
    }
    Column(
        modifier.confetti(landed).arrive().padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(colors.accent.copy(alpha = 0.12f)).animateContentSize(cremSpring()).padding(20.dp),
    ) {
        Text(label.uppercase(), style = CremType.caption, color = colors.accent)
        Spacer(Modifier.height(6.dp))
        if (spinning) {
            reel?.let { SpinReel(it) { spinning = false; reel = null; landed++ } } ?: Spacer(Modifier.height(ReelHeight))
        } else if (pick != null) {
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open details", onClick = onOpen)) {
                // Only the title changes with the pick; the buttons under it stay where they are.
                SwapUp(pick, key = { it.id }) { shown ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(shown.title, style = CremType.title3, color = colors.label)
                        Text((listOf(typeLabel(shown.mediaType)) + shown.tags()).joinToString(" · "), style = CremType.subhead, color = colors.secondaryLabel)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Mark watched", onClick = onWatched)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Spin again", Modifier.weight(1f)) { spin(another = true) }
                SecondaryButton("Clear", Modifier.weight(1f), onClick = onClear)
            }
        } else {
            Text("Nothing picked yet", style = CremType.title3, color = colors.label)
            Text("Give it a spin and let your unwatched list decide.", style = CremType.subhead, color = colors.secondaryLabel)
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Give it a spin") { spin(another = false) }
        }
    }
}

/** Everything about one title: your rating and review to read, plus share and edit. */
@Composable
private fun TitleSheet(media: MediaEntity, onDismiss: () -> Unit, onReview: () -> Unit, onEdit: () -> Unit, onShare: () -> Unit) {
    val colors = Crem.colors
    EditSheet(
        title = media.title,
        confirmText = if (media.watchedAt == null) "Mark watched" else "Edit review",
        confirmEnabled = true,
        onDismiss = onDismiss,
        onConfirm = onReview,
        doneText = null,
    ) {
        Text((listOf(typeLabel(media.mediaType)) + media.tags()).joinToString(" · "), style = CremType.subhead, color = colors.secondaryLabel)
        media.watchedAt?.let { stamp ->
            val day = Instant.parse(stamp).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy"))
            SectionHeader("Your review", trailing = "Watched $day")
            InsetGroup {
                CellRow {
                    media.rating?.let { Text("★".repeat(it) + "☆".repeat(5 - it), style = CremType.title3, color = colors.accent) }
                    Text(
                        media.reviewNote.ifBlank { "No note yet." }, style = CremType.body,
                        color = if (media.reviewNote.isBlank()) colors.secondaryLabel else colors.label,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        InsetGroup {
            ActionCell("Share", onClick = onShare)
            CellDivider()
            ActionCell("Edit title and genres", onClick = onEdit)
        }
    }
}

/** A dropdown-style filter: its name small above the chosen value, tinted once it narrows the list. */
@Composable
private fun FilterButton(label: String, value: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = Crem.colors
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.heightIn(min = 48.dp).pressScale(source).clip(RoundedCornerShape(14.dp))
            .background(if (active) colors.accent.copy(alpha = 0.12f) else colors.fill)
            .clickable(source, indication = null, role = Role.DropdownList, onClickLabel = "Choose ${label.lowercase()}", onClick = onClick)
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = CremType.caption, color = colors.secondaryLabel)
            Text(value, style = CremType.subhead.copy(fontWeight = FontWeight.Medium), color = if (active) colors.accent else colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = if (active) colors.accent else colors.secondaryLabel)
    }
}

/** A bottom sheet that lists the choices in one inset group; tapping one picks it and closes. */
@Composable
private fun PickerSheet(title: String, options: List<Pair<String, Int?>>, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val colors = Crem.colors
    AppSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(title, style = CremType.title3, color = colors.label)
            Spacer(Modifier.height(16.dp))
            InsetGroup {
                options.forEachIndexed { index, (name, count) ->
                    if (index > 0) CellDivider()
                    CellRow(onClick = { onPick(name); onDismiss() }, trailing = {
                        Row(Modifier.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (count != null) Text("$count", style = CremType.subhead, color = colors.secondaryLabel, modifier = Modifier.padding(end = 8.dp))
                            if (name == selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = colors.accent)
                        }
                    }) { Text(name, style = CremType.body, color = if (name == selected) colors.accent else colors.label) }
                }
            }
        }
    }
}

/** An iOS-style search field: a soft pill with a clear button. */
@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit) {
    val colors = Crem.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape).background(colors.fill).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = CremType.body.copy(color = colors.label),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = "Search titles" },
            decorationBox = { field ->
                if (query.isEmpty()) Text("Search titles, tags or years", style = CremType.body, color = colors.secondaryLabel)
                field()
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = colors.secondaryLabel)
            }
        }
    }
}

@Composable
private fun MediaEditor(
    existing: MediaEntity?, libraryGenres: List<String>, onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit, onDelete: (MediaEntity) -> Unit,
) {
    var type by remember(existing?.id) { mutableStateOf(existing?.mediaType ?: "MOVIE") }
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    val choices = (presetGenres + libraryGenres).distinctBy { it.lowercase() }
    fun choiceFor(tag: String) = choices.firstOrNull { it.equals(tag, ignoreCase = true) }
    val saved = existing?.tags().orEmpty()
    var genres by remember(existing?.id) { mutableStateOf(saved.mapNotNull(::choiceFor).toSet()) }
    var otherTags by remember(existing?.id) { mutableStateOf(saved.filter { choiceFor(it) == null }.joinToString(", ")) }
    EditSheet(
        title = if (existing == null) "Add title" else "Edit title",
        confirmText = "Save",
        confirmEnabled = title.isNotBlank() && title.length <= 240,
        onDismiss = onDismiss,
        onConfirm = {
            val typed = otherTags.split(',').map(String::trim).filter(String::isNotEmpty)
            onSave(type, title.trim(), (typed + choices.filter { it in genres }).distinctBy { it.lowercase() })
        },
    ) {
        Spacer(Modifier.height(16.dp))
        SegmentedControl(listOf("Movie", "Series"), if (type == "SERIES") 1 else 0, { type = if (it == 1) "SERIES" else "MOVIE" })
        Spacer(Modifier.height(16.dp))
        InsetGroup {
            TextFieldCell(title, { title = it }, "Title")
            CellDivider()
            TextFieldCell(otherTags, { otherTags = it }, "Year or other tags")
        }
        if (title.length > 240) SectionFooter("Keep the title under 240 characters.", Crem.colors.red)
        SectionHeader("Genres")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { name -> ChoicePill(name, name in genres) { genres = if (name in genres) genres - name else genres + name } }
        }
        if (existing != null) {
            Spacer(Modifier.height(24.dp))
            InsetGroup { ActionCell("Delete title", color = Crem.colors.red) { onDelete(existing) } }
            SectionFooter("You can undo this right after.")
        }
    }
}

@Composable
private fun MediaReviewSheet(item: MediaEntity, onDismiss: () -> Unit, onSave: (Int, String) -> Unit) {
    var rating by remember(item.id) { mutableIntStateOf(item.rating ?: 0) }
    var note by remember(item.id) { mutableStateOf(item.reviewNote) }
    EditSheet(
        title = item.title,
        confirmText = "Save review",
        confirmEnabled = rating in 1..5,
        onDismiss = onDismiss,
        onConfirm = { onSave(rating, note.trim()) },
    ) {
        SectionHeader("Your rating")
        InsetGroup { StarRating(rating) { rating = it } }
        SectionHeader("Review")
        InsetGroup { TextFieldCell(note, { note = it }, "Review note (optional)", singleLine = false) }
        SectionFooter("Saving marks it watched. Your rating shows in Dashboard.")
    }
}

/** Five stars that light up to the one tapped, a beat apart. */
@Composable
private fun StarRating(rating: Int, onRate: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        (1..5).forEach { star ->
            val lit = rating >= star
            val fill by animateFloatAsState(
                if (lit) 1f else 0f,
                if (Crem.reducedMotion) snap() else tween(180, delayMillis = if (lit) star * 35 else 0),
                label = "star",
            )
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onRate(star)
                },
                modifier = Modifier.size(48.dp).semantics { this.selected = rating == star },
            ) {
                Icon(Icons.Rounded.StarBorder, contentDescription = if (star == 1) "1 star" else "$star stars", tint = Crem.colors.tertiaryLabel, modifier = Modifier.size(34.dp))
                Icon(Icons.Rounded.Star, contentDescription = null, tint = Crem.colors.orange, modifier = Modifier.size(34.dp).scale(fill))
            }
        }
    }
}

@Composable
internal fun SuggestionTimeSettings(ownerId: String, onEnsurePermissions: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by MediaData.settings.collectAsState()
    val weekday = saved?.weekdayTime?.let(LocalTime::parse) ?: LocalTime.of(19, 0)
    val weekend = saved?.weekendTime?.let(LocalTime::parse) ?: LocalTime.of(19, 0)
    val format = DateTimeFormatter.ofPattern("h:mm a")
    fun pick(current: LocalTime, onPicked: (LocalTime) -> Unit) {
        TimePickerDialog(context, { _, hour, minute -> onPicked(LocalTime.of(hour, minute)) }, current.hour, current.minute, false).show()
    }
    fun save(newWeekday: LocalTime, newWeekend: LocalTime) {
        scope.launch { MediaData.saveTimes(context, ownerId, newWeekday, newWeekend) }
        onEnsurePermissions()
    }
    SectionHeader("Daily watch pick")
    InsetGroup {
        ValueCell("Weekday movie", weekday.format(format), onClick = { pick(weekday) { save(it, weekend) } })
        CellDivider()
        ValueCell("Weekend series", weekend.format(format), onClick = { pick(weekend) { save(weekday, it) } })
    }
    SectionFooter("You get a movie Monday to Friday and a series on weekends, at these times.")
}
