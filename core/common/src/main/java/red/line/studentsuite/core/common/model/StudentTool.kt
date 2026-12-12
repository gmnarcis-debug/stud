package red.line.studentsuite.core.common.model

enum class StudentTool(
  val id: String,
  val title: LocalizedText,
  val subtitle: LocalizedText,
  val isQuickAccess: Boolean = false,
  val hasVipRoadmapFeatures: Boolean = false,
) {
  NOTES(
    id = "notes",
    title = LocalizedText("دفترچه و جزوه‌نویسی", "Notes & Notebooks"),
    subtitle = LocalizedText("جزوه دروس، جدول، فرمول و خروجی", "Course notes, tables & exports"),
    isQuickAccess = true,
  ),
  PRESENTATION(
    id = "presentation",
    title = LocalizedText("پاورپوینت‌ساز", "Presentations"),
    subtitle = LocalizedText("اسلاید، نمودار و خروجی PPTX", "Slides, charts & PPTX export"),
    isQuickAccess = true,
    hasVipRoadmapFeatures = true,
  ),
  DOCUMENTS(
    id = "documents",
    title = LocalizedText("تحقیق و مقاله", "Research & Papers"),
    subtitle = LocalizedText("قالب دانشگاهی، فصل‌بندی و DOCX", "Academic papers, TOC & DOCX"),
    isQuickAccess = true,
    hasVipRoadmapFeatures = true,
  ),
  SPREADSHEET(
    id = "spreadsheet",
    title = LocalizedText("اکسل و کاربرگ", "Spreadsheets"),
    subtitle = LocalizedText("سلول‌ها، توابع و خروجی XLSX", "Cells, formulas & XLSX export"),
    isQuickAccess = true,
  ),
  PDF(
    id = "pdf",
    title = LocalizedText("ابزارهای PDF", "PDF Toolkit"),
    subtitle = LocalizedText("مشاهده، ادغام، تقسیم و اسکن", "View, merge, split & scan"),
    hasVipRoadmapFeatures = true,
  ),
  PLANNER(
    id = "planner",
    title = LocalizedText("مدیریت دانشگاه", "University Planner"),
    subtitle = LocalizedText("ترم، برنامه هفتگی و معدل", "Semesters, schedule & GPA"),
  ),
  STUDY(
    id = "study",
    title = LocalizedText("ابزارهای آموزشی", "Study Tools"),
    subtitle = LocalizedText("فلش‌کارت، آزمون و مرور", "Flashcards, quizzes & review"),
  ),
  CALCULATOR(
    id = "calculator",
    title = LocalizedText("ماشین‌حساب علمی", "Scientific Calc"),
    subtitle = LocalizedText("محاسبات علمی، آمار و تبدیل واحد", "Scientific, stats & unit converter"),
  ),
  FILES(
    id = "files",
    title = LocalizedText("مدیریت فایل", "File Manager"),
    subtitle = LocalizedText("پوشه‌ها، پشتیبان‌گیری و بازیابی", "Folders, backup & restore"),
  ),
  SETTINGS(
    id = "settings",
    title = LocalizedText("تنظیمات", "Settings"),
    subtitle = LocalizedText("زبان، تم، فونت و درباره برنامه", "Language, theme, font & about"),
  ),
}

object AppMetadata {
  const val PACKAGE_NAME = "red.line.studentsuite"
  const val VERSION_NAME = "1.0.0"
  val DEVELOPER_NAME = LocalizedText(
    fa = "تیم نرم‌افزاری ردلاین سافت البرز",
    en = "RedLine Soft Alborz Software Team",
  )
  val PROJECT_MANAGER = LocalizedText(
    fa = "مهندس مهدی رضایی",
    en = "Eng. Mehdi Rezaei",
  )
  val MARKET_NAME = LocalizedText(
    fa = "کافه‌بازار",
    en = "Cafe Bazaar",
  )
  const val CAFE_BAZAAR_APP_URI = "bazaar://details?id=$PACKAGE_NAME"
  const val CAFE_BAZAAR_APP_WEB_URL = "https://cafebazaar.ir/app/$PACKAGE_NAME"
  const val CAFE_BAZAAR_DEVELOPER_URI = "bazaar://collection?slug=by_author&aid=redlinesoftalborz"
  const val CAFE_BAZAAR_DEVELOPER_WEB_URL = "https://cafebazaar.ir/developer/redlinesoftalborz"
  const val CAFE_BAZAAR_PACKAGE = "com.farsitel.bazaar"
  /** Never displayed in the UI; only used as the recipient of the "contact support" e-mail intent. */
  const val SUPPORT_EMAIL = "gmnarcis@gmail.com"
}
