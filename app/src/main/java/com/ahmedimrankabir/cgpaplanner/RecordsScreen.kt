package com.ahmedimrankabir.cgpaplanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Dialogs are remembered by ID rather than by object, so they survive screen rotation.
private const val NEW = ""

@Composable
fun RecordsScreen(data: PlannerData, enabled: Boolean, update: ((PlannerData) -> PlannerData) -> Unit) {
    var editTermId by rememberSaveable { mutableStateOf<String?>(null) }
    var courseTermId by rememberSaveable { mutableStateOf<String?>(null) }
    var courseId by rememberSaveable { mutableStateOf(NEW) }
    var deleteTermId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    val counted = AcademicEngine.countedAttempts(data).map { it.id }.toSet()

    fun changeTerm(id: String, change: (Trimester) -> Trimester) = update { current ->
        current.copy(trimesters = current.trimesters.map { if (it.id == id) change(it) else it })
    }

    fun move(id: String, offset: Int) = update { current ->
        val index = current.trimesters.indexOfFirst { it.id == id }
        val newIndex = index + offset
        if (index < 0 || newIndex !in current.trimesters.indices) current else {
            val list = current.trimesters.toMutableList()
            val term = list.removeAt(index)
            list.add(newIndex, term)
            current.copy(trimesters = list)
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Section("Academic records", "Keep trimesters in chronological order, oldest first. Retakes remain visible in history.")
            Spacer(Modifier.height(8.dp))
            Button(onClick = { editTermId = NEW }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("+ Add trimester") }
        }
        if (data.trimesters.isEmpty()) item { Notice("No trimesters yet. Create a trimester and enter its courses.") }
        itemsIndexed(data.trimesters, key = { _, term -> term.id }) { index, term ->
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(term.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
                        Text("Trimester GPA: ${displayGpa(AcademicEngine.trimesterGpa(term).gpa)}", color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = { editTermId = term.id }, enabled = enabled) { Text("Edit") }
                }
                Text("${creditText(AcademicEngine.trimesterGpa(term).gpaCredits)} GPA credits · ${term.attempts.size} courses", style = MaterialTheme.typography.bodySmall)
                if (term.attempts.isEmpty()) Text("No courses recorded.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                term.attempts.forEach { course ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${course.code} · ${course.title}", fontWeight = FontWeight.Medium)
                            Text("${creditText(course.credits)} credits · ${course.marks?.let { "$it marks · " }.orEmpty()}${when {
                                course.grade == Grade.I -> "Incomplete"
                                course.id in counted -> "Counts in CGPA"
                                else -> "History only"
                            }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = MaterialTheme.shapes.small, color = if (course.grade == Grade.F) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer) {
                            Text(course.grade.label, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontWeight = FontWeight.Bold)
                        }
                    }
                    Row {
                        TextButton(onClick = { courseId = course.id; courseTermId = term.id }, enabled = enabled) { Text("Edit") }
                        TextButton(onClick = { deleteCourseId = course.id }, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
                    }
                }
                OutlinedButton(onClick = { courseId = NEW; courseTermId = term.id }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("+ Add course") }
                Row {
                    TextButton(onClick = { move(term.id, -1) }, enabled = enabled && index > 0) { Text("↑ Earlier") }
                    TextButton(onClick = { move(term.id, 1) }, enabled = enabled && index < data.trimesters.lastIndex) { Text("↓ Later") }
                    TextButton(onClick = { deleteTermId = term.id }, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
                }
            }
        }
    }

    editTermId?.let { id ->
        val original = data.trimesters.find { it.id == id }
        if (id == NEW || original != null) TrimesterDialog(original, { editTermId = null }) { term ->
            if (original == null) update { it.copy(trimesters = it.trimesters + term) }
            else changeTerm(term.id) { it.copy(name = term.name) }
        }
    }
    data.trimesters.find { it.id == courseTermId }?.let { term ->
        val original = term.attempts.find { it.id == courseId }
        if (courseId == NEW || original != null) CourseDialog(original, data.curriculum,
            term.attempts.filterNot { it.id == original?.id }.map { codeKey(it.code) }.toSet(),
            { courseTermId = null }) { course ->
            changeTerm(term.id) { latest ->
                latest.copy(attempts = if (original == null) latest.attempts + course
                    else latest.attempts.map { if (it.id == course.id) course else it })
            }
        }
    }
    data.trimesters.find { it.id == deleteTermId }?.let { term ->
        ConfirmDialog("Delete trimester?", "All ${term.attempts.size} course attempts in ${term.name} will be removed.", "Delete", { deleteTermId = null }) {
            update { current -> current.copy(trimesters = current.trimesters.filterNot { it.id == term.id }) }
        }
    }
    deleteCourseId?.let { id ->
        val term = data.trimesters.find { term -> term.attempts.any { it.id == id } }
        val course = term?.attempts?.find { it.id == id }
        if (term != null && course != null) {
            ConfirmDialog("Delete course?", "Delete ${course.code} from ${term.name}? This changes calculated GPAs.", "Delete", { deleteCourseId = null }) {
                changeTerm(term.id) { latest -> latest.copy(attempts = latest.attempts.filterNot { it.id == id }) }
            }
        }
    }
}
