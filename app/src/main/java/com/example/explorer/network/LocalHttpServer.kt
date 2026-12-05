package com.example.explorer.network

import java.io.File
import java.io.OutputStream
import java.net.ServerSocket

class LocalHttpServer(private val port: Int) {
    private var serverSocket: ServerSocket? = null
    private var isRunning = false

    fun start(rootPath: String) {
        isRunning = true
        Thread {
            try {
                serverSocket = ServerSocket(port)
                while (isRunning) {
                    val client = serverSocket?.accept() ?: break
                    // Basic implementation to serve files
                    handleClient(client, rootPath)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }

    private fun handleClient(client: java.net.Socket, rootPath: String) {
        // Placeholder for HTTP server logic
        client.close()
    }

    fun stop() {
        isRunning = false
        serverSocket?.close()
    }
}
