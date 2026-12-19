package com.example.explorer.network

import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

data class FtpConnectionConfig(
    val id: String = System.currentTimeMillis().toString(),
    val name: String,
    val host: String,
    val port: Int = 21,
    val username: String = "anonymous",
    val password: String = "",
    val useFtps: Boolean = false
)

data class FtpRemoteItem(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val timestamp: Long
)

class FtpRepository {

    private fun createClient(config: FtpConnectionConfig): FTPClient {
        val client = if (config.useFtps) FTPSClient(false) else FTPClient()
        client.controlEncoding = "UTF-8"
        client.connectTimeout = 10000
        client.defaultTimeout = 15000
        client.connect(config.host.trim(), config.port)

        if (!FTPReply.isPositiveCompletion(client.replyCode)) {
            client.disconnect()
            throw Exception("Serwer odrzucił połączenie (kod: ${client.replyCode})")
        }

        val user = config.username.ifBlank { "anonymous" }
        if (!client.login(user, config.password)) {
            client.disconnect()
            throw Exception("Błąd logowania (nieprawidłowy login lub hasło)")
        }

        if (client is FTPSClient) {
            client.execPBSZ(0)
            client.execPROT("P")
        }

        client.enterLocalPassiveMode()
        client.setFileType(FTP.BINARY_FILE_TYPE)
        return client
    }

    private fun disconnectQuietly(client: FTPClient?) {
        try {
            if (client?.isConnected == true) {
                client.logout()
                client.disconnect()
            }
        } catch (_: Exception) {
        }
    }

    suspend fun listFiles(config: FtpConnectionConfig, remotePath: String): List<FtpRemoteItem> =
        withContext(Dispatchers.IO) {
            var client: FTPClient? = null
            try {
                client = createClient(config)
                val targetPath = if (remotePath.isBlank()) "/" else remotePath
                val files = client.listFiles(targetPath) ?: emptyArray()
                files
                    .filter { it != null && it.name != "." && it.name != ".." }
                    .map {
                        FtpRemoteItem(
                            name = it.name,
                            isDirectory = it.isDirectory,
                            size = it.size,
                            timestamp = it.timestamp?.timeInMillis ?: 0L
                        )
                    }
                    .sortedWith(compareBy<FtpRemoteItem> { !it.isDirectory }.thenBy { it.name.lowercase() })
            } finally {
                disconnectQuietly(client)
            }
        }

    suspend fun downloadFile(
        config: FtpConnectionConfig,
        remoteFilePath: String,
        fileName: String
    ): File = withContext(Dispatchers.IO) {
        var client: FTPClient? = null
        try {
            client = createClient(config)
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadDir.exists()) downloadDir.mkdirs()
            val localFile = File(downloadDir, fileName)

            BufferedOutputStream(FileOutputStream(localFile)).use { output ->
                val ok = client.retrieveFile(remoteFilePath, output)
                if (!ok) throw Exception("Nie udało się pobrać pliku: ${client.replyString}")
            }
            localFile
        } finally {
            disconnectQuietly(client)
        }
    }

    suspend fun uploadUri(
        context: Context,
        config: FtpConnectionConfig,
        remoteDirPath: String,
        localUri: Uri,
        remoteFileName: String
    ) = withContext(Dispatchers.IO) {
        var client: FTPClient? = null
        try {
            client = createClient(config)
            val fullRemotePath = if (remoteDirPath == "/") "/$remoteFileName" else "$remoteDirPath/$remoteFileName"
            val inputStream = context.contentResolver.openInputStream(localUri)
                ?: throw Exception("Nie można otworzyć wybranego pliku")

            BufferedInputStream(inputStream).use { input ->
                val ok = client.storeFile(fullRemotePath, input)
                if (!ok) throw Exception("Błąd wysyłania: ${client.replyString}")
            }
        } finally {
            disconnectQuietly(client)
        }
    }

    suspend fun createFolder(config: FtpConnectionConfig, remoteDirPath: String, folderName: String) =
        withContext(Dispatchers.IO) {
            var client: FTPClient? = null
            try {
                client = createClient(config)
                val fullPath = if (remoteDirPath == "/") "/$folderName" else "$remoteDirPath/$folderName"
                if (!client.makeDirectory(fullPath)) {
                    throw Exception("Nie udało się utworzyć folderu: ${client.replyString}")
                }
            } finally {
                disconnectQuietly(client)
            }
        }

    suspend fun deleteItem(config: FtpConnectionConfig, remotePath: String, isDirectory: Boolean) =
        withContext(Dispatchers.IO) {
            var client: FTPClient? = null
            try {
                client = createClient(config)
                val ok = if (isDirectory) deleteDirectoryRecursive(client, remotePath) else client.deleteFile(remotePath)
                if (!ok) throw Exception("Nie udało się usunąć elementu: ${client.replyString}")
            } finally {
                disconnectQuietly(client)
            }
        }

    private fun deleteDirectoryRecursive(client: FTPClient, dirPath: String): Boolean {
        val subFiles = client.listFiles(dirPath) ?: emptyArray()
        for (file in subFiles) {
            if (file.name == "." || file.name == "..") continue
            val childPath = if (dirPath == "/") "/${file.name}" else "$dirPath/${file.name}"
            if (file.isDirectory) {
                deleteDirectoryRecursive(client, childPath)
            } else {
                client.deleteFile(childPath)
            }
        }
        return client.removeDirectory(dirPath)
    }

    suspend fun renameItem(config: FtpConnectionConfig, oldRemotePath: String, newRemotePath: String) =
        withContext(Dispatchers.IO) {
            var client: FTPClient? = null
            try {
                client = createClient(config)
                if (!client.rename(oldRemotePath, newRemotePath)) {
                    throw Exception("Błąd zmiany nazwy: ${client.replyString}")
                }
            } finally {
                disconnectQuietly(client)
            }
        }
}
