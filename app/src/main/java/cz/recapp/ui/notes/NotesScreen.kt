
package cz.recapp.ui.notes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import cz.recapp.ui.components.MainScreen
import cz.recapp.ui.theme.RecappTypography

data class TranscriptSegment(
    val startSecond: Int,
    val text: String
)

// Temporary data - later replaced by the Room database
val demoNotes: List<Note> = run {
    val now = System.currentTimeMillis()
    val hour = 60 * 60 * 1000L
    val day = 24 * hour

    listOf(
        Note(
            id = 1L,
            title = null,
            createdAt = now - hour,
            durationSeconds = 192,
            audioPath = "",
            transcript = null,
            summary = null
        ),
        Note(
            id = 2L,
            title = null,
            createdAt = now - 4 * hour,
            durationSeconds = 48,
            audioPath = "",
            transcript = null,
            summary = null
        ),
        Note(
            id = 3L,
            title = "We moved the signing to the fourteenth",
            createdAt = now - day,
            durationSeconds = 78,
            audioPath = "",
            transcript = """
                We moved the signing to the fourteenth.
                I just got off the phone with the notary. She can only do the morning, so ten o'clock at her office.
                She will send the revised deed by Monday, and I need to read it before we sign anything.
            """.trimIndent(),
            summary = "The notary moved the signing to the 14th at " +
                    "10:00, at her office. She sends the revised deed " +
                    "on Monday; read it before signing. Bring both " +
                    "passports and the old deed. Marc signs by proxy " +
                    "if he cannot move his flight."
        ),
        Note(
            id = 4L,
            title = "Documents to bring on the fourteenth",
            createdAt = now - 3 * day,
            durationSeconds = 120,
            audioPath = "",
            transcript = """
                We need our passports and the old deed.
                Ask the notary if a certified copy is enough for the bank.
            """.trimIndent(),
            summary = "Bring both passports and the old deed. " +
                    "Ask the notary about the certified copy."
        )
    )
}

fun formatNoteTime(seconds: Int): String =
    "%02d:%02d".format(seconds / 60, seconds % 60)

fun formatNoteDate(createdAt: Long): String =
    java.text.SimpleDateFormat(
        "dd MMM, HH:mm",
        java.util.Locale.getDefault()
    ).format(java.util.Date(createdAt))

@Composable
fun NotesScreen(
    onRecordClick: () -> Unit = {},
    onNoteClick: (Long) -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    var searchQuery by rememberSaveable {
        mutableStateOf("")
    }

    val matchingNotes = demoNotes.filter { note ->
        if (searchQuery.isBlank()) {
            true
        } else {
            note.transcript != null && (
                    note.title?.contains(searchQuery, ignoreCase = true) == true||
                            note.summary?.contains(searchQuery, ignoreCase = true) == true||
                            note.transcript.contains(searchQuery, ignoreCase = true)
                    )
        }
    }

    MainScreen(
        title = "Notes",
        selectedTab = 1,
        onTabSelected = { index ->
            if (index == 0) onRecordClick()
        },
        headerAction = {
            TextButton(onClick = onSettingsClick) {
                Text(
                    "Settings",
                    textDecoration = TextDecoration.Underline
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text("Search notes")
                },
                singleLine = true,
                shape = RoundedCornerShape(7.dp),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        TextButton(
                            onClick = { searchQuery = "" }
                        ) {
                            Text("×")
                        }
                    }
                }
            )

            Spacer(Modifier.height(24.dp))

            if (searchQuery.isBlank()) {
                SectionLabel("WAITING")

                demoNotes.filter { it.transcript == null }.forEach { note ->
                    NoteRow(note) { onNoteClick(note.id) }
                }

                Spacer(Modifier.height(20.dp))
                SectionLabel("TRANSCRIBED")
            } else {
                Text(
                    text = "${matchingNotes.size} notes",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
            }

            val visibleNotes = if (searchQuery.isBlank()) {
                demoNotes.filter { it.transcript != null }
            } else {
                matchingNotes
            }

            visibleNotes.forEach { note ->
                NoteRow(note) {
                    onNoteClick(note.id)
                }
            }
            val pendingCount = demoNotes.count { it.transcript == null }
            if (searchQuery.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    "$pendingCount notes are waiting for tonight and are not searched yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = RecappTypography.label,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun NoteRow(
    note: Note,
    onClick: () -> Unit
) {
    val waiting = note.transcript == null
    val dateLabel = formatNoteDate(note.createdAt)
    val preview = note.transcript.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp)
    ) {
        Text(
            text = note.title ?: dateLabel,
            style = RecappTypography.noteTitle
        )

        if (preview.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = preview,
                style = RecappTypography.notePreview,
                maxLines = 2
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = if (waiting) {
                "${formatNoteTime(note.durationSeconds)}  •  Waiting for tonight"
            } else {
                "$dateLabel  •  ${formatNoteTime(note.durationSeconds)}  •  Transcribed"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (waiting) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }

    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant
    )
}
