package com.pennywiseai.tracker.presentation.settings.websync

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** The finished note's file name breaks between its parts, and counts are grouped. */
class ReplaceNoteTextTest {
    @Test
    fun theBackupPathBreaksAtSlashesUnderscoresAndTheExtension() {
        val z = '\u200B'
        assertEquals(
            "Download/${z}Kharcha Paani/${z}Kharcha_${z}Paani_${z}Backup_${z}2026${z}.pennywisebackup",
            breakablePath("Download/Kharcha Paani/Kharcha_Paani_Backup_2026.pennywisebackup"),
        )
        assertEquals("a.b/${z}c", breakablePath("a.b/c")) // a dot before the last slash isn't an extension
        assertEquals("Download/Kharcha Paani/Kharcha_Paani_Backup_2026.pennywisebackup", breakablePath("Download/Kharcha Paani/Kharcha_Paani_Backup_2026.pennywisebackup").replace("$z", ""))
    }

    @Test
    fun countsAreGrouped() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("1,240", count(1240))
            assertEquals("7", count(7))
        } finally {
            Locale.setDefault(before)
        }
    }
}
