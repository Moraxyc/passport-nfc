package com.moraxyc.passportreader.scan

import com.moraxyc.passportreader.mrz.MrzAccessKey
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ScanKeyTest {
    @Test fun usesTwoDigitYearsAndPaddedMonthAndDayForChipAccess() {
        val key = MrzAccessKey("L898902C3", LocalDate.of(1974, 8, 2), LocalDate.of(2030, 1, 9))
        val bac = key.toBacKey()
        assertEquals(key.documentNumber, bac.documentNumber)
        assertEquals("740802", bac.dateOfBirth)
        assertEquals("300109", bac.dateOfExpiry)
    }
}
