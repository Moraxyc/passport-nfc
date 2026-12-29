package com.moraxyc.passportreader.trust

import android.util.Log
import org.jmrtd.lds.SODFile
import java.io.InputStream
import java.security.cert.X509Certificate

internal enum class Authentication { PASS, FAILED, UNKNOWN, UNSUPPORTED }

internal class PassiveAuthentication private constructor(
    val verification: Verification?,
    val crl: CrlResult,
) {
    val status = when (crl.status) {
        Revocation.NOT_REVOKED -> Authentication.PASS
        Revocation.UNKNOWN -> Authentication.UNKNOWN
        Revocation.NOT_CHECKED, Revocation.REVOKED -> Authentication.FAILED
    }

    companion object {
        fun evaluate(verification: Verification?, lookup: (X509Certificate) -> CrlResult): PassiveAuthentication {
            val crl = if (verification?.authenticated == true && verification.signer != null) {
                lookup(verification.signer)
            } else CrlResult(Revocation.NOT_CHECKED)
            return PassiveAuthentication(verification, crl)
        }
    }
}

internal class PassportVerifier(masterList: () -> InputStream) {
    private val trust by lazy { PassportTrust(masterList()) }
    private val revocationChecker = RevocationChecker()

    fun verify(sod: SODFile?, groups: Map<Int, ByteArray>): PassiveAuthentication {
        val verification = try {
            sod?.let { trust.verify(it, groups) }
        } catch (error: Exception) {
            Log.w("PassportVerifier", "Passive authentication failed", error)
            null
        }
        return PassiveAuthentication.evaluate(verification) { signer ->
            revocationChecker.check(signer, trust.issuers(signer))
        }
    }
}
