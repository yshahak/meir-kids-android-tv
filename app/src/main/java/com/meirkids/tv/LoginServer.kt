package com.meirkids.tv

import android.content.Context
import android.util.Log
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread

/** Tiny LAN-only HTTP server so a parent can log the TV in from a phone (QR code). */
class LoginServer(private val ctx: Context, private val onLoggedIn: () -> Unit) {
    private var server: ServerSocket? = null
    @Volatile private var running = false
    var port = 0; private set

    fun start(): Boolean {
        for (p in 8765..8775) {
            try {
                val s = ServerSocket(); s.reuseAddress = true; s.bind(InetSocketAddress(p)); server = s; port = p; break
            } catch (e: Exception) { /* port busy, try the next one */ }
        }
        val s = server ?: return false
        running = true
        thread(name = "login-server", isDaemon = true) {
            while (running) {
                val client = try { s.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { handle(client) }
            }
        }
        return true
    }

    fun stop() { running = false; try { server?.close() } catch (_: Exception) {} }

    private fun handle(sock: Socket) = sock.use { c ->
        try {
            c.soTimeout = 15000
            val input = c.getInputStream().buffered()
            val head = StringBuilder()
            while (true) {
                val b = input.read(); if (b < 0) break
                head.append(b.toChar())
                if (head.endsWith("\r\n\r\n") || head.length > 16384) break
            }
            val lines = head.split("\r\n")
            val req = lines.firstOrNull()?.split(" ") ?: return@use
            val method = req.getOrNull(0) ?: ""; val path = req.getOrNull(1) ?: "/"
            val len = lines.firstOrNull { it.startsWith("Content-Length:", true) }?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
            if (method == "POST" && path.startsWith("/login")) {
                val buf = ByteArray(len.coerceIn(0, 8192)); var read = 0
                while (read < buf.size) { val n = input.read(buf, read, buf.size - read); if (n < 0) break; read += n }
                val form = String(buf, 0, read, Charsets.UTF_8).split('&').mapNotNull {
                    val i = it.indexOf('=')
                    if (i < 0) null else URLDecoder.decode(it.substring(0, i), "UTF-8") to URLDecoder.decode(it.substring(i + 1), "UTF-8")
                }.toMap()
                when (val r = AuthManager.login(ctx, form["u"] ?: "", form["p"] ?: "")) {
                    is AuthManager.Result.Ok -> { respond(c, page(ok = true, msg = "התחברת בהצלחה! 🎉<br>הטלוויזיה מוכנה לצפייה.")); onLoggedIn() }
                    is AuthManager.Result.Failed -> respond(c, page(ok = false, msg = r.message))
                }
            } else if (method == "GET" && (path == "/" || path.startsWith("/?"))) {
                respond(c, page(ok = null, msg = null))
            } else respond(c, "not found", 404, "text/plain")
        } catch (e: Exception) { Log.w("MeirKidsTV", "login server: " + e.javaClass.simpleName) }
    }

    private fun respond(c: Socket, body: String, code: Int = 200, type: String = "text/html; charset=utf-8") {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = if (code == 200) "OK" else "Not Found"
        val out = c.getOutputStream()
        out.write(("HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(bytes); out.flush()
    }

    private fun page(ok: Boolean?, msg: String?): String {
        val banner = when (ok) {
            true -> "<div class='msg ok'>$msg</div>"
            false -> "<div class='msg err'>$msg</div>"
            null -> ""
        }
        val form = if (ok == true) "" else """
<form method='post' action='/login'>
  <label>שם משתמש</label><input name='u' autocomplete='username' required>
  <label>סיסמה</label><input name='p' type='password' autocomplete='current-password' required>
  <button type='submit'>חיבור הטלוויזיה</button>
</form>"""
        return """<!doctype html><html lang='he' dir='rtl'><head><meta charset='utf-8'>
<meta name='viewport' content='width=device-width,initial-scale=1'><title>ערוץ מאיר לטלוויזיה</title>
<style>
body { margin:0; font-family:system-ui,-apple-system,Segoe UI,Arial,sans-serif; background:#0D0E14; color:#fff; display:flex; justify-content:center }
.card { width:100%; max-width:420px; padding:28px 22px }
h1 { font-size:26px; margin:8px 0 4px } p { color:#9EA3B8; margin:0 0 22px }
label { display:block; margin:14px 0 6px; font-weight:600 }
input { width:100%; box-sizing:border-box; font-size:18px; padding:14px; border-radius:12px; border:1px solid #333849; background:#181A24; color:#fff }
button { width:100%; margin-top:24px; font-size:20px; font-weight:800; padding:16px; border:0; border-radius:40px; background:#F5C518; color:#0D0E14 }
.msg { padding:16px; border-radius:12px; margin-bottom:16px; font-size:18px; line-height:1.5 }
.ok { background:#16351F; color:#7CF29A } .err { background:#3A1418; color:#FF9AA2 }
small { display:block; color:#6B7085; margin-top:22px; font-size:12px }
</style></head><body><div class='card'>
<h1>📺 ערוץ מאיר לטלוויזיה</h1><p>הזינו את פרטי המנוי של ערוץ מאיר לילדים כדי לחבר את הטלוויזיה.</p>
$banner$form
<small>הפרטים נשלחים רק לטלוויזיה שלכם ברשת הביתית ומשם ישירות לאתר ערוץ מאיר. הסיסמה אינה נשמרת.</small>
</div></body></html>"""
    }

    companion object {
        fun lanIp(): String? = try {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
                .filter { it.startsWith("192.168.") || it.startsWith("10.") || Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(it) }
                .minByOrNull { if (it.startsWith("192.168.")) 0 else if (it.startsWith("10.")) 1 else 2 }
        } catch (e: Exception) { null }
    }
}
