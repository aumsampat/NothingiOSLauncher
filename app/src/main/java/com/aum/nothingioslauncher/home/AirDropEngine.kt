package com.aum.nothingioslauncher

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class AirDropPeer(
    val fingerprint: String,
    val alias: String,
    val deviceModel: String,
    val deviceType: String,
    val ip: String,
    val port: Int,
    val protocol: String,
    val lastSeenMs: Long
)

class AirDropEngine(
    private val context: Context,
    private val onPeersUpdated: (List<AirDropPeer>) -> Unit,
    private val onStatusMessage: (String) -> Unit
) {
    companion object {
        const val MULTICAST_GROUP = "224.0.0.167"
        const val PORT = 53317
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newCachedThreadPool()
    private val fingerprint = UUID.randomUUID().toString().replace("-", "")
    private val alias = listOfNotNull(Build.MANUFACTURER, Build.MODEL)
        .joinToString(" ").trim().ifBlank { "Android Phone" }
    private val deviceModel = Build.MODEL ?: "Android"

    private val peers = ConcurrentHashMap<String, AirDropPeer>()
    private val pendingSessions = ConcurrentHashMap<String, MutableMap<String, Pair<String, String>>>()

    @Volatile
    var isRunning = false
        private set

    private var multicastLock: WifiManager.MulticastLock? = null
    private var multicastSocket: MulticastSocket? = null
    private var serverSocket: ServerSocket? = null

    fun start() {
        if (isRunning) return
        isRunning = true

        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wifi.createMulticastLock("NothingAirDropLock").apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (_: Exception) {}

        executor.execute { runHttpServer() }
        executor.execute { runMulticastListener() }
        announcePresence()
        postStatus("AirDrop ON — visible as $alias")
    }

    fun stop() {
        isRunning = false
        try { multicastSocket?.close() } catch (_: Exception) {}
        try { serverSocket?.close() } catch (_: Exception) {}
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Exception) {}
        multicastSocket = null
        serverSocket = null
        postStatus("AirDrop OFF")
    }

    fun announcePresence() {
        if (!isRunning) return
        executor.execute {
            try {
                val payload = buildAnnouncementJson(announce = true).toByteArray(Charsets.UTF_8)
                val group = InetAddress.getByName(MULTICAST_GROUP)
                val sock = MulticastSocket()
                val packet = DatagramPacket(payload, payload.size, group, PORT)
                sock.send(packet)
                sock.close()
            } catch (e: Exception) {
                postStatus("Wi-Fi discovery: connect to same Wi-Fi (${e.message ?: "offline"})")
            }
        }
    }

    private fun buildAnnouncementJson(announce: Boolean): String {
        return JSONObject().apply {
            put("alias", alias)
            put("version", "2.0")
            put("deviceModel", deviceModel)
            put("deviceType", "mobile")
            put("fingerprint", fingerprint)
            put("port", PORT)
            put("protocol", "http")
            put("download", false)
            put("announce", announce)
        }.toString()
    }

    private fun runMulticastListener() {
        try {
            val group = InetAddress.getByName(MULTICAST_GROUP)
            val sock = MulticastSocket(PORT).apply {
                reuseAddress = true
                joinGroup(group)
            }
            multicastSocket = sock
            val buf = ByteArray(4096)

            while (isRunning) {
                val packet = DatagramPacket(buf, buf.size)
                sock.receive(packet)
                val msg = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val senderIp = packet.address.hostAddress ?: continue
                handleDiscoveryJson(msg, senderIp)
            }
        } catch (_: Exception) {}
    }

    private fun handleDiscoveryJson(jsonStr: String, ip: String) {
        try {
            val obj = JSONObject(jsonStr)
            val fp = obj.optString("fingerprint", "")
            if (fp.isBlank() || fp == fingerprint) return

            val peer = AirDropPeer(
                fingerprint = fp,
                alias = obj.optString("alias", "Nearby Device"),
                deviceModel = obj.optString("deviceModel", "Unknown"),
                deviceType = obj.optString("deviceType", "mobile"),
                ip = ip,
                port = obj.optInt("port", PORT),
                protocol = obj.optString("protocol", "https"),
                lastSeenMs = System.currentTimeMillis()
            )
            peers[fp] = peer
            notifyPeers()

            if (obj.optBoolean("announce", false)) {
                executor.execute { sendRegisterToPeer(peer) }
            }
        } catch (_: Exception) {}
    }

    private fun sendRegisterToPeer(peer: AirDropPeer) {
        try {
            val conn = openPeerConnection(peer, "/api/localsend/v2/register")
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(buildAnnouncementJson(announce = false).toByteArray(Charsets.UTF_8)) }
            conn.responseCode
            conn.disconnect()
        } catch (_: Exception) {}
    }

    private fun runHttpServer() {
        try {
            val server = ServerSocket(PORT).apply { reuseAddress = true }
            serverSocket = server
            while (isRunning) {
                val client = server.accept()
                executor.execute { handleHttpClient(client) }
            }
        } catch (_: Exception) {
            if (isRunning) {
                postStatus("Port 53317 busy (close standalone LocalSend app if open)")
            }
        }
    }

    private fun handleHttpClient(socket: Socket) {
        socket.use { sock ->
            try {
                sock.soTimeout = 30000
                val input = BufferedInputStream(sock.getInputStream())
                val output = sock.getOutputStream()

                val requestLine = readLineCrlf(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val pathWithQuery = parts[1]

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLineCrlf(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }

                val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                val path = pathWithQuery.substringBefore('?')
                val queryMap = parseQuery(pathWithQuery.substringAfter('?', ""))
                val remoteIp = sock.inetAddress.hostAddress ?: ""

                when {
                    path.endsWith("/register") -> {
                        val body = readExactBytes(input, contentLength).toString(Charsets.UTF_8)
                        handleDiscoveryJson(body, remoteIp)
                        writeHttpResponse(output, 200, buildAnnouncementJson(announce = false))
                    }
                    path.endsWith("/prepare-upload") -> {
                        val body = readExactBytes(input, contentLength).toString(Charsets.UTF_8)
                        val req = JSONObject(body)
                        val filesObj = req.optJSONObject("files") ?: JSONObject()
                        val sessionId = UUID.randomUUID().toString()
                        val tokenMap = mutableMapOf<String, Pair<String, String>>()
                        val respFiles = JSONObject()

                        val keys = filesObj.keys()
                        while (keys.hasNext()) {
                            val fileId = keys.next()
                            val meta = filesObj.getJSONObject(fileId)
                            val fileName = meta.optString("fileName", "airdrop_$fileId")
                            val token = UUID.randomUUID().toString().replace("-", "")
                            tokenMap[fileId] = Pair(token, fileName)
                            respFiles.put(fileId, token)
                        }
                        pendingSessions[sessionId] = tokenMap

                        val respJson = JSONObject().apply {
                            put("sessionId", sessionId)
                            put("files", respFiles)
                        }.toString()
                        writeHttpResponse(output, 200, respJson)
                        postStatus("Receiving AirDrop from ${req.optJSONObject("info")?.optString("alias", remoteIp)}...")
                    }
                    path.endsWith("/upload") -> {
                        val sessionId = queryMap["sessionId"] ?: ""
                        val fileId = queryMap["fileId"] ?: ""
                        val token = queryMap["token"] ?: ""
                        val entry = pendingSessions[sessionId]?.get(fileId)

                        if (entry == null || entry.first != token) {
                            writeHttpResponse(output, 403, "{}")
                            return
                        }
                        val savedName = saveStreamToDownloadsAirDrop(entry.second, input, contentLength)
                        writeHttpResponse(output, 200, "")
                        postStatus("AirDrop saved: Downloads/AirDrop/$savedName")
                    }
                    path.endsWith("/cancel") -> {
                        val sessionId = queryMap["sessionId"] ?: ""
                        pendingSessions.remove(sessionId)
                        writeHttpResponse(output, 200, "")
                    }
                    else -> writeHttpResponse(output, 404, "{}")
                }
            } catch (_: Exception) {}
        }
    }

    fun sendFileToPeer(peer: AirDropPeer, fileUri: Uri) {
        executor.execute {
            try {
                val (fileName, fileSize, mimeType) = queryFileMeta(fileUri)
                postStatus("AirDropping $fileName to ${peer.alias}...")

                val fileId = "file1"
                val prepareBody = JSONObject().apply {
                    put("info", JSONObject(buildAnnouncementJson(announce = false)))
                    put("files", JSONObject().apply {
                        put(fileId, JSONObject().apply {
                            put("id", fileId)
                            put("fileName", fileName)
                            put("size", fileSize)
                            put("fileType", mimeType)
                        })
                    })
                }.toString()

                val prepConn = openPeerConnection(peer, "/api/localsend/v2/prepare-upload")
                prepConn.requestMethod = "POST"
                prepConn.doOutput = true
                prepConn.setRequestProperty("Content-Type", "application/json")
                prepConn.outputStream.use { it.write(prepareBody.toByteArray(Charsets.UTF_8)) }

                val prepCode = prepConn.responseCode
                if (prepCode != 200) {
                    prepConn.disconnect()
                    postStatus("Peer declined or busy (HTTP $prepCode)")
                    return@execute
                }

                val prepResp = JSONObject(prepConn.inputStream.bufferedReader().readText())
                prepConn.disconnect()

                val sessionId = prepResp.getString("sessionId")
                val token = prepResp.getJSONObject("files").getString(fileId)

                val uploadPath = "/api/localsend/v2/upload?sessionId=$sessionId&fileId=$fileId&token=$token"
                val upConn = openPeerConnection(peer, uploadPath)
                upConn.requestMethod = "POST"
                upConn.doOutput = true
                if (fileSize > 0) upConn.setFixedLengthStreamingMode(fileSize)
                upConn.setRequestProperty("Content-Type", "application/octet-stream")

                context.contentResolver.openInputStream(fileUri)?.use { fis ->
                    upConn.outputStream.use { out ->
                        fis.copyTo(out, bufferSize = 64 * 1024)
                    }
                }

                val upCode = upConn.responseCode
                upConn.disconnect()
                if (upCode in 200..299) {
                    postStatus("Sent $fileName to ${peer.alias}!")
                } else {
                    postStatus("Transfer failed (HTTP $upCode)")
                }
            } catch (e: Exception) {
                postStatus("Send error: ${e.message ?: "connection failed"}")
            }
        }
    }

    private fun openPeerConnection(peer: AirDropPeer, path: String): HttpURLConnection {
        val scheme = if (peer.protocol.equals("http", ignoreCase = true)) "http" else "https"
        val url = URL("$scheme://${peer.ip}:${peer.port}$path")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 30000

        if (conn is HttpsURLConnection) {
            val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            })
            val sc = SSLContext.getInstance("TLS")
            sc.init(null, trustAll, SecureRandom())
            conn.sslSocketFactory = sc.socketFactory
            conn.hostnameVerifier = HostnameVerifier { _, _ -> true }
        }
        return conn
    }

    private fun saveStreamToDownloadsAirDrop(
        fileName: String,
        input: InputStream,
        contentLength: Long
    ): String {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._ -]"), "_")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AirDrop")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create file in Downloads/AirDrop")

        context.contentResolver.openOutputStream(uri)?.use { out ->
            val buf = ByteArray(64 * 1024)
            var remaining = contentLength
            while (remaining > 0) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = input.read(buf, 0, toRead)
                if (read <= 0) break
                out.write(buf, 0, read)
                remaining -= read
            }
        }
        return safeName
    }

    private fun queryFileMeta(uri: Uri): Triple<String, Long, String> {
        var name = "shared_file"
        var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        return Triple(name, size, mime)
    }

    private fun readLineCrlf(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) {
                val bytes = baos.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            baos.write(b)
            prev = b
        }
    }

    private fun readExactBytes(input: InputStream, length: Long): ByteArray {
        if (length <= 0) return ByteArray(0)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var rem = length
        while (rem > 0) {
            val r = input.read(buf, 0, minOf(buf.size.toLong(), rem).toInt())
            if (r <= 0) break
            out.write(buf, 0, r)
            rem -= r
        }
        return out.toByteArray()
    }

    private fun writeHttpResponse(out: OutputStream, code: Int, body: String) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val statusText = when (code) {
            200 -> "OK"
            403 -> "Forbidden"
            else -> "Not Found"
        }
        val header = "HTTP/1.1 $code $statusText\r\n" +
            "Content-Type: application/json\r\n" +
            "Content-Length: ${bodyBytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        if (bodyBytes.isNotEmpty()) out.write(bodyBytes)
        out.flush()
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) pair.substring(0, idx) to pair.substring(idx + 1) else null
        }.toMap()
    }

    private fun notifyPeers() {
        val list = peers.values.sortedByDescending { it.lastSeenMs }
        mainHandler.post { onPeersUpdated(list) }
    }

    private fun postStatus(msg: String) {
        mainHandler.post { onStatusMessage(msg) }
    }
}
