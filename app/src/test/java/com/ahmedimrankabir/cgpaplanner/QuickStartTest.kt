package com.ahmedimrankabir.cgpaplanner

import org.junit.Assert.*
import org.junit.Test

class QuickStartTest {
    private val epsilon = 1e-9
    private fun attempt(code: String, credits: Double, grade: Grade, earlier: Grade? = null) =
        CourseAttempt(code = code, title = "", credits = credits, grade = grade, earlierGrade = earlier)
    private fun started(cgpa: Double, gpaCredits: Double, earned: Double, vararg attempts: CourseAttempt) =
        PlannerData(startingPoint = StartingPoint(cgpa, gpaCredits, earned),
            trimesters = if (attempts.isEmpty()) emptyList() else listOf(Trimester(name = "Fall 2026", attempts = attempts.toList())))

    @Test fun quickStartAloneGivesCgpaAndTarget() {
        val data = started(3.2, 60.0, 60.0)
        assertEquals(3.2, AcademicEngine.cgpa(data).gpa!!, epsilon)
        assertEquals(60.0, AcademicEngine.cgpa(data).earnedCredits, epsilon)
        assertEquals(3.5, AcademicEngine.target(data, 3.35, 60.0).requiredAverage, epsilon)
    }

    @Test fun newCoursesAddToQuickStart() {
        val summary = AcademicEngine.cgpa(started(3.0, 60.0, 57.0, attempt("NEW", 3.0, Grade.A)))
        assertEquals((180.0 + 12.0) / 63.0, summary.gpa!!, epsilon)
        assertEquals(60.0, summary.earnedCredits, epsilon)
    }

    @Test fun retakeOfQuickStartCourseReplacesOldGrade() {
        val passedBefore = AcademicEngine.cgpa(started(3.0, 60.0, 60.0, attempt("OLD", 3.0, Grade.A, Grade.C)))
        assertEquals((180.0 - 6.0 + 12.0) / 60.0, passedBefore.gpa!!, epsilon)
        assertEquals(60.0, passedBefore.gpaCredits, epsilon)
        assertEquals(60.0, passedBefore.earnedCredits, epsilon)
        val failedBefore = AcademicEngine.cgpa(started(2.85, 60.0, 57.0, attempt("OLD", 3.0, Grade.B, Grade.F)))
        assertEquals((171.0 + 9.0) / 60.0, failedBefore.gpa!!, epsilon)
        assertEquals(60.0, failedBefore.earnedCredits, epsilon)
    }

    @Test fun worseRetakeFollowsPolicy() {
        val best = started(3.0, 60.0, 60.0, attempt("OLD", 3.0, Grade.D, Grade.B))
        assertEquals(3.0, AcademicEngine.cgpa(best).gpa!!, epsilon)
        val latest = best.copy(settings = PlannerSettings(RetakePolicy.LATEST))
        assertEquals((180.0 - 9.0 + 3.0) / 60.0, AcademicEngine.cgpa(latest).gpa!!, epsilon)
    }

    @Test fun repeatedRetakesUseTheOldGradeOnce() {
        val data = started(3.0, 60.0, 60.0).copy(trimesters = listOf(
            Trimester(name = "T1", attempts = listOf(attempt("OLD", 3.0, Grade.C, Grade.D))),
            Trimester(name = "T2", attempts = listOf(attempt("OLD", 3.0, Grade.A, Grade.D)))))
        assertEquals((180.0 - 3.0 + 12.0) / 60.0, AcademicEngine.cgpa(data).gpa!!, epsilon)
        assertEquals(60.0, AcademicEngine.cgpa(data).gpaCredits, epsilon)
    }

    @Test fun roundedInputNeverPushesCgpaOutOfRange() {
        val data = started(3.99, 3.0, 3.0, attempt("OLD", 3.0, Grade.A, Grade.A))
        assertEquals(4.0, AcademicEngine.cgpa(data).gpa!!, epsilon)
        assertThrows(IllegalArgumentException::class.java) { Validation.data(started(3.0, 3.0, 3.0, attempt("OLD", 6.0, Grade.A, Grade.C))) }
        assertThrows(IllegalArgumentException::class.java) { Validation.data(started(4.1, 3.0, 3.0)) }
        assertThrows(IllegalArgumentException::class.java) { Validation.data(started(3.0, 3.0, 6.0)) }
        assertThrows(IllegalArgumentException::class.java) { Validation.data(started(3.0, 0.0, 0.0)) }
    }

    @Test fun removingQuickStartIgnoresOldGrades() {
        val data = started(3.0, 60.0, 60.0, attempt("OLD", 3.0, Grade.B, Grade.F)).copy(startingPoint = null)
        assertEquals(3.0, AcademicEngine.cgpa(data).gpa!!, epsilon)
        assertEquals(3.0, AcademicEngine.cgpa(data).gpaCredits, epsilon)
    }

    @Test fun tickedCoursesUnlockOthersAndAreNotSuggested() {
        val curriculum = listOf(CurriculumCourse("CSE 1", "One", 3.0), CurriculumCourse("CSE2", "Two", 3.0, listOf("CSE1")))
        val data = started(3.5, 30.0, 30.0).copy(curriculum = curriculum)
        assertEquals(listOf("CSE 1"), AcademicEngine.suggestions(data).suggestions.map { it.code })
        val ticked = data.copy(startingPoint = data.startingPoint!!.copy(passedCodes = listOf("cse1")))
        assertEquals(listOf("CSE2"), AcademicEngine.suggestions(ticked).suggestions.map { it.code })
    }

    @Test fun currentCoursesAreNotSuggestedButWithdrawnOnesAre() {
        val data = PlannerData(curriculum = listOf(CurriculumCourse("NOW", "Now", 3.0), CurriculumCourse("LEFT", "Left", 3.0)),
            trimesters = listOf(Trimester(name = "T1", attempts = listOf(attempt("NOW", 3.0, Grade.IP), attempt("LEFT", 3.0, Grade.W)))))
        assertEquals(listOf("LEFT"), AcademicEngine.suggestions(data).suggestions.map { it.code })
        assertNull(AcademicEngine.cgpa(data).gpa)
        assertEquals(listOf("NOW"), AcademicEngine.withStatus(data, Grade.IP).map { it.code })
        assertEquals(0, AcademicEngine.finishedTrimesters(data))
    }

    @Test fun retakePlanFindsSmallestSetThatReachesTarget() {
        val data = PlannerData(trimesters = listOf(Trimester(name = "T1", attempts = listOf(
            attempt("LOW", 3.0, Grade.D), attempt("MID", 3.0, Grade.C), attempt("TOP", 3.0, Grade.A), attempt("GOOD", 3.0, Grade.B)))))
        assertEquals(2.5, AcademicEngine.cgpa(data).gpa!!, epsilon)
        val plan = AcademicEngine.retakePlan(data, 3.75)
        assertEquals(listOf("LOW", "MID", "GOOD"), plan.options.map { it.code })
        assertEquals(2, plan.needed)
        assertEquals(3.75, plan.cgpaWithNeeded, epsilon)
        val whatIf = AcademicEngine.simulate(data, listOf(attempt("LOW", 3.0, Grade.A), attempt("MID", 3.0, Grade.A)))
        assertEquals(whatIf.gpa!!, plan.cgpaWithNeeded, epsilon)
    }

    @Test fun retakePlanSaysWhenRetakesAreNotEnough() {
        val plan = AcademicEngine.retakePlan(started(2.5, 30.0, 30.0, attempt("ONE", 3.0, Grade.C)), 3.9)
        assertNull(plan.needed)
        assertEquals((75.0 + 12.0) / 33.0, plan.cgpaWithNeeded, epsilon)
    }

    @Test fun trimesterNamesFollowTheUiuOrder() {
        fun next(last: String?, start: Boolean = false, year: Int = 2026, month: Int = 12) =
            TermNames.next(listOfNotNull(last?.let { Trimester(name = it) }), start, year, month)
        assertEquals("Summer 2026", next("Spring 2026"))
        assertEquals("Fall 2026", next("summer 2026"))
        assertEquals("Spring 2027", next("Fall 2026"))
        assertEquals("", next("My term"))
        assertEquals("", next(null))
        assertEquals("Fall 2026", next(null, true))
        assertEquals("Fall 2026", next(null, true, 2027, 1))
    }

    @Test fun olderBackupsStillOpenAndNewFieldsAreKept() {
        val old = """{"schemaVersion":1,"profile":{"name":"A","studentId":"","program":"","requiredCredits":0.0,"targetCgpa":3.0},
            "settings":{"retakePolicy":"BEST","creditLimit":15.0},"trimesters":[{"id":"t","name":"T1","attempts":[
            {"id":"a","code":"X","title":"X","credits":3.0,"grade":"A","marks":null}]}],"curriculum":[]}"""
        assertEquals(4.0, AcademicEngine.cgpa(PlannerJson.decode(old.toByteArray())).gpa!!, epsilon)
        val data = started(3.1, 45.0, 42.0, attempt("OLD", 3.0, Grade.B, Grade.F), attempt("NOW", 3.0, Grade.IP))
        assertEquals(data, PlannerJson.decode(PlannerJson.encode(data)))
    }
}
