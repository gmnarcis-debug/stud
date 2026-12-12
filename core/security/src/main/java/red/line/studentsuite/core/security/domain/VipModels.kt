package red.line.studentsuite.core.security.domain

import red.line.studentsuite.core.common.model.LocalizedText

enum class SubscriptionTier {
  FREE,
  VIP,
}

enum class BillingStoreProvider {
  CAFE_BAZAAR,
}

enum class VipFeature(
  val productSku: String,
  val title: LocalizedText,
  val description: LocalizedText,
) {
  PRO_ACADEMIC_TEMPLATES(
    productSku = "vip_pro_academic_templates",
    title = LocalizedText(
      fa = "قالب‌های حرفه‌ای دانشگاهی و پاورپوینت",
      en = "Pro Academic & Slide Templates",
    ),
    description = LocalizedText(
      fa = "قالب‌های آماده پایان‌نامه، سمینار و ارائه‌های دانشجویی",
      en = "Ready-made thesis, seminar, and academic slide themes",
    ),
  ),
  ADVANCED_PDF_TOOLKIT(
    productSku = "vip_advanced_pdf_toolkit",
    title = LocalizedText(
      fa = "ابزارهای پیشرفته مدیریت PDF",
      en = "Advanced PDF Operations",
    ),
    description = LocalizedText(
      fa = "ادغام نامحدود، استخراج صفحات و چیدمان حرفه‌ای PDF",
      en = "Unlimited merge, page extraction, and advanced layout tools",
    ),
  ),
  ADVANCED_DOCUMENT_STYLING(
    productSku = "vip_advanced_doc_styling",
    title = LocalizedText(
      fa = "امکانات تکمیلی ویرایش و خروجی اسناد",
      en = "Advanced Document Styling & Export",
    ),
    description = LocalizedText(
      fa = "صفحه‌آرایی پیشرفته اسناد پژوهشی و خروجی‌های چندفرمتی",
      en = "Advanced research formatting and multi-format export presets",
    ),
  ),
}

data class VipEntitlementState(
  val tier: SubscriptionTier = SubscriptionTier.FREE,
  val unlockedFeatures: Set<VipFeature> = emptySet(),
  val storeProvider: BillingStoreProvider = BillingStoreProvider.CAFE_BAZAAR,
  val isBillingIntegrationEnabled: Boolean = false,
)
