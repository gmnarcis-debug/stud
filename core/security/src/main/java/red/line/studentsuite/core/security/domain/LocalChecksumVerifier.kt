package red.line.studentsuite.core.security.domain

import java.security.MessageDigest

object LocalChecksumVerifier {
  fun sha256(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
  }
}
