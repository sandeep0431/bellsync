package io.github.bellsync.app.domain.ocr

import io.github.bellsync.app.platform.ocr.OcrQualityAnalyzer
import io.github.bellsync.app.platform.ocr.OcrQualityIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrUpgradeDatasetTest {

    private data class ExpectedEntry(
        val dayOfWeek: Int,
        val startMinutes: Int,
        val endMinutes: Int,
        val subjectKeyword: String
    )

    private data class ScenarioCase(
        val name: String,
        val elements: List<OcrTextElement>,
        val expected: List<ExpectedEntry>,
        val knownSubjects: List<String> = emptyList()
    )

    @Test
    fun qualityAnalyzerDetectsLowResBlurContrastBrightnessAndOrientation() {
        // 1. Low resolution + low contrast + dark image
        val darkFlat = IntArray(100 * 100) { 30 }
        val reportDark = OcrQualityAnalyzer.analyzeLumaGrid(
            luma = darkFlat,
            width = 100,
            height = 100,
            originalWidth = 400,
            originalHeight = 300,
            rotationDegrees = 90
        )
        assertTrue(OcrQualityIssue.LOW_RESOLUTION in reportDark.issues)
        assertTrue(OcrQualityIssue.LOW_CONTRAST in reportDark.issues)
        assertTrue(OcrQualityIssue.EXTREME_BRIGHTNESS in reportDark.issues)
        assertTrue(OcrQualityIssue.INCORRECT_ORIENTATION in reportDark.issues)
        assertTrue(OcrQualityIssue.EXCESSIVE_BLUR in reportDark.issues)

        // 2. Sharp high-contrast checkerboard should NOT flag blur, contrast, or brightness
        val sharp = IntArray(120 * 120) { idx ->
            val x = idx % 120
            val y = idx / 120
            if (((x / 4) + (y / 4)) % 2 == 0) 240 else 20
        }
        val reportSharp = OcrQualityAnalyzer.analyzeLumaGrid(
            luma = sharp,
            width = 120,
            height = 120,
            originalWidth = 1200,
            originalHeight = 900,
            rotationDegrees = 0
        )
        assertFalse(OcrQualityIssue.LOW_RESOLUTION in reportSharp.issues)
        assertFalse(OcrQualityIssue.LOW_CONTRAST in reportSharp.issues)
        assertFalse(OcrQualityIssue.EXTREME_BRIGHTNESS in reportSharp.issues)
        assertFalse(OcrQualityIssue.EXCESSIVE_BLUR in reportSharp.issues)
    }

    @Test
    fun subjectCorrectionNormalizesAndNeverSilentlyOverwritesUncertainMatches() {
        val known = listOf("Operating Systems", "Data Structures", "Computer Networks")

        // OCR digit confusion fixed deterministically
        val fixed = SubjectCorrectionEngine.normalizeAndCorrect("0perating Systems", known)
        assertEquals("Operating Systems", fixed.correctedName)
        assertFalse(fixed.isUncertain)

        // Course code preserved
        val code = SubjectCorrectionEngine.normalizeAndCorrect("cs101 algorithms", emptyList())
        assertEquals("CS101 Algorithms", code.correctedName)

        // Medium similarity -> flags suggestion without silently overwriting
        val uncertain = SubjectCorrectionEngine.normalizeAndCorrect("Operatng Systms", known)
        assertTrue(uncertain.isUncertain)
        assertEquals("Operating Systems", uncertain.suggestedMatch)
        assertFalse(uncertain.correctedName == "Operating Systems")
    }

    @Test
    fun reconcilerSurfacesConflictsWithoutSilentlyDiscarding() {
        val a = ParsedOcrClassDraft("a", "Physics", 1, 9 * 60, 10 * 60)
        val b = ParsedOcrClassDraft("b", "Chemistry", 1, 9 * 60, 10 * 60)
        val reconciled = OcrResultReconciler.reconcile(listOf(a), listOf(b))

        assertEquals(2, reconciled.size)
        assertTrue(reconciled.all { it.isConflict && it.needsReview })
    }

    @Test
    fun benchmarkAllTenTimetableScenariosAndMeasureComponentAccuracy() {
        val scenarios = listOf(
            // 1. Clean printed timetable
            ScenarioCase(
                name = "1_clean_printed",
                elements = listOf(
                    OcrTextElement("Monday", OcrBoundingBox(150, 20, 280, 55)),
                    OcrTextElement("Tuesday", OcrBoundingBox(310, 20, 440, 55)),
                    OcrTextElement("09:00 - 10:00", OcrBoundingBox(10, 80, 120, 120)),
                    OcrTextElement("10:00 - 11:00", OcrBoundingBox(10, 140, 120, 180)),
                    OcrTextElement("Mathematics Room 101", OcrBoundingBox(155, 82, 275, 118)),
                    OcrTextElement("Physics Lab 2", OcrBoundingBox(315, 142, 435, 178))
                ),
                expected = listOf(
                    ExpectedEntry(1, 9 * 60, 10 * 60, "Mathematics"),
                    ExpectedEntry(2, 10 * 60, 11 * 60, "Physics")
                )
            ),
            // 2. Screenshot timetable (multi-line cell text)
            ScenarioCase(
                name = "2_screenshot_multiline",
                elements = listOf(
                    OcrTextElement("Mon", OcrBoundingBox(150, 20, 250, 50)),
                    OcrTextElement("Wed", OcrBoundingBox(280, 20, 380, 50)),
                    OcrTextElement("11:00 - 12:00", OcrBoundingBox(10, 80, 120, 140)),
                    OcrTextElement("Data Structures", OcrBoundingBox(155, 84, 245, 108)),
                    OcrTextElement("Room 302", OcrBoundingBox(160, 112, 240, 134)),
                    OcrTextElement("DBMS", OcrBoundingBox(285, 88, 375, 125))
                ),
                expected = listOf(
                    ExpectedEntry(1, 11 * 60, 12 * 60, "Data Structures"),
                    ExpectedEntry(3, 11 * 60, 12 * 60, "DBMS")
                )
            ),
            // 3. Tilted photograph (slight vertical/horizontal drift)
            ScenarioCase(
                name = "3_tilted_photo",
                elements = listOf(
                    OcrTextElement("Tue", OcrBoundingBox(160, 24, 260, 58)),
                    OcrTextElement("Thu", OcrBoundingBox(290, 32, 390, 66)),
                    OcrTextElement("09:00 - 10:00", OcrBoundingBox(12, 84, 122, 124)),
                    OcrTextElement("Operating Systems", OcrBoundingBox(164, 92, 264, 126)),
                    OcrTextElement("Algorithms", OcrBoundingBox(294, 98, 392, 132))
                ),
                expected = listOf(
                    ExpectedEntry(2, 9 * 60, 10 * 60, "Operating Systems"),
                    ExpectedEntry(4, 9 * 60, 10 * 60, "Algorithms")
                )
            ),
            // 4. Colored / days-as-rows timetable
            ScenarioCase(
                name = "4_colored_days_rows",
                elements = listOf(
                    OcrTextElement("09:00 - 10:00", OcrBoundingBox(140, 20, 260, 55)),
                    OcrTextElement("10:00 - 11:00", OcrBoundingBox(280, 20, 400, 55)),
                    OcrTextElement("Monday", OcrBoundingBox(10, 80, 110, 120)),
                    OcrTextElement("Friday", OcrBoundingBox(10, 140, 110, 180)),
                    OcrTextElement("Linear Algebra", OcrBoundingBox(145, 85, 255, 118)),
                    OcrTextElement("Ethics", OcrBoundingBox(285, 145, 395, 178))
                ),
                expected = listOf(
                    ExpectedEntry(1, 9 * 60, 10 * 60, "Linear Algebra"),
                    ExpectedEntry(5, 10 * 60, 11 * 60, "Ethics")
                )
            ),
            // 5. Irregular grid (wide column + tall row)
            ScenarioCase(
                name = "5_irregular_grid",
                elements = listOf(
                    OcrTextElement("Mon", OcrBoundingBox(140, 20, 210, 50)),
                    OcrTextElement("Tue", OcrBoundingBox(260, 20, 440, 50)),
                    OcrTextElement("08:00 - 09:00", OcrBoundingBox(10, 75, 115, 105)),
                    OcrTextElement("09:00 - 11:00", OcrBoundingBox(10, 130, 115, 220)),
                    OcrTextElement("Calculus", OcrBoundingBox(142, 78, 208, 102)),
                    OcrTextElement("Workshop", OcrBoundingBox(280, 155, 420, 195))
                ),
                expected = listOf(
                    ExpectedEntry(1, 8 * 60, 9 * 60, "Calculus"),
                    ExpectedEntry(2, 9 * 60, 11 * 60, "Workshop")
                )
            ),
            // 6. Merged lab period spanning two consecutive time rows
            ScenarioCase(
                name = "6_merged_lab_period",
                elements = listOf(
                    OcrTextElement("Wednesday", OcrBoundingBox(150, 20, 300, 55)),
                    OcrTextElement("Thursday", OcrBoundingBox(330, 20, 460, 55)),
                    OcrTextElement("14:00 - 15:00", OcrBoundingBox(10, 80, 120, 125)),
                    OcrTextElement("15:00 - 16:00", OcrBoundingBox(10, 140, 120, 185)),
                    OcrTextElement("Chemistry Lab", OcrBoundingBox(160, 85, 290, 180))
                ),
                expected = listOf(
                    ExpectedEntry(3, 14 * 60, 16 * 60, "Chemistry Lab")
                )
            ),
            // 7. Missing borders (whitespace-aligned)
            ScenarioCase(
                name = "7_missing_borders",
                elements = listOf(
                    OcrTextElement("Fri", OcrBoundingBox(160, 20, 240, 50)),
                    OcrTextElement("Sat", OcrBoundingBox(300, 20, 380, 50)),
                    OcrTextElement("10:00 - 11:00", OcrBoundingBox(10, 80, 120, 115)),
                    OcrTextElement("Economics", OcrBoundingBox(165, 82, 238, 112)),
                    OcrTextElement("Seminar", OcrBoundingBox(305, 82, 375, 112))
                ),
                expected = listOf(
                    ExpectedEntry(5, 10 * 60, 11 * 60, "Economics"),
                    ExpectedEntry(6, 10 * 60, 11 * 60, "Seminar")
                )
            ),
            // 8. Low-res / noisy text line fallback
            ScenarioCase(
                name = "8_low_res_line_fallback",
                elements = listOf(
                    OcrTextElement("Tuesday", null),
                    OcrTextElement("1:00 - 2:00 PM Computer Networks Room 204", null)
                ),
                expected = listOf(
                    ExpectedEntry(2, 13 * 60, 14 * 60, "Computer Networks")
                )
            ),
            // 9. Handwritten-style noisy OCR characters + user dictionary
            ScenarioCase(
                name = "9_handwritten_noisy_ocr",
                elements = listOf(
                    OcrTextElement("Monday", null),
                    OcrTextElement("09:00 - 10:00 0perating Systems", null),
                    OcrTextElement("10:00 - 11:00 Phys1cs", null)
                ),
                expected = listOf(
                    ExpectedEntry(1, 9 * 60, 10 * 60, "Operating Systems"),
                    ExpectedEntry(1, 10 * 60, 11 * 60, "Physics")
                ),
                knownSubjects = listOf("Operating Systems", "Physics")
            ),
            // 10. Different time formats (12h, 24h, dotted, 'to')
            ScenarioCase(
                name = "10_varied_time_formats",
                elements = listOf(
                    OcrTextElement("Thursday", null),
                    OcrTextElement("9.30 - 10.30 AM Biology", null),
                    OcrTextElement("13:00 to 14:00 History", null)
                ),
                expected = listOf(
                    ExpectedEntry(4, 9 * 60 + 30, 10 * 60 + 30, "Biology"),
                    ExpectedEntry(4, 13 * 60, 14 * 60, "History")
                )
            )
        )

        var totalExpected = 0
        var subjectHits = 0
        var dayHits = 0
        var timeHits = 0
        var cellHits = 0

        for (scenario in scenarios) {
            val result = TimetableOcrParser.parse(scenario.elements, scenario.knownSubjects)
            for (exp in scenario.expected) {
                totalExpected++
                val bySubject = result.drafts.firstOrNull {
                    it.subjectName.contains(exp.subjectKeyword, ignoreCase = true)
                }
                if (bySubject != null) subjectHits++
                if (result.drafts.any { it.dayOfWeek == exp.dayOfWeek && it.subjectName.contains(exp.subjectKeyword, ignoreCase = true) }) {
                    dayHits++
                }
                if (result.drafts.any { it.startMinutesOfDay == exp.startMinutes && it.endMinutesOfDay == exp.endMinutes }) {
                    timeHits++
                }
                if (result.drafts.any {
                        it.dayOfWeek == exp.dayOfWeek &&
                            it.startMinutesOfDay == exp.startMinutes &&
                            it.endMinutesOfDay == exp.endMinutes &&
                            it.subjectName.contains(exp.subjectKeyword, ignoreCase = true)
                    }
                ) {
                    cellHits++
                }
            }
        }

        println("OCR_METRICS total=$totalExpected subject=$subjectHits day=$dayHits time=$timeHits cell=$cellHits")
        assertTrue("Subject recognition accuracy below threshold", subjectHits == totalExpected)
        assertTrue("Day assignment accuracy below threshold", dayHits == totalExpected)
        assertTrue("Time extraction accuracy below threshold", timeHits == totalExpected)
        assertTrue("Cell mapping accuracy below threshold", cellHits == totalExpected)
    }
}
