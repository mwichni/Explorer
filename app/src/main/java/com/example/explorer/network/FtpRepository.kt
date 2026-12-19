package com.example.explorer.network

import android.net.Uri
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class FtpRepository {

    private var activeClient: FTPClient? = null

    private fun createConfiguredClient(): FTPClient {
        return FTPClient().apply {
            connectTimeout = 10_000
            defaultTimeout = 15_000
            controlEncoding = "UTF-8"
        }
    }

    private suspend fun <T> executeWithConnection(
        host: String,
        port: Int = 21,
        user: String = "anonymous",
        pass: String = "",
        block: (FTPClient) -> T
    ): Result<T> = withContext(Dispatchers.IO) {
        val client = createConfiguredClient()
        activeClient = client
        try {
            client.connect(host, port)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                return@withContext Result.failure(Exception("Serwer odrzucił połączenie (kod: ${client.replyCode})"))
            }

            if (!client.login(user, pass)) {
                return@withContext Result.failure(Exception("Błąd logowania FTP (nieprawidłowy login lub hasło)"))
            }

            client.soTimeout = 15_000
            client.enterLocalPassiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)

            val result = block(client)
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            disconnectSafely(client)
            if (activeClient == client) activeClient = null
        }
    }

    suspend fun listFiles(
        host: String,
        port: Int = 21,
        user: String = "anonymous",
        pass: String = "",
        remotePath: String = "/"
    ): Result<List<FileItem>> = executeWithConnection(host, port, user, pass) { client ->
        val ftpFiles = client.listFiles(remotePath) ?: emptyArray()
        ftpFiles
            .filter { it.name != "." && it.name != ".." }
            .map { ftpFile ->
                val fullPath = if (remotePath.endsWith("/")) {
                    "$remotePath${ftpFile.name}"
                } else {
                    "$remotePath/${ftpFile.name}"
                }
                FileItem(
                    name = ftpFile.name,
                    uri = Uri.parse(fullPath),
                    isDirectory = ftpFile.isDirectory,
                    size = ftpFile.size,
                    lastModified = ftpFile.timestamp?.timeInMillis ?: 0L
                )
            }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }

    suspend fun downloadFile(
        host: String,
        port: Int = 21,
        user: String = "anonymous",
        pass: String = "",
        remoteFilePath: String,
        localDestination: File
    ): Result<File> = executeWithConnection(host, port, user, pass) { client ->
        localDestination.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(localDestination), 64 * 1024).use { output ->
            val success = client.retrieveFile(remoteFilePath, output)
            if (!success) {
                throw Exception("Nie udało się pobrać pliku: ${client.replyString}")
            }
        }
        localDestination
    }

    suspend fun uploadFile(
        host: String,
        port: Int = 21,
        user: String = "anonymous",
        pass: String = "",
        localSource: File,
        remoteDestinationPath: String
    ): Result<Boolean> = executeWithConnection(host, port, user, pass) { client ->
        if (!localSource.exists()) {
            throw Exception("Plik źródłowy nie istnieje")
        }
        BufferedInputStream(FileInputStream(localSource), 64 * 1024).use { input ->
            val success = client.storeFile(remoteDestinationPath, input)
            if (!success) {
                throw Exception("Nie udało się wysłać pliku: ${client.replyString}")
            }
        }
        true
    }

    fun abortCurrentTransfer() {
        try {
            activeClient?.let { client ->
                if (client.isConnected) {
                    client.abort()
                    client.disconnect()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun disconnectSafely(client: FTPClient) {
        try {
            if (client.isConnected) {
                client.logout()
                client.disconnect()
            }
        } catch (_: Exception) {
        }
    }
}
