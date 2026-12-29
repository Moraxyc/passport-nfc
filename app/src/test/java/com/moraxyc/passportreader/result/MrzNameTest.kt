package com.moraxyc.passportreader.result

import org.jmrtd.lds.icao.MRZInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class MrzNameTest {
    @Test fun removesPassportPaddingAndKeepsNameBoundaries() {
        val mrz = MRZInfo(
            "P<UTOERIKSSON<<ANNA<MARIA<<<<<<<<<<<<<<<<<<<" +
                "L898902C36UTO7408122F1204159ZE184226B<<<<<10",
        )
        assertEquals("ANNA MARIA", formatMrzName(mrz.secondaryIdentifier))
        assertEquals("ERIKSSON", formatMrzName(mrz.primaryIdentifier))
        assertEquals("DE LA CRUZ", formatMrzName(" DE<LA  CRUZ<<< "))
        assertEquals("", formatMrzName("<<<<"))
    }
}
