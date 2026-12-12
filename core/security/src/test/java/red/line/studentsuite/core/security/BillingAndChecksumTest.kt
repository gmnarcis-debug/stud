package red.line.studentsuite.core.security

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.security.data.LocalBillingGateway
import red.line.studentsuite.core.security.domain.BillingStoreProvider
import red.line.studentsuite.core.security.domain.LocalChecksumVerifier
import red.line.studentsuite.core.security.domain.SubscriptionTier
import red.line.studentsuite.core.security.domain.VipFeature

class BillingAndChecksumTest {
  @Test
  fun `billing gateway defaults to free tier and Cafe Bazaar provider`() = runTest {
    val gateway = LocalBillingGateway()
    val result = gateway.refreshEntitlements()
    assertTrue(result is AppResult.Success)
    val state = (result as AppResult.Success).data
    assertEquals(SubscriptionTier.FREE, state.tier)
    assertEquals(BillingStoreProvider.CAFE_BAZAAR, state.storeProvider)
    assertFalse(state.isBillingIntegrationEnabled)
    assertFalse(gateway.isFeatureUnlocked(VipFeature.PRO_ACADEMIC_TEMPLATES))
  }

  @Test
  fun `sha256 produces deterministic 64-char hex digest`() {
    val hash = LocalChecksumVerifier.sha256("student-suite".toByteArray())
    assertEquals(64, hash.length)
    assertEquals(hash, LocalChecksumVerifier.sha256("student-suite".toByteArray()))
  }
}
