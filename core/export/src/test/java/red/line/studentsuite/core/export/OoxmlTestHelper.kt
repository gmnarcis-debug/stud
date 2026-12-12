package red.line.studentsuite.core.export

import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

internal object OoxmlTestHelper {
  fun readZipEntries(file: File): Map<String, ByteArray> {
    val entries = linkedMapOf<String, ByteArray>()
    ZipInputStream(FileInputStream(file)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          entries[entry.name] = zis.readBytes()
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }
    return entries
  }

  fun assertAllXmlEntriesWellFormed(entries: Map<String, ByteArray>) {
    val factory = DocumentBuilderFactory.newInstance().apply {
      isNamespaceAware = true
    }
    entries.forEach { (name, bytes) ->
      if (name.endsWith(".xml", ignoreCase = true) || name.endsWith(".rels", ignoreCase = true)) {
        val builder = factory.newDocumentBuilder()
        builder.parse(ByteArrayInputStream(bytes))
      }
    }
  }
}
