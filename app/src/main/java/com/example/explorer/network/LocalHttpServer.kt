package com.example.explorer.network

import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class LocalHttpServer {
    private var serverSocket: ServerSocket? = null
    private var isRunning = false

    // Uruchomienie serwera na porcie 8080
    fun start() {
        if (isRunning) return
        isRunning = true
        
        thread(start = true, name = "HttpServerThread") {
            try {
                serverSocket = ServerSocket(8080)
                while (isRunning) {
                    val clientSocket = serverSocket?.accept()
                    if (clientSocket != null) {
                        handleClient(clientSocket)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Zatrzymanie serwera
    fun stop() {
        isRunning = false
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Obsługa pojedynczego połączenia od przeglądarki
    private fun handleClient(socket: Socket) {
        thread {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val writer = PrintWriter(socket.getOutputStream())

                val line = reader.readLine() ?: return@thread
                // Interesuje nas tylko bazowe zapytanie GET
                if (line.startsWith("GET")) {
                    val rootDir = Environment.getExternalStorageDirectory()
                    val files = rootDir.listFiles() ?: emptyArray()

                    // Budujemy prostą stronę HTML z listą plików dla przeglądarki komputera
                    val htmlBuilder = StringBuilder()
                    htmlBuilder.append("<!DOCTYPE html><html><head><title>Cx Explorer - Wi-Fi</title>")
                    htmlBuilder.append("<meta charset='UTF-8'><style>body{font-family:sans-serif;padding:20px;} li{padding:10px;border-bottom:1px solid #ccc;}</style></head><body>")
                    htmlBuilder.append("<h1>Bezprzewodowy Dostęp do Plików</h1><ul>")

                    for (file in files) {
                        val icon = if (file.isDirectory) "📁" else "📄"
                        htmlBuilder.append("<li>$icon ${file.name}</li>")
                    }

                    htmlBuilder.append("</ul></body></html>")
                    val responseBody = htmlBuilder.toString()

                    // Wysyłamy poprawne nagłówki HTTP
                    writer.println("HTTP/1.1 200 OK")
                    writer.println("Content-Type: text/html; charset=utf-8")
                    writer.println("Content-Length: ${responseBody.toByteArray(Charsets.UTF_8).size}")
                    writer.println()
                    writer.print(responseBody)
                    writer.flush()
                }
                socket.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

fun getWifiIpAddress(context: android.content.Context): String {
    try {
        val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val networkInterface = interfaces.nextElement()
            // Szukamy aktywnego interfejsu Wi-Fi (zazwyczaj wlan0)
            if (networkInterface.name.contains("wlan") || networkInterface.name.contains("ap")) {
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (!address.isLoopbackAddress && address is java.net.Inet4Address) {
                        return address.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return "127.0.0.1" // Adres awaryjny (localhost), jeśli Wi-Fi jest wyłączone
}
