package com.ahmedimrankabir.cgpaplanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

@Composable
fun Section(title: String, detail: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        detail?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun Notice(text: String, error: Boolean = false) {
    Surface(
        color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Text(text, Modifier.fillMaxWidth().padding(12.dp),
            color = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, enabled: Boolean = true) {
    OutlinedTextField(
        value, onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keyboard), enabled = enabled
    )
}

@Composable
fun <T> Choice(label: String, value: T, options: List<T>, onChange: (T) -> Unit, enabled: Boolean = true, describe: (T) -> String = { it.toString() }) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
                Text(describe(value), modifier = Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 320.dp)) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(describe(option)) }, onClick = { onChange(option); open = false })
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { Button(onClick = { onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

fun parseNumber(value: String, label: String): Double =
    value.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw IllegalArgumentException("$label must be a valid number.")

@Composable
fun TrimesterDialog(original: Trimester?, suggestedName: String, onDismiss: () -> Unit, onSave: (Trimester) -> Unit) {
    var name by rememberSaveable { mutableStateOf(original?.name ?: suggestedName) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (original == null) "Add trimester" else "Edit trimester") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Trimester name, e.g. Fall 2026", name, { name = it })
                error?.let { Notice(it, true) }
            }
        },
        confirmButton = {
            Button(onClick = {
                try {
                    val next = original?.copy(name = name.trim()) ?: Trimester(name = name.trim())
                    Validation.data(PlannerData(trimesters = listOf(next)))
                    onSave(next)
                    onDismiss()
                } catch (e: Exception) { error = e.message }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CourseDialog(
    original: CourseAttempt?,
    templates: List<CurriculumCourse>,
    existingCodes: Set<String>,
    onDismiss: () -> Unit,
    askEarlier: Boolean = false,
    allowAnother: Boolean = false,
    onSave: (CourseAttempt) -> Unit
) {
    var code by rememberSaveable { mutableStateOf(original?.code.orEmpty()) }
    var title by rememberSaveable { mutableStateOf(original?.title.orEmpty()) }
    var credits by rememberSaveable { mutableStateOf(original?.credits?.let(::numberText) ?: DEFAULT_CREDITS) }
    var earlier by rememberSaveable { mutableStateOf(original?.earlierGrade) }
    var added by rememberSaveable { mutableStateOf<String?>(null) }
    var grade by rememberSaveable { mutableStateOf(original?.grade ?: Grade.A) }
    var marksMode by rememberSaveable { mutableStateOf(original?.marks != null) }
    var marks by rememberSaveable { mutableStateOf(original?.marks?.toString().orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var templateOpen by remember { mutableStateOf(false) }
    val eligibleTemplates = templates.filter { codeKey(it.code) !in existingCodes }

    fun save(another: Boolean) {
        try {
            val number = if (marksMode) marks.trim().toIntOrNull() ?: kotlin.error("Enter whole-number marks from 0 to 100.") else null
            val attempt = CourseAttempt(
                id = original?.id ?: newId(), code = code.trim(), title = title.trim(),
                credits = parseNumber(credits, "Credits"),
                grade = number?.let { Grade.fromMarks(it) } ?: grade, marks = number,
                earlierGrade = if (askEarlier) earlier else original?.earlierGrade
            )
            Validation.attempt(attempt)
            require(codeKey(code) !in existingCodes) { "This course already appears in this trimester/scenario." }
            onSave(attempt)
            if (another) {
                added = attempt.code
                code = ""; title = ""; credits = DEFAULT_CREDITS; marks = ""; earlier = null; error = null
            } else onDismiss()
        } catch (e: Exception) { error = e.message ?: "Invalid course." }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (original == null) "Add course" else "Edit course") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (eligibleTemplates.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { templateOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Select saved course ▾") }
                        DropdownMenu(expanded = templateOpen, onDismissRequest = { templateOpen = false }, modifier = Modifier.heightIn(max = 280.dp)) {
                            eligibleTemplates.forEach { course ->
                                DropdownMenuItem(text = { Text(courseLabel(course.code, course.title)) }, onClick = {
                                    code = course.code; title = course.title; credits = numberText(course.credits); templateOpen = false
                                })
                            }
                        }
                    }
                }
                added?.let { Text("$it added. Enter the next course.", color = MaterialTheme.colorScheme.primary) }
                Field("Course code", code, { typed ->
                    code = typed
                    // Fill the details when the code is already known.
                    eligibleTemplates.find { codeKey(it.code) == codeKey(typed) }?.takeIf { title.isBlank() }?.let {
                        title = it.title; credits = numberText(it.credits)
                    }
                })
                Field("Course title (optional)", title, { title = it })
                Field("Credits", credits, { credits = it }, KeyboardType.Decimal)
                Choice("Grade entry", marksMode, listOf(false, true), { marksMode = it }) {
                    if (it) "Marks (0–100)" else "Letter grade"
                }
                if (marksMode) {
                    Field("Marks (whole number)", marks, { marks = it }, KeyboardType.Number)
                    marks.toIntOrNull()?.takeIf { it in 0..100 }?.let { Text("Grade: ${Grade.fromMarks(it).label}") }
                } else {
                    Choice("Letter grade", grade, Grade.entries, { grade = it }) {
                        it.points?.let { points -> "${it.label} · ${fmt(points)}" } ?: it.status
                    }
                }
                if (askEarlier) Choice("Taken before quick start?", earlier, listOf(null) + Grade.entries.filter { it.points != null }, { earlier = it }) {
                    if (it == null) "No, first time" else "Yes, old grade was ${it.label}"
                }
                error?.let { Notice(it, true) }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (allowAnother && original == null) TextButton(onClick = { save(true) }) { Text("Save + next") }
                Button(onClick = { save(false) }) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (added == null) "Cancel" else "Close") } }
    )
}

private const val DEFAULT_CREDITS = "3"

@Composable
fun QuickStartDialog(data: PlannerData, onDismiss: () -> Unit, update: ((PlannerData) -> PlannerData) -> Unit) {
    val start = data.startingPoint
    var cgpa by rememberSaveable { mutableStateOf(start?.cgpa?.let(::numberText).orEmpty()) }
    var completed by rememberSaveable { mutableStateOf(start?.earnedCredits?.let(::numberText).orEmpty()) }
    var failed by rememberSaveable { mutableStateOf(start?.let { numberText(it.gpaCredits - it.earnedCredits) } ?: "0") }
    var required by rememberSaveable { mutableStateOf(if (data.profile.requiredCredits > 0) numberText(data.profile.requiredCredits) else "") }
    var target by rememberSaveable { mutableStateOf(numberText(data.profile.targetCgpa)) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick start") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (data.trimesters.isEmpty()) "Copy these from your latest grade report."
                    else "Enter your totals from before the first trimester in Records, so nothing is counted twice.")
                Field("Current CGPA", cgpa, { cgpa = it }, KeyboardType.Decimal)
                Field("Completed credits", completed, { completed = it }, KeyboardType.Decimal)
                Field("Credits of F grades still in CGPA", failed, { failed = it }, KeyboardType.Decimal)
                Field("Total degree credits (optional)", required, { required = it }, KeyboardType.Decimal)
                Field("Target CGPA (0–4)", target, { target = it }, KeyboardType.Decimal)
                error?.let { Notice(it, true) }
            }
        },
        confirmButton = {
            Button(onClick = {
                try {
                    val earned = parseNumber(completed, "Completed credits")
                    val unpassed = if (failed.isBlank()) 0.0 else parseNumber(failed, "F credits")
                    require(unpassed >= 0) { "F credits cannot be negative." }
                    val next = StartingPoint(parseNumber(cgpa, "Current CGPA"), earned + unpassed, earned, start?.passedCodes.orEmpty())
                    val degree = if (required.isBlank()) 0.0 else parseNumber(required, "Total degree credits")
                    val goal = parseNumber(target, "Target CGPA")
                    fun apply(current: PlannerData) = current.copy(startingPoint = next,
                        profile = current.profile.copy(requiredCredits = degree, targetCgpa = goal))
                    Validation.data(apply(data))
                    update(::apply)
                    onDismiss()
                } catch (e: Exception) { error = e.message }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CurriculumDialog(original: CurriculumCourse?, otherCourses: List<CurriculumCourse>, onDismiss: () -> Unit, onSave: (CurriculumCourse) -> Unit) {
    var code by rememberSaveable { mutableStateOf(original?.code.orEmpty()) }
    var title by rememberSaveable { mutableStateOf(original?.title.orEmpty()) }
    var credits by rememberSaveable { mutableStateOf(original?.credits?.toString().orEmpty()) }
    var prereqs by rememberSaveable { mutableStateOf(original?.prerequisites?.joinToString("; ").orEmpty()) }
    var core by rememberSaveable { mutableStateOf(original?.core ?: true) }
    var recommended by rememberSaveable { mutableStateOf(original?.recommendedTrimester?.toString().orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (original == null) "Add curriculum course" else "Edit curriculum course") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Course code", code, { code = it })
                Field("Course title", title, { title = it })
                Field("Credits", credits, { credits = it }, KeyboardType.Decimal)
                Choice("Course type", core, listOf(true, false), { core = it }) { if (it) "Core" else "Elective" }
                Field("Prerequisite codes (; separated)", prereqs, { prereqs = it })
                Field("Recommended trimester (optional)", recommended, { recommended = it }, KeyboardType.Number)
                error?.let { Notice(it, true) }
            }
        },
        confirmButton = {
            Button(onClick = {
                try {
                    val course = CurriculumCourse(code.trim(), title.trim(), parseNumber(credits, "Credits"),
                        Csv.splitPrerequisites(prereqs), core,
                        if (recommended.isBlank()) null else recommended.trim().toIntOrNull() ?: kotlin.error("Invalid trimester number."))
                    Validation.data(PlannerData(curriculum = otherCourses + course))
                    onSave(course)
                    onDismiss()
                } catch (e: Exception) { error = e.message }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
