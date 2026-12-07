package com.anode.aichat

import android.annotation.SuppressLint
import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.content.Intent
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.os.Bundle
import android.view.View
import android.webkit.*
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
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
        web.addJavascriptInterface(Bridge(), "Android")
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

    // Мост для кнопки «Сохранить» на странице генерации картинок
    inner class Bridge {
        // Уведомление «модель готова» (WebView не умеет Notification API)
        @JavascriptInterface
        fun notify(title: String, text: String) {
            try {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
                if (Build.VERSION.SDK_INT >= 26) {
                    val ch = NotificationChannel("jobs", "Готовность генерации", NotificationManager.IMPORTANCE_DEFAULT)
                    getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
                }
                val open = PendingIntent.getActivity(this@MainActivity, 0,
                    Intent(this@MainActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val n = NotificationCompat.Builder(this@MainActivity, "jobs")
                    .setSmallIcon(R.drawable.ic_fg).setContentTitle(title).setContentText(text)
                    .setContentIntent(open).setAutoCancel(true).build()
                NotificationManagerCompat.from(this@MainActivity).notify((System.currentTimeMillis() % 100000).toInt(), n)
            } catch (_: Exception) {}
        }

        @JavascriptInterface
        fun requestNotifications() {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                runOnUiThread { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001) }
        }

        // Скачивание .glb во внешнем браузере/загрузчике
        @JavascriptInterface
        fun download(url: String) {
            runOnUiThread { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }

        @JavascriptInterface
        fun save(b64: String, fmt: String): String = try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val ext = if (fmt == "jpeg") "jpg" else fmt
            val name = "ai_${System.currentTimeMillis()}.$ext"
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/" + if (ext == "jpg") "jpeg" else ext)
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AI")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
                contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES)!!
                java.io.File(dir, name).writeBytes(bytes)
            }
            "✅ Сохранено в Галерею"
        } catch (e: Exception) { "Ошибка сохранения" }
    }

    private fun readConfig(): Triple<String, String, String> {
        val c = URL("$configUrl?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 10000
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        return Triple(j.getString("url"), j.optString("model", ""), j.optString("type", "chat"))
    }

    private fun connect() {
        status.visibility = View.VISIBLE
        retry.visibility = View.GONE
        msg.text = "Подключаюсь к ИИ…"
        thread {
            try {
                val cfg0 = readConfig()
                var url = cfg0.first
                var model = cfg0.second
                var type = cfg0.third
                var ready = false
                var lastErr = ""
                val maxTries = 300
                for (i in 1..maxTries) {
                    val info = "Модель загружается…\n$model\n[$i/$maxTries] $lastErr"
                    runOnUiThread { msg.text = info }
                    try {
                        val h = URL(if (type == "image") "$url/" else "$url/health").openConnection() as HttpURLConnection
                        h.connectTimeout = 5000; h.readTimeout = 5000
                        h.useCaches = false
                        val code = h.responseCode
                        if (code == 200 || (type == "image" && code in 100..499)) { ready = true; break }
                        lastErr = "HTTP $code"
                    } catch (e: Exception) {
                        lastErr = e.javaClass.simpleName
                    }
                    // каждые ~10 секунд перечитываем адрес: вдруг запущена другая модель
                    if (i % 3 == 0) {
                        try {
                            val cfg = readConfig()
                            if (cfg.first != url) { url = cfg.first; model = cfg.second; type = cfg.third; lastErr = "новый адрес" }
                        } catch (_: Exception) {}
                    }
                    Thread.sleep(3000)
                }
                if (ready) {
                    val target = url
                    if (type == "image") {
                        // своя страница на русском; baseUrl = адрес туннеля, чтобы запросы шли без CORS
                        val html = assets.open("image.html").bufferedReader().readText().replace("__MODEL__", model)
                        runOnUiThread { msg.text = "Открываю генератор…\n$model"; web.loadDataWithBaseURL("$target/", html, "text/html", "utf-8", null) }
                    } else {
                        runOnUiThread { msg.text = "Открываю чат…\n$model"; web.loadUrl(target) }
                    }
                } else showError("Сервер не отвечает ($lastErr). Проверьте workflow «Run AI» в GitHub.")
            } catch (e: Exception) {
                showError("Не удалось получить адрес сервера (${e.javaClass.simpleName}). Запустите workflow «Run AI».")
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
