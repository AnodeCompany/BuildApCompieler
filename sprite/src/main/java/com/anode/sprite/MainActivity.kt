package com.anode.sprite

import android.annotation.SuppressLint
import android.content.ContentValues
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private var started = false
    private val model get() = File(filesDir, "model.gguf")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.addJavascriptInterface(Bridge(), "Android")
        web.loadUrl("file:///android_asset/index.html")
    }

    private fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }
    private fun q(s: String) = JSONObject.quote(s)

    inner class Bridge {
        // первый запуск копирует модель из APK во внутреннюю память
        @JavascriptInterface
        fun init() {
            if (started) return
            started = true
            thread {
                try {
                    // модель лежит в APK кусками mp_000.gguf, mp_001.gguf… (один файл >1 ГБ валит AGP)
                    val parts = (assets.list("") ?: emptyArray()).filter { it.startsWith("mp_") && it.endsWith(".gguf") }.sorted()
                    val total = parts.sumOf { n -> assets.openFd(n).use { it.length } }
                    if (parts.isEmpty()) throw IllegalStateException("в APK нет частей модели")
                    if (!model.exists() || model.length() != total) {
                        js("onStatus(${q("Первый запуск: распаковка модели…")})")
                        val tmp = File(filesDir, "model.gguf.tmp")
                        tmp.outputStream().use { o -> parts.forEach { n -> assets.open(n).use { i -> i.copyTo(o, 1 shl 20) } } }
                        model.delete(); tmp.renameTo(model)
                    }
                    js("onReady()")
                } catch (e: Exception) {
                    js("onErr(${q("Модель не распакована: " + e.message)})")
                }
            }
        }

        // {"name":"SD-Turbo","params":"1.3B","quant":"Q8_0"} — пишется воркфлоу при сборке
        @JavascriptInterface
        fun info(): String = try {
            val j = JSONObject(assets.open("model.json").bufferedReader().use { it.readText() })
            try { // параметры LoRA (разрешение, на котором она обучена)
                val l = JSONObject(assets.open("lora/icons.json").bufferedReader().use { it.readText() })
                j.put("res", l.optInt("res", 512)); j.put("lora", true)
            } catch (e: Exception) {}
            j.toString()
        } catch (e: Exception) { "{}" }

        @JavascriptInterface
        fun gen(prompt: String, w: Int, h: Int) {
            thread {
                val t0 = System.currentTimeMillis()
                try {
                    val out = File(cacheDir, "o.png").also { it.delete() }
                    val bin = File(applicationInfo.nativeLibraryDir, "libsd.so").path
                    val th = minOf(Runtime.getRuntime().availableProcessors(), 6)
                    // LoRA со стилем иконок (если лежит в assets/lora/*.safetensors)
                    val loraDir = File(filesDir, "lora").also { it.mkdirs() }
                    var lora = ""
                    (assets.list("lora") ?: emptyArray()).filter { it.endsWith(".safetensors") }.forEach { n ->
                        val f = File(loraDir, n)
                        if (!f.exists() || f.length() != assets.openFd("lora/$n").use { it.length }) assets.open("lora/$n").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                        lora += "<lora:${n.removeSuffix(".safetensors")}:1> "
                    }
                    val full = lora + "game item icon, " + prompt + ", black outline, white background"
                    val cmd = listOf(
                        bin, "-m", model.path, "-p", full, "--lora-model-dir", loraDir.path,
                        "--cfg-scale", "1.0", "--steps", "4", "--sampling-method", "euler_a",
                        "-W", "$w", "-H", "$h", "-t", "$th",
                        "-s", "${(Math.random() * 1_000_000).toInt()}", "-o", out.path
                    )
                    val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
                    val log = StringBuilder(); val line = StringBuilder()
                    val prog = Regex("""\|\s*(\d+)/(\d+)\s*-""")
                    p.inputStream.bufferedReader().use { r ->
                        while (true) {
                            val c = r.read(); if (c < 0) break
                            if (c == '\r'.code || c == '\n'.code) {
                                val s = line.toString(); line.setLength(0)
                                if (s.isNotBlank()) { log.append(s).append('\n'); if (log.length > 1500) log.delete(0, log.length - 1500) }
                                prog.find(s)?.let { js("onProg(${it.groupValues[1]},${it.groupValues[2]})") }
                            } else line.append(c.toChar())
                        }
                    }
                    p.waitFor()
                    if (out.exists() && out.length() > 0) {
                        val b64 = Base64.encodeToString(out.readBytes(), Base64.NO_WRAP)
                        val sec = (System.currentTimeMillis() - t0) / 1000
                        js("onDone(${q(b64)},$sec)")
                    } else js("onErr(${q("Генерация не удалась:\n" + log.toString().takeLast(400))})")
                } catch (e: Exception) {
                    js("onErr(${q("Ошибка: " + e.message)})")
                }
            }
        }

        @JavascriptInterface
        fun save(b64: String): String = try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val name = "sprite_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Sprites")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
                contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            } else {
                File(getExternalFilesDir(Environment.DIRECTORY_PICTURES)!!, name).writeBytes(bytes)
            }
            "✅ Сохранено в Галерею"
        } catch (e: Exception) { "Ошибка сохранения" }
    }
}
