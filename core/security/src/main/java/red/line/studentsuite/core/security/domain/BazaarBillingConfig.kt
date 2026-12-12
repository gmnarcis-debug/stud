package red.line.studentsuite.core.security.domain

/**
 * Cafe Bazaar in-app billing configuration (one-time, non-consumable "Pro" purchase).
 * The RSA key is the PUBLIC key from the Bazaar developer panel; it is only used to verify
 * purchase signatures and is safe to ship inside the app.
 */
object BazaarBillingConfig {
  const val PRODUCT_ID: String = "red.line.studentsuite_pro"

  const val RSA_PUBLIC_KEY: String =
    "MIHNMA0GCSqGSIb3DQEBAQUAA4G7ADCBtwKBrwDFsIC60fPkR8fk1dcGamR/aNkxHjESN9INXKPRLYYPu9ZvyegeSP0g" +
      "+fJ9WBTpG3pZxqY2WMCzq2mD4YaKU+H4W9IodZX67W272uJ3I9YKjH2EkKaG2Ock5VTYNkvcBB5V6D35jDCvsH07N/L" +
      "UuajzqOaQ3hVRv8Qi6oCPZuqXJJmoDQHwbR5QPPgh9JIuJC+4oZVW9BzhwbatALpR5U7EvXw43i9olp9t20gA3HcCAwEAAQ=="

  const val BAZAAR_PACKAGE: String = "com.farsitel.bazaar"
  const val BIND_ACTION: String = "ir.cafebazaar.pardakht.InAppBillingService.BIND"
}
