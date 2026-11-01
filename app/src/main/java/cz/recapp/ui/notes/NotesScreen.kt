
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

data class NoteUi(
    val id: Int,
    val title: String,
    val durationSeconds: Int,
    val dateLabel: String,
    val waiting: Boolean,
    val preview: String = "",
    val summary: String = "",
    val transcript: List<TranscriptSegment> = emptyList()
)

// Temporary data - later replaced by the Room database
val demoNotes = listOf(
    NoteUi(
        id = 1,
        title = "Today, 11:20",
        durationSeconds = 192,
        dateLabel = "Today, 11:20",
        waiting = true
    ),
    NoteUi(
        id = 2,
        title = "Today, 08:05",
        durationSeconds = 48,
        dateLabel = "Today, 08:05",
        waiting = true
    ),
    NoteUi(
        id = 3,
        title = "We moved the signing to the fourteenth",
        durationSeconds = 78,
        dateLabel = "Yesterday, 18:42",
        waiting = false,
        preview = "I just got off the phone with the notary. She can only do the morning, so ten o'clock at her office.",
        summary = "The notary moved the signing to the 14th at 10:00, at her office. She sends the revised deed on Monday; read it before signing. Bring both passports and the old deed. Marc signs by proxy if he cannot move his flight.",
        transcript = listOf(
            TranscriptSegment(
                0,
                "We moved the signing to the fourteenth."
            ),
            TranscriptSegment(
                5,
                "I just got off the phone with the notary. She can only do the morning, so ten o'clock at her office."
            ),
            TranscriptSegment(
                19,
                "She will send the revised deed by Monday, and I need to read it before we sign anything."
            )
        )
    ),
    NoteUi(
        id = 4,
        title = "Documents to bring on the fourteenth",
        durationSeconds = 120,
        dateLabel = "4 Oct, 15:10",
        waiting = false,
        preview = "Passports for both of us, the old deed, and ask the notary whether a certified copy is enough for the bank.",
        summary = "Bring both passports and the old deed. Ask the notary about the certified copy.",
        transcript = listOf(
            TranscriptSegment(
                0,
                "We need our passports and the old deed."
            ),
            TranscriptSegment(
                100,
                "Ask the notary if a certified copy is enough for the bank."
            )
        )
    )
)

fun formatNoteTime(seconds: Int): String =
    "%02d:%02d".format(seconds / 60, seconds % 60)

@Composable
fun NotesScreen(
    onRecordClick: () -> Unit = {},
    onNoteClick: (Int) -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    var searchQuery by rememberSaveable {
        mutableStateOf("")
    }

    val matchingNotes = demoNotes.filter { note ->
        if (searchQuery.isBlank()) {
            true
        } else {
            !note.waiting && (
                    note.title.contains(searchQuery, ignoreCase = true) ||
                            note.preview.contains(searchQuery, ignoreCase = true) ||
                            note.summary.contains(searchQuery, ignoreCase = true) ||
                            note.transcript.any {
                                it.text.contains(searchQuery, ignoreCase = true)
                            }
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
                SectionLabel("TODAY")

                demoNotes.filter { it.waiting }.forEach { note ->
                    NoteRow(note) { onNoteClick(note.id) }
                }

                Spacer(Modifier.height(20.dp))
                SectionLabel("EARLIER")
            } else {
                Text(
                    text = "${matchingNotes.size} notes",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
            }

            val visibleNotes = if (searchQuery.isBlank()) {
                demoNotes.filter { !it.waiting }
            } else {
                matchingNotes
            }

            visibleNotes.forEach { note ->
                NoteRow(note) {
                    onNoteClick(note.id)
                }
            }

            if (searchQuery.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    "2 notes are waiting for tonight and are not searched yet.",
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
    note: NoteUi,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp)
    ) {
        Text(
            text = note.title,
            style = RecappTypography.noteTitle
        )

        if (note.preview.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = note.preview,
                style = RecappTypography.notePreview,
                maxLines = 2
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = if (note.waiting) {
                "${formatNoteTime(note.durationSeconds)}  •  Waiting for tonight"
            } else {
                "${note.dateLabel}  •  ${formatNoteTime(note.durationSeconds)}  •  Transcribed"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (note.waiting) {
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
