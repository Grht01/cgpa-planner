package com.ahmedimrankabir.cgpaplanner

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.UUID

const val APP_NAME = "CGPA Planner for UIU Students"
const val DISCLAIMER = "This is an unofficial planning tool. Results and suggestions are estimates based on data you enter. Official grades, CGPA and course requirements are those issued by United International University. Consult your academic advisor before registration."
const val MIN_DEGREE_CGPA = 2.0
// Tolerance for comparing calculated GPAs, so binary floating-point noise never changes a result.
const val GPA_EPSILON = 1e-9
const val MAX_DOCUMENT_BYTES = 8 * 1024 * 1024

fun newId(): String = UUID.randomUUID().toString()
fun codeKey(code: String): String = code.trim().uppercase(Locale.ROOT).replace(Regex("\\s+"), "")
// Rounds half up on the decimal value. The first step removes binary noise, so 3.3349999999999995 is shown as 3.34.
fun fmt(value: Double): String = BigDecimal(value).setScale(9, RoundingMode.HALF_UP).setScale(2, RoundingMode.HALF_UP).toPlainString()
fun displayGpa(value: Double?): String = value?.let(::fmt) ?: "—"
fun courseLabel(code: String, title: String): String = if (title.isBlank()) code else "$code · $title"
// Text for an editable number box: 3 instead of 3.0.
fun numberText(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
fun creditText(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else fmt(value)

@Serializable
enum class Grade(val label: String, val points: Double?, val minimumMark: Int?, val status: String = "") {
    A("A", 4.00, 90),
    A_MINUS("A-", 3.67, 86),
    B_PLUS("B+", 3.33, 82),
    B("B", 3.00, 78),
    B_MINUS("B-", 2.67, 74),
    C_PLUS("C+", 2.33, 70),
    C("C", 2.00, 66),
    C_MINUS("C-", 1.67, 62),
    D_PLUS("D+", 1.33, 58),
    D("D", 1.00, 55),
    F("F", 0.00, 0),
    I("I", null, null, "Incomplete"),
    IP("In progress", null, null, "In progress"),
    W("W", null, null, "Withdrawn");

    val passed: Boolean get() = (points ?: -1.0) >= 1.0
    // The course is not finished yet, so it should not be suggested again.
    val pending: Boolean get() = this == I || this == IP

    companion object {
        fun fromMarks(marks: Int): Grade {
            require(marks in 0..100) { "Marks must be an integer from 0 to 100." }
            return entries.first { it.minimumMark != null && marks >= it.minimumMark }
        }
    }
}

@Serializable
enum class RetakePolicy(val label: String) {
    BEST("Best completed grade"), LATEST("Latest completed grade")
}

@Serializable
data class StudentProfile(
    val name: String = "",
    val studentId: String = "",
    val program: String = "",
    val requiredCredits: Double = 0.0,
    val targetCgpa: Double = 3.0
)

@Serializable
data class PlannerSettings(
    val retakePolicy: RetakePolicy = RetakePolicy.BEST,
    val creditLimit: Double = 15.0
)

@Serializable
data class CourseAttempt(
    val id: String = newId(),
    val code: String,
    val title: String,
    val credits: Double,
    val grade: Grade,
    val marks: Int? = null,
    // Set when the student first took this course before the quick start total.
    val earlierGrade: Grade? = null
) {
    val label: String get() = courseLabel(code, title)
}

@Serializable
data class Trimester(
    val id: String = newId(),
    val name: String,
    val attempts: List<CourseAttempt> = emptyList()
)

@Serializable
data class CurriculumCourse(
    val code: String,
    val title: String,
    val credits: Double,
    val prerequisites: List<String> = emptyList(),
    val core: Boolean = true,
    val recommendedTrimester: Int? = null
)

// Totals from before the first recorded trimester, so students need not enter every past course.
@Serializable
data class StartingPoint(
    val cgpa: Double,
    val gpaCredits: Double,
    val earnedCredits: Double,
    val passedCodes: List<String> = emptyList()
)

@Serializable
data class PlannerData(
    val schemaVersion: Int = 1,
    val profile: StudentProfile = StudentProfile(),
    val settings: PlannerSettings = PlannerSettings(),
    val trimesters: List<Trimester> = emptyList(),
    val curriculum: List<CurriculumCourse> = emptyList(),
    val startingPoint: StartingPoint? = null
)

object Validation {
    private fun text(value: String, field: String, required: Boolean = true, max: Int = 200) {
        require(!required || value.isNotBlank()) { "$field is required." }
        require(value.length <= max) { "$field must be at most $max characters." }
        require(value.none { it.isISOControl() }) { "$field contains unsupported control characters." }
    }

    fun credits(value: Double, field: String = "Credits", max: Double = 30.0) {
        require(value.isFinite() && value > 0 && value <= max) {
            "$field must be greater than 0 and at most ${creditText(max)}."
        }
    }

    fun profile(profile: StudentProfile) {
        text(profile.name, "Name", false)
        text(profile.studentId, "Student ID", false)
        text(profile.program, "Program", false)
        require(profile.requiredCredits.isFinite() && profile.requiredCredits in 0.0..1000.0) {
            "Required credits must be between 0 and 1000 (0 = not set)."
        }
        require(profile.targetCgpa.isFinite() && profile.targetCgpa in 0.0..4.0) {
            "Target CGPA must be between 0 and 4."
        }
    }

    fun attempt(attempt: CourseAttempt) {
        text(attempt.id, "Attempt ID", max = 100)
        text(attempt.code, "Course code", max = 40)
        text(attempt.title, "Course title", false)
        credits(attempt.credits)
        attempt.earlierGrade?.let { require(it.points != null) { "The earlier grade must be a completed grade." } }
        attempt.marks?.let {
            require(Grade.fromMarks(it) == attempt.grade) { "Marks and letter grade do not match." }
        }
    }

    fun startingPoint(start: StartingPoint) {
        require(start.cgpa.isFinite() && start.cgpa in 0.0..4.0) { "Current CGPA must be between 0 and 4." }
        require(start.earnedCredits.isFinite() && start.earnedCredits in 0.0..1000.0) { "Completed credits must be between 0 and 1000." }
        credits(start.gpaCredits, "Total quick start credits", 1000.0)
        require(start.earnedCredits <= start.gpaCredits + GPA_EPSILON) { "Completed credits cannot be more than the credits counted in CGPA." }
        start.passedCodes.forEach { text(it, "Passed course code", max = 40) }
    }

    fun curriculum(course: CurriculumCourse) {
        text(course.code, "Course code", max = 40)
        text(course.title, "Course title")
        credits(course.credits)
        course.prerequisites.forEach { text(it, "Prerequisite code", max = 40) }
        val keys = course.prerequisites.map(::codeKey)
        require(keys.distinct().size == keys.size) { "Duplicate prerequisites for ${course.code}." }
        require(codeKey(course.code) !in keys) { "A course cannot require itself." }
        course.recommendedTrimester?.let { require(it in 1..100) { "Recommended trimester must be from 1 to 100." } }
    }

    fun data(data: PlannerData): PlannerData {
        require(data.schemaVersion == 1) { "Unsupported backup schema version." }
        profile(data.profile)
        credits(data.settings.creditLimit, "Credit limit", 60.0)
        require(data.trimesters.map { it.id }.distinct().size == data.trimesters.size) { "Duplicate trimester ID." }
        val allIds = mutableSetOf<String>()
        data.trimesters.forEach { trimester ->
            text(trimester.id, "Trimester ID", max = 100)
            text(trimester.name, "Trimester name", max = 80)
            require(trimester.attempts.map { codeKey(it.code) }.distinct().size == trimester.attempts.size) {
                "A course may appear only once in a trimester. Use a later trimester for a retake."
            }
            trimester.attempts.forEach {
                attempt(it)
                require(allIds.add(it.id)) { "Duplicate attempt ID." }
            }
        }
        data.startingPoint?.let { start ->
            startingPoint(start)
            require(AcademicEngine.earlierAttempts(data).sumOf { it.credits } <= start.gpaCredits + GPA_EPSILON) {
                "Courses marked as taken before quick start have more credits than your quick start total."
            }
        }
        data.curriculum.forEach(::curriculum)
        val indexed = data.curriculum.associateBy { codeKey(it.code) }
        require(indexed.size == data.curriculum.size) { "Duplicate curriculum course code." }
        // Unknown prerequisite codes are allowed, but are never treated as passed automatically.
        // Iterative topological check avoids stack overflow on long prerequisite chains.
        val incoming = indexed.keys.associateWith { 0 }.toMutableMap()
        val dependents = mutableMapOf<String, MutableList<String>>()
        indexed.forEach { (key, course) ->
            course.prerequisites.map(::codeKey).filter { it in indexed }.forEach { prerequisite ->
                incoming[key] = incoming.getValue(key) + 1
                dependents.getOrPut(prerequisite) { mutableListOf() }.add(key)
            }
        }
        val ready = ArrayDeque(incoming.filterValues { it == 0 }.keys)
        var processed = 0
        while (ready.isNotEmpty()) {
            val key = ready.removeFirst()
            processed++
            dependents[key].orEmpty().forEach { dependent ->
                val remaining = incoming.getValue(dependent) - 1
                incoming[dependent] = remaining
                if (remaining == 0) ready.addLast(dependent)
            }
        }
        require(processed == indexed.size) { "Curriculum contains a circular prerequisite." }
        return data
    }
}

// UIU runs Spring, Summer and Fall trimesters. The suggested name can always be edited.
object TermNames {
    private val seasons = listOf("Spring", "Summer", "Fall")

    fun current(year: Int, month: Int): String = when (month) {
        1 -> "Fall ${year - 1}"
        in 2..6 -> "Spring $year"
        in 7..9 -> "Summer $year"
        else -> "Fall $year"
    }

    fun next(trimesters: List<Trimester>, quickStart: Boolean, year: Int, month: Int): String {
        val last = trimesters.lastOrNull() ?: return if (quickStart) current(year, month) else ""
        val match = Regex("(?i)^(spring|summer|fall)\\s+(\\d{4})$").find(last.name.trim()) ?: return ""
        val season = seasons.indexOfFirst { it.equals(match.groupValues[1], true) }
        val lastYear = match.groupValues[2].toInt()
        return if (season == 2) "Spring ${lastYear + 1}" else "${seasons[season + 1]} $lastYear"
    }
}
