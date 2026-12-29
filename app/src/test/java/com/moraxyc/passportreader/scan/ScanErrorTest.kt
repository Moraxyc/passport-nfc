package com.moraxyc.passportreader.scan

import net.sf.scuba.smartcards.CardServiceException
import org.jmrtd.AccessDeniedException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class ScanErrorTest {
    @Test fun classifiesAccessDeniedAndAuthStatusWords() {
        assertEquals(ScanError.AUTH_FAILED, classifyScanError(AccessDeniedException("Mutual auth failed", 0x6984)))
        assertEquals(ScanError.AUTH_FAILED, classifyScanError(RuntimeException(CardServiceException("Auth failed", 0x6300))))
        assertEquals(ScanError.AUTH_FAILED, classifyScanError(CardServiceException("Data invalid", 0x6984)))
    }

    @Test fun classifiesGenericErrorsAsReadFailed() {
        assertEquals(ScanError.READ_FAILED, classifyScanError(IOException("Timeout")))
        assertEquals(ScanError.READ_FAILED, classifyScanError(CardServiceException("File not found", 0x6A82)))
    }
}
