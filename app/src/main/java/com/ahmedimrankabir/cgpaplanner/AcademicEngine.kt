package com.ahmedimrankabir.cgpaplanner

import kotlin.math.max
import kotlin.math.min

data class GpaSummary(val gradePoints: Double, val gpaCredits: Double, val earnedCredits: Double) {
    val gpa: Double? get() = if (gpaCredits > 0) gradePoints / gpaCredits else null
}

data class TargetResult(val requiredAverage: Double, val reachable: Boolean, val maximumCgpa: Double)

data class Suggestion(val code: String, val title: String, val credits: Double, val reason: String, val possibleGain: Double)
data class SuggestionPlan(val suggestions: List<Suggestion>, val effectiveLimit: Double, val lighterLoad: Boolean, val totalCredits: Double)

object AcademicEngine {
    // Trimester list order is chronological; an incomplete attempt never replaces a completed grade.
    fun countedAttempts(data: PlannerData): List<CourseAttempt> {
        val grouped = linkedMapOf<String, CourseAttempt>()
        data.trimesters.flatMap { it.attempts }.filter { it.grade.points != null }.forEach { attempt ->
            val key = codeKey(attempt.code)
            val previous = grouped[key]
            if (previous == null || data.settings.retakePolicy == RetakePolicy.LATEST ||
                attempt.grade.points!! >= previous.grade.points!!
            ) grouped[key] = attempt
        }
        return grouped.values.toList()
    }

    fun summarize(attempts: List<CourseAttempt>): GpaSummary {
        val completed = attempts.filter { it.grade.points != null }
        return GpaSummary(
            completed.sumOf { it.credits * it.grade.points!! },
            completed.sumOf { it.credits },
            completed.filter { it.grade.passed }.sumOf { it.credits }
        )
    }

    fun trimesterGpa(trimester: Trimester): GpaSummary = summarize(trimester.attempts)
    fun cgpa(data: PlannerData): GpaSummary = summarize(countedAttempts(data))
    fun passedCodes(data: PlannerData): Set<String> = countedAttempts(data).filter { it.grade.passed }.map { codeKey(it.code) }.toSet()
    fun prerequisitesPassed(course: CurriculumCourse, passed: Set<String>): Boolean =
        course.prerequisites.all { codeKey(it) in passed }

    fun target(data: PlannerData, target: Double, newCredits: Double): TargetResult {
        require(target.isFinite() && target in 0.0..4.0) { "Target must be between 0 and 4." }
        Validation.credits(newCredits, "Planned new credits", 1000.0)
        val current = cgpa(data)
        val required = (target * (current.gpaCredits + newCredits) - current.gradePoints) / newCredits
        val maximum = (current.gradePoints + 4.0 * newCredits) / (current.gpaCredits + newCredits)
        return TargetResult(required, required <= 4.0 + GPA_EPSILON, maximum)
    }

    fun simulate(data: PlannerData, expected: List<CourseAttempt>): GpaSummary {
        val changed = data.copy(trimesters = data.trimesters + Trimester(name = "What-if", attempts = expected))
        Validation.data(changed)
        return cgpa(changed)
    }

    // Suggestion ranking. Lower numbers come first.
    private const val FAILED_CORE = 0
    private const val FAILED_OTHER = 1
    private const val IMPROVEMENT = 2
    private const val UNLOCKS = 3
    private const val REMAINING = 4

    fun suggestions(data: PlannerData): SuggestionPlan {
        val current = cgpa(data)
        val belowMinimum = current.gpa?.let { it < MIN_DEGREE_CGPA - GPA_EPSILON } ?: false
        val belowGoal = current.gpa?.let { it < data.profile.targetCgpa - GPA_EPSILON || belowMinimum } ?: false
        // A conservative local planning heuristic, not an official UIU credit restriction.
        val limit = if (belowMinimum) min(data.settings.creditLimit, 9.0) else data.settings.creditLimit
        val counted = countedAttempts(data).associateBy { codeKey(it.code) }
        val passed = passedCodes(data)
        val pending = data.trimesters.flatMap { it.attempts }.associateBy { codeKey(it.code) }
            .filterValues { it.grade == Grade.I }.keys
        val curriculum = data.curriculum.associateBy { codeKey(it.code) }
        data class Candidate(val suggestion: Suggestion, val priority: Int, val unlocks: Int, val trimester: Int)
        val candidates = mutableListOf<Candidate>()

        fun retakeGain(code: String, credits: Double): Double {
            val old = current.gpa ?: return 0.0
            val previous = counted[codeKey(code)]
            // Replacing the selected attempt with an A using this proposed credit value.
            val pts = current.gradePoints - (previous?.let { it.credits * it.grade.points!! } ?: 0.0) + credits * 4.0
            val den = current.gpaCredits - (previous?.credits ?: 0.0) + credits
            return if (den > 0) max(0.0, pts / den - old) else 0.0
        }

        fun countUnlocked(key: String): Int = data.curriculum.count { later ->
            val laterKey = codeKey(later.code)
            laterKey !in passed && laterKey !in pending && laterKey != key &&
                !prerequisitesPassed(later, passed) && prerequisitesPassed(later, passed + key)
        }

        // Recorded courses the curriculum does not describe: every course when no curriculum is loaded,
        // otherwise only failed ones, so a failure is never silently left out.
        counted.forEach { (key, prior) ->
            if (key in pending || key in curriculum) return@forEach
            val gain = retakeGain(prior.code, prior.credits)
            if (prior.grade == Grade.F) {
                candidates += Candidate(
                    Suggestion(prior.code, prior.title, prior.credits,
                        if (curriculum.isEmpty()) "Failed course; retake to earn credit. Prerequisites not available."
                        else "Failed course that is not in your curriculum list; retake to earn credit. Check its prerequisites.", gain),
                    FAILED_OTHER, 0, Int.MAX_VALUE
                )
            } else if (curriculum.isEmpty() && belowGoal && prior.grade != Grade.A && gain > GPA_EPSILON) {
                candidates += Candidate(
                    Suggestion(prior.code, prior.title, prior.credits, "Potential CGPA improvement; prerequisites not available.", gain),
                    IMPROVEMENT, 0, Int.MAX_VALUE
                )
            }
        }
        curriculum.forEach { (key, course) ->
            if (key in pending || !prerequisitesPassed(course, passed)) return@forEach
            val previous = counted[key]
            val gain = if (previous != null) retakeGain(course.code, course.credits) else 0.0
            val unlocks = countUnlocked(key)
            val recommended = course.recommendedTrimester ?: Int.MAX_VALUE
            val candidate = when {
                previous?.grade == Grade.F && course.core ->
                    Candidate(Suggestion(course.code, course.title, course.credits, "Failed core course; prioritize earning credit.", gain), FAILED_CORE, unlocks, recommended)
                previous?.grade == Grade.F ->
                    Candidate(Suggestion(course.code, course.title, course.credits, "Failed elective; retake to earn credit, or ask your advisor about another elective.", gain), FAILED_OTHER, unlocks, recommended)
                previous != null && previous.grade != Grade.A && belowGoal && gain > GPA_EPSILON ->
                    Candidate(Suggestion(course.code, course.title, course.credits, "Retake: potential CGPA gain +${fmt(gain)} if graded A.", gain), IMPROVEMENT, unlocks, recommended)
                key in passed -> null
                unlocks > 0 -> Candidate(Suggestion(course.code, course.title, course.credits, "Passing this course would unlock $unlocks additional eligible course(s).", gain), UNLOCKS, unlocks, recommended)
                else -> Candidate(Suggestion(course.code, course.title, course.credits,
                    if (recommended == Int.MAX_VALUE) "Remaining course; prerequisites passed."
                    else "Recommended trimester $recommended; prerequisites passed.", gain), REMAINING, 0, recommended)
            }
            candidate?.let(candidates::add)
        }
        val ordered = candidates.sortedWith(compareBy<Candidate> { it.priority }
            .thenByDescending { if (it.priority == IMPROVEMENT) it.suggestion.possibleGain else 0.0 }
            .thenByDescending { if (it.priority == UNLOCKS) it.unlocks else 0 }
            .thenBy { it.trimester }
            .thenBy { codeKey(it.suggestion.code) })

        // At or above the 2.00 minimum, optional grade-improvement retakes may use only a third of the limit
        // before new courses are placed. They can still fill any credits that remain afterwards.
        val improvementLimit = if (belowMinimum) limit else limit * IMPROVEMENT_SHARE
        var total = 0.0
        var improvementCredits = 0.0
        val selected = mutableListOf<Suggestion>()
        val postponed = mutableListOf<Suggestion>()
        ordered.forEach {
            val credits = it.suggestion.credits
            val improvement = it.priority == IMPROVEMENT
            when {
                improvement && improvementCredits + credits > improvementLimit + GPA_EPSILON -> postponed += it.suggestion
                total + credits <= limit + GPA_EPSILON -> {
                    total += credits
                    if (improvement) improvementCredits += credits
                    selected += it.suggestion
                }
            }
        }
        postponed.forEach {
            if (total + it.credits <= limit + GPA_EPSILON) {
                total += it.credits
                selected += it
            }
        }
        return SuggestionPlan(selected, limit, belowMinimum, total)
    }

    private const val IMPROVEMENT_SHARE = 1.0 / 3.0
}
