package cz.knendlik.finapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Fmt
import cz.knendlik.finapp.data.Screen
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.Note
import uniffi.finapp_core.NoteFilter
import uniffi.finapp_core.NoteKind

/** Co je zrovna otevřené na obrazovce Poznámky a úkoly. */
sealed interface NoteDialog {
    data class New(val kind: NoteKind) : NoteDialog
    data class Open(val id: Long) : NoteDialog
}

private val NoteColor = Color(0xFFBC8400)
private val TaskActiveColor = Color(0xFF7A02BF)
private val TaskDoneColor = Color(0xFF05B51D)
private val FavColor = Color(0xFFFACC15)

/** Poznámky a úkoly. Nahoře se přepíná mezi poznámkami a úkoly. */
@Composable
fun NotesScreen(
    store: Store,
    pal: Palette,
    dark: Boolean,
    dialog: NoteDialog?,
    onDialog: (NoteDialog?) -> Unit,
) {
    val tick = store.tick
    val accent = Screen.Poznamky.color(dark)
    var tab by remember { mutableStateOf(NoteKind.NOTE) }
    var showDone by remember { mutableStateOf(true) }
    var showActive by remember { mutableStateOf(true) }
    var favOnly by remember { mutableStateOf(false) }

    val items = remember(tick, tab, showDone, showActive, favOnly) {
        runCatching {
            store.core.notes(
                NoteFilter(
                    notes = tab == NoteKind.NOTE,
                    tasks = tab == NoteKind.TASK,
                    done = showDone,
                    active = showActive,
                    favoritesOnly = favOnly,
                ),
            )
        }.getOrNull().orEmpty()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Přepínač Poznámky / Úkoly
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KindTab("Poznámky", tab == NoteKind.NOTE, NoteColor, pal, Modifier.weight(1f)) { tab = NoteKind.NOTE }
            KindTab("Úkoly", tab == NoteKind.TASK, TaskActiveColor, pal, Modifier.weight(1f)) { tab = NoteKind.TASK }
        }

        // Filtry
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip("Hotové", showDone, TaskDoneColor, pal) {
                showDone = !showDone
                if (!showDone && !showActive) showActive = true
            }
            FilterChip("Aktivní", showActive, TaskActiveColor, pal) {
                showActive = !showActive
                if (!showDone && !showActive) showDone = true
            }
            FilterChip("Oblíbené", favOnly, FavColor, pal, textColor = Color(0xFFCA8A04)) {
                favOnly = !favOnly
            }
        }

        if (items.isEmpty()) {
            Text(
                if (tab == NoteKind.NOTE) "Žádné poznámky." else "Žádné úkoly.",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = pal.sub,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { note ->
                    NoteRow(
                        note = note,
                        pal = pal,
                        onOpen = { onDialog(NoteDialog.Open(note.id)) },
                        onFavorite = {
                            store.call { setNoteFlags(note.id, note.done, !note.favorite) }
                        },
                    )
                }
            }
        }
    }

    when (dialog) {
        is NoteDialog.New -> NoteEditorSheet(
            store = store,
            pal = pal,
            dark = dark,
            kind = dialog.kind,
            existing = null,
            onDismiss = { onDialog(null) },
        )
        is NoteDialog.Open -> {
            val note = items.firstOrNull { it.id == dialog.id }
            if (note != null) {
                NoteEditorSheet(
                    store = store,
                    pal = pal,
                    dark = dark,
                    kind = note.kind,
                    existing = note,
                    onDismiss = { onDialog(null) },
                )
            }
        }
        null -> {}
    }
}

@Composable
private fun KindTab(label: String, active: Boolean, color: Color, pal: Palette, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) color else pal.card)
            .border(1.5.dp, if (active) color else color.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            color = if (active) Color.White else color,
        )
    }
}

@Composable
private fun FilterChip(
    label: String,
    active: Boolean,
    color: Color,
    pal: Palette,
    textColor: Color? = null,
    onClick: () -> Unit,
) {
    val c = textColor ?: color
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) color.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (active) color else color.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            color = if (active) c else pal.sub,
        )
    }
}

@Composable
private fun NoteRow(
    note: Note,
    pal: Palette,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
) {
    val isTask = note.kind == NoteKind.TASK
    val base = when {
        !isTask -> NoteColor
        note.done -> TaskDoneColor
        else -> TaskActiveColor
    }
    val border = if (note.favorite) FavColor else base
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isTask) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.8f)
                .clip(RoundedCornerShape(12.dp))
                .background(pal.card)
                .border(1.3.dp, border, RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onOpen, onLongClick = onFavorite)
                .alpha(if (note.done) 0.65f else 1f)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                note.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                color = pal.text,
                maxLines = 1,
            )
            Text(
                "Upraveno: ${Fmt.date(note.updatedAt)}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = pal.sub,
                modifier = Modifier.padding(top = 3.dp),
            )
            if (note.detail.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    note.detail,
                    fontSize = 13.sp,
                    color = pal.sub,
                    maxLines = 2,
                )
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(
    store: Store,
    pal: Palette,
    dark: Boolean,
    kind: NoteKind,
    existing: Note?,
    onDismiss: () -> Unit,
) {
    val accent = if (kind == NoteKind.TASK) TaskActiveColor else NoteColor
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var detail by remember(existing?.id) { mutableStateOf(existing?.detail ?: "") }
    val canSave = title.isNotBlank()

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = pal.bg,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                when {
                    kind == NoteKind.TASK && existing == null -> "Nový úkol"
                    kind == NoteKind.TASK -> "Úprava úkolu"
                    existing == null -> "Nová poznámka"
                    else -> "Úprava poznámky"
                },
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = accent,
            )
            if (existing != null) {
                Text(
                    "Vytvořeno: ${Fmt.date(existing.createdAt)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = pal.sub,
                )
            }
            Field("Nadpis", title, { title = it }, pal, accent, placeholder = "Nadpis")
            DetailField(
                label = "Detail",
                value = detail,
                onChange = { detail = it },
                pal = pal,
                accent = accent,
            )
            if (existing != null) {
                // Hotový / aktivní úkol
                if (kind == NoteKind.TASK) {
                    val doneColor = if (existing.done) TaskActiveColor else TaskDoneColor
                    AppButton(
                        if (existing.done) "Označit jako aktivní" else "Označit jako hotové",
                        doneColor, pal,
                        onClick = { store.call { setNoteFlags(existing.id, !existing.done, existing.favorite) } },
                        modifier = Modifier.fillMaxWidth(),
                        filled = false,
                    )
                }
                AppButton(
                    if (existing.favorite) "Odebrat z oblíbených" else "Přidat do oblíbených",
                    Color(0xFFCA8A04), pal,
                    onClick = { store.call { setNoteFlags(existing.id, existing.done, !existing.favorite) } },
                    modifier = Modifier.fillMaxWidth(),
                    filled = false,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    if (existing == null) "Přidat" else "Uložit",
                    accent, pal,
                    modifier = Modifier.weight(1f),
                    enabled = canSave,
                    onClick = {
                        val res = store.call {
                            if (existing == null) {
                                addNote(kind, title.trim(), detail)
                            } else {
                                updateNote(existing.id, title.trim(), detail)
                            }
                        }
                        if (res != null) {
                            if (existing == null && kind == NoteKind.NOTE) store.stockStepNote(title, detail)
                            store.message(if (existing == null) "Uloženo." else "Změny uloženy.")
                            onDismiss()
                        }
                    },
                )
            }
            if (existing != null) {
                AppButton(
                    "Smazat", AppColors.expense, pal,
                    onClick = {
                        val res = store.call { deleteNote(existing.id) }
                        if (res != null) {
                            store.message("Smazáno do koše.")
                            onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    filled = false,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun DetailField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    pal: Palette,
    accent: Color,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(pal.card)
                .border(1.5.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onChange,
                minLines = 3,
                textStyle = androidx.compose.ui.text.TextStyle(color = pal.text, fontSize = 16.sp),
                decorationBox = { inner ->
                    if (value.isEmpty()) Text("Volitelný detail", color = pal.sub.copy(alpha = 0.7f), fontSize = 16.sp)
                    inner()
                },
            )
        }
    }
}
