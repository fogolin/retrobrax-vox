// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.stt

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Finds a language's Vosk model on disk, unpacking it from the APK first when
 * the APK carries one (assets/models/<id>/, with a `uuid` file that changes
 * per model version). Without a bundled model it looks for one pushed by hand
 * to Android/data/<package>/files/models/<id> (README "Smaller APK").
 */
class ModelStore(private val context: Context) {

    class ModelMissingException(id: String) : IOException("No speech model for $id")

    /** Blocking (copies tens of MB on first run): call off the main thread. */
    fun resolve(id: String): File {
        val target = File(context.getExternalFilesDir(null) ?: context.filesDir, "models/$id")
        val bundledUuid = readAsset("models/$id/uuid")
        if (bundledUuid != null) {
            val installedUuid = File(target, "uuid").takeIf(File::exists)?.readText()?.trim()
            if (installedUuid != bundledUuid) {
                Log.i(TAG, "Unpacking model $id ($bundledUuid)")
                target.deleteRecursively()
                copyAssets("models/$id", target)
            }
        }
        if (!looksLikeModel(target)) throw ModelMissingException(id)
        return target
    }

    private fun looksLikeModel(dir: File) =
        File(dir, "am/final.mdl").exists() || File(dir, "final.mdl").exists()

    private fun readAsset(path: String): String? = try {
        context.assets.open(path).bufferedReader().use { it.readLine()?.trim() }
    } catch (_: FileNotFoundException) {
        null
    }

    private fun copyAssets(path: String, dest: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            dest.parentFile?.mkdirs()
            // Write to a temp name first: a half-copied file must not look installed.
            val tmp = File(dest.path + ".part")
            context.assets.open(path).use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(dest)) throw IOException("Cannot write $dest")
            return
        }
        dest.mkdirs()
        // uuid last, so an interrupted copy is redone on the next start.
        children.sortedBy { it == "uuid" }.forEach { copyAssets("$path/$it", File(dest, it)) }
    }

    private companion object {
        const val TAG = "ModelStore"
    }
}
