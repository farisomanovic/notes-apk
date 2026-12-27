package ba.mojebiljeske.app.data

import android.content.Context
import android.net.Uri
import ba.mojebiljeske.app.core.Doc
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * All notes in one zip file: notes.json and the drawings. The user picks the place with the system's
 * file picker, so no storage permission is needed.
 */
class Backup(private val context: Context, private val repository: Repository, private val drawings: Drawings) {

    suspend fun save(target: Uri) = repository.read {
        val folders = folders().associate { it.id to it.name }
        val used = mutableSetOf<String>()
        val notes = JSONArray()
        for (id in ids()) {
            val n = note(id) ?: continue
            used += n.doc.drawings
            notes.put(
                JSONObject().put("title", n.title).put("body", JSONObject(n.doc.toJson())).put("theme", n.theme)
                    .put("pinned", n.pinned).put("created", n.created).put("modified", n.modified)
                    .putOpt("deleted", n.deleted).putOpt("folder", folders[n.folderId])
            )
        }
        val json = JSONObject().put("app", APP).put("version", 1).put("folders", JSONArray(folders.values)).put("notes", notes)
        val output = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Cannot write $target")
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(NOTES))
            zip.write(json.toString().toByteArray())
            for (id in used) for (file in listOf(drawings.picture(id), drawings.lines(id))) {
                if (!file.exists()) continue
                zip.putNextEntry(ZipEntry(DRAWINGS + file.name))
                file.inputStream().use { it.copyTo(zip) }
            }
        }
    }

    /** Adds notes from a backup to the existing ones. Notes that are already here are skipped. Returns how many were added. */
    suspend fun load(source: Uri): Int = repository.editNow {
        // Everything is read and checked before the first change.
        var json: JSONObject? = null
        entries(source) { name, content -> if (name == NOTES) json = JSONObject(content.readBytes().decodeToString()) }
        val backup = json?.takeIf { it.optString("app") == APP } ?: throw IOException("Not a backup")
        val folderNames = backup.getJSONArray("folders").let { a -> List(a.length()) { a.getString(it) } }
        val notes = backup.getJSONArray("notes").let { a -> List(a.length()) { a.getJSONObject(it) } }.map { o ->
            o.optString("folder") to Note(
                0, o.getString("title"), Doc.fromJson(o.getJSONObject("body").toString()), null, o.optString("theme"),
                o.optBoolean("pinned"), o.getLong("created"), o.getLong("modified"), if (o.has("deleted")) o.getLong("deleted") else null,
            )
        }

        entries(source) { name, content ->
            // The name comes from a file that could be made by anyone, so only names of our own form are accepted.
            val file = name.removePrefix(DRAWINGS)
            val id = file.substringBeforeLast('.')
            if (!name.startsWith(DRAWINGS) || !Drawings.isId(id)) return@entries
            val target = when (file) {
                "$id.png" -> drawings.picture(id)
                "$id.json" -> drawings.lines(id)
                else -> return@entries
            }
            if (!target.exists()) target.outputStream().use { content.copyTo(it) }
        }

        transaction {
            val existing = ids().mapNotNullTo(HashSet()) { note(it)?.run { Triple(created, title, doc) } }
            val folders = folders().associateTo(HashMap()) { it.name.lowercase() to it.id }
            for (name in folderNames) if (name.lowercase() !in folders) folders[name.lowercase()] = addFolder(name)
            val new = notes.filter { (_, n) -> existing.add(Triple(n.created, n.title, n.doc)) }
            new.forEach { (folder, n) -> insert(n.copy(folderId = folders[folder.lowercase()])) }
            new.size
        }
    }

    private fun entries(source: Uri, action: (String, InputStream) -> Unit) {
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("Cannot read $source")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) action((zip.nextEntry ?: break).name, zip)
        }
    }

    private companion object {
        const val APP = "ba.mojebiljeske.app"
        const val NOTES = "notes.json"
        const val DRAWINGS = "drawings/"
    }
}
