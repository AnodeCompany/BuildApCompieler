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
        setContentView(R.layout.activity_main)
        web = findViewById(R.id.web)
        status = findViewById(R.id.status)
        msg = findViewById(R.id.msg)
        retry = findViewById(R.id.retry)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            mediaPlaybackRequiresUserGesture = false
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
                val url = JSONObject(c.inputStream.bufferedReader().readText()).getString("url")
                runOnUiThread { web.loadUrl(url) }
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
