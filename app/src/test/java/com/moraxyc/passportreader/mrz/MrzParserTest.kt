package com.moraxyc.passportreader.mrz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class MrzParserTest {
    private val refDate = LocalDate.of(2026, 6, 15)

    @Test fun parsesStandardIcaoTd3Sample() {
        val text = """
            P<UTOERIKSSON<<ANNA<MARIA<<<<<<<<<<<<<<<<<<<
            L898902C36UTO7408122F1204159ZE184226B<<<<<10
        """.trimIndent()

        val result = MrzParser.parseTd3(text, refDate)
        assertEquals(
            MrzAccessKey(
                documentNumber = "L898902C3",
                dateOfBirth = LocalDate.of(1974, 8, 12),
                dateOfExpiry = LocalDate.of(2012, 4, 15),
            ),
            result,
        )
    }

    @Test fun parsesMultiCountrySamples() {
        data class Sample(
            val line1: String,
            val docRaw: String,
            val nationality: String,
            val dob: String,
            val sex: Char,
            val doe: String,
            val optional: String,
            val optionalCheckOverride: Char?,
            val expectedDoc: String,
            val expectedBirth: LocalDate,
            val expectedExpiry: LocalDate,
        )

        val samples = listOf(
            // China (ordinary e-passport E-series)
            Sample(
                line1 = "P<CHNZHANG<<SAN<<<<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "E12345678",
                nationality = "CHN",
                dob = "950120",
                sex = 'M',
                doe = "340119",
                optional = "<<<<<<<<<<<<<<",
                optionalCheckOverride = '<',
                expectedDoc = "E12345678",
                expectedBirth = LocalDate.of(1995, 1, 20),
                expectedExpiry = LocalDate.of(2034, 1, 19),
            ),
            // China (EA-series with optional personal number)
            Sample(
                line1 = "POCHNLI<<SI<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "EA9876543",
                nationality = "CHN",
                dob = "021108",
                sex = 'F',
                doe = "351107",
                optional = "11010120021108",
                optionalCheckOverride = null,
                expectedDoc = "EA9876543",
                expectedBirth = LocalDate.of(2002, 11, 8),
                expectedExpiry = LocalDate.of(2035, 11, 7),
            ),
            // Germany (single-letter ICAO state code D<<, alphanumeric doc number)
            Sample(
                line1 = "P<D<<MUSTERMANN<<ERIKA<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "C01X00T47",
                nationality = "D<<",
                dob = "640812",
                sex = 'F',
                doe = "270228",
                optional = "<<<<<<<<<<<<<<",
                optionalCheckOverride = '0',
                expectedDoc = "C01X00T47",
                expectedBirth = LocalDate.of(1964, 8, 12),
                expectedExpiry = LocalDate.of(2027, 2, 28),
            ),
            // United States (next-gen A-prefix + 8 digits, non-empty optional data)
            Sample(
                line1 = "P<USADOE<<JANE<MARIE<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "A12345678",
                nationality = "USA",
                dob = "880704",
                sex = 'F',
                doe = "330703",
                optional = "510000123<<<<<",
                optionalCheckOverride = null,
                expectedDoc = "A12345678",
                expectedBirth = LocalDate.of(1988, 7, 4),
                expectedExpiry = LocalDate.of(2033, 7, 3),
            ),
            // Japan (2 letters + 7 digits)
            Sample(
                line1 = "P<JPNYAMADA<<TARO<<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "TR1234567",
                nationality = "JPN",
                dob = "910315",
                sex = 'M',
                doe = "310314",
                optional = "<<<<<<<<<<<<<<",
                optionalCheckOverride = '<',
                expectedDoc = "TR1234567",
                expectedBirth = LocalDate.of(1991, 3, 15),
                expectedExpiry = LocalDate.of(2031, 3, 14),
            ),
            // United Kingdom (9 numeric digits)
            Sample(
                line1 = "P<GBRSMITH<<OLIVER<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "533401372",
                nationality = "GBR",
                dob = "830921",
                sex = 'M',
                doe = "300920",
                optional = "<<<<<<<<<<<<<<",
                optionalCheckOverride = '0',
                expectedDoc = "533401372",
                expectedBirth = LocalDate.of(1983, 9, 21),
                expectedExpiry = LocalDate.of(2030, 9, 20),
            ),
            // Singapore (K-series + NRIC in optional field)
            Sample(
                line1 = "P<SGPTAN<<WEI<MING<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "K1234567A",
                nationality = "SGP",
                dob = "970630",
                sex = 'M',
                doe = "320629",
                optional = "S9712345A<<<<<",
                optionalCheckOverride = null,
                expectedDoc = "K1234567A",
                expectedBirth = LocalDate.of(1997, 6, 30),
                expectedExpiry = LocalDate.of(2032, 6, 29),
            ),
            // South Korea (M-series + resident reg prefix)
            Sample(
                line1 = "P<KORKIM<<MIN<JUN<<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "M123A4567",
                nationality = "KOR",
                dob = "990418",
                sex = 'M',
                doe = "340417",
                optional = "1234567<<<<<<<",
                optionalCheckOverride = null,
                expectedDoc = "M123A4567",
                expectedBirth = LocalDate.of(1999, 4, 18),
                expectedExpiry = LocalDate.of(2034, 4, 17),
            ),
            // Canada (8-character passport number with trailing <, unspecified sex <)
            Sample(
                line1 = "P<CANTREMBLAY<<ALEX<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "GA123456<",
                nationality = "CAN",
                dob = "931201",
                sex = '<',
                doe = "331130",
                optional = "<<<<<<<<<<<<<<",
                optionalCheckOverride = '<',
                expectedDoc = "GA123456",
                expectedBirth = LocalDate.of(1993, 12, 1),
                expectedExpiry = LocalDate.of(2033, 11, 30),
            ),
            // Australia (8-character PA-series with trailing <)
            Sample(
                line1 = "P<AUSWILSON<<CHLOE<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "PA482910<",
                nationality = "AUS",
                dob = "860224",
                sex = 'F',
                doe = "310223",
                optional = "<<<<<<<<<<<<<<",
                optionalCheckOverride = '0',
                expectedDoc = "PA482910",
                expectedBirth = LocalDate.of(1986, 2, 24),
                expectedExpiry = LocalDate.of(2031, 2, 23),
            ),
            // France (2 digits + 2 letters + 5 digits)
            Sample(
                line1 = "P<FRAMARTIN<<LUCAS<<<<<<<<<<<<<<<<<<<<<<<<<<",
                docRaw = "21AB45678",
                nationality = "FRA",
                dob = "900511",
                sex = 'M',
                doe = "310510",
                optional = "<<<<<<<<<<<<<<",
                optionalCheckOverride = '0',
                expectedDoc = "21AB45678",
                expectedBirth = LocalDate.of(1990, 5, 11),
                expectedExpiry = LocalDate.of(2031, 5, 10),
            ),
        )

        for (sample in samples) {
            val line2 = buildTd3Line2(
                docRaw = sample.docRaw,
                nationality = sample.nationality,
                dob = sample.dob,
                sex = sample.sex,
                doe = sample.doe,
                optional = sample.optional,
                optionalCheckOverride = sample.optionalCheckOverride,
            )
            val result = MrzParser.parseTd3("${sample.line1}\n$line2", refDate)
            assertEquals(
                sample.nationality,
                MrzAccessKey(
                    documentNumber = sample.expectedDoc,
                    dateOfBirth = sample.expectedBirth,
                    dateOfExpiry = sample.expectedExpiry,
                ),
                result,
            )
        }
    }

    @Test fun parsesExtendedDocumentNumberOverNineCharacters() {
        val fullDoc = "123456789AB"
        val docHead = fullDoc.substring(0, 9)
        val docTail = fullDoc.substring(9)
        val fullDocCheck = MrzParser.checkDigit(fullDoc)
        val optional = (docTail + fullDocCheck).padEnd(14, '<')
        val optionalCheck = MrzParser.checkDigit(optional)
        val dob = "850615"
        val dobCheck = MrzParser.checkDigit(dob)
        val doe = "300614"
        val doeCheck = MrzParser.checkDigit(doe)
        val composite = MrzParser.checkDigit(
            docHead + '<' + dob + dobCheck + doe + doeCheck + optional + optionalCheck,
        )
        val line2 = docHead + '<' + "NLD" + dob + dobCheck + 'M' + doe + doeCheck + optional + optionalCheck + composite

        val result = MrzParser.parseTd3(line2, refDate)
        assertEquals(
            MrzAccessKey(
                documentNumber = fullDoc,
                dateOfBirth = LocalDate.of(1985, 6, 15),
                dateOfExpiry = LocalDate.of(2030, 6, 14),
            ),
            result,
        )
    }

    @Test fun repairsDigitConfusionsAndSingleDocumentConfusionVerifiedByCheckDigits() {
        val clean = buildTd3Line2("E10345678", "CHN", "980510", 'F', "320815", "<<<<<<<<<<<<<<", '<')
        val noisy = clean
            .replaceFirst("E10345678", "E1O345678")
            .replace("980510", "9BOS1O")
            .replace("320815", "32OBIS")
            .chunked(11)
            .joinToString(" ")

        val result = MrzParser.parseTd3("NOISE HEADER\n$noisy\nTRAILING", refDate)
        assertEquals(
            MrzAccessKey(
                documentNumber = "E10345678",
                dateOfBirth = LocalDate.of(1998, 5, 10),
                dateOfExpiry = LocalDate.of(2032, 8, 15),
            ),
            result,
        )
    }

    @Test fun extractsValid44CharWindowFromBorderNoise() {
        val clean = buildTd3Line2("E12345678", "CHN", "950120", 'M', "340119", "<<<<<<<<<<<<<<", '<')
        val result = MrzParser.parseTd3("I|$clean<<", refDate)
        assertEquals("E12345678", result?.documentNumber)
    }

    @Test fun rejectsInvalidCheckDigit() {
        val clean = buildTd3Line2("E12345678", "CHN", "950120", 'M', "340119", "<<<<<<<<<<<<<<", '<')
        val brokenDobCheck = clean.substring(0, 19) + ((clean[19].digitToInt() + 1) % 10) + clean.substring(20)
        assertNull(MrzParser.parseTd3(brokenDobCheck, refDate))
    }

    @Test fun rejectsAmbiguousDoubleConfusionInDocumentNumber() {
        // Indices 1 and 4 share check weight 3; swapping either O->0 yields the same check digit.
        val validWithOneO = buildTd3Line2("EO1203456", "CHN", "950120", 'M', "340119", "<<<<<<<<<<<<<<", '<')
        val corrupted = "EO12O3456" + validWithOneO.substring(9)
        assertNull(MrzParser.parseTd3(corrupted, refDate))
    }

    @Test fun resolvesLeapYearBirthDateAcrossCenturies() {
        val line2 = buildTd3Line2("E99887766", "CHN", "000229", 'M', "300228", "<<<<<<<<<<<<<<", '<')
        val result = MrzParser.parseTd3(line2, refDate)
        assertEquals(LocalDate.of(2000, 2, 29), result?.dateOfBirth)
    }

    @Test fun rejectsExpiryBeforeBirth() {
        val line2 = buildTd3Line2("E12345678", "CHN", "200510", 'M', "190510", "<<<<<<<<<<<<<<", '<')
        assertNull(MrzParser.parseTd3(line2, refDate))
    }

    @Test fun repairsEmptyOptionalFillerLookalikesAndCollapsedRunsVerifiedByCompositeCheck() {
        val clean = buildTd3Line2("E12345678", "CHN", "950120", 'M', "340119", "<<<<<<<<<<<<<<", '<')
        val composite = clean.last()
        // Lookalike characters inside [28..42] including pos 42 ('K' instead of '<').
        val noisyFiller = clean.substring(0, 28) + "<<<<K<C<<S<<<<K" + composite
        assertEquals("E12345678", MrzParser.parseTd3(noisyFiller, refDate)?.documentNumber)

        // Collapsed '<' run (42 chars total instead of 44) and expanded run (46 chars).
        val collapsed = clean.substring(0, 28) + "<<<<<<<<<<<<<" + composite
        val expanded = clean.substring(0, 28) + "<<<<<<<<<<<<<<<<<" + composite
        assertEquals("E12345678", MrzParser.parseTd3(collapsed, refDate)?.documentNumber)
        assertEquals("E12345678", MrzParser.parseTd3(expanded, refDate)?.documentNumber)

        // Wrong composite check digit must still be rejected.
        val badComposite = ((composite.digitToInt() + 1) % 10).digitToChar()
        assertNull(MrzParser.parseTd3(clean.substring(0, 28) + "<<<<<<<<<<<<<" + badComposite, refDate))
    }

    @Test fun assemblesHorizontallySplitLineFragments() {
        val clean = buildTd3Line2("E12345678", "CHN", "950120", 'M', "340119", "<<<<<<<<<<<<<<", '<')
        val assembled = MrzParser.assembleLines(
            listOf(
                MrzTextFragment(clean.substring(20), left = 300, top = 102, bottom = 132),
                MrzTextFragment("P<CHNZHANG<<SAN", left = 20, top = 50, bottom = 80),
                MrzTextFragment(clean.substring(0, 20), left = 20, top = 100, bottom = 130),
            ),
        )
        val result = MrzParser.parseTd3(assembled, refDate)
        assertEquals("E12345678", result?.documentNumber)
    }

    @Test fun consensusLocksNormalKeyInTwoFramesAndRequiresThreeForSuspiciousLetter() {
        val consensus = MrzConsensus(windowMs = 2_000L)
        val normal = MrzAccessKey("EA1234567", LocalDate.of(1995, 1, 20), LocalDate.of(2034, 1, 19))
        assertNull(consensus.record(normal, 100L))
        assertEquals(normal, consensus.record(normal, 160L))

        consensus.reset()
        val suspicious = MrzAccessKey("EA1234Z67", LocalDate.of(1995, 1, 20), LocalDate.of(2034, 1, 19))
        assertNull(consensus.record(suspicious, 100L))
        assertNull(consensus.record(suspicious, 160L))
        assertEquals(suspicious, consensus.record(suspicious, 220L))
    }

    private fun buildTd3Line2(
        docRaw: String,
        nationality: String,
        dob: String,
        sex: Char,
        doe: String,
        optional: String,
        optionalCheckOverride: Char? = null,
    ): String {
        val docPadded = docRaw.padEnd(9, '<')
        val docCheck = MrzParser.checkDigit(docPadded)
        val dobCheck = MrzParser.checkDigit(dob)
        val doeCheck = MrzParser.checkDigit(doe)
        val optCheck = optionalCheckOverride ?: MrzParser.checkDigit(optional)
        val compositeInput = docPadded + docCheck + dob + dobCheck + doe + doeCheck + optional + optCheck
        val compositeCheck = MrzParser.checkDigit(compositeInput)
        return docPadded + docCheck + nationality + dob + dobCheck + sex + doe + doeCheck + optional + optCheck + compositeCheck
    }
}
