package `in`.billsafe.app.data

import android.content.Context
import android.net.Uri
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.VaultState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ZipExporter {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Exports the entire vault state (JSON + CSV) AND every attached bill photo/PDF under files/. */
    fun export(context: Context, state: VaultState): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportsDir, "BillSafe_Backup_${DateUtilsIst.todayIso()}.zip")

        val csvHeader = "Name,Brand,Category,Seller,Invoice No,GSTIN,Purchase Date,Amount (INR),Warranty Expiry,Serial"
        val csvRows = state.assets.map { a ->
            listOf(
                a.name,
                a.brand.orEmpty(),
                a.category.wireName,
                a.sellerName.orEmpty(),
                a.invoiceNumber.orEmpty(),
                a.gstin.orEmpty(),
                a.purchaseDate.orEmpty(),
                String.format(Locale.US, "%.2f", a.amountPaise / 100.0),
                a.warrantyExpiresOn.orEmpty(),
                a.serialNumber.orEmpty()
            ).joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" }
        }
        val csvContent = (listOf(csvHeader) + csvRows).joinToString("\n")

        val includedFiles = state.attachments.mapNotNull { att ->
            val f = att.localPath?.let { File(it) } ?: return@mapNotNull null
            if (f.exists() && f.isFile) att to f else null
        }

        val manifest = """
            {
              "version": 2,
              "exported_at": "${DateUtilsIst.nowIso()}",
              "source": "BillSafe Android Local Backup",
              "counts": {
                "assets": ${state.assets.size},
                "attachments": ${state.attachments.size},
                "bundled_files": ${includedFiles.size},
                "lifecycles": ${state.lifecycles.size},
                "analyzedProducts": ${state.analyzedProducts.size}
              }
            }
        """.trimIndent()

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun addText(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            addText("manifest.json", manifest)
            addText("vault.json", json.encodeToString(state))
            addText("assets.csv", csvContent)

            val addedNames = mutableSetOf<String>()
            includedFiles.forEach { (_, localFile) ->
                val entryName = "files/${localFile.name}"
                if (addedNames.add(entryName)) {
                    zip.putNextEntry(ZipEntry(entryName))
                    localFile.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        return file
    }

    /** Restores a backup ZIP created by [export], copying bundled bill files back into vault_files/. */
    fun restore(context: Context, uri: Uri): Result<VaultState> = runCatching {
        val vaultFilesDir = File(context.filesDir, "vault_files").apply { mkdirs() }
        val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}").apply { mkdirs() }
        var vaultJsonText: String? = null
        val restoredNames = mutableMapOf<String, String>()

        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Could not open the selected backup file.")
            stream.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name
                            when {
                                name == "vault.json" -> {
                                    vaultJsonText = zis.readBytes().toString(Charsets.UTF_8)
                                }
                                name.startsWith("files/") && !name.contains("..") -> {
                                    val baseName = File(name).name
                                    if (baseName.isNotBlank()) {
                                        val stagedFile = File(stagingDir, baseName)
                                        FileOutputStream(stagedFile).use { out -> zis.copyTo(out) }
                                        restoredNames[baseName] = stagedFile.absolutePath
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val rawJson = vaultJsonText
                ?: throw IllegalArgumentException("This ZIP is not a valid BillSafe backup (missing vault.json).")
            val decoded = json.decodeFromString<VaultState>(rawJson)

            // Replace current vault_files safely only after JSON decodes cleanly
            vaultFilesDir.listFiles()?.forEach { it.delete() }
            val finalPathByName = mutableMapOf<String, String>()
            restoredNames.forEach { (baseName, stagedPath) ->
                val src = File(stagedPath)
                val dest = File(vaultFilesDir, baseName)
                src.copyTo(dest, overwrite = true)
                finalPathByName[baseName] = dest.absolutePath
            }

            val remappedAttachments = decoded.attachments.map { att ->
                val oldBaseName = att.localPath?.let { File(it).name }
                val newPath = oldBaseName?.let { finalPathByName[it] }
                att.copy(localPath = newPath)
            }
            decoded.copy(attachments = remappedAttachments)
        } finally {
            stagingDir.deleteRecursively()
        }
    }
}
