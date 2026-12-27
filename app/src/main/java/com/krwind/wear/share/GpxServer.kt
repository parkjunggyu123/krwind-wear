package com.krwind.wear.share

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 폰에서 받을 기록 1개 */
data class SharedGpx(val file: File, val title: String)

/**
 * 기록 파일을 폰 브라우저로 건네주는 아주 작은 웹 서버.
 *
 *  - 보내기 화면이 열려 있는 동안만 켜진다 ([close] 하면 바로 끊긴다)
 *  - 주소에 매번 새로 만든 암호 글자가 들어가서, QR 을 보지 않은 사람은 열 수 없다
 *  - 넘겨받은 파일 말고는 아무것도 내주지 않는다 (요청 글자를 파일 경로로 쓰지 않는다)
 */
class GpxServer(
    private val address: InetAddress,
    private val picked: SharedGpx,
    private val all: List<SharedGpx>,
    private val onDownloaded: () -> Unit = {}
) {
    private val token: String = randomToken()
    private var socket: ServerSocket? = null
    private var pool: ExecutorService? = null

    val url: String
        get() = "http://" + address.hostAddress + ":" + (socket?.localPort ?: 0) + "/" + token

    fun start() {
        val s = bind()
        socket = s
        val p = Executors.newFixedThreadPool(4) { r -> Thread(r, "gpx-share").apply { isDaemon = true } }
        pool = p
        Thread({
            while (!s.isClosed) {
                val c = try {
                    s.accept()
                } catch (_: Exception) {
                    break
                }
                try {
                    p.execute { serve(c) }
                } catch (_: Exception) {
                    closeQuietly(c)
                }
            }
        }, "gpx-share-accept").apply { isDaemon = true }.start()
    }

    fun close() {
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        pool?.shutdownNow()
    }

    /** 주소가 짧고 외우기 쉽게 8080 번부터 써 보고, 안 되면 빈 번호를 쓴다. */
    private fun bind(): ServerSocket {
        for (port in intArrayOf(8080, 8081, 8088)) {
            try {
                return ServerSocket(port, 8, address)
            } catch (_: Exception) {
            }
        }
        return ServerSocket(0, 8, address)
    }

    private fun serve(c: Socket) {
        try {
            c.soTimeout = 10_000
            val line = readHead(c.getInputStream()) ?: return
            val parts = line.split(' ')
            val out = c.getOutputStream()
            if (parts.size < 2 || (parts[0] != "GET" && parts[0] != "HEAD")) {
                text(out, "405 Method Not Allowed", "지원하지 않는 요청입니다", true)
                return
            }
            val body = parts[0] == "GET"
            when (parts[1].substringBefore('?').trimEnd('/')) {
                "/$token" -> html(out, body)
                "/$token/gpx" -> file(out, picked.file, body)
                "/$token/all.zip" -> zip(out, body)
                else -> text(out, "404 Not Found", "워치의 QR 코드를 다시 비춰 주세요", body)
            }
            out.flush()
        } catch (_: Exception) {
            // 폰이 중간에 끊어도 서버는 계속 돈다
        } finally {
            closeQuietly(c)
        }
    }

    /** 첫 줄만 돌려주고 나머지 머리글은 읽어 버린다. 너무 길면 null. */
    private fun readHead(input: InputStream): String? {
        val sb = StringBuilder()
        var first: String? = null
        var total = 0
        while (total < 16_384) {
            val b = input.read()
            if (b < 0) return first
            total++
            if (b == '\n'.code) {
                val line = sb.toString().trimEnd('\r')
                sb.setLength(0)
                if (first == null) first = line
                if (line.isEmpty()) return first
            } else {
                sb.append(b.toChar())
            }
        }
        return null
    }

    private fun head(out: OutputStream, status: String, type: String, length: Long?, extra: String = "") {
        val sb = StringBuilder("HTTP/1.1 ").append(status).append("\r\nContent-Type: ").append(type)
        if (length != null) sb.append("\r\nContent-Length: ").append(length)
        sb.append(extra).append("\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.UTF_8))
    }

    private fun attach(name: String): String =
        "\r\nContent-Disposition: attachment; filename=\"" + name.filter { it.isLetterOrDigit() && it.code < 128 || it in "-_." } +
            "\"; filename*=UTF-8''" + URLEncoder.encode(name, "UTF-8").replace("+", "%20")

    private fun text(out: OutputStream, status: String, msg: String, body: Boolean) {
        val b = msg.toByteArray(Charsets.UTF_8)
        head(out, status, "text/plain; charset=utf-8", b.size.toLong())
        if (body) out.write(b)
    }

    private fun file(out: OutputStream, f: File, body: Boolean) {
        if (!f.isFile) {
            text(out, "404 Not Found", "기록 파일을 찾을 수 없습니다", body)
            return
        }
        head(out, "200 OK", "application/gpx+xml", f.length(), attach("windlog-" + f.name))
        if (body) {
            f.inputStream().use { it.copyTo(out) }
            out.flush()
            onDownloaded()
        }
    }

    private fun zip(out: OutputStream, body: Boolean) {
        head(out, "200 OK", "application/zip", null, attach("windlog-all.zip"))
        if (!body) return
        val z = ZipOutputStream(out)
        for (g in all) {
            if (!g.file.isFile) continue
            z.putNextEntry(ZipEntry(g.file.name))
            g.file.inputStream().use { it.copyTo(z) }
            z.closeEntry()
        }
        z.finish()
        out.flush()
        onDownloaded()
    }

    private fun html(out: OutputStream, body: Boolean) {
        val n = all.count { it.file.isFile }
        val more = if (n > 1) "<a class=\"b s\" href=\"/$token/all.zip\">기록 " + n + "개 모두 받기 (ZIP)</a>" else ""
        val page = """<!DOCTYPE html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>윈드로그 기록 받기</title><style>
*{box-sizing:border-box}body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:24px;background:linear-gradient(160deg,#19c9bc,#0a56b0);font-family:system-ui,sans-serif;word-break:keep-all}
main{width:100%;max-width:420px;background:#fff;border-radius:28px;padding:28px 22px;text-align:center;color:#0e2a45}h1{margin:0 0 6px;font-size:25px}p{margin:0 0 20px;font-size:17px;line-height:1.5;color:#44607a}
.b{display:block;padding:18px;border-radius:18px;background:#0a56b0;color:#fff;font-size:20px;font-weight:800;text-decoration:none;margin-bottom:12px}.s{background:#e6eff6;color:#0e2a45;font-size:17px}small{display:block;margin-top:14px;font-size:14px;line-height:1.55;color:#5a7288}</style></head>
<body><main><h1>윈드로그 기록</h1><p>""" + esc(picked.title) + """</p><a class="b" href="/""" + token + """/gpx">이 기록 받기 (GPX)</a>""" + more +
            """<small>받은 파일은 폰의 다운로드 폴더에 저장돼요. 윈드로그 미니앱의 ‘GPX 가져오기’로 열 수 있어요.<br>파일에는 이동한 위치가 들어 있으니 공유할 때 주의하세요.</small></main></body></html>"""
        val b = page.toByteArray(Charsets.UTF_8)
        head(out, "200 OK", "text/html; charset=utf-8", b.size.toLong())
        if (body) out.write(b)
    }

    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun closeQuietly(c: Socket) {
        try {
            c.close()
        } catch (_: Exception) {
        }
    }

    private companion object {
        /** 헷갈리는 글자(0 · o · 1 · l · i)를 뺀 6글자 — 주소를 손으로 칠 수도 있어서 */
        fun randomToken(): String {
            val abc = "abcdefghjkmnpqrstuvwxyz23456789"
            val r = SecureRandom()
            return (1..6).map { abc[r.nextInt(abc.length)] }.joinToString("")
        }
    }
}
