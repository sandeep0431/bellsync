package io.github.bellsync.app.security

import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.timetable.TimetableCsvParser
import io.github.bellsync.app.platform.preset.TimetablePresetFetcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class SecurityHardeningTest {

    @Test
    fun presetUrlAllowlistBlocksUntrustedUrls() {
        assertTrue(
            TimetablePresetFetcher.isAllowedPresetUrl(
                "https://raw.githubusercontent.com/sandeep0431/classping/main/timetables/index.json"
            )
        )
        assertFalse(
            TimetablePresetFetcher.isAllowedPresetUrl(
                "http://raw.githubusercontent.com/sandeep0431/classping/main/timetables/index.json"
            )
        )
        assertFalse(
            TimetablePresetFetcher.isAllowedPresetUrl(
                "https://evil.example.com/sandeep0431/classping/main/timetables/index.json"
            )
        )
        assertFalse(
            TimetablePresetFetcher.isAllowedPresetUrl(
                "https://raw.githubusercontent.com/otheruser/otherrepo/main/timetables/index.json"
            )
        )
        assertFalse(
            TimetablePresetFetcher.isAllowedPresetUrl(
                "https://raw.githubusercontent.com/sandeep0431/classping/../../etc/passwd"
            )
        )
        assertFalse(
            TimetablePresetFetcher.isAllowedPresetUrl(
                "https://user:pass@raw.githubusercontent.com/sandeep0431/classping/main/timetables/index.json"
            )
        )
    }

    @Test(expected = IllegalStateException::class)
    fun boundedReaderRejectsOversizedPayload() {
        val data = ByteArray(1024) { 'a'.code.toByte() }
        TimetablePresetFetcher.readBoundedUtf8(ByteArrayInputStream(data), maxBytes = 512)
    }

    @Test
    fun csvExportNeutralizesFormulaInjection() {
        val malicious = listOf(
            TimetableClassItem(1L, 1L, "=CMD|' /C calc'!A0", 1, 540, 600, "+123", "@prof", -5, true, "-danger")
        )
        val csv = TimetableCsvParser.export(malicious)
        assertTrue(csv.contains("'=CMD"))
        assertTrue(csv.contains("'+123"))
        assertTrue(csv.contains("'@prof"))
        assertTrue(csv.contains("'-danger"))
    }
}
