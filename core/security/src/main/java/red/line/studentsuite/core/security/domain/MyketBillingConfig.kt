package red.line.studentsuite.core.security.domain

/**
 * Myket in-app billing configuration (one-time, non-consumable "Pro" purchase).
 * The RSA key is the PUBLIC key from the Myket developer panel; it is only used to verify
 * purchase signatures and is safe to ship inside the app.
 */
object MyketBillingConfig {
  const val PRODUCT_ID: String = "red.line.studentsuite_pro"

  const val RSA_PUBLIC_KEY: String =
    "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQCU+0YZbxBHrwGe/ru1pfNTPVEbvMaeL3CDVMuFiG582KWuGRcomDXHB4dRvNy3smvqL8TslPjoeD35s4tyeOOpfC70Cbjl849OP3uQwiLVEuh0Fstf4xgCgITLzxuf9ezFqZ7ZcOET5NZN68LUMHj9ioPnv8vx6csiDuCZfRk8vQIDAQAB"

  const val MYKET_PACKAGE: String = "ir.mservices.market"
  const val BIND_ACTION: String = "ir.mservices.market.InAppBillingService.BIND"
}
