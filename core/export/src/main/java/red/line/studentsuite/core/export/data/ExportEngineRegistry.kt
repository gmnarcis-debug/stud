package red.line.studentsuite.core.export.data

import android.content.Context
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.export.docx.DocxExportEngine
import red.line.studentsuite.core.export.domain.DocumentExportEngine
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.pdf.DefaultSystemPdfFontProvider
import red.line.studentsuite.core.export.pdf.PdfExportEngine
import red.line.studentsuite.core.export.pdf.PdfFontProvider
import red.line.studentsuite.core.export.pptx.PptxExportEngine
import red.line.studentsuite.core.export.xlsx.XlsxExportEngine
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager

abstract class BaseScheduledExportEngine(
  override val supportedFormat: ExportFormat,
) : DocumentExportEngine {
  override val isImplemented: Boolean = false

  override suspend fun export(request: ExportRequest): ExportStatus =
    ExportStatus.EngineScheduled(
      format = supportedFormat,
      notice = LocalizedText(
        fa = "ساختار موتور خروجی ${supportedFormat.name} آماده است و در فاز اجرایی تکمیل می‌شود.",
        en = "${supportedFormat.name} export engine architecture is ready for implementation phase.",
      ),
    )
}

class PdfExportEngineContract : BaseScheduledExportEngine(ExportFormat.PDF)

class DocxExportEngineContract : BaseScheduledExportEngine(ExportFormat.DOCX)

class XlsxExportEngineContract : BaseScheduledExportEngine(ExportFormat.XLSX)

class PptxExportEngineContract : BaseScheduledExportEngine(ExportFormat.PPTX)

class ExportEngineRegistry(
  engines: List<DocumentExportEngine> = listOf(
    PdfExportEngineContract(),
    DocxExportEngineContract(),
    XlsxExportEngineContract(),
    PptxExportEngineContract(),
  ),
) {
  private val engineMap: Map<ExportFormat, DocumentExportEngine> =
    engines.associateBy { it.supportedFormat }

  fun getEngine(format: ExportFormat): DocumentExportEngine? = engineMap[format]

  fun supportedFormats(): List<ExportFormat> = ExportFormat.entries

  companion object {
    fun createWithPdfEngine(
      context: Context,
      workspaceManager: LocalWorkspaceManager,
      fontProvider: PdfFontProvider = DefaultSystemPdfFontProvider(),
      dispatchers: AppDispatchers = AppDispatchers(),
    ): ExportEngineRegistry =
      ExportEngineRegistry(
        engines = listOf(
          PdfExportEngine(
            context = context,
            workspaceManager = workspaceManager,
            fontProvider = fontProvider,
            dispatchers = dispatchers,
          ),
          DocxExportEngineContract(),
          XlsxExportEngineContract(),
          PptxExportEngineContract(),
        ),
      )

    fun createProductionRegistry(
      context: Context,
      workspaceManager: LocalWorkspaceManager,
      fontProvider: PdfFontProvider = DefaultSystemPdfFontProvider(),
      dispatchers: AppDispatchers = AppDispatchers(),
    ): ExportEngineRegistry =
      ExportEngineRegistry(
        engines = listOf(
          PdfExportEngine(
            context = context,
            workspaceManager = workspaceManager,
            fontProvider = fontProvider,
            dispatchers = dispatchers,
          ),
          DocxExportEngine(
            context = context,
            workspaceManager = workspaceManager,
            dispatchers = dispatchers,
          ),
          XlsxExportEngine(
            context = context,
            workspaceManager = workspaceManager,
            dispatchers = dispatchers,
          ),
          PptxExportEngine(
            context = context,
            workspaceManager = workspaceManager,
            dispatchers = dispatchers,
          ),
        ),
      )
  }
}
