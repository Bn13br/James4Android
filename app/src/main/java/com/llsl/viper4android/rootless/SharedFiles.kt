package com.llsl.viper4android.rootless

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.llsl.viper4android.utils.FileLogger
import java.io.File
import java.io.FileOutputStream

/**
 * The folders of user files, shared by ViPER and JamesDSP. They live in the app's external files directory
 * (Android/data/<package>/files/<folder>), where ViPER already keeps them, so a file put there by hand or
 * imported by either engine shows up in both:
 *
 *   DDC        .vdc headphone correction files (ViPER DDC and JamesDSP DDC use the same format)
 *   Kernel     impulse responses (.wav / .irs) for the ViPER convolver and the JamesDSP convolver
 *   GraphicEQ  AutoEQ "GraphicEQ:" text files (JamesDSP)
 *   Liveprog   .eel scripts (JamesDSP)
 */
object SharedFiles {
    enum class Kind(
        val folder: String,
    ) {
        DDC("DDC"),
        KERNEL("Kernel"),
        GRAPHIC_EQ("GraphicEQ"),
        LIVEPROG("Liveprog"),
    }

    fun dir(
        context: Context,
        kind: Kind,
    ): File {
        val base = context.applicationContext.getExternalFilesDir(null) ?: context.applicationContext.filesDir
        return File(base, kind.folder).apply { if (!exists()) mkdirs() }
    }

    /** Creates every folder so they are visible in a file manager before the first import. */
    fun ensureAll(context: Context) {
        Kind.entries.forEach { dir(context, it) }
    }

    /** File names (with extension) in the folder, sorted ignoring case. */
    fun list(
        context: Context,
        kind: Kind,
    ): List<String> =
        dir(context, kind)
            .listFiles { f -> f.isFile && !f.name.startsWith(".") }
            ?.map { it.name }
            ?.sortedBy { it.lowercase() }
            .orEmpty()

    /** The file for [name], or null when it is not a plain file name or does not exist. */
    fun file(
        context: Context,
        kind: Kind,
        name: String,
    ): File? {
        if (name.isEmpty() || name.contains('/') || name.contains('\\') || name == "." || name == "..") return null
        return File(dir(context, kind), name).takeIf { it.isFile }
    }

    fun readText(
        context: Context,
        kind: Kind,
        name: String,
    ): String? = file(context, kind, name)?.let { runCatching { it.readText() }.getOrNull() }

    fun delete(
        context: Context,
        kind: Kind,
        name: String,
    ): Boolean = file(context, kind, name)?.delete() == true

    fun displayName(
        context: Context,
        uri: Uri,
    ): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    /** Copies a picked file into the shared folder keeping its name. Returns the stored name, or null. */
    fun import(
        context: Context,
        uri: Uri,
        kind: Kind,
    ): String? {
        val raw = displayName(context, uri) ?: "file"
        val name = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "file" }
        val dest = File(dir(context, kind), name)
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            } ?: return null
            name
        } catch (e: Exception) {
            FileLogger.e("SharedFiles", "import into ${kind.folder} failed", e)
            null
        }
    }
}
