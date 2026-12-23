package cz.knendlik.finapp.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import cz.knendlik.finapp.data.Store
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Zálohy do složky, kterou uživatel vybral jednou přes systémový výběr.
 * Drží se posledních 30 souborů `zaloha-*.json`.
 */
class Backup(private val context: Context, private val store: Store) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)

    val folder: Uri?
        get() = prefs.getString("dir", null)?.let(Uri::parse)

    fun folderName(): String? = folder?.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')

    fun chooseFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Někteří správci souborů trvalé povolení nedají; alespoň do restartu to půjde.
        }
        prefs.edit().putString("dir", uri.toString()).apply()
    }

    private fun children(dir: Uri): List<Pair<String, Uri>> {
        val result = mutableListOf<Pair<String, Uri>>()
        try {
            val docId = DocumentsContract.getTreeDocumentId(dir)
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(dir, docId)
            val columns = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            )
            context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val name = cursor.getString(1) ?: continue
                    result += name to DocumentsContract.buildDocumentUriUsingTree(dir, id)
                }
            }
        } catch (_: Exception) {
            // Složka už nemusí být přístupná.
        }
        return result
    }

    fun backupFiles(): List<String> =
        folder?.let { children(it) }?.filter { it.first.startsWith("zaloha-") && it.first.endsWith(".json") }
            ?.map { it.first }?.sortedDescending() ?: emptyList()

    /** Uloží zálohu. Vrací `true`, když se soubor zapsal. */
    fun backupNow(silent: Boolean = false): Boolean {
        val dir = folder ?: run {
            if (!silent) store.message("Nejdřív vyber složku pro zálohy.")
            return false
        }
        return try {
            val stamp = SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(Date())
            val name = "zaloha-$stamp.json"
            val doc = DocumentsContract.createDocument(
                context.contentResolver, dir, "application/json", name,
            ) ?: throw IllegalStateException("Soubor nelze vytvořit.")
            val json = store.core.exportBackup()
            context.contentResolver.openOutputStream(doc, "wt")?.use { it.write(json.toByteArray()) }
                ?: throw IllegalStateException("Soubor nelze zapsat.")
            prefs.edit().putLong("revision", store.core.revision()).apply()
            prune(dir)
            if (!silent) store.message("Záloha uložena: $name")
            true
        } catch (e: Exception) {
            store.message("Záloha se nezdařila: ${e.message ?: "chyba"}")
            false
        }
    }

    private fun prune(dir: Uri) {
        val files = children(dir)
            .filter { it.first.startsWith("zaloha-") && it.first.endsWith(".json") }
            .sortedByDescending { it.first }
        files.drop(30).forEach { (_, uri) ->
            try {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } catch (_: Exception) {
            }
        }
    }

    /** Při odchodu z appky, jen když se od minulé zálohy něco změnilo. */
    fun autoBackup() {
        if (folder == null) return
        try {
            if (prefs.getLong("revision", -1) != store.core.revision()) backupNow(silent = true)
        } catch (_: Exception) {
        }
    }

    /** Obnoví data ze souboru. Nejdřív uloží současný stav. */
    fun restore(uri: Uri): Boolean {
        return try {
            val json = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: throw IllegalStateException("Soubor nelze načíst.")
            if (folder != null) backupNow(silent = true)
            store.core.importBackup(json)
            store.refresh()
            prefs.edit().putLong("revision", -1).apply()
            store.message("Data obnovena ze zálohy.")
            true
        } catch (e: Exception) {
            store.message("Obnovení se nezdařilo: ${e.message ?: "chyba"}")
            false
        }
    }
}
