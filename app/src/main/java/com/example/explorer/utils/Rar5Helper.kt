package com.example.explorer.utils

import com.github.junrar.Archive
import com.github.junrar.exception.UnsupportedRarV5Exception
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

object Rar5Helper {

    private const val BUFFER_SIZE = 64 * 1024

    fun listRarEntries(rarFile: File): Result<List<ArchiveEntryItem>> {
        return try {
            Archive(rarFile).use { archive ->
                val items = archive.fileHeaders.map { header ->
                    ArchiveEntryItem(
                        name = header.fileName.replace("\\", "/"),
                        isDirectory = header.isDirectory,
                        size = header.fullUnpackSize
                    )
                }
                Result.success(items)
            }
        } catch (e: UnsupportedRarV5Exception) {
            Result.failure(Exception("Format RAR5 nie jest obsługiwany przez tę bibliotekę (obsługiwany jest RAR4 i ZIP)."))
        } catch (e: Exception) {
            Result.failure(Exception("Błąd odczytu archiwum RAR: ${e.localizedMessage}"))
        }
    }

    fun extractAllRar(rarFile: File, destDir: File): Result<Unit> {
        return try {
            destDir.mkdirs()
            val canonicalDestPath = destDir.canonicalPath + File.separator

            Archive(rarFile).use { archive ->
                for (header in archive.fileHeaders) {
                    val cleanName = header.fileName.replace("\\", "/")
                    val outFile = File(destDir, cleanName)

                    if (!outFile.canonicalPath.startsWith(canonicalDestPath)) {
                        throw SecurityException("Niebezpieczna ścieżka w RAR: $cleanName")
                    }

                    if (header.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(outFile), BUFFER_SIZE).use { bos ->
                            archive.extractFile(header, bos)
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: UnsupportedRarV5Exception) {
            Result.failure(Exception("Format RAR5 nie jest obsługiwany. Wypakuj plik w zewnętrznej aplikacji."))
        } catch (e: Exception) {
            Result.failure(Exception("Błąd wypakowywania RAR: ${e.localizedMessage}"))
        }
    }

    fun extractSingleRarEntry(rarFile: File, targetEntryName: String, cacheDir: File): File? {
        return try {
            cacheDir.mkdirs()
            Archive(rarFile).use { archive ->
                val header = archive.fileHeaders.firstOrNull {
                    !it.isDirectory && it.fileName.replace("\\", "/") == targetEntryName
                } ?: return null

                val safeName = File(targetEntryName).name
                val tempFile = File(cacheDir, safeName)
                BufferedOutputStream(FileOutputStream(tempFile), BUFFER_SIZE).use { bos ->
                    archive.extractFile(header, bos)
                }
                tempFile
            }
        } catch (_: Exception) {
            null
        }
    }
}
