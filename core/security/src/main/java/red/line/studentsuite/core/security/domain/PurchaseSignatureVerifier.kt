package red.line.studentsuite.core.security.domain

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Verifies the RSA signature Cafe Bazaar attaches to every purchase (SHA1withRSA). */
object PurchaseSignatureVerifier {

  fun verify(rsaPublicKeyBase64: String, signedData: String, signatureBase64: String?): Boolean {
    if (signedData.isEmpty() || signatureBase64.isNullOrBlank()) return false
    return try {
      val decoder = Base64.getMimeDecoder()
      val publicKey = KeyFactory.getInstance("RSA")
        .generatePublic(X509EncodedKeySpec(decoder.decode(rsaPublicKeyBase64)))
      val verifier = Signature.getInstance("SHA1withRSA")
      verifier.initVerify(publicKey)
      verifier.update(signedData.toByteArray(Charsets.UTF_8))
      verifier.verify(decoder.decode(signatureBase64))
    } catch (_: Exception) {
      false
    }
  }
}
