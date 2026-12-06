package com.eroldizdar.dizdardosya

import android.os.Environment
import java.io.File

object StorageRootsHelper {
    fun getStorageRoots(
        internalLabel: String = "Dahili Depolama",
        externalPrefix: String = "USB / Harici"
    ): List<Pair<String, String>> {
        val roots = mutableListOf<Pair<String, String>>()
        val internal = Environment.getExternalStorageDirectory()
        if (internal != null && internal.exists()) {
            roots.add(internalLabel to internal.absolutePath)
        }
        try {
            val storageDir = File("/storage")
            storageDir.listFiles()?.forEach { child ->
                val name = child.name
                if (child.isDirectory && name != "emulated" && name != "self" && child.canRead()) {
                    roots.add("$externalPrefix ($name)" to child.absolutePath)
                }
            }
        } catch (_: Exception) {}
        return roots
    }
}
