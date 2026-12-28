package com.tananaev.passportreader

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date

internal class TestIssuer {
    val name = X500Name("C=CN,CN=Test CSCA")
    val keys = KeyPairGenerator.getInstance("EC").generateKeyPair()
    val certificate = issue(keys.public, true)
    val signature get() = JcaContentSignerBuilder("SHA256withECDSA").build(keys.private)

    fun issue(key: java.security.PublicKey, ca: Boolean? = null): X509Certificate {
        val builder = JcaX509v3CertificateBuilder(
            name, if (ca == true) BigInteger.ONE else BigInteger.TEN,
            Date(0), Date(4102444800000L), if (ca == true) name else X500Name("C=CN,CN=DSC"), key,
        )
        if (ca != null) builder.addExtension(Extension.basicConstraints, true, BasicConstraints(ca))
        val usage = if (ca == true) KeyUsage.keyCertSign or KeyUsage.cRLSign else KeyUsage.digitalSignature
        builder.addExtension(Extension.keyUsage, true, KeyUsage(usage))
        return JcaX509CertificateConverter().getCertificate(builder.build(signature))
    }
}
