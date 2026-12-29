package com.moraxyc.passportreader.chip

import org.jmrtd.lds.icao.COMFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ChipFilesTest {
    @Test fun listsRestrictedGroupsWithoutRequestingTheirContents() {
        val directory = COMFile("1.8", "4.0.0", intArrayOf(0x61, 0x75, 0x63, 0x76, 0x67, 0x6B, 0x6C, 0x6F))
        val listed = dataGroups(directory, null)
        assertEquals(listOf(1, 2, 3, 4, 7, 11, 12, 15), listed.toList())
        assertEquals(listOf(1, 2, 7, 11, 12, 15), listed.filterNot(::isRestricted))
    }

    @Test fun usesFullDatesOnlyWhenTheyMatchTheMrz() {
        val date = LocalDate.of(2000, 2, 29)
        assertEquals(date, resolveDate("000229", parseChipDate("20000229")))
        assertNull(parseChipDate("19000229"))
        assertNull(parseChipDate("2000<<<<"))
        assertNull(resolveDate("990228", date))
        assertNull(resolveDate("000229", null))
    }
}
