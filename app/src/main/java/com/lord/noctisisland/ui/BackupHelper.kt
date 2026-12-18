package com.lord.noctisisland.ui

import android.content.Context
import android.net.Uri
import com.lord.noctisisland.core.IslandPrefs

object BackupHelper {

    fun writeJsonToUri(context: Context, uri: Uri, prefs: IslandPrefs): Boolean {
        return try {
            val json = prefs.exportToJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun readJsonFromUri(context: Context, uri: Uri, prefs: IslandPrefs): Boolean {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { inp ->
                inp.bufferedReader(Charsets.UTF_8).readText()
            } ?: return false
            prefs.importFromJson(text)
        } catch (_: Exception) {
            false
        }
    }
}
