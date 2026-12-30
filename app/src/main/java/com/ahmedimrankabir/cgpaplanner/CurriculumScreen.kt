package com.ahmedimrankabir.cgpaplanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun CurriculumScreen(data: PlannerData, enabled: Boolean, update: ((PlannerData) -> PlannerData) -> Unit, pickCsv: () -> Unit) {
    // Course keys, not objects, so open dialogs survive screen rotation. An empty key means a new course.
    var editorKey by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingKey by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmImport by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    val passed = AcademicEngine.passedCodes(data)
    val current = AcademicEngine.withStatus(data, Grade.IP).map { codeKey(it.code) }.toSet()
    val recorded = AcademicEngine.countedAttempts(data).map { codeKey(it.code) }.toSet()
    val before = data.startingPoint?.passedCodes.orEmpty().map(::codeKey).toSet()
    val displayed = data.curriculum.filter { it.code.contains(search, true) || it.title.contains(search, true) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Section("Curriculum manager", "${data.curriculum.size} courses · Enter or import your official program list. No UIU curriculum is preloaded.")
            Spacer(Modifier.height(10.dp))
            Button(onClick = { editorKey = "" }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("+ Add curriculum course") }
            OutlinedButton(onClick = { confirmImport = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Import curriculum CSV") }
            Text("CSV columns: code, title, credits, prerequisites, core/elective, recommended trimester. Separate prerequisites with semicolons.", style = MaterialTheme.typography.bodySmall)
            if (data.curriculum.isNotEmpty()) Field("Search course code or title", search, { search = it })
        }
        if (data.startingPoint != null && data.curriculum.isNotEmpty()) item {
            Notice("You used quick start, so tick the courses you have already passed. Suggestions will then skip them.")
        }
        if (displayed.isEmpty()) item { Notice(if (data.curriculum.isEmpty()) "No curriculum loaded." else "No matching courses.") }
        items(displayed, key = { codeKey(it.code) }) { course ->
            Panel {
                Text("${course.code} · ${course.title}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text("${creditText(course.credits)} credits · ${if (course.core) "Core" else "Elective"} · Trimester ${course.recommendedTrimester ?: "—"}")
                Text("Prerequisites: ${course.prerequisites.joinToString("; ").ifBlank { "None entered" }}", style = MaterialTheme.typography.bodyMedium)
                val status = when {
                    codeKey(course.code) in passed -> "Passed"
                    codeKey(course.code) in current -> "In progress"
                    AcademicEngine.prerequisitesPassed(course, passed) -> "Prerequisites satisfied"
                    else -> "Prerequisites not yet satisfied"
                }
                Text(status, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                val key = codeKey(course.code)
                if (data.startingPoint != null && key !in recorded) {
                    OutlinedButton(onClick = {
                        update { latest ->
                            latest.copy(startingPoint = latest.startingPoint?.let { start ->
                                val others = start.passedCodes.filterNot { codeKey(it) == key }
                                start.copy(passedCodes = if (key in before) others else others + course.code)
                            })
                        }
                    }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(if (key in before) "✓ Already passed (tap to undo)" else "I already passed this") }
                }
                Row {
                    TextButton(onClick = { editorKey = codeKey(course.code) }, enabled = enabled) { Text("Edit") }
                    TextButton(onClick = { deletingKey = codeKey(course.code) }, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
                }
            }
        }
    }
    editorKey?.let { key ->
        val original = data.curriculum.find { codeKey(it.code) == key }
        if (key.isEmpty() || original != null) CurriculumDialog(original, data.curriculum.filterNot { codeKey(it.code) == key }, { editorKey = null }) { course ->
            update { current ->
                current.copy(curriculum = if (original == null) current.curriculum + course
                    else current.curriculum.map { if (codeKey(it.code) == key) course else it })
            }
        }
    }
    data.curriculum.find { codeKey(it.code) == deletingKey }?.let { course ->
        ConfirmDialog("Delete curriculum course?", "Remove ${course.code} from the curriculum? Academic records are unchanged. Other courses that require this code remain blocked until the prerequisite is passed.", "Delete", { deletingKey = null }) {
            update { current -> current.copy(curriculum = current.curriculum.filterNot { codeKey(it.code) == codeKey(course.code) }) }
        }
    }
    if (confirmImport) ConfirmDialog("Import curriculum CSV?", "A valid CSV replaces the current curriculum only. Academic records and grades will remain unchanged.", "Choose CSV", { confirmImport = false }, pickCsv)
}
