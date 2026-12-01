package com.anode.aichat

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.*
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    // Файл, куда workflow записывает адрес туннеля
    private val configUrl =
        "https://raw.githubusercontent.com/AnodeCompany/BuildApCompieler/tunnel/tunnel.json"

    private lateinit var web: WebView
    private lateinit var status: View
    private lateinit var msg: TextView
    private lateinit var retry: Button
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val FILE_REQ = 1001

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        val root = findViewById<View>(R.id.root)
        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        // отступы под статус-бар, навигацию и клавиатуру: чат не прячется под ними
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, ins ->
            val bars = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = ins.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }
        web = findViewById(R.id.web)
        status = findViewById(R.id.status)
        msg = findViewById(R.id.msg)
        retry = findViewById(R.id.retry)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportZoom(false)
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView?, url: String?) { status.visibility = View.GONE }
            override fun onReceivedError(v: WebView?, r: WebResourceRequest?, e: WebResourceError?) {
                if (r?.isForMainFrame == true) showError("Сервер недоступен. Запустите workflow «Run AI» в GitHub.")
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                w: WebView?, cb: ValueCallback<Array<Uri>>?, p: FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = cb
                val i = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p?.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                }
                startActivityForResult(Intent.createChooser(i, "Файл"), FILE_REQ)
                return true
            }
        }
        web.setDownloadListener { url, _, _, _, _ ->
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
        retry.setOnClickListener { connect() }
        connect()
    }

    private fun showError(text: String) {
        runOnUiThread {
            status.visibility = View.VISIBLE
            msg.text = text
            retry.visibility = View.VISIBLE
        }
    }

    private fun connect() {
        status.visibility = View.VISIBLE
        retry.visibility = View.GONE
        msg.text = "Подключаюсь к ИИ…"
        thread {
            try {
                val c = URL("$configUrl?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 10000
                val j = JSONObject(c.inputStream.bufferedReader().readText())
                val url = j.getString("url")
                val model = j.optString("model", "")
                // ждём, пока модель загрузится (до ~4 минут)
                var ready = false
                for (i in 1..80) {
                    runOnUiThread { msg.text = "Модель загружается…\n$model" }
                    try {
                        val h = URL("$url/health").openConnection() as HttpURLConnection
                        h.connectTimeout = 5000; h.readTimeout = 5000
                        if (h.responseCode == 200) { ready = true; break }
                    } catch (_: Exception) {}
                    Thread.sleep(3000)
                }
                if (ready) runOnUiThread { web.loadUrl(url) }
                else showError("Сервер не отвечает. Проверьте workflow «Run AI» в GitHub.")
            } catch (e: Exception) {
                showError("Не удалось получить адрес сервера. Запустите workflow «Run AI».")
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == FILE_REQ) {
            var r: Array<Uri>? = null
            if (res == Activity.RESULT_OK && data != null) {
                r = data.clipData?.let { cd -> Array(cd.itemCount) { cd.getItemAt(it).uri } }
                    ?: data.data?.let { arrayOf(it) }
            }
            fileCallback?.onReceiveValue(r)
            fileCallback = null
        } else super.onActivityResult(req, res, data)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (web.canGoBack()) web.goBack() else super.onBackPressed() }
}
