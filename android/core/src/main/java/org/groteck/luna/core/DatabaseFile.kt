package org.groteck.luna.core

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object DatabaseFile {
    fun copy(source: File, target: File) {
        val sourceFile = source.canonicalFile
        val targetFile = target.canonicalFile
        require(sourceFile != targetFile) { "Quelle und Ziel müssen verschieden sein" }
        require(sourceFile.isFile) { "Quelldatenbank fehlt" }
        require(!targetFile.exists()) { "Zieldatenbank existiert bereits" }
        targetFile.parentFile?.mkdirs()
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output)
            }
        }
    }
}
