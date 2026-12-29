package com.moraxyc.passportreader.mrz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MrzSessionTest {
    private val key = MrzAccessKey("EA1234567", LocalDate.of(1995, 1, 20), LocalDate.of(2034, 1, 19))
    private val results = mutableListOf<MrzAccessKey>()
    private var locking = false
    private val session = MrzSession({ locking = it }, { results.add(it) })

    @Test fun requiresThreeFramesForSuspiciousLetter() {
        val live = checkNotNull(session.live)
        val suspicious = key.copy(documentNumber = "EA1234Z67")
        session.frame(live, suspicious, 100)
        session.frame(live, suspicious, 160)
        assertTrue(results.isEmpty())
        session.frame(live, suspicious, 220)
        assertEquals(listOf(suspicious), results)
    }

    @Test fun expiredFramesDoNotCountTowardConfirmation() {
        val live = checkNotNull(session.live)
        session.frame(live, key, 100)
        session.frame(live, null, 2101)
        assertFalse(locking)
        session.frame(live, key, 2200)
        assertTrue(results.isEmpty())
    }

    @Test fun rotationDiscardsPendingAndLateFrames() {
        val previous = checkNotNull(session.live)
        session.frame(previous, key, 100)
        assertTrue(locking)
        session.resetOrientation()
        session.frame(previous, key, 160)
        assertFalse(locking)
        val current = checkNotNull(session.live)
        session.frame(current, key, 220)
        assertTrue(results.isEmpty())
        session.frame(current, key, 280)
        session.frame(current, key, 340)
        assertEquals(listOf(key), results)
        assertNull(session.beginPhoto())
    }

    @Test fun gallerySuspendsLiveFramesUntilManualCropCompletes() {
        val live = checkNotNull(session.live)
        session.frame(live, key, 100)
        val photo = checkNotNull(session.beginPhoto())
        session.frame(live, key, 160)
        session.resetOrientation()
        assertNull(session.live)
        assertEquals(MrzSession.PhotoOutcome.MISS, session.acceptPhoto(photo, null))
        val crop = checkNotNull(session.beginPhoto())
        assertEquals(MrzSession.PhotoOutcome.CONFIRMED, session.acceptPhoto(crop, key))
        assertEquals(MrzSession.PhotoOutcome.DISCARDED, session.acceptPhoto(crop, key))
        assertEquals(listOf(key), results)
    }

    @Test fun returningToCameraOrClosingDiscardsInFlightPhotos() {
        val first = checkNotNull(session.beginPhoto())
        session.resumeLive()
        assertEquals(MrzSession.PhotoOutcome.DISCARDED, session.acceptPhoto(first, key))
        val second = checkNotNull(session.beginPhoto())
        session.close()
        assertEquals(MrzSession.PhotoOutcome.DISCARDED, session.acceptPhoto(second, key))
        session.resumeLive()
        assertNull(session.live)
        assertTrue(results.isEmpty())
    }
}
