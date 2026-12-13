package com.meirkids.tv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoginActivity : AppCompatActivity() {
    private var server: LoginServer? = null
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        val user = findViewById<EditText>(R.id.user)
        val pass = findViewById<EditText>(R.id.pass)
        val btn = findViewById<TextView>(R.id.loginBtn)
        val msg = findViewById<TextView>(R.id.msg)
        val qr = findViewById<ImageView>(R.id.qr)
        val url = findViewById<TextView>(R.id.qrUrl)

        btn.setOnClickListener {
            msg.setTextColor(0xFF9EA3B8.toInt()); msg.text = "מתחבר..."
            btn.isEnabled = false
            val u = user.text.toString(); val p = pass.text.toString()
            lifecycleScope.launch {
                val r = withContext(Dispatchers.IO) { AuthManager.login(applicationContext, u, p) }
                btn.isEnabled = true
                when (r) {
                    is AuthManager.Result.Ok -> goHome()
                    is AuthManager.Result.Failed -> { msg.setTextColor(0xFFFF9AA2.toInt()); msg.text = r.message }
                }
            }
        }
        pass.setOnEditorActionListener { _, id, ev ->
            if (id == EditorInfo.IME_ACTION_DONE || ev?.keyCode == KeyEvent.KEYCODE_ENTER) { btn.performClick(); true } else false
        }

        val ip = LoginServer.lanIp()
        val s = LoginServer(applicationContext) { runOnUiThread { goHome() } }
        if (ip != null && s.start()) {
            server = s
            val link = "http://$ip:${s.port}"
            url.text = link
            qr.setImageBitmap(qrBitmap(link, 560))
        } else {
            url.text = "לא נמצא חיבור Wi-Fi"
            qr.visibility = View.INVISIBLE
        }
        // Do not focus a text field on launch, so the TV keyboard stays hidden and the QR is fully visible.
        btn.post { btn.requestFocus() }
    }

    private fun goHome() {
        if (done || isFinishing) return
        done = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun qrBitmap(text: String, size: Int): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val px = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) px[y * size + x] = if (m[x, y]) Color.BLACK else Color.WHITE
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    override fun onDestroy() { server?.stop(); server = null; super.onDestroy() }
}
