package red.line.studentsuite.feature.files.data

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.model.UserPreferences
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.dao.BackupDao
import red.line.studentsuite.core.database.entity.CalculationHistoryEntity
import red.line.studentsuite.core.database.entity.ClassScheduleEntity
import red.line.studentsuite.core.database.entity.CourseEntity
import red.line.studentsuite.core.database.entity.ExamEntity
import red.line.studentsuite.core.database.entity.FlashcardEntity
import red.line.studentsuite.core.database.entity.FlashcardReviewLogEntity
import red.line.studentsuite.core.database.entity.LocalFileEntity
import red.line.studentsuite.core.database.entity.NoteEntity
import red.line.studentsuite.core.database.entity.NotebookPageEntity
import red.line.studentsuite.core.database.entity.QuestionBankEntity
import red.line.studentsuite.core.database.entity.QuizAttemptEntity
import red.line.studentsuite.core.database.entity.RecentActivityEntity
import red.line.studentsuite.core.database.entity.ReminderEntity
import red.line.studentsuite.core.database.entity.SemesterEntity
import red.line.studentsuite.core.database.entity.StudyDeckEntity
import red.line.studentsuite.core.database.entity.StudySessionEntity
import red.line.studentsuite.core.database.entity.StudyTaskEntity
import red.line.studentsuite.core.storage.preferences.UserPreferencesRepository
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.files.domain.BackupCreationResult
import red.line.studentsuite.feature.files.domain.BackupPreviewInfo
import red.line.studentsuite.feature.files.domain.BackupRestoreResult

class BackupArchiveManager(
  private val context: Context,
  private val backupDao: BackupDao,
  private val preferencesRepository: UserPreferencesRepository,
  private val workspaceManager: LocalWorkspaceManager,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  suspend fun createBackup(
    password: String? = null,
    appVersionName: String = "1.0.0",
    destinationUri: Uri? = null,
  ): AppResult<BackupCreationResult> =
    withContext(dispatchers.io) {
      val stageDir = File(workspaceManager.getBackupTempDirectory(), "create_${UUID.randomUUID()}")
      stageDir.mkdirs()
      try {
        val now = System.currentTimeMillis()
        val semesters = backupDao.getAllSemesters()
        val courses = backupDao.getAllCourses()
        val notes = backupDao.getAllNotes()
        val pages = backupDao.getAllNotebookPages()
        val tasks = backupDao.getAllStudyTasks()
        val decks = backupDao.getAllStudyDecks()
        val flashcards = backupDao.getAllFlashcards()
        val reviewLogs = backupDao.getAllFlashcardReviewLogs()
        val questions = backupDao.getAllQuestions()
        val quizAttempts = backupDao.getAllQuizAttempts()
        val sessions = backupDao.getAllStudySessions()
        val schedules = backupDao.getAllClassSchedules()
        val exams = backupDao.getAllExams()
        val reminders = backupDao.getAllReminders()
        val calcHistory = backupDao.getAllCalculationHistory()
        val localFiles = backupDao.getAllLocalFiles()
        val recentActivities = backupDao.getAllRecentActivities()
        val preferences = preferencesRepository.preferencesFlow.first()

        // Collect all referenced media & non-backup workspace files without duplicates
        val mediaRefs = mutableListOf<MediaArchiveMapping>()
        val seenSourcePaths = linkedMapOf<String, String>()
        var mediaIndex = 0

        fun registerMedia(rawPath: String?, targetFolder: String) {
          if (rawPath.isNullOrBlank()) return
          val resolved = workspaceManager.resolveWorkspacePath(rawPath)
          if (!resolved.exists() || !resolved.isFile) return
          val canonical = resolved.canonicalPath
          if (seenSourcePaths.containsKey(canonical)) return
          val safeName = workspaceManager.sanitizeFileName(resolved.name, resolved.extension.ifBlank { "bin" })
          val zipPath = "media/m_${mediaIndex++}_$safeName"
          seenSourcePaths[canonical] = zipPath
          mediaRefs.add(
            MediaArchiveMapping(
              zipEntryPath = zipPath,
              originalPath = rawPath,
              canonicalSourcePath = canonical,
              targetFolder = targetFolder,
              originalFileName = safeName,
            ),
          )
        }

        notes.forEach { note ->
          registerMedia(note.coverImagePath, WorkspaceFolder.NOTES.dirName)
        }
        pages.forEach { page ->
          collectLocalPathsFromBlocksJson(page.blocksJson).forEach { localPath ->
            registerMedia(localPath, WorkspaceFolder.NOTES.dirName)
          }
        }
        flashcards.forEach { card ->
          registerMedia(card.imagePath, WorkspaceFolder.STUDY.dirName)
        }
        localFiles.forEach { lf ->
          if (!lf.folder.equals(WorkspaceFolder.BACKUPS.name, ignoreCase = true) &&
            !lf.relativePath.startsWith("content://")
          ) {
            val targetDir = WorkspaceFolder.entries
              .firstOrNull { it.name == lf.folder || it.dirName.equals(lf.folder, ignoreCase = true) }
              ?.dirName ?: WorkspaceFolder.DOCUMENTS.dirName
            registerMedia(lf.relativePath, targetDir)
          }
        }
        val presentationProjectsDir = File(File(workspaceManager.workspaceRoot, "_projects"), "presentations")
        if (presentationProjectsDir.exists() && presentationProjectsDir.isDirectory) {
          presentationProjectsDir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            ?.forEach { deckFile ->
              val raw = deckFile.readText(Charsets.UTF_8)
              collectJsonKeyValues(raw, "imagePath").forEach { imgPath ->
                registerMedia(imgPath, WorkspaceFolder.PRESENTATIONS.dirName)
              }
            }
        }

        val payloadDto = BackupDatabasePayloadDto(
          formatVersion = BACKUP_FORMAT_VERSION,
          createdAtMillis = now,
          appVersionName = appVersionName,
          semesters = semesters.map { it.toDto() },
          courses = courses.map { it.toDto() },
          notes = notes.map { it.toDto() },
          notebookPages = pages.map { it.toDto() },
          studyTasks = tasks.map { it.toDto() },
          studyDecks = decks.map { it.toDto() },
          flashcards = flashcards.map { it.toDto() },
          reviewLogs = reviewLogs.map { it.toDto() },
          questions = questions.map { it.toDto() },
          quizAttempts = quizAttempts.map { it.toDto() },
          studySessions = sessions.map { it.toDto() },
          schedules = schedules.map { it.toDto() },
          exams = exams.map { it.toDto() },
          reminders = reminders.map { it.toDto() },
          calculationHistory = calcHistory.map { it.toDto() },
          localFiles = localFiles.map { it.toDto() },
          recentActivities = recentActivities.map { it.toDto() },
          preferences = preferences.toDto(),
          mediaMappings = mediaRefs.map {
            MediaMappingDto(
              zipEntryPath = it.zipEntryPath,
              originalPath = it.originalPath,
              targetFolder = it.targetFolder,
              fileName = it.originalFileName,
            )
          },
        )

        // 1. Write inner ZIP streamed to temp file (avoids large in-memory byte arrays)
        val innerZipFile = File(stageDir, "inner.zip")
        ZipOutputStream(FileOutputStream(innerZipFile)).use { innerZip ->
          innerZip.putNextEntry(ZipEntry(ENTRY_DATABASE_JSON))
          innerZip.write(json.encodeToString(payloadDto).toByteArray(Charsets.UTF_8))
          innerZip.closeEntry()

          mediaRefs.forEach { mapping ->
            val src = File(mapping.canonicalSourcePath)
            if (src.exists() && src.isFile) {
              innerZip.putNextEntry(ZipEntry(mapping.zipEntryPath))
              FileInputStream(src).use { input ->
                input.copyTo(innerZip, bufferSize = STREAM_BUFFER_SIZE)
              }
              innerZip.closeEntry()
            }
          }

          val projectsRoot = File(workspaceManager.workspaceRoot, "_projects")
          if (projectsRoot.exists() && projectsRoot.isDirectory) {
            projectsRoot.walkTopDown()
              .filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
              .forEach { projFile ->
                val rel = projFile.relativeTo(projectsRoot).invariantSeparatorsPath
                innerZip.putNextEntry(ZipEntry("projects/$rel"))
                FileInputStream(projFile).use { input ->
                  input.copyTo(innerZip, bufferSize = STREAM_BUFFER_SIZE)
                }
                innerZip.closeEntry()
              }
          }
          innerZip.flush()
        }

        // 2. Optionally stream-encrypt inner ZIP into payload.dat while computing SHA-256
        val trimmedPassword = password?.takeIf { it.isNotEmpty() }
        val isEncrypted = trimmedPassword != null
        val payloadFile = File(stageDir, ENTRY_PAYLOAD_DAT)
        val payloadSha256 = if (trimmedPassword != null) {
          encryptFileStreaming(innerZipFile, payloadFile, trimmedPassword)
        } else {
          copyAndHashFile(innerZipFile, payloadFile)
        }

        // 3. Build manifest.json
        val counts = linkedMapOf(
          "semesters" to semesters.size,
          "courses" to courses.size,
          "notes" to notes.size,
          "notebookPages" to pages.size,
          "studyTasks" to tasks.size,
          "studyDecks" to decks.size,
          "flashcards" to flashcards.size,
          "questions" to questions.size,
          "quizAttempts" to quizAttempts.size,
          "studySessions" to sessions.size,
          "schedules" to schedules.size,
          "exams" to exams.size,
          "reminders" to reminders.size,
          "calculationHistory" to calcHistory.size,
          "localFiles" to localFiles.size,
        )
        val manifest = BackupManifestDto(
          formatVersion = BACKUP_FORMAT_VERSION,
          createdAtMillis = now,
          appVersionName = appVersionName,
          encrypted = isEncrypted,
          payloadSha256 = payloadSha256,
          mediaFileCount = mediaRefs.size,
          counts = counts,
        )

        // 4. Write final outer .ssbackup ZIP in BACKUPS folder
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        val targetFile = workspaceManager.resolveUniqueTargetFile(
          WorkspaceFolder.BACKUPS,
          "StudentSuite_Backup_$stamp.ssbackup",
        )
        val stagedOuter = File(stageDir, targetFile.name)
        ZipOutputStream(FileOutputStream(stagedOuter)).use { outerZip ->
          outerZip.putNextEntry(ZipEntry(ENTRY_MANIFEST_JSON))
          outerZip.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
          outerZip.closeEntry()

          outerZip.putNextEntry(ZipEntry(ENTRY_PAYLOAD_DAT))
          FileInputStream(payloadFile).use { input ->
            input.copyTo(outerZip, bufferSize = STREAM_BUFFER_SIZE)
          }
          outerZip.closeEntry()
          outerZip.flush()
        }
        check(stagedOuter.renameTo(targetFile) || run {
          stagedOuter.copyTo(targetFile, overwrite = true)
          true
        }) { "Unable to commit backup file" }

        if (destinationUri != null) {
          val copyRes = workspaceManager.copyFileToContentUri(targetFile, destinationUri)
          if (copyRes is AppResult.Error) return@withContext copyRes
        }

        AppResult.Success(
          BackupCreationResult(
            filePath = targetFile.absolutePath,
            fileName = targetFile.name,
            sizeBytes = targetFile.length(),
            itemCountTotal = counts.values.sum(),
            mediaFileCount = mediaRefs.size,
            isEncrypted = isEncrypted,
          ),
        )
      } catch (t: Throwable) {
        AppResult.Error(
          AppError.Storage(
            message = LocalizedText(
              "خطا در ساخت نسخه پشتیبان: ${t.message ?: "نامشخص"}",
              "Failed to create backup: ${t.message ?: "Unknown"}",
            ),
            cause = t,
          ),
        )
      } finally {
        stageDir.deleteRecursively()
      }
    }

  suspend fun inspectBackup(uri: Uri): AppResult<BackupPreviewInfo> =
    withContext(dispatchers.io) {
      val stageDir = File(workspaceManager.getBackupTempDirectory(), "inspect_${UUID.randomUUID()}")
      stageDir.mkdirs()
      try {
        val outerZip = copyUriToTempFile(uri, stageDir, "inspect.ssbackup")
        val extracted = extractOuterArchive(outerZip, stageDir)
        val actualSha256 = sha256File(extracted.payloadFile)
        val displayName = workspaceManager.queryDisplayName(uri) ?: "backup.ssbackup"
        val compatible = extracted.manifest.formatVersion in 1..BACKUP_FORMAT_VERSION
        AppResult.Success(
          BackupPreviewInfo(
            fileName = displayName,
            formatVersion = extracted.manifest.formatVersion,
            createdAtMillis = extracted.manifest.createdAtMillis,
            appVersionName = extracted.manifest.appVersionName,
            isEncrypted = extracted.manifest.encrypted,
            checksumValid = actualSha256.equals(extracted.manifest.payloadSha256, ignoreCase = true),
            isVersionCompatible = compatible,
            itemCounts = extracted.manifest.counts,
            mediaFileCount = extracted.manifest.mediaFileCount,
          ),
        )
      } catch (t: Throwable) {
        AppResult.Error(
          AppError.Validation(
            message = LocalizedText(
              "فایل پشتیبان معتبر نیست یا قابل خواندن نبود.",
              "Backup file is invalid or unreadable.",
            ),
          ),
        )
      } finally {
        stageDir.deleteRecursively()
      }
    }

  suspend fun restoreBackup(
    uri: Uri,
    password: String? = null,
    createSafetyBackupFirst: Boolean = true,
    appVersionName: String = "1.0.0",
  ): AppResult<BackupRestoreResult> =
    withContext(dispatchers.io) {
      val stageDir = File(workspaceManager.getBackupTempDirectory(), "restore_${UUID.randomUUID()}")
      stageDir.mkdirs()
      try {
        val outerZip = copyUriToTempFile(uri, stageDir, "restore.ssbackup")
        val extracted = extractOuterArchive(outerZip, stageDir)
        val manifest = extracted.manifest

        if (manifest.formatVersion !in 1..BACKUP_FORMAT_VERSION) {
          return@withContext AppResult.Error(
            AppError.Validation(
              message = LocalizedText(
                "نسخه این فایل پشتیبان (v${manifest.formatVersion}) با نسخه فعلی برنامه سازگار نیست.",
                "Backup version v${manifest.formatVersion} is incompatible with this app version.",
              ),
            ),
          )
        }

        val actualSha = sha256File(extracted.payloadFile)
        if (!actualSha.equals(manifest.payloadSha256, ignoreCase = true)) {
          return@withContext AppResult.Error(
            AppError.Validation(
              message = LocalizedText(
                "کنترل یکپارچگی فایل پشتیبان ناموفق بود؛ فایل آسیب دیده یا تغییر یافته است.",
                "Backup integrity checksum failed; the archive appears corrupted.",
              ),
            ),
          )
        }

        val innerZipFile = File(stageDir, "decrypted_inner.zip")
        if (manifest.encrypted) {
          val trimmedPassword = password?.takeIf { it.isNotEmpty() }
            ?: return@withContext AppResult.Error(
              AppError.Validation(
                message = LocalizedText(
                  "این فایل پشتیبان رمزنگاری شده است. لطفاً رمز عبور را وارد کنید.",
                  "This backup is encrypted. Please enter the password.",
                ),
              ),
            )
          try {
            decryptFileStreaming(extracted.payloadFile, innerZipFile, trimmedPassword)
          } catch (badTag: AEADBadTagException) {
            return@withContext AppResult.Error(
              AppError.Validation(
                message = LocalizedText(
                  "رمز عبور اشتباه است یا محتوای رمزنگاری‌شده آسیب دیده است.",
                  "Incorrect password or corrupted encrypted payload.",
                ),
              ),
            )
          }
        } else {
          extracted.payloadFile.copyTo(innerZipFile, overwrite = true)
        }

        // Unpack inner ZIP safely (check traversal before reading)
        val unpackedMediaDir = File(stageDir, "media_unpack").apply { mkdirs() }
        var databaseJsonBytes: ByteArray? = null
        val unpackedFilesByEntry = mutableMapOf<String, File>()
        ZipInputStream(FileInputStream(innerZipFile)).use { innerZip ->
          var entry = innerZip.nextEntry
          while (entry != null) {
            val safeEntry = validateZipEntryPath(entry.name)
            if (!entry.isDirectory) {
              if (safeEntry == ENTRY_DATABASE_JSON) {
                databaseJsonBytes = readBoundedBytes(innerZip, MAX_DATABASE_JSON_BYTES)
              } else if (safeEntry.startsWith("media/")) {
                val outFile = File(unpackedMediaDir, safeEntry.removePrefix("media/").replace('/', '_'))
                FileOutputStream(outFile).use { output ->
                  copyBounded(innerZip, output, MAX_MEDIA_FILE_BYTES)
                }
                unpackedFilesByEntry[safeEntry] = outFile
              } else if (safeEntry.startsWith("projects/") && safeEntry.endsWith(".json", ignoreCase = true)) {
                val rel = safeEntry.removePrefix("projects/")
                val outProj = File(unpackedMediaDir, "proj_${rel.replace('/', '_')}")
                FileOutputStream(outProj).use { output ->
                  copyBounded(innerZip, output, MAX_MEDIA_FILE_BYTES)
                }
                unpackedFilesByEntry[safeEntry] = outProj
              }
            }
            innerZip.closeEntry()
            entry = innerZip.nextEntry
          }
        }

        val dbBytes = databaseJsonBytes ?: throw IllegalStateException("Missing database.json inside backup")
        val payload = json.decodeFromString<BackupDatabasePayloadDto>(dbBytes.toString(Charsets.UTF_8))
        if (payload.formatVersion !in 1..BACKUP_FORMAT_VERSION) {
          return@withContext AppResult.Error(
            AppError.Validation(
              message = LocalizedText(
                "نسخه داده داخلی پشتیبانی پشتیبانی نمی‌شود.",
                "Inner backup payload version is unsupported.",
              ),
            ),
          )
        }

        // Create pre-restore safety backup ONLY AFTER all integrity & decryption checks pass!
        var safetyBackupPath: String? = null
        if (createSafetyBackupFirst) {
          val safetyRes = createBackup(
            password = null,
            appVersionName = appVersionName,
            destinationUri = null,
          )
          if (safetyRes is AppResult.Success) {
            safetyBackupPath = safetyRes.data.filePath
          }
        }

        // Copy media into workspace and build oldPath -> newPath remap table
        val pathRemap = mutableMapOf<String, String>()
        var restoredMediaCount = 0
        payload.mediaMappings.forEach { mapping ->
          val srcFile = unpackedFilesByEntry[mapping.zipEntryPath]
          if (srcFile != null && srcFile.exists()) {
            val folder = WorkspaceFolder.entries.firstOrNull {
              it.dirName.equals(mapping.targetFolder, ignoreCase = true)
            } ?: WorkspaceFolder.NOTES
            val targetMediaDir = if (
              folder == WorkspaceFolder.NOTES ||
              folder == WorkspaceFolder.STUDY ||
              folder == WorkspaceFolder.PRESENTATIONS
            ) {
              File(workspaceManager.getFolderDirectory(folder), "media").apply { mkdirs() }
            } else {
              workspaceManager.getFolderDirectory(folder)
            }
            val safeName = workspaceManager.sanitizeFileName(mapping.fileName, "bin")
            var dest = File(targetMediaDir, safeName)
            var idx = 1
            while (dest.exists()) {
              val dot = safeName.lastIndexOf('.')
              val base = if (dot > 0) safeName.substring(0, dot) else safeName
              val ext = if (dot > 0) safeName.substring(dot) else ""
              dest = File(targetMediaDir, "${base}_$idx$ext")
              idx++
            }
            FileInputStream(srcFile).use { input ->
              FileOutputStream(dest).use { output ->
                input.copyTo(output, bufferSize = STREAM_BUFFER_SIZE)
              }
            }
            pathRemap[mapping.originalPath] = dest.absolutePath
            restoredMediaCount++
          }
        }

        val restoredNotes = payload.notes.map { dto ->
          val remappedCover = dto.coverImagePath?.let { pathRemap[it] ?: it }
          dto.toEntity().copy(coverImagePath = remappedCover)
        }
        val restoredPages = payload.notebookPages.map { dto ->
          dto.toEntity().copy(
            blocksJson = remapLocalPathsInBlocksJson(dto.blocksJson, pathRemap),
          )
        }
        val restoredFlashcards = payload.flashcards.map { dto ->
          val remappedImage = dto.imagePath?.let { pathRemap[it] ?: it }
          dto.toEntity().copy(imagePath = remappedImage)
        }
        val restoredLocalFiles = payload.localFiles.map { dto ->
          val remappedAbs = pathRemap[dto.relativePath]
          val newRelative = remappedAbs?.let { workspaceManager.toRelativeWorkspacePath(it) } ?: dto.relativePath
          dto.toEntity().copy(relativePath = newRelative)
        }

        // Atomic Room replacement transaction (rolls back on any SQLite failure)
        backupDao.replaceAllData(
          semesters = payload.semesters.map { it.toEntity() },
          courses = payload.courses.map { it.toEntity() },
          notes = restoredNotes,
          notebookPages = restoredPages,
          studyTasks = payload.studyTasks.map { it.toEntity() },
          studyDecks = payload.studyDecks.map { it.toEntity() },
          flashcards = restoredFlashcards,
          reviewLogs = payload.reviewLogs.map { it.toEntity() },
          questions = payload.questions.map { it.toEntity() },
          quizAttempts = payload.quizAttempts.map { it.toEntity() },
          studySessions = payload.studySessions.map { it.toEntity() },
          schedules = payload.schedules.map { it.toEntity() },
          exams = payload.exams.map { it.toEntity() },
          reminders = payload.reminders.map { it.toEntity() },
          calculationHistory = payload.calculationHistory.map { it.toEntity() },
          localFiles = restoredLocalFiles,
          recentActivities = payload.recentActivities.map { it.toEntity() },
        )

        payload.preferences?.let { prefs ->
          preferencesRepository.restorePreferences(prefs.toDomain())
        }

        // Restore _projects JSON files ONLY AFTER Room transaction & preferences succeed
        val restoredProjectsRoot = File(workspaceManager.workspaceRoot, "_projects")
        unpackedFilesByEntry.forEach { (entryPath, unpackedFile) ->
          if (entryPath.startsWith("projects/") && unpackedFile.exists()) {
            val rel = entryPath.removePrefix("projects/")
            val destProj = File(restoredProjectsRoot, rel).canonicalFile
            if (destProj.path.startsWith(restoredProjectsRoot.canonicalPath)) {
              destProj.parentFile?.mkdirs()
              if (rel.startsWith("presentations/") && pathRemap.isNotEmpty()) {
                val remappedJson = remapJsonKeyValues(unpackedFile.readText(Charsets.UTF_8), "imagePath", pathRemap)
                destProj.writeText(remappedJson, Charsets.UTF_8)
              } else {
                unpackedFile.copyTo(destProj, overwrite = true)
              }
            }
          }
        }

        val restoredTotal = payload.semesters.size +
          payload.courses.size +
          restoredNotes.size +
          restoredPages.size +
          payload.studyTasks.size +
          payload.studyDecks.size +
          restoredFlashcards.size +
          payload.questions.size +
          payload.quizAttempts.size +
          payload.studySessions.size +
          payload.schedules.size +
          payload.exams.size +
          payload.reminders.size +
          payload.calculationHistory.size +
          restoredLocalFiles.size

        AppResult.Success(
          BackupRestoreResult(
            restoredItemTotal = restoredTotal,
            restoredMediaCount = restoredMediaCount,
            safetyBackupPath = safetyBackupPath,
          ),
        )
      } catch (t: Throwable) {
        AppResult.Error(
          AppError.Storage(
            message = LocalizedText(
              "بازیابی فایل پشتیبان ناموفق بود: ${t.message ?: "خطای نامشخص"}",
              "Backup restore failed: ${t.message ?: "Unknown error"}",
            ),
            cause = t,
          ),
        )
      } finally {
        stageDir.deleteRecursively()
      }
    }

  private fun copyUriToTempFile(uri: Uri, stageDir: File, fileName: String): File {
    val dest = File(stageDir, fileName)
    val stream = context.contentResolver.openInputStream(uri)
      ?: throw IllegalStateException("Unable to open selected backup stream")
    stream.use { input ->
      FileOutputStream(dest).use { output ->
        copyBounded(input, output, MAX_ARCHIVE_BYTES)
      }
    }
    return dest
  }

  private fun extractOuterArchive(outerZip: File, stageDir: File): ExtractedOuterArchive {
    var manifest: BackupManifestDto? = null
    val payloadFile = File(stageDir, "extracted_payload.dat")
    var foundPayload = false
    ZipInputStream(FileInputStream(outerZip)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        val safeName = validateZipEntryPath(entry.name)
        if (!entry.isDirectory) {
          when (safeName) {
            ENTRY_MANIFEST_JSON -> {
              val raw = readBoundedBytes(zis, MAX_MANIFEST_BYTES).toString(Charsets.UTF_8)
              manifest = json.decodeFromString<BackupManifestDto>(raw)
            }
            ENTRY_PAYLOAD_DAT -> {
              FileOutputStream(payloadFile).use { out ->
                copyBounded(zis, out, MAX_ARCHIVE_BYTES)
              }
              foundPayload = true
            }
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }
    val resolvedManifest = manifest
    require(resolvedManifest != null && foundPayload) { "Archive is missing manifest or payload" }
    return ExtractedOuterArchive(manifest = resolvedManifest, payloadFile = payloadFile)
  }

  private fun validateZipEntryPath(name: String): String {
    val normalized = name.replace('\\', '/')
    if (normalized.isBlank() || normalized.startsWith('/') || normalized.split('/').any { it == ".." }) {
      throw SecurityException("Unsafe ZIP entry path: $name")
    }
    return normalized
  }

  private fun readBoundedBytes(zis: ZipInputStream, maxBytes: Int): ByteArray {
    val baos = ByteArrayOutputStream()
    val buf = ByteArray(4096)
    var total = 0
    while (true) {
      val read = zis.read(buf)
      if (read < 0) break
      total += read
      if (total > maxBytes) throw IllegalStateException("Entry exceeds safety limit")
      baos.write(buf, 0, read)
    }
    return baos.toByteArray()
  }

  private fun copyBounded(input: InputStream, output: OutputStream, maxBytes: Long) {
    val buf = ByteArray(STREAM_BUFFER_SIZE)
    var total = 0L
    while (true) {
      val read = input.read(buf)
      if (read < 0) break
      total += read
      if (total > maxBytes) throw IllegalStateException("Archive entry exceeds safety limit")
      output.write(buf, 0, read)
    }
    output.flush()
  }

  private fun copyAndHashFile(source: File, dest: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(STREAM_BUFFER_SIZE)
    FileInputStream(source).use { input ->
      FileOutputStream(dest).use { output ->
        while (true) {
          val read = input.read(buf)
          if (read < 0) break
          digest.update(buf, 0, read)
          output.write(buf, 0, read)
        }
        output.flush()
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun sha256File(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(STREAM_BUFFER_SIZE)
    FileInputStream(file).use { input ->
      while (true) {
        val read = input.read(buf)
        if (read < 0) break
        digest.update(buf, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun deriveAesKey(password: String, salt: ByteArray): SecretKeySpec {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, AES_KEY_BITS)
    val keyBytes = factory.generateSecret(spec).encoded
    spec.clearPassword()
    return SecretKeySpec(keyBytes, "AES")
  }

  private fun encryptFileStreaming(source: File, dest: File, password: String): String {
    val random = SecureRandom()
    val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
    val iv = ByteArray(GCM_IV_BYTES).also { random.nextBytes(it) }
    val key = deriveAesKey(password, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(STREAM_BUFFER_SIZE)
    FileInputStream(source).use { input ->
      FileOutputStream(dest).use { output ->
        val header = ENCRYPTION_MAGIC.toByteArray(Charsets.US_ASCII)
        output.write(header)
        output.write(salt)
        output.write(iv)
        digest.update(header)
        digest.update(salt)
        digest.update(iv)

        while (true) {
          val read = input.read(buf)
          if (read < 0) break
          val outChunk = cipher.update(buf, 0, read)
          if (outChunk != null && outChunk.isNotEmpty()) {
            output.write(outChunk)
            digest.update(outChunk)
          }
        }
        val finalChunk = cipher.doFinal()
        if (finalChunk != null && finalChunk.isNotEmpty()) {
          output.write(finalChunk)
          digest.update(finalChunk)
        }
        output.flush()
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun decryptFileStreaming(source: File, dest: File, password: String) {
    FileInputStream(source).use { input ->
      val magic = ByteArray(ENCRYPTION_MAGIC.length)
      val magicRead = input.read(magic)
      if (magicRead != magic.size || String(magic, Charsets.US_ASCII) != ENCRYPTION_MAGIC) {
        throw IllegalStateException("Unsupported encrypted backup header")
      }
      val salt = ByteArray(SALT_BYTES)
      val iv = ByteArray(GCM_IV_BYTES)
      require(input.read(salt) == SALT_BYTES && input.read(iv) == GCM_IV_BYTES) {
        "Truncated crypto header"
      }
      val key = deriveAesKey(password, salt)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

      val buf = ByteArray(STREAM_BUFFER_SIZE)
      FileOutputStream(dest).use { output ->
        while (true) {
          val read = input.read(buf)
          if (read < 0) break
          val plainChunk = cipher.update(buf, 0, read)
          if (plainChunk != null && plainChunk.isNotEmpty()) {
            output.write(plainChunk)
          }
        }
        val finalPlain = cipher.doFinal()
        if (finalPlain != null && finalPlain.isNotEmpty()) {
          output.write(finalPlain)
        }
        output.flush()
      }
    }
  }

  private fun collectLocalPathsFromBlocksJson(rawJson: String): List<String> =
    collectJsonKeyValues(rawJson, "localPath")

  private fun remapLocalPathsInBlocksJson(rawJson: String, remap: Map<String, String>): String =
    remapJsonKeyValues(rawJson, "localPath", remap)

  private fun collectJsonKeyValues(rawJson: String, keyName: String): List<String> {
    if (!rawJson.contains(keyName)) return emptyList()
    return runCatching {
      val acc = mutableListOf<String>()
      fun walk(element: JsonElement) {
        when (element) {
          is JsonArray -> element.forEach { walk(it) }
          is JsonObject -> {
            val lp = (element[keyName] as? JsonPrimitive)?.content
            if (!lp.isNullOrBlank()) acc.add(lp)
            element.values.forEach { walk(it) }
          }
          else -> Unit
        }
      }
      walk(json.parseToJsonElement(rawJson))
      acc
    }.getOrDefault(emptyList())
  }

  private fun remapJsonKeyValues(
    rawJson: String,
    keyName: String,
    remap: Map<String, String>,
  ): String {
    if (remap.isEmpty() || !rawJson.contains(keyName)) return rawJson
    return runCatching {
      fun transform(element: JsonElement): JsonElement =
        when (element) {
          is JsonArray -> JsonArray(element.map { transform(it) })
          is JsonObject -> buildJsonObject {
            element.forEach { (k, v) ->
              if (k == keyName && v is JsonPrimitive) {
                val mapped = remap[v.content] ?: v.content
                put(k, JsonPrimitive(mapped))
              } else {
                put(k, transform(v))
              }
            }
          }
          else -> element
        }
      json.encodeToString(JsonElement.serializer(), transform(json.parseToJsonElement(rawJson)))
    }.getOrDefault(rawJson)
  }

  private data class ExtractedOuterArchive(
    val manifest: BackupManifestDto,
    val payloadFile: File,
  )

  private data class MediaArchiveMapping(
    val zipEntryPath: String,
    val originalPath: String,
    val canonicalSourcePath: String,
    val targetFolder: String,
    val originalFileName: String,
  )

  companion object {
    const val BACKUP_FORMAT_VERSION = 1
    private const val ENTRY_MANIFEST_JSON = "manifest.json"
    private const val ENTRY_PAYLOAD_DAT = "payload.dat"
    private const val ENTRY_DATABASE_JSON = "database.json"
    private const val ENCRYPTION_MAGIC = "SSENC1"
    private const val SALT_BYTES = 16
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 120_000
    private const val AES_KEY_BITS = 256
    private const val STREAM_BUFFER_SIZE = 16 * 1024
    private const val MAX_MANIFEST_BYTES = 512 * 1024
    private const val MAX_DATABASE_JSON_BYTES = 32 * 1024 * 1024
    private const val MAX_MEDIA_FILE_BYTES = 128L * 1024 * 1024
    private const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
  }
}

@Serializable
private data class BackupManifestDto(
  val formatVersion: Int,
  val createdAtMillis: Long,
  val appVersionName: String,
  val encrypted: Boolean,
  val payloadSha256: String,
  val mediaFileCount: Int,
  val counts: Map<String, Int>,
)

@Serializable
private data class MediaMappingDto(
  val zipEntryPath: String,
  val originalPath: String,
  val targetFolder: String,
  val fileName: String,
)

@Serializable
private data class BackupDatabasePayloadDto(
  val formatVersion: Int,
  val createdAtMillis: Long,
  val appVersionName: String,
  val semesters: List<SemesterDto> = emptyList(),
  val courses: List<CourseDto> = emptyList(),
  val notes: List<NoteDto> = emptyList(),
  val notebookPages: List<NotebookPageDto> = emptyList(),
  val studyTasks: List<StudyTaskDto> = emptyList(),
  val studyDecks: List<StudyDeckDto> = emptyList(),
  val flashcards: List<FlashcardDto> = emptyList(),
  val reviewLogs: List<FlashcardReviewLogDto> = emptyList(),
  val questions: List<QuestionBankDto> = emptyList(),
  val quizAttempts: List<QuizAttemptDto> = emptyList(),
  val studySessions: List<StudySessionDto> = emptyList(),
  val schedules: List<ClassScheduleDto> = emptyList(),
  val exams: List<ExamDto> = emptyList(),
  val reminders: List<ReminderDto> = emptyList(),
  val calculationHistory: List<CalculationHistoryDto> = emptyList(),
  val localFiles: List<LocalFileDto> = emptyList(),
  val recentActivities: List<RecentActivityDto> = emptyList(),
  val preferences: UserPreferencesDto? = null,
  val mediaMappings: List<MediaMappingDto> = emptyList(),
)

@Serializable
private data class UserPreferencesDto(
  val languageCode: String,
  val themeMode: String,
  val fontScale: String,
  val fontFamily: String,
  val notificationsEnabled: Boolean,
  val dailyStudyGoalMinutes: Int,
)

@Serializable
private data class SemesterDto(
  val id: Long,
  val name: String,
  val academicYear: String,
  val termNumber: Int,
  val isActive: Boolean,
  val createdAtMillis: Long,
)

@Serializable
private data class CourseDto(
  val id: Long,
  val code: String,
  val name: String,
  val instructor: String,
  val credits: Int,
  val semester: String,
  val semesterId: Long? = null,
  val courseType: String,
  val colorHex: Long,
  val description: String,
  val finalGrade: Double? = null,
  val status: String,
  val createdAtMillis: Long,
)

@Serializable
private data class NoteDto(
  val id: Long,
  val courseId: Long? = null,
  val semesterId: Long? = null,
  val title: String,
  val description: String,
  val contentPreview: String,
  val pageCount: Int,
  val colorHex: Long,
  val coverImagePath: String? = null,
  val sortOrder: Int,
  val isArchived: Boolean,
  val isDeleted: Boolean,
  val deletedAtMillis: Long? = null,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Serializable
private data class NotebookPageDto(
  val id: Long,
  val notebookId: Long,
  val title: String,
  val pageOrder: Int,
  val blocksJson: String,
  val plainTextCache: String,
  val updatedAtMillis: Long,
)

@Serializable
private data class StudyTaskDto(
  val id: Long,
  val courseId: Long? = null,
  val title: String,
  val dueDateMillis: Long,
  val isCompleted: Boolean,
  val priority: Int,
  val description: String,
  val attachmentUri: String? = null,
  val attachmentName: String? = null,
  val taskType: String,
  val createdAtMillis: Long,
)

@Serializable
private data class StudyDeckDto(
  val id: Long,
  val courseId: Long? = null,
  val title: String,
  val description: String,
  val colorHex: Long,
  val cardCount: Int,
  val schedulerEnabled: Boolean,
  val lastReviewedMillis: Long,
  val createdAtMillis: Long,
)

@Serializable
private data class FlashcardDto(
  val id: Long,
  val deckId: Long,
  val frontText: String,
  val backText: String,
  val formulaText: String,
  val imagePath: String? = null,
  val isDifficult: Boolean,
  val isImportant: Boolean,
  val intervalDays: Int,
  val easeFactor: Double,
  val repetitions: Int,
  val nextReviewAtMillis: Long,
  val lastReviewedAtMillis: Long? = null,
  val totalReviews: Int,
  val createdAtMillis: Long,
)

@Serializable
private data class FlashcardReviewLogDto(
  val id: Long,
  val cardId: Long,
  val rating: String,
  val intervalDaysAssigned: Int,
  val reviewedAtMillis: Long,
)

@Serializable
private data class QuestionBankDto(
  val id: Long,
  val courseId: Long? = null,
  val topic: String,
  val questionType: String,
  val prompt: String,
  val optionsJson: String,
  val correctAnswer: String,
  val explanation: String,
  val difficulty: String,
  val points: Double,
  val createdAtMillis: Long,
)

@Serializable
private data class QuizAttemptDto(
  val id: Long,
  val courseId: Long? = null,
  val title: String,
  val totalQuestions: Int,
  val correctCount: Int,
  val earnedPoints: Double,
  val maxPoints: Double,
  val scorePercentage: Double,
  val durationSeconds: Int,
  val answersJson: String,
  val completedAtMillis: Long,
)

@Serializable
private data class StudySessionDto(
  val id: Long,
  val courseId: Long? = null,
  val topic: String,
  val goal: String,
  val plannedMinutes: Int,
  val actualMinutes: Int,
  val notes: String,
  val isCompleted: Boolean,
  val startedAtMillis: Long,
  val completedAtMillis: Long? = null,
)

@Serializable
private data class LocalFileDto(
  val id: Long,
  val name: String,
  val folder: String,
  val mimeType: String,
  val sizeBytes: Long,
  val relativePath: String,
  val updatedAtMillis: Long,
)

@Serializable
private data class CalculationHistoryDto(
  val id: Long,
  val expression: String,
  val result: String,
  val angleUnit: String,
  val createdAtMillis: Long,
)

@Serializable
private data class ClassScheduleDto(
  val id: Long,
  val courseId: Long? = null,
  val courseName: String,
  val instructor: String,
  val location: String,
  val dayOfWeek: Int,
  val startMinutes: Int,
  val endMinutes: Int,
  val colorHex: Long,
)

@Serializable
private data class ExamDto(
  val id: Long,
  val courseId: Long? = null,
  val courseName: String,
  val examDateMillis: Long,
  val startMinutes: Int,
  val location: String,
  val description: String,
  val createdAtMillis: Long,
)

@Serializable
private data class ReminderDto(
  val id: Long,
  val title: String,
  val notes: String,
  val category: String,
  val triggerAtMillis: Long,
  val referenceId: Long? = null,
  val isEnabled: Boolean,
  val useExactAlarm: Boolean,
  val workRequestTag: String,
  val createdAtMillis: Long,
)

@Serializable
private data class RecentActivityDto(
  val id: Long,
  val toolId: String,
  val titleFa: String,
  val titleEn: String,
  val subtitleFa: String,
  val subtitleEn: String,
  val createdAtMillis: Long,
)

private fun SemesterEntity.toDto() = SemesterDto(id, name, academicYear, termNumber, isActive, createdAtMillis)
private fun SemesterDto.toEntity() = SemesterEntity(id, name, academicYear, termNumber, isActive, createdAtMillis)

private fun CourseEntity.toDto() = CourseDto(
  id, code, name, instructor, credits, semester, semesterId, courseType, colorHex, description, finalGrade, status, createdAtMillis,
)
private fun CourseDto.toEntity() = CourseEntity(
  id, code, name, instructor, credits, semester, semesterId, courseType, colorHex, description, finalGrade, status, createdAtMillis,
)

private fun NoteEntity.toDto() = NoteDto(
  id, courseId, semesterId, title, description, contentPreview, pageCount, colorHex, coverImagePath, sortOrder, isArchived, isDeleted, deletedAtMillis, createdAtMillis, updatedAtMillis,
)
private fun NoteDto.toEntity() = NoteEntity(
  id, courseId, semesterId, title, description, contentPreview, pageCount, colorHex, coverImagePath, sortOrder, isArchived, isDeleted, deletedAtMillis, createdAtMillis, updatedAtMillis,
)

private fun NotebookPageEntity.toDto() = NotebookPageDto(id, notebookId, title, pageOrder, blocksJson, plainTextCache, updatedAtMillis)
private fun NotebookPageDto.toEntity() = NotebookPageEntity(id, notebookId, title, pageOrder, blocksJson, plainTextCache, updatedAtMillis)

private fun StudyTaskEntity.toDto() = StudyTaskDto(
  id, courseId, title, dueDateMillis, isCompleted, priority, description, attachmentUri, attachmentName, taskType, createdAtMillis,
)
private fun StudyTaskDto.toEntity() = StudyTaskEntity(
  id, courseId, title, dueDateMillis, isCompleted, priority, description, attachmentUri, attachmentName, taskType, createdAtMillis,
)

private fun StudyDeckEntity.toDto() = StudyDeckDto(
  id, courseId, title, description, colorHex, cardCount, schedulerEnabled, lastReviewedMillis, createdAtMillis,
)
private fun StudyDeckDto.toEntity() = StudyDeckEntity(
  id, courseId, title, description, colorHex, cardCount, schedulerEnabled, lastReviewedMillis, createdAtMillis,
)

private fun FlashcardEntity.toDto() = FlashcardDto(
  id, deckId, frontText, backText, formulaText, imagePath, isDifficult, isImportant, intervalDays, easeFactor, repetitions, nextReviewAtMillis, lastReviewedAtMillis, totalReviews, createdAtMillis,
)
private fun FlashcardDto.toEntity() = FlashcardEntity(
  id, deckId, frontText, backText, formulaText, imagePath, isDifficult, isImportant, intervalDays, easeFactor, repetitions, nextReviewAtMillis, lastReviewedAtMillis, totalReviews, createdAtMillis,
)

private fun FlashcardReviewLogEntity.toDto() = FlashcardReviewLogDto(id, cardId, rating, intervalDaysAssigned, reviewedAtMillis)
private fun FlashcardReviewLogDto.toEntity() = FlashcardReviewLogEntity(id, cardId, rating, intervalDaysAssigned, reviewedAtMillis)

private fun QuestionBankEntity.toDto() = QuestionBankDto(
  id, courseId, topic, questionType, prompt, optionsJson, correctAnswer, explanation, difficulty, points, createdAtMillis,
)
private fun QuestionBankDto.toEntity() = QuestionBankEntity(
  id, courseId, topic, questionType, prompt, optionsJson, correctAnswer, explanation, difficulty, points, createdAtMillis,
)

private fun QuizAttemptEntity.toDto() = QuizAttemptDto(
  id, courseId, title, totalQuestions, correctCount, earnedPoints, maxPoints, scorePercentage, durationSeconds, answersJson, completedAtMillis,
)
private fun QuizAttemptDto.toEntity() = QuizAttemptEntity(
  id, courseId, title, totalQuestions, correctCount, earnedPoints, maxPoints, scorePercentage, durationSeconds, answersJson, completedAtMillis,
)

private fun StudySessionEntity.toDto() = StudySessionDto(
  id, courseId, topic, goal, plannedMinutes, actualMinutes, notes, isCompleted, startedAtMillis, completedAtMillis,
)
private fun StudySessionDto.toEntity() = StudySessionEntity(
  id, courseId, topic, goal, plannedMinutes, actualMinutes, notes, isCompleted, startedAtMillis, completedAtMillis,
)

private fun LocalFileEntity.toDto() = LocalFileDto(id, name, folder, mimeType, sizeBytes, relativePath, updatedAtMillis)
private fun LocalFileDto.toEntity() = LocalFileEntity(id, name, folder, mimeType, sizeBytes, relativePath, updatedAtMillis)

private fun CalculationHistoryEntity.toDto() = CalculationHistoryDto(id, expression, result, angleUnit, createdAtMillis)
private fun CalculationHistoryDto.toEntity() = CalculationHistoryEntity(id, expression, result, angleUnit, createdAtMillis)

private fun ClassScheduleEntity.toDto() = ClassScheduleDto(id, courseId, courseName, instructor, location, dayOfWeek, startMinutes, endMinutes, colorHex)
private fun ClassScheduleDto.toEntity() = ClassScheduleEntity(id, courseId, courseName, instructor, location, dayOfWeek, startMinutes, endMinutes, colorHex)

private fun ExamEntity.toDto() = ExamDto(id, courseId, courseName, examDateMillis, startMinutes, location, description, createdAtMillis)
private fun ExamDto.toEntity() = ExamEntity(id, courseId, courseName, examDateMillis, startMinutes, location, description, createdAtMillis)

private fun ReminderEntity.toDto() = ReminderDto(
  id, title, notes, category, triggerAtMillis, referenceId, isEnabled, useExactAlarm, workRequestTag, createdAtMillis,
)
private fun ReminderDto.toEntity() = ReminderEntity(
  id, title, notes, category, triggerAtMillis, referenceId, isEnabled, useExactAlarm, workRequestTag, createdAtMillis,
)

private fun RecentActivityEntity.toDto() = RecentActivityDto(id, toolId, titleFa, titleEn, subtitleFa, subtitleEn, createdAtMillis)
private fun RecentActivityDto.toEntity() = RecentActivityEntity(id, toolId, titleFa, titleEn, subtitleFa, subtitleEn, createdAtMillis)

private fun UserPreferences.toDto() = UserPreferencesDto(
  languageCode = language.code,
  themeMode = themeMode.name,
  fontScale = fontScale.name,
  fontFamily = fontFamily.name,
  notificationsEnabled = notificationsEnabled,
  dailyStudyGoalMinutes = dailyStudyGoalMinutes,
)

private fun UserPreferencesDto.toDomain() = UserPreferences(
  language = AppLanguage.fromCode(languageCode),
  themeMode = ThemeMode.fromName(themeMode),
  fontScale = FontScaleOption.fromName(fontScale),
  fontFamily = FontFamilyOption.fromName(fontFamily),
  notificationsEnabled = notificationsEnabled,
  dailyStudyGoalMinutes = dailyStudyGoalMinutes.coerceIn(15, 720),
)
